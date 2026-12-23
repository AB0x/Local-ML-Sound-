package com.ab0x.localmlsound.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.ab0x.localmlsound.audio.Decoder
import com.ab0x.localmlsound.audio.M4a
import com.ab0x.localmlsound.audio.Pcm
import com.ab0x.localmlsound.audio.Wav
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Item(val file: File, val audio: Boolean, val seconds: Float, val rate: Int, val note: String, /** False for a test sound in Recent, which is deleted after a while. */ val kept: Boolean = true) {
    val name: String get() = file.nameWithoutExtension
    val key: String get() = file.path
}
data class Voice(val id: String, val name: String, val file: File, val transcript: String, val seconds: Float)

/**
 * Everything the person makes, as plain WAV and TXT files with a small JSON next to them for notes.
 * Files the person chose to save stay for good. Sounds made while trying things out go to Recent and are deleted after [Prefs.keepDays].
 */
object Library {
    private lateinit var root: File
    val audioDir get() = File(root, "audio"); val textDir get() = File(root, "text"); private val voiceDir get() = File(root, "voices"); private val metaDir get() = File(root, "meta"); private val recentDir get() = File(root, "recent")
    /** Saved for good. */
    var items by mutableStateOf<List<Item>>(emptyList()); private set
    /** Test sounds, newest first. */
    var recent by mutableStateOf<List<Item>>(emptyList()); private set
    /** Every recording, saved or not, newest first. */
    val sounds get() = (items.filter { it.audio } + recent).sortedByDescending { it.file.lastModified() }
    fun find(f: File) = items.firstOrNull { it.file == f } ?: recent.firstOrNull { it.file == f }
    var voices by mutableStateOf<List<Voice>>(emptyList()); private set

    fun init(c: Context) { root = File(c.filesDir, "library"); listOf(audioDir, textDir, voiceDir, metaDir, recentDir).forEach { it.mkdirs() }; moveOldTests(); refresh() }

    /** Version 1.0 put every test into Files. Those are recognised by their note (the model that made them) and get the full time in Recent. */
    private fun moveOldTests() {
        if (Prefs.movedToRecent >= 0) return
        val made = com.ab0x.localmlsound.engine.Catalog.all.filter { it.kind == com.ab0x.localmlsound.engine.Kind.TTS }.map { it.name } + "OpenVoice"; var n = 0
        audioDir.listFiles().orEmpty().filter { it.extension == "wav" }.forEach { f -> val t = note(f); if (made.any { t == it || t.startsWith("$it · ") }) { val to = File(recentDir, f.name); if (f.renameTo(to)) { to.setLastModified(System.currentTimeMillis()); n++ } } }
        if (n > 0 && Prefs.keepDays == 0) Prefs.keepDays = 2
        Prefs.movedToRecent = n
    }

    private const val DAY = 86_400_000L
    /** Milliseconds until a test sound is deleted. */
    fun left(i: Item) = i.file.lastModified() + maxOf(Prefs.keepDays, 1) * DAY - System.currentTimeMillis()
    /** Deletes expired tests, except the one on screen or playing. */
    private fun purge() { val busy = setOfNotNull(com.ab0x.localmlsound.engine.Speak.file, com.ab0x.localmlsound.engine.Revoice.file, com.ab0x.localmlsound.ui.Nav.editing?.file).map { it.path }
        recentDir.listFiles().orEmpty().filter { it.path !in busy && it.lastModified() + maxOf(Prefs.keepDays, 1) * DAY < System.currentTimeMillis() }.forEach { it.delete(); metaOf(it).delete() } }
    fun expiredIf(days: Int) = recent.count { it.file.lastModified() + maxOf(days, 1) * DAY < System.currentTimeMillis() }

    /** Stores a test sound in Recent, or nothing when tests are not stored. */
    fun saveTest(name: String, p: Pcm, note: String): File? { if (Prefs.keepDays == 0) return null; val f = free(recentDir, name, "wav"); Wav.write(f, p); metaOf(f).writeText(JSONObject().put("note", note).toString()); refresh(); return f }
    /** Moves a test sound to the saved files. */
    @Synchronized fun keep(i: Item, name: String = i.name): File { if (i.kept) return i.file; val same = File(audioDir, i.file.name); val n = if (clean(name) == i.name && !same.exists()) same else free(audioDir, name, "wav"); val m = metaOf(i.file); if (!i.file.renameTo(n)) error(tr("Could not save the file", "تعذر حفظ الملف")); if (m.exists()) m.renameTo(metaOf(n)); n.setLastModified(System.currentTimeMillis())
        if (com.ab0x.localmlsound.engine.Speak.file == i.file) com.ab0x.localmlsound.engine.Speak.file = n; if (com.ab0x.localmlsound.engine.Revoice.file == i.file) com.ab0x.localmlsound.engine.Revoice.file = n
        refresh(); return n }
    fun clearRecent() { recentDir.listFiles().orEmpty().forEach { it.delete(); metaOf(it).delete() }; refresh() }

