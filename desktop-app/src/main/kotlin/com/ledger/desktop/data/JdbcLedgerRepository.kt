package com.ledger.desktop.data

import com.ledger.core.csv.CsvCodec
import com.ledger.core.csv.CsvImportResult
import com.ledger.core.model.Category
import com.ledger.core.model.CategoryType
import com.ledger.core.model.DefaultCategories
import com.ledger.core.model.Transaction
import com.ledger.core.repo.LedgerRepository
import com.ledger.core.stats.MonthlyStats
import com.ledger.core.stats.MonthlySummary
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet
import java.time.LocalDate
import java.time.YearMonth

/**
 * 桌面端仓库实现：JDBC + sqlite-jdbc。
 *
 * SQL 与 Android 端保持**逐字段一致**（表名、列名、日期格式），
 * 所以两端的账本文件可以互相拷贝、CSV 也能互导。
 */
class JdbcLedgerRepository(dbFile: File) : LedgerRepository, AutoCloseable {

    private val conn: Connection = DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}")

    init {
        conn.createStatement().use { it.execute("PRAGMA foreign_keys = ON") }
        ensureSchema()
        seedDefaultCategories()
    }

    // ---------------------------------------------------------------- 建表

    private fun ensureSchema() {
        conn.createStatement().use { st ->
            st.execute(
                """
                CREATE TABLE IF NOT EXISTS categories (
                    id          INTEGER PRIMARY KEY AUTOINCREMENT,
                    name        TEXT    NOT NULL,
                    type        INTEGER NOT NULL,
                    color       INTEGER NOT NULL DEFAULT 0,
                    builtin     INTEGER NOT NULL DEFAULT 0,
                    sort_order  INTEGER NOT NULL DEFAULT 0,
                    UNIQUE(name, type)
                )
                """.trimIndent()
            )
            st.execute(
                """
                CREATE TABLE IF NOT EXISTS transactions (
                    id            INTEGER PRIMARY KEY AUTOINCREMENT,
                    amount_cents  INTEGER NOT NULL CHECK(amount_cents > 0),
                    type          INTEGER NOT NULL,
                    category_id   INTEGER NOT NULL REFERENCES categories(id),
                    note          TEXT    NOT NULL DEFAULT '',
                    date          TEXT    NOT NULL,
                    created_at    INTEGER NOT NULL
                )
                """.trimIndent()
            )
            st.execute("CREATE INDEX IF NOT EXISTS idx_tx_date ON transactions(date)")
            st.execute("CREATE INDEX IF NOT EXISTS idx_tx_category ON transactions(category_id)")
        }
    }

    private fun seedDefaultCategories() {
        val sql = "INSERT OR IGNORE INTO categories(name, type, color, builtin) VALUES(?, ?, ?, 1)"
        conn.prepareStatement(sql).use { ps ->
            for ((name, type, color) in DefaultCategories.ALL) {
                ps.setString(1, name)
                ps.setInt(2, type.dbValue)
                ps.setInt(3, color)
                ps.executeUpdate()
            }
        }
    }

    // ---------------------------------------------------------------- 分类

    override fun listCategories(): List<Category> {
        val out = ArrayList<Category>()
        conn.createStatement().use { st ->
            st.executeQuery(
                "SELECT id, name, type, color, builtin, sort_order FROM categories ORDER BY type, sort_order, id"
            ).use { rs ->
                while (rs.next()) out.add(rs.toCategory())
            }
        }
        return out
    }

    override fun addCategory(name: String, type: CategoryType, color: Int): Category {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "分类名不能为空" }
        require(clean.length <= 20) { "分类名不能超过 20 个字" }
        require(findCategory(clean, type) == null) { "同类型下已存在「$clean」" }

        val sortOrder = listCategories().filter { it.type == type }.maxOfOrNull { it.sortOrder }?.plus(1) ?: 0
        val sql = "INSERT INTO categories(name, type, color, builtin, sort_order) VALUES(?, ?, ?, 0, ?)"
        conn.prepareStatement(sql, java.sql.Statement.RETURN_GENERATED_KEYS).use { ps ->
            ps.setString(1, clean)
            ps.setInt(2, type.dbValue)
            ps.setInt(3, color)
            ps.setInt(4, sortOrder)
            ps.executeUpdate()
            ps.generatedKeys.use { keys ->
                val id = if (keys.next()) keys.getLong(1) else 0L
                return Category(id = id, name = clean, type = type, color = color, sortOrder = sortOrder)
            }
        }
    }

    override fun updateCategory(category: Category) {
        val clean = category.name.trim()
        require(clean.isNotEmpty()) { "分类名不能为空" }
        require(clean.length <= 20) { "分类名不能超过 20 个字" }
        val same = findCategory(clean, category.type)
        require(same == null || same.id == category.id) { "同类型下已存在「$clean」" }

        conn.prepareStatement("UPDATE categories SET name = ?, color = ?, sort_order = ? WHERE id = ?").use { ps ->
            ps.setString(1, clean)
            ps.setInt(2, category.color)
            ps.setInt(3, category.sortOrder)
            ps.setLong(4, category.id)
            ps.executeUpdate()
        }
    }

    override fun deleteCategory(id: Long): Boolean {
        val category = categoryById(id) ?: return false
        if (category.builtin) return false
        if (countTransactionsOfCategory(id) > 0) return false
        conn.prepareStatement("DELETE FROM categories WHERE id = ?").use { ps ->
            ps.setLong(1, id)
            ps.executeUpdate()
        }
        return true
    }

    private fun findCategory(name: String, type: CategoryType): Category? =
        conn.prepareStatement(
            "SELECT id, name, type, color, builtin, sort_order FROM categories WHERE name = ? AND type = ?"
        ).use { ps ->
            ps.setString(1, name)
            ps.setInt(2, type.dbValue)
            ps.executeQuery().use { rs -> if (rs.next()) rs.toCategory() else null }
        }

    private fun categoryById(id: Long): Category? =
        conn.prepareStatement(
            "SELECT id, name, type, color, builtin, sort_order FROM categories WHERE id = ?"
        ).use { ps ->
            ps.setLong(1, id)
            ps.executeQuery().use { rs -> if (rs.next()) rs.toCategory() else null }
        }

    private fun countTransactionsOfCategory(id: Long): Int =
        conn.prepareStatement("SELECT COUNT(*) FROM transactions WHERE category_id = ?").use { ps ->
            ps.setLong(1, id)
            ps.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else 0 }
        }

    // ---------------------------------------------------------------- 流水

    override fun listTransactions(month: YearMonth?, keyword: String?): List<Transaction> {
        val where = StringBuilder("1 = 1")
        val args = ArrayList<Any>()
        if (month != null) {
            where.append(" AND substr(t.date, 1, 7) = ?")
            args.add(month.toString())
        }
        if (!keyword.isNullOrBlank()) {
            where.append(" AND (t.note LIKE ? OR c.name LIKE ?)")
            args.add("%$keyword%")
            args.add("%$keyword%")
        }
        val sql = """
            SELECT t.id, t.amount_cents, t.type, t.category_id, c.name, t.note, t.date, t.created_at
            FROM transactions t JOIN categories c ON c.id = t.category_id
            WHERE $where
            ORDER BY t.date DESC, t.created_at DESC
        """.trimIndent()

        val out = ArrayList<Transaction>()
        conn.prepareStatement(sql).use { ps ->
            args.forEachIndexed { index, value -> ps.setObject(index + 1, value) }
            ps.executeQuery().use { rs ->
                while (rs.next()) out.add(rs.toTransaction())
            }
        }
        return out
    }

    override fun getTransaction(id: Long): Transaction? =
        conn.prepareStatement(
            """
            SELECT t.id, t.amount_cents, t.type, t.category_id, c.name, t.note, t.date, t.created_at
            FROM transactions t JOIN categories c ON c.id = t.category_id
            WHERE t.id = ?
            """.trimIndent()
        ).use { ps ->
            ps.setLong(1, id)
            ps.executeQuery().use { rs -> if (rs.next()) rs.toTransaction() else null }
        }

    override fun addTransaction(transaction: Transaction): Long {
        val normalized = validate(transaction)
        val sql = "INSERT INTO transactions(amount_cents, type, category_id, note, date, created_at) VALUES(?, ?, ?, ?, ?, ?)"
        conn.prepareStatement(sql, java.sql.Statement.RETURN_GENERATED_KEYS).use { ps ->
            ps.setLong(1, normalized.amountCents)
            ps.setInt(2, normalized.type.dbValue)
            ps.setLong(3, normalized.categoryId)
            ps.setString(4, normalized.note)
            ps.setString(5, normalized.date.toString())
            ps.setLong(6, normalized.createdAt)
            ps.executeUpdate()
            ps.generatedKeys.use { keys -> return if (keys.next()) keys.getLong(1) else 0L }
        }
    }

    override fun updateTransaction(transaction: Transaction) {
        require(transaction.id > 0) { "缺少记录 id" }
        val normalized = validate(transaction)
        conn.prepareStatement(
            "UPDATE transactions SET amount_cents = ?, type = ?, category_id = ?, note = ?, date = ? WHERE id = ?"
        ).use { ps ->
            ps.setLong(1, normalized.amountCents)
            ps.setInt(2, normalized.type.dbValue)
            ps.setLong(3, normalized.categoryId)
            ps.setString(4, normalized.note)
            ps.setString(5, normalized.date.toString())
            ps.setLong(6, normalized.id)
            ps.executeUpdate()
        }
    }

    override fun deleteTransaction(id: Long) {
        conn.prepareStatement("DELETE FROM transactions WHERE id = ?").use { ps ->
            ps.setLong(1, id)
            ps.executeUpdate()
        }
    }

    private fun validate(transaction: Transaction): Transaction {
        require(transaction.amountCents > 0) { "金额必须大于 0" }
        val category = categoryById(transaction.categoryId)
            ?: throw IllegalArgumentException("分类不存在")
        return transaction.copy(
            type = category.type,
            categoryName = category.name,
            note = transaction.note.trim(),
        )
    }

    // ---------------------------------------------------------------- 统计

    override fun monthlySummary(month: YearMonth): MonthlySummary =
        MonthlyStats.summarize(month, listTransactions(month, null))

    // ---------------------------------------------------------------- CSV

    override fun exportCsv(month: YearMonth?): String = CsvCodec.export(listTransactions(month, null))

    override fun importCsv(text: String): CsvImportResult {
        val parsed = CsvCodec.parse(text)
        val errors = parsed.errors.toMutableList()
        var imported = 0
        conn.autoCommit = false
        try {
            for (row in parsed.rows) {
                val category = findCategory(row.categoryName, row.type)
                    ?: addCategory(row.categoryName, row.type, 0)
                addTransaction(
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
            conn.commit()
        } catch (e: Exception) {
            conn.rollback()
            errors.add("导入中断：${e.message}")
        } finally {
            conn.autoCommit = true
        }
        return CsvImportResult(imported, parsed.rows.size - imported, errors)
    }

    // ---------------------------------------------------------------- 映射

    private fun ResultSet.toCategory() = Category(
        id = getLong("id"),
        name = getString("name"),
        type = CategoryType.fromDb(getInt("type")),
        color = getInt("color"),
        builtin = getInt("builtin") != 0,
        sortOrder = getInt("sort_order"),
    )

    private fun ResultSet.toTransaction() = Transaction(
        id = getLong("id"),
        amountCents = getLong("amount_cents"),
        type = CategoryType.fromDb(getInt("type")),
        categoryId = getLong("category_id"),
        categoryName = getString("name"),
        note = getString("note"),
        date = LocalDate.parse(getString("date")),
        createdAt = getLong("created_at"),
    )

    override fun close() = conn.close()
}
