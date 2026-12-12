package com.ledger.android.ui

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.ledger.android.R
import com.ledger.android.data.AndroidLedgerRepository
import com.ledger.core.model.Category
import com.ledger.core.model.CategoryType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 分类管理：列表 + 新增 + 改名 + 删除。
 *
 * 内置分类可以改名和改颜色，但不能删除；有流水的分类也不能删除（由 Repository 拒绝）。
 */
class CategoryActivity : AppCompatActivity() {

    private lateinit var repo: AndroidLedgerRepository
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var adapter: CategoryAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_category)
        repo = AndroidLedgerRepository(this)

        adapter = CategoryAdapter(
            onClick = { category -> showEditDialog(category) },
            onLongClick = { category -> confirmDelete(category) },
        )
        findViewById<RecyclerView>(R.id.rvCategories).apply {
            layoutManager = LinearLayoutManager(this@CategoryActivity)
            adapter = this@CategoryActivity.adapter
            addItemDecoration(DividerItemDecoration(this@CategoryActivity, DividerItemDecoration.VERTICAL))
        }
        findViewById<View>(R.id.btnAddCategory).setOnClickListener { showAddDialog() }

        reload()
    }

    private fun reload() {
        scope.launch {
            val list = withContext(Dispatchers.IO) { repo.listCategories() }
            adapter.submit(list)
        }
    }

    private fun showAddDialog() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 0)
        }
        val nameInput = EditText(this).apply { hint = getString(R.string.category_name) }
        val rgType = RadioGroup(this).apply { orientation = LinearLayout.HORIZONTAL }
        val rbExpense = RadioButton(this).apply { text = getString(R.string.expense); isChecked = true }
        val rbIncome = RadioButton(this).apply { text = getString(R.string.income) }
        rgType.addView(rbExpense)
        rgType.addView(rbIncome)
        container.addView(nameInput)
        container.addView(rgType)

        AlertDialog.Builder(this)
            .setTitle(R.string.add_category)
            .setView(container)
            .setPositiveButton(R.string.save) { _, _ ->
                val type = if (rbIncome.isChecked) CategoryType.INCOME else CategoryType.EXPENSE
                scope.launch {
                    val error = withContext(Dispatchers.IO) {
                        runCatching { repo.addCategory(nameInput.text.toString(), type) }.exceptionOrNull()
                    }
                    if (error != null) {
                        Toast.makeText(this@CategoryActivity, error.message ?: "新增失败", Toast.LENGTH_SHORT).show()
                    }
                    reload()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showEditDialog(category: Category) {
        val input = EditText(this).apply {
            setText(category.name)
            setSelection(category.name.length)
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.save)
            .setView(input)
            .setPositiveButton(R.string.save) { _, _ ->
                scope.launch {
                    val error = withContext(Dispatchers.IO) {
                        runCatching { repo.updateCategory(category.copy(name = input.text.toString())) }
                            .exceptionOrNull()
                    }
                    if (error != null) {
                        Toast.makeText(this@CategoryActivity, error.message ?: "保存失败", Toast.LENGTH_SHORT).show()
                    }
                    reload()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun confirmDelete(category: Category) {
        if (category.builtin) {
            Toast.makeText(this, R.string.builtin_tip, Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setMessage("删除分类「${category.name}」？")
            .setPositiveButton(R.string.delete) { _, _ ->
                scope.launch {
                    val deleted = withContext(Dispatchers.IO) { repo.deleteCategory(category.id) }
                    if (!deleted) {
                        Toast.makeText(this@CategoryActivity, R.string.category_in_use, Toast.LENGTH_SHORT).show()
                    }
                    reload()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    override fun onDestroy() {
        scope.cancel()
        repo.close()
        super.onDestroy()
    }
}

/** 分类列表适配器：色块 + 名称 + 类型 */
class CategoryAdapter(
    private val onClick: (Category) -> Unit,
    private val onLongClick: (Category) -> Unit,
) : RecyclerView.Adapter<CategoryAdapter.Holder>() {

    private val items = mutableListOf<Category>()

    fun submit(list: List<Category>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = android.view.LayoutInflater.from(parent.context)
            .inflate(R.layout.item_category, parent, false)
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(items[position])

    override fun getItemCount(): Int = items.size

    inner class Holder(root: View) : RecyclerView.ViewHolder(root) {
        private val color: View = root.findViewById(R.id.vColor)
        private val name: TextView = root.findViewById(R.id.tvName)
        private val type: TextView = root.findViewById(R.id.tvType)

        fun bind(item: Category) {
            name.text = item.name
            type.text = item.type.label + if (item.builtin) " · 内置" else ""
            color.setBackgroundColor(
                if (item.color != 0) item.color
                else itemView.context.getColor(R.color.accent)
            )
            itemView.setOnClickListener { onClick(item) }
            itemView.setOnLongClickListener { onLongClick(item); true }
        }
    }
}
