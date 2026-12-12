package com.ledger.android.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.ledger.core.model.CategoryType
import com.ledger.core.model.DefaultCategories

/**
 * SQLite 建库与升级。
 *
 * 表设计要点：
 * - 金额存 `amount_cents`（分，INTEGER），不用 REAL
 * - 日期存 `date`（TEXT，YYYY-MM-DD），按月查询用 `substr(date, 1, 7)`
 * - `categories(name, type)` 唯一，避免同类型下重名
 * - 外键约束打开，防止删掉仍被引用的分类（业务层也会先检查）
 */
class LedgerDbHelper(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE categories (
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
        db.execSQL(
            """
            CREATE TABLE transactions (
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
        db.execSQL("CREATE INDEX idx_tx_date ON transactions(date)")
        db.execSQL("CREATE INDEX idx_tx_category ON transactions(category_id)")

        seedDefaultCategories(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // 0.x 阶段只有一个版本；后续升级在这里逐版本迁移，禁止直接 DROP
    }

    /** 内置分类：首次启动写入，之后用户可以改名/改色，但不能删除 */
    private fun seedDefaultCategories(db: SQLiteDatabase) {
        for ((name, type, color) in DEFAULT_CATEGORIES) {
            val values = ContentValues().apply {
                put("name", name)
                put("type", type.dbValue)
                put("color", color)
                put("builtin", 1)
            }
            db.insertWithOnConflict("categories", null, values, SQLiteDatabase.CONFLICT_IGNORE)
        }
    }

    companion object {
        const val DB_NAME = "ledger.db"
        const val DB_VERSION = 1

        /** 内置分类定义在 core，桌面端首建库时用同一份 */
        val DEFAULT_CATEGORIES: List<Triple<String, CategoryType, Int>> = DefaultCategories.ALL
    }
}