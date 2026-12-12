package com.ledger.android.ui

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.Button
import android.widget.EditText
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.core.os.LocaleListCompat
import androidx.recyclerview.widget.RecyclerView
import com.ledger.android.R
import com.ledger.android.data.AndroidLedgerRepository
import com.ledger.core.model.Money
import com.ledger.core.stats.MonthlyStats
import com.ledger.core.stats.MonthlySummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth

/**
 * 主界面：一个页面装下「月份 + 汇总 + 饼图 + 搜索 + 列表 + 记一笔」。
 *
 * 界面层只调 [AndroidLedgerRepository]，不写 SQL；所有数据库操作都在 IO 线程。
 */
class MainActivity : AppCompatActivity() {

    private lateinit var repo: AndroidLedgerRepository
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var loadJob: Job? = null

    private var currentMonth: YearMonth = YearMonth.now()
    private var keyword: String = ""

    private lateinit var adapter: TransactionAdapter
    private lateinit var tvMonth: TextView
    private lateinit var tvIncome: TextView
    private lateinit var tvExpense: TextView
    private lateinit var tvBalance: TextView
    private lateinit var tvEmpty: TextView
    private lateinit var pieChart: PieChartView
    private lateinit var barChart: BarChartView
    private lateinit var btnChartToggle: Button
    private var showingBar = false
    private lateinit var etSearch: EditText
    private lateinit var rvTransactions: RecyclerView

