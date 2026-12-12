package com.ledger.android.data

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.ledger.core.model.CategoryType
import com.ledger.core.model.Transaction
import java.time.LocalDate

/** 流水表的读写与查询 */
class TransactionDao(private val db: SQLiteDatabase) {

    /**
     * 查询流水，按日期倒序（同一天按创建时间倒序）。
     *
     * @param month   "YYYY-MM"，null 表示全部
     * @param keyword 匹配备注或分类名，空串/null 不过滤
     */
    fun list(month: String?, keyword: String?): List<Transaction> {
        val where = StringBuilder("1 = 1")
        val args = ArrayList<String>()
        if (!month.isNullOrBlank()) {
            where.append(" AND substr(t.date, 1, 7) = ?")
            args.add(month)
        }
        if (!keyword.isNullOrBlank()) {
            where.append(" AND (t.note LIKE ? OR c.name LIKE ?)")
            val like = "%$keyword%"
            args.add(like)
            args.add(like)
        }

        val sql = """
            SELECT t.id, t.amount_cents, t.type, t.category_id, c.name, t.note, t.date, t.created_at
            FROM transactions t
            JOIN categories c ON c.id = t.category_id
            WHERE $where
            ORDER BY t.date DESC, t.created_at DESC
        """.trimIndent()

        val out = ArrayList<Transaction>()
        db.rawQuery(sql, args.toTypedArray()).use { cursor ->
            while (cursor.moveToNext()) {
                out.add(
                    Transaction(
                        id = cursor.getLong(0),
                        amountCents = cursor.getLong(1),
                        type = CategoryType.fromDb(cursor.getInt(2)),
                        categoryId = cursor.getLong(3),
                        categoryName = cursor.getString(4),
                        note = cursor.getString(5),
                        date = LocalDate.parse(cursor.getString(6)),
                        createdAt = cursor.getLong(7),
                    )
                )
            }
        }
        return out
    }

    fun get(id: Long): Transaction? {
        db.rawQuery(
            """
            SELECT t.id, t.amount_cents, t.type, t.category_id, c.name, t.note, t.date, t.created_at
            FROM transactions t JOIN categories c ON c.id = t.category_id
            WHERE t.id = ?
            """.trimIndent(),
            arrayOf(id.toString()),
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return Transaction(
                id = cursor.getLong(0),
                amountCents = cursor.getLong(1),
                type = CategoryType.fromDb(cursor.getInt(2)),
                categoryId = cursor.getLong(3),
                categoryName = cursor.getString(4),
                note = cursor.getString(5),
                date = LocalDate.parse(cursor.getString(6)),
                createdAt = cursor.getLong(7),
            )
        }
    }

    fun insert(transaction: Transaction): Long {
        val values = ContentValues().apply {
            put("amount_cents", transaction.amountCents)
            put("type", transaction.type.dbValue)
            put("category_id", transaction.categoryId)
            put("note", transaction.note)
            put("date", transaction.date.toString())
            put("created_at", transaction.createdAt)
        }
        return db.insertOrThrow("transactions", null, values)
    }

    fun update(transaction: Transaction) {
        val values = ContentValues().apply {
            put("amount_cents", transaction.amountCents)
            put("type", transaction.type.dbValue)
            put("category_id", transaction.categoryId)
            put("note", transaction.note)
            put("date", transaction.date.toString())
        }
        db.update("transactions", values, "id = ?", arrayOf(transaction.id.toString()))
    }

    fun delete(id: Long) {
        db.delete("transactions", "id = ?", arrayOf(id.toString()))
    }
}
