package com.ab0x.localmlsound.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ab0x.localmlsound.App
import com.ab0x.localmlsound.audio.Pcm
import com.ab0x.localmlsound.audio.Wav
import com.ab0x.localmlsound.data.Library
import com.ab0x.localmlsound.data.Prefs
import com.ab0x.localmlsound.data.tr
import com.ab0x.localmlsound.engine.Engines
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** question, options (first is correct), explanation */
private class Quiz(val q: () -> String, val a: List<() -> String>, val why: () -> String)
private class Lesson(val id: String, val title: () -> String, val sub: () -> String, val quiz: Quiz, val body: @Composable ColumnScope.() -> Unit)
@Composable private fun P(t: String) = Text(t, style = MaterialTheme.typography.bodyLarge)

private val lessons = listOf(
    Lesson("wave", { tr("What sound is", "ما هو الصوت") }, { tr("Make a tone and watch its wave", "أنشئ نغمة وشاهد موجتها") }, Quiz({ tr("What makes a tone sound higher?", "ما الذي يجعل النغمة أكثر حدّة؟") }, listOf({ tr("More vibrations per second", "اهتزازات أكثر في الثانية") }, { tr("A taller wave", "موجة أعلى ارتفاعًا") }, { tr("A longer recording", "تسجيل أطول") }), { tr("Pitch is the number of vibrations per second, in hertz. The height of the wave is loudness.", "حدّة الصوت هي عدد الاهتزازات في الثانية بوحدة الهرتز، أما ارتفاع الموجة فهو شدة الصوت.") })) {
        P(tr("Sound is air pressure that goes up and down. A microphone turns it into a voltage, and the phone writes that voltage down as numbers. Change the tone and listen.", "الصوت ضغط هواء يرتفع وينخفض. يحوّله الميكروفون إلى جهد كهربائي، ويسجّل الهاتف هذا الجهد على شكل أرقام. غيّر النغمة واستمع.")); ToneLab() },
    Lesson("rate", { tr("Sample rate", "معدل أخذ العينات") }, { tr("Hear what is lost at 4,000 samples per second", "اسمع ما يضيع عند 4,000 عينة في الثانية") }, Quiz({ tr("What is the highest pitch a 16,000 Hz recording can hold?", "ما أعلى تردد يمكن أن يحمله تسجيل بمعدل 16,000 هرتز؟") }, listOf({ "8,000 Hz" }, { "16,000 Hz" }, { "32,000 Hz" }), { tr("Each vibration needs at least two samples, so the limit is half the sample rate. This is the Nyquist rule.", "كل اهتزازة تحتاج إلى عينتين على الأقل، لذلك الحد هو نصف معدل العينات. هذه قاعدة نايكويست.") })) {
        P(tr("The phone measures the wave many times per second. Listening models use 16,000 Hz because almost all speech information is below 8,000 Hz. Voices for listening sound better at 24,000 Hz or more.", "يقيس الهاتف الموجة مرات كثيرة في الثانية. تستخدم نماذج الاستماع 16,000 هرتز لأن معظم معلومات الكلام تقع تحت 8,000 هرتز. أما الأصوات المولّدة فتبدو أفضل عند 24,000 هرتز أو أكثر.")); RateLab() },
    Lesson("tashkeel", { tr("Why tashkeel matters", "لماذا يهم التشكيل") }, { tr("One spelling, several words", "رسم واحد وعدة كلمات") }, Quiz({ tr("Why do Arabic voices make reading mistakes?", "لماذا تخطئ الأصوات العربية في القراءة؟") }, listOf({ tr("Short vowels are usually not written", "لأن الحركات لا تُكتب عادةً") }, { tr("Arabic has too many letters", "لأن حروف العربية كثيرة") }, { tr("The text runs right to left", "لأن الكتابة من اليمين إلى اليسار") }), { tr("Readers guess the vowels from the meaning. A model has to guess too, unless tashkeel is written.", "يستنتج القارئ الحركات من المعنى، وعلى النموذج أن يخمّنها أيضًا ما لم يُكتب التشكيل.") })) {
        P(tr("The letters كتب can be read in several ways. Tap each one to see how it turns into sound symbols.", "يمكن قراءة الحروف «كتب» بعدة طرق. اضغط على كل كلمة لترى كيف تتحول إلى رموز صوتية.")); TashkeelLab()
        P(tr("The CATT helper adds tashkeel by itself. If a name or a rare word is still read wrongly, write its vowels by hand in the text.", "تضيف أداة CATT التشكيل تلقائيًا. إذا ظل اسم أو كلمة نادرة يُقرأ خطأً، فاكتب حركاته بيدك في النص.")) },
    Lesson("tts", { tr("From text to voice", "من النص إلى الصوت") }, { tr("See the sound symbols of your own words", "شاهد الرموز الصوتية لكلماتك") }, Quiz({ tr("What is a phoneme?", "ما هو الفونيم؟") }, listOf({ tr("The smallest sound that changes a word", "أصغر صوت يغيّر معنى الكلمة") }, { tr("A kind of microphone", "نوع من الميكروفونات") }, { tr("A sound file format", "صيغة لملفات الصوت") }), { tr("In “bat” and “pat” only one phoneme changes, and so does the word.", "بين «قلب» و«كلب» تغيّر صوت واحد فقط، فتغيّرت الكلمة.") })) {
        P(tr("A speaking model works in steps: the text is cleaned, turned into sound symbols, then a neural network draws the wave. Type something to see the symbols:", "يعمل نموذج النطق على خطوات: يُنظّف النص، ثم يُحوّل إلى رموز صوتية، ثم ترسم شبكة عصبية الموجة. اكتب شيئًا لترى الرموز:")); PhonemeLab()
        P(tr("Supertonic and Pocket TTS skip the symbols and learn the reading straight from letters.", "يتخطى Supertonic وPocket TTS هذه الرموز ويتعلمان القراءة من الحروف مباشرة.")) },
    Lesson("stt", { tr("From voice to text", "من الصوت إلى النص") }, { tr("Look at speech the way a model does", "شاهد الكلام كما يراه النموذج") }, Quiz({ tr("What does a listening model look at?", "إلى ماذا ينظر نموذج الاستماع؟") }, listOf({ tr("A picture of pitch over time", "صورة للترددات عبر الزمن") }, { tr("The file name", "اسم الملف") }, { tr("Only the loudness", "شدة الصوت فقط") }), { tr("That picture is the spectrogram. Vowels show up as horizontal bands and an S as a cloud at the top.", "هذه الصورة هي الطيف الصوتي. تظهر الحركات كأشرطة أفقية، ويظهر حرف السين كسحابة في الأعلى.") })) {
        P(tr("Most listening models do not read the wave directly. They turn it into a spectrogram, a picture of which pitches are loud at each moment, then predict the words. This is your latest recording:", "لا تقرأ معظم نماذج الاستماع الموجة مباشرة، بل تحوّلها إلى طيف صوتي، أي صورة للترددات العالية في كل لحظة، ثم تتوقع الكلمات. هذا آخر تسجيل لديك:")); SpectroLab() },
    Lesson("wer", { tr("Measuring mistakes (WER)", "قياس الأخطاء (WER)") }, { tr("Compare two sentences", "قارن بين جملتين") }, Quiz({ tr("A 10-word sentence has 1 wrong word and 1 missing word. What is the WER?", "جملة من 10 كلمات فيها كلمة خاطئة وكلمة ناقصة. كم يبلغ WER؟") }, listOf({ "20%" }, { "10%" }, { "2%" }), { tr("Wrong, missing and extra words are added up, then divided by the number of correct words: 2 / 10.", "تُجمع الكلمات الخاطئة والناقصة والزائدة ثم تُقسم على عدد الكلمات الصحيحة: 2 / 10.") })) {
        P(tr("Word error rate is the standard score of listening models. 5% means one mistake in 20 words. Edit the second line and watch the score.", "معدل خطأ الكلمات هو المقياس المعتاد لنماذج الاستماع. 5% تعني خطأً واحدًا في كل 20 كلمة. عدّل السطر الثاني وراقب النتيجة.")); WerLab() },
    Lesson("size", { tr("Why models have sizes", "لماذا تختلف أحجام النماذج") }, { tr("Round the numbers and hear the difference", "قرّب الأرقام واسمع الفرق") }, Quiz({ tr("What does int8 change in a model?", "ماذا يغيّر int8 في النموذج؟") }, listOf({ tr("Its numbers are stored with fewer bits", "تُخزّن أرقامه بعدد أقل من البتات") }, { tr("It learns 8 languages", "يتعلم 8 لغات") }, { tr("It uses 8 processors", "يستخدم 8 معالجات") }), { tr("32-bit numbers become 8-bit, so the file is about four times smaller, usually with a small loss of quality.", "تتحول الأرقام من 32 بت إلى 8 بت، فيصغر الملف إلى نحو الربع، مع فقد بسيط في الجودة غالبًا.") })) {
        P(tr("A model is a long list of numbers called parameters. Size on disk is roughly parameters × bits ÷ 8. Storing them with fewer bits is called quantization.", "النموذج قائمة طويلة من الأرقام تسمى معاملات. حجمه التقريبي = عدد المعاملات × البتات ÷ 8. وتخزينها ببتات أقل يسمى التكميم.")); SizeLab()
        P(tr("Here is the same rounding applied to a sound wave, so you can hear it:", "وهذا التقريب نفسه مطبقًا على موجة صوتية لتسمعه:")); BitsLab() },
    Lesson("rtf", { tr("Speed: the real-time factor", "السرعة: معامل الزمن الحقيقي") }, { tr("Will it keep up with speech?", "هل يلحق النموذج بالكلام؟") }, Quiz({ tr("RTF is 0.25. How long does 60 seconds of audio take?", "RTF يساوي 0.25. كم يستغرق صوت مدته 60 ثانية؟") }, listOf({ tr("15 seconds", "15 ثانية") }, { tr("4 minutes", "4 دقائق") }, { tr("25 seconds", "25 ثانية") }), { "60 × 0.25 = 15" })) {
        P(tr("RTF is work time divided by audio time. Under 1, speech can play while it is still being made. Over 1, you wait. Heat and battery saver slow the phone down, so long jobs can get slower.", "RTF هو زمن المعالجة مقسومًا على مدة الصوت. إذا كان أقل من 1 أمكن تشغيل الصوت أثناء توليده، وإذا زاد على 1 فستنتظر. الحرارة ووضع توفير البطارية يبطئان الهاتف، لذلك قد تتباطأ المهام الطويلة.")); RtfLab() },
    Lesson("chips", { tr("CPU, GPU and TPU", "CPU وGPU وTPU") }, { tr("Which chip should do the work?", "أي معالج يناسب العمل؟") }, Quiz({ tr("Why is the GPU not always faster?", "لماذا لا يكون GPU أسرع دائمًا؟") }, listOf({ tr("Moving work to it takes time, and small or uneven steps do not fill it", "لأن نقل العمل إليه يستغرق وقتًا، والخطوات الصغيرة أو غير المنتظمة لا تملؤه") }, { tr("It cannot multiply numbers", "لأنه لا يستطيع ضرب الأرقام") }, { tr("It only works when the screen is off", "لأنه يعمل فقط عند إطفاء الشاشة") }), { tr("A GPU wins when thousands of equal calculations run side by side, such as drawing the final sound wave.", "يتفوق GPU عندما تعمل آلاف الحسابات المتشابهة جنبًا إلى جنب، مثل رسم الموجة الصوتية النهائية.") })) {
        P(tr("The CPU has a few strong cores that can do anything. The GPU has many simple units that do the same calculation on a lot of numbers. The TPU is built only for neural networks, but each model must be prepared for that exact chip.", "يملك المعالج المركزي CPU أنوية قليلة قوية تستطيع فعل أي شيء. ويملك معالج الرسوميات GPU وحدات كثيرة بسيطة تنفذ الحساب نفسه على أرقام كثيرة. أما TPU فمصمم للشبكات العصبية فقط، لكن يجب تجهيز كل نموذج لهذه الشريحة بعينها.")); ChipLab()
        P(tr("Most models here run on the CPU. They are stored in int8, which phone CPUs handle well, and their work is split into many small steps. Kokoro (GPU) sends its sound-drawing part to the graphics chip.", "تعمل معظم النماذج هنا على CPU، فهي مخزنة بصيغة int8 التي تتعامل معها معالجات الهواتف جيدًا، وعملها مقسم إلى خطوات صغيرة كثيرة. أما Kokoro (GPU) فيرسل الجزء الذي يرسم الصوت إلى معالج الرسوميات.")) },
    Lesson("clone", { tr("How voice cloning works", "كيف يعمل استنساخ الصوت") }, { tr("A voice as 256 numbers", "الصوت في 256 رقمًا") }, Quiz({ tr("Someone sends you a voice message asking for money. What proves who it is?", "وصلتك رسالة صوتية تطلب مالًا. ما الذي يثبت هوية المرسل؟") }, listOf({ tr("Calling the person back on a number you know", "الاتصال به على رقم تعرفه") }, { tr("The voice sounds right", "أن الصوت يشبه صوته") }, { tr("The message uses your name", "أن الرسالة تذكر اسمك") }), { tr("A few seconds of audio are enough to copy a voice, so a familiar voice is no longer proof.", "ثوانٍ قليلة تكفي لنسخ الصوت، لذلك لم يعد الصوت المألوف دليلًا.") })) {
        P(tr("A small network listens to the sample and sums up the voice in a list of numbers called an embedding: how deep, bright or nasal it is. Another network then speaks, or re-colours finished speech, to match those numbers.", "تستمع شبكة صغيرة إلى العيّنة وتلخص الصوت في قائمة أرقام تسمى التضمين: مدى عمقه وإشراقه ونبرته. ثم تنطق شبكة أخرى، أو تعيد تلوين كلام جاهز، ليطابق هذه الأرقام.")); EmbedLab()
        P(tr("Clone only your own voice, or the voice of someone who agreed. Tell listeners when a voice is generated.", "استنسخ صوتك فقط، أو صوت من وافق على ذلك، وأخبر المستمعين بأن الصوت مولّد.")) })

