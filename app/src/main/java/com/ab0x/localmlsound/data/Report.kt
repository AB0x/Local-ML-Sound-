package com.ab0x.localmlsound.data

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ab0x.localmlsound.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Problem reports. They stay on the phone; the person decides whether to copy or share one. */
object Report {
    private lateinit var dir: File
    private val crash get() = File(dir, "crash.txt"); private val log get() = File(dir, "problems.txt"); private val stepFile get() = File(dir, "step.txt"); private val seen get() = File(dir, "seen.txt")
    /** Set when the app closed by itself last time and the person has not dealt with it yet. */
    var lastCrash by mutableStateOf<String?>(null); private set

    fun init(c: Context) {
        dir = File(c.filesDir, "reports").apply { mkdirs() }
        val step = runCatching { stepFile.readText() }.getOrDefault("")
        val exits = if (Build.VERSION.SDK_INT >= 30) runCatching { exits(c) }.getOrDefault("") else ""
        val java = runCatching { crash.readText() }.getOrDefault("")
        if (java.isNotEmpty() || exits.isNotEmpty()) { lastCrash = head() + (if (step.isNotEmpty()) "Last step: $step\n" else "") + exits + java; crash.delete(); runCatching { log.appendText("\n\n" + lastCrash) } }
        stepFile.delete()
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e -> runCatching { crash.writeText("${time()} thread ${t.name}\n${e.stackTraceToString().take(6000)}") }; old?.uncaughtException(t, e) }
    }
    private fun time() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
    private fun head() = "Local ML Sound ${BuildConfig.VERSION_NAME}, ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n"

    /** Crashes inside the native speech libraries leave no Kotlin trace, so Android is asked why the app ended. */
    private fun exits(c: Context): String {
        val last = runCatching { seen.readText().toLong() }.getOrDefault(0L); val l = c.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 5); l.firstOrNull()?.let { seen.writeText(it.timestamp.toString()) }
        if (last == 0L) return ""
        val x = l.firstOrNull { it.timestamp > last } ?: return ""
        val why = when (x.reason) { ApplicationExitInfo.REASON_CRASH_NATIVE -> "crash in a speech library"; ApplicationExitInfo.REASON_LOW_MEMORY -> if (x.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE) "phone ran out of memory" else return ""; ApplicationExitInfo.REASON_ANR -> "app stopped responding"; else -> return "" }
        val trace = if (x.reason == ApplicationExitInfo.REASON_CRASH_NATIVE) runCatching { x.traceInputStream?.use { s -> Regex("[\\x20-\\x7e]{6,}").findAll(String(s.readBytes(), Charsets.ISO_8859_1)).map { it.value }.filter { ".so" in it || "SIG" in it || "Abort" in it }.distinct().take(25).joinToString("\n") } }.getOrNull().orEmpty() else ""
        return "Android says: $why (${x.description ?: ""}), memory ${x.pss / 1024} MB\n$trace\n"
    }
    /** What the app is about to do; kept on disk so it survives a native crash. */
    fun step(s: String) { runCatching { stepFile.writeText("${time()} $s") } }
    fun note(where: String, e: Throwable) { runCatching { if (log.length() > 200_000) log.delete(); log.appendText("\n\n${head()}${time()} $where\n${e.stackTraceToString().take(3000)}") } }
    fun dismiss() { lastCrash = null }
    fun all() = runCatching { log.readText().trim() }.getOrDefault("")
    fun clear() { log.delete() }
}
