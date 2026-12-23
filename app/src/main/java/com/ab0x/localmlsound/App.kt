package com.ab0x.localmlsound

import android.app.Application
import com.ab0x.localmlsound.audio.Player
import com.ab0x.localmlsound.audio.Recorder
import com.ab0x.localmlsound.data.Library
import com.ab0x.localmlsound.data.Prefs
import com.ab0x.localmlsound.engine.ModelStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class App : Application() {
    override fun onCreate() {
        super.onCreate(); ctx = this
        Prefs.init(this); Library.init(this); ModelStore.init(this)
    }
    companion object {
        lateinit var ctx: App; private set
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val player by lazy { Player(scope) }
        val recorder = Recorder()
    }
}
