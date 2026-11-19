package com.example.dramaassist

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup

/**
 * 流式布局：子 View 超出行宽自动换行
 * 适合芯片/标签云等场景
 */
class FlowLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : ViewGroup(context, attrs, defStyleAttr) {

    private var horizontalSpacing = 0
    private var verticalSpacing = 0

    init {
        horizontalSpacing = dpToPx(4)
        verticalSpacing = dpToPx(4)
    }

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val widthSize = MeasureSpec.getSize(widthMeasureSpec)
        val widthMode = MeasureSpec.getMode(widthMeasureSpec)
        val heightSize = MeasureSpec.getSize(heightMeasureSpec)
        val heightMode = MeasureSpec.getMode(heightMeasureSpec)

        var lineWidth = 0
        var lineHeight = 0
        var totalHeight = 0
        var maxWidth = 0

        val count = childCount
        for (i in 0 until count) {
            val child = getChildAt(i)
            if (child.visibility == GONE) continue

            measureChild(child, widthMeasureSpec, heightMeasureSpec)
            val lp = child.layoutParams as MarginLayoutParams

            val childWidth = child.measuredWidth + lp.leftMargin + lp.rightMargin
            val childHeight = child.measuredHeight + lp.topMargin + lp.bottomMargin

            // 检查是否需要换行
            if (lineWidth + childWidth > widthSize - paddingStart - paddingEnd && lineWidth > 0) {
                // 换行：累加行高，重置行宽
                totalHeight += lineHeight + verticalSpacing
                maxWidth = maxOf(maxWidth, lineWidth)
                lineWidth = childWidth
                lineHeight = childHeight
            } else {
                // 同一行
                lineWidth += childWidth
                lineHeight = maxOf(lineHeight, childHeight)
            }

            // 最后一个子 View
            if (i == count - 1) {
                totalHeight += lineHeight
                maxWidth = maxOf(maxWidth, lineWidth)
            }
        }

        setMeasuredDimension(
            resolveSize(maxWidth + paddingStart + paddingEnd, widthMeasureSpec),
            resolveSize(totalHeight + paddingTop + paddingBottom, heightMeasureSpec)
        )
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        var currentLeft = paddingStart
        var currentTop = paddingTop
        var lineHeight = 0
        var lineStart = 0
        var lineChildCount = 0

        val count = childCount
        val availableWidth = r - l - paddingStart - paddingEnd

        for (i in 0 until count) {
            val child = getChildAt(i)
            if (child.visibility == GONE) continue

            val lp = child.layoutParams as MarginLayoutParams
            val childWidth = child.measuredWidth + lp.leftMargin + lp.rightMargin
            val childHeight = child.measuredHeight + lp.topMargin + lp.bottomMargin

            // 检查是否需要换行
            if (currentLeft + childWidth - paddingStart > availableWidth && lineChildCount > 0) {
                // 换行：重新布局上一行的子 View（可选：居中对齐）
                layoutLine(lineStart, i, currentTop, lineHeight, availableWidth)
                currentLeft = paddingStart
                currentTop += lineHeight + verticalSpacing
                lineHeight = 0
                lineStart = i
                lineChildCount = 0
            }

            lineHeight = maxOf(lineHeight, childHeight)
            lineChildCount++
            currentLeft += childWidth
        }

        // 布局最后一行
        if (lineChildCount > 0) {
            layoutLine(lineStart, count, currentTop, lineHeight, availableWidth)
        }
    }

    private fun layoutLine(start: Int, end: Int, top: Int, lineHeight: Int, availableWidth: Int) {
        var left = paddingStart
        for (i in start until end) {
            val child = getChildAt(i)
            if (child.visibility == GONE) continue

            val lp = child.layoutParams as MarginLayoutParams
            val childLeft = left + lp.leftMargin
            val childTop = top + lp.topMargin + (lineHeight - child.measuredHeight - lp.topMargin - lp.bottomMargin) / 2
            child.layout(childLeft, childTop, childLeft + child.measuredWidth, childTop + child.measuredHeight)
            left += child.measuredWidth + lp.leftMargin + lp.rightMargin + horizontalSpacing
        }
    }

    override fun generateLayoutParams(attrs: AttributeSet?): LayoutParams {
        return MarginLayoutParams(context, attrs)
    }

    override fun generateLayoutParams(p: LayoutParams?): LayoutParams {
        return MarginLayoutParams(p!!)
    }

    override fun checkLayoutParams(p: LayoutParams?): Boolean {
        return p is MarginLayoutParams
    }
}