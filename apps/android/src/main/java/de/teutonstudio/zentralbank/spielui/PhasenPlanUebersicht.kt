package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.planung.baukosten
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.fachlogik.modell.Handelsbeleg
import de.teutonstudio.zentralbank.schnittstelle.theme.Leseblatt
import de.teutonstudio.zentralbank.schnittstelle.theme.SpielTaste
import de.teutonstudio.zentralbank.schnittstelle.theme.Zeichen
import de.teutonstudio.zentralbank.fachlogik.planung.*

/** Gemeinsame Übersicht für lokale Partie und WLAN; Schließen verändert keinen Entwurf. */
@Composable
fun PhasenPlanUebersicht(
    plan: PhasenPlan,
    konflikte: List<PlanKonflikt>,
    beiAendern: (String, SpielAktion?) -> Unit,
    beiZuruecksetzen: () -> Unit,
    beiAbschluss: () -> Unit,
    beiAlternativen: (String, (List<SpielAktion>) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    beiLegacyPreisAendern: (String, de.teutonstudio.zentralbank.fachlogik.modell.Geld) -> Unit = { _, _ -> },
    abschlussSperre: String? = null,
    runde: Int? = null,
    verlauf: PlanVerlauf? = null,
    belege: List<Handelsbeleg> = emptyList(),
    angebote: (@Composable () -> Unit)? = null,
) {
    var offen by rememberSaveable(plan.spieler.wert, plan.zugId, plan.phase) { mutableStateOf(false) }
    var bearbeiten by remember(plan.spieler, plan.zugId, plan.phase) { mutableStateOf<String?>(null) }
    val bearbeiteterEintrag = remember(plan.eintraege, bearbeiten) { plan.eintraege.firstOrNull { it.id == bearbeiten } }
    val alternativen = rememberPlanAlternativen(plan, bearbeiten, beiAlternativen).value
    LaunchedEffect(bearbeiten, bearbeiteterEintrag) {
        if (bearbeiten != null && bearbeiteterEintrag == null) bearbeiten = null
    }
    val phase = if (plan.phase == ZugPhase.Prozug) "Prozug" else "Epizug"
    val kontext = listOfNotNull(plan.spieler.wert, runde?.let { "Runde $it" }, phase).joinToString(" · ")
    if (verlauf != null) {
        val zusatz = if (konflikte.isEmpty()) "" else " · ${konflikte.size} Konflikte"
        SpielTaste("Zugplan (${plan.eintraege.size})$zusatz", Zeichen.Pruefen, modifier) { offen = true }
        if (offen) SpielVollbildDialog("Zugplan", { offen = false }, darstellung = Darstellung.TABELLE,
            kontext = kontext, rueckweg = "Weiterplanen") {
            PlanTabelle(plan, verlauf, belege, konflikte, abschlussSperre,
                angebote = angebote, bearbeiten = { bearbeiten = it }, entfernen = { beiAendern(it, null) },
                zuruecksetzen = beiZuruecksetzen, abschliessen = beiAbschluss, schliessen = { offen = false })
        }
    } else Column(modifier = modifier.padding(8.dp)) {
        Text("$phase · Planungsvorschau", style = MaterialTheme.typography.labelLarge)
        TextButton(onClick = { offen = !offen }) {
            val beschriftung = "Planung ansehen"
            Text("$beschriftung (${plan.eintraege.size})" + if (konflikte.isEmpty()) "" else " · Konflikte")
        }
    }
    if (offen && verlauf == null) {
        val zeilen = remember(plan.eintraege, konflikte) { planUebersichtZeilen(plan.eintraege, konflikte) }
        val inhalt: @Composable () -> Unit = {
            LazyColumn(Modifier.fillMaxWidth().padding(16.dp)
                .testTag("phasenplanung_liste"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "hinweis") {
                    Text("Für diese Planung liegen keine Zwischenstände vor. Unterzeichnete Verträge bleiben fest.")
                    if (plan.phase == ZugPhase.Prozug) Text("Automatischer Abbau und Pflichtberechnungen sind Teil der Vorschau.")
                    if (plan.eintraege.isEmpty()) Text("Noch keine Aktionen geplant.")
                    abschlussSperre?.let {
                        Text(it, color = MaterialTheme.colorScheme.error)
                        angebote?.invoke()
                    }
                }
                items(zeilen, key = { it.schluessel }, contentType = { it::class }) { zeile ->
                    when (zeile) {
                        is PlanUebersichtZeile.Schritt -> Column {
                            val eintrag = zeile.eintrag
                            HorizontalDivider()
                            Text("${zeile.nummer}. ${eintrag.aktion?.let(::planAktionsText) ?: "Anleihe handeln"}")
                            eintrag.aktion?.baukosten()?.takeIf { it.isNotEmpty() }?.let { Text("Kosten · ${it.warenText()}") }
                            val beleg = belege.find { it.nummer == eintrag.einigungId &&
                                (it.leistung.anbieter == plan.spieler || it.kaeuferOderPartner == plan.spieler) }
                            if (eintrag.einigungId != null) Text("${eintrag.einigungId} · ${if (eintrag.fest) "fest" else "Einigung"} · Buchung beim Abschluss")
                            if (beleg != null) {
                                var lesen by rememberSaveable(beleg.nummer) { mutableStateOf(false) }
                                TextButton(onClick = { lesen = true }) { Text("Urkunde öffnen") }
                                if (lesen) SpielVollbildDialog("Handelsvertrag · ${beleg.nummer}", { lesen = false },
                                    darstellung = Darstellung.DOKUMENT, rueckweg = "Zum Zugplan") {
                                    DokumentBereich({ Urkunde(beleg) }) { Text("Zugplan · Schritt ${zeile.nummer}") }
                                }
                            }
                        }
                        is PlanUebersichtZeile.Konflikt -> KonfliktHinweis(zeile.konflikt)
                        is PlanUebersichtZeile.Aktionen -> if (!zeile.eintrag.fest) Row(Modifier.testTag("plan_aktionen:${zeile.eintrag.id}")) {
                            val eintrag = zeile.eintrag
                            if (eintrag.einigungId == null) TextButton(onClick = {
                                bearbeiten = eintrag.id
                            }) { Text("Bearbeiten") }
                            if (!eintrag.fest) TextButton(onClick = { beiAendern(eintrag.id, null) }) {
                                Text(if (eintrag.einigungId == null) "Verwerfen" else "Einigung aufheben")
                            }
                        }
                    }
                }
                item(key = "zuruecksetzen") {
                    TextButton(onClick = beiZuruecksetzen, enabled = plan.eintraege.any { !it.fest }) { Text("Freie Schritte verwerfen") }
                }
            }
        }
        var pruefen by remember(plan) { mutableStateOf(false) }
        val erlaubt = konflikte.isEmpty() && abschlussSperre == null
        SpielVollbildDialog("$phase planen", { offen = false }, darstellung = Darstellung.TABELLE,
            kontext = kontext, rueckweg = "Weiterplanen") {
            BlattBereich { mass ->
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(mass.rand)) {
                    Leseblatt(Modifier.weight(1f, fill = false)) { inhalt() }
                    SpielTaste("Abschluss prüfen", Zeichen.Ende, Modifier.fillMaxWidth(), betont = true, aktiv = erlaubt) { pruefen = true }
                }
            }
        }
        if (pruefen && erlaubt) AbschlussPruefung(plan, null, { pruefen = false }) {
            pruefen = false
            offen = false
            beiAbschluss()
        }
    }
    bearbeiten?.takeIf { bearbeiteterEintrag != null }?.let { id ->
        AlertDialog(
            onDismissRequest = { bearbeiten = null },
            title = { Text("Geplante Aktion ändern") },
            text = {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                    item(key = "bearbeitung") {
                        val eintrag = bearbeiteterEintrag
                        val preis = when (val ereignis = eintrag?.legacyEreignis) {
                            is de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis.AnleiheGekauft -> ereignis.preis
                            is de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis.AnleiheVerkauft -> ereignis.preis
                            else -> null
                        }
                        if (preis != null) {
                            var eingabe by rememberSaveable(id) { mutableStateOf(preis.eingabe()) }
                            val wert = runCatching { geldEingabe(eingabe) }.getOrNull()
                            OutlinedTextField(value = eingabe, onValueChange = { eingabe = it }, label = { Text("Preis in Mark") }, singleLine = true)
                            Button(enabled = wert != null, onClick = { wert?.let { beiLegacyPreisAendern(id, it); bearbeiten = null } }) {
                                Text("Änderung übernehmen")
                            }
                        }
                        bearbeiteterEintrag?.aktion?.takeUnless {
                            plan.phase == ZugPhase.Epizug && it is SpielAktion.VerarbeitungAusfuehren
                        }?.let { aktion ->
                            PlanAktionsBearbeitung(aktion) { ersatz -> beiAendern(id, ersatz); bearbeiten = null }
                        }
                        if (alternativen == null) Text("Möglichkeiten werden geprüft …")
                        else if (alternativen.isEmpty()) Text("Keine Alternative verfügbar. Du kannst die Aktion verwerfen und eine neue Idee planen.")
                    }
                    items(alternativen.orEmpty()) { aktion ->
                        TextButton(onClick = { beiAendern(id, aktion); bearbeiten = null }) { Text(planAktionsText(aktion)) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { bearbeiten = null }) { Text("Zurück") } },
        )
    }
}

internal fun planAktionsText(aktion: SpielAktion): String {
    val interaktion = SpielInteraktionsKatalog.zuordnen(aktion)
    val ort = when (val bezug = interaktion.bezug) {
        is SpielInteraktionsBezug.KartenOrt -> " · " + when (val ort = bezug.ort) {
            is de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt.Ecke -> "Standort (${ort.position.x}, ${ort.position.y})"
            is de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt.Kante -> "Linie (${ort.position.anfang.x}, ${ort.position.anfang.y}) – (${ort.position.ende.x}, ${ort.position.ende.y})"
            is de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt.Feld -> "Feld ${ort.position.zeile}/${ort.position.spalte} ${ort.position.haelfte.name.lowercase()}"
        }
        is SpielInteraktionsBezug.Spieler -> " · ${bezug.spieler.wert}"
        is SpielInteraktionsBezug.Angebot -> " · Angebot ${bezug.id}"
        else -> ""
    }
    val details = when (aktion) {
        is SpielAktion.MitAuslandHandeln -> " · ${aktion.menge} ${aktion.rohstoff.name.lowercase()} · ${aktion.preis}"
        is SpielAktion.VerarbeitungAusfuehren -> " · ${aktion.laeufe} Durchläufe"
        is SpielAktion.AnleiheEmittieren -> " · ${aktion.nennwert}"
        is SpielAktion.LagerAktion.Verlagern -> " · ${aktion.mengen.values.sum()} Einheiten" +
            aktion.erwarteteGebuehr?.let { " · ${it.zuMarkString()} Gebühr" }.orEmpty()
        is SpielAktion.LagerAktion.UeberschussBehandeln ->
            " · ${aktion.exportieren.values.sum()} exportieren · ${aktion.entsorgen.values.sum()} entsorgen"
        is SpielAktion.LagerAktion.Pluendern -> " · ${aktion.mengen.values.sum()} Einheiten · +1 Runde"
        else -> ""
    }
    return interaktion.beschriftung + ort + details
}