@Composable fun LearnScreen() { val l = lessons.firstOrNull { it.id == Nav.lesson }; if (l != null) key(l.id) { LessonView(l) } else {
    val done = Prefs.lessonsDone.split(",").filter { it.isNotEmpty() }
    Page(tr("Learn", "تعلّم"), tr("Try it yourself: how speech AI works", "جرّب بنفسك: كيف يعمل ذكاء الصوت")) {
        Panel(color = MaterialTheme.colorScheme.primaryContainer) { Row(verticalAlignment = Alignment.CenterVertically) { H(tr("${done.size} of ${lessons.size} lessons done", "أنهيت ${done.size} من ${lessons.size} دروس"), Modifier.weight(1f)) }; LinearProgressIndicator({ done.size / lessons.size.toFloat() }, Modifier.fillMaxWidth(), drawStopIndicator = {}) }
        lessons.forEach { x -> Panel(Modifier.testTag("lesson_${x.id}"), onClick = { Nav.lesson = x.id }) { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { H(x.title()); Dim(x.sub()) }; if (x.id in done) Icon(Icons.Outlined.CheckCircle, tr("Done", "مكتمل"), tint = MaterialTheme.colorScheme.primary) } } }
        H(tr("Words to know", "مصطلحات")); Glossary() } } }

