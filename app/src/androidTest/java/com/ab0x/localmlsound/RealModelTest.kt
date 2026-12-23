package com.ab0x.localmlsound
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ab0x.localmlsound.audio.*
import com.ab0x.localmlsound.data.*
import com.ab0x.localmlsound.engine.*
import com.ab0x.localmlsound.ui.wer
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/** Downloads real models through the app's own downloader and runs the real chain on the device. */
@RunWith(AndroidJUnit4::class) @FixMethodOrder(MethodSorters.NAME_ASCENDING)
class RealModelTest {
    private fun log(s: String) = android.util.Log.i("LMSTEST", s)
    private fun get(id: String): Model { val m = Catalog.find(id)!!; if (!ModelStore.ready(m)) { App.ctx.mainExecutor.execute { ModelStore.start(m) }; val t = System.currentTimeMillis()
        while (!ModelStore.ready(m)) { (ModelStore.state[id] as? DlState.Failed)?.let { fail("$id: ${it.why}") }; if (System.currentTimeMillis() - t > 900_000) fail("$id timed out: ${ModelStore.state[id]}"); Thread.sleep(300) }; log("READY $id ${ModelStore.installedBytes(m)} in ${System.currentTimeMillis() - t} ms") }; return m }
    private fun say(m: Model, t: String, v: Voice? = null, marks: Boolean = true) = runBlocking { withContext(Engines.thread) { Speak.job.begin(); Speak.stages.forEach { it.reset() }; Speak.run(t, m, 0, 1f, 6, 2, v, marks, false)!!.also { log("TTS ${m.id} ${v?.name ?: "-"} ${it.seconds}s ${Speak.job.stats} [" + Speak.stages.joinToString { s -> "${s.id}:${s.st}:${s.ms}" } + "]"); Speak.job.running = false } } }
    private fun hear(p: Pcm, m: Model, l: String) = runBlocking { withContext(Engines.thread) { Listen.clear(); Listen.job.begin(); Listen.run(m, l, false, 2) { p }.also { log("STT ${m.id} $l rtf=${Listen.job.stats?.rtf} segs=${Listen.segs.size} \"$it\""); Listen.job.running = false } } }
    private fun check(ref: String, hyp: String, max: Float) { fun n(s: String) = TextTools.strip(s).replace(Regex("[إأآ]"), "ا").replace('ة', 'ه').replace('ى', 'ي')
        val w = wer(n(ref), n(hyp)).third; log("WER $w"); assertTrue("WER $w: $hyp", w <= max) }
    private val ar = "تتحول الموجات الصوتية إلى أرقام، ثم يتعلم النموذج العلاقة بين الحروف والأصوات. أحب شرب القهوة في الصباح."
    private val en = "Sound waves become numbers, and the model learns how letters relate to sounds. I like to drink coffee in the morning."
    companion object { var arabic: Pcm? = null; var english: Pcm? = null }

