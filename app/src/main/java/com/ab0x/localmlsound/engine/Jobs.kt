package com.ab0x.localmlsound.engine

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import com.ab0x.localmlsound.App
import com.ab0x.localmlsound.audio.Pcm
import com.ab0x.localmlsound.audio.Recorder
import com.ab0x.localmlsound.audio.Wav
import com.ab0x.localmlsound.data.Library
import com.ab0x.localmlsound.data.Measured
import com.ab0x.localmlsound.data.Prefs
import com.ab0x.localmlsound.data.Voice
import com.ab0x.localmlsound.data.tr
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineStream
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.min

enum class St { IDLE, RUN, DONE, SKIP }

/** One box of the signal chain. */
class Stage(val id: String, val title: () -> String, val about: () -> String) {
    var st by mutableStateOf(St.IDLE); var ms by mutableLongStateOf(0L); var out by mutableStateOf("")
    fun reset() { st = St.IDLE; ms = 0; out = "" }
    inline fun <T> time(f: () -> T): T { if (st != St.RUN) com.ab0x.localmlsound.data.Report.step("$id ${Speak.job.model}"); st = St.RUN; val t = System.nanoTime(); try { return f() } finally { ms += (System.nanoTime() - t) / 1_000_000 } }
}

data class Stats(val model: String = "", val loadMs: Long = 0, val firstMs: Long = 0, val workMs: Long = 0, val audioSec: Float = 0f, val rate: Int = 0, val ramMb: Int = 0, val threads: Int = 0, val chars: Int = 0, val device: String = "CPU") {
    val rtf get() = if (audioSec > 0) workMs / 1000f / audioSec else 0f
}

class JobState {
    var running by mutableStateOf(false); var progress by mutableFloatStateOf(0f); var error by mutableStateOf<String?>(null)
    var stats by mutableStateOf<Stats?>(null); @Volatile var cancel = false
    /** Model in use, for problem reports. */
    @Volatile var model = ""
    fun begin() { running = true; progress = 0f; error = null; stats = null; cancel = false }
}

object TextTools {
    private val marks = Regex("[\\u064B-\\u0652\\u0670]")
    fun hasArabic(s: String) = s.any { it in '\u0600'..'\u06FF' }
    fun arabic(s: String): Boolean { val a = s.count { it in '\u0600'..'\u06FF' && it.isLetter() }; val l = s.count { it in 'a'..'z' || it in 'A'..'Z' }; return a > 0 && a * 2 >= l }
    fun strip(s: String) = marks.replace(s, "")
    /** Share of Arabic letters that already carry a mark. */
    fun marked(s: String): Float { val n = s.count { it in '\u0621'..'\u064A' }; return if (n == 0) 0f else marks.findAll(s).count() / n.toFloat() }
    /** Sentence-sized pieces: long enough to sound natural, short enough to start speaking quickly. */
    fun split(text: String, max: Int = 220): List<String> {
        val out = ArrayList<String>()
        for (raw in Regex("(?<=[.!?؟؛;…])\\s+|\\n+").split(text.trim())) {
            var s = raw.trim(); if (s.none { it.isLetterOrDigit() }) continue
            while (s.length > max) { var c = s.lastIndexOfAny(charArrayOf(',', '،', ':'), max); if (c < max / 3) c = s.lastIndexOf(' ', max); if (c < max / 3) c = max - 1; out += s.substring(0, c + 1).trim(); s = s.substring(c + 1).trim() }
            if (s.isNotEmpty()) { val l = out.lastOrNull(); if (l != null && s.length < 12 && l.length + s.length < max && arabic(l) == arabic(s)) out[out.size - 1] = "$l $s" else out += s }
        }
        return out
    }
}