@Composable private fun LessonView(l: Lesson) = Column(Modifier.fillMaxSize().verticalScrollState().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) { Act(Icons.AutoMirrored.Outlined.ArrowBack, tr("Back", "رجوع")) { App.player.stop(); Nav.lesson = null }; Text(l.title(), style = MaterialTheme.typography.headlineSmall) }
    l.body(this); QuizView(l)
    val i = lessons.indexOf(l); if (i < lessons.size - 1) OutlinedButton({ App.player.stop(); Nav.lesson = lessons[i + 1].id }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(tr("Next: ", "التالي: ") + lessons[i + 1].title()) }
}
@Composable private fun QuizView(l: Lesson) { val order = remember { l.quiz.a.indices.shuffled() }; var got by remember { mutableIntStateOf(-1) }; val c = MaterialTheme.colorScheme
    Panel { H(tr("Check yourself", "اختبر نفسك")); Text(l.quiz.q(), style = MaterialTheme.typography.bodyLarge)
        order.forEach { i -> val right = i == 0; val show = got >= 0 && (i == got || right)
            Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(when { show && right -> c.primaryContainer; show -> c.errorContainer; else -> c.surfaceContainer }).then(if (got < 0) Modifier.clickableRow { got = i; if (right && l.id !in Prefs.lessonsDone.split(",")) Prefs.lessonsDone = (Prefs.lessonsDone.split(",").filter { it.isNotEmpty() } + l.id).joinToString(",") } else Modifier).padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Text(l.quiz.a[i](), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); if (show) Icon(if (right) Icons.Outlined.Check else Icons.Outlined.Close, if (right) tr("Correct", "صحيح") else tr("Wrong", "خطأ")) } }
        if (got >= 0) { Text(if (got == 0) tr("Correct.", "إجابة صحيحة.") else tr("Not quite.", "ليست الإجابة الصحيحة."), style = MaterialTheme.typography.titleSmall); Dim(l.quiz.why()); if (got != 0) TextButton({ got = -1 }) { Text(tr("Try again", "حاول مرة أخرى")) } } }
}
private fun Modifier.clickableRow(f: () -> Unit) = this.then(Modifier.clickable(onClick = f))

