package com.ledger.core.stats

import com.ledger.core.model.CategoryType
import com.ledger.core.model.Transaction
import java.time.YearMonth

/** 饼图里的一块：某个分类在当月支出（或收入）中的金额与占比 */
data class CategorySlice(
    val categoryId: Long,
    val categoryName: String,
    val color: Int,
    val cents: Long,
    /** 0.0 ~ 1.0，仅用于画图，不参与金额计算 */
    val ratio: Double,
)

/** 月度汇总结果 */
data class MonthlySummary(
    val month: YearMonth,
    val incomeCents: Long,
    val expenseCents: Long,
    /** 结余 = 收入 - 支出，可能为负 */
    val balanceCents: Long,
    val incomeSlices: List<CategorySlice>,
    val expenseSlices: List<CategorySlice>,
) {
    val isEmpty: Boolean get() = incomeCents == 0L && expenseCents == 0L
}

/**
 * 月度统计。
 *
 * 纯函数，不碰数据库：Repository 把当月流水查出来后交给这里算，
 * Android 和桌面共用同一套逻辑，保证两端数字一致。
 */
/** 柱状图的一个点：某个月的收入与支出 */
data class TrendPoint(
    val month: YearMonth,
    val incomeCents: Long,
    val expenseCents: Long,
)

object MonthlyStats {

    /**
     * 近 N 个月的收支趋势，供柱状图使用。
     *
     * @param summaries 按月份升序排好的月度汇总
     */
    fun trend(summaries: List<MonthlySummary>): List<TrendPoint> =
        summaries.map { TrendPoint(it.month, it.incomeCents, it.expenseCents) }

    fun summarize(month: YearMonth, transactions: List<Transaction>): MonthlySummary {
        var income = 0L
        var expense = 0L

        // 按分类聚合；LinkedHashMap 保持首次出现顺序，界面展示更稳定
        val incomeGroups = LinkedHashMap<Long, CategoryAccumulator>()
        val expenseGroups = LinkedHashMap<Long, CategoryAccumulator>()

        for (item in transactions) {
            when (item.type) {
                CategoryType.INCOME -> {
                    income += item.amountCents
                    incomeGroups.getOrPut(item.categoryId) {
                        CategoryAccumulator(item.categoryId, item.categoryName)
                    }.add(item.amountCents)
                }
                CategoryType.EXPENSE -> {
                    expense += item.amountCents
                    expenseGroups.getOrPut(item.categoryId) {
                        CategoryAccumulator(item.categoryId, item.categoryName)
                    }.add(item.amountCents)
                }
            }
        }

        return MonthlySummary(
            month = month,
            incomeCents = income,
            expenseCents = expense,
            balanceCents = income - expense,
            incomeSlices = toSlices(incomeGroups, income),
            expenseSlices = toSlices(expenseGroups, expense),
        )
    }

    private fun toSlices(groups: Map<Long, CategoryAccumulator>, total: Long): List<CategorySlice> {
        if (total <= 0L) return emptyList()
        return groups.values
            .map { acc ->
                CategorySlice(
                    categoryId = acc.categoryId,
                    categoryName = acc.name,
                    color = 0,
                    cents = acc.cents,
                    ratio = acc.cents.toDouble() / total.toDouble(),
                )
            }
            // 金额大的排前面，饼图和图例都更好读
            .sortedByDescending { it.cents }
    }

    private class CategoryAccumulator(val categoryId: Long, var name: String) {
        var cents: Long = 0L
        fun add(value: Long) {
            cents += value
        }
    }
}
