package com.ledger.android.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.ledger.core.stats.CategorySlice

/**
 * 极简饼图 + 图例。
 *
 * 左侧画扇形，右侧最多列 5 个分类（色块、名称、百分比）；
 * 不引入任何图表库，颜色规则与桌面端一致。
 */
class PieChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#6B6B72")
        textSize = 11f * resources.displayMetrics.scaledDensity
    }
    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#E8E8EC")
    }

    private var slices: List<CategorySlice> = emptyList()

    fun setSlices(list: List<CategorySlice>) {
        slices = list
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val chartSize = minOf(height.toFloat() - 12f, width * 0.45f)
        if (chartSize <= 0f) return

        val left = 8f
        val top = (height - chartSize) / 2f
        val oval = RectF(left, top, left + chartSize, top + chartSize)

        if (slices.isEmpty()) {
            canvas.drawOval(oval, emptyPaint)
            canvas.drawText("暂无支出", left + chartSize / 2f - 24f, height / 2f + 4f, textPaint)
            return
        }

        var startAngle = -90f
        for ((index, slice) in slices.withIndex()) {
            paint.color = colorOf(slice, index)
            val sweep = (slice.ratio * 360f).toFloat()
            canvas.drawArc(oval, startAngle, sweep, true, paint)
            startAngle += sweep
        }

        // 图例：色块 + 分类名 + 百分比，整体垂直居中
        val legendRows = slices.take(5)
        var y = (height - legendRows.size * 20f) / 2f + 14f
        val legendX = left + chartSize + 18f
        for ((index, slice) in legendRows.withIndex()) {
            paint.color = colorOf(slice, index)
            canvas.drawRect(legendX, y - 9f, legendX + 9f, y, paint)
            canvas.drawText(
                "${slice.categoryName}  ${(slice.ratio * 100).toInt()}%",
                legendX + 14f,
                y,
                textPaint,
            )
            y += 20f
        }
    }

    private fun colorOf(slice: CategorySlice, index: Int): Int =
        if (slice.color != 0) slice.color else PALETTE[index % PALETTE.size]

    companion object {
        private val PALETTE = intArrayOf(
            Color.parseColor("#E57373"),
            Color.parseColor("#64B5F6"),
            Color.parseColor("#BA68C8"),
            Color.parseColor("#4DB6AC"),
            Color.parseColor("#FFB74D"),
            Color.parseColor("#AED581"),
            Color.parseColor("#7986CB"),
            Color.parseColor("#90A4AE"),
        )
    }
}
