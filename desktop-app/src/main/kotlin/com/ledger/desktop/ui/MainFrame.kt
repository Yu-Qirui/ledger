package com.ledger.desktop.ui

import com.ledger.core.model.Money
import com.ledger.core.model.Transaction
import com.ledger.core.stats.MonthlyStats
import com.ledger.desktop.data.JdbcLedgerRepository
import com.ledger.desktop.i18n.Lang
import com.ledger.desktop.i18n.Str
import java.awt.BorderLayout
import java.awt.CardLayout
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
import javax.swing.ImageIcon
import javax.swing.JButton
import javax.swing.JDialog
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
import javax.swing.JTextArea
import javax.swing.ListSelectionModel
import javax.swing.SwingConstants
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener
import javax.swing.table.DefaultTableCellRenderer

/**
 * 桌面端主窗口。
 *
 * 布局与 Android 端一致：月份 → 汇总 → 图表（饼图/柱状图可切换）→ 搜索 → 列表 → 记一笔。
 * 所有文案走 [Str]，支持中文 / English 切换（切换后重建窗口）。
 */
class MainFrame(private val repo: JdbcLedgerRepository) : JFrame() {

    private var currentMonth: YearMonth = YearMonth.now()
    private var keyword: String = ""

    private val model = TransactionTableModel()
    private val table = JTable(model)
    private val pie = PieChartPanel()
    private val bar = BarChartPanel()
    private val cards = JPanel(CardLayout())
    private val chartToggle = JButton(Str.t("bar"))
    private val monthLabel = JLabel("", SwingConstants.CENTER)
    private val incomeLabel = JLabel("0.00")
    private val expenseLabel = JLabel("0.00")
    private val balanceLabel = JLabel("0.00")
    private val statusLabel = JLabel("")

    init {
        title = Str.t("app_title")
        defaultCloseOperation = EXIT_ON_CLOSE
        minimumSize = Dimension(780, 600)
        setSize(1000, 800)
        setLocationRelativeTo(null)
        contentPane.layout = BorderLayout()
        val center = JPanel(BorderLayout()).apply {
            add(buildCharts(), BorderLayout.NORTH)
            add(buildTable(), BorderLayout.CENTER)
        }
        contentPane.add(buildHeader(), BorderLayout.NORTH)
        contentPane.add(center, BorderLayout.CENTER)
        contentPane.add(buildFooter(), BorderLayout.SOUTH)
        refresh()
    }

    private fun buildHeader(): JPanel {
        val header = JPanel()
        header.layout = BoxLayout(header, BoxLayout.Y_AXIS)
        header.border = BorderFactory.createEmptyBorder(12, 16, 0, 16)
        header.background = java.awt.Color(0xF7, 0xF7, 0xF9)

        // 第一行：标题 + 操作
        val titleRow = JPanel(BorderLayout()).apply { isOpaque = false }
        titleRow.add(JLabel(Str.t("app_title")).apply { font = Font("SansSerif", Font.BOLD, 24) }, BorderLayout.WEST)

        val actions = JPanel(FlowLayout(FlowLayout.RIGHT, 8, 0)).apply { isOpaque = false }
        actions.add(JButton(Str.t("categories")).apply { addActionListener { CategoryDialog(this@MainFrame, repo) { refresh() }.isVisible = true } })
        actions.add(JButton(Str.t("import_csv")).apply { addActionListener { importCsv() } })
        actions.add(JButton(Str.t("export_csv")).apply { addActionListener { exportCsv() } })
        actions.add(JButton(Str.t("donate")).apply { addActionListener { showDonateDialog() } })
        actions.add(JButton(Str.t("language")).apply { addActionListener { chooseLanguage() } })
        titleRow.add(actions, BorderLayout.EAST)
        header.add(titleRow)
        header.add(Box.createVerticalStrut(4))

        // 第二行：月份 + 搜索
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

        val search = JTextField(20).apply { toolTipText = Str.t("search_hint") }
        search.document.addDocumentListener(object : DocumentListener {
            override fun insertUpdate(e: DocumentEvent?) = apply()
            override fun removeUpdate(e: DocumentEvent?) = apply()
            override fun changedUpdate(e: DocumentEvent?) = apply()
            fun apply() {
                keyword = search.text.trim()
                refresh()
            }
        })
        monthRow.add(JPanel(FlowLayout(FlowLayout.RIGHT, 0, 0)).apply {
            isOpaque = false
            add(search)
        }, BorderLayout.EAST)
        header.add(monthRow)
        header.add(Box.createVerticalStrut(8))

        // 第三行：汇总
        val summary = JPanel(FlowLayout(FlowLayout.LEFT, 32, 0)).apply {
            isOpaque = false
            addLabeled(Str.t("income"), incomeLabel, java.awt.Color(0x2E, 0x7D, 0x5B))
            addLabeled(Str.t("expense"), expenseLabel, java.awt.Color(0xB3, 0x40, 0x3A))
            addLabeled(Str.t("balance"), balanceLabel, java.awt.Color(0x1B, 0x1B, 0x1F))
        }
        header.add(summary)
        header.add(Box.createVerticalStrut(4))

        return header
    }