@Composable private fun Plot(n: Int = 400, dots: Boolean = false, f: (Float) -> Float) { val c = MaterialTheme.colorScheme
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Canvas(Modifier.fillMaxWidth().height(130.dp).clip(MaterialTheme.shapes.medium).background(c.surfaceContainer)) {
        drawLine(c.outlineVariant, Offset(0f, size.height / 2), Offset(size.width, size.height / 2)); val p = Path()
        for (i in 0..n) { val x = i / n.toFloat(); val y = size.height / 2 - f(x) * size.height * .42f; if (i == 0) p.moveTo(0f, y) else p.lineTo(x * size.width, y); if (dots) drawCircle(c.tertiary, 3.dp.toPx(), Offset(x * size.width, y)) }
        drawPath(p, c.primary, style = Stroke(2.5.dp.toPx())) } } }

private fun shape(s: Int, ph: Float): Float { val p = ph - kotlin.math.floor(ph); return when (s) { 0 -> sin(2 * PI * p).toFloat(); 1 -> if (p < .5f) .7f else -.7f; else -> (2 * p - 1) * .8f } }
@Composable private fun ToneLab() { var hz by remember { mutableFloatStateOf(220f) }; var amp by remember { mutableFloatStateOf(.6f) }; var s by remember { mutableIntStateOf(0) }
    Panel { Plot { x -> amp * shape(s, x * .02f * hz) }; Dim(tr("20 thousandths of a second", "20 جزءًا من ألف من الثانية"))
        Chips { listOf(tr("Smooth (sine)", "ناعمة (جيبية)"), tr("Square", "مربعة"), tr("Saw", "منشارية")).forEachIndexed { i, t -> Pick(t, s == i) { s = i } } }
        Knob(tr("Pitch", "التردد"), "${hz.roundToInt()} Hz", tr("Men usually speak around 120 Hz, women around 210 Hz.", "يتكلم الرجال عادة حول 120 هرتز والنساء حول 210 هرتز."), hz, 80f..1000f) { hz = it }
        Knob(tr("Loudness", "الشدة"), "${(amp * 100).roundToInt()}%", tr("The height of the wave.", "ارتفاع الموجة."), amp, .05f..1f) { amp = it }
        Big(tr("Play tone", "شغّل النغمة"), Icons.Outlined.PlayArrow) { val r = 44100; App.player.play("tone", Pcm(FloatArray(r * 3 / 2) { amp * .5f * shape(s, it * hz / r) }, r).fadeIn(0, 800).fadeOut(r * 3 / 2 - 2000, r * 3 / 2)) } } }

