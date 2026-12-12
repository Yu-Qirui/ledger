package com.ledger.desktop.ui

import com.ledger.core.model.Category
import com.ledger.core.model.CategoryType
import com.ledger.core.model.Money
import com.ledger.core.model.Transaction
import com.ledger.desktop.data.JdbcLedgerRepository
import java.awt.BorderLayout
import java.awt.Frame
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.Insets
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.swing.BorderFactory
import javax.swing.DefaultComboBoxModel
import javax.swing.JButton
import javax.swing.JComboBox
import javax.swing.JDialog
import javax.swing.JLabel
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JTextField

/** 新增 / 编辑流水的对话框 */
class TransactionDialog(
    owner: Frame,
    private val repo: JdbcLedgerRepository,
    private val existing: Transaction?,
    private val defaultDate: LocalDate,
    private val onSaved: () -> Unit,
) : JDialog(owner, if (existing == null) "记一笔" else "编辑记录", true) {

    private val typeBox = JComboBox(arrayOf(CategoryType.EXPENSE, CategoryType.INCOME))
    private val amountField = JTextField(12)
    private val categoryBox = JComboBox<Category>()
    private val dateField = JTextField(10)
    private val noteField = JTextField(20)

    init {
        val form = JPanel(GridBagLayout())
        form.border = BorderFactory.createEmptyBorder(16, 16, 8, 16)
        val gbc = GridBagConstraints().apply {
            insets = Insets(4, 4, 4, 4)
            anchor = GridBagConstraints.WEST
        }

        fun row(label: String, component: java.awt.Component) {
            gbc.gridx = 0; gbc.gridy++; gbc.weightx = 0.0; gbc.fill = GridBagConstraints.NONE
            form.add(JLabel(label), gbc)
            gbc.gridx = 1; gbc.weightx = 1.0; gbc.fill = GridBagConstraints.HORIZONTAL
            form.add(component, gbc)
        }

        row("类型", typeBox)
        row("金额", amountField)
        row("分类", categoryBox)
        row("日期", dateField)
        row("备注", noteField)

        typeBox.addActionListener { reloadCategories() }
        typeBox.selectedItem = existing?.type ?: CategoryType.EXPENSE
        dateField.text = (existing?.date ?: defaultDate).format(DateTimeFormatter.ISO_LOCAL_DATE)
        existing?.let {
            amountField.text = Money.formatCents(it.amountCents)
            noteField.text = it.note
        }
        reloadCategories()
        existing?.let { item ->
            val list = categoryBox.model
            for (i in 0 until list.size) {
                if (list.getElementAt(i).id == item.categoryId) {
                    categoryBox.selectedIndex = i
                    break
                }
            }
        }

        val buttons = JPanel().apply {
            add(JButton("保存").apply { addActionListener { save() } })
            if (existing != null) {
                add(JButton("删除").apply {
                    addActionListener {
                        if (JOptionPane.showConfirmDialog(this@TransactionDialog, "删除这条记录？", "确认",
                                JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                            repo.deleteTransaction(existing.id)
                            onSaved(); dispose()
                        }
                    }
                })
            }
            add(JButton("取消").apply { addActionListener { dispose() } })
        }

        contentPane.add(form, BorderLayout.CENTER)
        contentPane.add(buttons, BorderLayout.SOUTH)
        pack()
        setLocationRelativeTo(owner)
        defaultCloseOperation = DISPOSE_ON_CLOSE
    }

    private fun reloadCategories() {
        val type = typeBox.selectedItem as CategoryType
        val list = repo.listCategories().filter { it.type == type }
        categoryBox.model = DefaultComboBoxModel(list.toTypedArray())
        categoryBox.renderer = javax.swing.DefaultListCellRenderer().let { base ->
            object : javax.swing.DefaultListCellRenderer() {
                override fun getListCellRendererComponent(
                    list: javax.swing.JList<*>?, value: Any?, index: Int, selected: Boolean, cellHasFocus: Boolean,
                ): java.awt.Component {
                    return super.getListCellRendererComponent(list, (value as? Category)?.name ?: "", index, selected, cellHasFocus)
                }
            }
        }
    }

    private fun save() {
        val amount = Money.parseYuanToCents(amountField.text)
        if (amount == null || amount <= 0) {
            JOptionPane.showMessageDialog(this, "请输入正确的金额", "提示", JOptionPane.WARNING_MESSAGE)
            return
        }
        val category = categoryBox.selectedItem as? Category
        if (category == null) {
            JOptionPane.showMessageDialog(this, "请先添加分类", "提示", JOptionPane.WARNING_MESSAGE)
            return
        }
        val date = runCatching { LocalDate.parse(dateField.text.trim()) }.getOrNull()
        if (date == null) {
            JOptionPane.showMessageDialog(this, "日期格式应为 YYYY-MM-DD", "提示", JOptionPane.WARNING_MESSAGE)
            return
        }
        val record = Transaction(
            id = existing?.id ?: 0L,
            type = typeBox.selectedItem as CategoryType,
            categoryId = category.id,
            categoryName = category.name,
            amountCents = amount,
            note = noteField.text.trim(),
            date = date,
            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
        )
        runCatching {
            if (existing == null) repo.addTransaction(record) else repo.updateTransaction(record)
        }.onFailure {
            JOptionPane.showMessageDialog(this, it.message ?: "保存失败", "错误", JOptionPane.ERROR_MESSAGE)
            return
        }
        onSaved()
        dispose()
    }
}
