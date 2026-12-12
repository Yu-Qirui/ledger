package com.ledger.desktop.ui

import com.ledger.core.model.Money
import com.ledger.core.model.Transaction
import java.time.format.DateTimeFormatter
import javax.swing.table.AbstractTableModel

/** 流水表格模型：日期 / 类型 / 分类 / 金额 / 备注 */
class TransactionTableModel : AbstractTableModel() {

    private val items = mutableListOf<Transaction>()

    private val columns = arrayOf("日期", "类型", "分类", "金额", "备注")

    fun submit(list: List<Transaction>) {
        items.clear()
        items.addAll(list)
        fireTableDataChanged()
    }

    fun itemAt(row: Int): Transaction? = items.getOrNull(row)

    override fun getRowCount(): Int = items.size

    override fun getColumnCount(): Int = columns.size

    override fun getColumnName(column: Int): String = columns[column]

    override fun getValueAt(rowIndex: Int, columnIndex: Int): Any {
        val item = items[rowIndex]
        return when (columnIndex) {
            0 -> item.date.format(DAY_FORMAT)
            1 -> item.type.label
            2 -> item.categoryName
            3 -> Money.formatCents(item.amountCents)
            else -> item.note
        }
    }

    companion object {
        private val DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    }
}