/** Text → speech. */
object Speak {
    val job = JobState()
    val stages = listOf(
        Stage("text", { tr("Text", "النص") }, { tr("Splits the text into sentences, so the first one can play while the rest are still being made.", "يقسّم النص إلى جمل، فتُسمع الجملة الأولى بينما يجري توليد البقية.") }),
        Stage("tashkeel", { tr("Tashkeel", "التشكيل") }, { tr("Arabic is normally written without short vowels. A small model (CATT) adds them, so words are read correctly.", "تُكتب العربية عادةً دون حركات. يضيف نموذج صغير (CATT) الحركات لتُقرأ الكلمات بشكل صحيح.") }),
        Stage("phon", { tr("Phonemes", "الأصوات") }, { tr("Turns letters into sound symbols (IPA). Some models skip this and read letters directly.", "يحوّل الحروف إلى رموز صوتية (IPA). بعض النماذج تتخطى هذه الخطوة وتقرأ الحروف مباشرة.") }),
        Stage("model", { tr("Voice model", "نموذج الصوت") }, { tr("The neural network turns the symbols into a sound wave. This is the heaviest step.", "تحوّل الشبكة العصبية الرموز إلى موجة صوتية. هذه أثقل خطوة.") }),
        Stage("clone", { tr("Voice change", "تغيير الصوت") }, { tr("Swaps the voice for your cloned one and keeps the words and timing.", "يستبدل الصوت بصوتك المستنسخ مع الإبقاء على الكلمات والتوقيت.") }),
        Stage("wave", { tr("Audio", "الصوت") }, { tr("The finished sentences are joined into one recording.", "تُجمع الجمل الجاهزة في تسجيل واحد.") }))
    private fun s(id: String) = stages.first { it.id == id }
    val envelope = mutableStateListOf<Float>()
    var result by mutableStateOf<Pcm?>(null); var file by mutableStateOf<File?>(null)
    const val LIVE = "live-tts"

    fun stop() { job.cancel = true; App.player.stop() }

    fun start(text: String, m: Model, sid: Int, speed: Float, steps: Int, threads: Int, voice: Voice?, tashkeel: Boolean, play: Boolean, save: Boolean = true) {
        if (job.running) return
        job.begin(); job.model = m.id + (if (voice != null) " + cloned voice" else ""); stages.forEach { it.reset() }; envelope.clear(); result = null; file = null; App.player.stop(); WorkService.ensure()
        App.scope.launch(Engines.thread) {
            try {
                val p = run(text, m, sid, speed, steps, threads, voice, tashkeel, play)
                if (p != null && p.samples.isNotEmpty()) { result = p; if (save) file = Library.saveTest(TextTools.strip(text).split(Regex("\\s+")).take(6).joinToString(" "), p, m.name + (voice?.let { " · ${it.name}" } ?: "")) }
            } catch (e: Throwable) { job.error = e.message ?: e.toString(); App.player.stop() } finally { if (play) App.player.endLive(); job.running = false }
        }
    }

    /**
     * ZipVoice works out how long the new speech must be from the pace of the sample: its length divided by its words.
     * Words that do not belong to the sample make that pace absurd, and it then tries to create minutes of sound and runs out of memory.
     */
    fun zipvoiceProblem(words: String, seconds: Float): String? {
        val latin = words.count { it in 'a'..'z' || it in 'A'..'Z' }; val pace = latin / seconds.coerceAtLeast(.1f)
        return when {
            TextTools.arabic(words) || latin < 8 -> tr("ZipVoice needs a sample spoken in English, with its English words written down. For an Arabic sample use Supertonic with OpenVoice.", "يحتاج ZipVoice إلى عيّنة منطوقة بالإنجليزية مع كتابة كلماتها الإنجليزية. للعيّنة العربية استخدم Supertonic مع OpenVoice.")
            pace < 4 || pace > 32 -> tr("The words written for this voice do not match the length of its sample. Correct them in the Clone tab.", "الكلمات المكتوبة لهذا الصوت لا تطابق مدة العيّنة. صحّحها من تبويب الاستنساخ.")
            else -> null
        }
    }

