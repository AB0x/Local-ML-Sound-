package com.ab0x.localmlsound.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ab0x.localmlsound.App
import com.ab0x.localmlsound.audio.Pcm
import com.ab0x.localmlsound.data.Prefs
import com.ab0x.localmlsound.data.tr
import com.ab0x.localmlsound.engine.*
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

fun f1(x: Float) = String.format(Locale.US, "%.1f", x)
fun f2(x: Float) = String.format(Locale.US, "%.2f", x)
fun clock(s: Float) = String.format(Locale.US, "%d:%02d", (s / 60).toInt(), (s % 60).toInt())
fun ms(v: Long) = "\u2066" + (if (v >= 1000) "${f1(v / 1000f)} s" else "$v ms") + "\u2069" // keeps number and unit in order inside Arabic
fun toast(s: String) = Toast.makeText(App.ctx, s, Toast.LENGTH_SHORT).show()
fun copyText(c: Context, s: String) { c.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("text", s)); toast(tr("Copied", "تم النسخ")) }
fun openUrl(c: Context, u: String) { try { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: ActivityNotFoundException) { toast(tr("No browser found", "لا يوجد متصفح")) } }
val TextStyle.auto get() = copy(textDirection = TextDirection.Content)

@Composable fun Page(title: String, sub: String, actions: @Composable RowScope.() -> Unit = {}, body: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 12.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.headlineMedium); Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }; actions() }
        body()
    }

@Composable fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, color: Color = MaterialTheme.colorScheme.surfaceContainerLowest, body: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(color).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = body)

@Composable fun H(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = MaterialTheme.typography.titleMedium)
@Composable fun Dim(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable fun Tag(text: String, bg: Color = MaterialTheme.colorScheme.secondaryContainer, fg: Color = MaterialTheme.colorScheme.onSecondaryContainer) =
    Text(text, Modifier.clip(MaterialTheme.shapes.small).background(bg).padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1)

@Composable fun Chips(modifier: Modifier = Modifier, body: @Composable RowScope.() -> Unit) = Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = body)
@Composable fun Pick(text: String, on: Boolean, icon: ImageVector? = null, click: () -> Unit) = FilterChip(on, click, { Text(text, maxLines = 1) }, leadingIcon = icon?.let { { Icon(it, null, Modifier.size(18.dp)) } })

@Composable fun Act(icon: ImageVector, label: String, enabled: Boolean = true, tint: Color = LocalContentColor.current, click: () -> Unit) = IconButton(click, enabled = enabled) { Icon(icon, label, tint = if (enabled) tint else tint.copy(alpha = .38f)) }
@Composable fun Small(icon: ImageVector, label: String, enabled: Boolean = true, click: () -> Unit) = AssistChip(click, { Text(label, maxLines = 1) }, enabled = enabled, leadingIcon = { Icon(icon, null, Modifier.size(18.dp)) })

@Composable fun Big(text: String, icon: ImageVector, enabled: Boolean = true, live: Boolean = false, modifier: Modifier = Modifier, click: () -> Unit) =
    Button(click, modifier.fillMaxWidth().heightIn(min = 54.dp), enabled = enabled, shape = MaterialTheme.shapes.large, colors = if (live) ButtonDefaults.buttonColors(MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.onTertiary) else ButtonDefaults.buttonColors()) { Icon(icon, null); Spacer(Modifier.width(10.dp)); Text(text, style = MaterialTheme.typography.titleMedium) }

@Composable fun Oops(text: String, retry: (() -> Unit)? = null) = Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.errorContainer).padding(14.dp)) {
    Text(text, style = MaterialTheme.typography.bodyMedium.auto, color = MaterialTheme.colorScheme.onErrorContainer); if (retry != null) TextButton(retry) { Text(tr("Try again", "حاول مرة أخرى")) } }

