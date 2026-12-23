package com.samur005.youtubex.ui.player

import android.annotation.SuppressLint
import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.media3.ui.PlayerView
import kotlin.math.abs

/**
 * PlayerView с жестами в стиле Vanced:
 *  - вертикальный свайп в левой половине — яркость, в правой — громкость;
 *  - удержание — временная скорость 2x;
 *  - двойное касание слева/справа — перемотка -10с / +10с.
 * Обычные касания и горизонтальные свайпы передаются стандартным контролам Media3.
 */
@SuppressLint("ViewConstructor")
class GesturePlayerView(context: Context) : PlayerView(context) {

    interface Listener {
        fun onVerticalDragStart(leftSide: Boolean)
        fun onVerticalDrag(deltaFraction: Float, leftSide: Boolean)
        fun onVerticalDragEnd()
        fun onLongPressStart()
        fun onLongPressEnd()
        fun onDoubleTapSeek(forward: Boolean)
    }

    var gesturesEnabled: Boolean = true
    var listener: Listener? = null

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f
    private var leftSide = false
    private var dragging = false
    private var longPressing = false
    private var intercepting = false

    private val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true

        override fun onDoubleTap(e: MotionEvent): Boolean {
            if (!gesturesEnabled) return false
            listener?.onDoubleTapSeek(forward = e.x >= width / 2f)
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            if (!gesturesEnabled || dragging) return
            longPressing = true
            intercepting = true
            cancelChildren(e)
            listener?.onLongPressStart()
        }
    }).apply { setIsLongpressEnabled(true) }

    private fun cancelChildren(e: MotionEvent) {
        val cancel = MotionEvent.obtain(e)
        cancel.action = MotionEvent.ACTION_CANCEL
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (!gesturesEnabled) return super.dispatchTouchEvent(ev)
        detector.onTouchEvent(ev)

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                lastY = ev.y
                leftSide = ev.x < width / 2f
                dragging = false
                longPressing = false
                intercepting = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && !longPressing) {
                    val dx = ev.x - downX
                    val dy = ev.y - downY
                    if (abs(dy) > touchSlop * 2 && abs(dy) > abs(dx) * 1.5f) {
                        dragging = true
                        intercepting = true
                        cancelChildren(ev)
                        listener?.onVerticalDragStart(leftSide)
                    }
                }
                if (dragging) {
                    val delta = (lastY - ev.y) / height.coerceAtLeast(1).toFloat()
                    lastY = ev.y
                    listener?.onVerticalDrag(delta, leftSide)
                    return true
                }
                if (longPressing) return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    dragging = false
                    intercepting = false
                    listener?.onVerticalDragEnd()
                    return true
                }
                if (longPressing) {
                    longPressing = false
                    intercepting = false
                    listener?.onLongPressEnd()
                    return true
                }
            }
        }
        if (intercepting) return true
        return super.dispatchTouchEvent(ev)
    }
}
