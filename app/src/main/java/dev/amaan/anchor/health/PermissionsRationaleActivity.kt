package dev.amaan.anchor.health

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

/** Privacy rationale shown from Health Connect's permission screen. */
class PermissionsRationaleActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(
            TextView(this).apply {
                text = "anchor reads your sleep sessions to know when you woke. read-only, nothing leaves the phone."
                setPadding(48, 48, 48, 48)
            },
        )
    }
}
