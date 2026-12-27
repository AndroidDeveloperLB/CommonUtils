package com.lb.common_utils

import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.PopupWindow
import android.widget.TextView

import androidx.appcompat.widget.TooltipCompat
import androidx.core.graphics.drawable.toDrawable
import java.util.WeakHashMap

object TooltipUtil {
    private data class Entry(
            val popup: PopupWindow,
            val dismissRunnable: Runnable,
            val attachListener: View.OnAttachStateChangeListener
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val entries = WeakHashMap<View, Entry>()

    fun bindClickAndLongPressDeterministic(
            anchor: View,
            text: CharSequence,
            durationMs: Long = 1500L
    ) {
        TooltipCompat.setTooltipText(anchor, null)
        anchor.setOnClickListener { view ->
            show(view, text, durationMs)
        }
        anchor.setOnLongClickListener { view ->
            show(view, text, durationMs)
            true
        }
    }

    fun show(
            anchor: View,
            text: CharSequence,
            durationMs: Long = 1500L
    ) {
        val existing = entries[anchor]
        if (existing != null && existing.popup.isShowing) {
            mainHandler.removeCallbacks(existing.dismissRunnable)
            (existing.popup.contentView as? TextView)?.text = text
            mainHandler.postDelayed(existing.dismissRunnable, durationMs)
            return
        }
        dismissAll()
        if (!anchor.isAttachedToWindow || anchor.windowToken == null) return

        val ctx = anchor.context
        val margin = dp(ctx, 8)
        val contentView = createLabel(ctx, text, margin)

        contentView.measure(
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )

        val popup = PopupWindow(
                contentView,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                false
        ).apply {
            isOutsideTouchable = true
            isTouchable = false
            setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
        }

        val (x, y) = computePosition(anchor, contentView.measuredWidth, contentView.measuredHeight, margin)

        val attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) = dismiss(v)
        }

        val dismissRunnable = Runnable { dismiss(anchor) }
        val entry = Entry(popup, dismissRunnable, attachListener)

        entries[anchor] = entry
        anchor.addOnAttachStateChangeListener(attachListener)

        try {
            popup.showAtLocation(anchor, Gravity.NO_GRAVITY, x, y)
            mainHandler.postDelayed(dismissRunnable, durationMs)
        } catch (_: WindowManager.BadTokenException) {
            cleanupEntry(anchor, entry)
        }
    }

    fun dismiss(anchor: View) {
        val entry = entries.remove(anchor) ?: return
        cleanupEntry(anchor, entry)
    }

    fun dismissAll() {
        val snapshot = entries.keys.toList()
        snapshot.forEach { dismiss(it) }
    }

    private fun cleanupEntry(anchor: View, entry: Entry) {
        mainHandler.removeCallbacks(entry.dismissRunnable)
        anchor.removeOnAttachStateChangeListener(entry.attachListener)
        try {
            if (entry.popup.isShowing) entry.popup.dismiss()
        } catch (_: IllegalArgumentException) {
            // Window already torn down during configuration change
        }
    }

    private fun computePosition(
            anchor: View,
            popupWidth: Int,
            popupHeight: Int,
            margin: Int
    ): Pair<Int, Int> {
        val loc = IntArray(2)
        anchor.getLocationOnScreen(loc)

        val displayFrame = Rect()
        anchor.getWindowVisibleDisplayFrame(displayFrame)

        val rawX = loc[0] + anchor.width / 2 - popupWidth / 2
        val minX = displayFrame.left + margin
        val maxX = (displayFrame.right - popupWidth - margin).coerceAtLeast(minX)
        val x = rawX.coerceIn(minX, maxX)

        val yAbove = loc[1] - popupHeight - margin
        val yBelow = loc[1] + anchor.height + margin
        val y = if (yAbove >= displayFrame.top + margin) yAbove else yBelow

        return x to y
    }

    private fun createLabel(context: Context, text: CharSequence, margin: Int): TextView =
            TextView(context).apply {
                this.text = text
                setPadding(dp(context, 12), dp(context, 8), dp(context, 12), dp(context, 8))
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                    setColor(0xE6202124.toInt())
                    cornerRadius = dp(context, 8).toFloat()
                    setStroke(dp(context, 1), 0x33FFFFFF.toInt())
                }
                setTextColor(Color.WHITE)
                maxWidth = context.resources.displayMetrics.widthPixels - margin * 2
            }

    private fun dp(context: Context, value: Int): Int =
            (value * context.resources.displayMetrics.density).toInt()
}