/** A setting with its explanation one tap away. */
@Composable fun Knob(label: String, value: String, help: String, v: Float, range: ClosedFloatingPointRange<Float>, steps: Int = 0, set: (Float) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column { Row(verticalAlignment = Alignment.CenterVertically) { Text(label, style = MaterialTheme.typography.titleSmall); Act(Icons.AutoMirrored.Outlined.HelpOutline, tr("About ", "شرح ") + label, tint = MaterialTheme.colorScheme.outline) { open = !open }; Spacer(Modifier.weight(1f)); Text(value, style = MonoText) }
        AnimatedVisibility(open) { Dim(help, Modifier.padding(bottom = 4.dp)) }
        Slider(v, set, Modifier.semantics { contentDescription = label }, valueRange = range, steps = steps) }
}
@Composable fun Toggle(label: String, help: String, on: Boolean, enabled: Boolean = true, set: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Column(Modifier.weight(1f)) { Text(label, style = MaterialTheme.typography.titleSmall); Dim(help) }; Switch(on, set, enabled = enabled, modifier = Modifier.semantics { contentDescription = label }) }

@Composable fun Fold(title: String, start: Boolean = false, body: @Composable ColumnScope.() -> Unit) {
    var open by remember { mutableStateOf(start) }
    Panel { Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { open = !open }.heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) { H(title, Modifier.weight(1f)); Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null) }
        AnimatedVisibility(open) { Column(verticalArrangement = Arrangement.spacedBy(10.dp), content = body) } }
}

/**
 * The signal chain: every step the audio goes through, lit up while it runs and timed when done.
 * Tapping a step shows what it does and what came out of it.
 */
@Composable fun Chain(stages: List<Stage>, job: JobState) {
    var open by remember { mutableStateOf<String?>(null) }; val c = MaterialTheme.colorScheme
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) { H(tr("Signal chain", "سلسلة الإشارة"), Modifier.weight(1f)); if (job.running || job.progress > 0) Text("${(job.progress * 100).roundToInt()}%", style = MonoText) }
        LinearProgressIndicator({ job.progress }, Modifier.fillMaxWidth(), drawStopIndicator = {})
        Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            stages.forEachIndexed { i, s ->
                if (i > 0) Box(Modifier.width(14.dp).height(2.dp).background(if (s.st == St.IDLE) c.outlineVariant else c.primary))
                val on = open == s.id; val run = s.st == St.RUN && job.running
                Column(Modifier.clip(MaterialTheme.shapes.medium).background(when { run -> c.primary; s.st == St.DONE -> c.primaryContainer; else -> c.surfaceContainer }).then(if (on) Modifier.border(2.dp, c.primary, MaterialTheme.shapes.medium) else Modifier).clickable { open = if (on) null else s.id }.padding(horizontal = 12.dp, vertical = 8.dp).widthIn(min = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val fg = when { run -> c.onPrimary; s.st == St.DONE -> c.onPrimaryContainer; else -> c.onSurfaceVariant }
                    Text(s.title(), style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
                    Text(when { s.st == St.SKIP -> tr("not used", "غير مستخدم"); s.st == St.IDLE -> "–"; else -> ms(s.ms) }, style = MaterialTheme.typography.labelSmall, color = fg)
                }
            }
        }
        stages.firstOrNull { it.id == open }?.let { s -> Dim(s.about()); if (s.out.isNotBlank()) Column(Modifier.fillMaxWidth().heightIn(max = 180.dp).clip(MaterialTheme.shapes.medium).background(c.surfaceContainer).verticalScroll(rememberScrollState()).padding(12.dp)) { Text(s.out, style = MaterialTheme.typography.bodyMedium.auto) } } ?: Dim(tr("Tap a step to see what it does.", "اضغط على أي خطوة لترى ما تفعله."))
    }
}

