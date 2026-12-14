package de.teutonstudio.zentralbank.schnittstelle.kategorien

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.schnittstelle.theme.blattFarben
import de.teutonstudio.zentralbank.schnittstelle.theme.Leseblatt
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import de.teutonstudio.zentralbank.datenbank.Spiel
import de.teutonstudio.zentralbank.schnittstelle.eingabe.SpielerEinrichtung
import de.teutonstudio.zentralbank.schnittstelle.eingabe.Titel
import de.teutonstudio.zentralbank.schnittstelle.eingabe.definiereBauteile
import de.teutonstudio.zentralbank.schnittstelle.eingabe.definiereLeitzinsatzZiele
import de.teutonstudio.zentralbank.schnittstelle.eingabe.definiereWarenkorb

internal const val STARTBAUWERKE_LAZY_ROW = "startbauwerke_spieler"

@Composable
internal fun SpielErstellen(
    entwurf: SpielanlageEntwurf,
    nachAbbruch: () -> Unit,
    erstelleSpiel: (Spiel, (Boolean) -> Unit) -> Unit,
    nachAbschluß: () -> Unit,
) {
    val seite = entwurf.seite
    val wirdAngelegt = seite == SpielanlageSeite.WIRD_ANGELEGT || seite == SpielanlageSeite.FERTIG
    val zurueck = {
        if (entwurf.seite == SpielanlageSeite.SPIELER) nachAbbruch() else entwurf.zurueck()
    }
    BackHandler { zurueck() }
    LaunchedEffect(seite) {
        if (seite == SpielanlageSeite.FERTIG) nachAbschluß()
    }
    Titel(
        beiZurück = zurueck.takeUnless { wirdAngelegt },
        beiWeiter = if (wirdAngelegt) null else ({ entwurf.weiter(erstelleSpiel) }),
    ) {
        Box(Modifier.fillMaxSize().background(blattFarben.grund).padding(10.dp)) {
            Leseblatt(Modifier.fillMaxSize()) {
                val schritte = listOf("Spieler", "Wirtschaft", "Karte", "Startaufstellung")
                val schritt = seite.ordinal.coerceAtMost(schritte.lastIndex)
                Text("${schritt + 1} von ${schritte.size} · ${schritte[schritt]}",
                    Modifier.padding(8.dp), style = MaterialTheme.typography.titleMedium)
                LinearProgressIndicator(progress = { (schritt + 1f) / schritte.size }, modifier = Modifier.fillMaxWidth())
                when (seite) {
                    SpielanlageSeite.SPIELER -> SpielerEinrichtung(entwurf)
                    SpielanlageSeite.WIRTSCHAFT -> {
                        var zinsen by rememberSaveable { mutableStateOf(false) }
                        if (entwurf.warenkorb.values.none { it > 0 }) {
                            Text("Der Inflationswarenkorb braucht mindestens einen Rohstoff.", color = MaterialTheme.colorScheme.error)
                        }
                        BoxWithConstraints(Modifier.fillMaxSize()) {
                            if (maxWidth < 720.dp * LocalDensity.current.fontScale) {
                                Column {
                                    Row(Modifier.fillMaxWidth()) {
                                        TextButton(onClick = { zinsen = false }, modifier = Modifier.weight(1f)) {
                                            Text("Warenkorb · ${entwurf.warenkorb.values.sum()} Stück")
                                        }
                                        TextButton(onClick = { zinsen = true }, modifier = Modifier.weight(1f)) {
                                            Text("Leitzins · ${entwurf.zentralbankZiele.first().floatValue} %")
                                        }
                                    }
                                    if (zinsen) definiereLeitzinsatzZiele(entwurf.zentralbankZiele)
                                    else definiereWarenkorb(entwurf.warenkorb, titel = "Inflationswarenkorb")
                                }
                            } else Row(Modifier.fillMaxSize()) {
                                Box(Modifier.weight(1f)) { definiereWarenkorb(entwurf.warenkorb, titel = "Inflationswarenkorb") }
                                Box(Modifier.weight(1f)) { definiereLeitzinsatzZiele(entwurf.zentralbankZiele) }
                            }
                        }
                    }
                    SpielanlageSeite.KARTE -> {
                        KartenAuswahl(ausgewaehlteKarte = entwurf.karte, beiAuswahl = { entwurf.karte = it })
                    }
                    SpielanlageSeite.BAUTEILE -> {
                        LazyRow(Modifier.fillMaxSize().testTag(STARTBAUWERKE_LAZY_ROW)) {
                            itemsIndexed(entwurf.aktivePlaetze, key = { index, _ -> index }) { _, platz ->
                                definiereBauteile(fürWenn = "für ${platz.name.trim()}", inhalt = platz.bauteile)
                            }
                        }
                    }
                    SpielanlageSeite.WIRD_ANGELEGT, SpielanlageSeite.FERTIG -> Text("Spiel wird erstellt …")
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SpielErstellenPreview() {
    SpielErstellen(remember { SpielanlageEntwurf() }, {}, { _, _ -> }, {})
}
