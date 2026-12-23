package com.ab0x.localmlsound.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.LinkedBlockingQueue
import kotlin.math.min

object Decoder {
    /** Decodes any audio (or the audio track of a video) Android can play, to mono. */
    fun decode(ctx: Context, uri: Uri, maxSeconds: Int = 3600, onProgress: (Float) -> Unit = {}): Pcm {
        val ex = MediaExtractor(); ex.setDataSource(ctx, uri, null)
        return decode(ex, maxSeconds, onProgress)
    }
    fun decode(f: File): Pcm = if (f.extension.lowercase() == "wav") runCatching { Wav.read(f) }.getOrElse { viaExtractor(f) } else viaExtractor(f)
    private fun viaExtractor(f: File): Pcm { val ex = MediaExtractor(); ex.setDataSource(f.path); return decode(ex, 3600) {} }

    private fun decode(ex: MediaExtractor, maxSeconds: Int, onProgress: (Float) -> Unit): Pcm {
        var codec: MediaCodec? = null
        try {
            val t = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: error("No audio track in this file")
            ex.selectTrack(t); val fmt = ex.getTrackFormat(t); val dur = if (fmt.containsKey(MediaFormat.KEY_DURATION)) fmt.getLong(MediaFormat.KEY_DURATION) else 0L
            var rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE); var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT); var enc = AudioFormat.ENCODING_PCM_16BIT
            codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!).apply { configure(fmt, null, null, 0); start() }
            val info = MediaCodec.BufferInfo(); val chunks = ArrayList<FloatArray>(); var total = 0L; var inDone = false; var outDone = false
            while (!outDone) {
                if (!inDone) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val n = ex.readSampleData(codec.getInputBuffer(i)!!, 0)
                        if (n < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                        else { codec.queueInputBuffer(i, 0, n, ex.sampleTime, 0); if (dur > 0) onProgress((ex.sampleTime / dur.toFloat()).coerceIn(0f, 1f)); ex.advance() }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 10_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = codec.outputFormat; rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) enc = f.getInteger(MediaFormat.KEY_PCM_ENCODING)
                } else if (o >= 0) {
                    val b = codec.getOutputBuffer(o)!!.order(ByteOrder.LITTLE_ENDIAN); b.position(info.offset); b.limit(info.offset + info.size)
                    val fl = enc == AudioFormat.ENCODING_PCM_FLOAT; val n = info.size / (if (fl) 4 else 2) / ch
                    if (n > 0) { chunks += FloatArray(n) { var s = 0f; repeat(ch) { s += if (fl) b.float else b.short / 32768f }; s / ch }; total += n }
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0 || total > maxSeconds.toLong() * rate) outDone = true
                }
            }
            val out = FloatArray(total.toInt()); var p = 0; for (c in chunks) { System.arraycopy(c, 0, out, p, c.size); p += c.size }
            require(out.isNotEmpty()) { "The file has no audio" }
            return Pcm(out, rate)
        } finally { runCatching { codec?.stop() }; codec?.release(); ex.release() }
    }
}

object M4a {
    /** AAC in an .m4a file: about ten times smaller than WAV. */
    fun write(f: File, src: Pcm, bitrate: Int = 96_000) {
        val p = if (src.rate in intArrayOf(16000, 22050, 24000, 32000, 44100, 48000)) src else src.resample(44100)
        val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, p.rate, 1).apply { setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC); setInteger(MediaFormat.KEY_BIT_RATE, min(bitrate, p.rate * 4)); setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384) }
        val c = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC); c.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); c.start()
        val mux = MediaMuxer(f.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4); var track = -1; val info = MediaCodec.BufferInfo(); var pos = 0; var inDone = false
        try {
            while (true) {
                if (!inDone) {
                    val i = c.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val b = c.getInputBuffer(i)!!.order(ByteOrder.LITTLE_ENDIAN); b.clear(); val n = min(b.remaining() / 2, p.samples.size - pos)
                        for (k in 0 until n) b.putShort((p.samples[pos + k].coerceIn(-1f, 1f) * 32767).toInt().toShort())
                        val ts = pos * 1_000_000L / p.rate; pos += n; inDone = pos >= p.samples.size
                        c.queueInputBuffer(i, 0, n * 2, ts, if (inDone) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                    }
                }
                val o = c.dequeueOutputBuffer(info, 10_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { track = mux.addTrack(c.outputFormat); mux.start() }
                else if (o >= 0) {
                    if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) mux.writeSampleData(track, c.getOutputBuffer(o)!!, info)
                    c.releaseOutputBuffer(o, false); if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        } finally { c.stop(); c.release(); runCatching { mux.stop() }; mux.release() }
    }
}

/** 16 kHz mono microphone. onChunk gets 100 ms blocks on a background thread. */
class Recorder {
    var level by mutableFloatStateOf(0f); private set
    var seconds by mutableFloatStateOf(0f); private set
    var running by mutableStateOf(false); private set
    private var job: Job? = null
    private val lock = Any()
    private val chunks = ArrayList<FloatArray>()
    /** Tests put a 16 kHz recording here to stand in for the microphone. */
    var fake: Pcm? = null

