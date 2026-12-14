package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.*
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.zeigeRohstoff
import de.teutonstudio.zentralbank.schnittstelle.theme.*

internal enum class PlanFilter(val titel: String, val zeichen: Zeichen) {
    ALLE("Alle", Zeichen.Pruefen),
    WIRTSCHAFT("Wirtschaftlich", Zeichen.Finanzen),
    MILITAER("Militärisch", Zeichen.Schild),
}

internal fun PlanEintrag.kategorie() = when (aktion) {
    is SpielAktion.KriegsEinheitBauen, is SpielAktion.KriegsEinheitEinsetzen,
    is SpielAktion.KriegsEinheitBewegen, is SpielAktion.KriegsEinheitenBewegen,
    is SpielAktion.KriegErklaeren, is SpielAktion.KriegsAllianzBeitreten,
    is SpielAktion.KriegKapitulieren, is SpielAktion.FriedensvertragAnnehmen,
    is SpielAktion.UnabhaengigenFriedenSchliessen, is SpielAktion.Offshore.BohrinselUeberfallen,
    is SpielAktion.LagerAktion.Pluendern -> PlanFilter.MILITAER
    else -> PlanFilter.WIRTSCHAFT
}

internal fun PlanBestand.differenz(vorher: PlanBestand) = PlanBestand(
    geld - vorher.geld,
    Rohstoff.entries.associateWith { rohstoffe.getOrDefault(it, 0) - vorher.rohstoffe.getOrDefault(it, 0) }
        .filterValues { it != 0 },
)

internal data class PlanZeile(val nummer: Int, val eintrag: PlanEintrag, val aenderung: PlanBestand?) {
    val titel get() = eintrag.aktion?.let(::planAktionsText) ?: "Anleihe handeln"
}

/** Erst die Folge auswerten, dann filtern, damit ausgeblendete Schritte keine Summen verfälschen. */
internal fun planZeilen(plan: PhasenPlan, verlauf: PlanVerlauf): List<PlanZeile> {
    var vorher = verlauf.anfang
    return plan.eintraege.mapIndexed { index, eintrag ->
        val nachher = verlauf.nachSchritt[eintrag.id]
        val delta = nachher?.differenz(vorher)
        if (nachher != null) vorher = nachher
        PlanZeile(index + 1, eintrag, delta)
    }
}

internal fun betroffeneRohstoffe(zeilen: List<PlanZeile>) =
    Rohstoff.entries.filter { art -> zeilen.any { it.aenderung?.rohstoffe?.containsKey(art) == true } }