    /** The whole chain. Returns null when stopped before any sound was made. */
    fun run(text: String, m: Model, sid: Int, speed: Float, steps: Int, threads: Int, voice: Voice?, tashkeel: Boolean, play: Boolean): Pcm? {
        val t0 = System.nanoTime(); fun since() = (System.nanoTime() - t0) / 1_000_000
        val parts = s("text").time { TextTools.split(text) }; require(parts.isNotEmpty()) { tr("Write some text first.", "اكتب نصًا أولًا.") }
        s("text").apply { out = parts.joinToString("\n"); st = St.DONE }
        val native = voice != null && m.cloneNative; val convert = voice != null && !native
        if (m.cloneNative) requireNotNull(voice) { tr("${m.name} speaks only with a cloned voice. Make one in the Clone tab.", "${m.name} يتكلم بصوت مستنسخ فقط. أنشئ صوتًا من تبويب الاستنساخ.") }
        if (m.engine == Engine.ZIPVOICE) require(voice!!.transcript.isNotBlank()) { tr("ZipVoice also needs the words spoken in the sample. Add them to the voice in the Clone tab.", "يحتاج ZipVoice أيضًا إلى الكلمات المنطوقة في العيّنة. أضفها إلى الصوت من تبويب الاستنساخ.") }
        if (m.engine == Engine.ZIPVOICE) zipvoiceProblem(voice!!.transcript, voice.seconds)?.let { error(it) }
        if (convert) require(ModelStore.ready(Catalog.openvoice)) { tr("Download the voice changer (OpenVoice) in Models to use a cloned voice with ${m.name}.", "حمّل مغيّر الصوت (OpenVoice) من النماذج لاستخدام صوت مستنسخ مع ${m.name}.") }
        val doMarks = tashkeel && m.likesTashkeel && ModelStore.ready(Catalog.catt)
        val (tts, loadMs) = s("model").time { Engines.tts(m, threads, speed) }; s("model").ms = 0
        val gc = GenerationConfig(sid = sid.coerceIn(0, maxOf(0, tts.speakers - 1)), speed = speed, numSteps = if (m.engine == Engine.ZIPVOICE) min(steps, 8) else steps)
        val refAudio = voice?.let { Wav.read(it.file) }
        if (native) { gc.referenceAudio = refAudio!!.samples; gc.referenceSampleRate = refAudio.rate; gc.referenceText = voice!!.transcript }
        val target = if (convert) s("clone").time { Engines.converter(threads).embed(refAudio!!) } else null
        val src = FloatArray(256); var srcN = 0
        val done = ArrayList<Pcm>(); var first = 0L; var work = 0L; var live = false
        for ((i, part0) in parts.withIndex()) {
            if (job.cancel) break
            val w0 = System.nanoTime(); var part = part0; val ar = TextTools.arabic(part)
            if (doMarks && ar && TextTools.marked(part) < 0.3f) { val g = s("tashkeel"); part = g.time { Engines.tashkeel(part) }; g.out += (if (g.out.isEmpty()) "" else "\n") + part }
            gc.extra = when (m.engine) { Engine.SUPERTONIC -> mapOf("lang" to if (ar) "ar" else "en"); Engine.POCKET -> mapOf("seed" to "7"); else -> null }
            gc.phonemeCodepoints = m.phonemes?.let { v -> val g = s("phon"); g.time { Engines.phonemes(part, v) }.also { g.out += (if (g.out.isEmpty()) "" else "\n") + Engines.ipa(it) } }
            var pcm = s("model").time { tts.say(if (m.phonemes != null) "" else part, gc) { job.cancel } }
            if (job.cancel && pcm.samples.isEmpty()) break
            if (pcm.samples.isEmpty()) error(tr("The model made no sound for: ", "لم يولّد النموذج صوتًا للجملة: ") + part0)
            if (target != null) pcm = s("clone").time {
                val c = Engines.converter(threads); val e = c.embed(pcm); for (k in e.indices) src[k] = (src[k] * srcN + e[k]) / (srcN + 1); srcN++
                val out = c.convert(pcm, src, target); val g = pcm.rms() / out.rms().coerceAtLeast(1e-4f); Pcm(FloatArray(out.samples.size) { (out.samples[it] * g).coerceIn(-1f, 1f) }, out.rate)
            }
            pcm = Pcm(pcm.samples + FloatArray(pcm.rate / 5), pcm.rate)
            work += (System.nanoTime() - w0) / 1_000_000; if (done.isEmpty()) first = since(); done += pcm
            if (play && !job.cancel) { if (!live) { App.player.startLive(LIVE, pcm.rate); live = true }; App.player.push(pcm.samples) }
            Snapshot.withMutableSnapshot { envelope.addAll(pcm.envelope((pcm.seconds * 12).toInt().coerceAtLeast(4)).toList()) }
            job.progress = (i + 1f) / parts.size
        }
        for (g in stages) if (g.st == St.RUN) g.st = St.DONE else if (g.st == St.IDLE) g.st = St.SKIP
        if (done.isEmpty()) return null
        val all = s("wave").time { Pcm.concat(done) }; s("wave").apply { st = St.DONE; out = "${all.rate} Hz · ${all.samples.size} samples" }
        job.stats = Stats(m.name, loadMs, first, work, all.seconds, all.rate, Engines.ramMb(), threads, text.length, tts.device)
        val old = Prefs.measured(m.id); if (!job.cancel) Prefs.setMeasured(m.id, Measured(job.stats!!.rtf, if (loadMs > 0) loadMs else old?.loadMs ?: 0, job.stats!!.ramMb))
        return all
    }
}

