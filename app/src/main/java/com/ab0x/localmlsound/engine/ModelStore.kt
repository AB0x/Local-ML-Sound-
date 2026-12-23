package com.ab0x.localmlsound.engine

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.mutableStateMapOf
import com.ab0x.localmlsound.App
import com.ab0x.localmlsound.data.Prefs
import com.ab0x.localmlsound.data.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

sealed interface DlState {
    data class Downloading(val done: Long, val total: Long, val bytesPerSec: Long) : DlState
    data class Unpacking(val part: Float) : DlState
    data class Paused(val done: Long, val total: Long) : DlState
    data class Failed(val why: String) : DlState
    data object Waiting : DlState
    data object Ready : DlState
}

/** Downloads (with resume), unpacks and deletes models. A model is ready only when its ".ok" file exists. */
object ModelStore {
    private lateinit var root: File
    val state = mutableStateMapOf<String, DlState>()
    private val jobs = HashMap<String, Job>()
    private val gate = Semaphore(2)

    fun init(c: Context) {
        root = File(c.filesDir, "models").apply { mkdirs() }
        for (m in Catalog.all) if (File(dir(m), ".ok").exists()) state[m.id] = DlState.Ready
            else { val p = parts(m).sumOf { it.length() }; if (p > 0) state[m.id] = DlState.Paused(p, m.bytes) }
    }
    fun dir(m: Model) = File(root, m.id)
    private fun parts(m: Model) = m.files.indices.map { File(root, "${m.id}.$it.part") }.filter { it.exists() }
    fun ready(m: Model) = state[m.id] is DlState.Ready
    fun ready(id: String) = state[id] is DlState.Ready
    fun installedBytes(m: Model) = dir(m).walkBottomUp().filter { it.isFile }.sumOf { it.length() }
    fun totalBytes() = root.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
    fun freeBytes() = root.usableSpace
    val busy get() = jobs.values.any { it.isActive }

    fun start(m: Model) {
        if (jobs[m.id]?.isActive == true || ready(m)) return
        state[m.id] = DlState.Waiting
        WorkService.ensure()
        jobs[m.id] = App.scope.launch {
            try {
                gate.withPermit { withContext(Dispatchers.IO) { fetch(m) } }
                state[m.id] = DlState.Ready
                if (m.kind == Kind.TTS && Catalog.find(Prefs.ttsModel)?.let(::ready) != true) Prefs.ttsModel = m.id
                if (m.kind == Kind.STT && Catalog.find(Prefs.sttModel)?.let(::ready) != true) Prefs.sttModel = m.id
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                state[m.id] = DlState.Failed(if (e is IOException && e.message?.contains("resolve") == true) tr("No internet connection. Tap to try again.", "لا يوجد اتصال بالإنترنت. اضغط للمحاولة مرة أخرى.") else e.message ?: e.javaClass.simpleName)
            }
        }
    }
    fun pause(m: Model) { jobs.remove(m.id)?.cancel(); val p = parts(m).sumOf { it.length() }; if (p > 0) state[m.id] = DlState.Paused(p, m.bytes) else state.remove(m.id) }
    fun delete(m: Model) {
        jobs.remove(m.id)?.cancel(); Engines.release(m.id); dir(m).deleteRecursively(); m.files.indices.forEach { File(root, "${m.id}.$it.part").delete() }; state.remove(m.id)
        if (Prefs.ttsModel == m.id) Prefs.ttsModel = Catalog.all.firstOrNull { it.kind == Kind.TTS && ready(it) }?.id.orEmpty()
        if (Prefs.sttModel == m.id) Prefs.sttModel = Catalog.all.firstOrNull { it.kind == Kind.STT && ready(it) }?.id.orEmpty()
    }

    private suspend fun fetch(m: Model) {
        // An archive and its unpacked files exist together for a moment, so it needs room twice.
        val need = m.bytes + m.files.filter { it.saveAs == null }.sumOf { it.bytes } * 3 / 2 + 50_000_000 - parts(m).sumOf { it.length() }
        check(freeBytes() > need) { tr("Not enough free space: about ${mb(need)} needed.", "المساحة غير كافية: يلزم نحو ${mb(need)}.") }
        val d = dir(m); d.deleteRecursively(); d.mkdirs(); var before = 0L
        for ((i, f) in m.files.withIndex()) {
            val part = File(root, "${m.id}.$i.part"); val base = before
            download(f.url, part, f.bytes) { done, speed -> state[m.id] = DlState.Downloading(base + done, m.bytes, speed) }
            before += f.bytes
        }
        for ((i, f) in m.files.withIndex()) {
            val part = File(root, "${m.id}.$i.part")
            if (f.saveAs != null) { val out = File(d, f.saveAs); out.parentFile!!.mkdirs(); if (!part.renameTo(out)) part.copyTo(out, true) }
            else try { unpack(f.url, part, d) { state[m.id] = DlState.Unpacking(it) } } catch (e: CancellationException) { throw e } catch (e: Exception) { part.delete(); throw IOException(tr("The download was damaged. Tap to download again.", "الملف المحمّل تالف. اضغط لإعادة التحميل.") + " (${e.message})") }
            part.delete()
        }
        File(d, ".ok").writeText("ok")
    }

