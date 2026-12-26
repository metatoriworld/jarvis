package com.example.jarvis

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * 화면의 버튼을 읽고 누르고, 글을 입력하고, 앱을 여는 일을 담당합니다.
 * 음성 인식 결과는 CommandRouter가 해석해서 이 서비스의 함수를 호출합니다.
 */
class JarvisAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: JarvisAccessibilityService? = null
    }

    override fun onServiceConnected() {
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // 이벤트는 쓰지 않고, 음성 명령이 올 때만 화면을 조회합니다.
    }

    override fun onInterrupt() {}

    // ---- 전역 동작 ----

    fun goBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun goHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    fun openRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    // ---- 화면 조작 ----

    /** 화면에서 글자가 target인 항목을 찾아 누릅니다. 클릭 불가능하면 부모를 따라 올라갑니다. */
    fun clickByText(target: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val node = root.findAccessibilityNodeInfosByText(target).firstOrNull() ?: return false
        var current: AccessibilityNodeInfo? = node
        while (current != null) {
            if (current.isClickable) {
                return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            current = current.parent
        }
        return false
    }

    /** 현재 포커스된 입력칸에 글을 넣습니다. 기존 글은 지워지고 새 글로 바뀝니다. */
    fun typeText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val focus = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return focus.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    /** 화면에서 스크롤할 수 있는 영역을 찾아 위 또는 아래로 넘깁니다. */
    fun scroll(forward: Boolean): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = findScrollable(root) ?: return false
        val action = if (forward) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        return target.performAction(action)
    }

    /** 화면에 보이는 글자를 몇 개 모아서 돌려줍니다. */
    fun readVisibleText(limit: Int = 15): String {
        val root = rootInActiveWindow ?: return ""
        val out = mutableListOf<String>()
        collectText(root, out, limit)
        return out.joinToString(". ")
    }

    /** 이름이 맞는 설치 앱을 찾아 실행합니다. 완전히 같은 이름을 우선합니다. */
    fun openApp(name: String): Boolean {
        val pm = packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val key = normalize(name)
        val apps = pm.queryIntentActivities(launcher, 0).map { info ->
            Pair(normalize(info.loadLabel(pm).toString()), info.activityInfo.packageName)
        }
        val hit = apps.firstOrNull { it.first == key }
            ?: apps.firstOrNull { it.first.contains(key) }
            ?: return false

        val intent = pm.getLaunchIntentForPackage(hit.second) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
        return true
    }

    // ---- 내부 도우미 ----

    private fun normalize(text: String): String =
        text.replace(" ", "").lowercase()

    private fun findScrollable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findScrollable(child)
            if (found != null) return found
        }
        return null
    }

    private fun collectText(node: AccessibilityNodeInfo, out: MutableList<String>, limit: Int) {
        if (out.size >= limit) return
        val text = node.text?.toString()?.trim()
        if (!text.isNullOrEmpty()) out.add(text)
        for (i in 0 until node.childCount) {
            if (out.size >= limit) return
            val child = node.getChild(i) ?: continue
            collectText(child, out, limit)
        }
    }
}
