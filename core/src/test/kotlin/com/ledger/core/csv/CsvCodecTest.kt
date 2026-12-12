package com.ledger.core.csv

import com.ledger.core.model.CategoryType
import com.ledger.core.model.Transaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CsvCodecTest {

    private fun tx(
        date: String = "2026-12-12",
        type: CategoryType = CategoryType.EXPENSE,
        category: String = "餐饮",
        cents: Long = 3550,
        note: String = "午饭",
    ) = Transaction(
        type = type,
        categoryId = 1,
        categoryName = category,
        amountCents = cents,
        note = note,
        date = LocalDate.parse(date),
    )

    @Test
    fun `导出包含表头与两列小数`() {
        val csv = CsvCodec.export(listOf(tx()))
        val lines = csv.trim().lines()
        assertEquals("date,type,category,amount,note", lines[0])
        assertEquals("2026-12-12,支出,餐饮,35.50,午饭", lines[1])
    }

    @Test
    fun `往返一致`() {
        val original = listOf(
            tx(note = "带,逗号"),
            tx(type = CategoryType.INCOME, category = "工资", cents = 1_200_000, note = "月薪"),
        )
        val parsed = CsvCodec.parse(CsvCodec.export(original))
        assertEquals(2, parsed.rows.size)
        assertEquals("带,逗号", parsed.rows[0].note)
        assertEquals(CategoryType.INCOME, parsed.rows[1].type)
        assertEquals(1_200_000L, parsed.rows[1].amountCents)
    }

    @Test
    fun `引号与换行按 RFC4180 转义`() {
        val csv = CsvCodec.export(listOf(tx(note = "他说\"你好\"\n第二行")))
        assertTrue(csv.contains("\"他说\"\"你好\"\"\n第二行\""))
        val parsed = CsvCodec.parse(csv)
        assertEquals(1, parsed.rows.size)
        assertEquals("他说\"你好\"\n第二行", parsed.rows[0].note)
    }

    @Test
    fun `兼容英文类型`() {
        val csv = """
            date,type,category,amount,note
            2026-12-01,expense,餐饮,10.00,a
            2026-12-02,income,工资,100.00,b
        """.trimIndent()
        val parsed = CsvCodec.parse(csv)
        assertEquals(2, parsed.rows.size)
        assertEquals(CategoryType.EXPENSE, parsed.rows[0].type)
        assertEquals(CategoryType.INCOME, parsed.rows[1].type)
    }

    @Test
    fun `错误行跳过并记录原因`() {
        val csv = """
            date,type,category,amount,note
            2026-13-01,支出,餐饮,10.00,坏日期
            2026-12-01,支出,餐饮,abc,坏金额
            2026-12-01,啥,餐饮,10.00,坏类型
            2026-12-01,支出,,10.00,空分类
            2026-12-01,支出,餐饮,10.00,正常
        """.trimIndent()
        val parsed = CsvCodec.parse(csv)
        assertEquals(1, parsed.rows.size)
        assertEquals(4, parsed.errors.size)
    }

    @Test
    fun `空行被忽略`() {
        val csv = "date,type,category,amount,note\n\n2026-12-01,支出,餐饮,10.00,a\n\n"
        val parsed = CsvCodec.parse(csv)
        assertEquals(1, parsed.rows.size)
        assertTrue(parsed.errors.isEmpty())
    }
}
