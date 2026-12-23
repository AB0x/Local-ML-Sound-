package com.ab0x.localmlsound.engine

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.os.Debug
import com.ab0x.localmlsound.App
import com.ab0x.localmlsound.audio.Fft
import com.ab0x.localmlsound.audio.Pcm
import com.ab0x.localmlsound.data.tr
import com.github.csukuangfj.piper.phonemize.piperPhonemizeInitialize
import com.github.csukuangfj.piper.phonemize.piperPhonemizeText
import com.google.mediapipe.tasks.audio.texttospeech.SynthesisOptions
import com.google.mediapipe.tasks.audio.texttospeech.TextToSpeech
import com.google.mediapipe.tasks.audio.texttospeech.TextToSpeechOptions
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.k2fsa.sherpa.onnx.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.nio.FloatBuffer
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sqrt

/** One loaded speaking model, whichever library runs it. */
interface Voicebox {
    val speakers: Int
    /** Where the work happens, for the technical panel. */
    val device: String
    fun say(text: String, c: GenerationConfig, stop: () -> Boolean): Pcm
    fun release()
}
private class SherpaBox(val t: OfflineTts) : Voicebox {
    override val speakers get() = t.numSpeakers()
    override val device get() = "CPU"
    override fun say(text: String, c: GenerationConfig, stop: () -> Boolean): Pcm { val a = t.generateWithConfigAndCallback(text, c) { if (stop()) 0 else 1 }; return Pcm(a.samples, a.sampleRate) }
    override fun release() = t.release()
}
/** Kokoro through Google MediaPipe. The vocoder, its heaviest part, is sent to the GPU; if that fails it runs on the CPU. */
private class GpuBox(private val path: String, val ids: List<String>, val speed: Float) : Voicebox {
    private var gpu = true
    private fun make(d: Delegate) = TextToSpeech.create(TextToSpeechOptions(baseOptions = BaseOptions.builder().setModelAssetPath(path).setDelegate(d).build(), defaultVoiceId = ids[0], speakingRate = speed, cacheDirectory = App.ctx.cacheDir.absolutePath))
    private var t = try { make(Delegate.GPU) } catch (e: Throwable) { gpu = false; make(Delegate.CPU) }
    override val speakers get() = ids.size
    override val device get() = if (gpu) "GPU + CPU" else tr("CPU (no usable GPU)", "CPU (لا يوجد GPU مناسب)")
    private fun once(text: String, c: GenerationConfig): Pcm { val r = t.synthesize(text, SynthesisOptions(ids[c.sid.coerceIn(ids.indices)], null)); return Pcm(r.samples, r.sampleRateHz) }
    override fun say(text: String, c: GenerationConfig, stop: () -> Boolean): Pcm = try { once(text, c) } catch (e: Throwable) { if (!gpu) throw e; gpu = false; t.close(); t = make(Delegate.CPU); once(text, c) }
    override fun release() = t.close()
}
val KOKORO_IDS = "af_alloy af_aoede af_bella af_heart af_jessica af_kore af_nicole af_nova af_river af_sarah af_sky am_adam am_echo am_eric am_fenrir am_liam am_michael am_onyx am_puck am_santa bf_alice bf_emma bf_isabella bf_lily bm_daniel bm_fable bm_george bm_lewis".split(" ")

/** Holds the native models. At most one TTS, one STT and the small helpers are in memory. Use only on [thread]. */
object Engines {
    val thread = Dispatchers.Default.limitedParallelism(1)
    private var tts: Pair<String, Voicebox>? = null
    private var stt: Pair<String, Any>? = null
    private var dia: OfflineDiacritization? = null
    private var conv: VoiceConverter? = null
    private var gtcrn: OfflineSpeechDenoiser? = null
    private var phonReady = false

    private fun File.first(vararg starts: String): String {
        val fs = listFiles().orEmpty().sortedBy { it.name }
        for (s in starts) fs.firstOrNull { it.name.contains(s) && !it.name.endsWith(".txt") }?.let { return it.path }
        error(tr("Model file missing: ${starts[0]}. Delete the model and download it again.", "ملف ناقص في النموذج: ${starts[0]}. احذف النموذج وحمّله مرة أخرى."))
    }
    private fun File.onnx(vararg starts: String): String {
        val fs = listFiles().orEmpty().filter { it.name.endsWith(".onnx") || it.name.endsWith(".ort") }.sortedBy { if ("int8" in it.name) 0 else 1 }
        for (s in starts) fs.firstOrNull { it.name.contains(s) }?.let { return it.path }
        error(tr("Model file missing: ${starts[0]}. Delete the model and download it again.", "ملف ناقص في النموذج: ${starts[0]}. احذف النموذج وحمّله مرة أخرى."))
    }

