package com.ab0x.localmlsound.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.ab0x.localmlsound.App
import com.ab0x.localmlsound.audio.Pcm
import com.ab0x.localmlsound.audio.Wav
import com.ab0x.localmlsound.data.*
import com.ab0x.localmlsound.engine.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

@Composable fun FilesScreen() { val e = Nav.editing; if (e != null) key(e.key) { if (e.audio) AudioEditor(e) else TextEditor(e) } else FileList() }

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun FileList() {
    val ctx = LocalContext.current; var recent by rememberSaveable { mutableStateOf(false) }; var kind by rememberSaveable { mutableStateOf("all") }; var q by rememberSaveable { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; var err by remember { mutableStateOf<String?>(null) }; val sel = remember { mutableStateListOf<String>() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { us -> if (us.isNotEmpty()) { busy = true; err = null; App.scope.launch { us.forEach { u -> try { withContext(Dispatchers.IO) { Library.import(ctx, u) } } catch (e: Exception) { err = e.message } }; busy = false } } }
    Page(tr("Files", "الملفات"), tr("${Library.items.size} files · ${ModelStore.mb(remember(Library.items) { Library.bytes() })}", "الملفات: ${Library.items.size} · ${ModelStore.mb(remember(Library.items) { Library.bytes() })}"), {
        Act(Icons.AutoMirrored.Outlined.NoteAdd, tr("New text", "نص جديد")) { val f = Library.saveText(tr("New text", "نص جديد"), ""); Library.items.firstOrNull { it.file == f }?.let(Nav::edit) }
        Act(Icons.Outlined.FileOpen, tr("Import", "استيراد"), !busy) { pick.launch(arrayOf("audio/*", "video/*", "text/*", "application/x-subrip")) } }) {
        LaunchedEffect(Unit) { Library.refresh() }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(!recent, { recent = false; sel.clear() }, SegmentedButtonDefaults.itemShape(0, 2)) { Text(tr("Saved", "محفوظة") + " (${Library.items.size})") }
            SegmentedButton(recent, { recent = true; sel.clear() }, SegmentedButtonDefaults.itemShape(1, 2)) { Text(tr("Recent tests", "تجارب حديثة") + " (${Library.recent.size})") } }
        if (Prefs.movedToRecent > 0) Panel(color = MaterialTheme.colorScheme.primaryContainer) { Dim(tr("${Prefs.movedToRecent} test sounds from the old version are now in Recent tests. Save the ones you want before they are deleted.", "نُقل ${Prefs.movedToRecent} من الأصوات التجريبية من الإصدار السابق إلى «تجارب حديثة». احفظ ما تريده قبل حذفه.")); TextButton({ Prefs.movedToRecent = 0 }) { Text(tr("OK", "حسنًا")) } }
        if (recent) KeepSetting()
        if (!recent) Chips { listOf("all" to tr("All", "الكل"), "audio" to tr("Audio", "صوت"), "text" to tr("Text", "نص")).forEach { (k, t) -> Pick(t, kind == k) { kind = k } } }
        if ((if (recent) Library.recent else Library.items).size > 6) OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), placeholder = { Text(tr("Search files", "ابحث في الملفات")) }, singleLine = true, leadingIcon = { Icon(Icons.Outlined.Search, null) }, textStyle = MaterialTheme.typography.bodyLarge.auto)
        if (busy) { LinearProgressIndicator(Modifier.fillMaxWidth()); Dim(tr("Importing", "جارٍ الاستيراد")) }
        err?.let { Oops(it) }
        if (sel.size > 1) Panel { Dim(tr("${sel.size} recordings selected, joined in the order you picked them", "${sel.size} تسجيلات محددة، تُدمج بترتيب اختيارك")); Row { Button({ val fs = sel.toList(); sel.clear(); busy = true; App.scope.launch(Dispatchers.IO) { runCatching { Library.saveAudio(tr("Joined ", "مدمج ") + Library.stamp(), Pcm.concat(fs.map { Wav.read(java.io.File(it)) })) }.onFailure { err = it.message }; busy = false } }) { Icon(Icons.AutoMirrored.Outlined.MergeType, null); Spacer(Modifier.width(8.dp)); Text(tr("Join", "دمج")) }; TextButton({ sel.clear() }) { Text(tr("Cancel", "إلغاء")) } } }
        val list = (if (recent) Library.recent else Library.items).filter { (recent || kind == "all" || (kind == "audio") == it.audio) && (q.isBlank() || it.name.contains(q, true)) }
        if (list.isEmpty()) Panel { H(if (recent) tr("No test sounds", "لا توجد أصوات تجريبية") else tr("Nothing saved yet", "لا يوجد شيء محفوظ بعد")); if (recent) { Dim(tr("Every sound you create in Speak or Clone appears here first.", "كل صوت تولّده في النطق أو الاستنساخ يظهر هنا أولًا.")); return@Panel }; Dim(tr("Tap “Save permanently” on a sound you like, or import audio, video or text files.", "اضغط «حفظ دائم» على الصوت الذي يعجبك، أو استورد ملفات صوت أو فيديو أو نص.")); Row { FilledTonalButton({ pick.launch(arrayOf("audio/*", "video/*", "text/*")) }) { Text(tr("Import a file", "استورد ملفًا")) } } }
        list.forEach { i -> key(i.key) { FileRow(i, i.key in sel) { if (i.key in sel) sel.remove(i.key) else sel.add(i.key) } } }
    }
}