    @SuppressLint("MissingPermission")
    fun start(scope: CoroutineScope, onError: (String) -> Unit = {}, onChunk: (FloatArray) -> Unit = {}) {
        if (running) return
        synchronized(lock) { chunks.clear() }; seconds = 0f; running = true
        job = scope.launch(Dispatchers.IO) {
            val size = maxOf(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), RATE)
            var rec: AudioRecord? = null
            try {
                fake?.let { src -> var i = 0; while (isActive && running) { val f = FloatArray(RATE / 10) { k -> src.samples.getOrElse(i + k) { 0f } }; i += f.size; kotlinx.coroutines.delay(100); synchronized(lock) { chunks += f }; level = f.maxOf { x -> kotlin.math.abs(x) }; seconds = i / RATE.toFloat(); onChunk(f) }; return@launch }
                rec = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size)
                check(rec.state == AudioRecord.STATE_INITIALIZED) { "The microphone is not available" }
                rec.startRecording(); val b = ShortArray(RATE / 10); var n = 0L
                while (isActive && running) {
                    val r = rec.read(b, 0, b.size); if (r <= 0) continue
                    val f = FloatArray(r) { b[it] / 32768f }; var m = 0f; for (x in f) m = maxOf(m, kotlin.math.abs(x))
                    synchronized(lock) { chunks += f }; n += r; level = m; seconds = n / RATE.toFloat(); onChunk(f)
                }
            } catch (e: Exception) { onError(e.message ?: "Microphone error") } finally { runCatching { rec?.stop() }; rec?.release(); running = false; level = 0f }
        }
    }
    suspend fun stop(): Pcm { running = false; job?.join(); return snapshot() }
    fun snapshot(): Pcm = synchronized(lock) { Pcm.concat(chunks.map { Pcm(it, RATE) }.ifEmpty { listOf(Pcm(FloatArray(0), RATE)) }) }
    companion object { const val RATE = 16000 }
}

/** At least a quarter second, in whole 4-byte samples: Android refuses any other size (22,050 is not divisible by 4). */
fun bufferBytes(rate: Int, min: Int) = (maxOf(min, rate) + 3) / 4 * 4

/** One player for the whole app: plays files with seeking, or a live queue while speech is still being generated. */
class Player(private val scope: CoroutineScope) {
    var key by mutableStateOf<String?>(null); private set
    var playing by mutableStateOf(false); private set
    var position by mutableFloatStateOf(0f); private set
    private var job: Job? = null
    private var track: AudioTrack? = null
    private var queue: LinkedBlockingQueue<FloatArray>? = null

    private fun newTrack(rate: Int) = AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
        .setBufferSizeInBytes(bufferBytes(rate, AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT))).setTransferMode(AudioTrack.MODE_STREAM).build()

    var problem by mutableStateOf<String?>(null); private set
    private fun open(rate: Int): AudioTrack? = try { newTrack(rate).also { track = it; it.play(); problem = null } } catch (e: Exception) { com.ab0x.localmlsound.data.Report.note("player $rate Hz", e); problem = e.message ?: "Audio output error"; playing = false; queue = null; null }

    fun play(k: String, p: Pcm, from: Float = 0f, to: Float = 1f) {
        stop(); if (p.samples.isEmpty()) return
        key = k; playing = true; position = from
        val a = (from * p.samples.size).toInt().coerceIn(0, p.samples.size); val e = (to * p.samples.size).toInt().coerceIn(a, p.samples.size)
        job = scope.launch(Dispatchers.IO) {
            val t = open(p.rate) ?: return@launch; var i = a
            try {
                while (isActive && i < e) {
                    val n = t.write(p.samples, i, min(p.rate / 20, e - i), AudioTrack.WRITE_BLOCKING); if (n <= 0) break
                    i += n; position = (a + t.playbackHeadPosition) / p.samples.size.toFloat()
                }
                t.stop(); var idle = 0; var last = -1
                while (isActive && t.playbackHeadPosition < e - a && idle < 20) { val h = t.playbackHeadPosition; idle = if (h == last) idle + 1 else 0; last = h; position = (a + h) / p.samples.size.toFloat(); delay(30) }
                if (isActive) position = to
            } finally { finish(t) }
        }
    }

    /** Starts a live stream; feed it with push() and close it with endLive(). */
    fun startLive(k: String, rate: Int) {
        stop(); val q = LinkedBlockingQueue<FloatArray>(); queue = q; key = k; playing = true; position = 0f
        job = scope.launch(Dispatchers.IO) {
            val t = open(rate) ?: return@launch
            try {
                while (isActive) { val c = q.poll(100, java.util.concurrent.TimeUnit.MILLISECONDS) ?: continue; if (c.isEmpty()) break
                    var i = 0; while (isActive && i < c.size) { val n = t.write(c, i, min(rate / 20, c.size - i), AudioTrack.WRITE_BLOCKING); if (n <= 0) break; i += n } }
                t.stop(); delay(400)
            } finally { finish(t) }
        }
    }
    fun push(s: FloatArray) { if (s.isNotEmpty()) queue?.offer(s) }
    fun endLive() { queue?.offer(FloatArray(0)) }

    private fun finish(t: AudioTrack) { runCatching { t.release() }; if (track === t) { track = null; playing = false } }
    fun stop() { queue = null; val t = track; track = null; job?.cancel(); job = null; runCatching { t?.pause(); t?.flush() }; playing = false }
    fun isPlaying(k: String) = playing && key == k
}