    private fun freeRam() = android.app.ActivityManager.MemoryInfo().also { App.ctx.getSystemService(android.app.ActivityManager::class.java).getMemoryInfo(it) }.let { it.availMem - it.threshold }
    /** A model takes about four times its file size while it works. When that does not fit next to the others, the idle ones are let go. */
    private fun makeRoom(m: Model, idle: () -> Unit) { if (freeRam() < m.ram * 4 + 2_000_000_000) { idle(); gtcrn?.release(); gtcrn = null } }
    /** Called when Android asks for memory back or the app is left: everything that is not working right now goes. It loads again when needed. */
    fun trim() { App.scope.launch(thread) { if (!Speak.job.running && !Listen.job.running && !Revoice.job.running) { releaseTts(); releaseStt(); dia?.release(); dia = null; conv?.close(); conv = null; gtcrn?.release(); gtcrn = null } } }

    /** Loads the model if needed; returns it and the load time in ms (0 when it was already in memory). */
    fun tts(m: Model, threads: Int, speed: Float): Pair<Voicebox, Long> {
        val key = "${m.id}/$threads" + if (m.engine == Engine.MEDIAPIPE) "/$speed" else ""; tts?.let { if (it.first == key) return it.second to 0L; it.second.release(); tts = null }
        makeRoom(m) { releaseStt() }
        val d = ModelStore.dir(m); val tk = File(d, "tokens.txt").path
        if (m.engine == Engine.MEDIAPIPE) { val t = System.nanoTime(); val o = GpuBox(File(d, "model.litertlm").path, KOKORO_IDS, speed); tts = key to o; return o to (System.nanoTime() - t) / 1_000_000 }
        val c = OfflineTtsModelConfig(numThreads = threads)
        when (m.engine) {
            Engine.PIPER -> c.vits = OfflineTtsVitsModelConfig(model = d.onnx(""), tokens = tk)
            Engine.KOKORO -> c.kokoro = OfflineTtsKokoroModelConfig(model = d.onnx("model"), voices = d.first("voices"), tokens = tk)
            Engine.KITTEN -> c.kitten = OfflineTtsKittenModelConfig(model = d.onnx("model"), voices = d.first("voices"), tokens = tk)
            Engine.SUPERTONIC -> c.supertonic = OfflineTtsSupertonicModelConfig(durationPredictor = d.onnx("duration"), textEncoder = d.onnx("text_enc"), vectorEstimator = d.onnx("vector"), vocoder = d.onnx("vocoder"), ttsJson = d.first("tts.json"), unicodeIndexer = d.first("unicode"), voiceStyle = d.first("voice"))
            Engine.POCKET -> c.pocket = OfflineTtsPocketModelConfig(lmFlow = d.onnx("lm_flow"), lmMain = d.onnx("lm_main"), encoder = d.onnx("encoder"), decoder = d.onnx("decoder"), textConditioner = d.onnx("text_cond"), vocabJson = d.first("vocab"), tokenScoresJson = d.first("token_scores"))
            Engine.ZIPVOICE -> c.zipvoice = OfflineTtsZipVoiceModelConfig(tokens = tk, encoder = d.onnx("encoder"), decoder = d.onnx("decoder"), vocoder = d.onnx("vocos"), lexicon = File(d, "lexicon.txt").path + "," + File(d, "lexicon-en-us.txt").path)
            else -> error("Not a speech model")
        }
        val t = System.nanoTime(); val o = SherpaBox(OfflineTts(config = OfflineTtsConfig(model = c))); tts = key to o
        return o to (System.nanoTime() - t) / 1_000_000
    }