@Composable fun Tech(s: Stats) = Fold(tr("Technical details", "تفاصيل تقنية"), true) {
    val rows = buildList {
        add(tr("Model", "النموذج") to s.model)
        add(tr("Speed (RTF)", "السرعة (RTF)") to "${f2(s.rtf)}  ·  " + if (s.rtf <= 0f) "–" else tr("${f1(1 / s.rtf)}× real time", "${f1(1 / s.rtf)}× من الزمن الحقيقي"))
        add(tr("Audio length", "مدة الصوت") to "${f1(s.audioSec)} s"); add(tr("Work time", "زمن المعالجة") to ms(s.workMs))
        if (s.firstMs > 0) add(tr("First result after", "أول نتيجة بعد") to ms(s.firstMs))
        add(tr("Model load", "تحميل النموذج للذاكرة") to if (s.loadMs == 0L) tr("already in memory", "موجود في الذاكرة") else ms(s.loadMs))
        add(tr("App memory", "ذاكرة التطبيق") to "${s.ramMb} MB"); add(tr("Runs on", "يعمل على") to s.device); add(tr("CPU threads", "خيوط المعالج") to "${s.threads}"); add(tr("Sample rate", "معدل العينات") to "${s.rate} Hz")
        if (s.chars > 0) add(tr("Characters", "عدد الأحرف") to "${s.chars}")
    }
    rows.forEach { (k, v) -> Row(Modifier.fillMaxWidth()) { Text(k, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(v, style = MonoText.auto) } }
    Dim(tr("RTF is work time divided by audio time. Below 1 is faster than real time; lower is better.", "RTF هو زمن المعالجة مقسومًا على مدة الصوت. أقل من 1 يعني أسرع من الزمن الحقيقي، وكلما قلّ كان أفضل."))
}

/** Waveform. Always drawn left to right (time does not flip in Arabic). Optional playhead and draggable selection. */
@Composable fun Wave(env: List<Float>, modifier: Modifier = Modifier, pos: Float = -1f, sel: ClosedFloatingPointRange<Float>? = null, onSel: ((ClosedFloatingPointRange<Float>) -> Unit)? = null, onSeek: ((Float) -> Unit)? = null, live: Boolean = false) {
    val c = MaterialTheme.colorScheme; val col = if (live) c.tertiary else c.primary; val cur by rememberUpdatedState(sel)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Canvas(modifier.fillMaxWidth().height(if (onSel != null) 132.dp else 72.dp).clip(MaterialTheme.shapes.medium).background(c.surfaceContainer)
            .semantics { contentDescription = tr("Waveform", "شكل الموجة") }
            .then(if (onSeek != null) Modifier.pointerInput(Unit) { detectTapGestures { onSeek((it.x / size.width).coerceIn(0f, 1f)) } } else Modifier)
            .then(if (onSel != null) Modifier.pointerInput(Unit) {
                var h = 0; var anchor = 0f
                detectDragGestures(onDragStart = { o -> val x = o.x / size.width; val s = cur ?: (0f..1f); h = if (abs(x - s.start) < 0.07f && abs(x - s.start) <= abs(x - s.endInclusive)) 1 else if (abs(x - s.endInclusive) < 0.07f) 2 else 0; anchor = x }) { ch, _ ->
                    ch.consume(); val x = (ch.position.x / size.width).coerceIn(0f, 1f); val s = cur ?: (0f..1f)
                    onSel(when (h) { 1 -> x.coerceAtMost(s.endInclusive - .005f).coerceAtLeast(0f)..s.endInclusive; 2 -> s.start..x.coerceAtLeast(s.start + .005f).coerceAtMost(1f); else -> minOf(anchor, x).coerceIn(0f, 1f)..maxOf(anchor + .005f, x).coerceAtMost(1f) })
                }
            } else Modifier)) {
            val n = env.size.coerceAtLeast(1); val bars = minOf(n, (size.width / 7.dp.toPx() * 1.6f).toInt().coerceAtLeast(1)); val w = size.width / bars; val top = (env.maxOrNull() ?: 0f).coerceAtLeast(.15f)
            sel?.let { drawRect(c.primaryContainer, Offset(it.start * size.width, 0f), Size((it.endInclusive - it.start) * size.width, size.height)) }
            for (b in 0 until bars) { var m = 0f; for (i in b * n / bars until maxOf(b * n / bars + 1, (b + 1) * n / bars)) m = maxOf(m, env.getOrElse(i) { 0f }); val h = (m / top * size.height * .8f).coerceAtLeast(3f); val x = (b + .5f) * w; val f = (b + .5f) / bars
                val lit = if (sel != null) f in sel else pos < 0 || f <= pos
                drawLine(if (lit) col else col.copy(alpha = .35f), Offset(x, (size.height - h) / 2), Offset(x, (size.height + h) / 2), w * .55f, StrokeCap.Round) }
            sel?.let { for (x in listOf(it.start, it.endInclusive)) { val px = (x * size.width).coerceIn(2f, size.width - 2f); drawLine(c.primary, Offset(px, 0f), Offset(px, size.height), 3.dp.toPx()); drawCircle(c.primary, 8.dp.toPx(), Offset(px, size.height / 2)) } }
            if (pos in 0f..1f) drawLine(c.tertiary, Offset(pos * size.width, 0f), Offset(pos * size.width, size.height), 2.dp.toPx())
        }
    }
}

