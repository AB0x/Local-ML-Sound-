package com.ab0x.localmlsound

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import com.ab0x.localmlsound.data.Prefs
import com.ab0x.localmlsound.ui.AppTheme
import com.ab0x.localmlsound.ui.Nav
import com.ab0x.localmlsound.ui.Root
import com.ab0x.localmlsound.ui.Tab

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); enableEdgeToEdge(); if (b == null) take(intent)
        setContent { AppTheme { BackHandler(Nav.canBack) { Nav.back() }; Root() } }
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); take(i) }
    /** Text shared from another app goes to Speak, audio and video go to Listen. */
    private fun take(i: Intent?) {
        if (i?.action != Intent.ACTION_SEND) return
        val u = IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java)
        if (u != null) { Nav.sharedAudio = u; Nav.tab = Tab.LISTEN } else i.getStringExtra(Intent.EXTRA_TEXT)?.let { Prefs.draft = it; Nav.tab = Tab.SPEAK }
    }
}
