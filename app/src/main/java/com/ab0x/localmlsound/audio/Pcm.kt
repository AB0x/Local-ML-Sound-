package com.ab0x.localmlsound.audio

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Mono audio held as floats in [-1, 1]. Every edit returns a new clip, so undo is just keeping the old one. */
class Pcm(val samples: FloatArray, val rate: Int) {
    val seconds: Float get() = if (rate == 0) 0f else samples.size / rate.toFloat()

    fun slice(from: Int, to: Int) = Pcm(samples.copyOfRange(from.coerceIn(0, samples.size), to.coerceIn(from.coerceIn(0, samples.size), samples.size)), rate)

    /** Removes [from, to) and cross-fades 8 ms over the join so the cut does not click. */
    fun cut(from: Int, to: Int): Pcm {
        val a = samples.copyOfRange(0, from.coerceIn(0, samples.size))
        val b = samples.copyOfRange(to.coerceIn(0, samples.size), samples.size)
        return Pcm(join(a, b, rate * 8 / 1000), rate)
    }

    fun mute(from: Int, to: Int) = map(from, to) { _, _ -> 0f }

    /** Volume change in dB; peaks above full scale are softly limited instead of clipped. */
    fun gain(db: Float, from: Int = 0, to: Int = samples.size): Pcm {
        val g = 10f.pow(db / 20f)
        return map(from, to) { x, _ -> soft(x * g) }
    }

    fun fadeIn(from: Int, to: Int) = map(from, to) { x, p -> x * p }
    fun fadeOut(from: Int, to: Int) = map(from, to) { x, p -> x * (1 - p) }

    fun normalize(targetDb: Float = -1f): Pcm {
        val p = peak(); if (p < 1e-5f) return this
        val g = 10f.pow(targetDb / 20f) / p
        return Pcm(FloatArray(samples.size) { samples[it] * g }, rate)
    }

    fun reverse() = Pcm(samples.reversedArray(), rate)

    fun append(o: Pcm, gapMs: Int = 0): Pcm {
        val b = o.resample(rate).samples
        return Pcm(join(samples + FloatArray(rate * gapMs / 1000), b, if (gapMs == 0) rate * 8 / 1000 else 0), rate)
    }

    fun insert(at: Int, o: Pcm): Pcm {
        val i = at.coerceIn(0, samples.size)
        return Pcm(samples.copyOfRange(0, i) + o.resample(rate).samples + samples.copyOfRange(i, samples.size), rate)
    }

    private inline fun map(from: Int, to: Int, f: (Float, Float) -> Float): Pcm {
        val a = from.coerceIn(0, samples.size); val b = to.coerceIn(a, samples.size)
        val out = samples.copyOf(); val n = max(1, b - a - 1)
        for (i in a until b) out[i] = f(out[i], (i - a) / n.toFloat())
        return Pcm(out, rate)
    }

    fun peak(): Float { var p = 0f; for (x in samples) p = max(p, abs(x)); return p }
    fun rms(): Float { var s = 0.0; for (x in samples) s += x * x; return if (samples.isEmpty()) 0f else sqrt(s / samples.size).toFloat() }
    fun clippedShare(): Float = if (samples.isEmpty()) 0f else samples.count { abs(it) >= 0.985f } / samples.size.toFloat()

    /** Difference between the loud and the quiet 50 ms frames: a simple estimate of how clean a recording is. */
    fun cleanlinessDb(): Float {
        val n = rate / 20; if (samples.size < n * 10) return 0f
        val e = (0 until samples.size / n).map { f -> var s = 0.0; for (i in f * n until (f + 1) * n) s += samples[i] * samples[i]; sqrt(s / n).toFloat() }.sorted()
        return db(e[(e.size * .85f).toInt()]) - db(e[(e.size * .1f).toInt()])
    }

    /** Windowed-sinc resampling. Low-pass filters first when going down, so high tones do not fold back. */
    fun resample(to: Int): Pcm {
        if (to == rate || samples.isEmpty()) return if (to == rate) this else Pcm(samples, to)
        val ratio = to.toDouble() / rate; val cutoff = min(1.0, ratio) * 0.97; val zeros = 12
        val half = zeros / cutoff; val n = (samples.size * ratio).toInt(); val out = FloatArray(n)
        val res = 512; val table = FloatArray((half * res).toInt() + 2) { i ->
            val x = i / res.toDouble()
            if (x >= half) 0f else { val s = if (x == 0.0) 1.0 else sin(PI * x * cutoff) / (PI * x * cutoff); (s * cutoff * (0.5 + 0.5 * cos(PI * x / half))).toFloat() }
        }
        for (i in 0 until n) {
            val c = i / ratio; val lo = max(0, ceil(c - half).toInt()); val hi = min(samples.size - 1, (c + half).toInt()); var s = 0f
            for (j in lo..hi) { val d = abs(c - j) * res; val k = d.toInt(); if (k + 1 < table.size) { val f = (d - k).toFloat(); s += samples[j] * (table[k] * (1 - f) + table[k + 1] * f) } }
            out[i] = s
        }
        return Pcm(out, to)
    }