    /**
     * 图表区：固定高度，独立于表格，避免表格/滚动条盖住图表。
     */
    private fun buildCharts(): JPanel {
        cards.isOpaque = false
        cards.add(pie, "pie")
        cards.add(bar, "bar")
        chartToggle.addActionListener { toggleChart() }
        val toggleRow = JPanel(FlowLayout(FlowLayout.RIGHT, 0, 0)).apply {
            isOpaque = false
            add(chartToggle)
        }
        return JPanel(BorderLayout()).apply {
            isOpaque = false
            preferredSize = java.awt.Dimension(0, 240)
            minimumSize = java.awt.Dimension(0, 240)
            border = BorderFactory.createEmptyBorder(0, 16, 4, 16)
            add(toggleRow, BorderLayout.NORTH)
            add(cards, BorderLayout.CENTER)
        }
    }

    private fun JPanel.addLabeled(name: String, value: JLabel, color: java.awt.Color) {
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
            add(JMenuItem(Str.t("edit")).apply { addActionListener { editSelected() } })
            add(JMenuItem(Str.t("delete")).apply { addActionListener { deleteSelected() } })
        }.show(table, e.x, e.y)
    }

    private fun buildFooter(): JPanel {
        val footer = JPanel(BorderLayout())
        footer.border = BorderFactory.createEmptyBorder(0, 16, 12, 16)
        statusLabel.foreground = java.awt.Color(0x6B, 0x6B, 0x72)
        footer.add(statusLabel, BorderLayout.WEST)
        footer.add(JButton(Str.t("add_record")).apply {
            preferredSize = Dimension(120, 40)
            addActionListener {
                TransactionDialog(this@MainFrame, repo, null, currentMonth.atDay(1)) { refresh() }.isVisible = true
            }
        }, BorderLayout.EAST)
        return footer
    }

    /** 供截图/脚本直接切到柱状图 */
    fun showBarChart() {
        (cards.layout as CardLayout).show(cards, "bar")
        chartToggle.text = Str.t("pie")
    }

    private fun toggleChart() {
        val layout = cards.layout as CardLayout
        if (chartToggle.text == Str.t("pie")) {
            layout.show(cards, "pie")
            chartToggle.text = Str.t("bar")
        } else {
            layout.show(cards, "bar")
            chartToggle.text = Str.t("pie")
        }
    }

    private fun changeMonth(delta: Long) {
        currentMonth = currentMonth.plusMonths(delta)
        refresh()
    }

    fun refresh() {
        val list = repo.listTransactions(currentMonth, keyword)
        val summary = repo.monthlySummary(currentMonth)
        val trend = MonthlyStats.trend(
            (5 downTo 0).map { repo.monthlySummary(currentMonth.minusMonths(it.toLong())) }
        )
        model.submit(list)
        monthLabel.text = currentMonth.format(Lang.monthFormatter())
        incomeLabel.text = Money.formatCents(summary.incomeCents)
        expenseLabel.text = Money.formatCents(summary.expenseCents)
        balanceLabel.text = Money.formatSigned(summary.balanceCents)
        pie.setData(summary.expenseSlices, summary.incomeSlices)
        bar.setData(trend)
        statusLabel.text = Str.f("status_count", list.size)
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
        if (JOptionPane.showConfirmDialog(this, Str.t("delete_confirm"), Str.t("confirm"),
                JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
            repo.deleteTransaction(item.id)
            refresh()
        }
    }

    private fun chooseLanguage() {
        val options = arrayOf(Str.t("lang_zh"), Str.t("lang_en"))
        val current = if (Lang.isEnglish) 1 else 0
        val choice = JOptionPane.showOptionDialog(
            this, Str.t("lang_title"), Str.t("language"),
            JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[current],
        )
        if (choice < 0) return
        Lang.save(if (choice == 1) "en" else "zh")
        dispose()
        MainFrame(repo).isVisible = true
    }

    private fun showDonateDialog() {
        val dialog = JDialog(this, Str.t("donate"), true)
        val image = javaClass.getResource("/donate_qr.png")
        val imageLabel = if (image != null) JLabel(ImageIcon(image)) else JLabel("QR not found")
        imageLabel.preferredSize = Dimension(260, 260)
        val tip = JTextArea(Str.t("donate_tip")).apply {
            isEditable = false
            isOpaque = false
            lineWrap = true
            wrapStyleWord = true
            columns = 26
            rows = 4
            border = BorderFactory.createEmptyBorder(8, 0, 0, 0)
        }
        val content = JPanel(BorderLayout()).apply {
            border = BorderFactory.createEmptyBorder(12, 12, 8, 12)
            add(imageLabel, BorderLayout.CENTER)
            add(tip, BorderLayout.SOUTH)
        }
        val close = JButton(Str.t("close")).apply { addActionListener { dialog.dispose() } }
        val buttons = JPanel(FlowLayout(FlowLayout.RIGHT)).apply { add(close) }
        dialog.contentPane.add(content, BorderLayout.CENTER)
        dialog.contentPane.add(buttons, BorderLayout.SOUTH)
        dialog.pack()
        dialog.setLocationRelativeTo(this)
        dialog.isVisible = true
    }

    private fun exportCsv() {
        val chooser = JFileChooser().apply {
            dialogTitle = Str.t("export_csv")
            selectedFile = File("ledger-${currentMonth}.csv")
        }
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return
        val file = chooser.selectedFile
        runCatching {
            file.writeText("\uFEFF" + repo.exportCsv(currentMonth), Charsets.UTF_8)
        }.onSuccess {
            JOptionPane.showMessageDialog(this, Str.f("export_done", file.absolutePath), Str.t("done"), JOptionPane.INFORMATION_MESSAGE)
        }.onFailure {
            JOptionPane.showMessageDialog(this, Str.t("export_failed"), Str.t("error"), JOptionPane.ERROR_MESSAGE)
        }
    }

    private fun importCsv() {
        val chooser = JFileChooser().apply { dialogTitle = Str.t("import_csv") }
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return
        val file = chooser.selectedFile
        val result = runCatching {
            repo.importCsv(file.readText(Charsets.UTF_8).removePrefix("\uFEFF"))
        }.getOrElse {
            JOptionPane.showMessageDialog(this, Str.t("import_failed"), Str.t("error"), JOptionPane.ERROR_MESSAGE)
            return
        }
        val detail = if (result.errors.isEmpty()) {
            Str.f("import_result", result.imported, result.skipped)
        } else {
            Str.f("import_result", result.imported, result.skipped) + "\n\n" + result.errors.take(8).joinToString("\n")
        }
        JOptionPane.showMessageDialog(this, detail, Str.t("import_result_title"), JOptionPane.INFORMATION_MESSAGE)
        refresh()
    }
}