/** How long tests are stored, in plain choices. Choosing a shorter time asks first when that deletes something now. */
@Composable private fun KeepSetting() { var want by remember { mutableIntStateOf(-1) }; var wipe by remember { mutableStateOf(false) }
    Panel { Dim(tr("Sounds you create while trying things out. They are deleted by themselves unless you save them.", "أصوات تولّدها أثناء التجربة. تُحذف تلقائيًا ما لم تحفظها.")); Text(tr("Delete tests after", "حذف التجارب بعد"), style = MaterialTheme.typography.titleSmall)
        Chips { listOf(1 to tr("1 day", "يوم"), 2 to tr("2 days", "يومين"), 7 to tr("1 week", "أسبوع"), 0 to tr("Don't store tests", "لا تخزّن التجارب")).forEach { (d, t) -> Pick(t, Prefs.keepDays == d) { if (Library.expiredIf(d) > 0) want = d else Prefs.keepDays = d } } }
        if (Library.recent.isNotEmpty()) TextButton({ wipe = true }, contentPadding = PaddingValues(0.dp)) { Text(tr("Delete all ${Library.recent.size} tests now", "حذف كل التجارب الآن (${Library.recent.size})")) } }
    if (want >= 0) Ask(tr("Delete ${Library.expiredIf(want)} tests now?", "حذف ${Library.expiredIf(want)} من التجارب الآن؟"), tr("They are older than the time you chose.", "لأنها أقدم من المدة التي اخترتها."), tr("Delete", "حذف"), { want = -1 }) { Prefs.keepDays = want; Library.refresh() }
    if (wipe) Ask(tr("Delete all tests?", "حذف كل التجارب؟"), tr("Your saved files stay.", "ستبقى ملفاتك المحفوظة."), tr("Delete", "حذف"), { wipe = false }) { App.player.stop(); Library.clearRecent() }
}

