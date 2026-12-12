package com.ledger.desktop.ui

import com.ledger.core.model.Money
import com.ledger.core.stats.CategorySlice
import com.ledger.desktop.i18n.Str
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Dimension
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.Rectangle2D
import javax.swing.JPanel

/**
 * 收支双饼图：左支出、右收入，各自归一化。
 *
 * 与 Android 端 PieChartView 展示同样的数据（[CategorySlice] 列表），
 * 每侧最多列 3 条图例。
 */
class PieChartPanel : JPanel() {

    private var expense: List<CategorySlice> = emptyList()
    private var income: List<CategorySlice> = emptyList()

    init {
        preferredSize = Dimension(620, 190)
        isOpaque = true
        background = Color(0xF7, 0xF7, 0xF9)
    }

    fun setData(expenseSlices: List<CategorySlice>, incomeSlices: List<CategorySlice>) {
        expense = expenseSlices
        income = incomeSlices
        repaint()
    }

    override fun paintComponent(g: Graphics) {
        super.paintComponent(g)
        val g2 = g as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        val half = width / 2.0
        drawSide(g2, 0.0, half, expense, Str.t("expense"), Str.t("no_expense"))
        drawSide(g2, half, half, income, Str.t("income"), Str.t("no_expense"))
    }

    private fun drawSide(
        g2: Graphics2D,
        startX: Double,
        areaWidth: Double,
        slices: List<CategorySlice>,
        title: String,
        emptyText: String,
    ) {
        val pad = 18.0
        g2.font = Font("SansSerif", Font.BOLD, 12)
        g2.color = Color(0x1B, 0x1B, 0x1F)
        g2.drawString(title, (startX + pad).toInt(), 26)

        val size = minOf(areaWidth * 0.46, height - 34.0).coerceAtLeast(10.0)
        val left = startX + pad
        val top = (height - size) / 2 + 10
        val oval = Rectangle2D.Double(left, top, size, size)

        if (slices.isEmpty()) {
            g2.color = Color(0xE8, 0xE8, 0xEC)
            g2.fill(oval)
            g2.font = Font("SansSerif", Font.PLAIN, 11)
            g2.color = Color(0x8A, 0x8A, 0x92)
            g2.drawString(emptyText, (left + 8).toInt(), (top + size / 2).toInt())
            return
        }

        var start = -90.0
        g2.stroke = BasicStroke(1f)
        for ((index, slice) in slices.withIndex()) {
            g2.color = colorOf(slice, index)
            val sweep = slice.ratio * 360.0
            g2.fillArc(left.toInt(), top.toInt(), size.toInt(), size.toInt(), start.toInt(), Math.ceil(sweep).toInt())
            start += sweep
        }
        g2.color = Color(0xD8, 0xD8, 0xDD)
        g2.draw(oval)

        // 图例
        var y = top + 14
        val legendX = left + size + 16
        g2.font = Font("SansSerif", Font.PLAIN, 11)
        for ((index, slice) in slices.take(3).withIndex()) {
            g2.color = colorOf(slice, index)
            g2.fillRect(legendX.toInt(), (y - 9).toInt(), 9, 9)
            g2.color = Color(0x1B, 0x1B, 0x1F)
            val percent = (slice.ratio * 100).toInt()
            g2.drawString("${slice.categoryName}  ${Money.formatCents(slice.cents)}  $percent%", (legendX + 14).toInt(), y.toInt())
            y += 20
        }
    }

    private fun colorOf(slice: CategorySlice, index: Int): Color =
        if (slice.color != 0) Color(slice.color, true) else PALETTE[index % PALETTE.size]

    companion object {
        private val PALETTE = arrayOf(
            Color(0xE5, 0x73, 0x73),
            Color(0x64, 0xB5, 0xF6),
            Color(0xBA, 0x68, 0xC8),
            Color(0x4D, 0xB6, 0xAC),
            Color(0xFF, 0xB7, 0x4D),
            Color(0xAE, 0xD5, 0x81),
            Color(0x79, 0x86, 0xCB),
            Color(0x90, 0xA4, 0xAE),
        )
    }
}
