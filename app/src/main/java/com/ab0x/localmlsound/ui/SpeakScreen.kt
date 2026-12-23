package com.ab0x.localmlsound.ui

import android.content.ClipboardManager
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.ab0x.localmlsound.App
import com.ab0x.localmlsound.data.Library
import com.ab0x.localmlsound.data.Prefs
import com.ab0x.localmlsound.data.tr
import com.ab0x.localmlsound.engine.*
import kotlin.math.roundToInt

val SAMPLE_AR = "مرحبًا بك في معمل الصوت المحلي. هذا الكلام مولّد بالكامل على هاتفك، دون أي اتصال بالإنترنت."
val SAMPLE_EN = "Welcome to your local sound lab. This speech was made entirely on your phone, with no internet connection."

@Composable fun SpeakScreen() = Page(tr("Speak", "نطق النص"), tr("Turn text into a voice, on this phone", "حوّل النص إلى صوت على هاتفك")) {
    val ctx = LocalContext.current; val m = Catalog.find(Prefs.ttsModel)?.takeIf(ModelStore::ready); val job = Speak.job; val voice = Library.voices.firstOrNull { it.id == Prefs.voiceId }; val text = Prefs.draft
    if (m == null) Starter(tr("First, download a voice", "أولًا، حمّل صوتًا"), tr("Models are downloaded once and then work without internet.", "تُحمّل النماذج مرة واحدة ثم تعمل دون إنترنت."), Catalog.starterTts) { Nav.models(Kind.TTS) }
    else ModelPicker(Kind.TTS, m, { Prefs.ttsModel = it.id; Prefs.sid = 0 }) { Nav.models(Kind.TTS) }

    Column {
        OutlinedTextField(text, { Prefs.draft = it }, Modifier.fillMaxWidth().testTag("text"), minLines = 5, maxLines = 12, textStyle = MaterialTheme.typography.bodyLarge.auto, placeholder = { Text(tr("Write or paste Arabic or English text", "اكتب أو الصق نصًا عربيًا أو إنجليزيًا")) }, shape = MaterialTheme.shapes.large)
        val rtf = m?.let { Prefs.measured(it.id)?.rtf }
        if (text.isNotBlank()) { val sec = TextTools.strip(text).length / 14f / Prefs.speed; Dim(tr("${text.length} characters · about ${clock(sec)} of audio", "${text.length} حرفًا · نحو ${clock(sec)} من الصوت") + if (rtf != null) tr(" · ready in about ${clock(sec * rtf)}", " · جاهز خلال ${clock(sec * rtf)} تقريبًا") else "", Modifier.padding(top = 6.dp)) }
    }
    Chips {
        Small(Icons.Outlined.ContentPaste, tr("Paste", "لصق")) { ctx.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(ctx)?.let { Prefs.draft = it.toString() } }
        Small(Icons.Outlined.Lightbulb, tr("Arabic example", "مثال عربي")) { Prefs.draft = SAMPLE_AR }
        Small(Icons.Outlined.Lightbulb, tr("English example", "مثال إنجليزي")) { Prefs.draft = SAMPLE_EN }
        Small(Icons.Outlined.Save, tr("Save text", "حفظ النص"), text.isNotBlank()) { Library.saveText(text.split(Regex("\\s+")).take(6).joinToString(" "), text); toast(tr("Saved in Files", "حُفظ في الملفات")) }
        Small(Icons.Outlined.Clear, tr("Clear", "مسح"), text.isNotEmpty()) { Prefs.draft = "" }
    }
    if (m != null) {
        val need = if (TextTools.arabic(text)) "ar" else "en"
        if (text.isNotBlank() && need !in m.langs) { val alt = Catalog.all.firstOrNull { it.kind == Kind.TTS && ModelStore.ready(it) && need in it.langs && !(it.cloneNative && voice == null) }
            Oops(if (need == "ar") tr("${m.name} does not speak Arabic.", "${m.name} لا يدعم العربية.") else tr("${m.name} does not speak English.", "${m.name} لا يدعم الإنجليزية.")); TextButton({ if (alt != null) Prefs.ttsModel = alt.id else Nav.models(Kind.TTS) }) { Text(if (alt != null) tr("Switch to ${alt.name}", "التبديل إلى ${alt.name}") else tr("Find a model", "ابحث عن نموذج")) } }
        if (job.running) Big(tr("Stop", "إيقاف"), Icons.Outlined.Stop, live = true) { Speak.stop() }
        else Big(tr("Speak", "انطق"), Icons.AutoMirrored.Outlined.VolumeUp, text.isNotBlank() && !Listen.job.running, modifier = Modifier.testTag("speak")) { Speak.start(text, m, Prefs.sid, Prefs.speed, Prefs.steps, Prefs.threads, voice, Prefs.tashkeel, Prefs.playLive) }
        job.error?.let { Oops(it) }
        if (job.running && Speak.envelope.isNotEmpty()) Wave(Speak.envelope.toList())
        Speak.result?.let { r -> Panel {
            H(Speak.file?.nameWithoutExtension ?: tr("Result", "النتيجة")); PlayBar("tts-result", r)
            SaveLine(Speak.file, TextTools.strip(text).split(Regex("\\s+")).take(6).joinToString(" "), job.stats?.model.orEmpty(), if (Speak.file == null) r else null)
            Speak.file?.let { f -> Library.find(f)?.let { i -> Chips {
                Small(Icons.Outlined.Share, tr("Share", "مشاركة")) { ctx.startActivity(Library.shareIntent(ctx, f)) }
                Small(Icons.Outlined.ContentCut, tr("Edit", "تحرير")) { Nav.edit(i) }
                Small(Icons.Outlined.Download, tr("To Downloads", "إلى التنزيلات")) { toast(runCatching { Library.export(ctx, f) }.getOrElse { it.message ?: "Error" }) } } } }
            App.player.problem?.let { Oops(tr("Playback problem: ", "مشكلة في التشغيل: ") + it) }
        } }
        VoiceRow(m)
        Fold(tr("Options", "خيارات")) {
            Knob(tr("Speaking speed", "سرعة الكلام"), "${f2(Prefs.speed)}×", tr("1.00 is the model's natural pace. The pitch does not change.", "1.00 هي السرعة الطبيعية للنموذج، ولا تتغير طبقة الصوت."), Prefs.speed, .5f..2f) { Prefs.speed = (it * 20).roundToInt() / 20f }
            if (m.engine == Engine.SUPERTONIC || m.engine == Engine.ZIPVOICE) Knob(tr("Quality steps", "خطوات الجودة"), "${Prefs.steps}", tr("This model starts from noise and cleans it step by step. More steps sound better and take longer.", "يبدأ هذا النموذج من ضوضاء وينقّيها خطوة بخطوة. خطوات أكثر تعني صوتًا أفضل ووقتًا أطول."), Prefs.steps.toFloat(), 2f..16f, 13) { Prefs.steps = it.roundToInt() }
            Knob(tr("CPU threads", "خيوط المعالج"), "${Prefs.threads}", tr("How many processor cores share the work. 4 is usually best on a Pixel 8; more can be slower because the small cores join in.", "عدد أنوية المعالج التي تتقاسم العمل. 4 هو الأفضل غالبًا على Pixel 8، والزيادة قد تبطئه لأن الأنوية الصغيرة تشارك."), Prefs.threads.toFloat(), 1f..8f, 6) { Prefs.threads = it.roundToInt() }
            if (m.likesTashkeel) {
                val has = ModelStore.ready(Catalog.catt)
                Toggle(tr("Add Arabic tashkeel", "إضافة التشكيل العربي"), if (has) tr("Adds short vowels before speaking. Text that already has them is left alone.", "يضيف الحركات قبل النطق. النص المشكّل مسبقًا يبقى كما هو.") else tr("Needs the CATT helper. In our test it cut reading mistakes of this voice a lot.", "يحتاج إلى أداة CATT. في اختبارنا قلّلت أخطاء القراءة لهذا الصوت كثيرًا."), Prefs.tashkeel && has, has) { Prefs.tashkeel = it }
                if (!has) { Row { DownloadButton(Catalog.catt) }; DownloadLine(Catalog.catt) }
            }
            Toggle(tr("Play while creating", "التشغيل أثناء التوليد"), tr("Starts with the first sentence instead of waiting for all of it.", "يبدأ من الجملة الأولى بدل انتظار اكتمال النص."), Prefs.playLive) { Prefs.playLive = it }
        }
        Chain(Speak.stages, job); job.stats?.let { Tech(it) }
    }
}

