package com.ledger.desktop.ui

import com.ledger.core.model.Money
import com.ledger.core.model.Transaction
import com.ledger.desktop.data.JdbcLedgerRepository
import java.awt.BorderLayout
import java.awt.Dimension
import java.awt.FlowLayout
import java.awt.Font
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.io.File
import java.time.YearMonth
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JFileChooser
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JMenuItem
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JPopupMenu
import javax.swing.JScrollPane
import javax.swing.JTable
import javax.swing.JTextField
import javax.swing.ListSelectionModel
import javax.swing.SwingConstants
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener
import javax.swing.table.DefaultTableCellRenderer

/**
 * 桌面端主窗口。
 *
 * 布局与 Android 端一致：月份 → 汇总 → 饼图 → 搜索 → 列表 → 记一笔。
 * 数据全部通过 [JdbcLedgerRepository] 读写，与 Android 共用 core 的统计逻辑。
 */
class MainFrame(private val repo: JdbcLedgerRepository) : JFrame("简账") {

    private var currentMonth: YearMonth = YearMonth.now()
    private var keyword: String = ""

    private val model = TransactionTableModel()
    private val table = JTable(model)
    private val pie = PieChartPanel()
    private val monthLabel = JLabel("", SwingConstants.CENTER)
    private val incomeLabel = JLabel("0.00")
    private val expenseLabel = JLabel("0.00")
    private val balanceLabel = JLabel("0.00")
    private val statusLabel = JLabel("")

    init {
        defaultCloseOperation = EXIT_ON_CLOSE
        minimumSize = Dimension(760, 560)
        setSize(980, 760)
        setLocationRelativeTo(null)
        contentPane.layout = BorderLayout()
        contentPane.add(buildHeader(), BorderLayout.NORTH)
        contentPane.add(buildTable(), BorderLayout.CENTER)
        contentPane.add(buildFooter(), BorderLayout.SOUTH)
        refresh()
    }

    private fun buildHeader(): JPanel {
        val header = JPanel()
        header.layout = BoxLayout(header, BoxLayout.Y_AXIS)
        header.border = BorderFactory.createEmptyBorder(12, 16, 0, 16)
        header.background = java.awt.Color(0xF7, 0xF7, 0xF9)

        // 第一行：标题 + 操作按钮
        val titleRow = JPanel(BorderLayout()).apply { isOpaque = false }
        val title = JLabel("简账").apply { font = Font("SansSerif", Font.BOLD, 24) }
        titleRow.add(title, BorderLayout.WEST)
        val actions = JPanel(FlowLayout(FlowLayout.RIGHT, 8, 0)).apply { isOpaque = false }
        actions.add(JButton("分类").apply { addActionListener { CategoryDialog(this@MainFrame, repo) { refresh() }.isVisible = true } })
        actions.add(JButton("导入 CSV").apply { addActionListener { importCsv() } })
        actions.add(JButton("导出 CSV").apply { addActionListener { exportCsv() } })
        titleRow.add(actions, BorderLayout.EAST)
        header.add(titleRow)
        header.add(Box.createVerticalStrut(4))

        // 第二行：月份切换 + 搜索
        val monthRow = JPanel(BorderLayout()).apply { isOpaque = false }
        val monthBox = JPanel(FlowLayout(FlowLayout.LEFT, 4, 0)).apply { isOpaque = false }
        monthBox.add(JButton("<").apply {
            preferredSize = Dimension(44, 32)
            margin = java.awt.Insets(0, 0, 0, 0)
            addActionListener { changeMonth(-1) }
        })
        monthLabel.font = Font("SansSerif", Font.PLAIN, 14)
        monthLabel.preferredSize = Dimension(120, 32)
        monthBox.add(monthLabel)
        monthBox.add(JButton(">").apply {
            preferredSize = Dimension(44, 32)
            margin = java.awt.Insets(0, 0, 0, 0)
            addActionListener { changeMonth(1) }
        })
        monthRow.add(monthBox, BorderLayout.WEST)

        val search = JTextField(20).apply { toolTipText = "搜索备注或分类" }
        search.document.addDocumentListener(object : DocumentListener {
            override fun insertUpdate(e: DocumentEvent?) = apply()
            override fun removeUpdate(e: DocumentEvent?) = apply()
            override fun changedUpdate(e: DocumentEvent?) = apply()
            fun apply() {
                keyword = search.text.trim()
                refresh()
            }
        })
        val searchBox = JPanel(FlowLayout(FlowLayout.RIGHT, 0, 0)).apply {
            isOpaque = false
            add(search)
        }
        monthRow.add(searchBox, BorderLayout.EAST)
        header.add(monthRow)
        header.add(Box.createVerticalStrut(8))

        // 第三行：汇总
        val summary = JPanel(FlowLayout(FlowLayout.LEFT, 32, 0)).apply {
            isOpaque = false
            addJLabeled("收入", incomeLabel, java.awt.Color(0x2E, 0x7D, 0x5B))
            addJLabeled("支出", expenseLabel, java.awt.Color(0xB3, 0x40, 0x3A))
            addJLabeled("结余", balanceLabel, java.awt.Color(0x1B, 0x1B, 0x1F))
        }
        header.add(summary)
        header.add(Box.createVerticalStrut(4))
        header.add(pie)
        header.add(Box.createVerticalStrut(8))
        return header
    }

