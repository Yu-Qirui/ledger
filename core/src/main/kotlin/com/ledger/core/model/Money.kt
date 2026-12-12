package com.ledger.core.model

/**
 * 金额工具。
 *
 * 整个项目里金额一律用 **分**（Long）保存和计算，绝不用 Double/Float——
 * 浮点数做加法会出现 0.1 + 0.2 != 0.3 这种误差，记账软件里这是硬伤。
 * 只有在「输入」和「展示」两个边界上才做 元 <-> 分 的转换。
 */
object Money {

    private val INPUT_PATTERN = Regex("""^\d{1,12}([.]\d{1,2})?$""")

    /**
     * 把用户输入的元转成分。
     *
     * 支持 "12"、"12.3"、"12.34"、"1,234.56"（逗号会被忽略）。
     * 非法输入返回 null，由调用方提示用户。
     */
    fun parseYuanToCents(input: String): Long? {
        val text = input.trim().replace(",", "").replace("，", "")
        if (text.isEmpty() || !INPUT_PATTERN.matches(text)) return null
        val parts = text.split('.')
        val yuan = parts[0].toLongOrNull() ?: return null
        val cents = when {
            parts.size == 1 -> 0L
            parts[1].length == 1 -> parts[1].toLong() * 10
            else -> parts[1].toLong()
        }
        if (yuan > MAX_YUAN) return null
        return yuan * 100 + cents
    }

    /** 分转成 "12.34" 这种展示文本（始终两位小数，不带货币符号） */
    fun formatCents(cents: Long): String {
        val negative = cents < 0
        val abs = if (negative) -cents else cents
        val text = "%d.%02d".format(abs / 100, abs % 100)
        return if (negative) "-$text" else text
    }

    /** 分转成带正负号的展示文本，用于结余 */
    fun formatSigned(cents: Long): String {
        val text = formatCents(cents)
        return if (cents > 0) "+$text" else text
    }

    private const val MAX_YUAN = 999_999_999_999L
}