    fun stt(m: Model, lang: String, translate: Boolean, threads: Int): Pair<Any, Long> {
        val key = "${m.id}/$threads" + if (m.engine == Engine.WHISPER) "/$translate" else ""
        stt?.let { if (it.first == key) return it.second to 0L }; releaseStt()
        makeRoom(m) { releaseTts(); conv?.close(); conv = null; dia?.release(); dia = null }
        val d = ModelStore.dir(m); val tk = d.listFiles().orEmpty().firstOrNull { it.name.endsWith("tokens.txt") }?.path.orEmpty(); val t = System.nanoTime()
        val o: Any = if (m.engine == Engine.STREAM) OnlineRecognizer(config = OnlineRecognizerConfig(
            modelConfig = OnlineModelConfig(transducer = OnlineTransducerModelConfig(d.onnx("encoder"), d.onnx("decoder"), d.onnx("joiner")), tokens = tk, numThreads = threads),
            enableEndpoint = true, endpointConfig = EndpointConfig(rule2 = EndpointRule(true, 1.0f, 0f))))
        else {
            val c = OfflineModelConfig(tokens = tk, numThreads = threads)
            when (m.engine) {
                Engine.WHISPER -> c.whisper = OfflineWhisperModelConfig(d.onnx("encoder"), d.onnx("decoder"), language = "", task = if (translate) "translate" else "transcribe", tailPaddings = -1)
                Engine.MOONSHINE -> c.moonshine = OfflineMoonshineModelConfig(encoder = d.onnx("encoder"), mergedDecoder = d.onnx("decoder"))
                Engine.NEMO -> { c.transducer = OfflineTransducerModelConfig(d.onnx("encoder"), d.onnx("decoder"), d.onnx("joiner")); c.modelType = "nemo_transducer" }
                else -> error("Not a listening model")
            }
            OfflineRecognizer(config = OfflineRecognizerConfig(modelConfig = c))
        }
        stt = key to o; return o to (System.nanoTime() - t) / 1_000_000
    }

    fun transcribe(rec: OfflineRecognizer, m: Model, samples: FloatArray, lang: String): String {
        val s = rec.createStream()
        try {
            when (m.engine) {
                Engine.WHISPER -> if (lang == "auto") s.setOption("language_candidates", "ar,en") else s.setOption("language", lang)
                else -> {}
            }
            s.acceptWaveform(samples, 16000); rec.decode(s); return tidy(rec.getResult(s).text)
        } finally { s.release() }
    }

    /** Some models leave word-piece marks or a few random vowel signs in their Arabic. */
    fun tidy(t: String) = TextTools.strip(t.replace('\u2581', ' ')).replace(Regex("\\s+"), " ").trim()

    fun vad(maxSpeech: Float) = Vad(App.ctx.assets, VadModelConfig(sileroVadModelConfig = SileroVadModelConfig(model = "silero_vad.onnx", threshold = 0.45f, minSilenceDuration = 0.35f, minSpeechDuration = 0.2f, maxSpeechDuration = maxSpeech), numThreads = 1))

    /** Letters → sound symbols (IPA) with espeak-ng, one array per sentence. */
    fun phonemes(text: String, voice: String): Array<IntArray> {
        if (!phonReady) { piperPhonemizeInitialize(App.ctx); phonReady = true }
        val r = piperPhonemizeText(text, voice) ?: error("Phonemizer failed"); try { return Array(r.numSentences) { r.getPhonemes(it) } } finally { r.close() }
    }
    fun ipa(p: Array<IntArray>) = p.joinToString(" ") { a -> a.joinToString("") { String(Character.toChars(it)) } }

    fun tashkeel(text: String): String {
        val d = ModelStore.dir(Catalog.catt)
        val o = dia ?: OfflineDiacritization(config = OfflineDiacritizationConfig(OfflineDiacritizationModelConfig(d.onnx("encoder"), d.onnx("decoder"), numThreads = 2))).also { dia = it }
        // The model returns only Arabic words, so digits, Latin words and punctuation are put back around its output.
        return Regex("[\\u0621-\\u064A\\u0640][\\u0621-\\u0652\\u0640\\s]*").replace(text) { m -> val core = m.value.trimEnd(); (if (core.length < 2) core else o.addDiacritics(core).trim().ifEmpty { core }) + m.value.substring(core.length) }
    }

    fun converter(threads: Int) = conv ?: run { makeRoom(Catalog.openvoice) { releaseStt() }; VoiceConverter(ModelStore.dir(Catalog.openvoice), threads).also { conv = it } }

    fun denoise(p: Pcm): Pcm {
        val o = gtcrn ?: OfflineSpeechDenoiser(App.ctx.assets, OfflineSpeechDenoiserConfig(OfflineSpeechDenoiserModelConfig(gtcrn = OfflineSpeechDenoiserGtcrnModelConfig("gtcrn.onnx"), numThreads = 2))).also { gtcrn = it }
        val r = o.run(p.samples, p.rate); o.release(); gtcrn = null; return Pcm(r.samples, r.sampleRate)
    }