    private fun JPanel.addJLabeled(name: String, value: JLabel, color: java.awt.Color) {
        val box = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            isOpaque = false
            add(JLabel(name).apply {
                font = Font("SansSerif", Font.PLAIN, 11)
                foreground = java.awt.Color(0x6B, 0x6B, 0x72)
            })
            value.font = Font("SansSerif", Font.BOLD, 20)
            value.foreground = color
            add(value)
        }
        add(box)
    }

    private fun buildTable(): JPanel {
        table.rowHeight = 30
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION)
        table.setDefaultRenderer(Any::class.java, DefaultTableCellRenderer())
        table.columnModel.getColumn(3).apply {
            cellRenderer = object : DefaultTableCellRenderer() {
                override fun getTableCellRendererComponent(
                    table: JTable?, value: Any?, isSelected: Boolean, hasFocus: Boolean, row: Int, column: Int,
                ): java.awt.Component {
                    val c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column)
                    horizontalAlignment = SwingConstants.RIGHT
                    return c
                }
            }
            preferredWidth = 90
        }
        table.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                if (e.clickCount == 2) editSelected()
            }

            override fun mousePressed(e: MouseEvent) = maybePopup(e)
            override fun mouseReleased(e: MouseEvent) = maybePopup(e)
        })

        val wrapper = JPanel(BorderLayout())
        wrapper.border = BorderFactory.createEmptyBorder(0, 16, 8, 16)
        wrapper.add(JScrollPane(table), BorderLayout.CENTER)
        return wrapper
    }

    private fun maybePopup(e: MouseEvent) {
        if (!e.isPopupTrigger) return
        val row = table.rowAtPoint(e.point)
        if (row < 0) return
        table.setRowSelectionInterval(row, row)
        JPopupMenu().apply {
            add(JMenuItem("编辑").apply { addActionListener { editSelected() } })
            add(JMenuItem("删除").apply { addActionListener { deleteSelected() } })
        }.show(table, e.x, e.y)
    }

    private fun buildFooter(): JPanel {
        val footer = JPanel(BorderLayout())
        footer.border = BorderFactory.createEmptyBorder(0, 16, 12, 16)
        statusLabel.foreground = java.awt.Color(0x6B, 0x6B, 0x72)
        footer.add(statusLabel, BorderLayout.WEST)
        footer.add(JButton("记一笔").apply {
            preferredSize = Dimension(120, 40)
            addActionListener {
                TransactionDialog(this@MainFrame, repo, null, currentMonth.atDay(1)) { refresh() }.isVisible = true
            }
        }, BorderLayout.EAST)
        return footer
    }

    private fun changeMonth(delta: Long) {
        currentMonth = currentMonth.plusMonths(delta)
        refresh()
    }

    fun refresh() {
        val list = repo.listTransactions(currentMonth, keyword)
        val summary = repo.monthlySummary(currentMonth)
        model.submit(list)
        monthLabel.text = "${currentMonth.year}年${currentMonth.monthValue}月"
        incomeLabel.text = Money.formatCents(summary.incomeCents)
        expenseLabel.text = Money.formatCents(summary.expenseCents)
        balanceLabel.text = Money.formatSigned(summary.balanceCents)
        pie.setSlices(summary.expenseSlices)
        statusLabel.text = "共 ${list.size} 条记录"
    }

    private fun selectedTransaction(): Transaction? {
        val row = table.selectedRow
        if (row < 0) return null
        return model.itemAt(table.convertRowIndexToModel(row))
    }

    private fun editSelected() {
        val item = selectedTransaction() ?: return
        TransactionDialog(this, repo, item, currentMonth.atDay(1)) { refresh() }.isVisible = true
    }

    private fun deleteSelected() {
        val item = selectedTransaction() ?: return
        if (JOptionPane.showConfirmDialog(this, "删除这条记录？", "确认",
                JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
            repo.deleteTransaction(item.id)
            refresh()
        }
    }

    private fun exportCsv() {
        val chooser = JFileChooser().apply {
            dialogTitle = "导出 CSV"
            selectedFile = File("ledger-${currentMonth}.csv")
        }
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return
        val file = chooser.selectedFile
        runCatching {
            // 带 BOM，Excel 打开中文不乱码
            file.writeText("\uFEFF" + repo.exportCsv(currentMonth), Charsets.UTF_8)
        }.onSuccess {
            JOptionPane.showMessageDialog(this, "已导出到\n${file.absolutePath}", "完成", JOptionPane.INFORMATION_MESSAGE)
        }.onFailure {
            JOptionPane.showMessageDialog(this, it.message ?: "导出失败", "错误", JOptionPane.ERROR_MESSAGE)
        }
    }

    private fun importCsv() {
        val chooser = JFileChooser().apply { dialogTitle = "导入 CSV" }
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return
        val file = chooser.selectedFile
        val result = runCatching {
            repo.importCsv(file.readText(Charsets.UTF_8).removePrefix("\uFEFF"))
        }.getOrElse {
            JOptionPane.showMessageDialog(this, it.message ?: "导入失败", "错误", JOptionPane.ERROR_MESSAGE)
            return
        }
        val detail = if (result.errors.isEmpty()) {
            "成功 ${result.imported} 条，跳过 ${result.skipped} 条"
        } else {
            "成功 ${result.imported} 条，跳过 ${result.skipped} 条\n\n" +
                result.errors.take(8).joinToString("\n")
        }
        JOptionPane.showMessageDialog(this, detail, "导入结果", JOptionPane.INFORMATION_MESSAGE)
        refresh()
    }
}
