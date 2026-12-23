package com.ab0x.localmlsound.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ab0x.localmlsound.data.Prefs
import com.ab0x.localmlsound.data.tr
import com.ab0x.localmlsound.engine.*

@Composable fun ModelsScreen() {
    var lang by rememberSaveable { mutableStateOf("") }; var mine by rememberSaveable { mutableStateOf(false) }; val k = Nav.catalogKind
    Page(tr("Models", "النماذج"), tr("${ModelStore.mb(ModelStore.totalBytes())} used · ${ModelStore.mb(ModelStore.freeBytes())} free", "مستخدم ${ModelStore.mb(ModelStore.totalBytes())} · متاح ${ModelStore.mb(ModelStore.freeBytes())}")) {
        Column {
            Chips { Pick(tr("All", "الكل"), k == null) { Nav.catalogKind = null }; Kind.entries.forEach { x -> Pick(kindName(x), k == x) { Nav.catalogKind = x } } }
            Chips { Pick(tr("Arabic", "العربية"), lang == "ar") { lang = if (lang == "ar") "" else "ar" }; Pick(tr("English", "الإنجليزية"), lang == "en") { lang = if (lang == "en") "" else "en" }; Pick(tr("Installed", "المثبتة"), mine) { mine = !mine } }
        }
        val list = Catalog.all.filter { (k == null || it.kind == k) && (lang.isEmpty() || lang in it.langs) && (!mine || ModelStore.ready(it)) }
        if (list.isEmpty()) Dim(tr("No model matches these filters.", "لا يوجد نموذج يطابق هذا التصنيف."))
        list.groupBy { it.kind }.forEach { (kind, ms) ->
            H(kindName(kind)); Dim(when (kind) { Kind.TTS -> tr("Turn text into a voice.", "تحوّل النص إلى صوت."); Kind.STT -> tr("Turn speech into text.", "تحوّل الكلام إلى نص."); Kind.HELPER -> tr("Small tools that improve the other models.", "أدوات صغيرة تحسّن عمل النماذج الأخرى.") })
            ms.sortedBy { it.tier }.forEach { m -> key(m.id) { ModelCard(m) } }
        }
        Dim(tr("Mistakes and speed were measured on a server: listening models on 20 recorded sentences per language, speaking models by writing their speech back down. How natural a voice sounds is our judgement. Real speed on this phone appears after the first use.", "قيست الأخطاء والسرعة على خادم: نماذج الاستماع على 20 جملة مسجلة لكل لغة، ونماذج النطق بإعادة كتابة كلامها. أما طبيعية الصوت فهي تقديرنا. تظهر السرعة الفعلية على هاتفك بعد أول استخدام."))
    }
}
fun kindName(k: Kind) = when (k) { Kind.TTS -> tr("Speaking", "النطق"); Kind.STT -> tr("Listening", "الاستماع"); Kind.HELPER -> tr("Helpers", "أدوات مساعدة") }

