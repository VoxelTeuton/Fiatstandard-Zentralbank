package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.schnittstelle.theme.*
import de.teutonstudio.zentralbank.spielui.BlattBereich
import de.teutonstudio.zentralbank.spielui.Darstellung
import de.teutonstudio.zentralbank.spielui.SpielVollbildDialog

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
    SpielVollbildDialog("Verfassung des Lebensraums", beiSchliessen, darstellung = Darstellung.REGELBUCH,
        zustandsId = "handbuch:${abschnitt.kennung}") {
        BlattBereich {
            Leseblatt(Modifier.fillMaxSize()) {
                zeigeHandbuch(Modifier.fillMaxSize(), abschnitt)
            }
        }
    }
}

@Composable
fun RegelwerkSchaltflaeche(
    abschnitt: RegelwerkAbschnitt = LocalRegelwerkAbschnitt.current,
    modifier: Modifier = Modifier,
    farbe: Color = MaterialTheme.colorScheme.primary,
) {
    var offen by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { offen = true }, modifier = modifier) { Text("Regelwerk", color = farbe) }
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
            if (leiste) Surface(color = blattFarben.kopf, contentColor = Elfenbein) {
                Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)), horizontalArrangement = Arrangement.End) {
                    KatalogSchaltflaeche()
                    RegelwerkSchaltflaeche(abschnitt, farbe = Elfenbein)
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
        null -> SpielHinweis(
            onDismissRequest = schliessen,
            containerColor = blattFarben.kopf,
            titleContentColor = Elfenbein,
            textContentColor = Elfenbein,
            title = { Text("Regelbuch") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SpielTaste("Interaktiver Katalog", Zeichen.Buch, Modifier.fillMaxWidth(), betont = true) { katalog = true }
                    SpielTaste("Regelwerk als PDF", Zeichen.Blatt, Modifier.fillMaxWidth(), rahmen = Gold) { katalog = false }
                }
            },
            confirmButton = { TextButton(onClick = schliessen) { Text("Schließen", color = Elfenbein) } },
        )
    }
}
