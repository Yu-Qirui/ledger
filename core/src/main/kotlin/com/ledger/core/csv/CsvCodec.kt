package com.ledger.core.csv

import com.ledger.core.model.CategoryType
import com.ledger.core.model.Money
import com.ledger.core.model.Transaction
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** CSV 里的一行（已解析、已校验） */
data class CsvRow(
    val date: LocalDate,
    val type: CategoryType,
    val categoryName: String,
    val amountCents: Long,
    val note: String,
)

data class CsvImportResult(
    val imported: Int,
    val skipped: Int,
    val errors: List<String>,
)

/**
 * CSV 备份格式。
 *
 * 表头固定为 `date,type,category,amount,note`：
 * - date     `YYYY-MM-DD`
 * - type     `支出` / `收入`（导入时也接受 expense / income）
 * - amount   元，两位小数，如 `12.34`
 * - note     可能包含逗号、引号、换行，按 RFC 4180 转义
 *
 * 选择 CSV 而不是自定义 JSON：用户能直接用 Excel / Numbers 打开检查，
 * 出问题也能手工改。这是「离线、数据属于用户」的一部分。
 */
object CsvCodec {

    const val HEADER = "date,type,category,amount,note"

    fun export(transactions: List<Transaction>): String {
        val sb = StringBuilder()
        sb.append(HEADER).append('\n')
        for (item in transactions) {
            sb.append(item.date.toString()).append(',')
                .append(escape(item.type.label)).append(',')
                .append(escape(item.categoryName)).append(',')
                .append(Money.formatCents(item.amountCents)).append(',')
                .append(escape(item.note))
                .append('\n')
        }
        return sb.toString()
    }

    fun parse(text: String): CsvParseResult {
        val rows = mutableListOf<CsvRow>()
        val errors = mutableListOf<String>()
        var lineNo = 0

        for (rawLine in splitRecords(text)) {
            lineNo++
            val line = rawLine.trimEnd('\r')
            if (line.isBlank()) continue
            if (lineNo == 1 && line.trim().startsWith("date", ignoreCase = true)) continue // 表头

            val fields = splitFields(line)
            if (fields.size < 5) {
                errors.add("第 $lineNo 行：字段不足（需要 5 列）")
                continue
            }
            val date = try {
                LocalDate.parse(fields[0].trim())
            } catch (e: DateTimeParseException) {
                errors.add("第 $lineNo 行：日期格式错误「${fields[0]}」")
                continue
            }
            val type = parseType(fields[1].trim())
            if (type == null) {
                errors.add("第 $lineNo 行：收支类型错误「${fields[1]}」")
                continue
            }
            val amount = Money.parseYuanToCents(fields[3])
            if (amount == null || amount <= 0) {
                errors.add("第 $lineNo 行：金额错误「${fields[3]}」")
                continue
            }
            val category = fields[2].trim()
            if (category.isEmpty()) {
                errors.add("第 $lineNo 行：分类为空")
                continue
            }
            rows.add(CsvRow(date, type, category, amount, fields[4]))
        }
        return CsvParseResult(rows, errors)
    }

    data class CsvParseResult(val rows: List<CsvRow>, val errors: List<String>)

    // ---------------------------------------------------------------- 解析细节

    private fun parseType(text: String): CategoryType? = when (text.lowercase()) {
        "支出", "expense", "out" -> CategoryType.EXPENSE
        "收入", "income", "in" -> CategoryType.INCOME
        else -> null
    }

    /**
     * 按 RFC 4180 切分字段：支持双引号包裹、字段内逗号、两个双引号表示一个双引号。
     */
    private fun splitFields(line: String): List<String> {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                inQuotes && c == '"' && i + 1 < line.length && line[i + 1] == '"' -> {
                    current.append('"'); i++
                }
                c == '"' -> inQuotes = !inQuotes
                c == ',' && !inQuotes -> {
                    out.add(current.toString()); current.clear()
                }
                else -> current.append(c)
            }
            i++
        }
        out.add(current.toString())
        return out
    }

    /** 允许字段里带换行：引号内的 \n 不作为记录分隔符 */
    private fun splitRecords(text: String): List<String> {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (c in text) {
            when {
                c == '"' -> { inQuotes = !inQuotes; current.append(c) }
                c == '\n' && !inQuotes -> { out.add(current.toString()); current.clear() }
                else -> current.append(c)
            }
        }
        if (current.isNotEmpty()) out.add(current.toString())
        return out
    }

    private fun escape(field: String): String {
        val needsQuote = field.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuote) "\"${field.replace("\"", "\"\"")}\"" else field
    }
}
