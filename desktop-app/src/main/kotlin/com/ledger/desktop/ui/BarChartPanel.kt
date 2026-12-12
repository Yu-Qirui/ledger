package com.ledger.desktop.ui

import com.ledger.core.model.Money
import com.ledger.core.stats.TrendPoint
import com.ledger.desktop.i18n.Lang
import com.ledger.desktop.i18n.Str
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Dimension
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import javax.swing.JPanel

/**
 * 桌面端柱状图：近 6 个月收入 / 支出分组柱。
 *
 * 与 Android 端 BarChartView 使用同一份 [TrendPoint] 数据与配色。
 */
class BarChartPanel : JPanel() {

    private var points: List<TrendPoint> = emptyList()

    init {
        preferredSize = Dimension(600, 190)
        isOpaque = true
        background = Color(0xF7, 0xF7, 0xF9)
    }

    fun setData(list: List<TrendPoint>) {
        points = list
        repaint()
    }

    override fun paintComponent(g: Graphics) {
        super.paintComponent(g)
        val g2 = g as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)

        val left = 24
        val right = width - 24
        val top = 34
        val bottom = height - 28
        if (right <= left || bottom <= top) return

        // 图例
        var legendX = left
        g2.font = Font("SansSerif", Font.PLAIN, 11)
        g2.color = INCOME
        g2.fillRect(legendX, 10, 9, 9)
        legendX += 13
        g2.color = Color(0x6B, 0x6B, 0x72)
        g2.drawString(Str.t("income"), legendX, 19)
        legendX += g2.fontMetrics.stringWidth(Str.t("income")) + 18
        g2.color = EXPENSE
        g2.fillRect(legendX, 10, 9, 9)
        legendX += 13
        g2.color = Color(0x6B, 0x6B, 0x72)
        g2.drawString(Str.t("expense"), legendX, 19)

        // 基线
        g2.color = Color(0xE0, 0xE0, 0xE4)
        g2.stroke = BasicStroke(1f)
        g2.drawLine(left, bottom, right, bottom)

        if (points.isEmpty()) return
        val max = points.maxOf { maxOf(it.incomeCents, it.expenseCents) }.coerceAtLeast(1L)
        val groupWidth = (right - left).toDouble() / points.size
        val barWidth = (groupWidth * 0.26).toInt().coerceAtLeast(4)
        val formatter = Lang.monthFormatter()

        for ((index, point) in points.withIndex()) {
            val center = left + groupWidth * index + groupWidth / 2
            val incomeH = ((bottom - top) * point.incomeCents.toDouble() / max).toInt()
            val expenseH = ((bottom - top) * point.expenseCents.toDouble() / max).toInt()

            g2.color = INCOME
            if (incomeH > 0) g2.fillRoundRect((center - barWidth - 2).toInt(), bottom - incomeH, barWidth, incomeH, 4, 4)
            g2.color = EXPENSE
            if (expenseH > 0) g2.fillRoundRect((center + 2).toInt(), bottom - expenseH, barWidth, expenseH, 4, 4)

            g2.color = Color(0x8A, 0x8A, 0x92)
            g2.font = Font("SansSerif", Font.PLAIN, 10)
            val label = point.month.format(formatter)
            val labelWidth = g2.fontMetrics.stringWidth(label)
            g2.drawString(label, (center - labelWidth / 2).toInt(), bottom + 16)
        }
    }

    companion object {
        private val INCOME = Color(0x2E, 0x7D, 0x5B)
        private val EXPENSE = Color(0xB3, 0x40, 0x3A)
    }
}
