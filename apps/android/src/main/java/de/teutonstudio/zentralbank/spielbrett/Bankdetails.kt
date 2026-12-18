package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import de.teutonstudio.zentralbank.schnittstelle.theme.SpielHinweis
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung.Bankangebot
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.AnleiheBeobachtung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.Basispunkte
import de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld
import de.teutonstudio.zentralbank.fachlogik.modell.KontoId
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.spielui.SpielUiReferenz
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class Bankdetails(
    val namen: Map<SpielerId, String>,
    val anschluesse: List<Bankangebot>?,
    val anleihen: List<AnleiheBeobachtung>,
)

internal fun SpielZustand.bankdetails(feld: KartenFeld) = Bankdetails(
    namen = spieler.associate { it.id to it.name },
    anschluesse = AnleihenAuswertung.alleBankangebote(this).filter { it.standort == feld },
    anleihen = anleiheBankstandorte.filterValues { it == feld }.keys.sortedBy { it.wert }
        .map { BeobachtungsAuswertung.anleihe(this, anleihen.getValue(it)) },
)

internal fun SpielBeobachtung.bankdetails(feld: KartenFeld) = Bankdetails(
    namen = spieler.associate { it.id to it.name },
    anschluesse = bankangebote?.filter { it.standort == feld },
    anleihen = spieler.flatMap { it.offeneEigeneAnleihen }
        .filter { it.glaeubiger == KontoId.Bank && it.bankstandort == feld }.sortedBy { it.id.wert },
)

/** Erst beim Öffnen die Netze auswerten. Ein neuer Spielstand aktualisiert die offene Filiale. */
@Composable
internal fun rememberBankauswahl(
    quelle: Any,
    register: (() -> Unit)?,
    laden: (KartenFeld) -> Bankdetails,
): (KartenFeld) -> Unit {
    var auswahl by remember { mutableStateOf<KartenFeld?>(null) }
    auswahl?.let { feld ->
        val details by key(feld, SpielUiReferenz(quelle)) {
            produceState<Bankdetails?>(null) {
                value = withContext(Dispatchers.Default) { laden(feld) }
            }
        }
        SpielHinweis(
            onDismissRequest = { auswahl = null },
            title = { Text("Geschäftsbank") },
            text = { details?.let { Bankinhalt(it) } ?: Text("Bankdaten werden geladen …") },
            confirmButton = { TextButton(onClick = { auswahl = null }) { Text("Schließen") } },
            dismissButton = {
                if (register != null) TextButton(onClick = { auswahl = null; register() }) { Text("Anleihenregister") }
            },
        )
    }
    return remember { { feld -> auswahl = feld } }
}

@Composable
private fun Bankinhalt(details: Bankdetails) {
    val belegt = details.anleihen.size
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (details.anschluesse.isNullOrEmpty()) {
            val unbekannt = details.anschluesse == null
            Text(if (unbekannt) "Anschluss vom Host nicht übermittelt" else "Kein aktiver Anschluss")
            Text("Halteslots · $belegt belegt · " + if (unbekannt) "frei unbekannt" else "0 frei")
            Text("Maximale Laufzeit · " + if (unbekannt) "unbekannt" else "kein Neukauf")
        }
        details.anschluesse.orEmpty().forEachIndexed { index, angebot ->
            if (index > 0) HorizontalDivider()
            val ort = angebot.anschluss?.let { "${it.typ.anzeigeName()} (${it.position.x}, ${it.position.y})" }
                ?: "Nur Gleisanschluss"
            Text("$ort · ${details.namen.getValue(angebot.spieler)}", style = MaterialTheme.typography.titleMedium)
            Text("Halteslots · $belegt belegt · ${angebot.frei} frei")
            Text("Maximale Laufzeit · ${angebot.maxLaufzeit} Runden")
        }
        HorizontalDivider()
        Text("Gehaltene Anleihen ($belegt)", style = MaterialTheme.typography.titleMedium)
        if (belegt == 0) Text("Diese Geschäftsbank hält derzeit keine Anleihen.")
        details.anleihen.forEach { papier ->
            Column {
                Text("${details.namen.getValue(papier.emittent)} · ${papier.id.wert}",
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                val zins = papier.zinsbetrag?.zuMarkString() ?: Basispunkte(papier.zinsBasispunkte).zuProzentString()
                Text("${papier.nennwert.zuMarkString()} · $zins Zins · fällig in Runde ${papier.faelligkeitsRunde}")
            }
        }
    }
}
