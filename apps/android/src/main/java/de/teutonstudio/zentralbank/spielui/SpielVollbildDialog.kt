package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
internal fun SpielVollbildDialog(
    titel: String,
    beiSchliessen: () -> Unit,
    modifier: Modifier = Modifier,
    beiMinimieren: (() -> Unit)? = null,
    inhalt: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = beiMinimieren ?: beiSchliessen,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(titel, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                    if (beiMinimieren != null) TextButton(onClick = beiMinimieren) { Text("Minimieren") }
                    TextButton(onClick = beiSchliessen) { Text("Schließen") }
                }
                HorizontalDivider()
                Box(Modifier.weight(1f).fillMaxWidth()) { inhalt() }
            }
        }
    }
}