@Composable private fun FileRow(i: Item, selected: Boolean, toggle: () -> Unit) {
    val ctx = LocalContext.current; var menu by remember { mutableStateOf(false) }; var ren by remember { mutableStateOf(false) }; var del by remember { mutableStateOf(false) }; val p = App.player; val on = p.isPlaying(i.key)
    Panel(color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest, onClick = { Nav.edit(i) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (i.audio) FilledTonalIconButton({ if (on) p.stop() else App.scope.launch { p.play(i.key, withContext(Dispatchers.IO) { Wav.read(i.file) }) } }) { Icon(if (on) Icons.Outlined.Stop else Icons.Outlined.PlayArrow, if (on) tr("Stop", "إيقاف") else tr("Play", "تشغيل")) } else Icon(Icons.Outlined.Description, null, Modifier.padding(12.dp), tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) { Text(i.name, style = MaterialTheme.typography.titleSmall.auto, maxLines = 2, overflow = ellipsis()); Dim(listOfNotNull(if (i.audio) clock(i.seconds) else i.file.extension.uppercase(), ModelStore.mb(i.file.length()).takeIf { i.file.length() > 100_000 }, i.note.ifBlank { null }, if (i.kept) DateFormat.getDateInstance(DateFormat.SHORT).format(Date(i.file.lastModified())) else leftText(i)).joinToString("  ·  ")) }
            if (!i.kept) Act(Icons.Outlined.BookmarkAdd, tr("Save permanently", "حفظ دائم"), tint = MaterialTheme.colorScheme.primary) { runCatching { Library.keep(i) }.onSuccess { toast(tr("Saved in Files", "حُفظ في الملفات")) }.onFailure { toast(it.message ?: "Error") } }
            Box { Act(Icons.Outlined.MoreVert, tr("More", "المزيد")) { menu = true }
                DropdownMenu(menu, { menu = false }) {
                    @Composable fun mi(t: String, f: () -> Unit) = DropdownMenuItem({ Text(t) }, { menu = false; f() })
                    fun bg(f: () -> Unit) { App.scope.launch { runCatching { withContext(Dispatchers.IO) { f() } }.onFailure { toast(it.message ?: "Error") } } }
                    if (i.audio) { mi(if (selected) tr("Unselect", "إلغاء التحديد") else tr("Select to join", "تحديد للدمج"), toggle); mi(tr("Write as text", "تحويل إلى نص")) { val m = Catalog.find(Prefs.sttModel)?.takeIf(ModelStore::ready); if (m == null) Nav.models(Kind.STT) else { Listen.start(i.name, m, if (m.langs.size == 1) m.langs.first() else Prefs.sttLang, false, Prefs.threads) { Wav.read(i.file) }; Nav.tab = Tab.LISTEN } } }
                    else mi(tr("Read aloud", "اقرأه بصوت")) { Prefs.draft = i.file.readText(); Nav.tab = Tab.SPEAK }
                    mi(if (i.kept) tr("Rename", "إعادة تسمية") else tr("Rename and save", "إعادة تسمية وحفظ")) { ren = true }; mi(tr("Share", "مشاركة")) { ctx.startActivity(Library.shareIntent(ctx, i.file)) }
                    if (i.audio) mi(tr("Share as M4A (small)", "مشاركة M4A (حجم صغير)")) { App.scope.launch { runCatching { ctx.startActivity(Library.shareIntent(ctx, withContext(Dispatchers.IO) { Library.m4a(ctx, i) })) }.onFailure { toast(it.message ?: "Error") } } }
                    mi(tr("Copy to Downloads", "نسخ إلى التنزيلات")) { bg { val r = Library.export(ctx, i.file); App.scope.launch { toast(r) } } }; mi(tr("Delete", "حذف")) { del = true }
                } }
        }
    }
    if (ren) NameDialog(tr("Rename", "إعادة تسمية"), i.name, { ren = false }) { Library.rename(i, it) }
    if (del) Ask(tr("Delete this file?", "حذف هذا الملف؟"), i.name, tr("Delete", "حذف"), { del = false }) { if (on) p.stop(); Library.delete(i) }
}

@Composable private fun EditorTop(title: String, dirty: Boolean, save: () -> Unit) { var ask by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) { Act(Icons.AutoMirrored.Outlined.ArrowBack, tr("Back", "رجوع")) { if (dirty) ask = true else Nav.editing = null }; Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge.auto, maxLines = 1, overflow = ellipsis()); Spacer(Modifier.width(12.dp)); Button(save, enabled = dirty) { Text(tr("Save", "حفظ")) } }
    androidx.activity.compose.BackHandler(dirty) { ask = true }
    if (ask) Ask(tr("Leave without saving?", "الخروج دون حفظ؟"), tr("Your changes will be lost.", "ستفقد تعديلاتك."), tr("Leave", "خروج"), { ask = false }) { Nav.editing = null }
}
@Composable private fun Editor(body: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize().verticalScrollState().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = body)

