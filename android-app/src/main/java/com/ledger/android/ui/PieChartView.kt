package com.ledger.android.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.ledger.android.R
import com.ledger.core.stats.CategorySlice

/**
 * 收支双饼图。
 *
 * 布局参考了成熟图表库的分区做法（如 HelloCharts 的 PieChartRenderer / MPAndroidChart 的图例区域）：
 * 标题、饼图、图例各占独立区域，互不重叠。
 *
 * 左半区画支出构成、右半区画收入构成——两边各自归一化到 100%。
 */
class PieChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#6B6B72")
        textSize = 9.5f * resources.displayMetrics.scaledDensity
    }
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1B1B1F")
        textSize = 10f * resources.displayMetrics.scaledDensity
    }
    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#E8E8EC")
    }

    private var expenseSlices: List<CategorySlice> = emptyList()
    private var incomeSlices: List<CategorySlice> = emptyList()

    fun setData(expense: List<CategorySlice>, income: List<CategorySlice>) {
        expenseSlices = expense
        incomeSlices = income
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val half = width / 2f
        drawSide(canvas, 0f, half, expenseSlices, context.getString(R.string.expense), false)
        drawSide(canvas, half, half, incomeSlices, context.getString(R.string.income), true)
    }

    /**
     * 单个半区的绘制：标题在最上方 20dp，饼图 + 图例在下方区域，
     * 图例最多 3 行、垂直居中，宽度不够时截断文字，绝不出区。
     */
    private fun drawSide(
        canvas: Canvas,
        startX: Float,
        areaWidth: Float,
        slices: List<CategorySlice>,
        title: String,
        isIncome: Boolean,
    ) {
        val pad = 10f
        val titleBaseline = 16f        // 标题只在 0..20 的范围
        val chartTop = 24f             // 饼图区域从这里开始
        val chartBottom = height - 8f
        val chartHeight = chartBottom - chartTop

        canvas.drawText(title, startX + pad, titleBaseline, titlePaint)
        if (chartHeight <= 0f) return

        // 图例预留宽度：占半区的 45%（至少 150px），保证分类名 + 百分比不被截断
        val legendReserved = (areaWidth * 0.45f).coerceAtLeast(150f)
        val availWidth = areaWidth - pad * 2
        val diameter = minOf(chartHeight, availWidth - legendReserved).coerceAtLeast(24f)
        val left = startX + pad
        val top = chartTop + (chartHeight - diameter) / 2f
        val oval = RectF(left, top, left + diameter, top + diameter)

        if (slices.isEmpty()) {
            canvas.drawOval(oval, emptyPaint)
            val label = context.getString(R.string.pie_empty)
            textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(label, left + diameter / 2f, top + diameter / 2f + 4f, textPaint)
            textPaint.textAlign = Paint.Align.LEFT
            return
        }

        var startAngle = -90f
        for ((index, slice) in slices.withIndex()) {
            paint.color = colorOf(slice, index, isIncome)
            val sweep = (slice.ratio * 360f).toFloat()
            canvas.drawArc(oval, startAngle, sweep, true, paint)
            startAngle += sweep
        }

        // 图例：饼图右侧，整体垂直居中，超宽截断
        val legendX = left + diameter + 10f
        val maxLegendWidth = (startX + areaWidth - pad - legendX - 4f).coerceAtLeast(20f)
        val rows = slices.take(2)
        var y = top + (diameter - rows.size * 20f) / 2f + 12f
        for ((index, slice) in rows.withIndex()) {
            paint.color = colorOf(slice, index, isIncome)
            canvas.drawRect(legendX, y - 8f, legendX + 8f, y, paint)
            val text = "${slice.categoryName} ${(slice.ratio * 100).toInt()}%"
            canvas.drawText(ellipsize(text, textPaint, maxLegendWidth), legendX + 12f, y, textPaint)
            y += 20f
        }
    }

    /** 按可用宽度截断文字，避免图例画出半区 */
    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        val suffix = "…"
        var end = text.length
        while (end > 0 && paint.measureText(text.substring(0, end) + suffix) > maxWidth) {
            end--
        }
        return if (end <= 0) suffix else text.substring(0, end) + suffix
    }

    private fun colorOf(slice: CategorySlice, index: Int, isIncome: Boolean): Int {
        // 分类自带颜色优先；支出红色系、收入绿色系
        if (slice.color != 0) return slice.color
        val palette = if (isIncome) INCOME_PALETTE else EXPENSE_PALETTE
        return palette[index % palette.size]
    }

    companion object {
        /** 支出：红色系 */
        private val EXPENSE_PALETTE = intArrayOf(
            Color.parseColor("#E53935"),
            Color.parseColor("#EF5350"),
            Color.parseColor("#E57373"),
            Color.parseColor("#FF7043"),
            Color.parseColor("#D32F2F"),
            Color.parseColor("#FF8A65"),
        )

        /** 收入：绿色系 */
        private val INCOME_PALETTE = intArrayOf(
            Color.parseColor("#2E7D5B"),
            Color.parseColor("#66BB6A"),
            Color.parseColor("#81C784"),
            Color.parseColor("#4DB6AC"),
            Color.parseColor("#A5D6A7"),
            Color.parseColor("#26A69A"),
        )
    }
}