@Composable
internal fun PlanTabelle(
    plan: PhasenPlan,
    verlauf: PlanVerlauf,
    belege: List<Handelsbeleg>,
    konflikte: List<PlanKonflikt>,
    sperre: String?,
    bearbeiten: (String) -> Unit,
    entfernen: (String) -> Unit,
    zuruecksetzen: () -> Unit,
    abschliessen: () -> Unit,
    schliessen: () -> Unit,
) {
    val zeilen = remember(plan, verlauf) { planZeilen(plan, verlauf) }
    var filter by rememberSaveable { mutableStateOf(PlanFilter.ALLE) }
    var alleWerte by rememberSaveable { mutableStateOf(false) }
    var auswahl by rememberSaveable { mutableStateOf<String?>(null) }
    val sichtbar = remember(zeilen, filter) { zeilen.filter { filter == PlanFilter.ALLE || it.eintrag.kategorie() == filter } }
    val gewaehlt = remember(sichtbar, auswahl) { sichtbar.find { it.eintrag.id == auswahl } ?: sichtbar.firstOrNull() }
    val spalten = remember(zeilen, alleWerte) { if (alleWerte) Rohstoff.entries else betroffeneRohstoffe(zeilen) }
    val ergebnis = verlauf.nachSchritt.values.lastOrNull() ?: verlauf.anfang
    var bestaetigen by remember(plan) { mutableStateOf(false) }
    val erlaubt = konflikte.isEmpty() && sperre == null
    val tabelle: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier.padding(12.dp)) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PlanFilter.entries.forEach { option ->
                    val anzahl = remember(zeilen, option) { zeilen.count { option == PlanFilter.ALLE || it.eintrag.kategorie() == option } }
                    FilterChip(filter == option, { filter = option },
                        label = { Text("${option.titel} · $anzahl") }, leadingIcon = { Symbol(option.zeichen, 17.dp) })
                }
                TextButton(onClick = { alleWerte = !alleWerte }) { Text(if (alleWerte) "Nur Änderungen" else "Alle Werte") }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val breite = maxOf(maxWidth, minOf(maxWidth * .5f, 400.dp).coerceAtLeast(190.dp) + 86.dp * (spalten.size + 1))
                Column(Modifier.horizontalScroll(rememberScrollState()).width(breite).fillMaxHeight()) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Planschritt", Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.titleMedium)
                        Spaltentitel(null)
                        spalten.forEach { Spaltentitel(it) }
                    }
                    HorizontalDivider()
                    LazyColumn(Modifier.fillMaxWidth().testTag("phasenplanung_liste")) {
                        item("start") { Bestandszeile("Phasenbeginn", verlauf.anfang, spalten) }
                        if (sichtbar.isEmpty()) item("leer") {
                            Text(if (zeilen.isEmpty()) "Noch keine Aktionen geplant." else "Keine Schritte in dieser Kategorie.",
                                Modifier.padding(12.dp))
                        }
                        items(sichtbar, key = { "schritt:${it.eintrag.id}" }) { zeile ->
                            val aktiv = zeile == gewaehlt
                            Bestandszeile("${zeile.nummer}. ${zeile.titel}", zeile.aenderung, spalten,
                                Modifier.background(if (aktiv) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
                                    .semantics { selected = aktiv }.clickable(role = Role.Button) { auswahl = zeile.eintrag.id },
                                delta = true, hinweis = zeile.eintrag.einigungId?.let {
                                    if (zeile.eintrag.fest) "Fest im Plan · $it" else "Einigung · $it"
                                })
                        }
                        item("ende") {
                            Bestandszeile("Mit Plan", ergebnis, spalten, Modifier.background(MaterialTheme.colorScheme.primaryContainer))
                            if (filter != PlanFilter.ALLE) Text("Anfang und Ergebnis umfassen alle Schritte.", Modifier.padding(10.dp))
                        }
                        items(konflikte) { konflikt ->
                            Column(Modifier.padding(10.dp)) {
                                Text(konflikt.meldung, color = MaterialTheme.colorScheme.error)
                                if (konflikt.fehlmengen.isNotEmpty()) Text("Es fehlen ${konflikt.fehlmengen.warenText()}")
                                konflikt.alternativen.forEach { Text(it) }
                            }
                        }
                        item("verwerfen") {
                            TextButton(onClick = zuruecksetzen, enabled = plan.eintraege.any { !it.fest }) {
                                Text("Freie Schritte verwerfen")
                            }
                        }
                    }
                }
            }
        }
    }

    val details: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier.background(Tafelgruen).verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (gewaehlt != null) {
                val eintrag = gewaehlt.eintrag
                UrkundenPapier {
                    Text(if (eintrag.fest) "FEST IM PLAN" else "SCHRITT ${gewaehlt.nummer}", style = MaterialTheme.typography.labelMedium)
                    Text(gewaehlt.titel, style = MaterialTheme.typography.titleLarge)
                    eintrag.aktion?.baukosten()?.takeIf { it.isNotEmpty() }?.let { Text("Baukosten · ${it.warenText()}") }
                    eintrag.einigungId?.let { id ->
                        Text("Einigung · $id")
                        belege.firstOrNull { it.nummer == id }?.let { BelegVerweis(it) }
                    }
                    if (!eintrag.fest) FlowRow(Modifier.testTag("plan_aktionen:${eintrag.id}")) {
                        if (eintrag.einigungId == null) TextButton(onClick = { bearbeiten(eintrag.id) }) { Text("Bearbeiten") }
                        TextButton(onClick = { entfernen(eintrag.id) }) {
                            Text(if (eintrag.einigungId == null) "Verwerfen" else "Einigung aufheben")
                        }
                    }
                }
            }
            Text(sperre ?: if (konflikte.isEmpty()) "Beim Abschluss wird die gesamte Phase gebucht."
                else "Vor dem Abschluss müssen alle Konflikte gelöst sein.", color = Elfenbein,
                style = MaterialTheme.typography.bodyMedium)
            SpielTaste("Abschluss prüfen", Zeichen.Pruefen, Modifier.fillMaxWidth(), betont = true, aktiv = erlaubt) {
                bestaetigen = true
            }
            SpielTaste("Weiterplanen", Zeichen.Zurueck, Modifier.fillMaxWidth(), beiKlick = schliessen)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 820.dp || (maxWidth >= 620.dp && maxHeight < 440.dp)) Row(Modifier.fillMaxSize()) {
            tabelle(Modifier.weight(1f).fillMaxHeight())
            details(Modifier.width(minOf(338.dp, this@BoxWithConstraints.maxWidth * .43f)).fillMaxHeight())
        } else Column(Modifier.fillMaxSize()) {
            tabelle(Modifier.fillMaxWidth().weight(1.35f))
            details(Modifier.fillMaxWidth().weight(1f))
        }
    }
    if (bestaetigen && erlaubt) AlertDialog(
        onDismissRequest = { bestaetigen = false }, title = { Text("${plan.phase} abschließen?") },
        text = { Text("Alle ${zeilen.size} Planschritte werden gebucht. Unterzeichnete Verträge bleiben verbindlich.") },
        confirmButton = { Button(onClick = { bestaetigen = false; schliessen(); abschliessen() }) { Text("${plan.phase} beenden") } },
        dismissButton = { TextButton(onClick = { bestaetigen = false }) { Text("Weiterplanen") } },
    )
}

@Composable
private fun Spaltentitel(art: Rohstoff?) {
    Column(Modifier.width(86.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (art == null) MarkSymbol() else Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
            zeigeRohstoff(art.zuRohstoffe(), iconSize = 21.dp, text = false)
        }
        Text(art?.zuRohstoffe()?.str?.replaceFirstChar(Char::uppercase) ?: "Mark", style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun Bestandszeile(
    titel: String, werte: PlanBestand?, spalten: List<Rohstoff>, modifier: Modifier = Modifier,
    delta: Boolean = false, hinweis: String? = null,
) {
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(titel, style = MaterialTheme.typography.titleSmall)
            if (hinweis != null) Text(hinweis, style = MaterialTheme.typography.labelSmall)
        }
        Wert(werte?.geld?.zuMarkString()?.removeSuffix(" ℳ")?.removeSuffix(",00"), delta)
        spalten.forEach { Wert(werte?.rohstoffe?.getOrDefault(it, 0)?.toString(), delta) }
    }
    HorizontalDivider()
}

@Composable
private fun Wert(zahl: String?, delta: Boolean) {
    val text = when {
        zahl == null || delta && zahl == "0" -> "–"
        delta && !zahl.startsWith("-") -> "+$zahl"
        else -> zahl
    }
    Text(text, Modifier.width(86.dp), textAlign = TextAlign.Center, fontWeight = FontWeight.Medium,
        style = MaterialTheme.typography.bodyMedium, color = when {
            text.startsWith("-") -> MaterialTheme.colorScheme.error
            text.startsWith("+") -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurface
        })
}
