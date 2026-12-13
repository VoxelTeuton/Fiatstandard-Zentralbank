package de.teutonstudio.zentralbank.schnittstelle.kategorien

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
        when (seite) {
            SpielanlageSeite.SPIELER -> SpielerEinrichtung(entwurf)
            SpielanlageSeite.WIRTSCHAFT -> {
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f)) {
                        definiereWarenkorb(entwurf.warenkorb, titel = "Inflationswarenkorb")
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        definiereLeitzinsatzZiele(entwurf.zentralbankZiele)
                    }
                }
                if (entwurf.warenkorb.values.none { it > 0 }) {
                    Text("Der Inflationswarenkorb braucht mindestens einen Rohstoff.", color = MaterialTheme.colorScheme.error)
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

@Preview(showBackground = true)
@Composable
private fun SpielErstellenPreview() {
    SpielErstellen(remember { SpielanlageEntwurf() }, {}, { _, _ -> }, {})
}