/** A rising chirp plus a soft hiss: easy to hear what a low sample rate removes. */
private fun chirp(r: Int = 44100): Pcm { val n = r * 2; var ph = 0.0; val rnd = java.util.Random(1); return Pcm(FloatArray(n) { i -> ph += (200 + 9000.0 * (i / n.toDouble()).pow(1.6)) / r; (.35 * sin(2 * PI * ph) + .03 * rnd.nextGaussian()).toFloat() }, r).fadeIn(0, 2000).fadeOut(n - 4000, n) }
@Composable private fun RateLab() { val rates = listOf(4000, 8000, 16000, 24000, 44100); var i by remember { mutableIntStateOf(1) }; val mine = Library.sounds.firstOrNull { it.audio && it.seconds < 60 }; var own by remember { mutableStateOf(false) }
    Panel { Plot(rates[i] / 1000, true) { x -> .8f * sin(2 * PI * 3 * x).toFloat() }; Dim(tr("Dots are the measurements taken in one thousandth of a second (tone: 3,000 Hz).", "النقاط هي القياسات المأخوذة في جزء من ألف من الثانية (نغمة 3,000 هرتز)."))
        Knob(tr("Sample rate", "معدل العينات"), "${rates[i]} Hz", tr("Phone calls used 8,000 Hz for decades. CDs use 44,100 Hz.", "استخدمت المكالمات الهاتفية 8,000 هرتز لعقود، وتستخدم الأقراص المدمجة 44,100 هرتز."), i.toFloat(), 0f..4f, 3) { i = it.roundToInt() }
        if (mine != null) Chips { Pick(tr("Rising tone", "نغمة صاعدة"), !own) { own = false }; Pick(mine.name.take(28), own) { own = true } }
        Big(tr("Listen at this rate", "استمع بهذا المعدل"), Icons.Outlined.PlayArrow) { App.scope.launch(kotlinx.coroutines.Dispatchers.Default) { val p = (if (own && mine != null) Wav.read(mine.file) else chirp()).resample(rates[i]).resample(44100); App.player.play("rate", p) } } } }

