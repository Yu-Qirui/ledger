package com.ledger.core.repo

import com.ledger.core.csv.CsvImportResult
import com.ledger.core.model.Category
import com.ledger.core.model.CategoryType
import com.ledger.core.model.Transaction
import com.ledger.core.stats.MonthlySummary
import java.time.YearMonth

/**
 * 账本仓库接口。
 *
 * 数据层（Android 的 SQLiteOpenHelper / 桌面的 JDBC）实现它，
 * 业务层和界面层只依赖这个接口——这样两端功能能对齐，也方便替换存储实现。
 *
 * 所有方法都是同步阻塞的；调用方负责放到后台线程（Android）或 EDT 之外（桌面）。
 */
interface LedgerRepository {

    // ---------------------------------------------------------------- 分类

    fun listCategories(): List<Category>

    /** 新增自定义分类；同类型下重名会抛 [IllegalArgumentException] */
    fun addCategory(name: String, type: CategoryType, color: Int = 0): Category

    fun updateCategory(category: Category)

    /**
     * 删除分类。
     *
     * @return false 表示该分类下还有流水，拒绝删除；调用方应提示用户先改分类或删记录
     */
    fun deleteCategory(id: Long): Boolean

    // ---------------------------------------------------------------- 流水

    /**
     * 查询流水。
     *
     * @param month   为 null 表示不限月份
     * @param keyword 同时匹配备注和分类名，空字符串视为不过滤
     */
    fun listTransactions(month: YearMonth? = null, keyword: String? = null): List<Transaction>

    fun getTransaction(id: Long): Transaction?

    /** @return 新记录的 id */
    fun addTransaction(transaction: Transaction): Long

    fun updateTransaction(transaction: Transaction)

    fun deleteTransaction(id: Long)

    // ---------------------------------------------------------------- 统计

    fun monthlySummary(month: YearMonth): MonthlySummary

    // ---------------------------------------------------------------- CSV

    /** 导出为 CSV 文本（不含 BOM，写文件时由调用方决定是否加） */
    fun exportCsv(month: YearMonth? = null): String

    /**
     * 从 CSV 文本导入。
     *
     * 分类按名字匹配；不存在的分类会按 CSV 里的类型自动创建。
     * 解析失败的行不会入库，具体原因放在 [CsvImportResult.errors] 里。
     */
    fun importCsv(text: String): CsvImportResult
}
