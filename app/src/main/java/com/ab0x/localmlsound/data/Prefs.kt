package com.ab0x.localmlsound.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** Settings that survive restarts; each one is also Compose state, so the screen follows changes. */
object Prefs {
    private lateinit var sp: SharedPreferences
    fun init(c: Context) { sp = c.getSharedPreferences("prefs", 0) }

    private class P<T>(val def: () -> T, val load: (SharedPreferences, String, T) -> T, val save: (SharedPreferences.Editor, String, T) -> Unit) : ReadWriteProperty<Prefs, T> {
        private var st = mutableStateOf<T?>(null)
        override fun getValue(thisRef: Prefs, property: KProperty<*>): T = st.value ?: load(sp, property.name, def()).also { st.value = it }
        override fun setValue(thisRef: Prefs, property: KProperty<*>, value: T) { st.value = value; sp.edit().also { save(it, property.name, value) }.apply() }
    }
    private fun str(d: () -> String) = P(d, { s, k, v -> s.getString(k, v)!! }, { e, k, v -> e.putString(k, v) })
    private fun bool(d: Boolean) = P({ d }, { s, k, v -> s.getBoolean(k, v) }, { e, k, v -> e.putBoolean(k, v) })
    private fun int(d: Int) = P({ d }, { s, k, v -> s.getInt(k, v) }, { e, k, v -> e.putInt(k, v) })
    private fun flt(d: Float) = P({ d }, { s, k, v -> s.getFloat(k, v) }, { e, k, v -> e.putFloat(k, v) })

    var arabicUi by bool(Locale.getDefault().language == "ar")
    var theme by str { "system" }
    var ttsModel by str { "" }
    var sttModel by str { "" }
    var voiceId by str { "" }
    var sid by int(0)
    var speed by flt(1f)
    var steps by int(8)
    var threads by int(4)
    var tashkeel by bool(true)
    var playLive by bool(true)
    var sttLang by str { "auto" }
    var draft by str { "" }
    /** Days a test sound stays in Recent; 0 = tests are not stored at all. */
    var keepDays by int(2)
    /** Test sounds from version 1.0 that were moved to Recent, shown once. */
    var movedToRecent by int(-1)
    var lessonsDone by str { "" }

    /** Last measured numbers of each model on this phone. */
    fun measured(id: String): Measured? = sp.getString("m_$id", null)?.split(",")?.takeIf { it.size == 3 }?.let { Measured(it[0].toFloat(), it[1].toLong(), it[2].toInt()) }
    fun setMeasured(id: String, m: Measured) = sp.edit().putString("m_$id", "${m.rtf},${m.loadMs},${m.ramMb}").apply()
}

/** rtf = processing time / audio time. 0.2 means 10 s of audio takes 2 s. */
data class Measured(val rtf: Float, val loadMs: Long, val ramMb: Int)

fun tr(en: String, ar: String) = if (Prefs.arabicUi) ar else en
