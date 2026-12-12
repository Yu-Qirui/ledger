package com.ledger.desktop.ui

import com.ledger.core.model.Money
import com.ledger.core.model.Transaction
import com.ledger.desktop.i18n.Lang
import com.ledger.desktop.i18n.Str
import javax.swing.table.AbstractTableModel

/** 流水表格模型：日期 / 类型 / 分类 / 金额 / 备注（列名走 i18n） */
class TransactionTableModel : AbstractTableModel() {

    private val items = mutableListOf<Transaction>()

    fun submit(list: List<Transaction>) {
        items.clear()
        items.addAll(list)
        fireTableDataChanged()
    }

    fun itemAt(row: Int): Transaction? = items.getOrNull(row)

    override fun getRowCount(): Int = items.size

    override fun getColumnCount(): Int = 5

    override fun getColumnName(column: Int): String = when (column) {
        0 -> Str.t("col_date")
        1 -> Str.t("col_type")
        2 -> Str.t("col_category")
        3 -> Str.t("col_amount")
        else -> Str.t("col_note")
    }

    override fun getValueAt(rowIndex: Int, columnIndex: Int): Any {
        val item = items[rowIndex]
        return when (columnIndex) {
            0 -> item.date.format(Lang.dateFormatter())
            1 -> if (item.type == com.ledger.core.model.CategoryType.INCOME) Str.t("income") else Str.t("expense")
            2 -> item.categoryName
            3 -> Money.formatCents(item.amountCents)
            else -> item.note.ifBlank { Str.t("no_note") }
        }
    }
}
