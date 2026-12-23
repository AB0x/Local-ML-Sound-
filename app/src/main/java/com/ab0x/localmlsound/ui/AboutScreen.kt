package com.ab0x.localmlsound.ui

import android.app.ActivityManager
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.ab0x.localmlsound.BuildConfig
import com.ab0x.localmlsound.data.Library
import com.ab0x.localmlsound.data.Prefs
import com.ab0x.localmlsound.data.Report
import com.ab0x.localmlsound.data.tr
import com.ab0x.localmlsound.engine.ModelStore
import com.k2fsa.sherpa.onnx.VersionInfo

const val REPO = "https://github.com/AB0x/Local-ML-Sound-"

@Composable fun AboutScreen() = Page(tr("About", "حول"), "Local ML Sound ${BuildConfig.VERSION_NAME}") {
    val ctx = LocalContext.current
    Panel { H(tr("Settings", "الإعدادات")); Dim(tr("Language", "اللغة")); Chips { Pick("English", !Prefs.arabicUi) { Prefs.arabicUi = false }; Pick("العربية", Prefs.arabicUi) { Prefs.arabicUi = true } }; Dim(tr("Theme", "المظهر")); Chips { listOf("system" to tr("Like the phone", "مثل الهاتف"), "light" to tr("Light", "فاتح"), "dark" to tr("Dark", "داكن")).forEach { (k, t) -> Pick(t, Prefs.theme == k) { Prefs.theme = k } } } }
    Panel { H(tr("What this app does", "ما الذي يفعله هذا التطبيق")); Dim(tr("Speaks Arabic and English text, writes down speech, copies voices and shows how each step works. All of it runs on the phone's processor.", "ينطق النص العربي والإنجليزي، ويكتب الكلام، وينسخ الأصوات، ويشرح كل خطوة. كل ذلك يعمل على معالج الهاتف.")) }
    Panel { H(tr("Privacy", "الخصوصية")); Dim(tr("Text, recordings and voices stay on this phone. The internet is used only when you tap Download on a model. There are no accounts, ads or tracking. Deleting the app deletes its files, so copy what you want to keep to Downloads.", "يبقى النص والتسجيلات والأصوات على هذا الهاتف. يُستخدم الإنترنت فقط عند الضغط على تحميل نموذج. لا حسابات ولا إعلانات ولا تتبع. حذف التطبيق يحذف ملفاته، فانسخ ما تريد الاحتفاظ به إلى التنزيلات.")) }
    Panel { H(tr("This phone", "هذا الهاتف")); val mi = remember { ActivityManager.MemoryInfo().also { ctx.getSystemService(ActivityManager::class.java).getMemoryInfo(it) } }; val ver = remember { runCatching { VersionInfo.version to VersionInfo.onnxruntimeVersion }.getOrDefault(BuildConfig.SHERPA to "?") }
        listOf(tr("Phone", "الهاتف") to "${Build.MANUFACTURER} ${Build.MODEL}", "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})", tr("Processor", "المعالج") to (if (Build.VERSION.SDK_INT >= 31) "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" else Build.HARDWARE), tr("Cores", "الأنوية") to "${Runtime.getRuntime().availableProcessors()}", tr("Memory", "الذاكرة") to tr("${f1(mi.totalMem / 1e9f)} GB, ${f1(mi.availMem / 1e9f)} free", "${f1(mi.totalMem / 1e9f)} GB، متاح ${f1(mi.availMem / 1e9f)}"), tr("Models", "النماذج") to ModelStore.mb(ModelStore.totalBytes()), tr("Your files", "ملفاتك") to ModelStore.mb(Library.bytes()), "sherpa-onnx" to ver.first, "ONNX Runtime" to ver.second)
            .forEach { (a, b) -> Row { Text(a, Modifier.weight(.4f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(b, Modifier.weight(.6f), style = MonoText.auto) } } }
    if (Report.all().isNotEmpty()) Fold(tr("Problem reports", "تقارير المشاكل")) { var n by remember { mutableIntStateOf(0) }; val all = remember(n) { Report.all() }
        Dim(tr("Written only to this phone. Copy it and send it if something goes wrong.", "تُكتب على هذا الهاتف فقط. انسخها وأرسلها عند حدوث مشكلة.")); Text(all.takeLast(1500), style = MonoText.copy(fontSize = androidx.compose.ui.unit.TextUnit(11f, androidx.compose.ui.unit.TextUnitType.Sp)))
        Row { TextButton({ copyText(ctx, all) }) { Text(tr("Copy all", "نسخ الكل")) }; TextButton({ Report.clear(); n++ }) { Text(tr("Clear", "مسح")) } } }
    Panel { H(tr("Built with", "بُني باستخدام")); listOf("sherpa-onnx" to "Apache 2.0", "ONNX Runtime" to "MIT", "MediaPipe + LiteRT" to "Apache 2.0", "piper-phonemize + espeak-ng" to "MIT + GPL 3.0", "Silero VAD" to "MIT", "GTCRN" to "MIT", "OpenVoice V2" to "MIT", "IBM Plex" to "OFL 1.1").forEach { (a, b) -> Row { Text(a, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text(b, style = MonoText) } }
        Dim(tr("The app is open source under GPL 3.0. Each model has its own license, shown in its details in Models. Read it before using a voice commercially.", "التطبيق مفتوح المصدر برخصة GPL 3.0. لكل نموذج ترخيصه الخاص، ويظهر في تفاصيله في تبويب النماذج. اقرأه قبل أي استخدام تجاري."))
        TextButton({ openUrl(ctx, REPO) }) { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null); Spacer(Modifier.width(androidx.compose.ui.unit.Dp(8f))); Text(tr("Source code and new versions", "الكود المصدري والإصدارات الجديدة")) } }
}
