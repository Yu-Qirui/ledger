package com.ledger.desktop.ui

import com.ledger.core.model.Money
import com.ledger.core.stats.CategorySlice
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Dimension
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import javax.swing.JPanel

/**
 * 桌面端饼图：左侧扇形，右侧图例。
 *
 * 与 Android 端 [PieChartView] 使用同一份 [CategorySlice] 数据，
 * 颜色规则也一致：分类自带颜色优先，否则按固定调色板。
 */
class PieChartPanel : JPanel() {

    private var slices: List<CategorySlice> = emptyList()

    init {
        preferredSize = Dimension(600, 190)
        isOpaque = true
        background = Color(0xF7, 0xF7, 0xF9)
    }

    fun setSlices(list: List<CategorySlice>) {
        slices = list
        repaint()
    }

    override fun paintComponent(g: Graphics) {
        super.paintComponent(g)
        val g2 = g as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)

        val size = (height - 24).coerceAtMost(150)
        val left = 16
        val top = (height - size) / 2
        val oval = java.awt.geom.Rectangle2D.Double(left.toDouble(), top.toDouble(), size.toDouble(), size.toDouble())

        if (slices.isEmpty()) {
            g2.color = Color(0xE8, 0xE8, 0xEC)
            g2.fill(oval)
            g2.color = Color(0x6B, 0x6B, 0x72)
            g2.font = Font("SansSerif", Font.PLAIN, 12)
            g2.drawString("暂无支出数据", left + 22, top + size / 2 + 4)
            return
        }

        var start = -90.0
        g2.stroke = BasicStroke(1f)
        for ((index, slice) in slices.withIndex()) {
            g2.color = colorOf(slice, index)
            val sweep = slice.ratio * 360.0
            g2.fillArc(left, top, size, size, start.toInt(), Math.ceil(sweep).toInt())
            start += sweep
        }

        // 饼图外圈细描边，避免白底上边界不清
        g2.color = Color(0xD8, 0xD8, 0xDD)
        g2.stroke = BasicStroke(1f)
        g2.drawOval(left, top, size, size)

        // 图例
        var y = top + 8
        val legendX = left + size + 28
        g2.font = Font("SansSerif", Font.PLAIN, 12)
        for ((index, slice) in slices.take(8).withIndex()) {
            g2.color = colorOf(slice, index)
            g2.fillRect(legendX, y - 9, 10, 10)
            g2.color = Color(0x1B, 0x1B, 0x1F)
            val percent = (slice.ratio * 100).toInt()
            val text = "${slice.categoryName}   ${Money.formatCents(slice.cents)}   $percent%"
            g2.drawString(text, legendX + 16, y)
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
