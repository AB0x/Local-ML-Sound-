package com.ab0x.localmlsound

import android.app.Application
import com.ab0x.localmlsound.audio.Player
import com.ab0x.localmlsound.audio.Recorder
import com.ab0x.localmlsound.data.Library
import com.ab0x.localmlsound.data.Prefs
import com.ab0x.localmlsound.data.Report
import com.ab0x.localmlsound.data.tr
import com.ab0x.localmlsound.engine.ModelStore
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class App : Application() {
    override fun onCreate() {
        super.onCreate(); ctx = this; Report.init(this)
        Prefs.init(this); Library.init(this); ModelStore.init(this)
    }
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) { super.onTrimMemory(level); if (level == TRIM_MEMORY_RUNNING_CRITICAL || level >= TRIM_MEMORY_BACKGROUND) com.ab0x.localmlsound.engine.Engines.trim() }

    companion object {
        lateinit var ctx: App; private set
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, e ->
            // A failed job must never close the app: write it down and tell the person.
            Report.note("job", e); android.os.Handler(android.os.Looper.getMainLooper()).post { android.widget.Toast.makeText(ctx, tr("Something went wrong: ", "حدث خطأ: ") + (e.message ?: e.javaClass.simpleName), android.widget.Toast.LENGTH_LONG).show() }
        })
        val player by lazy { Player(scope) }
        val recorder = Recorder()
    }
}
