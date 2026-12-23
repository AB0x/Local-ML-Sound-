package com.ab0x.localmlsound.ui

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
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
    Scaffold(bottomBar = {
        NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            Tab.entries.forEach { t -> NavigationBarItem(Nav.tab == t, { if (Nav.tab == t) { Nav.editing = null; Nav.lesson = null } else Nav.tab = t }, { Icon(t.icon, null) }, Modifier.testTag("tab_${t.name}"), label = { Text(tr(t.en, t.ar), style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) }) }
        }
    }) { p -> Box(Modifier.fillMaxSize().padding(p).consumeWindowInsets(p).imePadding(), contentAlignment = Alignment.TopCenter) { Box(Modifier.widthIn(max = 720.dp)) {
        keep.SaveableStateProvider(Nav.tab.name) { when (Nav.tab) { Tab.SPEAK -> SpeakScreen(); Tab.LISTEN -> ListenScreen(); Tab.CLONE -> CloneScreen(); Tab.FILES -> FilesScreen(); Tab.MODELS -> ModelsScreen(); Tab.LEARN -> LearnScreen(); Tab.ABOUT -> AboutScreen() } }
    } } }
}