    @Test fun a_arabicSpeechToText() { val t = get("supertonic3"); val s = get("moonshine-ar"); arabic = say(t, ar); check(ar, hear(arabic!!, s, "ar"), 25f); assertEquals(St.SKIP, Speak.stages.first { it.id == "tashkeel" }.st) }
    @Test fun b_englishSpeechToText() { english = say(get("supertonic3"), en); check(en, hear(english!!, get("whisper-base"), "auto"), 20f) }
    @Test fun c_piperWithTashkeel() { get("catt"); val p = say(get("piper-ar-kareem"), ar); assertTrue(Speak.stages.first { it.id == "tashkeel" }.out.contains('\u064E')); assertTrue(Speak.stages.first { it.id == "tashkeel" }.out.contains('،')); assertTrue(p.seconds > 4) }
    @Test fun d_streaming() { val m = get("kroko-en"); check(en, hear(english ?: say(get("supertonic3"), en), m, "en"), 35f) }
    /** Feeds speech in real time, like a microphone, and checks that words appear before the speech is over. */
    @Test fun d_liveTranscription() { for ((id, l) in listOf("moonshine-ar" to "ar", "kroko-en" to "en")) { val m = get(id); val src = (if (l == "ar") arabic ?: say(get("supertonic3"), ar) else english ?: say(get("supertonic3"), en)).resample(16000)
        runBlocking { withContext(Engines.thread) { Engines.stt(m, l, false, 2) } } // loading time is measured elsewhere
        val ch = kotlinx.coroutines.channels.Channel<FloatArray>(kotlinx.coroutines.channels.Channel.UNLIMITED); val seen = java.util.Collections.synchronizedList(ArrayList<Pair<Long, String>>()); val t0 = System.currentTimeMillis(); Listen.clear(); Listen.job.begin()
        val feed = kotlin.concurrent.thread { var i = 0; while (i < src.samples.size) { val e = minOf(i + 1600, src.samples.size); ch.trySend(src.samples.copyOfRange(i, e)); i = e; val due = t0 + i / 16; Thread.sleep((due - System.currentTimeMillis()).coerceAtLeast(0)); val p = Listen.partial; if (p.isNotEmpty() && p != seen.lastOrNull()?.second) seen += (System.currentTimeMillis() - t0) to p }; ch.close() }
        val st = runBlocking { withContext(Engines.thread) { Listen.liveLoop(m, l, false, 2, ch) } }; feed.join(); Listen.job.running = false
        log("LIVE $id audio=${src.seconds}s firstWords=${seen.firstOrNull()?.first}ms updates=${seen.size} work=${st.workMs}ms first=\"${seen.firstOrNull()?.second}\" final=\"${Listen.text}\""); assertTrue("no live words", seen.size >= 3); assertTrue("late", seen.first().first < 4000); check(if (l == "ar") ar else en, Listen.text, 40f) } }
    @Test fun e_arabicCloning() { val tone = get("openvoice"); assertNotNull(tone)
        val ref = say(get("piper-en-lessac"), en); val v = Library.addVoice("Test voice", ref, en); val base = say(get("piper-ar-kareem"), ar); val out = say(get("piper-ar-kareem"), ar, v)
        runBlocking { withContext(Engines.thread) { val c = Engines.converter(2); fun cos(a: FloatArray, b: FloatArray): Double { var x = 0.0; var y = 0.0; var z = 0.0; for (i in a.indices) { x += a[i] * b[i]; y += a[i] * a[i]; z += b[i] * b[i] }; return x / Math.sqrt(y * z) }; val r = c.embed(ref); val s0 = cos(c.embed(base), r); val s1 = cos(c.embed(out), r); log("CLONE similarity before $s0 after $s1"); assertTrue(s1 > s0 + .1) } }
        check(ar, hear(out, get("moonshine-ar"), "ar"), 40f); val rv = runBlocking { withContext(Engines.thread) { Revoice.run(base, v, 2) } }; assertEquals(base.seconds, rv.seconds, .5f) }
    @Test fun e_kokoroMediaPipe() { val p = say(get("kokoro-gpu"), en); log("DEVICE ${Speak.job.stats?.device}"); check(en, hear(p, get("whisper-base"), "en"), 20f) }
    @Test fun f_denoiseAndM4a() { val p = say(get("piper-en-lessac"), en); val r = java.util.Random(1); val noisy = Pcm(FloatArray(p.samples.size) { p.samples[it] + (r.nextGaussian() * .02).toFloat() }, p.rate); val q = runBlocking { withContext(Engines.thread) { Engines.denoise(noisy) } }; log("DENOISE clean dB ${noisy.cleanlinessDb()} -> ${q.cleanlinessDb()}"); assertTrue(q.cleanlinessDb() > noisy.cleanlinessDb() + 6)
        Library.saveAudio("Coffee in the morning", p, "Piper"); val i = Library.items.first { it.name.startsWith("Coffee") }; val f = Library.m4a(App.ctx, i); val back = Decoder.decode(f); log("M4A ${f.length()} vs ${i.file.length()}"); assertEquals(p.seconds, back.seconds, .3f); assertTrue(f.length() < i.file.length() / 3) }
    @Test fun g_uiJobs() { runBlocking { withContext(kotlinx.coroutines.Dispatchers.Main) { Speak.start(ar, Catalog.find("supertonic3")!!, 0, 1f, 4, 2, null, false, true) }; while (Speak.job.running) Thread.sleep(100) }; assertNull(Speak.job.error); assertNotNull(Speak.file); Prefs.ttsModel = "supertonic3"; Prefs.sttModel = "whisper-base"; Prefs.draft = ar; Library.saveText("ملاحظات الصباح", ar) }
}