@Composable private fun TashkeelLab() { val ws = listOf("كَتَبَ" to tr("he wrote", "فعل ماضٍ"), "كُتِبَ" to tr("it was written", "مبني للمجهول"), "كُتُبٌ" to tr("books", "جمع كتاب"), "كَتَّبَ" to tr("he made someone write", "جعله يكتب")); var on by remember { mutableIntStateOf(0) }; val ipa = rememberIpa(ws[on].first, "ar")
    Panel { Chips { ws.forEachIndexed { i, w -> Pick(w.first, on == i) { on = i } } }; Text(ws[on].first, style = MaterialTheme.typography.headlineMedium); Dim(ws[on].second); Text(if (ipa.isEmpty()) "…" else "/ $ipa /", style = MaterialTheme.typography.titleLarge) } }
@Composable private fun rememberIpa(t: String, v: String) = produceState("", t, v) { value = kotlinx.coroutines.withContext(Engines.thread) { runCatching { if (t.isBlank()) "" else Engines.ipa(Engines.phonemes(t, v)) }.getOrElse { it.message.orEmpty() } } }.value
@Composable private fun PhonemeLab() { var t by remember { mutableStateOf(if (Prefs.arabicUi) "مَرْحَبًا بِكَ" else "Hello, my friend") }; val ar = com.ab0x.localmlsound.engine.TextTools.arabic(t); val ipa = rememberIpa(t.take(200), if (ar) "ar" else "en-us")
    Panel { OutlinedTextField(t, { t = it }, Modifier.fillMaxWidth(), textStyle = MaterialTheme.typography.bodyLarge.auto); Text(ipa.ifBlank { "…" }, style = MaterialTheme.typography.titleLarge); Dim(tr("Symbols from the International Phonetic Alphabet. ˈ marks the stressed part and ː a long sound.", "رموز من الأبجدية الصوتية الدولية. تدل ˈ على موضع النبر و ː على الصوت الممدود.")) } }
@Composable private fun SpectroLab() { val i = Library.sounds.firstOrNull { it.audio && it.seconds in 0.5f..120f }; val p = remember(i) { i?.let { Wav.read(it.file) } ?: chirp() }
    Panel { H(i?.name ?: tr("A rising tone (create or record speech to see it here)", "نغمة صاعدة (أنشئ كلامًا أو سجّله لتراه هنا)")); Spectro(p.slice(0, p.rate * 8)); PlayBar("spectro", p.slice(0, p.rate * 8)) } }

fun wer(ref: String, hyp: String): Triple<Int, Int, Float> { fun w(s: String) = s.lowercase().split(Regex("[^\\p{L}\\p{M}\\p{N}']+")).filter { it.isNotEmpty() }
    val r = w(ref); val h = w(hyp); var d = IntArray(h.size + 1) { it }
    for (i in 1..r.size) { val n = IntArray(h.size + 1); n[0] = i; for (j in 1..h.size) n[j] = minOf(d[j] + 1, n[j - 1] + 1, d[j - 1] + if (r[i - 1] == h[j - 1]) 0 else 1); d = n }
    return Triple(d[h.size], r.size, if (r.isEmpty()) 0f else d[h.size] * 100f / r.size) }
