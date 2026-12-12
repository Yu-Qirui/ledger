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
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.ledger.android.R
import com.ledger.android.data.AndroidLedgerRepository
import com.ledger.core.model.Money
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
        etSearch = findViewById(R.id.etSearch)
        rvTransactions = findViewById(R.id.rvTransactions)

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

    private fun showMoreMenu(anchor: android.view.View) {
        PopupMenu(this, anchor).apply {
            menu.add(0, MENU_EXPORT, 0, R.string.export_csv)
            menu.add(0, MENU_IMPORT, 1, R.string.import_csv)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    MENU_EXPORT -> exportLauncher.launch("ledger-${currentMonth}.csv")
                    MENU_IMPORT -> importLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*"))
                }
                true
            }
        }.show()
    }

    private fun loadData() {
        loadJob?.cancel()
        loadJob = scope.launch {
            val month = currentMonth
            val query = keyword
            val data = withContext(Dispatchers.IO) {
                val list = repo.listTransactions(month, query)
                val summary = repo.monthlySummary(month)
                list to summary
            }
            renderMonth(month)
            renderSummary(data.second)
            adapter.submit(data.first)
            tvEmpty.visibility = if (data.first.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
        }
    }

    private fun renderMonth(month: YearMonth) {
        tvMonth.text = "${month.year}年${month.monthValue}月"
    }

    private fun renderSummary(summary: MonthlySummary) {
        tvIncome.text = Money.formatCents(summary.incomeCents)
        tvExpense.text = Money.formatCents(summary.expenseCents)
        tvBalance.text = Money.formatSigned(summary.balanceCents)
        pieChart.setSlices(summary.expenseSlices)
    }

    override fun onDestroy() {
        scope.cancel()
        repo.close()
        super.onDestroy()
    }

    companion object {
        private const val MENU_EXPORT = 1
        private const val MENU_IMPORT = 2
    }
}
