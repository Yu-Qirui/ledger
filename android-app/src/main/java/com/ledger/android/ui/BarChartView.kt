package com.ledger.android.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.ledger.android.R
import com.ledger.core.stats.TrendPoint

/**
 * 近 6 个月收支柱状图。
 *
 * 每个月画两根柱子：绿色收入、红色支出，高度按所有月份里的最大值等比缩放。
 * 和饼图共用同一份 [TrendPoint] 数据，界面上两者可切换。
 */
class BarChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E0E0E4")
        strokeWidth = 1f
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#8A8A92")
        textSize = 10f * resources.displayMetrics.scaledDensity
        textAlign = Paint.Align.CENTER
    }
    private val legendPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#6B6B72")
        textSize = 10f * resources.displayMetrics.scaledDensity
    }

    private var points: List<TrendPoint> = emptyList()

    fun setData(list: List<TrendPoint>) {
        points = list
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val left = 12f
        val right = width - 12f
        val top = 26f
        val bottom = height - 24f
        if (right <= left || bottom <= top) return

        // 图例：按文字实际宽度排版，避免小屏上文字重叠
        var legendX = left
        val legendBaseline = 16f
        barPaint.color = INCOME_COLOR
        canvas.drawRect(legendX, 7f, legendX + 8f, 15f, barPaint)
        legendX += 12f
        canvas.drawText(context.getString(R.string.income), legendX, legendBaseline, legendPaint)
        legendX += legendPaint.measureText(context.getString(R.string.income)) + 18f
        barPaint.color = EXPENSE_COLOR
        canvas.drawRect(legendX, 7f, legendX + 8f, 15f, barPaint)
        legendX += 12f
        canvas.drawText(context.getString(R.string.expense), legendX, legendBaseline, legendPaint)

        // 基线
        canvas.drawLine(left, bottom, right, bottom, axisPaint)

        if (points.isEmpty()) return
        val max = points.maxOf { maxOf(it.incomeCents, it.expenseCents) }.coerceAtLeast(1L)
        val groupWidth = (right - left) / points.size
        val barWidth = groupWidth * 0.26f
        val radius = 3f

        for ((index, point) in points.withIndex()) {
            val groupCenter = left + groupWidth * index + groupWidth / 2f
            val incomeHeight = (bottom - top) * point.incomeCents.toFloat() / max
            val expenseHeight = (bottom - top) * point.expenseCents.toFloat() / max

            barPaint.color = INCOME_COLOR
            drawBar(canvas, groupCenter - barWidth - 2f, bottom, barWidth, incomeHeight, radius)
            barPaint.color = EXPENSE_COLOR
            drawBar(canvas, groupCenter + 2f, bottom, barWidth, expenseHeight, radius)

            canvas.drawText("${point.month.monthValue}月", groupCenter, bottom + 16f, labelPaint)
        }
    }

    private fun drawBar(canvas: Canvas, left: Float, bottom: Float, width: Float, height: Float, radius: Float) {
        if (height <= 0f) return
        val rect = RectF(left, bottom - height, left + width, bottom)
        canvas.drawRoundRect(rect, radius, radius, barPaint)
    }

    companion object {
        private val INCOME_COLOR = Color.parseColor("#2E7D5B")
        private val EXPENSE_COLOR = Color.parseColor("#B3403A")
    }
}
