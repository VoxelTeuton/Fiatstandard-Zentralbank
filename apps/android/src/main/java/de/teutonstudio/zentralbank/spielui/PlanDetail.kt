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
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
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
internal fun VerarbeitungAuswahl(gruppe: PlanGruppe, gewaehlt: PlanZeile, waehlen: (PlanZeile) -> Unit) {
    if (gruppe.schritte.size == 1) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (schritt in gruppe.schritte) {
            val aktion = schritt.eintrag.aktion as SpielAktion.VerarbeitungAusfuehren
            val zutat = aktion.zutat?.let { " ${it.zuRohstoffe().str.replaceFirstChar(Char::uppercase)}" }.orEmpty()
            FilterChip(schritt == gewaehlt, { waehlen(schritt) },
                label = { Text("Schritt ${schritt.nummer} · ${aktion.laeufe}×$zutat") },
                colors = FilterChipDefaults.filterChipColors(labelColor = LocalContentColor.current))
        }
    }
}

@Composable
internal fun PlanDetail(
    plan: PhasenPlan, verlauf: PlanVerlauf, zeilen: List<PlanZeile>, zeile: PlanZeile, beleg: Handelsbeleg?,
    bearbeiten: (String) -> Unit, entfernen: (String) -> Unit, waehlen: (PlanZeile) -> Unit,
    senden: (Bereichsauftrag) -> Unit, wlan: Boolean,
) {
    val eintrag = zeile.eintrag
    val titel = zeile.kurzname(beleg, plan.spieler)
    val status = "Schritt ${zeile.nummer}" + when {
        eintrag.fest -> " · Fest im Plan"
        !zeile.geplant -> " · Ungeplant"
        else -> ""
    }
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
                Text("Vorschau · Erst der Zugabschluss bucht den Handel.", style = MaterialTheme.typography.bodyMedium)
                val vorher = if (zeile.nummer == 1) verlauf.anfang
                    else verlauf.nachSchritt[plan.eintraege[zeile.nummer - 2].id]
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
                val folge = zeilen.firstOrNull { schritt ->
                    schritt.nummer > zeile.nummer && schritt.aenderung?.rohstoffe?.any { (art, q) -> art in erhalten && q < 0 } == true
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
    val vertrag = verlauf.vertraege.firstOrNull { it.schritt == eintrag.id }
    if (vertrag != null) Rueckabwicklung(plan, vertrag, wlan, senden)
    if (!eintrag.fest) FlowRow(Modifier.testTag("plan_aktionen:${eintrag.id}")) {
        val geschuetzt = eintrag.id in verlauf.geschuetzt
        if (zeile.ohneVersorgung) {
            SpielTaste("Standort versorgen", Zeichen.Pruefen) { senden(planAuftrag(true, zeile.zone)) }
        } else if (plan.phase == ZugPhase.Zug && eintrag.einigungId == null) {
            SpielTaste(if (zeile.geplant) "Ausplanen" else "Einplanen", Zeichen.Pruefen) {
                senden(planAuftrag(!zeile.geplant, schritte = setOf(eintrag.id)))
            }
        }
        if (eintrag.einigungId == null) SpielTaste(if (geschuetzt) "Verbindung ersetzen" else "Bearbeiten", Zeichen.Blatt) { bearbeiten(eintrag.id) }
        SpielTaste(if (geschuetzt) "Verbindung entfernen" else if (eintrag.einigungId == null) "Verwerfen" else "Einigung aufheben", Zeichen.Schliessen) { entfernen(eintrag.id) }
    }
}

@Composable
internal fun AbschlussPruefung(plan: PhasenPlan, verlauf: PlanVerlauf?, zurueck: () -> Unit, buchen: () -> Unit) {
    SpielHinweis(
        onDismissRequest = zurueck, title = { Text("${plan.phase} abschließen?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val geplant = plan.eintraege.count { e -> e.geplant && !(e.aktion is SpielAktion.VerarbeitungAusfuehren &&
                    verlauf?.bereiche.orEmpty().any { it.zonen[e.id] in plan.unversorgt }) }
                Kennzahl("Geplante Schritte", geplant.toString())
                if (geplant < plan.eintraege.size) Kennzahl("Ungeplant", (plan.eintraege.size - geplant).toString())
                if (plan.unversorgt.isNotEmpty()) Kennzahl("Nicht versorgte Standorte", plan.unversorgt.size.toString())
                Kennzahl("Fest im Plan", plan.eintraege.count { it.fest }.toString())
                if (verlauf != null && verlauf.bereiche.size > 1) {
                    Kennzahl("Reichskonto", verlauf.bereiche.first().ende.geld.zuMarkString())
                    verlauf.bereiche.forEach { Kennzahl(it.name, it.ende.rohstoffe.warenText().ifEmpty { "0" }) }
                } else verlauf?.ergebnis(plan)?.let { ende ->
                    Kennzahl("Mit Plan", ende.geld.zuMarkString())
                    Rohstoff.entries.forEach { art ->
                        val vorher = verlauf.anfang.rohstoffe.getOrDefault(art, 0)
                        val nachher = ende.rohstoffe.getOrDefault(art, 0)
                        if (vorher != nachher) Kennzahl(art.zuRohstoffe().str, "$vorher → $nachher", art)
                    }
                }
                Text("Der Abschluss bucht alle geplanten Schritte. Ausgegraute Zeilen entfallen.")
                if (plan.rueckabwicklungen.any { !it.fertig }) Text("Ohne Gegenzeichnung bleibt der ursprüngliche Vertrag verbindlich.")
            }
        },
        confirmButton = { SpielTaste("${plan.phase} beenden", Zeichen.Ende, betont = true, beiKlick = buchen) },
        dismissButton = { TextButton(onClick = zurueck) { Text("Weiterplanen") } },
    )
}
