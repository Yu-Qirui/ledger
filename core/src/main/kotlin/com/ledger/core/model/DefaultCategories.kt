package com.ledger.core.model

/**
 * 内置分类。
 *
 * 放在 core 里而不是 Android 模块，是为了让桌面端首次建库时写入完全相同的分类，
 * 保证两端账本可以直接互相导入导出。
 *
 * 结构：(名称, 类型, 饼图颜色 ARGB)
 */
object DefaultCategories {

    val ALL: List<Triple<String, CategoryType, Int>> = listOf(
        Triple("餐饮", CategoryType.EXPENSE, 0xFFE57373.toInt()),
        Triple("交通", CategoryType.EXPENSE, 0xFF64B5F6.toInt()),
        Triple("购物", CategoryType.EXPENSE, 0xFFBA68C8.toInt()),
        Triple("居住", CategoryType.EXPENSE, 0xFF4DB6AC.toInt()),
        Triple("娱乐", CategoryType.EXPENSE, 0xFFFFB74D.toInt()),
        Triple("医疗", CategoryType.EXPENSE, 0xFFAED581.toInt()),
        Triple("教育", CategoryType.EXPENSE, 0xFF7986CB.toInt()),
        Triple("其他", CategoryType.EXPENSE, 0xFF90A4AE.toInt()),
        Triple("工资", CategoryType.INCOME, 0xFF81C784.toInt()),
        Triple("奖金", CategoryType.INCOME, 0xFF4DD0E1.toInt()),
        Triple("理财", CategoryType.INCOME, 0xFFF06292.toInt()),
        Triple("其他收入", CategoryType.INCOME, 0xFFA1887F.toInt()),
    )
}