@Composable fun PlayBar(key: String, pcm: Pcm, env: List<Float> = remember(pcm) { pcm.envelope(160).toList() }) {
    val p = App.player; val mine = p.key == key; val on = p.isPlaying(key)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FilledIconButton({ if (on) p.stop() else p.play(key, pcm, if (mine && p.position < .98f) p.position else 0f) }, Modifier.size(48.dp)) { Icon(if (on) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, if (on) tr("Pause", "إيقاف مؤقت") else tr("Play", "تشغيل")) }
        Wave(env, Modifier.weight(1f), if (mine) p.position else 0f, onSeek = { p.play(key, pcm, it) })
    }
    Row { Text(clock(if (mine) p.position * pcm.seconds else 0f), style = MonoText); Spacer(Modifier.weight(1f)); Text(clock(pcm.seconds), style = MonoText) }
}

@Composable fun Ask(title: String, body: String, yes: String, close: () -> Unit, ok: () -> Unit) = AlertDialog(close, confirmButton = { TextButton({ ok(); close() }) { Text(yes) } }, dismissButton = { TextButton(close) { Text(tr("Cancel", "إلغاء")) } }, title = { Text(title) }, text = { Text(body, style = MaterialTheme.typography.bodyMedium.auto) })
@Composable fun NameDialog(title: String, start: String, close: () -> Unit, ok: (String) -> Unit) { var v by remember { mutableStateOf(start) }
    AlertDialog(close, confirmButton = { TextButton({ ok(v); close() }, enabled = v.isNotBlank()) { Text(tr("Save", "حفظ")) } }, dismissButton = { TextButton(close) { Text(tr("Cancel", "إلغاء")) } }, title = { Text(title) }, text = { OutlinedTextField(v, { v = it }, Modifier.fillMaxWidth(), singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.auto) }) }

@Composable fun tierLabel(t: Tier) = when (t) { Tier.FAST -> tr("Fast, accepted quality", "سريع بجودة مقبولة"); Tier.BALANCED -> tr("Balanced", "متوازن"); Tier.BEST -> tr("Heavy, best quality", "ثقيل بأفضل جودة") }
fun langLabel(m: Model) = m.langs.joinToString(" + ") { if (it == "ar") tr("Arabic", "عربي") else tr("English", "إنجليزي") } + if (m.moreLangs > 0) " +${m.moreLangs}" else ""

