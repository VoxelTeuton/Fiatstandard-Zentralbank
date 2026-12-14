package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.*
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rememberSpielIcon
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rohstoffIconPfad
import de.teutonstudio.zentralbank.schnittstelle.theme.*

@Composable
internal fun Kennzahl(name: String, wert: String, art: Rohstoff? = null) {
    HorizontalDivider(color = LocalContentColor.current.copy(alpha = .24f))
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (art != null) Image(rememberSpielIcon(art.rohstoffIconPfad(), 32.dp), null, Modifier.size(32.dp))
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(wert, Modifier.weight(1.1f), textAlign = TextAlign.End,
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
    }
}

@Composable
internal fun KonfliktHinweis(konflikt: PlanKonflikt) {
    Text(konflikt.meldung, color = blattFarben.warnung, fontWeight = FontWeight.Bold)
    if (konflikt.fehlmengen.isNotEmpty()) Text("Es fehlen ${konflikt.fehlmengen.warenText()}.", color = blattFarben.warnung)
    if (konflikt.alternativen.isNotEmpty()) Text("Möglichkeiten prüfen · ${konflikt.alternativen.joinToString()}")
}

@Composable
internal fun PlanDetail(
    plan: PhasenPlan, verlauf: PlanVerlauf, zeilen: List<PlanZeile>, zeile: PlanZeile, beleg: Handelsbeleg?,
    bearbeiten: (String) -> Unit, entfernen: (String) -> Unit, waehlen: (PlanZeile) -> Unit,
) {
    val eintrag = zeile.eintrag
    val titel = zeile.kurzname(beleg, plan.spieler)
    val status = "Schritt ${zeile.nummer}" + if (eintrag.fest) " · Fest im Plan" else ""
    if (beleg != null) {
        var offen by rememberSaveable(beleg.nummer) { mutableStateOf(false) }
        val leistungen = beleg.leistungen()
        UrkundenPapier {
            Text(status, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary)
            Text(titel, style = MaterialTheme.typography.headlineSmall)
            Kennzahl("Vertrag", beleg.nummer)
            leistungen.first().stueckpreis(leistungen.last())?.let { Kennzahl("Je Einheit", it.zuMarkString()) }
            Kennzahl(if (leistungen.last().waren.isEmpty()) "Gesamtpreis" else "Gegenleistung", leistungen.last().text)
            if (beleg.leistung.status == HandelsAngebotStatus.ANGENOMMEN) {
                Text("Beide haben zugestimmt", color = MaterialTheme.colorScheme.primary)
            }
            OutlinedButton(onClick = { offen = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Symbol(Zeichen.Blatt)
                Spacer(Modifier.width(10.dp))
                Text("Urkunde öffnen")
            }
        }
        if (offen) SpielVollbildDialog("Handelsvertrag · ${beleg.nummer}", { offen = false },
            darstellung = Darstellung.DOKUMENT, kontext = "Runde ${beleg.runde} · ${beleg.phase}", rueckweg = "Zum Zugplan") {
            DokumentBereich({ Urkunde(beleg) }) {
                Text("ZUGPLAN   /   $status", color = Gold, style = MaterialTheme.typography.labelLarge)
                Text(titel, style = MaterialTheme.typography.headlineSmall)
                val vorher = if (zeile.nummer == 1) verlauf.anfang
                    else verlauf.nachSchritt[zeilen[zeile.nummer - 2].eintrag.id]
                val danach = verlauf.nachSchritt[eintrag.id]
                if (vorher != null && danach != null) {
                    Text("${plan.spieler.wert} · Bestand vor und nach dem Handel", fontWeight = FontWeight.Bold)
                    if (vorher.geld != danach.geld) Kennzahl("Mark", "${vorher.geld.kurz()} → ${danach.geld.kurz()}")
                    zeile.aenderung?.rohstoffe?.keys?.forEach { art ->
                        Kennzahl(art.zuRohstoffe().str.replaceFirstChar(Char::uppercase),
                            "${vorher.rohstoffe.getOrDefault(art, 0)} → ${danach.rohstoffe.getOrDefault(art, 0)}", art)
                    }
                }
                val erhalten = zeile.aenderung?.rohstoffe?.filterValues { it > 0 }.orEmpty()
                val folge = zeilen.drop(zeile.nummer).firstOrNull { schritt ->
                    schritt.aenderung?.rohstoffe?.any { (art, q) -> art in erhalten && q < 0 } == true
                }
                if (folge != null) {
                    Text("Schritt ${folge.nummer} · ${folge.kurzname(null, plan.spieler)}", style = MaterialTheme.typography.titleMedium)
                    val verbrauch = folge.aenderung?.rohstoffe.orEmpty().filter { (art, q) -> art in erhalten && q < 0 }
                    Text("Verbrauch · ${verbrauch.mapValues { -it.value }.warenText()}")
                    verlauf.ergebnis(plan)?.let { ende ->
                        Text("Mit Plan · ${verbrauch.mapValues { ende.rohstoffe.getOrDefault(it.key, 0) }.warenText()}")
                    }
                    SpielTaste("Schritt ${folge.nummer} im Plan zeigen", Zeichen.Pfeil, Modifier.fillMaxWidth(), betont = true) {
                        offen = false
                        waehlen(folge)
                    }
                }
            }
        }
    } else {
        Text(status, color = Gold, style = MaterialTheme.typography.labelLarge)
        Text(titel, style = MaterialTheme.typography.headlineSmall)
        if (zeile.titel != titel) Text(zeile.titel)
        eintrag.einigungId?.let { Text("Einigung · $it") }
        val kosten = eintrag.aktion?.baukosten().orEmpty()
        if (kosten.isNotEmpty()) {
            Text("Baukosten", fontWeight = FontWeight.Bold)
            kosten.forEach { (art, zahl) -> Kennzahl(art.zuRohstoffe().str.replaceFirstChar(Char::uppercase), "−$zahl", art) }
        }
    }
    if (!eintrag.fest) FlowRow(Modifier.testTag("plan_aktionen:${eintrag.id}")) {
        if (eintrag.einigungId == null) SpielTaste("Bearbeiten", Zeichen.Blatt) { bearbeiten(eintrag.id) }
        SpielTaste(if (eintrag.einigungId == null) "Verwerfen" else "Einigung aufheben", Zeichen.Schliessen) { entfernen(eintrag.id) }
    }
}

@Composable
internal fun AbschlussPruefung(plan: PhasenPlan, ergebnis: PlanBestand?, zurueck: () -> Unit, buchen: () -> Unit) {
    AlertDialog(
        onDismissRequest = zurueck, title = { Text("${plan.phase} abschließen?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Kennzahl("Schritte", plan.eintraege.size.toString())
                Kennzahl("Fest im Plan", plan.eintraege.count { it.fest }.toString())
                ergebnis?.let { Kennzahl("Mit Plan", it.geld.zuMarkString()) }
                Text("Der Abschluss bucht die gesamte Phase. Unterzeichnete Verträge bleiben verbindlich.")
            }
        },
        confirmButton = { SpielTaste("${plan.phase} beenden", Zeichen.Ende, betont = true, beiKlick = buchen) },
        dismissButton = { TextButton(onClick = zurueck) { Text("Weiterplanen") } },
    )
}
