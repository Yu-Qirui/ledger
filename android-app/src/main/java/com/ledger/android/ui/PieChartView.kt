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
 * 左半区画支出构成、右半区画收入构成——两边各自归一化到 100%，
 * 这样一眼就能同时看到「钱花在哪」和「钱从哪来」的占比。
 * 每侧最多显示 3 条图例（色块 + 分类 + 百分比），不引入图表库。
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

    private fun drawSide(
        canvas: Canvas,
        startX: Float,
        areaWidth: Float,
        slices: List<CategorySlice>,
        title: String,
        isIncome: Boolean,
    ) {
        val pad = 8f
        canvas.drawText(title, startX + pad, 18f, titlePaint)

        if (slices.isEmpty()) {
            val size = minOf(areaWidth * 0.42f, height - 30f)
            if (size <= 0f) return
            val oval = RectF(startX + pad, height / 2f - size / 2f, startX + pad + size, height / 2f + size / 2f)
            canvas.drawOval(oval, emptyPaint)
            return
        }

        val size = minOf(areaWidth * 0.44f, height - 24f)
        if (size <= 0f) return
        val left = startX + pad
        val top = (height - size) / 2f + 6f
        val oval = RectF(left, top, left + size, top + size)

        var startAngle = -90f
        for ((index, slice) in slices.withIndex()) {
            paint.color = colorOf(slice, index, isIncome)
            val sweep = (slice.ratio * 360f).toFloat()
            canvas.drawArc(oval, startAngle, sweep, true, paint)
            startAngle += sweep
        }

        // 图例：最多 3 条
        var y = top + 14f
        val legendX = left + size + 10f
        for ((index, slice) in slices.take(3).withIndex()) {
            paint.color = colorOf(slice, index, isIncome)
            canvas.drawRect(legendX, y - 8f, legendX + 8f, y, paint)
            canvas.drawText(
                "${slice.categoryName} ${(slice.ratio * 100).toInt()}%",
                legendX + 12f,
                y,
                textPaint,
            )
            y += 18f
        }
    }

    private fun colorOf(slice: CategorySlice, index: Int, isIncome: Boolean): Int {
        // 分类自带颜色优先；否则收入用绿色系、支出用暖色系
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