data class Seg(val start: Float, val end: Float, val text: String)

/** Speech → text, from a file or live from the microphone. */
object Listen {
    val job = JobState()
    val stages = listOf(
        Stage("in", { tr("Audio", "الصوت") }, { tr("The recording becomes 16,000 numbers per second in one channel, which is what listening models expect.", "يتحوّل التسجيل إلى 16,000 رقم في الثانية بقناة واحدة، وهو ما تتوقعه نماذج الاستماع.") }),
        Stage("vad", { tr("Find speech", "كشف الكلام") }, { tr("A tiny model (Silero VAD) skips silence and cuts the audio into sentences.", "نموذج صغير جدًا (Silero VAD) يتخطى الصمت ويقطّع الصوت إلى جمل.") }),
        Stage("model", { tr("Listening model", "نموذج الاستماع") }, { tr("Looks at the sound picture of each sentence and predicts the words.", "ينظر إلى الصورة الصوتية لكل جملة ويتوقع الكلمات.") }),
        Stage("out", { tr("Text", "النص") }, { tr("Sentences are put together with their start and end times.", "تُجمع الجمل مع أوقات بدايتها ونهايتها.") }))
    private fun s(id: String) = stages.first { it.id == id }
    val segs = mutableStateListOf<Seg>()
    var partial by mutableStateOf(""); var source by mutableStateOf<Pcm?>(null); var live by mutableStateOf(false); private set
    var title by mutableStateOf("")
    val text get() = segs.joinToString("\n") { it.text }

    fun clear() { segs.clear(); partial = ""; source = null; stages.forEach { it.reset() }; job.stats = null; job.error = null; job.progress = 0f }
    fun stop() { job.cancel = true }

    fun start(name: String, m: Model, lang: String, translate: Boolean, threads: Int, load: () -> Pcm) {
        if (job.running || live) return
        clear(); title = name; job.begin(); Speak.job.model = m.id; WorkService.ensure()
        App.scope.launch(Engines.thread) { try { run(m, lang, translate, threads, load) } catch (e: Throwable) { job.error = e.message ?: e.toString() } finally { job.running = false } }
    }

