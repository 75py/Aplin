package com.nagopy.android.aplin.acceptance

import android.app.Activity
import android.app.SearchManager
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

/**
 * The web search app during the tests. It shows the words that Aplin sent, so wrong words fail the
 * test, and the network does not matter.
 */
class ReceivedTextActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(
            TextView(this).apply {
                text = intent.getStringExtra(SearchManager.QUERY)
                gravity = Gravity.CENTER
                textSize = 20f
            },
        )
    }
}
