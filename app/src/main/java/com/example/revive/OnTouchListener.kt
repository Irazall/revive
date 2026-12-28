package com.example.revive

import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs

open class OnSwipeTouchListener(context: Context) : View.OnTouchListener {

    private val gestureDetector = GestureDetector(context, GestureListener())

    override fun onTouch(v: View, event: MotionEvent): Boolean {
        val handled = gestureDetector.onTouchEvent(event)
        return if ((event.action == MotionEvent.ACTION_UP) && !handled) {
            v.performClick()
        } else {
            handled
        }
    }

    private inner class GestureListener : GestureDetector.SimpleOnGestureListener() {

        override fun onFling(
            e1: MotionEvent?,
            e2: MotionEvent,
            velocityX: Float,
            velocityY: Float,
        ): Boolean {
            val start = e1 ?: return false
            val diffY = e2.y - start.y
            val diffX = e2.x - start.x

            if (abs(diffX) > abs(diffY)) {
                if ((abs(diffX) > swipeThreshold) && (abs(velocityX) > swipeVelocityThreshold)) {
                    if (diffX > 0) onSwipeRight() else onSwipeLeft()
                }
            } else if ((abs(diffY) > swipeThreshold) && (abs(velocityY) > swipeVelocityThreshold)) {
                if (diffY > 0) onSwipeBottom() else onSwipeTop()
            }

            return true
        }

        override fun onDown(e: MotionEvent): Boolean = true
    }

    open fun onSwipeRight() {}

    open fun onSwipeLeft() {}

    open fun onSwipeTop() {}

    open fun onSwipeBottom() {}

    private companion object {
        const val swipeThreshold = 100
        const val swipeVelocityThreshold = 100
    }
}