    // CSV 导出：用户选保存位置（SAF），不申请存储权限
    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        scope.launch {
            val csv = withContext(Dispatchers.IO) { repo.exportCsv(currentMonth) }
            val ok = runCatching {
                contentResolver.openOutputStream(uri)?.use { out ->
                    // 带 BOM，Excel 打开中文不乱码
                    out.write("\uFEFF".toByteArray(Charsets.UTF_8))
                    out.write(csv.toByteArray(Charsets.UTF_8))
                }
            }.isSuccess
            val message = if (ok) getString(R.string.export_done) else "导出失败"
            Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
        }
    }

    // CSV 导入：选中文件后整份读入，解析失败的行走跳过
    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val text = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("无法读取文件")
                    repo.importCsv(text.removePrefix("\uFEFF"))
                }
            }
            result.onSuccess {
                Toast.makeText(
                    this@MainActivity,
                    getString(R.string.import_result, it.imported, it.skipped),
                    Toast.LENGTH_LONG,
                ).show()
                loadData()
            }.onFailure {
                Toast.makeText(this@MainActivity, "导入失败：${it.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        repo = AndroidLedgerRepository(this)

        tvMonth = findViewById(R.id.tvMonth)
        tvIncome = findViewById(R.id.tvIncome)
        tvExpense = findViewById(R.id.tvExpense)
        tvBalance = findViewById(R.id.tvBalance)
        tvEmpty = findViewById(R.id.tvEmpty)
        pieChart = findViewById(R.id.pieChart)
        barChart = findViewById(R.id.barChart)
        btnChartToggle = findViewById(R.id.btnChartToggle)
        etSearch = findViewById(R.id.etSearch)
        rvTransactions = findViewById(R.id.rvTransactions)

        // 饼图 / 柱状图切换：点右上角按钮，文字随之变化
        btnChartToggle.setOnClickListener { toggleChart() }

        adapter = TransactionAdapter { item ->
            TransactionDialog.show(this, repo, item, currentMonth.atDay(1), scope) { loadData() }
        }
        rvTransactions.layoutManager = LinearLayoutManager(this)
        rvTransactions.adapter = adapter
        rvTransactions.addItemDecoration(DividerItemDecoration(this, DividerItemDecoration.VERTICAL))

        findViewById<Button>(R.id.btnPrevMonth).setOnClickListener { changeMonth(-1) }
        findViewById<Button>(R.id.btnNextMonth).setOnClickListener { changeMonth(1) }
        findViewById<Button>(R.id.btnAdd).setOnClickListener {
            TransactionDialog.show(this, repo, null, currentMonth.atDay(1), scope) { loadData() }
        }
        findViewById<Button>(R.id.btnCategories).setOnClickListener {
            startActivity(Intent(this, CategoryActivity::class.java))
        }
        findViewById<Button>(R.id.btnMore).setOnClickListener { showMoreMenu(it) }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                keyword = s?.toString()?.trim().orEmpty()
                loadData()
            }
        })

        loadData()
    }

    override fun onResume() {
        super.onResume()
        // 分类可能在管理页被改过，回来刷新
        loadData()
    }

    private fun changeMonth(delta: Long) {
        currentMonth = currentMonth.plusMonths(delta)
        loadData()
    }

    private fun toggleChart() {
        showingBar = !showingBar
        pieChart.visibility = if (showingBar) android.view.View.GONE else android.view.View.VISIBLE
        barChart.visibility = if (showingBar) android.view.View.VISIBLE else android.view.View.GONE
        btnChartToggle.text = getString(if (showingBar) R.string.chart_pie else R.string.chart_bar)
    }

    private fun showMoreMenu(anchor: android.view.View) {
        PopupMenu(this, anchor).apply {
            menu.add(0, MENU_EXPORT, 0, R.string.export_csv)
            menu.add(0, MENU_IMPORT, 1, R.string.import_csv)
            menu.add(0, MENU_DONATE, 2, R.string.donate)
            menu.add(0, MENU_LANGUAGE, 3, R.string.language)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    MENU_EXPORT -> exportLauncher.launch("ledger-${currentMonth}.csv")
                    MENU_IMPORT -> importLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*"))
                    MENU_DONATE -> showDonateDialog()
                    MENU_LANGUAGE -> showLanguageDialog()
                }
                true
            }
        }.show()
    }

    /** 语言切换：跟随系统 / 中文 / English。AppCompatDelegate 会把选择持久化到本地，下次启动自动生效。 */
    private fun showLanguageDialog() {
        val labels = arrayOf(
            getString(R.string.language_system),
            getString(R.string.language_zh),
            getString(R.string.language_en),
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.language)
            .setItems(labels) { _, which ->
                val locales = when (which) {
                    1 -> LocaleListCompat.forLanguageTags("zh-CN")
                    2 -> LocaleListCompat.forLanguageTags("en")
                    else -> LocaleListCompat.getEmptyLocaleList()
                }
                AppCompatDelegate.setApplicationLocales(locales)
            }
            .show()
    }

    /** 赞赏码：只展示图片，不联网、不上传任何东西 */
    private fun showDonateDialog() {
        val density = resources.displayMetrics.density
        val container = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding((20 * density).toInt(), (16 * density).toInt(), (20 * density).toInt(), 0)
        }
        val image = android.widget.ImageView(this).apply {
            setImageResource(R.drawable.donate_qr)
            adjustViewBounds = true
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        }
        container.addView(
            image,
            android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                (240 * density).toInt(),
            ),
        )
        container.addView(
            TextView(this).apply {
                text = getString(R.string.donate_tip)
                textSize = 12f
                setTextColor(getColor(R.color.text_secondary))
                setPadding(0, (12 * density).toInt(), 0, 0)
            },
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.donate)
            .setView(container)
            .setPositiveButton("关闭", null)
            .show()
    }

    private fun loadData() {
        loadJob?.cancel()
        loadJob = scope.launch {
            val month = currentMonth
            val query = keyword
            val data = withContext(Dispatchers.IO) {
                val list = repo.listTransactions(month, query)
                val summary = repo.monthlySummary(month)
                // 近 6 个月收支，供柱状图使用（含当前月）
                val trend = MonthlyStats.trend(
                    (5 downTo 0).map { repo.monthlySummary(month.minusMonths(it.toLong())) }
                )
                Triple(list, summary, trend)
            }
            renderMonth(month)
            renderSummary(data.second)
            barChart.setData(data.third)
            adapter.submit(data.first)
            tvEmpty.visibility = if (data.first.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
        }
    }

    private fun renderMonth(month: YearMonth) {
        tvMonth.text = month.format(
            java.time.format.DateTimeFormatter.ofPattern(
                getString(R.string.month_pattern),
                resources.configuration.locales[0],
            )
        )
    }

    private fun renderSummary(summary: MonthlySummary) {
        tvIncome.text = Money.formatCents(summary.incomeCents)
        tvExpense.text = Money.formatCents(summary.expenseCents)
        tvBalance.text = Money.formatSigned(summary.balanceCents)
        pieChart.setData(summary.expenseSlices, summary.incomeSlices)
    }

    override fun onDestroy() {
        scope.cancel()
        repo.close()
        super.onDestroy()
    }

    companion object {
        private const val MENU_EXPORT = 1
        private const val MENU_IMPORT = 2
        private const val MENU_DONATE = 3
        private const val MENU_LANGUAGE = 4
    }
}
