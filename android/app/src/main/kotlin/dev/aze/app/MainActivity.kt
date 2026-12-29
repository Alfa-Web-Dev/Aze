package dev.aze.app

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

/** Placeholder screen. Chat arrives in Phase 1. */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(
            TextView(this).apply {
                text = "Aze\nPhase 0: foundations"
                textSize = 20f
                gravity = Gravity.CENTER
            },
        )
    }
}
