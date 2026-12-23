package com.ab0x.localmlsound.engine

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.ab0x.localmlsound.App
import com.ab0x.localmlsound.MainActivity
import com.ab0x.localmlsound.R
import com.ab0x.localmlsound.data.tr
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Keeps downloads and long jobs alive when the app is in the background, with one progress notification. */
class WorkService : Service() {
    private var job: Job? = null
    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        try { ServiceCompat.startForeground(this, 1, note(tr("Working…", "جارٍ العمل…"), -1f), if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0) } catch (e: Exception) { com.ab0x.localmlsound.data.Report.note("service", e); stopSelf(); return START_NOT_STICKY }
        up = true
        if (job?.isActive != true) job = App.scope.launch {
            var idle = 0
            while (idle < 3) {
                val s = status(); if (s == null) idle++ else { idle = 0; getSystemService(NotificationManager::class.java).notify(1, note(s.first, s.second)) }
                delay(700)
            }
            up = false; stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
        }
        return START_NOT_STICKY
    }
    override fun onTimeout(startId: Int, fgsType: Int) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
    override fun onDestroy() { up = false; job?.cancel(); super.onDestroy() }

    private fun status(): Pair<String, Float>? {
        if (Speak.job.running) return tr("Creating speech", "جارٍ توليد الكلام") to Speak.job.progress
        if (Listen.job.running) return tr("Writing text from speech", "جارٍ تحويل الكلام إلى نص") to Listen.job.progress
        if (!ModelStore.busy) return null
        val d = ModelStore.state.values.filterIsInstance<DlState.Downloading>()
        return if (d.isNotEmpty()) tr("Downloading models", "جارٍ تحميل النماذج") to d.sumOf { it.done }.toFloat() / d.sumOf { it.total }.coerceAtLeast(1) else tr("Unpacking model", "جارٍ فك ضغط النموذج") to -1f
    }
    private fun note(t: String, p: Float) = NotificationCompat.Builder(this, CH).setSmallIcon(R.drawable.ic_note).setContentTitle(t).setOngoing(true).setOnlyAlertOnce(true)
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).setProgress(100, (p * 100).toInt().coerceIn(0, 100), p < 0).build()

    companion object {
        private const val CH = "work"
        /** True while the service is showing progress, so it is not started a second time just as it is stopping. */
        @Volatile private var up = false
        fun ensure() {
            if (up) return
            val c = App.ctx; c.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CH, tr("Progress", "التقدّم"), NotificationManager.IMPORTANCE_LOW))
            runCatching { c.startForegroundService(Intent(c, WorkService::class.java)) }
        }
    }
}
