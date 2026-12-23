package com.ab0x.localmlsound.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.ab0x.localmlsound.App
import com.ab0x.localmlsound.audio.Decoder
import com.ab0x.localmlsound.audio.Pcm
import com.ab0x.localmlsound.audio.Wav
import com.ab0x.localmlsound.data.*
import com.ab0x.localmlsound.engine.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val READ_AR = "في كل صباح أفتح النافذة وأستمع إلى أصوات المدينة، ثم أكتب خطة يومي وأبدأ العمل بهدوء وتركيز."
private val READ_EN = "Every morning I open the window, listen to the sounds of the city, then plan my day and start working calmly."

private object Draft { var pcm by mutableStateOf<Pcm?>(null); var original: Pcm? = null; var text by mutableStateOf(""); var name by mutableStateOf(""); var ok by mutableStateOf(false); var busy by mutableStateOf(""); var error by mutableStateOf<String?>(null)
    fun set(p: Pcm) { val q = Pcm(p.samples, p.rate).normalize(-3f).let { if (it.seconds > 30) it.slice(0, it.rate * 30) else it }; pcm = q; original = q; error = null }
    fun clear() { pcm = null; original = null; text = ""; name = ""; ok = false; error = null } }

@Composable fun CloneScreen() = Page(tr("Clone", "استنساخ الصوت"), tr("Teach the phone a voice from a short sample", "علّم الهاتف صوتًا من عيّنة قصيرة")) {
    val ctx = LocalContext.current; val rec = App.recorder; val job = Revoice.job; var recording by remember { mutableStateOf(false) }; var arText by remember { mutableStateOf(Prefs.arabicUi) }
    fun load(u: Uri) { Draft.busy = tr("Opening the file", "جارٍ فتح الملف"); App.scope.launch { try { Draft.set(withContext(Dispatchers.IO) { Decoder.decode(ctx, u, 60) }) } catch (e: Exception) { Draft.error = e.message } finally { Draft.busy = "" } } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(::load) }
    val mic = rememberMic { App.player.stop(); Draft.clear(); recording = true; Draft.text = if (arText) READ_AR else READ_EN; rec.start(App.scope, { Draft.error = it; recording = false }) }

    if (!ModelStore.ready(Catalog.openvoice)) Panel { H(tr("Get the voice changer", "حمّل مغيّر الصوت")); Dim(tr("OpenVoice V2 changes the voice of any speech, in Arabic and English. It works together with every voice in Models.", "يغيّر OpenVoice V2 صوت أي كلام، بالعربية والإنجليزية، ويعمل مع كل الأصوات في تبويب النماذج.")); Row { DownloadButton(Catalog.openvoice) }; DownloadLine(Catalog.openvoice) }

    Panel {
        H(tr("New voice", "صوت جديد"))
        val d = Draft.pcm
        if (recording) {
            Text(if (arText) READ_AR else READ_EN, style = MaterialTheme.typography.titleLarge.auto)
            LinearProgressIndicator({ rec.level.coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.tertiary, drawStopIndicator = {})
            Dim(clock(rec.seconds) + "  ·  " + when { rec.seconds < 5 -> tr("Keep reading", "تابع القراءة"); rec.seconds < 15 -> tr("Good length, finish when ready", "مدة جيدة، أنهِ التسجيل متى شئت"); else -> tr("That is enough", "هذا يكفي") })
            Big(tr("Finish", "إنهاء"), Icons.Outlined.Stop, live = true) { App.scope.launch { val p = rec.stop(); recording = false; if (p.seconds > .5f) Draft.set(p.trimSilence(400)) } }
        } else if (d == null) {
            Dim(tr("Record 5 to 15 seconds in a quiet room, in your normal voice. The language of the sample does not have to match the text you will create later.", "سجّل من 5 إلى 15 ثانية في مكان هادئ بصوتك المعتاد. لا يلزم أن تطابق لغة العيّنة لغة النص الذي ستولّده لاحقًا."))
            Chips { Pick(tr("Read in Arabic", "اقرأ بالعربية"), arText) { arText = true }; Pick(tr("Read in English", "اقرأ بالإنجليزية"), !arText) { arText = false } }
            Big(tr("Record a sample", "سجّل عيّنة"), Icons.Outlined.Mic, !Listen.live && Draft.busy.isEmpty()) { mic() }
            OutlinedButton({ pick.launch(arrayOf("audio/*", "video/*")) }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = Draft.busy.isEmpty()) { Icon(Icons.Outlined.AudioFile, null); Spacer(Modifier.width(8.dp)); Text(Draft.busy.ifEmpty { tr("Use a recording", "استخدم تسجيلًا") }) }
        } else {
            PlayBar("clone-draft", d)
            val tips = remember(d) { buildList { if (d.seconds < 4) add(tr("The sample is short. 5 to 15 seconds copies a voice better.", "العيّنة قصيرة. من 5 إلى 15 ثانية تنسخ الصوت بشكل أفضل.")); if (d.cleanlinessDb() < 18) add(tr("There is noise in the background. Try Remove noise, or record in a quieter place.", "توجد ضوضاء في الخلفية. جرّب إزالة الضوضاء أو سجّل في مكان أهدأ.")); if (d.clippedShare() > .002f) add(tr("The recording is too loud and distorted. Hold the phone further away.", "التسجيل مرتفع ومشوّه. أبعد الهاتف قليلًا.")) } }
            if (tips.isEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.primary); Dim(tr("The sample is long enough and clean.", "العيّنة نظيفة وكافية المدة.")) } else tips.forEach { Dim(it) }
            Chips {
                Small(Icons.Outlined.GraphicEq, tr("Remove noise", "إزالة الضوضاء"), Draft.busy.isEmpty()) { Draft.busy = "…"; App.scope.launch(Engines.thread) { runCatching { Engines.denoise(d).normalize(-3f) }.onSuccess { Draft.pcm = it }.onFailure { Draft.error = it.message }; Draft.busy = "" } }
                Small(Icons.AutoMirrored.Outlined.Undo, tr("Undo", "تراجع"), Draft.original !== d) { Draft.pcm = Draft.original }
                val s = Catalog.all.filter { it.kind == Kind.STT && ModelStore.ready(it) }.let { l -> l.filter { it.langs.size > 1 }.minByOrNull { it.errEn ?: 100 } ?: l.firstOrNull { it.id == Prefs.sttModel } ?: l.firstOrNull() } // one that knows both languages, if there is one
                if (s != null) Small(Icons.Outlined.Hearing, tr("Write the words", "اكتب الكلمات"), Draft.busy.isEmpty()) { Draft.busy = "…"; App.scope.launch(Engines.thread) { runCatching { Listen.clear(); Listen.job.cancel = false; Listen.run(s, "auto", false, Prefs.threads) { d } }.onSuccess { Draft.text = it }.onFailure { Draft.error = it.message }; Draft.busy = "" } }
                Small(Icons.Outlined.Delete, tr("Start over", "ابدأ من جديد")) { Draft.clear() }
            }
            OutlinedTextField(Draft.name, { Draft.name = it }, Modifier.fillMaxWidth(), label = { Text(tr("Voice name", "اسم الصوت")) }, singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), textStyle = MaterialTheme.typography.bodyLarge.auto)
            OutlinedTextField(Draft.text, { Draft.text = it }, Modifier.fillMaxWidth(), label = { Text(tr("Words spoken in the sample", "الكلمات المنطوقة في العيّنة")) }, supportingText = { Text(tr("Only ZipVoice needs this. They must be exactly what is said", "يحتاجها ZipVoice فقط، ويجب أن تطابق ما قيل تمامًا")) }, textStyle = MaterialTheme.typography.bodyLarge.auto)
            Row(Modifier.fillMaxWidth().clickable { Draft.ok = !Draft.ok }, verticalAlignment = Alignment.CenterVertically) { Checkbox(Draft.ok, { Draft.ok = it }); Text(tr("This is my voice, or its owner agreed to this", "هذا صوتي، أو أن صاحبه موافق على ذلك"), style = MaterialTheme.typography.bodyMedium) }
            Big(tr("Save voice", "احفظ الصوت"), Icons.Outlined.Fingerprint, Draft.ok && Draft.name.isNotBlank() && Draft.busy.isEmpty()) { val v = Library.addVoice(Draft.name, d, Draft.text); Prefs.voiceId = v.id; Draft.clear(); toast(tr("Voice saved", "حُفظ الصوت")) }
        }
        Draft.error?.let { Oops(it) }
    }
    if (Library.voices.isNotEmpty()) H(tr("Your voices", "أصواتك"))
    Library.voices.forEach { v -> VoiceCard(v) }

    Library.voices.firstOrNull { it.id == Prefs.voiceId }?.let { v -> Panel {
        H(tr("Change the voice of a recording", "غيّر صوت تسجيل")); Dim(tr("The words and timing stay, the voice becomes “${v.name}”. Pick one of your files:", "تبقى الكلمات والتوقيت، ويصبح الصوت «${v.name}». اختر أحد ملفاتك:"))
        val files = Library.sounds.take(12)
        if (files.isEmpty()) Dim(tr("You have no recordings in Files yet.", "لا توجد تسجيلات في الملفات بعد.")) else Chips { files.forEach { i -> Small(Icons.Outlined.AudioFile, i.name.take(24), !job.running && ModelStore.ready(Catalog.openvoice)) { Revoice.start(i.name, v, Prefs.threads) { Wav.read(i.file) } } } }
        if (job.running) { LinearProgressIndicator({ job.progress }, Modifier.fillMaxWidth(), drawStopIndicator = {}); TextButton({ job.cancel = true }) { Text(tr("Stop", "إيقاف")) } }
        job.error?.let { Oops(it) }; Revoice.result?.let { x -> H(Revoice.file?.nameWithoutExtension ?: v.name); PlayBar("revoice", x); SaveLine(Revoice.file, v.name, "OpenVoice", if (Revoice.file == null) x else null) }
    }; job.stats?.let { Tech(it) } }
    Fold(tr("Ways to clone on this phone", "طرق الاستنساخ على هذا الهاتف")) {
        listOf("OpenVoice V2" to tr("Arabic and English. Speaks with a normal voice first, then swaps the tone colour. Copies how the voice sounds, not the accent or rhythm.", "عربي وإنجليزي. ينطق أولًا بصوت عادي ثم يبدّل لون الصوت. ينسخ طابع الصوت، لا اللهجة ولا الإيقاع."),
            "Pocket TTS" to tr("English. The speech model itself imitates the sample, including some of the rhythm.", "إنجليزي. نموذج الكلام نفسه يقلّد العيّنة، ومنها جزء من الإيقاع."),
            "ZipVoice" to tr("English. Needs the exact words of the sample, and follows the speaker's style closely.", "إنجليزي. يحتاج إلى كلمات العيّنة بدقة، ويتبع أسلوب المتحدث عن قرب.")).forEach { (a, b) -> Text(a, style = MaterialTheme.typography.titleSmall); Dim(b) }
    }
}

