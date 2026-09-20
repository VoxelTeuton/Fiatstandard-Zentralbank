package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.spielbrett.KartenZielModus
import de.teutonstudio.zentralbank.spielbrett.Spielbrett3D
import de.teutonstudio.zentralbank.spielbrett.rememberBetrachtungsTransformationsStatus
import de.teutonstudio.zentralbank.spielbrett.zu3DModell
import de.teutonstudio.zentralbank.spielbrett.zuKartenOrt

/** Gemeinsame 3D-Partie: kennt ausschließlich [SpielUiSitzung], nie Transport oder Engine. */
@Composable
fun SpielUiBildschirm(
    ui: SpielUiZustand,
    beiAktion: (SpielInteraktion) -> Unit,
    modifier: Modifier = Modifier,
    interaktionSichtbar: (SpielInteraktion) -> Boolean = { true },
    globaleAktionenSichtbar: Boolean = false,
) {
    val beobachtung = ui.beobachtung
    val karte = beobachtung?.karte
    if (beobachtung == null || karte == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(ui.meldung ?: "Spielstand wird geladen …")
        }
        return
    }
    val katalog = remember(ui.erlaubteAktionen, interaktionSichtbar) {
        SpielInteraktionsKatalog.erstellen(ui.erlaubteAktionen).filter(interaktionSichtbar)
    }
    var auswahl by remember { mutableStateOf<KartenOrt?>(null) }
    val kamera = rememberBetrachtungsTransformationsStatus()
    LaunchedEffect(beobachtung.karte, katalog) {
        // Eine entfernte Belegung darf nicht als lokale Geisterauswahl stehen bleiben.
        if (auswahl != null && katalog.none { (it.bezug as? SpielInteraktionsBezug.KartenOrt)?.ort == auswahl }) {
            auswahl = null
        }
    }
    val kartenAktionen = katalog.filter { it.bezug is SpielInteraktionsBezug.KartenOrt }
    val globaleAktionen = katalog.filter { it.bezug !is SpielInteraktionsBezug.KartenOrt && it.bezug !is SpielInteraktionsBezug.KeineBenutzerInteraktion }
    val kontextAktionen = kartenAktionen.filter {
        (it.bezug as SpielInteraktionsBezug.KartenOrt).ort == auswahl
    }

    Box(modifier.fillMaxSize()) {
        Spielbrett3D(
            modell = karte.zu3DModell(
                spielerReihenfolge = beobachtung.spieler.map { it.id },
                hervorhebung = auswahl,
            ),
            modifier = Modifier.fillMaxSize(),
            betrachtungsStatus = kamera,
            // Kamera/Info/Pinning bleiben immer aktiv; Spielaktionen folgen allein dem Katalog.
            eingabeAktiv = true,
            onDreieckBeruehrt = { treffer ->
                val moeglicheOrte = listOfNotNull(
                    treffer.zuKartenOrt(KartenZielModus.FELD),
                    treffer.zuKartenOrt(KartenZielModus.ECKE),
                    treffer.zuKartenOrt(KartenZielModus.KANTE),
                )
                auswahl = moeglicheOrte.firstOrNull { ort ->
                    kartenAktionen.any { (it.bezug as SpielInteraktionsBezug.KartenOrt).ort == ort }
                } ?: moeglicheOrte.firstOrNull()
            },
        )
        Column(
            modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (kontextAktionen.isNotEmpty()) {
                KartenAktionen("Aktionen am ausgewählten Kartenort", kontextAktionen, beiAktion)
            }
            if (globaleAktionenSichtbar && globaleAktionen.isNotEmpty()) {
                KartenAktionen("Globale Aktionen", globaleAktionen, beiAktion)
            }
            ui.meldung?.let { meldung -> Card(Modifier.fillMaxWidth()) { Text(meldung, Modifier.padding(10.dp)) } }
        }
    }
}

@Composable
private fun KartenAktionen(
    titel: String,
    aktionen: List<SpielInteraktion>,
    beiAktion: (SpielInteraktion) -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(8.dp)) {
            Text(titel)
            aktionen.forEach { interaktion ->
                TextButton(onClick = { beiAktion(interaktion) }) { Text(interaktion.beschriftung) }
            }
        }
    }
}