    @Synchronized fun refresh() {
        purge()
        val a = audioDir.listFiles().orEmpty().filter { it.extension == "wav" }.mapNotNull { f -> Wav.info(f)?.let { Item(f, true, it.second, it.first, note(f)) } }
        val t = textDir.listFiles().orEmpty().filter { it.extension in setOf("txt", "srt") }.map { Item(it, false, 0f, 0, note(it)) }
        recent = recentDir.listFiles().orEmpty().filter { it.extension == "wav" }.mapNotNull { f -> Wav.info(f)?.let { Item(f, true, it.second, it.first, note(f), false) } }.sortedByDescending { it.file.lastModified() }
        items = (a + t).sortedByDescending { it.file.lastModified() }
        voices = voiceDir.listFiles().orEmpty().filter { it.extension == "json" }.mapNotNull { j ->
            runCatching { val o = JSONObject(j.readText()); val w = File(voiceDir, j.nameWithoutExtension + ".wav"); Voice(j.nameWithoutExtension, o.getString("name"), w, o.optString("text"), Wav.info(w)!!.second) }.getOrNull()
        }.sortedBy { it.name.lowercase() }
    }

    private fun metaOf(f: File) = File(metaDir, f.name + ".json")
    private fun note(f: File) = runCatching { JSONObject(metaOf(f).readText()).optString("note") }.getOrDefault("")

    fun clean(n: String) = n.replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]"), " ").replace(Regex("\\s+"), " ").trim().trim('.').take(60).ifBlank { stamp() }
    fun stamp(): String = SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.US).format(Date())
    private fun free(dir: File, name: String, ext: String): File { val n = clean(name); var f = File(dir, "$n.$ext"); var i = 2; while (File(audioDir, f.name).exists() || File(recentDir, f.name).exists() || f.exists()) f = File(dir, "$n (${i++}).$ext"); return f }

    fun saveAudio(name: String, p: Pcm, note: String = ""): File { val f = free(audioDir, name, "wav"); Wav.write(f, p); if (note.isNotEmpty()) metaOf(f).writeText(JSONObject().put("note", note).toString()); refresh(); return f }
    fun overwriteAudio(f: File, p: Pcm) { val t = File(f.path + ".tmp"); Wav.write(t, p); t.renameTo(f); refresh() }
    fun saveText(name: String, s: String, ext: String = "txt", note: String = ""): File { val f = free(textDir, name, ext); f.writeText(s); if (note.isNotEmpty()) metaOf(f).writeText(JSONObject().put("note", note).toString()); refresh(); return f }
    fun overwriteText(f: File, s: String) { f.writeText(s); refresh() }
    /** Renaming a test sound also saves it: a name means it matters. */
    fun rename(i: Item, name: String): File { if (!i.kept) return keep(i, name); val n = free(i.file.parentFile!!, name, i.file.extension); if (clean(name) == i.name) return i.file; metaOf(i.file).takeIf { it.exists() }?.renameTo(metaOf(n)); i.file.renameTo(n); refresh(); return n }
    fun delete(i: Item) { i.file.delete(); metaOf(i.file).delete(); refresh() }

    fun addVoice(name: String, p: Pcm, text: String): Voice {
        val id = "v" + System.currentTimeMillis(); Wav.write(File(voiceDir, "$id.wav"), p)
        File(voiceDir, "$id.json").writeText(JSONObject().put("name", name.trim().ifBlank { stamp() }).put("text", text.trim()).toString()); refresh()
        return voices.first { it.id == id }
    }
    fun updateVoice(v: Voice, name: String, text: String) { File(voiceDir, "${v.id}.json").writeText(JSONObject().put("name", name.trim().ifBlank { v.name }).put("text", text.trim()).toString()); refresh() }
    fun deleteVoice(v: Voice) { v.file.delete(); File(voiceDir, "${v.id}.json").delete(); if (Prefs.voiceId == v.id) Prefs.voiceId = ""; refresh() }

    fun displayName(c: Context, u: Uri): String = runCatching { c.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull()?.substringBeforeLast('.') ?: stamp()
    fun import(c: Context, u: Uri, onProgress: (Float) -> Unit = {}): File {
        val type = c.contentResolver.getType(u).orEmpty(); val name = displayName(c, u)
        return if (type.startsWith("text/") || type == "application/x-subrip") saveText(name, c.contentResolver.openInputStream(u)!!.use { it.readBytes().toString(Charsets.UTF_8) })
        else saveAudio(name, Decoder.decode(c, u, onProgress = onProgress), tr("Imported", "مستورد"))
    }

    fun m4a(c: Context, i: Item): File { val f = File(c.cacheDir, i.name + ".m4a"); f.delete(); M4a.write(f, Wav.read(i.file)); return f }
    fun shareIntent(c: Context, f: File): Intent {
        val u = FileProvider.getUriForFile(c, "com.ab0x.localmlsound.files", f)
        return Intent.createChooser(Intent(Intent.ACTION_SEND).setType(mime(f)).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).also { it.clipData = android.content.ClipData.newRawUri("", u) }, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    fun mime(f: File) = when (f.extension) { "wav" -> "audio/x-wav"; "m4a" -> "audio/mp4"; "srt" -> "application/x-subrip"; else -> "text/plain" }

    /** Copies to Downloads/Local ML Sound, where any app can see it. */
    fun export(c: Context, f: File): String {
        if (Build.VERSION.SDK_INT >= 29) {
            val v = ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, f.name); put(MediaStore.Downloads.MIME_TYPE, mime(f)); put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Local ML Sound") }
            val u = c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: error("Cannot write to Downloads")
            c.contentResolver.openOutputStream(u)!!.use { o -> f.inputStream().use { it.copyTo(o) } }
        } else f.copyTo(File(c.getExternalFilesDir(null), f.name), true)
        return "Downloads/Local ML Sound/${f.name}"
    }
    fun bytes() = root.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
}
