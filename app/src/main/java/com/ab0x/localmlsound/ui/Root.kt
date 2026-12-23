package com.ab0x.localmlsound.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.ab0x.localmlsound.data.Item
import com.ab0x.localmlsound.data.tr
import com.ab0x.localmlsound.engine.Kind

enum class Tab(val icon: ImageVector, val en: String, val ar: String) {
    SPEAK(Icons.Outlined.RecordVoiceOver, "Speak", "نطق"), LISTEN(Icons.Outlined.Hearing, "Listen", "استماع"), CLONE(Icons.Outlined.Fingerprint, "Clone", "استنساخ"),
    FILES(Icons.Outlined.FolderOpen, "Files", "ملفات"), MODELS(Icons.Outlined.Memory, "Models", "نماذج"), LEARN(Icons.Outlined.School, "Learn", "تعلّم"), ABOUT(Icons.Outlined.Info, "About", "حول")
}

object Nav {
    var tab by mutableStateOf(Tab.SPEAK)
    var editing by mutableStateOf<Item?>(null)
    var lesson by mutableStateOf<String?>(null)
    var catalogKind by mutableStateOf<Kind?>(null)
    var sharedAudio by mutableStateOf<Uri?>(null)
    val canBack get() = editing != null || lesson != null || tab != Tab.SPEAK
    fun back() { when { editing != null -> editing = null; lesson != null -> lesson = null; else -> tab = Tab.SPEAK } }
    fun models(k: Kind?) { catalogKind = k; tab = Tab.MODELS }
    fun edit(i: Item) { tab = Tab.FILES; editing = i }
}

@Composable fun Root() {
    val keep = rememberSaveableStateHolder()
    CrashDialog()
    Scaffold(bottomBar = {
        val c = MaterialTheme.colorScheme
        Row(Modifier.fillMaxWidth().background(c.surfaceContainer).navigationBarsPadding().padding(horizontal = 4.dp).selectableGroup(), horizontalArrangement = Arrangement.Center) {
            Tab.entries.forEach { t -> val on = Nav.tab == t
                Column(Modifier.weight(1f).widthIn(max = 96.dp).clip(MaterialTheme.shapes.medium).selectable(on, role = Role.Tab) { if (on) { Nav.editing = null; Nav.lesson = null } else Nav.tab = t }.testTag("tab_${t.name}").padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(Modifier.size(44.dp, 30.dp).clip(CircleShape).background(if (on) c.primaryContainer else Color.Transparent), contentAlignment = Alignment.Center) { Icon(t.icon, null, tint = if (on) c.onPrimaryContainer else c.onSurfaceVariant) }
                    Text(tr(t.en, t.ar), style = MaterialTheme.typography.labelSmall, color = if (on) c.onSurface else c.onSurfaceVariant, maxLines = 1, softWrap = false)
                }
            }
        }
    }) { p -> Box(Modifier.fillMaxSize().padding(p).consumeWindowInsets(p).imePadding(), contentAlignment = Alignment.TopCenter) { Box(Modifier.widthIn(max = 720.dp)) {
        keep.SaveableStateProvider(Nav.tab.name) { when (Nav.tab) { Tab.SPEAK -> SpeakScreen(); Tab.LISTEN -> ListenScreen(); Tab.CLONE -> CloneScreen(); Tab.FILES -> FilesScreen(); Tab.MODELS -> ModelsScreen(); Tab.LEARN -> LearnScreen(); Tab.ABOUT -> AboutScreen() } }
    } } }
}
