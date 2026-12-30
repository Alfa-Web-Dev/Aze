package dev.aze.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.TextView
import dev.aze.types.Element
import dev.aze.types.Screen
import dev.aze.types.Step
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Aze's eyes and hands on other apps, switched on by the user in Android's accessibility settings.
 * It only looks or acts while a task the user gave is running. Screen content is not stored.
 */
class AzeAccessService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private val windows by lazy { getSystemService(WindowManager::class.java) }
    private var bubble: TextView? = null
    private var question: View? = null
    private var nodes: List<AccessibilityNodeInfo> = emptyList()

    override fun onServiceConnected() {
        instance = this
        syncBubble()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        (application as AzeApp).stopTask()
        listOfNotNull(bubble, question).forEach { windows.removeView(it) }
        bubble = null
        question = null
        return false
    }

    /** Labels of what is visible. Reading is done fresh each time. */
    fun read(): Screen? {
        val root = rootInActiveWindow ?: return null
        val elements = mutableListOf<Element>()
        val found = mutableListOf<AccessibilityNodeInfo>()
        fun textOf(node: AccessibilityNodeInfo, depth: Int): String {
            val own = node.text?.toString().orEmpty().ifBlank { node.contentDescription?.toString().orEmpty() }
            if (own.isNotBlank() || depth > 4) return own
            return (0 until node.childCount).mapNotNull { node.getChild(it) }
                .map { textOf(it, depth + 1) }.filter { it.isNotBlank() }.take(3).joinToString(" ")
        }
        fun visit(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 40 || elements.size >= 120 || !node.isVisibleToUser) return
            val actionable = node.isClickable || node.isEditable
            val own = node.text?.toString().orEmpty().ifBlank { node.contentDescription?.toString().orEmpty() }
            if (actionable || node.isScrollable || node.isPassword || own.isNotBlank()) {
                var label = if (actionable) textOf(node, 0) else own
                if (node.isEditable && label.isBlank()) label = node.hintText?.toString().orEmpty()
                elements += Element(
                    elements.size, if (node.isPassword) "password" else hideCodes(label.take(200)),
                    node.isClickable, node.isEditable, node.isScrollable, node.isPassword,
                )
                found += node
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { visit(it, depth + 1) }
        }
        visit(root, 0)
        nodes = found
        return Screen(root.packageName?.toString().orEmpty(), elements)
    }

    /** One-time codes shown in messages or notifications are not passed to the model. */
    private fun hideCodes(text: String) =
        if (Regex("(?i)otp|code|verification").containsMatchIn(text)) text.replace(Regex("\\d{4,8}"), "••••") else text

    fun perform(step: Step): Boolean = when (step) {
        is Step.Tap -> nodes.getOrNull(step.index)?.let { tap(it) } ?: false
        is Step.Type -> nodes.getOrNull(step.index)?.let { node ->
            node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            val value = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, step.text)
            }
            node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, value)
        } ?: false
        is Step.Scroll -> scroll(step.down)
        Step.Back -> performGlobalAction(GLOBAL_ACTION_BACK)
        Step.Home -> performGlobalAction(GLOBAL_ACTION_HOME)
        else -> false
    }

    private fun tap(node: AccessibilityNodeInfo): Boolean {
        if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        val area = Rect().also { node.getBoundsInScreen(it) }
        if (area.isEmpty) return false
        return swipe(area.exactCenterX(), area.exactCenterY(), area.exactCenterX(), area.exactCenterY(), 60)
    }

    private fun scroll(down: Boolean): Boolean {
        val action = if (down) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        if (nodes.any { it.isScrollable && it.performAction(action) }) return true
        val width = resources.displayMetrics.widthPixels
        val height = resources.displayMetrics.heightPixels
        val from = if (down) height * 0.7f else height * 0.3f
        return swipe(width / 2f, from, width / 2f, height - from, 300)
    }

    private fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, millis: Long): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val gesture = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, millis)).build()
        return dispatchGesture(gesture, null, null)
    }

    /** Asks over whatever app is open and waits. No answer counts as no. Call off the main thread. */
    fun ask(text: String): Boolean {
        val latch = CountDownLatch(1)
        var answer = false
        main.post {
            val panel = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = rounded(R.color.surface, 18)
                setPadding(dp(20), dp(16), dp(20), dp(8))
                addView(label(text, 16f))
                val buttons = LinearLayout(context).apply { gravity = Gravity.END }
                fun button(name: String, value: Boolean) = label(name, 16f).apply {
                    setPadding(dp(18), dp(12), dp(18), dp(12))
                    setOnClickListener {
                        answer = value
                        latch.countDown()
                    }
                }
                buttons.addView(button("Nahi", false))
                buttons.addView(button("Haan", true))
                addView(buttons)
            }
            val place = overlay(resources.displayMetrics.widthPixels - dp(32), WRAP_CONTENT)
            place.gravity = Gravity.BOTTOM
            place.y = dp(48)
            windows.addView(panel, place)
            question = panel
        }
        latch.await(30, TimeUnit.SECONDS)
        main.post {
            question?.let { windows.removeView(it) }
            question = null
        }
        return answer
    }

    private fun overlay(width: Int, height: Int) = WindowManager.LayoutParams(
        width, height,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT,
    )

    /** Shows the button, or a stop button while a task runs. */
    fun syncBubble() {
        main.post {
            val app = application as AzeApp
            val current = bubble
            if (!app.floatingButton && !app.taskRunning) {
                current?.let { windows.removeView(it) }
                bubble = null
                return@post
            }
            val button = current ?: createBubble()
            button.text = if (app.taskRunning) "■" else "A"
            button.contentDescription = if (app.taskRunning) "Stop Aze" else "Talk to Aze"
        }
    }

    private fun createBubble(): TextView {
        val button = TextView(this).apply {
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(color(R.color.on_button))
            background = rounded(R.color.button, 28)
        }
        val place = overlay(dp(56), dp(56)).apply {
            gravity = Gravity.TOP or Gravity.START
            x = resources.displayMetrics.widthPixels - dp(64)
            y = resources.displayMetrics.heightPixels / 2
        }
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        button.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = place.x
                    startY = place.y
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (moved || abs(dx) > slop || abs(dy) > slop) {
                        moved = true
                        place.x = startX + dx.toInt()
                        place.y = startY + dy.toInt()
                        windows.updateViewLayout(view, place)
                    }
                }
                MotionEvent.ACTION_UP -> if (!moved) view.performClick()
            }
            true
        }
        button.setOnClickListener {
            val app = application as AzeApp
            if (app.taskRunning) {
                app.stopTask()
            } else {
                startActivity(Intent(this, VoiceActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        windows.addView(button, place)
        bubble = button
        return button
    }

    companion object {
        /** Set only while the user has the service switched on. */
        @Volatile
        var instance: AzeAccessService? = null
            private set
    }
}
