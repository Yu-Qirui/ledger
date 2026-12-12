package com.ledger.android.data

import android.content.Context
import com.ledger.core.csv.CsvCodec
import com.ledger.core.csv.CsvImportResult
import com.ledger.core.model.Category
import com.ledger.core.model.CategoryType
import com.ledger.core.model.Transaction
import com.ledger.core.repo.LedgerRepository
import com.ledger.core.stats.MonthlyStats
import com.ledger.core.stats.MonthlySummary
import java.time.YearMonth

/**
 * Android 端仓库实现：SQLiteOpenHelper + 两个 DAO。
 *
 * 业务规则集中在这里（校验、内置分类保护、CSV 导入时自动建分类），
 * 界面层不需要知道 SQL。
 */
class AndroidLedgerRepository(context: Context) : LedgerRepository {

    private val helper = LedgerDbHelper(context.applicationContext)

    private val categoryDao get() = CategoryDao(helper.writableDatabase)
    private val transactionDao get() = TransactionDao(helper.writableDatabase)

    // ---------------------------------------------------------------- 分类

    override fun listCategories(): List<Category> = categoryDao.list()

    override fun addCategory(name: String, type: CategoryType, color: Int): Category {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "分类名不能为空" }
        require(clean.length <= 20) { "分类名不能超过 20 个字" }
        require(categoryDao.findByName(clean, type) == null) { "同类型下已存在「$clean」" }

        val sortOrder = categoryDao.listByType(type).maxOfOrNull { it.sortOrder }?.plus(1) ?: 0
        val id = categoryDao.insert(
            Category(name = clean, type = type, color = color, builtin = false, sortOrder = sortOrder)
        )
        return Category(id = id, name = clean, type = type, color = color, sortOrder = sortOrder)
    }

    override fun updateCategory(category: Category) {
        val clean = category.name.trim()
        require(clean.isNotEmpty()) { "分类名不能为空" }
        require(clean.length <= 20) { "分类名不能超过 20 个字" }
        val same = categoryDao.findByName(clean, category.type)
        require(same == null || same.id == category.id) { "同类型下已存在「$clean」" }
        categoryDao.update(category.copy(name = clean))
    }

    override fun deleteCategory(id: Long): Boolean {
        val category = categoryDao.get(id) ?: return false
        if (category.builtin) return false          // 内置分类不删
        if (categoryDao.hasTransactions(id)) return false // 有流水不删
        categoryDao.delete(id)
        return true
    }

    // ---------------------------------------------------------------- 流水

    override fun listTransactions(month: YearMonth?, keyword: String?): List<Transaction> =
        transactionDao.list(month?.toString(), keyword?.trim())

    override fun getTransaction(id: Long): Transaction? = transactionDao.get(id)

    override fun addTransaction(transaction: Transaction): Long {
        val normalized = validate(transaction)
        return transactionDao.insert(normalized)
    }

    override fun updateTransaction(transaction: Transaction) {
        require(transaction.id > 0) { "缺少记录 id" }
        transactionDao.update(validate(transaction))
    }

    override fun deleteTransaction(id: Long) = transactionDao.delete(id)

    /**
     * 统一校验并规整一条记录：
     * - 金额必须 > 0
     * - 分类必须存在，且记录方向以分类为准（避免分类是支出、记录是收入）
     */
    private fun validate(transaction: Transaction): Transaction {
        require(transaction.amountCents > 0) { "金额必须大于 0" }
        val category = categoryDao.get(transaction.categoryId)
            ?: throw IllegalArgumentException("分类不存在")
        return transaction.copy(
            type = category.type,
            categoryName = category.name,
            note = transaction.note.trim(),
        )
    }

    // ---------------------------------------------------------------- 统计

    override fun monthlySummary(month: YearMonth): MonthlySummary =
        MonthlyStats.summarize(month, transactionDao.list(month.toString(), null))

    // ---------------------------------------------------------------- CSV

    override fun exportCsv(month: YearMonth?): String =
        CsvCodec.export(transactionDao.list(month?.toString(), null))

    override fun importCsv(text: String): CsvImportResult {
        val parsed = CsvCodec.parse(text)
        val errors = parsed.errors.toMutableList()
        val db = helper.writableDatabase
        var imported = 0

        db.beginTransaction()
        try {
            for (row in parsed.rows) {
                val category = categoryDao.findByName(row.categoryName, row.type)
                    ?: run {
                        val id = categoryDao.insert(
                            Category(name = row.categoryName, type = row.type, color = 0, builtin = false)
                        )
                        Category(id = id, name = row.categoryName, type = row.type)
                    }
                transactionDao.insert(
                    Transaction(
                        type = row.type,
                        categoryId = category.id,
                        categoryName = category.name,
                        amountCents = row.amountCents,
                        note = row.note,
                        date = row.date,
                    )
                )
                imported++
            }
            db.setTransactionSuccessful()
        } catch (e: Exception) {
            errors.add("导入中断：${e.message}")
        } finally {
            db.endTransaction()
        }
        return CsvImportResult(imported = imported, skipped = parsed.rows.size - imported, errors = errors)
    }

    /** 关闭底层数据库（进程退出/测试时调用） */
    fun close() = helper.close()
}
