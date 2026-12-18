package de.teutonstudio.zentralbank.schnittstelle.theme

import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

private fun WindowInsetsController.vollbild() {
    systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    hide(WindowInsets.Type.systemBars())
}

/** Schon vor dem Laden der Partie und dem ersten Compose-Frame anfordern. */
internal fun ComponentActivity.spielVollbild() {
    enableEdgeToEdge()
    window.insetsController?.vollbild()
}

/** Das Dialogfenster existiert schon vor dem Anhängen der Compose-View.
 * Popups haben nur die View. Bei beiden den ersten Fokuswechsel nicht abwarten. */
@Composable
internal fun Vollbildmodus() {
    val view = LocalView.current
    DisposableEffect(view) {
        val fenster = (view.parent as? DialogWindowProvider)?.window
        fun anwenden() = (fenster?.insetsController ?: view.windowInsetsController)?.vollbild()
        val fokus = ViewTreeObserver.OnWindowFocusChangeListener { aktiv ->
            if (aktiv) anwenden()
        }
        val verbindung = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                anwenden()
                v.viewTreeObserver.addOnWindowFocusChangeListener(fokus)
            }

            override fun onViewDetachedFromWindow(v: View) {
                v.viewTreeObserver.removeOnWindowFocusChangeListener(fokus)
            }
        }
        view.addOnAttachStateChangeListener(verbindung)
        if (view.isAttachedToWindow) verbindung.onViewAttachedToWindow(view) else anwenden()
        onDispose {
            view.removeOnAttachStateChangeListener(verbindung)
            if (view.isAttachedToWindow) view.viewTreeObserver.removeOnWindowFocusChangeListener(fokus)
        }
    }
}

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

/** Der Bestätigungsbereich wird in jedem Material-Dialog im eigenen Fenster aufgebaut. */
@Composable
internal fun SpielHinweis(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    containerColor: Color = AlertDialogDefaults.containerColor,
    titleContentColor: Color = AlertDialogDefaults.titleContentColor,
    textContentColor: Color = AlertDialogDefaults.textContentColor,
    properties: DialogProperties = DialogProperties(),
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = { Vollbildmodus(); confirmButton() },
        dismissButton = dismissButton,
        title = title,
        text = text,
        containerColor = containerColor,
        titleContentColor = titleContentColor,
        textContentColor = textContentColor,
        properties = properties,
    )
}

@Composable
internal fun SpielAuswahlmenue(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(expanded, onDismissRequest, modifier) {
        Vollbildmodus()
        content()
    }
}