/** The model in use, with a sheet to switch or jump to the catalog. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun ModelPicker(kind: Kind, current: Model?, pick: (Model) -> Unit, more: () -> Unit) {
    var open by remember { mutableStateOf(false) }; val ready = Catalog.all.filter { it.kind == kind && ModelStore.ready(it) }
    Panel(onClick = { if (ready.isEmpty()) more() else open = true }) { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) {
        Dim(tr("Model in use", "النموذج المستخدم")); H(current?.name ?: tr("Choose a model", "اختر نموذجًا")); if (current != null) Dim(langLabel(current) + "  ·  " + tierLabel(current.tier)) }; Icon(Icons.Outlined.UnfoldMore, tr("Change model", "تغيير النموذج")) } }
    if (open) ModalBottomSheet({ open = false }) { Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        H(tr("Installed models", "النماذج المثبتة"))
        ready.forEach { m -> val on = m.id == current?.id
            Panel(color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest, onClick = { pick(m); open = false }) { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { H(m.name); Dim(langLabel(m) + "  ·  " + tierLabel(m.tier)); Text(tr("Best for: ", "الأنسب لـ: ") + ModelInfo.of(m).best.text, style = MaterialTheme.typography.bodySmall); Prefs.measured(m.id)?.let { Dim(tr("On this phone: RTF ", "على هذا الهاتف: RTF ") + f2(it.rtf)) } }; if (on) Icon(Icons.Outlined.Check, tr("In use", "مستخدم")) } } }
        OutlinedButton({ open = false; more() }, Modifier.fillMaxWidth()) { Icon(Icons.Outlined.Download, null); Spacer(Modifier.width(8.dp)); Text(tr("Get more models", "تحميل نماذج أخرى")) } } }
}

/** Shown until the first model of a kind is there: a small and a better choice, downloadable right here. */
@Composable fun Starter(title: String, why: String, ids: List<String>, more: () -> Unit) = Panel {
    H(title); Dim(why); ids.mapNotNull(Catalog::find).forEach { m -> HorizontalDivider(); Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(m.name, style = MaterialTheme.typography.titleSmall); Dim(langLabel(m) + "  ·  " + tierLabel(m.tier) + "  ·  " + ModelStore.mb(m.bytes)) }; DownloadButton(m) }; DownloadLine(m) }
    TextButton(more) { Text(tr("Compare all models", "قارن كل النماذج")) }
}
@Composable fun DownloadButton(m: Model) = when (ModelStore.state[m.id]) {
    is DlState.Downloading, is DlState.Unpacking, DlState.Waiting -> Act(Icons.Outlined.Pause, tr("Pause", "إيقاف مؤقت")) { ModelStore.pause(m) }
    is DlState.Paused -> FilledTonalButton({ ModelStore.start(m) }) { Text(tr("Resume", "متابعة")) }
    is DlState.Ready -> Icon(Icons.Outlined.CheckCircle, tr("Installed", "مثبت"), tint = MaterialTheme.colorScheme.primary)
    else -> FilledTonalButton({ ModelStore.start(m) }) { Icon(Icons.Outlined.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Download", "تحميل")) }
}
@Composable fun DownloadLine(m: Model) { when (val s = ModelStore.state[m.id]) {
    is DlState.Downloading -> { LinearProgressIndicator({ (s.done.toFloat() / s.total).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), drawStopIndicator = {}); Row { Text("${ModelStore.mb(s.done)} / ${ModelStore.mb(s.total)}", style = MonoText); Spacer(Modifier.weight(1f)); if (s.bytesPerSec > 0) Text("${f1(s.bytesPerSec / 1e6f)} MB/s · ${clock((s.total - s.done) / s.bytesPerSec.toFloat())}", style = MonoText) } }
    is DlState.Unpacking -> { LinearProgressIndicator({ s.part }, Modifier.fillMaxWidth(), drawStopIndicator = {}); Dim(tr("Unpacking ${(s.part * 100).toInt()}%", "فك الضغط ${(s.part * 100).toInt()}%")) }
    is DlState.Paused -> { LinearProgressIndicator({ (s.done.toFloat() / s.total).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), drawStopIndicator = {}); Dim(tr("Paused at ", "متوقف عند ") + ModelStore.mb(s.done)) }
    is DlState.Failed -> Oops(s.why) { ModelStore.start(m) }
    DlState.Waiting -> { LinearProgressIndicator(Modifier.fillMaxWidth()); Dim(tr("Waiting", "في الانتظار")) }
    else -> {} } }
@Composable fun Dot(c: Color) = Box(Modifier.size(10.dp).clip(CircleShape).background(c))
@Composable fun ellipsis() = TextOverflow.Ellipsis
@Composable fun Modifier.verticalScrollState() = verticalScroll(rememberScrollState())

/** Spectrogram as an image, computed off the main thread. */
@Composable fun Spectro(p: Pcm, maxHz: Float = 8000f) {
    val c = MaterialTheme.colorScheme.surfaceContainer
    val img by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, p) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        val w = 320; val h = 128; val s = com.ab0x.localmlsound.audio.Spectrogram.compute(p, w, h, maxHz); val b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val px = IntArray(w * h); for (x in 0 until w) for (y in 0 until h) px[(h - 1 - y) * w + x] = heat(s[x][y]); b.setPixels(px, 0, w, 0, 0, w, h); b.asImageBitmap() } }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Canvas(Modifier.fillMaxWidth().height(150.dp).clip(MaterialTheme.shapes.medium).background(c).semantics { contentDescription = tr("Spectrogram", "الطيف الصوتي") }) { img?.let { drawImage(it, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt())) } } }
}
private fun heat(v: Float): Int { val stops = arrayOf(0f to 0xFF071A1D.toInt(), .35f to 0xFF0A6A70.toInt(), .65f to 0xFF7FD9D2.toInt(), .85f to 0xFFFFB38A.toInt(), 1f to 0xFFFFF4EC.toInt()); var i = 0; while (i < stops.size - 2 && v > stops[i + 1].first) i++; val (a, ca) = stops[i]; val (b, cb) = stops[i + 1]; val t = ((v - a) / (b - a)).coerceIn(0f, 1f)
    fun ch(s: Int) = ((ca shr s and 255) + ((cb shr s and 255) - (ca shr s and 255)) * t).toInt() shl s
    return 0xFF shl 24 or ch(16) or ch(8) or ch(0) }

