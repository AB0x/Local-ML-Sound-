package com.ab0x.localmlsound
import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.ab0x.localmlsound.data.*
import com.ab0x.localmlsound.engine.*
import com.ab0x.localmlsound.ui.*
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Opens every screen in both languages and themes, and saves pictures of them. */
class ScreensTest {
    @get:Rule val r = createAndroidComposeRule<MainActivity>()
    private fun shot(n: String) { r.waitForIdle(); Thread.sleep(400); val b = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot(); val f = File(App.ctx.getExternalFilesDir("shots"), "$n.jpg"); f.outputStream().use { Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true).compress(Bitmap.CompressFormat.JPEG, 80, it) } }
    private fun tab(t: Tab) { r.onNodeWithTag("tab_${t.name}").performClick(); r.waitForIdle() }
    private fun down(n: Int = 1) = repeat(n) { r.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp(durationMillis = 250) }; r.waitForIdle() }
    private fun walk(p: String) { Tab.entries.forEach { t -> tab(t); shot("$p-${t.name.lowercase()}"); if (t != Tab.ABOUT) { down(); shot("$p-${t.name.lowercase()}-2") } } }
    @Test fun a_english() { r.runOnUiThread { Prefs.arabicUi = false; Prefs.theme = "light"; Nav.tab = Tab.SPEAK }; walk("en") }
    @Test fun b_arabicDark() { r.runOnUiThread { Prefs.arabicUi = true; Prefs.theme = "dark"; Nav.tab = Tab.SPEAK }; walk("ar") }
    @Test fun c_details() { r.runOnUiThread { Prefs.arabicUi = false; Prefs.theme = "light" }
        listOf("wave", "rate", "tashkeel", "tts", "stt", "wer", "size", "rtf", "chips", "clone").forEach { l -> r.runOnUiThread { Nav.tab = Tab.LEARN; Nav.lesson = l }; if (l == "tashkeel") r.waitUntil(20_000) { r.onAllNodesWithText("/ k", substring = true).fetchSemanticsNodes().isNotEmpty() }; if (l == "clone") r.waitUntil(20_000) { (r.onAllNodesWithText("Test voice").fetchSemanticsNodes() + r.onAllNodesWithText("Me").fetchSemanticsNodes()).isNotEmpty() }; shot("lesson-$l"); if (l == "tashkeel") { down(2); shot("lesson-$l-quiz") } }
        r.runOnUiThread { Nav.lesson = null; Nav.tab = Tab.SPEAK; Prefs.draft = SAMPLE_EN; Prefs.ttsModel = "piper-en-lessac"; Prefs.playLive = false }; r.waitForIdle(); r.onNodeWithTag("speak").performClick(); Thread.sleep(1000); r.waitUntil(60_000) { !Speak.job.running }; shot("speak-result"); down(); shot("speak-result-2"); down(); shot("speak-result-3")
        r.runOnUiThread { Prefs.arabicUi = true; Prefs.sttModel = "moonshine-ar"; Listen.start("تجربة", Catalog.find("moonshine-ar")!!, "ar", false, 2) { com.ab0x.localmlsound.audio.Wav.read(Library.sounds.first { it.name.startsWith("تتحول") }.file) }; Nav.tab = Tab.LISTEN }; Thread.sleep(500); r.waitUntil(60_000) { !Listen.job.running }; shot("listen-result"); down(); shot("listen-result-2"); r.runOnUiThread { Prefs.arabicUi = false }; Library.sounds.firstOrNull()?.let { i -> r.runOnUiThread { Nav.edit(i) }; Thread.sleep(800); shot("edit-audio"); r.onNodeWithContentDescription("Waveform").performTouchInput { swipe(Offset2(width * .3f, height / 2f), Offset2(width * .6f, height / 2f), 300) }; shot("edit-audio-sel"); r.onNodeWithText("Remove").performClick(); Thread.sleep(800); down(); shot("edit-audio-2") }
        Library.items.firstOrNull { !it.audio }?.let { i -> r.runOnUiThread { Nav.edit(i) }; shot("edit-text") }; r.runOnUiThread { Nav.editing = null } }
    @Test fun d_new() { r.runOnUiThread { Prefs.arabicUi = false; Prefs.theme = "light"; Prefs.movedToRecent = 3; Nav.editing = null; Nav.tab = Tab.FILES }; r.waitForIdle(); shot("new-files-saved"); r.onNodeWithText("Recent tests (", substring = true).performClick(); shot("new-files-recent")
        for (ar in listOf(false, true)) { r.runOnUiThread { Prefs.arabicUi = ar; Prefs.movedToRecent = 0; Nav.catalogKind = Kind.STT; Nav.tab = Tab.MODELS }; r.waitForIdle(); r.onAllNodesWithText(if (ar) "ما يستطيعه وما لا يستطيعه" else "Can, cannot and details").onFirst().performScrollTo().performClick(); r.waitForIdle(); shot("new-model-$ar"); down(); shot("new-model-$ar-2") }
        r.runOnUiThread { Prefs.arabicUi = false; Nav.catalogKind = null; Nav.tab = Tab.CLONE }; r.waitForIdle() }
    private fun Offset2(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(x, y)
}
