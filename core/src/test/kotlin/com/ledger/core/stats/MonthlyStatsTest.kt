package com.ledger.core.stats

import com.ledger.core.model.CategoryType
import com.ledger.core.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class MonthlyStatsTest {

    private val month = YearMonth.of(2026, 12)

    private fun tx(type: CategoryType, categoryId: Long, name: String, cents: Long, day: Int = 1) =
        Transaction(
            type = type,
            categoryId = categoryId,
            categoryName = name,
            amountCents = cents,
            date = LocalDate.of(2026, 12, day),
        )

    @Test
    fun `空列表汇总为零`() {
        val summary = MonthlyStats.summarize(month, emptyList())
        assertEquals(0L, summary.incomeCents)
        assertEquals(0L, summary.expenseCents)
        assertEquals(0L, summary.balanceCents)
        assertTrue(summary.isEmpty)
        assertTrue(summary.expenseSlices.isEmpty())
    }

    @Test
    fun `收支分别求和`() {
        val summary = MonthlyStats.summarize(
            month,
            listOf(
                tx(CategoryType.EXPENSE, 1, "餐饮", 3000),
                tx(CategoryType.EXPENSE, 1, "餐饮", 2000),
                tx(CategoryType.INCOME, 9, "工资", 1_000_000),
            )
        )
        assertEquals(1_000_000L, summary.incomeCents)
        assertEquals(5000L, summary.expenseCents)
        assertEquals(995_000L, summary.balanceCents)
    }

    @Test
    fun `同分类合并并按金额降序`() {
        val summary = MonthlyStats.summarize(
            month,
            listOf(
                tx(CategoryType.EXPENSE, 1, "餐饮", 1000),
                tx(CategoryType.EXPENSE, 2, "交通", 3000),
                tx(CategoryType.EXPENSE, 1, "餐饮", 500),
            )
        )
        assertEquals(listOf("交通", "餐饮"), summary.expenseSlices.map { it.categoryName })
        assertEquals(3000L, summary.expenseSlices[0].cents)
        assertEquals(1500L, summary.expenseSlices[1].cents)
    }

    @Test
    fun `占比精确到可画图`() {
        val summary = MonthlyStats.summarize(
            month,
            listOf(
                tx(CategoryType.EXPENSE, 1, "餐饮", 2500),
                tx(CategoryType.EXPENSE, 2, "交通", 7500),
            )
        )
        assertEquals(0.25, summary.expenseSlices.first { it.categoryName == "餐饮" }.ratio, 1e-9)
        assertEquals(0.75, summary.expenseSlices.first { it.categoryName == "交通" }.ratio, 1e-9)
    }

    @Test
    fun `收入也有分类占比`() {
        val summary = MonthlyStats.summarize(
            month,
            listOf(tx(CategoryType.INCOME, 9, "工资", 8000), tx(CategoryType.INCOME, 10, "奖金", 2000))
        )
        assertEquals(2, summary.incomeSlices.size)
        assertEquals(0.8, summary.incomeSlices[0].ratio, 1e-9)
    }

    @Test
    fun `支出为负结余`() {
        val summary = MonthlyStats.summarize(month, listOf(tx(CategoryType.EXPENSE, 1, "餐饮", 3553)))
        assertEquals(-3553L, summary.balanceCents)
    }
}
