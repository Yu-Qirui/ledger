package com.ledger.core.model

/** 收支方向。数据库里存 0/1，避免依赖枚举序号顺序。 */
enum class CategoryType(val dbValue: Int, val label: String) {
    EXPENSE(0, "支出"),
    INCOME(1, "收入");

    companion object {
        fun fromDb(value: Int): CategoryType =
            entries.firstOrNull { it.dbValue == value } ?: EXPENSE
    }
}

/**
 * 收支分类。
 *
 * @param builtin 内置分类不允许删除，但允许改名和改颜色
 * @param color   饼图配色（ARGB），0 表示由界面按序分配
 */
data class Category(
    val id: Long = 0L,
    val name: String,
    val type: CategoryType,
    val color: Int = 0,
    val builtin: Boolean = false,
    val sortOrder: Int = 0,
)
