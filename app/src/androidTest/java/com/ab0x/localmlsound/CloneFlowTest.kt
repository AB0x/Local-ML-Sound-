package com.ab0x.localmlsound
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.ab0x.localmlsound.data.*
import com.ab0x.localmlsound.engine.*
import com.ab0x.localmlsound.ui.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** The path a person takes: record, finish, name, agree, save, then speak with the new voice. */
class CloneFlowTest {
    @get:Rule val r = createAndroidComposeRule<MainActivity>()
    private fun get(id: String) { val m = Catalog.find(id)!!; if (!ModelStore.ready(m)) { r.runOnUiThread { ModelStore.start(m) }; val t = System.currentTimeMillis(); while (!ModelStore.ready(m)) { check(System.currentTimeMillis() - t < 600_000) { "$id ${ModelStore.state[id]}" }; Thread.sleep(300) } } }
    private fun log(s: String) = android.util.Log.i("LMSTEST", s)
    private fun tap(t: String) { r.onNodeWithText(t).performScrollTo().performClick(); r.waitForIdle() }
    /** The chip is enabled again when the background work is done. */
    private fun idle() { r.waitUntil(90_000) { r.onAllNodes(hasText("Write the words") and isEnabled()).fetchSemanticsNodes().isNotEmpty() } }
    private fun flow(real: Boolean, model: String, text: String) {
        listOf("supertonic3", "openvoice", "whisper-base", model).forEach(::get)
        val src = runBlocking { withContext(Engines.thread) { Speak.job.begin(); Speak.run("Every morning I open the window, listen to the sounds of the city, then plan my day.", Catalog.find("supertonic3")!!, 7, 1f, 6, 2, null, false, false)!!.resample(16000).also { Speak.job.running = false } } }
        App.recorder.fake = if (real) null else src
        r.runOnUiThread { Prefs.arabicUi = false; Prefs.theme = "light"; Prefs.voiceId = ""; Prefs.ttsModel = model; Nav.tab = Tab.CLONE }; r.waitForIdle()
        val before = Library.voices.size; if (r.onAllNodesWithText("Start over").fetchSemanticsNodes().isNotEmpty()) tap("Start over")
        tap("Record a sample"); log("recording"); Thread.sleep(6500); r.waitForIdle(); tap("Finish"); r.waitUntil(40_000) { r.onAllNodesWithText("Save voice").fetchSemanticsNodes().isNotEmpty() }; log("draft shown")
        r.onAllNodesWithContentDescription("Play").onFirst().performScrollTo().performClick(); Thread.sleep(700)
        if (!real) { tap("Remove noise"); Thread.sleep(300); idle(); tap("Write the words"); Thread.sleep(300); idle(); log("noise and words done") }
        r.onNodeWithText("Voice name").performScrollTo().performTextInput("Me"); r.onNodeWithText("Voice name").performImeAction(); Thread.sleep(1200); r.waitForIdle(); tap("This is my voice, or its owner agreed to this"); tap("Save voice"); r.waitUntil(40_000) { Library.voices.size > before }; log("voice saved")
        r.runOnUiThread { Prefs.draft = text; Nav.tab = Tab.SPEAK }; r.waitForIdle(); r.onNodeWithTag("speak").performScrollTo().performClick(); r.waitUntil(5_000) { Speak.job.running }; r.waitUntil(180_000) { !Speak.job.running }; r.waitForIdle()
        log("spoke error=${Speak.job.error} ${Speak.job.stats}"); assertNull(Speak.job.error); assertNotNull(Speak.result); assertNull(App.player.problem); assertTrue("plays", App.player.key == Speak.LIVE)
        val f = Speak.file!!; assertFalse(Library.find(f)!!.kept); r.onNodeWithText("Save permanently").performScrollTo().performClick(); r.onNodeWithText("Save").performClick(); r.waitUntil(5_000) { Library.find(Speak.file!!)?.kept == true }
    }
    /** Every sample rate the models use must play: 22,050 Hz closed the app in version 1.0. */
    @Test fun a_everyRatePlays() { for (rate in listOf(8000, 11025, 16000, 22050, 24000, 44100, 48000)) { val p = com.ab0x.localmlsound.audio.Pcm(FloatArray(rate / 2) { .1f * kotlin.math.sin(it * .1f) }, rate); r.runOnUiThread { App.player.startLive("r$rate", rate); App.player.push(p.samples); App.player.endLive() }; Thread.sleep(900); assertNull("live $rate", App.player.problem); r.runOnUiThread { App.player.play("p$rate", p) }; val t = System.currentTimeMillis(); while (App.player.position < .99f && System.currentTimeMillis() - t < 6000) Thread.sleep(20); assertNull("play $rate", App.player.problem); assertTrue("finished $rate at ${App.player.position}", App.player.position >= .99f) } }
    @Test fun a_recentTestsExpire() { Library.sounds.filter { it.name.startsWith("wanted") }.forEach(Library::delete)
         Prefs.keepDays = 2; val p = com.ab0x.localmlsound.audio.Pcm(FloatArray(8000), 16000); val a = Library.saveTest("old", p, "Piper Kareem")!!; val b = Library.saveTest("new", p, "Piper Kareem")!!; val c = Library.saveTest("wanted", p, "Piper Kareem")!!; val day = 86_400_000L
        val k = Library.keep(Library.find(c)!!); assertEquals("wanted", k.nameWithoutExtension); k.setLastModified(System.currentTimeMillis() - 30 * day); a.setLastModified(System.currentTimeMillis() - 2 * day - 60_000); b.setLastModified(System.currentTimeMillis() - 2 * day + 600_000); Library.refresh()
        assertFalse(a.exists()); assertTrue(b.exists()); assertTrue(k.exists()); assertEquals("Piper Kareem", Library.find(k)!!.note)
        // Files from version 1.0: tests move to Recent with the full time, everything else stays.
        val old = Library.saveAudio("made by a model", p, "Supertonic 3 · Me"); val rec = Library.saveAudio("my recording", p, "Recording"); old.setLastModified(1000); Prefs.movedToRecent = -1; Library.init(App.ctx)
        assertTrue(Prefs.movedToRecent >= 1); assertTrue(rec.exists()); val m = Library.recent.first { it.name == "made by a model" }; assertTrue(Library.left(m) > day); Prefs.keepDays = 0; assertNull(Library.saveTest("x", p, "y")); Prefs.keepDays = 2 }
    /** Wrong words used to make ZipVoice fill the memory until Android closed the app. Now it explains the problem. */
    @Test fun e_zipvoiceWrongWords() { listOf("zipvoice", "supertonic3").forEach(::get); val src = runBlocking { withContext(Engines.thread) { Speak.job.begin(); Speak.run("Every morning I open the window and listen to the city.", Catalog.find("supertonic3")!!, 7, 1f, 6, 2, null, false, false)!!.also { Speak.job.running = false } } }
        for (w in listOf("في كل صباح أفتح النافذة وأستمع إلى أصوات المدينة", "ـ", "yes")) { val v = Library.addVoice("Wrong", src, w); r.runOnUiThread { Speak.start("I like coffee in the morning.", Catalog.find("zipvoice")!!, 0, 1f, 8, 4, v, false, false) }; Thread.sleep(200); val t = System.currentTimeMillis(); while (Speak.job.running && System.currentTimeMillis() - t < 60_000) Thread.sleep(50); log("wrong words: ${Speak.job.error}"); assertNotNull(Speak.job.error); assertFalse(Speak.job.running); Library.deleteVoice(v) } }
    @Test fun a_microphone() = flow(true, "supertonic3", SAMPLE_EN)
    @Test fun b_arabicVoice() = flow(false, "supertonic3", SAMPLE_AR)
    @Test fun c_pocket() = flow(false, "pocket", SAMPLE_EN)
    @Test fun d_zipvoice() = flow(false, "zipvoice", "I like coffee in the morning.")
}
