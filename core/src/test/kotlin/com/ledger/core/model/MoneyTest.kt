package com.ledger.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {

    @Test
    fun `整数元解析`() {
        assertEquals(1200L, Money.parseYuanToCents("12"))
    }

    @Test
    fun `一位小数按角补齐`() {
        assertEquals(1230L, Money.parseYuanToCents("12.3"))
    }

    @Test
    fun `两位小数`() {
        assertEquals(1234L, Money.parseYuanToCents("12.34"))
    }

    @Test
    fun `千分位逗号被忽略`() {
        assertEquals(123456L, Money.parseYuanToCents("1,234.56"))
    }

    @Test
    fun `中文逗号也被忽略`() {
        assertEquals(123456L, Money.parseYuanToCents("1，234.56"))
    }

    @Test
    fun `小数超过两位拒绝`() {
        assertNull(Money.parseYuanToCents("1.234"))
    }

    @Test
    fun `空串与字母拒绝`() {
        assertNull(Money.parseYuanToCents(""))
        assertNull(Money.parseYuanToCents("abc"))
        assertNull(Money.parseYuanToCents("12a"))
    }

    @Test
    fun `负数拒绝（方向由 type 决定）`() {
        assertNull(Money.parseYuanToCents("-5"))
    }

    @Test
    fun `格式化补足两位小数`() {
        assertEquals("12.00", Money.formatCents(1200))
        assertEquals("0.05", Money.formatCents(5))
        assertEquals("0.00", Money.formatCents(0))
    }

    @Test
    fun `格式化负数`() {
        assertEquals("-35.53", Money.formatCents(-3553))
        assertEquals("-0.05", Money.formatCents(-5))
    }

    @Test
    fun `带符号格式化`() {
        assertEquals("+11958.00", Money.formatSigned(1195800))
        assertEquals("-35.53", Money.formatSigned(-3553))
        assertEquals("0.00", Money.formatSigned(0))
    }
}
