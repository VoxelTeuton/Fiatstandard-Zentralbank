package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.auswertung.AussenhandelsAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.*
import de.teutonstudio.zentralbank.schnittstelle.theme.*
import kotlinx.coroutines.launch

internal data class Preiszeile(
    val eintrag: KatalogEintrag,
    val bedarf: Map<Rohstoff, Int>,
    val markt: Geld?,
    val import: Geld?,
    val export: Geld?,
)

internal enum class Preisgruppe(val titel: String, val bereich: KatalogBereich) {
    WAREN("Rohstoffe", KatalogBereich.ROHSTOFFE),
    GEBAEUDE("Gebäude", KatalogBereich.WIRTSCHAFT),
    INFRASTRUKTUR("Infrastruktur", KatalogBereich.INFRASTRUKTUR),
    TRUPPEN("Truppen", KatalogBereich.MILITAER),
}

/** Jede Zeile ist eine eigenständige Anfrage. Der Mengenaufschlag gilt pro Ware und Richtung. */
internal fun preisliste(
    preise: Map<Rohstoff, Geld>, hafenpunkte: Int, mengen: Handelsmengen,
): Map<Preisgruppe, List<Preiszeile>> = Preisgruppe.entries.associateWith { gruppe ->
    gruppe.bereich.eintraege().mapNotNull { eintrag ->
        if (gruppe == Preisgruppe.TRUPPEN && eintrag.truppentyp == null) return@mapNotNull null
        val bedarf = if (gruppe == Preisgruppe.WAREN) mapOf(Rohstoff.valueOf(eintrag.id) to 1)
            else eintrag.rohstoffe.singleOrNull { it.art == KatalogRohstoffArt.BAU }?.mengen.orEmpty()
        fun gesamt(art: AussenhandelsArt?): Geld? {
            if (art != null && hafenpunkte == 0) return null
            var summe = Geld.NULL
            for ((ware, anzahl) in bedarf) {
                val preis = preise[ware]?.takeIf { it > Geld.NULL } ?: return null
                summe += if (art == null) preis * anzahl else AussenhandelsAuswertung.gesamtpreis(
                    preis, anzahl, hafenpunkte, art,
                    AussenhandelsAuswertung.bisher(mengen, ware, art),
                )
            }
            return summe
        }
        Preiszeile(eintrag, bedarf, gesamt(null), gesamt(AussenhandelsArt.IMPORT), gesamt(AussenhandelsArt.EXPORT))
    }
}

@Composable
internal fun Preise(
    preise: Map<Rohstoff, Geld>, punkte: Int, mengen: Handelsmengen, name: String?,
) {
    val gruppen = remember(preise, punkte, mengen) { preisliste(preise, punkte, mengen) }
    val liste = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val anfang = gruppen.values.runningFold(0) { start, zeilen -> start + 1 + zeilen.size }
    val aktiv by remember(liste, anfang) {
        derivedStateOf { anfang.indexOfLast { it <= liste.firstVisibleItemIndex } }
    }
    BlattBereich {
        Leseblatt(Modifier.align(Alignment.TopCenter).widthIn(max = 1120.dp).fillMaxWidth()) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val eng = maxWidth < 630.dp * LocalDensity.current.fontScale
                Column {
                    androidx.compose.foundation.lazy.LazyRow(Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(Preisgruppe.entries) { gruppe ->
                            FilterChip(aktiv == gruppe.ordinal, {
                                scope.launch { liste.scrollToItem(anfang[gruppe.ordinal]) }
                            }, label = { Text(gruppe.titel) })
                        }
                    }
                    val hafen = when (punkte) {
                        0 -> "Kein freier, versorgter Seehafen · Außenhandel gesperrt"
                        1 -> "1 Hafenpunkt"
                        else -> "$punkte Hafenpunkte"
                    }
                    Text(listOfNotNull(name, hafen).joinToString(" · "), Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.labelLarge)
                    if (!eng) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text("Ware oder Baukosten", Modifier.weight(2.2f), fontWeight = FontWeight.Bold)
                        for (titel in listOf("Markt", "Import", "Export"))
                            Text(titel, Modifier.weight(1f), textAlign = TextAlign.End, fontWeight = FontWeight.Bold)
                    }
                    LazyColumn(Modifier.weight(1f, fill = false).testTag("preisliste"), state = liste) {
                        for ((gruppe, zeilen) in gruppen) {
                            item(key = gruppe.name) {
                                Surface(color = blattFarben.auswahl, contentColor = blattFarben.text) {
                                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                                        Text(gruppe.titel, style = MaterialTheme.typography.titleLarge)
                                        Text(if (gruppe == Preisgruppe.WAREN)
                                            "Preise je Stück in Mark. Ein Strich zeigt, dass kein Preis verfügbar ist."
                                        else "Marktwert, Importkosten und Exporterlös aller benötigten Rohstoffe.",
                                            style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                            items(zeilen, key = { it.eintrag.id }) { zeile ->
                                PreisZeile(zeile, eng, gruppe == Preisgruppe.WAREN)
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreisZeile(zeile: Preiszeile, eng: Boolean, ware: Boolean) {
    val artikel: @Composable (Modifier) -> Unit = { platz ->
        Row(platz, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KatalogSymbol(zeile.eintrag, 38.dp)
            Column {
                Text(zeile.eintrag.titel, style = MaterialTheme.typography.titleMedium)
                if (!ware) Text(when {
                    zeile.bedarf.isEmpty() -> "Kostenfrei in Runde 0"
                    else -> (if (zeile.eintrag.id in listOf("GROSSHAFEN", "GROSSBAHNHOF")) "Aufwertung · " else "") +
                        zeile.bedarf.entries.joinToString(" · ") { (art, n) -> "$n ${rohstoffZiele.getValue(art).eintrag.titel}" }
                }, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    val werte: @Composable RowScope.() -> Unit = {
        for ((titel, wert) in listOf("Markt" to zeile.markt, "Import" to zeile.import, "Export" to zeile.export)) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                if (eng) Text(titel, style = MaterialTheme.typography.labelSmall)
                Text(wert?.zuMarkString() ?: "–", textAlign = TextAlign.End,
                    style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"))
            }
        }
    }
    val platz = Modifier.fillMaxWidth().testTag("preis:${zeile.eintrag.id}").padding(horizontal = 16.dp, vertical = 9.dp)
    if (eng) Column(platz, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        artikel(Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), content = werte)
    } else Row(platz, verticalAlignment = Alignment.CenterVertically) {
        artikel(Modifier.weight(2.2f))
        werte()
    }
}
