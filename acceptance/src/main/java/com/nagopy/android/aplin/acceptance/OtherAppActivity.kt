package com.nagopy.android.aplin.acceptance

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

/** The app that a person uses beside Aplin. */
class OtherAppActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(
            TextView(this).apply {
                text = TEXT
                gravity = Gravity.CENTER
                textSize = 20f
            },
        )
    }

    companion object {
        const val TEXT = "Another app"
    }
}