@Composable private fun Meter(label: String, v: Int) = Row(verticalAlignment = Alignment.CenterVertically) { Text(label, Modifier.width(76.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { repeat(5) { i -> Surface(Modifier.size(22.dp, 6.dp), shape = MaterialTheme.shapes.small, color = if (i < v) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant) {} } } }

@Composable private fun Fact(t: String, yes: Boolean) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Icon(if (yes) Icons.Outlined.Check else Icons.Outlined.Close, if (yes) tr("Yes", "نعم") else tr("No", "لا"), Modifier.padding(top = 2.dp).size(18.dp), tint = if (yes) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error); Text(t, style = MaterialTheme.typography.bodyMedium) }

@Composable private fun ModelCard(m: Model) {
    val ctx = LocalContext.current; var open by rememberSaveable(m.id) { mutableStateOf(false) }; var del by remember { mutableStateOf(false) }; val c = MaterialTheme.colorScheme; val ready = ModelStore.ready(m)
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { H(m.name); Dim(langLabel(m) + "  ·  " + ModelStore.mb(m.bytes)) }; DownloadButton(m) }
        Row { when (m.tier) { Tier.FAST -> Tag(tierLabel(m.tier), c.primaryContainer, c.onPrimaryContainer); Tier.BALANCED -> Tag(tierLabel(m.tier)); Tier.BEST -> Tag(tierLabel(m.tier), c.inverseSurface, c.inverseOnSurface) } }
        val info = ModelInfo.of(m)
        Text(m.about(), style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Icon(Icons.Outlined.ThumbUp, null, Modifier.padding(top = 2.dp).size(18.dp), tint = c.primary); Column { Text(tr("Best for", "الأنسب لـ"), style = MaterialTheme.typography.titleSmall); Text(info.best.text, style = MaterialTheme.typography.bodyMedium) } }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { Meter(tr("Quality", "الجودة"), m.quality); Meter(tr("Speed", "السرعة"), m.speed) }
        DownloadLine(m)
        AnimatedVisibility(open) { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("It can", "يستطيع"), style = MaterialTheme.typography.titleSmall); (info.can + ModelInfo.forAll).forEach { Fact(it.text, true) }
            Text(tr("It cannot, or not well", "لا يستطيع، أو لا يجيد"), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleSmall); info.cannot.forEach { Fact(it.text, false) }
            HorizontalDivider(Modifier.padding(vertical = 6.dp))
            val rows = buildList { add(tr("Size in memory", "الحجم في الذاكرة") to "~" + ModelStore.mb(m.ram)); if (ready) add(tr("On this phone", "على هذا الهاتف") to ModelStore.mb(ModelStore.installedBytes(m))); if (m.params.isNotEmpty()) add(tr("Parameters", "عدد المعاملات") to m.params); add(tr("Type", "النوع") to m.arch); if (m.voices.size > 1) add(tr("Voices", "الأصوات") to "${m.voices.size}")
                add(tr("License", "الترخيص") to if (m.license == "-") tr("see model page", "انظر صفحة النموذج") else m.license); if (m.tested.isNotEmpty()) add(tr("Word mistakes in our test", "أخطاء الكلمات في اختبارنا") to m.tested); if (info.noise.isNotEmpty()) add(tr("The same with loud noise", "نفسها مع ضوضاء عالية") to info.noise); add(tr("Runs on", "يعمل على") to if (m.engine == Engine.MEDIAPIPE) "GPU + CPU" else "CPU"); Prefs.measured(m.id)?.let { add(tr("RTF on this phone", "RTF على هاتفك") to f2(it.rtf)); add(tr("App memory", "ذاكرة التطبيق") to "${it.ramMb} MB") } }
            rows.forEach { (a, b) -> Row { Text(a, Modifier.weight(.42f), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant); Text(b, Modifier.weight(.58f), style = MonoText.auto) } }
            m.note()?.let { Dim(it) }
            Chips { Small(Icons.AutoMirrored.Outlined.OpenInNew, tr("Model page", "صفحة النموذج")) { openUrl(ctx, m.page) }; m.files.forEachIndexed { i, f -> Small(Icons.Outlined.Link, tr("Copy link", "نسخ الرابط") + if (m.files.size > 1) " ${i + 1}" else "") { copyText(ctx, f.url) } } }
        } }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton({ open = !open }, contentPadding = PaddingValues(horizontal = 4.dp)) { Text(if (open) tr("Less", "أقل") else tr("Can, cannot and details", "ما يستطيعه وما لا يستطيعه")) }; Spacer(Modifier.weight(1f))
            if (ready && m.kind != Kind.HELPER) { val on = if (m.kind == Kind.TTS) Prefs.ttsModel == m.id else Prefs.sttModel == m.id
                TextButton({ if (m.kind == Kind.TTS) { Prefs.ttsModel = m.id; Prefs.sid = 0; Nav.tab = Tab.SPEAK } else { Prefs.sttModel = m.id; Nav.tab = Tab.LISTEN } }) { Text(if (on) tr("Open", "فتح") else tr("Use", "استخدام")) } }
            if (ModelStore.state[m.id] != null) Act(Icons.Outlined.Delete, tr("Delete ", "حذف ") + m.name) { del = true }
        }
    }
    if (del) Ask(tr("Delete ${m.name}?", "حذف ${m.name}؟"), tr("This frees space. You can download it again later.", "سيوفّر هذا مساحة، ويمكنك تحميله مرة أخرى لاحقًا."), tr("Delete", "حذف"), { del = false }) { ModelStore.delete(m) }
}
