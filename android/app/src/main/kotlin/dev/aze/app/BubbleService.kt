package dev.aze.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

/**
 * The small "A" button that stays over other apps. It only opens [VoiceActivity];
 * it cannot see or touch the screen underneath.
 */
class BubbleService : Service() {
    private var bubble: View? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Floating button", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, SettingsActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle("Aze button chalu hai")
            .setContentText("Band karne ke liye button ko der tak dabayein")
            .setContentIntent(open)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, notification)
        }
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        show()
    }

    private fun show() {
        val windows = getSystemService(WindowManager::class.java)
        val button = TextView(this).apply {
            text = "A"
            textSize = 22f
            gravity = Gravity.CENTER
            contentDescription = "Talk to Aze"
            setTextColor(color(R.color.on_button))
            background = rounded(R.color.button, 28)
            elevation = dp(6).toFloat()
        }
        val place = WindowManager.LayoutParams(
            dp(56), dp(56),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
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
                MotionEvent.ACTION_UP -> if (!moved) {
                    if (event.eventTime - event.downTime >= ViewConfiguration.getLongPressTimeout()) {
                        (application as AzeApp).floatingButton = false
                        Toast.makeText(this, "Aze button band. Settings se dobara chalu karein.", Toast.LENGTH_SHORT).show()
                        stopSelf()
                    } else {
                        view.performClick()
                    }
                }
            }
            true
        }
        button.setOnClickListener {
            startActivity(Intent(this, VoiceActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        windows.addView(button, place)
        bubble = button
    }

    override fun onDestroy() {
        bubble?.let { getSystemService(WindowManager::class.java).removeView(it) }
        bubble = null
        super.onDestroy()
    }

    private companion object {
        const val CHANNEL = "bubble"
    }
}