@Composable private fun VoiceRow(m: Model) = Panel {
    H(tr("Voice", "الصوت"))
    if (!m.cloneNative) Chips { val none = Prefs.voiceId.isEmpty(); m.voices.forEachIndexed { i, v -> Pick(voiceName(v), none && Prefs.sid == i) { Prefs.voiceId = ""; Prefs.sid = i } } }
    if (Library.voices.isNotEmpty()) { Dim(tr("Your cloned voices", "أصواتك المستنسخة")); Chips { Library.voices.forEach { v -> Pick(v.name, Prefs.voiceId == v.id, Icons.Outlined.Fingerprint) { Prefs.voiceId = v.id } } } }
    else TextButton({ Nav.tab = Tab.CLONE }, contentPadding = PaddingValues(0.dp)) { Text(tr("Add your own voice", "أضف صوتك")) }
    if (Prefs.voiceId.isNotEmpty() && !m.cloneNative && !ModelStore.ready(Catalog.openvoice)) { Dim(tr("Cloned voices with ${m.name} need the OpenVoice voice changer.", "استخدام صوت مستنسخ مع ${m.name} يحتاج إلى مغيّر الصوت OpenVoice.")); Row { DownloadButton(Catalog.openvoice) }; DownloadLine(Catalog.openvoice) }
}

/** "F1" and "M1" become readable; a single unnamed voice is just the standard one. */
private fun voiceName(v: String) = when { v == "1" -> tr("Standard voice", "الصوت الأساسي"); v.matches(Regex("F\\d")) -> tr("Woman ", "امرأة ") + v.drop(1); v.matches(Regex("M\\d")) -> tr("Man ", "رجل ") + v.drop(1); else -> v }