    private suspend fun download(url: String, part: File, expect: Long, onBytes: (Long, Long) -> Unit) {
        var tries = 0
        while (true) {
            kotlin.coroutines.coroutineContext.ensureActive()
            var have = part.length(); if (expect in 1..have) return
            try {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 20_000; c.readTimeout = 30_000; c.setRequestProperty("User-Agent", "LocalMLSound"); c.setRequestProperty("Accept-Encoding", "identity")
                if (have > 0) c.setRequestProperty("Range", "bytes=$have-")
                val code = c.responseCode
                if (code == 416) { c.disconnect(); if (expect <= 0 || have == expect) return; part.delete(); continue }
                if (code !in 200..299) throw IOException(tr("The server answered with error $code", "ردّ الخادم بالخطأ $code"))
                if (code == 200 && have > 0) { part.delete(); have = 0 }
                val total = have + c.contentLengthLong; var t0 = System.nanoTime(); var mark = have; var speed = 0L
                c.inputStream.use { i -> java.io.FileOutputStream(part, have > 0).use { o ->
                    val b = ByteArray(1 shl 16); onBytes(have, 0)
                    while (true) {
                        kotlin.coroutines.coroutineContext.ensureActive(); val n = i.read(b); if (n < 0) break; o.write(b, 0, n); have += n
                        val dt = System.nanoTime() - t0; if (dt > 400_000_000) { speed = (have - mark) * 1_000_000_000 / dt; mark = have; t0 = System.nanoTime(); onBytes(have, speed); tries = 0 }
                    }
                } }
                if (total > have) throw IOException("Connection closed early")
                return
            } catch (e: CancellationException) { throw e } catch (e: IOException) { if (++tries > 4) throw e; kotlinx.coroutines.delay(1500L * tries) }
        }
    }

    /** Test recordings and espeak data inside the archives are not used by the app, so they are not written to disk. */
    private fun wanted(p: String) = !p.contains("espeak-ng-data/") && !p.contains("test_wavs/") && !p.endsWith(".py") && !p.endsWith(".sh") && !p.contains("..")

    private suspend fun unpack(url: String, f: File, d: File, onPart: (Float) -> Unit) {
        val ctx = kotlin.coroutines.coroutineContext; val size = f.length().toFloat(); var read = 0L; var last = 0L
        val counting: InputStream = object : FilterInputStream(f.inputStream().buffered(1 shl 18)) {
            private fun tick(n: Int): Int { if (n > 0) { read += n; if (read - last > size / 100) { last = read; ctx.ensureActive(); onPart(read / size) } }; return n }
            override fun read() = super.read().also { if (it >= 0) tick(1) }
            override fun read(b: ByteArray, o: Int, l: Int) = tick(super.read(b, o, l))
        }
        fun put(name: String, s: InputStream) { val out = File(d, name); out.parentFile!!.mkdirs(); out.outputStream().use { s.copyTo(it, 1 shl 16) } }
        onPart(0f)
        if (url.endsWith(".zip")) ZipInputStream(counting).use { z -> while (true) { val e = z.nextEntry ?: break; if (!e.isDirectory && wanted(e.name)) put(e.name.substringAfterLast('/'), z) } }
        else TarArchiveInputStream(BZip2CompressorInputStream(counting, true)).use { t -> while (true) { val e = t.nextEntry ?: break; val n = e.name.removePrefix("./").substringAfter('/'); if (!e.isDirectory && n.isNotEmpty() && wanted(e.name)) put(n, t) } }
    }
    /** Wrapped so that "63 MB" keeps its order inside Arabic text. */
    fun mb(b: Long): String = "\u2066" + size(b) + "\u2069"
    private fun size(b: Long): String = if (b >= 1_000_000_000) String.format(java.util.Locale.US, "%.1f GB", b / 1e9) else if (b >= 10_000_000 || b == 0L) "${b / 1_000_000} MB" else String.format(java.util.Locale.US, "%.1f MB", b / 1e6)
}