    fun run(m: Model, lang: String, translate: Boolean, threads: Int, load: () -> Pcm): String {
        val src = s("in").time { load().resample(16000) }; source = src; s("in").apply { st = St.DONE; out = "16000 Hz · ${"%.1f".format(java.util.Locale.US, src.seconds)} s" }
        val t0 = System.nanoTime(); val (rec, loadMs) = s("model").time { Engines.stt(m, lang, translate, threads) }; s("model").ms = 0; var first = 0L; var work = 0L
        fun got(x: Seg) { if (x.text.isNotBlank()) { if (first == 0L) first = (System.nanoTime() - t0) / 1_000_000; segs += x } }
        if (rec is OnlineRecognizer) {
            s("vad").st = St.SKIP; val live = Streamer(rec, lang); val step = 8000; var i = 0
            while (i < src.samples.size && !job.cancel) { val e = min(i + step, src.samples.size); val w = System.nanoTime(); s("model").time { live.feed(src.samples.copyOfRange(i, e)) { got(it) } }; partial = live.partial; work += (System.nanoTime() - w) / 1_000_000; i = e; job.progress = i / src.samples.size.toFloat() }
            val w = System.nanoTime(); s("model").time { live.finish { got(it) } }; work += (System.nanoTime() - w) / 1_000_000; partial = ""
        } else {
            val list = s("vad").time { speech(src.samples) }; s("vad").apply { st = St.DONE; out = tr("${list.size} pieces of speech", "${list.size} مقطع كلام") }
            val total = list.sumOf { it.second.size }.coerceAtLeast(1); var n = 0
            for ((at, x) in list) { if (job.cancel) break; val w = System.nanoTime(); val t = s("model").time { Engines.transcribe(rec as OfflineRecognizer, m, x, lang) }; work += (System.nanoTime() - w) / 1_000_000; got(Seg(at / 16000f, (at + x.size) / 16000f, t)); n += x.size; job.progress = n / total.toFloat() }
        }
        finish(m, src, loadMs, first, work, threads); return text
    }
    private fun finish(m: Model, src: Pcm, loadMs: Long, first: Long, work: Long, threads: Int) {
        s("model").st = St.DONE; s("out").apply { st = St.DONE; out = text }
        job.stats = Stats(m.name, loadMs, first, work, src.seconds, 16000, Engines.ramMb(), threads, text.length)
        if (!job.cancel && src.seconds > 2) Prefs.setMeasured(m.id, Measured(job.stats!!.rtf, if (loadMs > 0) loadMs else Prefs.measured(m.id)?.loadMs ?: 0, job.stats!!.ramMb))
    }

    /** (start sample, samples) for each stretch of speech, with 0.35 s of context before and 0.2 s after, so soft first letters are not lost. */
    fun speech(x: FloatArray): List<Pair<Int, FloatArray>> {
        val v = Engines.vad(18f); val out = ArrayList<Pair<Int, FloatArray>>()
        fun drain() { while (!v.empty()) { val g = v.front(); val a = (g.start.toInt() - 5600).coerceAtLeast(out.lastOrNull()?.let { it.first + it.second.size } ?: 0); val e = min(g.start.toInt() + g.samples.size + 3200, x.size); if (e > a) out += a to x.copyOfRange(a, e); v.pop() } }
        try { var i = 0; while (i + 512 <= x.size) { v.acceptWaveform(x.copyOfRange(i, i + 512)); drain(); i += 512 }; v.flush(); drain() } finally { v.release() }
        return out
    }

