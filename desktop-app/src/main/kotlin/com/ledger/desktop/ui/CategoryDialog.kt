package com.ledger.desktop.ui

import com.ledger.core.model.Category
import com.ledger.core.model.CategoryType
import com.ledger.desktop.data.JdbcLedgerRepository
import java.awt.BorderLayout
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Frame
import javax.swing.BorderFactory
import javax.swing.DefaultListModel
import javax.swing.JButton
import javax.swing.JComboBox
import javax.swing.JDialog
import javax.swing.JLabel
import javax.swing.JList
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTextField

/** 分类管理：新增、改名、删除（内置分类与有流水的分类由 Repository 拒绝删除） */
class CategoryDialog(
    owner: Frame,
    private val repo: JdbcLedgerRepository,
    private val onChanged: () -> Unit,
) : JDialog(owner, "分类管理", true) {

    private val listModel = DefaultListModel<String>()
    private val list = JList(listModel)
    private val categories = mutableListOf<Category>()

    init {
        list.border = BorderFactory.createEmptyBorder(4, 4, 4, 4)
        val center = JScrollPane(list)
        center.preferredSize = Dimension(320, 360)
        center.border = BorderFactory.createEmptyBorder(12, 12, 0, 12)

        val buttons = JPanel(FlowLayout(FlowLayout.RIGHT)).apply {
            border = BorderFactory.createEmptyBorder(0, 12, 12, 12)
            add(JButton("新增").apply { addActionListener { addCategory() } })
            add(JButton("改名").apply { addActionListener { renameCategory() } })
            add(JButton("删除").apply { addActionListener { deleteCategory() } })
            add(JButton("关闭").apply { addActionListener { dispose() } })
        }

        contentPane.add(center, BorderLayout.CENTER)
        contentPane.add(buttons, BorderLayout.SOUTH)
        refresh()
        pack()
        setLocationRelativeTo(owner)
        defaultCloseOperation = DISPOSE_ON_CLOSE
    }

    private fun refresh() {
        categories.clear()
        categories.addAll(repo.listCategories())
        listModel.clear()
        for (item in categories) {
            listModel.addElement("${item.name}    (${item.type.label}${if (item.builtin) " · 内置" else ""})")
        }
    }

    private fun selected(): Category? {
        val index = list.selectedIndex
        return categories.getOrNull(index)
    }

    private fun addCategory() {
        val nameField = JTextField(12)
        val typeBox = JComboBox(arrayOf(CategoryType.EXPENSE, CategoryType.INCOME))
        val panel = JPanel().apply {
            layout = javax.swing.BoxLayout(this, javax.swing.BoxLayout.Y_AXIS)
            add(JLabel("名称"))
            add(nameField)
            add(JLabel("类型"))
            add(typeBox)
        }
        if (JOptionPane.showConfirmDialog(this, panel, "新增分类", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return
        runCatching {
            repo.addCategory(nameField.text, typeBox.selectedItem as CategoryType)
        }.onFailure {
            JOptionPane.showMessageDialog(this, it.message ?: "新增失败", "错误", JOptionPane.ERROR_MESSAGE)
            return
        }
        refresh(); onChanged()
    }

    private fun renameCategory() {
        val item = selected() ?: return
        val name = JOptionPane.showInputDialog(this, "新的名称", item.name) ?: return
        runCatching { repo.updateCategory(item.copy(name = name)) }.onFailure {
            JOptionPane.showMessageDialog(this, it.message ?: "改名失败", "错误", JOptionPane.ERROR_MESSAGE)
            return
        }
        refresh(); onChanged()
    }

    private fun deleteCategory() {
        val item = selected() ?: return
        if (JOptionPane.showConfirmDialog(this, "删除分类「${item.name}」？", "确认",
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return
        val deleted = repo.deleteCategory(item.id)
        if (!deleted) {
            val reason = when {
                item.builtin -> "内置分类不能删除"
                else -> "该分类下还有记录，不能删除"
            }
            JOptionPane.showMessageDialog(this, reason, "提示", JOptionPane.WARNING_MESSAGE)
        }
        refresh(); onChanged()
    }
}