/** "1 day 4 h" until a test sound is deleted. */
fun leftText(i: com.ab0x.localmlsound.data.Item): String { val h = (com.ab0x.localmlsound.data.Library.left(i) / 3_600_000).coerceAtLeast(0); val d = h / 24
    return when { h < 1 -> tr("deleted in less than an hour", "يُحذف خلال أقل من ساعة"); d < 1 -> tr("deleted in $h h", "يُحذف بعد $h ساعة"); else -> tr("deleted in $d d ${h % 24} h", "يُحذف بعد $d يوم و${h % 24} ساعة") } }

/** Below every new sound: save it for good, or let it expire. [unsaved] is used when tests are not stored at all. */
@Composable fun SaveLine(f: java.io.File?, name: String, note: String, unsaved: Pcm?) {
    val lib = com.ab0x.localmlsound.data.Library; val i = f?.let(lib::find); var ask by remember(f) { mutableStateOf(false) }; var done by remember(unsaved) { mutableStateOf(false) }
    if (i?.kept == true || done) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Icon(Icons.Outlined.CheckCircle, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary); Dim(tr("Saved in Files", "محفوظ في الملفات")) }
    else if (i != null || unsaved != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FilledTonalButton({ ask = true }) { Icon(Icons.Outlined.BookmarkAdd, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Save permanently", "حفظ دائم")) }
        Dim(if (i != null) tr("Test sound, ", "صوت تجريبي، ") + leftText(i) else tr("Not stored", "غير مخزّن"), Modifier.weight(1f)) }
    if (ask) NameDialog(tr("Save permanently", "حفظ دائم"), i?.name ?: name, { ask = false }) { n -> runCatching { if (i != null) lib.keep(i, n) else { lib.saveAudio(n, unsaved!!, note); done = true } }.onSuccess { toast(tr("Saved in Files", "حُفظ في الملفات")) }.onFailure { toast(it.message ?: "Error") } }
}

/** Shown once after the app closed by itself. */
@Composable fun CrashDialog() { val c = androidx.compose.ui.platform.LocalContext.current; val rep = com.ab0x.localmlsound.data.Report; val t = rep.lastCrash ?: return
    AlertDialog({ rep.dismiss() }, confirmButton = { TextButton({ copyText(c, t); rep.dismiss() }) { Text(tr("Copy report", "نسخ التقرير")) } }, dismissButton = { TextButton({ rep.dismiss() }) { Text(tr("Close", "إغلاق")) } }, title = { Text(tr("The app closed by itself last time", "أُغلق التطبيق من تلقاء نفسه في المرة السابقة")) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Text(tr("This report says where. It stays on your phone unless you copy it. Paste it to the developer to get it fixed.", "يوضح هذا التقرير مكان المشكلة. يبقى على هاتفك ما لم تنسخه. أرسله إلى المطوّر لإصلاحها."), style = MaterialTheme.typography.bodyMedium)
            Text(t, Modifier.fillMaxWidth().heightIn(max = 180.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainer).verticalScroll(rememberScrollState()).padding(10.dp), style = MonoText.copy(fontSize = androidx.compose.ui.unit.TextUnit(11f, androidx.compose.ui.unit.TextUnitType.Sp))) } }) }