    private class Streamer(val r: OnlineRecognizer, val lang: String) {
        var s: OnlineStream = make(); var fed = 0L; var segStart = 0f; var partial = ""
        fun make() = r.createStream().also { it.setOption("language", lang) }
        fun feed(x: FloatArray, on: (Seg) -> Unit) {
            s.acceptWaveform(x, 16000); fed += x.size; while (r.isReady(s)) r.decode(s); partial = Engines.tidy(r.getResult(s).text)
            if (r.isEndpoint(s)) { if (partial.isNotEmpty()) on(Seg(segStart, fed / 16000f, partial)); partial = ""; segStart = fed / 16000f; r.reset(s) }
        }
        fun finish(on: (Seg) -> Unit) { val end = fed / 16000f; s.acceptWaveform(FloatArray(16000), 16000); s.inputFinished(); while (r.isReady(s)) r.decode(s); val t = Engines.tidy(r.getResult(s).text); if (t.isNotEmpty()) on(Seg(segStart, end, t)); s.release() }
    }

    /** Seconds between the newest sound heard and the words on screen. */
    var delay by mutableFloatStateOf(0f); private set

    /**
     * Live microphone, with words appearing while the person speaks for every model.
     * Streaming models are built for this. The others re-read the unfinished sentence again and again, as often as the phone can keep up.
     */
    fun startLive(m: Model, lang: String, translate: Boolean, threads: Int) {
        if (job.running || live) return
        val ch = Channel<FloatArray>(Channel.UNLIMITED); val rec = App.recorder
        clear(); title = ""; job.begin(); Speak.job.model = m.id; live = true
        App.scope.launch(Engines.thread) {
            val r = runCatching { liveLoop(m, lang, translate, threads, ch) }
            val p = withContext(kotlinx.coroutines.Dispatchers.Main) { rec.stop() }; source = p
            r.onSuccess { finish(m, p, it.loadMs, it.firstMs, it.workMs, threads) }.onFailure { job.error = it.message ?: it.toString() }
            partial = ""; live = false; job.running = false
        }
        rec.start(App.scope, { job.error = it; ch.close() }) { ch.trySend(it) }
        closer = { App.scope.launch { rec.stop(); ch.close() } }
    }

    suspend fun liveLoop(m: Model, lang: String, translate: Boolean, threads: Int, ch: Channel<FloatArray>): Stats {
        var first = 0L; var work = 0L; val t0 = System.nanoTime(); fun mark() { if (first == 0L) first = (System.nanoTime() - t0) / 1_000_000 }
        fun got(x: Seg) { if (x.text.isNotBlank()) { mark(); segs += x } }
        s("in").st = St.RUN; val (rec, loadMs) = s("model").time { Engines.stt(m, lang, translate, threads) }; s("model").ms = 0; delay = 0f
        if (rec is OnlineRecognizer) {
            s("vad").st = St.SKIP; val st = Streamer(rec, lang)
            for (c0 in ch) {
                var c = c0; while (c.size < 16000) c += ch.tryReceive().getOrNull() ?: break
                val w = System.nanoTime(); s("model").time { st.feed(c) { got(it) } }; partial = st.partial; if (partial.isNotEmpty()) mark()
                val d = (System.nanoTime() - w) / 1_000_000; work += d; delay = d / 1000f
            }
            s("model").time { st.finish { got(it) } }
        } else {
            rec as OfflineRecognizer; val v = Engines.vad(15f); var rest = FloatArray(0); var open = FloatArray(0); var fed = 0L; var fresh = 0; var pre = FloatArray(0); var cost = 0L
            fun read(x: FloatArray): String { val w = System.nanoTime(); val t = s("model").time { Engines.transcribe(rec, m, x, lang) }; cost = (System.nanoTime() - w) / 1_000_000; work += cost; return t }
            fun drain() { while (!v.empty()) { val g = v.front(); val at = g.start / 16000f; val x = g.samples; v.pop(); /* The open buffer starts 0.4 s before the detector fired, so soft first letters are kept. */ got(Seg(at, at + x.size / 16000f, read((if (open.size >= x.size) open else x) + FloatArray(1600)))); partial = ""; open = FloatArray(0); pre = FloatArray(0); fresh = 0 } }
            s("vad").st = St.RUN
            try {
                for (c0 in ch) {
                    var c = c0; while (true) c += ch.tryReceive().getOrNull() ?: break
                    rest += c; var i = 0
                    while (i + 512 <= rest.size) {
                        val b = rest.copyOfRange(i, i + 512); v.acceptWaveform(b); i += 512; fed += 512
                        if (v.isSpeechDetected()) { if (open.isEmpty()) { open = pre }; open += b; fresh += 512 }
                        pre = (pre + b).let { if (it.size > 6400) it.copyOfRange(it.size - 6400, it.size) else it }
                        drain()
                    }
                    rest = rest.copyOfRange(i, rest.size)
                    // Re-read the open sentence once enough new sound arrived for the phone to keep up.
                    if (open.isNotEmpty() && fresh >= maxOf(6400L, cost * 16 * 3 / 2)) { fresh = 0; val t = read(open + FloatArray(3200)); if (t.isNotBlank()) { partial = t; mark() }; delay = cost / 1000f }
                }
                v.flush(); drain()
            } finally { v.release() }
            s("vad").st = St.DONE
        }
        partial = ""; s("in").apply { st = St.DONE; out = "16000 Hz" }
        return Stats(loadMs = loadMs, firstMs = first, workMs = work)
    }
    private var closer: (() -> Unit)? = null
    fun stopLive() { closer?.invoke(); closer = null }