    fun releaseTts() { tts?.second?.release(); tts = null }
    fun releaseStt() { when (val o = stt?.second) { is OfflineRecognizer -> o.release(); is OnlineRecognizer -> o.release() }; stt = null }
    fun release(id: String) = App.scope.let { s -> kotlinx.coroutines.runBlocking(thread) { if (tts?.first?.startsWith("$id/") == true) releaseTts(); if (stt?.first?.startsWith("$id/") == true) releaseStt(); if (id == Catalog.catt.id) { dia?.release(); dia = null }; if (id == Catalog.openvoice.id) { conv?.close(); conv = null } } }

    /** Memory used by the whole app right now, in MB. */
    fun ramMb() = (Debug.getPss() / 1024).toInt()
}

/**
 * OpenVoice V2 tone-colour converter: keeps the words and timing of a recording and swaps the voice.
 * It never looks at the language, which is what makes Arabic cloning possible on a phone.
 */
class VoiceConverter(dir: File, threads: Int) {
    private val env = OrtEnvironment.getEnvironment()
    private val opt = OrtSession.SessionOptions().apply { setIntraOpNumThreads(threads); setCPUArenaAllocator(false); setMemoryPatternOptimization(false) } // give memory back after every sentence
    private val ref = env.createSession(File(dir, "ref_encoder.onnx").path, opt)
    private val conv = env.createSession(File(dir, "converter.onnx").path, opt)
    private val win = FloatArray(N) { (0.5 - 0.5 * cos(2 * PI * it / N)).toFloat() }
    private val fft = Fft(N)

    /** Linear spectrogram, frames × 513, identical to OpenVoice's own preprocessing. */
    private fun spec(w: FloatArray): Array<FloatArray> {
        val pad = (N - HOP) / 2; val x = FloatArray(w.size + 2 * pad) { i -> val j = i - pad; w[if (j < 0) -j else if (j >= w.size) 2 * w.size - 2 - j else j] }
        val re = FloatArray(N); val im = FloatArray(N)
        return Array(1 + (x.size - N) / HOP) { f -> for (i in 0 until N) { re[i] = x[f * HOP + i] * win[i]; im[i] = 0f }; fft.run(re, im); FloatArray(BINS) { k -> sqrt(re[k] * re[k] + im[k] * im[k] + 1e-6f) } }
    }
    private fun padded(w: FloatArray) = if (w.size < N) w + FloatArray(N - w.size) else w

    /** 256 numbers that describe how a voice sounds. */
    fun embed(p: Pcm): FloatArray {
        val s = spec(padded(p.resample(RATE).samples)); val b = FloatBuffer.allocate(s.size * BINS); s.forEach { b.put(it) }; b.rewind()
        OnnxTensor.createTensor(env, b, longArrayOf(1, s.size.toLong(), BINS.toLong())).use { t -> ref.run(mapOf("spec" to t)).use { r -> val o = (r[0] as OnnxTensor).floatBuffer; return FloatArray(256) { o.get(it) } } }
    }

    fun convert(p: Pcm, from: FloatArray, to: FloatArray): Pcm {
        val w = padded(p.resample(RATE).samples); val s = spec(w); val t = s.size
        val a = FloatBuffer.allocate(BINS * t); for (k in 0 until BINS) for (f in 0 until t) a.put(s[f][k]); a.rewind()
        val rnd = Random(0); val z = FloatBuffer.allocate(192 * t); repeat(192 * t) { z.put(rnd.nextGaussian().toFloat()) }; z.rewind()
        val sh = longArrayOf(1, 256, 1); val ins = mapOf("spec" to OnnxTensor.createTensor(env, a, longArrayOf(1, BINS.toLong(), t.toLong())), "noise" to OnnxTensor.createTensor(env, z, longArrayOf(1, 192, t.toLong())), "src_se" to OnnxTensor.createTensor(env, FloatBuffer.wrap(from), sh), "tgt_se" to OnnxTensor.createTensor(env, FloatBuffer.wrap(to), sh))
        try { conv.run(ins).use { r -> val o = (r[0] as OnnxTensor).floatBuffer; return Pcm(FloatArray(o.remaining()) { o.get(it) }, RATE) } } finally { ins.values.forEach { it.close() } }
    }
    fun close() { ref.close(); conv.close() }
    companion object { const val RATE = 22050; private const val N = 1024; private const val HOP = 256; private const val BINS = 513 }
}
