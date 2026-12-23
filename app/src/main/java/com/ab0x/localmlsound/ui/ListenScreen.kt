package com.ab0x.localmlsound.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.ab0x.localmlsound.App
import com.ab0x.localmlsound.audio.Decoder
import com.ab0x.localmlsound.audio.Wav
import com.ab0x.localmlsound.data.Library
import com.ab0x.localmlsound.data.Prefs
import com.ab0x.localmlsound.data.tr
import com.ab0x.localmlsound.engine.*

/** Runs [go] with the microphone allowed, asking first if needed. */
@Composable fun rememberMic(go: () -> Unit): () -> Unit {
    val ctx = LocalContext.current; val act by rememberUpdatedState(go)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) act() else toast(tr("Allow the microphone in the phone's settings to record", "اسمح باستخدام الميكروفون من إعدادات الهاتف للتسجيل")) }
    return { if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) act() else ask.launch(Manifest.permission.RECORD_AUDIO) }
}

@Composable fun ListenScreen() = Page(tr("Listen", "استماع"), tr("Turn speech into text, on this phone", "حوّل الكلام إلى نص على هاتفك")) {
    val ctx = LocalContext.current; val m = Catalog.find(Prefs.sttModel)?.takeIf(ModelStore::ready); val job = Listen.job; var translate by remember { mutableStateOf(false) }
    if (m == null) { Starter(tr("First, download a listening model", "أولًا، حمّل نموذج استماع"), tr("Models are downloaded once and then work without internet.", "تُحمّل النماذج مرة واحدة ثم تعمل دون إنترنت."), Catalog.starterStt) { Nav.models(Kind.STT) }; return@Page }
    val lang = if (m.langs.size == 1) m.langs.first() else Prefs.sttLang; val tran = translate && m.id in setOf("whisper-base", "whisper-small")
    fun open(u: Uri) = Listen.start(Library.displayName(ctx, u), m, lang, tran, Prefs.threads) { Decoder.decode(ctx, u) }
    LaunchedEffect(Nav.sharedAudio) { Nav.sharedAudio?.let { Nav.sharedAudio = null; open(it) } }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(::open) }
    val mic = rememberMic { App.player.stop(); Listen.startLive(m, lang, tran, Prefs.threads) }

    ModelPicker(Kind.STT, m, { Prefs.sttModel = it.id }) { Nav.models(Kind.STT) }
    if (m.langs.size > 1) Chips { listOf("auto" to tr("Detect language", "كشف اللغة"), "ar" to tr("Arabic", "العربية"), "en" to tr("English", "الإنجليزية")).forEach { (k, t) -> Pick(t, Prefs.sttLang == k) { Prefs.sttLang = k } } }
    if (m.id in setOf("whisper-base", "whisper-small")) Toggle(tr("Translate to English", "ترجمة إلى الإنجليزية"), tr("Whisper can write English text from Arabic speech.", "يستطيع Whisper كتابة نص إنجليزي من كلام عربي."), translate) { translate = it }
    Panel {
        if (Listen.live) {
            val r = App.recorder; val lv = remember { mutableStateListOf<Float>() }; LaunchedEffect(r.seconds) { lv += r.level; if (lv.size > 90) lv.removeAt(0) }
            Row { Text(clock(r.seconds), style = MaterialTheme.typography.headlineSmall); Spacer(Modifier.weight(1f)); Tag(tr("Listening", "يستمع"), MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer) }
            Wave(List(90 - lv.size) { 0f } + lv, live = true)
            LiveText()
            Big(tr("Finish", "إنهاء"), Icons.Outlined.Stop, live = true) { Listen.stopLive() }
        } else if (job.running) Big(tr("Stop", "إيقاف"), Icons.Outlined.Stop, live = true) { Listen.stop() }
        else {
            Big(tr("Start speaking", "ابدأ الكلام"), Icons.Outlined.Mic, !Speak.job.running) { mic() }
            OutlinedButton({ file.launch(arrayOf("audio/*", "video/*")) }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !Speak.job.running) { Icon(Icons.Outlined.AudioFile, null); Spacer(Modifier.width(8.dp)); Text(tr("Open audio or video", "افتح ملفًا صوتيًا أو فيديو")) }
            Dim(tr("Words appear while you speak, and each sentence is corrected when you pause.", "تظهر الكلمات أثناء كلامك، وتُصحَّح كل جملة عند توقفك."))
        }
    }
    job.error?.let { Oops(it) }
    if (!Listen.live && (Listen.segs.isNotEmpty() || Listen.partial.isNotEmpty())) Panel {
        Row { H(tr("Text", "النص"), Modifier.weight(1f)); Dim(tr("Tap a line to hear it", "اضغط على السطر لسماعه")) }
        val src = Listen.source
        Listen.segs.forEach { s -> Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable(src != null) { src?.let { App.player.play("seg${s.start}", it.slice((s.start * it.rate).toInt(), (s.end * it.rate).toInt())) } }.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { Text(clock(s.start), style = MonoText, color = MaterialTheme.colorScheme.primary); Text(s.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge.auto) } }
        if (Listen.partial.isNotEmpty()) Text(Listen.partial, style = MaterialTheme.typography.bodyLarge.auto, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!job.running) { val name = Listen.title.ifBlank { Listen.text.split(Regex("\\s+")).take(6).joinToString(" ") }
            if (src != null) PlayBar("stt-src", src)
            Chips {
                Small(Icons.Outlined.ContentCopy, tr("Copy", "نسخ")) { copyText(ctx, Listen.text) }
                Small(Icons.Outlined.Save, tr("Save text", "حفظ النص")) { Library.saveText(name, Listen.text, note = m.name); toast(tr("Saved in Files", "حُفظ في الملفات")) }
                Small(Icons.Outlined.Subtitles, tr("Save subtitles (SRT)", "حفظ ترجمة SRT")) { Library.saveText(name, Listen.srt(), "srt", m.name); toast(tr("Saved in Files", "حُفظ في الملفات")) }
                if (src != null) Small(Icons.Outlined.AudioFile, tr("Save audio", "حفظ الصوت")) { Library.saveAudio(name, src, tr("Recording", "تسجيل")); toast(tr("Saved in Files", "حُفظ في الملفات")) }
                Small(Icons.AutoMirrored.Outlined.VolumeUp, tr("Read aloud", "اقرأه بصوت")) { Prefs.draft = Listen.text; Nav.tab = Tab.SPEAK } } }
    } else if (job.stats != null && !job.running) Dim(tr("No speech was found in this recording.", "لم يُعثر على كلام في هذا التسجيل."))
    Chain(Listen.stages, job); job.stats?.let { Tech(it) }
}

/** Live captions: finished sentences in full colour, the sentence being spoken in teal, always scrolled to the newest words. */
@Composable private fun LiveText() {
    val scroll = rememberScrollState(); val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    LaunchedEffect(Listen.segs.size, Listen.partial) { scroll.animateScrollTo(scroll.maxValue) }
    Column(Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 340.dp).verticalScroll(scroll).testTag("live"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (Listen.segs.isEmpty() && Listen.partial.isEmpty()) Dim(if (Listen.stages[2].st == St.RUN && Listen.stages[1].st == St.IDLE) tr("Loading the model. You can already speak.", "جارٍ تحميل النموذج. يمكنك الكلام من الآن.") else tr("Say something in Arabic or English.", "قل شيئًا بالعربية أو الإنجليزية."))
        Listen.segs.forEach { Text(it.text, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleLarge.auto) }
        if (Listen.partial.isNotEmpty()) Text(Listen.partial, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleLarge.auto, color = MaterialTheme.colorScheme.primary)
    }
    if (Listen.delay > 0) Dim(tr("Each update takes ${f1(Listen.delay)} s", "كل تحديث يستغرق ${f1(Listen.delay)} ث"))
}
