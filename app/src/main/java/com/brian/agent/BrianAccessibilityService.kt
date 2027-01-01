package com.brian.agent

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.atomic.AtomicReference

/**
 * User-enabled phone interaction bridge. It only acts on explicit calls from Brian;
 * it does not autonomously inspect or transmit screen content.
 */
class BrianAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() { super.onServiceConnected(); active.set(this) }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) { /* on-demand only */ }
    override fun onInterrupt() = Unit
    override fun onDestroy() { active.compareAndSet(this, null); super.onDestroy() }

    fun visibleScreenText(limit: Int = 120): List<String> {
        val out = ArrayList<String>()
        fun walk(node: AccessibilityNodeInfo?) {
            if (node == null || out.size >= limit) return
            val text = (node.text ?: node.contentDescription)?.toString()?.trim().orEmpty()
            if (text.isNotEmpty()) out.add(text.take(240))
            for (i in 0 until node.childCount) walk(node.getChild(i))
        }
        walk(rootInActiveWindow)
        return out
    }

    fun clickText(query: String): Boolean {
        val root = rootInActiveWindow ?: return false
        fun find(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            if (node == null) return null
            val label = (node.text ?: node.contentDescription)?.toString().orEmpty()
            if (node.isVisibleToUser && label.contains(query, ignoreCase = true) && node.isClickable) return node
            for (i in 0 until node.childCount) find(node.getChild(i))?.let { return it }
            return null
        }
        return find(root)?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    fun enterText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        fun find(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            if (node == null) return null
            if (node.isVisibleToUser && node.isEditable) return node
            for (i in 0 until node.childCount) find(node.getChild(i))?.let { return it }
            return null
        }
        val target = find(root) ?: return false
        target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        })
    }

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float): Boolean {
        val path = Path().apply { moveTo(x1, y1); lineTo(x2, y2) }
        return dispatchGesture(GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 350)).build(), null, null)
    }

    companion object {
        private val active = AtomicReference<BrianAccessibilityService?>()
        fun instance(): BrianAccessibilityService? = active.get()
    }
}
