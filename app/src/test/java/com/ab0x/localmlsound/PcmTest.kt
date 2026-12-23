package com.ab0x.localmlsound
import com.ab0x.localmlsound.audio.*
import com.ab0x.localmlsound.engine.TextTools
import com.ab0x.localmlsound.ui.wer
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.*

class PcmTest {
    private fun tone(hz: Double, r: Int, s: Double) = Pcm(FloatArray((r * s).toInt()) { (.5 * sin(2 * PI * hz * it / r)).toFloat() }, r)
    private fun freq(p: Pcm): Double { var c = 0; for (i in 1 until p.samples.size) if (p.samples[i - 1] < 0 && p.samples[i] >= 0) c++; return c / p.seconds.toDouble() }
    @Test fun wavRoundTrip() { val f = File.createTempFile("wave", ".wav"); val p = tone(440.0, 22050, 1.0); Wav.write(f, p); val q = Wav.read(f); assertEquals(p.samples.size, q.samples.size); assertEquals(22050, Wav.info(f)!!.first); assertEquals(1f, Wav.info(f)!!.second, .01f); for (i in p.samples.indices) assertEquals(p.samples[i], q.samples[i], 1e-3f) }
    @Test fun resampleKeepsPitchAndLevel() { for (to in listOf(16000, 24000, 44100)) { val p = tone(440.0, 22050, 1.0).resample(to); assertEquals(440.0, freq(p), 3.0); assertEquals(.5f, p.peak(), .02f) } }
    @Test fun resampleRemovesHighTones() { assertTrue(tone(7000.0, 44100, .5).resample(8000).rms() < .02f) }
    @Test fun tempoChangesLengthNotPitch() { for (v in listOf(.6f, 1.5f, 2f)) { val p = tone(200.0, 16000, 2.0).tempo(v); assertEquals(2f / v, p.seconds, .1f); assertEquals(200.0, freq(p), 6.0) } }
    @Test fun edits() { val p = tone(300.0, 16000, 1.0); assertEquals(8000, p.slice(4000, 12000).samples.size); assertEquals(12000 - 128, p.cut(4000, 8000).samples.size); assertEquals(0f, p.mute(100, 200).samples[150], 0f); assertEquals(.89f, p.normalize().peak(), .01f); assertTrue(p.gain(30f).peak() <= 1f); assertEquals(0f, p.fadeIn(0, 1000).samples[0], 0f) }
    @Test fun silence() { val z = Pcm(FloatArray(32000), 16000); val p = Pcm.concat(listOf(tone(300.0, 16000, .5), z, tone(300.0, 16000, .5))).trimSilence(250); assertEquals(1.25f, p.seconds, .08f) }
    @Test fun fft() { val n = 1024; val re = FloatArray(n) { cos(2 * PI * 50 * it / n).toFloat() }; val im = FloatArray(n); Fft(n).run(re, im); assertEquals(512f, re[50], .5f); assertEquals(0f, re[51], .5f) }
    @Test fun split() { val s = TextTools.split("مرحبا بكم في المعمل. كيف حالك اليوم؟ هذا اختبار طويل."); assertEquals(3, s.size); assertTrue(TextTools.split("word ".repeat(200)).all { it.length <= 221 }); assertEquals(0, TextTools.split(" \n ").size); assertEquals("a".repeat(500), TextTools.split("a".repeat(500)).joinToString("")) }
    @Test fun arabic() { assertTrue(TextTools.arabic("مرحبا")); assertFalse(TextTools.arabic("hello")); assertEquals("كتب", TextTools.strip("كَتَبَ")); assertTrue(TextTools.marked("كَتَبَ") > .9f) }
    @Test fun audioBufferIsWholeSamples() { for (r in listOf(8000, 11025, 16000, 22050, 24000, 44100)) for (m in listOf(-2, 0, 3528, 50000)) { val b = bufferBytes(r, m); assertEquals(0, b % 4); assertTrue(b >= r) } }
    @Test fun everyModelIsDescribed() { assertEquals(com.ab0x.localmlsound.engine.Catalog.all.map { it.id }.toSet(), com.ab0x.localmlsound.engine.ModelInfo.ids.toSet()) }
    @Test fun zipvoiceWordsMustFitTheSample() { fun ok(w: String, s: Float) { try { assertNull(com.ab0x.localmlsound.engine.Speak.zipvoiceProblem(w, s)) } catch (e: Exception) { fail("refused: $w") } }
        fun bad(w: String, s: Float) { val r = runCatching { com.ab0x.localmlsound.engine.Speak.zipvoiceProblem(w, s) }; assertTrue("accepted: $w", r.isFailure || r.getOrNull() != null) } // tr() needs the app, so a refusal may throw here
        ok("Every morning I open the window and listen to the sounds of the city.", 5f); ok("Every morning I open the window.", 4f); bad("في كل صباح أفتح النافذة", 5f); bad("ok", 6f); bad("one word here", 12f); bad("", 5f); bad("word ".repeat(200), 5f) }
    @Test fun werScore() { assertEquals(20f, wer("a b c d e f g h i j", "a b x d e f g h i").third, .01f); assertEquals(0f, wer("", "").third, 0f) }
}
