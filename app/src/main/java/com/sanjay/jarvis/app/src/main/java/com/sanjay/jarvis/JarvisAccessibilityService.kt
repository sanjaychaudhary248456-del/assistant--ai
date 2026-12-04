package com.sanjay.jarvis

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class JarvisAccessibilityService : AccessibilityService() {

    companion object {
        var instance: JarvisAccessibilityService? = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        instance = null
    }

    fun openAppByName(appName: String): String {
        val pm = packageManager
        val packages = pm.getInstalledApplications(0)
        val match = packages.firstOrNull {
            pm.getApplicationLabel(it).toString().contains(appName, ignoreCase = true)
        } ?: return "Could not find an app named $appName."

        val launchIntent = pm.getLaunchIntentForPackage(match.packageName)
            ?: return "$appName cannot be launched directly."
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(launchIntent)
        return "Opened ${pm.getApplicationLabel(match)}."
    }

    fun clickElementByText(targetText: String): String {
        val root = rootInActiveWindow ?: return "Cannot read current screen."
        val nodes = root.findAccessibilityNodeInfosByText(targetText)
        if (nodes.isNullOrEmpty()) return "Could not find '$targetText' on screen."

        for (node in nodes) {
            var clickableNode: AccessibilityNodeInfo? = node
            while (clickableNode != null && !clickableNode.isClickable) {
                clickableNode = clickableNode.parent
            }
            if (clickableNode != null && clickableNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return "Clicked '$targetText'."
            }
        }
        return "Found '$targetText', but it could not be clicked."
    }

    fun typeTextIntoFocusedField(text: String): String {
        val root = rootInActiveWindow ?: return "Cannot read current screen."
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: return "No active text box focused on screen."
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val success = focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        return if (success) "Typed '$text'." else "Failed to type text."
    }

    fun performSystemAction(actionName: String): String {
        val action = when (actionName.uppercase()) {
            "HOME" -> GLOBAL_ACTION_HOME
            "BACK" -> GLOBAL_ACTION_BACK
            "NOTIFICATIONS" -> GLOBAL_ACTION_NOTIFICATIONS
            "RECENTS" -> GLOBAL_ACTION_RECENTS
            "QUICK_SETTINGS" -> GLOBAL_ACTION_QUICK_SETTINGS
            else -> return "Unknown system action: $actionName"
        }
        performGlobalAction(action)
        return "Executed system action: $actionName."
    }

    fun readScreenSummary(): String {
        val root = rootInActiveWindow ?: return "Screen unreadable."
        val sb = StringBuilder()
        traverseNode(root, sb)
        return sb.toString().take(1500)
    }

    private fun traverseNode(node: AccessibilityNodeInfo?, sb: StringBuilder) {
        if (node == null) return
        node.text?.let { if (it.isNotBlank()) sb.append(it).append(" | ") }
        for (i in 0 until node.childCount) {
            traverseNode(node.getChild(i), sb)
        }
    }
}
