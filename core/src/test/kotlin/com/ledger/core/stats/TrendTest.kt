package com.ledger.core.stats

import com.ledger.core.model.CategoryType
import com.ledger.core.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class TrendTest {

    private fun summary(month: YearMonth, income: Long, expense: Long): MonthlySummary =
        MonthlyStats.summarize(
            month,
            listOf(
                Transaction(
                    type = CategoryType.INCOME,
                    categoryId = 1,
                    categoryName = "工资",
                    amountCents = income,
                    date = month.atDay(1),
                ),
                Transaction(
                    type = CategoryType.EXPENSE,
                    categoryId = 2,
                    categoryName = "餐饮",
                    amountCents = expense,
                    date = month.atDay(1),
                ),
            ).filter { it.amountCents > 0 },
        )

    @Test
    fun `趋势保留输入顺序与收支`() {
        val months = listOf(
            YearMonth.of(2026, 10),
            YearMonth.of(2026, 11),
            YearMonth.of(2026, 12),
        )
        val summaries = listOf(
            summary(months[0], 8000, 1000),
            summary(months[1], 0, 2000),
            summary(months[2], 12000, 500),
        )
        val points = MonthlyStats.trend(summaries)
        assertEquals(3, points.size)
        assertEquals(months[0], points[0].month)
        assertEquals(8000, points[0].incomeCents)
        assertEquals(1000, points[0].expenseCents)
        assertEquals(0, points[1].incomeCents)
        assertEquals(2000, points[1].expenseCents)
        assertEquals(12000, points[2].incomeCents)
        assertEquals(500, points[2].expenseCents)
    }

    @Test
    fun `空列表返回空趋势`() {
        assertEquals(0, MonthlyStats.trend(emptyList()).size)
    }
}
