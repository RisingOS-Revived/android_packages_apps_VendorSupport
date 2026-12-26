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
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import com.android.settings.R
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/** Bar of the battery (wave) and storage (two blocks) cards. */
class HomeBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val wave: Boolean
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = dimen(R.dimen.home_wave_stroke)
    }
    private val path = Path()
    private val trackColor = context.getColor(R.color.home_track)
    private val barColor: Int

    private val waveLength = dimen(R.dimen.home_wave_length)
    private val waveAmplitude = dimen(R.dimen.home_wave_amplitude)
    private val waveGap = dimen(R.dimen.home_wave_gap)
    private val waveDot = dimen(R.dimen.home_wave_dot)
    private val storageGap = dimen(R.dimen.home_storage_gap)
    private val outer = dimen(R.dimen.home_storage_radius_outer)
    private val inner = dimen(R.dimen.home_storage_radius_inner)

    /** Real value, from 0 to 1. */
    var value = 0f
        set(value) {
            val safe = if (value.isNaN()) 0f else value.coerceIn(0f, 1f)
            if (field != safe) {
                field = safe
                invalidate()
            }
        }

    /** How much of [value] is drawn. Only the opening animation changes it. */
    var fill = 1f
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    init {
        val a = context.obtainStyledAttributes(attrs, R.styleable.HomeBarView)
        wave = a.getBoolean(R.styleable.HomeBarView_homeWave, false)
        a.recycle()
        barColor = context.getColor(if (wave) R.color.home_battery_bar else R.color.home_storage_bar)
    }

    private fun dimen(id: Int) = resources.getDimension(id)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (layoutDirection == LAYOUT_DIRECTION_RTL) {
            canvas.scale(-1f, 1f, width / 2f, 0f)
        }
        if (wave) drawWave(canvas) else drawBlocks(canvas)
    }

    private fun drawWave(canvas: Canvas) {
        // The round ends need half a stroke of room
        val edge = paint.strokeWidth / 2 + density / 2
        val last = width - edge
        val end = edge + (last - edge) * value * fill
        val middle = height / 2f
        paint.style = Paint.Style.STROKE

        val trackStart = end + waveGap + paint.strokeWidth
        if (trackStart < last) {
            paint.color = trackColor
            canvas.drawLine(trackStart, middle, last, middle, paint)
        }

        paint.color = barColor
        path.reset()
        path.moveTo(edge, middle)
        var x = edge
        do {
            x = (x + density).coerceAtMost(max(end, edge + 0.01f))
            path.lineTo(x, middle + waveAmplitude * sin((x - edge) / waveLength * 2 * PI).toFloat())
        } while (x < end)
        canvas.drawPath(path, paint)

        if (trackStart < last) {
            paint.style = Paint.Style.FILL
            canvas.drawCircle(last, middle, waveDot / 2, paint)
        }
    }

    private fun drawBlocks(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        val used = (width - storageGap) * value * fill
        if (used <= 0f) {
            drawBlock(canvas, 0f, width.toFloat(), outer, outer, trackColor)
            return
        }
        if (value >= 1f && fill >= 1f) {
            drawBlock(canvas, 0f, width.toFloat(), outer, outer, barColor)
            return
        }
        drawBlock(canvas, 0f, used, outer, inner, barColor)
        drawBlock(canvas, used + storageGap, width.toFloat(), inner, outer, trackColor)
    }

    private fun drawBlock(
        canvas: Canvas,
        left: Float,
        right: Float,
        startRadius: Float,
        endRadius: Float,
        color: Int
    ) {
        paint.color = color
        path.reset()
        path.addRoundRect(
            left, 0f, right, height.toFloat(),
            floatArrayOf(
                startRadius, startRadius, endRadius, endRadius,
                endRadius, endRadius, startRadius, startRadius
            ),
            Path.Direction.CW
        )
        canvas.drawPath(path, paint)
    }
}