    fun srt(): String { fun t(x: Float): String { val ms = (x * 1000).toLong(); return "%02d:%02d:%02d,%03d".format(java.util.Locale.US, ms / 3600000, ms / 60000 % 60, ms / 1000 % 60, ms % 1000) }
        return segs.mapIndexed { i, x -> "${i + 1}\n${t(x.start)} --> ${t(x.end)}\n${x.text}\n" }.joinToString("\n") }
}

/** Re-voices an existing recording. Works in ~12 s windows cut at quiet moments, so memory stays low. */
object Revoice {
    val job = JobState(); var file by mutableStateOf<File?>(null); var result by mutableStateOf<Pcm?>(null)
    fun start(name: String, voice: Voice, threads: Int, load: () -> Pcm) {
        if (job.running) return; job.begin(); file = null; result = null; com.ab0x.localmlsound.data.Report.step("voice change")
        App.scope.launch(Engines.thread) { try { val t = System.nanoTime(); val p = run(load(), voice, threads); if (!job.cancel) { result = p; file = Library.saveTest("$name · ${voice.name}", p, "OpenVoice · ${voice.name}"); job.stats = Stats("OpenVoice V2", 0, 0, (System.nanoTime() - t) / 1_000_000, p.seconds, p.rate, Engines.ramMb(), threads) } } catch (e: Throwable) { job.error = e.message ?: e.toString() } finally { job.running = false } }
    }
    fun run(src0: Pcm, voice: Voice, threads: Int): Pcm {
        require(ModelStore.ready(Catalog.openvoice)) { tr("Download the voice changer (OpenVoice) in Models first.", "حمّل مغيّر الصوت (OpenVoice) من النماذج أولًا.") }
        val c = Engines.converter(threads); val src = src0.resample(VoiceConverter.RATE); val to = c.embed(Wav.read(voice.file)); val from = c.embed(src.slice(0, src.rate * 30)); val out = ArrayList<Pcm>(); var i = 0
        while (i < src.samples.size && !job.cancel) { val e = quiet(src, i); out += c.convert(src.slice(i, e), from, to); i = e; job.progress = i / src.samples.size.toFloat() }
        return Pcm.concat(out)
    }
    private fun quiet(p: Pcm, from: Int): Int {
        val a = from + p.rate * 9; val b = from + p.rate * 13; if (b + p.rate * 2 >= p.samples.size) return p.samples.size
        val w = p.rate / 20; var best = a; var low = Float.MAX_VALUE; var i = a
        while (i < b) { var s = 0f; for (k in i until i + w) s += abs(p.samples[k]); if (s < low) { low = s; best = i + w / 2 }; i += w / 2 }
        return best
    }
}