@Composable private fun AudioEditor(item: Item) {
    var pcm by remember { mutableStateOf<Pcm?>(null) }; var err by remember { mutableStateOf<String?>(null) }; val undo = remember { mutableStateListOf<Pcm>() }; val redo = remember { mutableStateListOf<Pcm>() }
    var sel by remember { mutableStateOf<ClosedFloatingPointRange<Float>?>(null) }; var busy by remember { mutableStateOf(false) }; var dirty by remember { mutableStateOf(false) }; var speed by remember { mutableFloatStateOf(1f) }; var gain by remember { mutableFloatStateOf(0f) }; var adding by remember { mutableStateOf(false) }; var asCopy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { try { pcm = withContext(Dispatchers.IO) { Wav.read(item.file) } } catch (e: Exception) { err = e.message } }
    fun edit(f: (Pcm) -> Pcm) { val old = pcm ?: return; App.player.stop(); busy = true; err = null; App.scope.launch { try { val n = withContext(Engines.thread) { f(old) }; if (n.samples.isEmpty()) err = tr("That would remove all the audio.", "سيؤدي هذا إلى حذف الصوت كله.") else { undo.add(old); if (undo.size > 12) undo.removeAt(0); redo.clear(); pcm = n; dirty = true; sel = null } } catch (e: Throwable) { err = e.message }; busy = false } }
    Editor {
        EditorTop(item.name, dirty) { pcm?.let { Library.overwriteAudio(item.file, it); dirty = false; toast(tr("Saved in Files", "حُفظ في الملفات")); if (!item.kept) Nav.editing = Library.find(Library.keep(item)) } }
        err?.let { Oops(it) }; val p = pcm ?: run { if (err == null) LinearProgressIndicator(Modifier.fillMaxWidth()); return@Editor }
        val s = sel; val a = ((s?.start ?: 0f) * p.samples.size).toInt(); val b = ((s?.endInclusive ?: 1f) * p.samples.size).toInt(); val on = App.player.isPlaying("editor"); val env = remember(p) { p.envelope(400).toList() }
        Panel {
            Wave(env, pos = if (on) App.player.position else -1f, sel = s, onSel = { sel = it })
            Row { Text(if (s == null) tr("Drag on the wave to select", "اسحب على الموجة للتحديد") else "${f2(s.start * p.seconds)} – ${f2(s.endInclusive * p.seconds)} s", style = MaterialTheme.typography.bodySmall); Spacer(Modifier.weight(1f)); Text("${f2(p.seconds)} s · ${p.rate} Hz", style = MonoText) }
            Row(verticalAlignment = Alignment.CenterVertically) { FilledIconButton({ if (on) App.player.stop() else App.player.play("editor", p, s?.start ?: 0f, s?.endInclusive ?: 1f) }, Modifier.size(48.dp)) { Icon(if (on) Icons.Outlined.Stop else Icons.Outlined.PlayArrow, tr("Play selection", "تشغيل المحدد")) }; Spacer(Modifier.width(8.dp))
                Act(Icons.AutoMirrored.Outlined.Undo, tr("Undo", "تراجع"), undo.isNotEmpty() && !busy) { redo.add(p); pcm = undo.removeAt(undo.size - 1); sel = null; dirty = true }; Act(Icons.AutoMirrored.Outlined.Redo, tr("Redo", "إعادة"), redo.isNotEmpty() && !busy) { undo.add(p); pcm = redo.removeAt(redo.size - 1); sel = null; dirty = true }
                Spacer(Modifier.weight(1f)); if (s != null) TextButton({ sel = null }) { Text(tr("Clear selection", "إلغاء التحديد")) } }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        Panel { H(tr("Cut", "القص")); Dim(tr("These work on the selected part.", "تعمل هذه الأدوات على الجزء المحدد.")); Chips { val e = s != null && !busy
            Small(Icons.Outlined.Crop, tr("Keep only this", "أبقِ المحدد فقط"), e) { edit { it.slice(a, b) } }; Small(Icons.Outlined.ContentCut, tr("Remove", "حذف"), e) { edit { it.cut(a, b) } }; Small(Icons.AutoMirrored.Outlined.VolumeOff, tr("Silence", "كتم"), e) { edit { it.mute(a, b) } } } }
        Panel { H(tr("Shape", "التعديل")); Dim(if (s == null) tr("Applied to the whole recording.", "تُطبّق على التسجيل كله.") else tr("Fades and volume apply to the selection, the others to the whole recording.", "التلاشي ومستوى الصوت للجزء المحدد، والباقي للتسجيل كله."))
            Chips { Small(Icons.AutoMirrored.Outlined.TrendingUp, tr("Fade in", "ظهور تدريجي"), !busy) { edit { if (s == null) it.fadeIn(0, minOf(it.rate, it.samples.size)) else it.fadeIn(a, b) } }; Small(Icons.AutoMirrored.Outlined.TrendingDown, tr("Fade out", "تلاشٍ تدريجي"), !busy) { edit { if (s == null) it.fadeOut(maxOf(0, it.samples.size - it.rate), it.samples.size) else it.fadeOut(a, b) } } }
            Chips { Small(Icons.Outlined.GraphicEq, tr("Remove noise", "إزالة الضوضاء"), !busy) { edit { Engines.denoise(it) } }; Small(Icons.Outlined.Compress, tr("Shorten pauses", "تقصير الوقفات"), !busy) { edit { it.trimSilence() } }; Small(Icons.Outlined.Equalizer, tr("Even loudness", "ضبط الارتفاع"), !busy) { edit { it.normalize() } }; Small(Icons.Outlined.SwapHoriz, tr("Reverse", "عكس"), !busy) { edit { it.reverse() } } }
            Knob(tr("Volume", "مستوى الصوت"), "${if (gain > 0) "+" else ""}${f1(gain)} dB", tr("+6 dB doubles the wave height. Loud peaks are softened instead of clipped.", "+6 ديسيبل تضاعف ارتفاع الموجة. تُخفف القمم العالية بدل قصّها."), gain, -18f..18f) { gain = Math.round(it * 2) / 2f }; if (gain != 0f) FilledTonalButton({ val g = gain; gain = 0f; edit { it.gain(g, a, b) } }, enabled = !busy) { Text(tr("Apply volume", "تطبيق المستوى")) }
            Knob(tr("Speed", "السرعة"), "${f2(speed)}×", tr("Changes the length and keeps the pitch (WSOLA method).", "يغيّر المدة ويحافظ على طبقة الصوت (طريقة WSOLA)."), speed, .5f..2f) { speed = Math.round(it * 20) / 20f }; if (speed != 1f) FilledTonalButton({ val v = speed; speed = 1f; edit { it.tempo(v) } }, enabled = !busy) { Text(tr("Apply speed", "تطبيق السرعة")) } }
        Panel { H(tr("Join and copy", "الدمج والنسخ")); Chips { Small(Icons.Outlined.Add, tr("Add a recording at the end", "أضف تسجيلًا في النهاية"), !busy) { adding = true }; Small(Icons.Outlined.FileCopy, tr("Save as a copy", "احفظ نسخة"), !busy) { asCopy = true } } }
        Fold(tr("Sound picture (spectrogram)", "الصورة الصوتية (الطيف)")) { Spectro(p); Dim(tr("Left to right is time, bottom to top is pitch up to 8 kHz, and brighter is louder. Listening models read this picture.", "من اليسار إلى اليمين الزمن، ومن الأسفل إلى الأعلى التردد حتى 8 كيلوهرتز، والأفتح أعلى صوتًا. هذه هي الصورة التي تقرؤها نماذج الاستماع.")) }
        if (asCopy) NameDialog(tr("Save as a copy", "احفظ نسخة"), item.name, { asCopy = false }) { Library.saveAudio(it, p, item.note); toast(tr("Saved in Files", "حُفظ في الملفات")) }
        if (adding) AlertDialog({ adding = false }, confirmButton = { TextButton({ adding = false }) { Text(tr("Cancel", "إلغاء")) } }, title = { Text(tr("Add which recording?", "أي تسجيل تضيف؟")) }, text = { Column(Modifier.verticalScrollState()) { Library.sounds.forEach { o -> TextButton({ adding = false; edit { it.append(Wav.read(o.file), 200) } }, Modifier.fillMaxWidth()) { Text("${o.name} · ${clock(o.seconds)}", maxLines = 1, overflow = ellipsis()) } } } })
    }
}

@Composable private fun TextEditor(item: Item) {
    val ctx = LocalContext.current; var v by remember { mutableStateOf(TextFieldValue(item.file.readText())) }; var saved by remember { mutableStateOf(v.text) }; val undo = remember { mutableStateListOf<String>() }; var find by remember { mutableStateOf("") }; var rep by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; var err by remember { mutableStateOf<String?>(null) }
    fun put(s: String) { if (s != v.text) { undo.add(v.text); if (undo.size > 40) undo.removeAt(0); v = TextFieldValue(s, TextRange(s.length)) } }
    Editor {
        EditorTop(item.name, v.text != saved) { Library.overwriteText(item.file, v.text); saved = v.text; toast(tr("Saved", "تم الحفظ")) }
        err?.let { Oops(it) }
        OutlinedTextField(v, { n -> if (n.text != v.text && (undo.isEmpty() || kotlin.math.abs(n.text.length - undo.last().length) > 12)) undo.add(v.text); v = n }, Modifier.fillMaxWidth(), minLines = 10, textStyle = MaterialTheme.typography.bodyLarge.auto, shape = MaterialTheme.shapes.large)
        val t = v.text; Dim(tr("${t.split(Regex("\\s+")).count { it.isNotBlank() }} words · ${t.length} characters · ${TextTools.split(t).size} sentences", "${t.split(Regex("\\s+")).count { it.isNotBlank() }} كلمة · ${t.length} حرفًا · ${TextTools.split(t).size} جملة"))
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Chips { Small(Icons.AutoMirrored.Outlined.Undo, tr("Undo", "تراجع"), undo.isNotEmpty()) { val s = undo.removeAt(undo.size - 1); v = TextFieldValue(s, TextRange(s.length)) }; Small(Icons.AutoMirrored.Outlined.VolumeUp, tr("Read aloud", "اقرأه بصوت"), t.isNotBlank()) { Prefs.draft = t; Nav.tab = Tab.SPEAK }; Small(Icons.Outlined.ContentCopy, tr("Copy", "نسخ")) { copyText(ctx, t) }; Small(Icons.Outlined.Share, tr("Share", "مشاركة")) { ctx.startActivity(Library.shareIntent(ctx, item.file)) } }
        Panel { H(tr("Arabic tools", "أدوات عربية")); Chips {
            Small(Icons.Outlined.AutoFixHigh, tr("Add tashkeel", "إضافة التشكيل"), !busy && TextTools.hasArabic(t) && ModelStore.ready(Catalog.catt)) { busy = true; err = null; App.scope.launch { try { put(withContext(Engines.thread) { t.lines().joinToString("\n") { l -> TextTools.split(l).ifEmpty { listOf(l) }.joinToString(" ") { if (TextTools.hasArabic(it)) Engines.tashkeel(it) else it } } }) } catch (e: Throwable) { err = e.message }; busy = false } }
            Small(Icons.Outlined.FormatClear, tr("Remove tashkeel", "إزالة التشكيل"), TextTools.marked(t) > 0) { put(TextTools.strip(t)) } }; if (!ModelStore.ready(Catalog.catt)) { Dim(tr("Adding tashkeel needs the CATT helper.", "إضافة التشكيل تحتاج إلى أداة CATT.")); Row { DownloadButton(Catalog.catt) }; DownloadLine(Catalog.catt) } }
        Panel { H(tr("Find and replace", "بحث واستبدال")); OutlinedTextField(find, { find = it }, Modifier.fillMaxWidth(), label = { Text(tr("Find", "بحث")) }, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.auto); OutlinedTextField(rep, { rep = it }, Modifier.fillMaxWidth(), label = { Text(tr("Replace with", "استبدال بـ")) }, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.auto)
            val n = if (find.isEmpty()) 0 else t.split(find).size - 1; FilledTonalButton({ put(t.replace(find, rep)) }, enabled = n > 0) { Text(tr("Replace all ($n)", "استبدال الكل ($n)")) } }
    }
}
