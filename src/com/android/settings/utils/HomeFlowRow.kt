/*
 * Copyright (c) 2026 Rising Revived Android Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.settings.utils

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import com.android.settings.R
import kotlin.math.max

/**
 * Two texts side by side, aligned by the baseline. When they do not fit, as with a big font, the
 * second one goes below instead of being cut.
 */
class HomeFlowRow @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : ViewGroup(context, attrs, defStyleAttr) {

    private val gap: Int
    private val spread: Boolean
    private var stacked = false

    init {
        val a = context.obtainStyledAttributes(attrs, R.styleable.HomeFlowRow)
        gap = a.getDimensionPixelSize(R.styleable.HomeFlowRow_homeGap, 0)
        spread = a.getBoolean(R.styleable.HomeFlowRow_homeSpread, false)
        a.recycle()
    }

    private fun visibleChildren(): List<View> =
        (0 until childCount).map { getChildAt(it) }.filter { it.visibility != GONE }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val limited = MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED
        val available = if (limited) MeasureSpec.getSize(widthMeasureSpec) else Int.MAX_VALUE
        val unspecified = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        val children = visibleChildren()

        children.forEach { it.measure(unspecified, unspecified) }
        val rowWidth = children.sumOf { it.measuredWidth } + gap * max(0, children.size - 1)
        stacked = rowWidth > available
        if (stacked) {
            val atMost = MeasureSpec.makeMeasureSpec(available, MeasureSpec.AT_MOST)
            children.forEach { it.measure(atMost, unspecified) }
        }

        val width = if (stacked) children.maxOfOrNull { it.measuredWidth } ?: 0 else rowWidth
        val height = if (stacked) {
            children.sumOf { it.measuredHeight }
        } else {
            val ascent = children.maxOfOrNull { it.baseline } ?: 0
            children.maxOfOrNull { ascent - it.baseline + it.measuredHeight } ?: 0
        }
        setMeasuredDimension(
            resolveSize(width, widthMeasureSpec),
            resolveSize(height, heightMeasureSpec)
        )
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val children = visibleChildren()
        val ascent = children.maxOfOrNull { it.baseline } ?: 0
        var x = 0
        var y = 0
        children.forEachIndexed { index, child ->
            if (stacked) {
                place(child, 0, y)
                y += child.measuredHeight
            } else {
                if (spread && index > 0) x = width - child.measuredWidth
                place(child, x, ascent - child.baseline)
                x += child.measuredWidth + gap
            }
        }
    }

    /** [start] counts from the side where the text begins. */
    private fun place(child: View, start: Int, top: Int) {
        val left = if (layoutDirection == LAYOUT_DIRECTION_RTL) {
            width - start - child.measuredWidth
        } else {
            start
        }
        child.layout(left, top, left + child.measuredWidth, top + child.measuredHeight)
    }
}
