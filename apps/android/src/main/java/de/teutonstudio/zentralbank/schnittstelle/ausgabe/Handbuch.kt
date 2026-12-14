package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Fachliche Kennungen bleiben bei Textänderungen stabil; Seiten entstehen beim PDF-Satz. */
enum class RegelwerkAbschnitt(val kennung: String) {
    INHALTSVERZEICHNIS("inhalt"),
    GRUNDORDNUNG("art:geltung"),
    AUFBAU("art:gruendung"),
    VERSORGUNG("art:versorgung"),
    TRANSPORT("art:transport"),
    PRODUKTION("art:produktion"),
    SPIELZUG("art:prozug"),
    GELDORDNUNG("art:geld"),
    HANDEL("art:handel"),
    AUSSENHANDEL("art:aussenhandel"),
    PREISE_UND_LEITZINS("art:inflation"),
    ANLEIHEN("art:bankanleihe"),
    ZAHLUNGSUNFAEHIGKEIT("art:zahlungsunfaehigkeit"),
    SCHULDENSTRICH("art:schuldenstrich"),
    KRIEG_UND_FRIEDEN("art:krieg"),
    FRIEDEN("art:waffenstillstand"),
    GERAETE_UND_FORTSETZUNG("art:fortsetzung"),
}

val LocalRegelwerkAbschnitt = compositionLocalOf { RegelwerkAbschnitt.INHALTSVERZEICHNIS }

@Composable
fun zeigeHandbuch(
    modifier: Modifier = Modifier,
    abschnitt: RegelwerkAbschnitt = LocalRegelwerkAbschnitt.current,
) {
    RegelwerkPdf(abschnitt.kennung, modifier)
}

/** Der Inhalt bleibt während des Lesens im Bestand, einschließlich unbestätigter Eingaben. */
@Composable
fun RegelwerkDialog(abschnitt: RegelwerkAbschnitt, beiSchliessen: () -> Unit) {
    Dialog(
        onDismissRequest = beiSchliessen,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Verfassung des Lebensraums", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = beiSchliessen) { Text("Schließen") }
                }
                zeigeHandbuch(Modifier.weight(1f), abschnitt)
            }
        }
    }
}

@Composable
fun RegelwerkSchaltflaeche(
    abschnitt: RegelwerkAbschnitt = LocalRegelwerkAbschnitt.current,
    modifier: Modifier = Modifier,
) {
    var offen by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { offen = true }, modifier = modifier) { Text("Regelwerk") }
    if (offen) RegelwerkDialog(abschnitt) { offen = false }
}

@Composable
fun RegelwerkDialogTitel(titel: String, abschnitt: RegelwerkAbschnitt) {
    Column {
        Text(titel, style = MaterialTheme.typography.headlineSmall)
        RegelwerkSchaltflaeche(abschnitt)
    }
}

/** Eigene Leiste: Keine Schaltflächen des Spiels werden verdeckt. */
@Composable
fun RegelwerkRahmen(
    abschnitt: RegelwerkAbschnitt,
    modifier: Modifier = Modifier,
    leiste: Boolean = true,
    inhalt: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalRegelwerkAbschnitt provides abschnitt) {
        Column(modifier.fillMaxSize()) {
            if (leiste) Surface(tonalElevation = 2.dp) {
                Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)), horizontalArrangement = Arrangement.End) {
                    KatalogSchaltflaeche()
                    RegelwerkSchaltflaeche(abschnitt)
                }
            }
            Box(Modifier.weight(1f)) { inhalt() }
        }
    }
}

@Composable
internal fun Regelbuch(schliessen: () -> Unit) {
    var katalog by rememberSaveable { mutableStateOf<Boolean?>(null) }
    when (katalog) {
        true -> KatalogDialog(beiSchliessen = schliessen)
        false -> RegelwerkDialog(LocalRegelwerkAbschnitt.current, schliessen)
        null -> AlertDialog(
            onDismissRequest = schliessen,
            title = { Text("Regelbuch") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { katalog = true }, modifier = Modifier.fillMaxWidth()) { Text("Interaktiver Katalog") }
                    OutlinedButton(onClick = { katalog = false }, modifier = Modifier.fillMaxWidth()) { Text("Regelwerk als PDF") }
                }
            },
            confirmButton = { TextButton(onClick = schliessen) { Text("Schließen") } },
        )
    }
}
