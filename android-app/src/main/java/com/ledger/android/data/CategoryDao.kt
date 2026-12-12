package com.ledger.android.data

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.ledger.core.model.Category
import com.ledger.core.model.CategoryType

/** 分类表的读写。只做 SQL，不写业务判断（重名校验、内置保护在 Repository 里） */
class CategoryDao(private val db: SQLiteDatabase) {

    fun list(): List<Category> {
        val out = ArrayList<Category>()
        db.rawQuery(
            "SELECT id, name, type, color, builtin, sort_order FROM categories ORDER BY type, sort_order, id",
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                out.add(
                    Category(
                        id = cursor.getLong(0),
                        name = cursor.getString(1),
                        type = CategoryType.fromDb(cursor.getInt(2)),
                        color = cursor.getInt(3),
                        builtin = cursor.getInt(4) != 0,
                        sortOrder = cursor.getInt(5),
                    )
                )
            }
        }
        return out
    }

    fun listByType(type: CategoryType): List<Category> = list().filter { it.type == type }

    fun get(id: Long): Category? = db.rawQuery(
        "SELECT id, name, type, color, builtin, sort_order FROM categories WHERE id = ?",
        arrayOf(id.toString()),
    ).use { cursor ->
        if (!cursor.moveToFirst()) return null
        Category(
            id = cursor.getLong(0),
            name = cursor.getString(1),
            type = CategoryType.fromDb(cursor.getInt(2)),
            color = cursor.getInt(3),
            builtin = cursor.getInt(4) != 0,
            sortOrder = cursor.getInt(5),
        )
    }

    fun findByName(name: String, type: CategoryType): Category? = db.rawQuery(
        "SELECT id, name, type, color, builtin, sort_order FROM categories WHERE name = ? AND type = ?",
        arrayOf(name, type.dbValue.toString()),
    ).use { cursor ->
        if (!cursor.moveToFirst()) return null
        Category(
            id = cursor.getLong(0),
            name = cursor.getString(1),
            type = CategoryType.fromDb(cursor.getInt(2)),
            color = cursor.getInt(3),
            builtin = cursor.getInt(4) != 0,
            sortOrder = cursor.getInt(5),
        )
    }

    fun insert(category: Category): Long {
        val values = ContentValues().apply {
            put("name", category.name)
            put("type", category.type.dbValue)
            put("color", category.color)
            put("builtin", if (category.builtin) 1 else 0)
            put("sort_order", category.sortOrder)
        }
        return db.insertOrThrow("categories", null, values)
    }

    fun update(category: Category) {
        val values = ContentValues().apply {
            put("name", category.name)
            put("color", category.color)
            put("sort_order", category.sortOrder)
        }
        db.update("categories", values, "id = ?", arrayOf(category.id.toString()))
    }

    fun delete(id: Long) {
        db.delete("categories", "id = ?", arrayOf(id.toString()))
    }

    /** 该分类下是否已有流水 */
    fun hasTransactions(id: Long): Boolean = db.rawQuery(
        "SELECT COUNT(*) FROM transactions WHERE category_id = ?",
        arrayOf(id.toString()),
    ).use { cursor -> cursor.moveToFirst() && cursor.getInt(0) > 0 }
}
