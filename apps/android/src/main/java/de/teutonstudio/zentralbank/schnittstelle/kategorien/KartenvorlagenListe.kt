package de.teutonstudio.zentralbank.schnittstelle.kategorien

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import de.teutonstudio.zentralbank.schnittstelle.theme.SpielHinweis
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.daten.karten.KartenEintrag
import de.teutonstudio.zentralbank.daten.karten.KartenQuelle
import de.teutonstudio.zentralbank.fachlogik.generierung.KartenFamilie
import de.teutonstudio.zentralbank.fachlogik.generierung.KartenKatalog

internal data class KartenOrdner(
    val schluessel: String,
    val titel: String,
    val familie: KartenFamilie?,
    val eintraege: List<KartenEintrag>,
)

internal fun gruppiereKartenvorlagen(eintraege: List<KartenEintrag>): List<KartenOrdner> =
    eintraege.groupBy { eintrag ->
        val familie = if (eintrag.quelle == KartenQuelle.VORLAGE)
            KartenKatalog.familie(eintrag.vorlage.id) else null
        familie?.id ?: "${eintrag.quelle}:${eintrag.vorlage.id}"
    }.map { (schluessel, inhalt) ->
        val familie = if (inhalt.first().quelle == KartenQuelle.VORLAGE)
            KartenKatalog.familie(inhalt.first().vorlage.id) else null
        KartenOrdner(schluessel, familie?.titel ?: inhalt.first().vorlage.name,
            familie, inhalt.sortedBy { it.vorlage.hexagon.radius })
    }.sortedWith(compareBy<KartenOrdner> { if (it.familie != null) 0 else 1 }
        .thenBy { KartenKatalog.familien.indexOf(it.familie).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE }
        .thenBy { it.titel })

/** Gemeinsame Ordnerauswahl für lokale Partien, WLAN/Server und Kartenverwaltung. */
@Composable
internal fun KartenvorlagenListe(
    eintraege: List<KartenEintrag>,
    ausgewaehlteId: String?,
    beiAuswahl: (KartenEintrag) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ordner = remember(eintraege) { gruppiereKartenvorlagen(eintraege) }
    var geoeffnet by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(ordner, key = { it.schluessel }) { gruppe ->
            val ausgewaehlt = gruppe.eintraege.firstOrNull { it.vorlage.id == ausgewaehlteId }
            Card(
                onClick = {
                    if (gruppe.familie != null) geoeffnet = gruppe.schluessel
                    else beiAuswahl(gruppe.eintraege.single())
                },
                modifier = Modifier.fillMaxWidth(),
                colors = if (ausgewaehlt != null) CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                ) else CardDefaults.cardColors(),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(gruppe.titel, style = MaterialTheme.typography.titleMedium)
                    Text(if (gruppe.familie != null)
                        "Vorlagenordner · ${gruppe.eintraege.size} Auflösungen ›" else "Eigene Karte",
                        style = MaterialTheme.typography.labelMedium)
                    ausgewaehlt?.let {
                        Text("Gewählt: ${KartenKatalog.aufloesung(it.vorlage.id)?.titel ?: it.vorlage.name}",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
    ordner.firstOrNull { it.schluessel == geoeffnet }?.let { gruppe ->
        SpielHinweis(
            onDismissRequest = { geoeffnet = null },
            title = { Text("${gruppe.titel} · Auflösung") },
            text = {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Text(gruppe.familie?.beschreibung.orEmpty())
                        Text("Alle Auflösungen erlauben 3–7 Spieler. Die Empfehlung berücksichtigt " +
                            "den verfügbaren Raum; größere Karten bedeuten längere Wege und Partien.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    items(gruppe.eintraege, key = { it.vorlage.id }) { eintrag ->
                        val karte = eintrag.vorlage
                        val stufe = KartenKatalog.aufloesung(karte.id)
                        Card(
                            onClick = { beiAuswahl(eintrag); geoeffnet = null },
                            modifier = Modifier.fillMaxWidth(),
                            colors = if (karte.id == ausgewaehlteId) CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                            ) else CardDefaults.cardColors(),
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text(stufe?.titel ?: karte.name, style = MaterialTheme.typography.titleMedium)
                                Text(stufe?.empfehlung.orEmpty(), style = MaterialTheme.typography.labelLarge)
                                Text("Radius ${karte.hexagon.radius} · ${karte.hexagon.anzahlFelder} Dreiecke · " +
                                    "${karte.gelaendefelder.size} Landfelder", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    item { Text(gruppe.familie?.quelle.orEmpty(), style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = { TextButton(onClick = { geoeffnet = null }) { Text("Schließen") } },
        )
    }
}