    /** Speed change that keeps the pitch (WSOLA: overlap-add with a small search for the best-matching join). */
    fun tempo(speed: Float): Pcm {
        if (abs(speed - 1f) < 0.01f || samples.size < rate / 10) return this
        val win = rate * 30 / 1000 / 2 * 2; val hop = win / 2; val search = rate * 8 / 1000
        val out = FloatArray((samples.size / speed).toInt() + win * 2); val w = FloatArray(win) { (0.5 - 0.5 * cos(2 * PI * it / win)).toFloat() }
        var o = 0; var prev = 0; var t = 0.0
        for (i in 0 until win) out[i] = if (i < hop) samples.getOrElse(i) { 0f } else samples.getOrElse(i) { 0f } * w[i]
        while (true) {
            o += hop; t += hop * speed.toDouble(); val base = t.toInt()
            if (base + win + search >= samples.size) break
            val natural = prev + hop; var best = 0; var bestScore = -1e30f
            var k = -min(search, base)
            while (k <= search) {
                var s = 0f; var e = 1e-6f; var i = 0
                while (i < hop) { val a = samples[base + k + i]; if (natural + i < samples.size) s += a * samples[natural + i]; e += a * a; i += 4 }
                val sc = s / sqrt(e); if (sc > bestScore) { bestScore = sc; best = k }
                k += 2
            }
            prev = base + best
            for (i in 0 until win) out[o + i] += samples[prev + i] * w[i]
        }
        return Pcm(out.copyOf(min(out.size, o + hop)), rate)
    }

    /** Shortens pauses longer than keepMs. */
    fun trimSilence(keepMs: Int = 250, thresholdDb: Float = -42f): Pcm {
        val f = rate / 100; val keep = keepMs / 10; val thr = 10f.pow(thresholdDb / 20f) * max(peak(), 1e-4f)
        val out = FloatArray(samples.size); var n = 0; var quiet = 0; var i = 0
        while (i < samples.size) {
            val e = min(i + f, samples.size); var m = 0f; for (j in i until e) m = max(m, abs(samples[j]))
            quiet = if (m < thr) quiet + 1 else 0
            if (quiet <= keep) { System.arraycopy(samples, i, out, n, e - i); n += e - i }
            i = e
        }
        return Pcm(out.copyOf(n), rate)
    }

    /** Peak per bucket, for drawing. */
    fun envelope(buckets: Int): FloatArray {
        if (samples.isEmpty()) return FloatArray(buckets)
        return FloatArray(buckets) { b ->
            val a = (b.toLong() * samples.size / buckets).toInt(); val e = max(a + 1, ((b + 1L) * samples.size / buckets).toInt()).coerceAtMost(samples.size)
            val step = max(1, (e - a) / 200); var m = 0f; var i = a
            while (i < e) { m = max(m, abs(samples[i])); i += step }; m
        }
    }

    companion object {
        fun db(x: Float) = 20f * log10(max(x, 1e-6f))
        private fun soft(x: Float): Float { val a = abs(x); if (a <= 0.9f) return x; val y = 0.9f + 0.1f * (1f - 1f / (1f + (a - 0.9f) * 10f)); return if (x < 0) -y else y }
        fun join(a: FloatArray, b: FloatArray, fade: Int): FloatArray {
            val f = min(fade, min(a.size, b.size)); val out = FloatArray(a.size + b.size - f)
            System.arraycopy(a, 0, out, 0, a.size - f)
            for (i in 0 until f) { val p = (i + 1f) / (f + 1f); out[a.size - f + i] = a[a.size - f + i] * (1 - p) + b[i] * p }
            System.arraycopy(b, f, out, a.size, b.size - f); return out
        }
        fun concat(parts: List<Pcm>): Pcm {
            if (parts.isEmpty()) return Pcm(FloatArray(0), 22050)
            val r = parts[0].rate; val all = parts.map { it.resample(r).samples }; val out = FloatArray(all.sumOf { it.size }); var o = 0
            for (a in all) { System.arraycopy(a, 0, out, o, a.size); o += a.size }
            return Pcm(out, r)
        }
    }
}

