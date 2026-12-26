/*
 * Copyright (C) 2026 The RisingOS_Revived Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.utils

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import android.view.ViewTreeObserver
import android.view.animation.Interpolator
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.android.settings.R
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pill with the Rising arrow and the profile photo.
 *
 * The view takes the whole line, but only the pill is drawn, against the end. This way it can grow
 * towards the title without moving the photo or measuring the screen again on every frame.
 */
class HomePillView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private val pill = context.getDrawable(R.drawable.bg_home_pill)!!
    private val clip = Path()
    private val density = resources.displayMetrics.density

    private val photoWidth = dimen(R.dimen.home_pill_width_photo)
    private val closedWidth = dimen(R.dimen.home_pill_width_closed)
    private val textStart = dimen(R.dimen.home_pill_text_start)
    /** What the open pill needs besides the text. */
    private val aroundText = textStart + dimen(R.dimen.home_pill_text_end) +
            dimen(R.dimen.home_pill_photo) + dimen(R.dimen.home_pill_inset)

    private lateinit var greeting: TextView
    private lateinit var arrow: ImageView

    private var openWidth = closedWidth
    private var pillWidth = closedWidth
    private var animator: ValueAnimator? = null
    private var pendingStart: ViewTreeObserver.OnPreDrawListener? = null
    private var stats: HomeStatsPreference? = null

    init {
        setWillNotDraw(false)
    }

    override fun onFinishInflate() {
        super.onFinishInflate()
        greeting = requireViewById(R.id.home_pill_greeting)
        arrow = requireViewById(R.id.home_pill_arrow)
        showClosed()
    }

    /** Called when the arrow is tapped. */
    fun setOnArrowClickListener(listener: OnClickListener) {
        arrow.setOnClickListener(listener)
    }

    /**
     * Plays the opening once: the bars of [stats] fill up, the greeting shows and gives place to
     * the arrow. A single clock moves everything.
     */
    fun playIntro(stats: HomeStatsPreference?) {
        finishIntro()
        if (!ValueAnimator.areAnimatorsEnabled()) {
            return
        }
        this.stats = stats
        val name = UserUtils.getInstance(context).getUserName().trim().split(Regex("\\s+")).first()
        if (name.isNotEmpty()) {
            greeting.text = context.getString(R.string.home_greeting, name)
            render(0f)
        }
        stats?.setBarFill(0f)

        // The room for the text is only known after the layout
        val listener = object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (width == 0) return true
                viewTreeObserver.removeOnPreDrawListener(this)
                pendingStart = null
                startClock(name.isNotEmpty() && fitGreeting())
                return true
            }
        }
        pendingStart = listener
        viewTreeObserver.addOnPreDrawListener(listener)
    }

    /** Jumps to the end: closed pill and full bars. */
    fun finishIntro() {
        pendingStart?.let { viewTreeObserver.removeOnPreDrawListener(it) }
        pendingStart = null
        val running = animator
        animator = null
        running?.cancel()
        showClosed()
        stats?.setBarFill(1f)
        stats = null
    }

    private fun startClock(withGreeting: Boolean) {
        if (!withGreeting) {
            showClosed()
        }
        val end = if (withGreeting) END else BARS_END
        animator = ValueAnimator.ofFloat(0f, end).apply {
            duration = end.toLong()
            interpolator = LinearInterpolator()
            addUpdateListener {
                val time = it.animatedValue as Float
                stats?.setBarFill(barFill(time))
                if (withGreeting) render(time)
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (animator === animation) finishIntro()
                }
            })
            start()
        }
    }

    /** Finds the open width. Returns false when there is no room for a readable greeting. */
    private fun fitGreeting(): Boolean {
        val wanted = ceil(greeting.paint.measureText(greeting.text.toString())) + 1
        var limit = min(dimen(R.dimen.home_pill_width_open_max), width.toFloat())
        (parent as? View)?.findViewById<TextView>(R.id.home_title)?.let { title ->
            val layout = title.layout ?: return@let
            var line = 0f
            for (i in 0 until layout.lineCount) {
                line = maxOf(line, layout.getLineWidth(i))
            }
            limit = min(
                limit, width - title.compoundPaddingStart - line - dimen(R.dimen.home_pill_title_gap)
            )
        }
        val room = limit - aroundText
        if (room < wanted && room < dimen(R.dimen.home_pill_text_min)) {
            return false
        }
        val textWidth = min(wanted, room)
        greeting.layoutParams = greeting.layoutParams.apply { width = textWidth.toInt() }
        openWidth = aroundText + textWidth
        return true
    }

    private fun showClosed() {
        greeting.visibility = INVISIBLE
        pillWidth = closedWidth
        arrow.visibility = VISIBLE
        arrow.isEnabled = true
        showArrow(1f, 1f, 0f)
        invalidate()
    }

    /** Draws the state at [time], in milliseconds since the screen appeared. */
    private fun render(time: Float) {
        pillWidth = when {
            time < 3890f -> between(photoWidth, openWidth, PILL.at(time, 1030f, 1860f))
            time < 4770f -> between(openWidth, OVERSHOOT * density, PILL.at(time, 3890f, 4770f))
            else -> between(OVERSHOOT * density, closedWidth, EASE_OUT.at(time, 4770f, 5190f))
        }

        val leaving = time >= 3780f
        val shown = EASE_OUT.at(time, 1290f, 1860f)
        val gone = EASE.at(time, 3780f, 4200f)
        greeting.visibility = if (time in 1290f..4200f) VISIBLE else INVISIBLE
        greeting.alpha = if (leaving) 1 - gone else shown
        val slide = if (leaving) -8 * gone else 10 * (1 - shown)
        greeting.translationX = direction() * (width - pillWidth + textStart + slide * density)

        // While the greeting is on the screen only the photo answers
        arrow.isEnabled = time > 4200f
        arrow.visibility = if (time >= 4150f) VISIBLE else INVISIBLE
        if (time < 4880f) {
            val p = ARROW.at(time, 4150f, 4880f)
            showArrow(p, between(0.4f, 1.12f, p), between(-45f, 4f, p))
        } else {
            val p = EASE_IN_OUT.at(time, 4880f, 5500f)
            showArrow(1f, between(1.12f, 1f, p), between(4f, 0f, p))
        }
        invalidate()
    }

    private fun showArrow(alpha: Float, scale: Float, degrees: Float) {
        val direction = direction()
        arrow.alpha = alpha
        arrow.scaleX = direction * scale
        arrow.scaleY = scale
        arrow.rotation = direction * degrees
        arrow.translationX = direction * (closedWidth - pillWidth) / 2
    }

    private fun direction() = if (layoutDirection == LAYOUT_DIRECTION_RTL) -1f else 1f

    override fun onRtlPropertiesChanged(layoutDirection: Int) {
        super.onRtlPropertiesChanged(layoutDirection)
        if (::arrow.isInitialized && animator == null && pendingStart == null) {
            showClosed()
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        // The arrow turns around its own middle, which is not the middle of the touch area
        arrow.pivotX = (arrow.paddingLeft + arrow.width - arrow.paddingRight) / 2f
        arrow.pivotY = arrow.height / 2f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = pillWidth.roundToInt()
        val start = if (direction() < 0) 0 else width - size
        pill.setBounds(start, 0, start + size, height)
        pill.draw(canvas)
    }

    override fun dispatchDraw(canvas: Canvas) {
        val bounds = pill.bounds
        val radius = height / 2f
        clip.reset()
        clip.addRoundRect(
            bounds.left.toFloat(), 0f, bounds.right.toFloat(), height.toFloat(),
            radius, radius, Path.Direction.CW
        )
        canvas.save()
        canvas.clipPath(clip)
        super.dispatchDraw(canvas)
        canvas.restore()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        finishIntro()
    }

    private fun dimen(id: Int) = resources.getDimension(id)

    private companion object {
        const val END = 5500f
        const val BARS_START = 100f
        const val BARS_END = 1000f
        /** The pill shrinks a little too much and then settles. */
        const val OVERSHOOT = 104f

        val PILL = PathInterpolator(0.3f, 0f, 0.1f, 1f)
        val ARROW = PathInterpolator(0.2f, 0f, 0f, 1f)
        val EASE = PathInterpolator(0.25f, 0.1f, 0.25f, 1f)
        val EASE_OUT = PathInterpolator(0f, 0f, 0.58f, 1f)
        val EASE_IN_OUT = PathInterpolator(0.42f, 0f, 0.58f, 1f)

        fun Interpolator.at(time: Float, from: Float, to: Float): Float =
            getInterpolation(((time - from) / (to - from)).coerceIn(0f, 1f))

        fun between(from: Float, to: Float, progress: Float) = from + (to - from) * progress

        fun barFill(time: Float): Float {
            val left = 1 - ((time - BARS_START) / (BARS_END - BARS_START)).coerceIn(0f, 1f)
            return 1 - left * left * left
        }
    }
}