@Composable private fun VoiceCard(v: Voice) { var edit by remember { mutableStateOf(false) }; var del by remember { mutableStateOf(false) }; val on = Prefs.voiceId == v.id
    Panel(color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest, onClick = { Prefs.voiceId = if (on) "" else v.id }) {
        Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { H(v.name); Dim(clock(v.seconds) + if (on) tr("  ·  in use", "  ·  مستخدم") else "") }
            Act(Icons.Outlined.PlayArrow, tr("Play", "تشغيل")) { App.player.play(v.id, Wav.read(v.file)) }; Act(Icons.Outlined.Edit, tr("Edit", "تعديل")) { edit = true }; Act(Icons.Outlined.Delete, tr("Delete", "حذف")) { del = true } }
        if (on) FilledTonalButton({ Nav.tab = Tab.SPEAK }) { Text(tr("Use it in Speak", "استخدمه في النطق")) }
    }
    if (del) Ask(tr("Delete this voice?", "حذف هذا الصوت؟"), v.name, tr("Delete", "حذف"), { del = false }) { Library.deleteVoice(v) }
    if (edit) { var n by remember { mutableStateOf(v.name) }; var t by remember { mutableStateOf(v.transcript) }
        AlertDialog({ edit = false }, confirmButton = { TextButton({ Library.updateVoice(v, n, t); edit = false }) { Text(tr("Save", "حفظ")) } }, dismissButton = { TextButton({ edit = false }) { Text(tr("Cancel", "إلغاء")) } }, title = { Text(tr("Edit voice", "تعديل الصوت")) }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedTextField(n, { n = it }, label = { Text(tr("Voice name", "اسم الصوت")) }, singleLine = true); OutlinedTextField(t, { t = it }, label = { Text(tr("Words spoken in the sample", "الكلمات المنطوقة في العيّنة")) }) } }) }
}