object Wav {
    fun write(f: File, p: Pcm) {
        f.parentFile?.mkdirs()
        val b = ByteBuffer.allocate(44 + p.samples.size * 2).order(ByteOrder.LITTLE_ENDIAN); val d = p.samples.size * 2
        b.put("RIFF".toByteArray()).putInt(36 + d).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
            .putInt(p.rate).putInt(p.rate * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(d)
        for (x in p.samples) b.putShort((x.coerceIn(-1f, 1f) * 32767f).toInt().toShort())
        f.writeBytes(b.array())
    }

    /** Reads only the header: (sample rate, seconds). */
    fun info(f: File): Pair<Int, Float>? = try {
        RandomAccessFile(f, "r").use { r ->
            val h = ByteArray(min(4096L, r.length()).toInt()); r.readFully(h); val b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN)
            if (String(h, 0, 4) != "RIFF") null else {
                var i = 12; var rate = 0; var block = 2; var res: Pair<Int, Float>? = null
                while (i + 8 <= h.size) {
                    val id = String(h, i, 4); val n = b.getInt(i + 4)
                    if (id == "fmt ") { rate = b.getInt(i + 12); block = b.getShort(i + 20).toInt() }
                    if (id == "data") { res = rate to (n.toLong() and 0xffffffffL) / block.toFloat() / rate; break }
                    i += 8 + n + (n and 1)
                }
                res
            }
        }
    } catch (e: Exception) { null }

    fun read(f: File): Pcm {
        val h = f.readBytes(); val b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN)
        require(h.size > 44 && String(h, 0, 4) == "RIFF") { "Not a WAV file" }
        var i = 12; var rate = 0; var ch = 1; var bits = 16; var fmt = 1
        while (i + 8 <= h.size) {
            val id = String(h, i, 4); val n = b.getInt(i + 4)
            if (id == "fmt ") { fmt = b.getShort(i + 8).toInt() and 0xffff; ch = b.getShort(i + 10).toInt(); rate = b.getInt(i + 12); bits = b.getShort(i + 22).toInt() }
            if (id == "data") {
                val end = min(h.size.toLong(), i + 8L + (n.toLong() and 0xffffffffL)).toInt(); val step = ch * bits / 8; val cnt = (end - i - 8) / step
                require(bits == 16 || (bits == 32 && fmt == 3)) { "Unsupported WAV: $bits bit" }
                return Pcm(FloatArray(cnt) { k -> var s = 0f; for (c in 0 until ch) { val o = i + 8 + k * step + c * bits / 8; s += if (bits == 16) b.getShort(o) / 32768f else b.getFloat(o) }; s / ch }, rate)
            }
            i += 8 + n + (n and 1)
        }
        error("WAV has no audio")
    }
}

/** In-place radix-2 FFT, enough for spectrograms and the voice converter. */
class Fft(val n: Int) {
    private val cosT = FloatArray(n / 2) { cos(2 * PI * it / n).toFloat() }
    private val sinT = FloatArray(n / 2) { -sin(2 * PI * it / n).toFloat() }
    private val bits = 31 - Integer.numberOfLeadingZeros(n)
    fun run(re: FloatArray, im: FloatArray) {
        for (i in 0 until n) { val j = Integer.reverse(i) ushr (32 - bits); if (j > i) { var t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t } }
        var len = 2
        while (len <= n) {
            val h = len / 2; val step = n / len; var i = 0
            while (i < n) {
                var k = 0
                for (j in i until i + h) { val c = cosT[k]; val s = sinT[k]; val xr = re[j + h] * c - im[j + h] * s; val xi = re[j + h] * s + im[j + h] * c; re[j + h] = re[j] - xr; im[j + h] = im[j] - xi; re[j] += xr; im[j] += xi; k += step }
                i += len
            }
            len *= 2
        }
    }
}

object Spectrogram {
    /** Columns of dB values (0..1 after scaling), low frequency first. */
    fun compute(p: Pcm, cols: Int, rows: Int, maxHz: Float = 8000f): Array<FloatArray> {
        val n = 1024; val fft = Fft(n); val win = FloatArray(n) { (0.5 - 0.5 * cos(2 * PI * it / n)).toFloat() }; val re = FloatArray(n); val im = FloatArray(n)
        val top = min(maxHz, p.rate / 2f)
        return Array(cols) { c ->
            val at = ((c.toLong() * max(0, p.samples.size - n)) / max(1, cols - 1)).toInt()
            for (i in 0 until n) { re[i] = p.samples.getOrElse(at + i) { 0f } * win[i]; im[i] = 0f }
            fft.run(re, im)
            FloatArray(rows) { r ->
                val lo = (r * top / rows / p.rate * n).toInt(); val hi = max(lo + 1, ((r + 1) * top / rows / p.rate * n).toInt()); var m = 0f
                for (k in lo until min(hi, n / 2)) m = max(m, re[k] * re[k] + im[k] * im[k])
                ((10 * log10(m + 1e-7f) + 30) / 75f).coerceIn(0f, 1f)
            }
        }
    }
}
