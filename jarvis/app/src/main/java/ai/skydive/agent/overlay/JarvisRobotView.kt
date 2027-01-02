package ai.skydive.agent.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import ai.skydive.agent.core.AgentMode
import ai.skydive.agent.service.VoiceOrbState
import kotlin.math.sin

/**
 * The floating button: a plain circle. It redraws only while listening, thinking or speaking,
 * so it costs nothing while idle on a slow phone.
 */
class JarvisRobotView(context: Context) : View(context) {

    companion object {
        internal fun computeSpeakingScale(
            orbState: VoiceOrbState,
            smoothVoiceAmp: Float,
            breatheWave: Float,
            isLoadingProgress: Boolean = false
        ): Float {
            val subtleBreathe = breatheWave * 0.008f
            return when {
                isLoadingProgress -> (1.02f + subtleBreathe)
                orbState == VoiceOrbState.SPEAKING -> (1.012f + subtleBreathe * 0.7f)
                orbState == VoiceOrbState.LISTENING -> (1.01f + subtleBreathe)
                orbState == VoiceOrbState.THINKING -> (1.01f + subtleBreathe)
                else -> (1.0f + breatheWave * 0.01f)
            }
        }

        internal fun computeProgressSweepDeg(percent: Int?): Float =
            percent?.coerceIn(0, 100)?.let { 360f * (it / 100f) } ?: 0f
    }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val arc = RectF()
    private var mode = AgentMode.ACT
    private var orb = VoiceOrbState.IDLE
    private var level = 0f
    private var progress: Int? = null
    private var active = false
    private var quit: ValueAnimator? = null

    var minimalFloating = false

    // The circle has one look; these exist for the overlay's calls.
    fun setCharacter(newId: String) = Unit
    fun setShowStatusJewel(show: Boolean) = Unit
    fun setDragLean(leanNormalized: Float) = Unit
    fun triggerGreetingWave(label: String = "") = invalidate()
    fun triggerMood(mood: String, durationMs: Long = 1400L) = invalidate()
    fun triggerSpinCelebrate() = triggerTapBounce()

    fun triggerTapBounce() {
        if (!active) return
        animate().scaleX(0.88f).scaleY(0.88f).setDuration(90L)
            .withEndAction { animate().scaleX(1f).scaleY(1f).setDuration(120L).start() }
            .start()
    }

    fun setProgressPercent(percent: Int?, label: String = "") {
        progress = percent?.coerceIn(1, 100)
        contentDescription = if (progress == null) "Aze" else "Aze, $label $progress percent"
        invalidate()
    }

    fun updateState(
        newMode: AgentMode,
        newOrbState: VoiceOrbState,
        newMicRms: Float,
        newSpeakAmplitude: Float = 0f
    ) {
        mode = newMode
        orb = newOrbState
        level = when (newOrbState) {
            VoiceOrbState.LISTENING -> (newMicRms / 10f).coerceIn(0f, 1f)
            VoiceOrbState.SPEAKING -> newSpeakAmplitude.coerceIn(0f, 1f)
            else -> 0f
        }
        invalidate()
    }

    fun playQuitAnimation(onComplete: () -> Unit) {
        quit?.cancel()
        animate().alpha(0f).scaleX(0.4f).scaleY(0.4f).setDuration(220L).withEndAction(onComplete).start()
    }

    fun setAnimationActive(isActive: Boolean) {
        active = isActive
        if (isActive) {
            alpha = 1f
            scaleX = 1f
            scaleY = 1f
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val side = minOf(width, height).toFloat()
        if (side <= 4f) return
        val cx = width / 2f
        val cy = height / 2f
        val moving = active && orb != VoiceOrbState.IDLE && mode != AgentMode.PAUSE
        val wave = if (moving) sin((System.currentTimeMillis() % 1_600L) / 1_600f * 6.2832f) else 0f
        val base = side * (if (minimalFloating) 0.22f else 0.26f)
        val radius = base * computeSpeakingScale(orb, level, wave, progress != null) + base * 0.35f * level

        fill.color = Color.parseColor(if (mode == AgentMode.PAUSE) "#6B6B6B" else "#111111")
        canvas.drawCircle(cx, cy, radius, fill)
        ring.strokeWidth = side * 0.025f
        ring.color = Color.parseColor("#F2F2F2")
        canvas.drawCircle(cx, cy, radius, ring)
        fill.color = ring.color
        val dot = radius * (if (moving) 0.30f + 0.08f * wave else 0.30f)
        canvas.drawCircle(cx, cy, dot, fill)

        progress?.let {
            val outer = radius + side * 0.06f
            arc.set(cx - outer, cy - outer, cx + outer, cy + outer)
            ring.strokeWidth = side * 0.04f
            ring.color = Color.parseColor("#2F7CF6")
            canvas.drawArc(arc, -90f, computeProgressSweepDeg(it), false, ring)
        }
        if (moving) postInvalidateDelayed(50L)
    }
}
