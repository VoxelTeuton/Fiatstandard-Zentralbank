package de.teutonstudio.zentralbank.schnittstelle.theme

import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Auch nach einem Fensterwechsel ins Vollbild zurückkehren. Ein Wisch zeigt die Leisten kurz an. */
@Composable
internal fun Vollbildmodus() {
    val view = LocalView.current
    val fokussiert = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(view, fokussiert) {
        if (fokussiert) view.windowInsetsController?.apply {
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsets.Type.systemBars())
        }
    }
}

/** Compose-Dialoge haben ein eigenes Android-Fenster und damit einen eigenen InsetsController. */
@Composable
internal fun SpielDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable () -> Unit,
) {
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        Vollbildmodus()
        content()
    }
}