@Composable private fun WerLab() { var a by remember { mutableStateOf(tr("the engineer checked the main panel this morning", "فحص المهندس اللوحة الرئيسية هذا الصباح")) }; var b by remember { mutableStateOf(tr("the engineer checked the main banner morning", "فحص المهندس اللوحة الرأسية الصباح")) }; val (e, n, p) = wer(a, b)
    Panel { OutlinedTextField(a, { a = it }, Modifier.fillMaxWidth(), label = { Text(tr("What was said", "ما قيل فعلًا")) }, textStyle = MaterialTheme.typography.bodyLarge.auto); OutlinedTextField(b, { b = it }, Modifier.fillMaxWidth(), label = { Text(tr("What the model wrote", "ما كتبه النموذج")) }, textStyle = MaterialTheme.typography.bodyLarge.auto)
        Text("WER ${f1(p)}%", style = MaterialTheme.typography.headlineSmall); Dim(tr("$e mistakes in $n words", "$e أخطاء في $n كلمات")) } }

@Composable private fun SizeLab() { var m by remember { mutableFloatStateOf(82f) }; var bits by remember { mutableIntStateOf(8) }
    Panel { Knob(tr("Parameters", "عدد المعاملات"), "${m.roundToInt()} M", tr("Kokoro has 82 million. Whisper small has 244 million.", "يملك Kokoro‏ 82 مليونًا، وWhisper small‏ 244 مليونًا."), m, 5f..800f) { m = it }; Chips { listOf(32, 16, 8, 4).forEach { x -> Pick("$x bit", bits == x) { bits = x } } }
        Text("≈ ${(m * bits / 8).roundToInt()} MB", style = MaterialTheme.typography.headlineSmall); LinearProgressIndicator({ (m * bits / 8 / 3200).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), drawStopIndicator = {}) } }
@Composable private fun BitsLab() { var b by remember { mutableIntStateOf(4) }; fun q(x: Float): Float { val l = 2f.pow(b - 1); return (x * l).roundToInt() / l }
    Panel { Plot { x -> q(.85f * sin(2 * PI * 2 * x).toFloat()).coerceIn(-1f, 1f) }; Knob(tr("Bits per sample", "البتات لكل عينة"), "$b", tr("Normal recordings use 16 bits.", "تستخدم التسجيلات المعتادة 16 بت."), b.toFloat(), 2f..12f, 9) { b = it.roundToInt() }
        Big(tr("Play it", "شغّل الصوت"), Icons.Outlined.PlayArrow) { val i = Library.sounds.firstOrNull { it.audio && it.seconds < 60 }; val p = i?.let { Wav.read(it.file).normalize() } ?: Pcm(FloatArray(66150) { .8f * sin(2 * PI * 262 * it / 44100).toFloat() }, 44100); App.player.play("bits", Pcm(FloatArray(p.samples.size) { q(p.samples[it]) * .6f }, p.rate)) } } }
@Composable private fun RtfLab() { var r by remember { mutableFloatStateOf(.25f) }; var len by remember { mutableFloatStateOf(60f) }
    Panel { Knob(tr("RTF", "RTF"), f2(r), tr("See the real value of each model in its details.", "تجد القيمة الفعلية لكل نموذج في تفاصيله."), r, .02f..3f) { r = it }; Knob(tr("Audio length", "مدة الصوت"), clock(len), tr("How much audio you want to make or read.", "مدة الصوت التي تريد توليدها أو قراءتها."), len, 5f..600f) { len = it }
        Text(tr("Ready in ${clock(r * len)}", "جاهز خلال ${clock(r * len)}"), style = MaterialTheme.typography.headlineSmall); Dim(if (r < 1) tr("Fast enough to play while creating.", "سريع بما يكفي للتشغيل أثناء التوليد.") else tr("Too slow to play live. Wait for the whole recording.", "أبطأ من أن يُشغّل مباشرة. انتظر اكتمال التسجيل.")) } }
@Composable private fun EmbedLab() { val vs = Library.voices; val ready = com.ab0x.localmlsound.engine.ModelStore.ready(com.ab0x.localmlsound.engine.Catalog.openvoice); val c = MaterialTheme.colorScheme
    if (vs.isEmpty() || !ready) { Panel { Dim(tr("Save a voice in the Clone tab and download OpenVoice to see its numbers here.", "احفظ صوتًا من تبويب الاستنساخ وحمّل OpenVoice لترى أرقامه هنا.")) }; return }
    val es by produceState<List<FloatArray>>(emptyList(), vs) { value = kotlinx.coroutines.withContext(Engines.thread) { runCatching { vs.take(4).map { Engines.converter(4).embed(Wav.read(it.file)) } }.getOrDefault(emptyList()) } }
    Panel { es.forEachIndexed { k, e -> Text(vs[k].name, style = MaterialTheme.typography.titleSmall); val top = e.maxOf { abs(it) }.coerceAtLeast(1e-4f); Canvas(Modifier.fillMaxWidth().height(44.dp).clip(MaterialTheme.shapes.small).background(c.surfaceContainer)) { val w = size.width / 128; for (i in 0 until 128) { val v = e[i] / top; drawLine(if (v > 0) c.primary else c.tertiary, Offset((i + .5f) * w, size.height / 2), Offset((i + .5f) * w, size.height / 2 * (1 - v)), w * .7f) } } }; Dim(tr("The first 128 of 256 numbers. Two recordings of the same person give similar patterns.", "أول 128 رقمًا من 256. يعطي تسجيلان للشخص نفسه نمطين متشابهين.")) } }

@Composable private fun Glossary() { val g = listOf("TTS" to tr("Text to speech: a program that reads text aloud.", "تحويل النص إلى كلام: برنامج يقرأ النص بصوت."), "STT / ASR" to tr("Speech to text, or automatic speech recognition.", "تحويل الكلام إلى نص، أو التعرف الآلي على الكلام."), "ONNX" to tr("A common file format for neural networks. Almost every model here uses it.", "صيغة ملفات مشتركة للشبكات العصبية، وتستخدمها معظم النماذج هنا."), "VAD" to tr("Voice activity detection: finds where someone is speaking.", "كشف النشاط الصوتي: يحدد متى يتكلم أحد."), "RTF" to tr("Real-time factor: work time divided by audio time.", "معامل الزمن الحقيقي: زمن المعالجة مقسومًا على مدة الصوت."), "WER" to tr("Word error rate: share of words that are wrong, missing or extra.", "معدل خطأ الكلمات: نسبة الكلمات الخاطئة أو الناقصة أو الزائدة."), "int8" to tr("Numbers stored in 8 bits to make a model smaller and faster.", "أرقام مخزنة في 8 بت لتصغير النموذج وتسريعه."), tr("Embedding", "التضمين") to tr("A list of numbers that sums something up, here a voice.", "قائمة أرقام تلخص شيئًا، وهو هنا الصوت."), "Streaming" to tr("Giving results while the input is still arriving.", "إعطاء النتائج بينما لا يزال الصوت يصل."), "Zero-shot" to tr("Copying a voice from one sample, with no training.", "نسخ صوت من عيّنة واحدة دون تدريب."), "Vocoder" to tr("The part that turns a spectrogram into a wave.", "الجزء الذي يحوّل الطيف إلى موجة صوتية."), "Diffusion / flow matching" to tr("Making sound by cleaning noise step by step.", "توليد الصوت بتنقية الضوضاء خطوة بخطوة."), "Token" to tr("The unit a model reads or writes: a letter, part of a word, or a slice of sound.", "الوحدة التي يقرؤها النموذج أو يكتبها: حرف أو جزء من كلمة أو شريحة صوت."))
    Panel { g.forEach { (a, b) -> Column { Text(a, style = MaterialTheme.typography.titleSmall); Dim(b) } } } }

/** The same voice model on two chips, with the numbers measured on this phone. */
@Composable private fun ChipLab() = Panel { H(tr("Race on your phone", "سباق على هاتفك")); val a = com.ab0x.localmlsound.engine.Catalog.find("kokoro-cpu")!!; val b = com.ab0x.localmlsound.engine.Catalog.find("kokoro-gpu")!!
    listOf(a, b).forEach { m -> val r = Prefs.measured(m.id); Row(verticalAlignment = Alignment.CenterVertically) { Text(m.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall); Text(r?.let { "RTF ${f2(it.rtf)}" } ?: "–", style = MonoText) }; LinearProgressIndicator({ (r?.rtf ?: 0f).coerceIn(0f, 2f) / 2 }, Modifier.fillMaxWidth(), drawStopIndicator = {}) }
    Dim(tr("A shorter bar is faster. Download both models, speak the same English text with each, then come back.", "الشريط الأقصر هو الأسرع. حمّل النموذجين، وانطق النص الإنجليزي نفسه بكل منهما، ثم عد إلى هنا.")); TextButton({ Nav.models(com.ab0x.localmlsound.engine.Kind.TTS) }) { Text(tr("Open Models", "افتح النماذج")) } }
