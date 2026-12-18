package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.schnittstelle.theme.SpielHinweis
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.planung.baukosten
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld
import de.teutonstudio.zentralbank.fachlogik.modell.Handelsbeleg
import de.teutonstudio.zentralbank.schnittstelle.theme.Leseblatt
import de.teutonstudio.zentralbank.schnittstelle.theme.SpielTaste
import de.teutonstudio.zentralbank.schnittstelle.theme.Zeichen
import de.teutonstudio.zentralbank.fachlogik.planung.*

@Composable
internal fun ZugplanTaste(
    plan: PhasenPlan, konflikte: List<PlanKonflikt>, aktiv: Boolean, oeffnen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val zusatz = if (konflikte.isEmpty()) "" else " · Konflikte"
    SpielTaste("Zugplan (${plan.eintraege.size})$zusatz", Zeichen.Pruefen,
        modifier.semantics { role = Role.Tab; selected = aktiv }, betont = aktiv,
        rahmen = de.teutonstudio.zentralbank.schnittstelle.theme.Gold, beiKlick = oeffnen)
}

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
    vomBrettPruefen: Boolean = false,
    wlan: Boolean = false,
    anfrageVerbraucht: () -> Unit = {},
    beiWeiterplanen: (() -> Unit)? = null,
    beiBereichsauftrag: (Bereichsauftrag) -> Unit = {},
) {
    var einzelnOffen by rememberSaveable(plan.spieler.wert, plan.zugId, plan.phase) { mutableStateOf(false) }
    val offen = beiWeiterplanen != null || einzelnOffen
    fun weiterplanen() {
        einzelnOffen = false
        beiWeiterplanen?.invoke()
    }
    var bearbeiten by remember(plan.spieler, plan.zugId, plan.phase) { mutableStateOf<String?>(null) }
    val bearbeiteterEintrag = remember(plan.eintraege, bearbeiten) { plan.eintraege.firstOrNull { it.id == bearbeiten } }
    val alternativen = rememberPlanAlternativen(plan, bearbeiten, beiAlternativen).value
    LaunchedEffect(bearbeiten, bearbeiteterEintrag) {
        if (bearbeiten != null && bearbeiteterEintrag == null) bearbeiten = null
    }
    val phase = plan.phase.toString()
    val kontext = listOfNotNull(plan.spieler.wert, runde?.let { "Runde $it" }, phase).joinToString(" · ")
    val zustand = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val sitz = "${plan.spieler.wert}:${plan.zugId}:${plan.phase}"
    var reset by remember(plan) { mutableStateOf(false) }
    var pruefen by remember(plan) { mutableStateOf(false) }
    val sperre = verlauf?.sperren?.takeIf { it.isNotEmpty() }?.joinToString("\n") ?: abschlussSperre
    val erlaubt = konflikte.isEmpty() && sperre == null
    LaunchedEffect(vomBrettPruefen) {
        if (vomBrettPruefen) {
            if (beiWeiterplanen == null) einzelnOffen = true
            pruefen = erlaubt
            anfrageVerbraucht()
        }
    }
    if (beiWeiterplanen == null) ZugplanTaste(plan, konflikte, offen, { einzelnOffen = true }, modifier)
    if (offen && verlauf != null) {
        zustand.SaveableStateProvider(sitz) {
            SpielVollbildDialog("Zugplan", ::weiterplanen, hauptseite = true, darstellung = Darstellung.TABELLE,
                kontext = kontext, rueckweg = "Weiterplanen") {
                PlanTabelle(plan, verlauf, belege, konflikte, sperre, beiBereichsauftrag = beiBereichsauftrag, wlan = wlan,
                    angebote = angebote, bearbeiten = { bearbeiten = it }, entfernen = { beiAendern(it, null) },
                    zuruecksetzen = { reset = true }, abschliessen = beiAbschluss, schliessen = ::weiterplanen,
                    beiPruefen = { pruefen = true })
            }
        }
    }
    if (offen && verlauf == null) {
        var bauplaene by rememberSaveable(plan.zugId, plan.spieler.wert) { mutableStateOf(emptyList<String>()) }
        val zeilen = remember(plan.eintraege, konflikte, bauplaene) {
            planUebersichtZeilen(plan.eintraege, konflikte, bauplaene)
        }
        val inhalt: @Composable () -> Unit = {
            LazyColumn(Modifier.fillMaxWidth().padding(16.dp)
                .testTag("phasenplanung_liste"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "hinweis") {
                    Text(if (wlan) "Der Host hat keine Zwischenstände übermittelt. Unterzeichnete Verträge bleiben fest."
                        else "Für diese Planung liegen keine Zwischenstände vor. Unterzeichnete Verträge bleiben fest.")
                    if (plan.phase == ZugPhase.Prozug) Text("Automatischer Abbau und Pflichtberechnungen sind Teil der Vorschau.")
                    if (plan.eintraege.isEmpty()) Text("Noch keine Aktionen geplant.")
                    abschlussSperre?.let {
                        Text(it, color = MaterialTheme.colorScheme.error)
                        angebote?.invoke()
                    }
                }
                items(zeilen, key = { it.schluessel }, contentType = { it::class }) { zeile ->
                    when (zeile) {
                        is PlanUebersichtZeile.Baukopf -> TextButton(onClick = { bauplaene = bauplaene.umschalten(zeile.id) }) {
                            Text(zeile.gruppe.bauplanTitel(zeile.id in bauplaene))
                        }
                        is PlanUebersichtZeile.Schritt -> Column {
                            val eintrag = zeile.eintrag
                            HorizontalDivider()
                            val gruppe = zeile.gruppe
                            val titel = if (gruppe.feld != null && gruppe.schritte.size > 1)
                                "Verarbeitung · ${gruppe.feld.planOrt()} · ${durchlaeufe(gruppe.laeufe)}"
                            else gruppe.erster.titel
                            Text("${zeile.nummer}. $titel")
                            eintrag.bauHinweis()?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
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
                        is PlanUebersichtZeile.Aktionen -> Column {
                            val gruppe = zeile.gruppe
                            var auswahl by rememberSaveable { mutableStateOf<String?>(null) }
                            val schritt = gruppe.schritt(auswahl) ?: gruppe.erster
                            VerarbeitungAuswahl(gruppe, schritt) { auswahl = it.eintrag.id }
                            val eintrag = schritt.eintrag
                            if (!eintrag.fest) Row(Modifier.testTag("plan_aktionen:${eintrag.id}")) {
                                if (eintrag.einigungId == null) TextButton(onClick = { bearbeiten = eintrag.id }) { Text("Bearbeiten") }
                                TextButton(onClick = { beiAendern(eintrag.id, null) }) {
                                    Text(if (eintrag.einigungId == null) "Verwerfen" else "Einigung aufheben")
                                }
                            }
                        }
                    }
                }
                item(key = "zuruecksetzen") {
                    TextButton(onClick = { reset = true }, enabled = plan.eintraege.any { !it.fest }) { Text("Freie Schritte verwerfen") }
                }
            }
        }
        SpielVollbildDialog("$phase planen", ::weiterplanen, hauptseite = true, darstellung = Darstellung.TABELLE,
            kontext = kontext, rueckweg = "Weiterplanen") {
            BlattBereich { mass ->
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(mass.rand)) {
                    Leseblatt(Modifier.weight(1f, fill = false)) { inhalt() }
                    SpielTaste("Abschluss prüfen", Zeichen.Ende, Modifier.fillMaxWidth(), betont = true, aktiv = erlaubt) { pruefen = true }
                }
            }
        }
    }
    if (offen && pruefen && erlaubt) AbschlussPruefung(plan, verlauf, { pruefen = false }) {
        if (pruefen) {
            pruefen = false
            weiterplanen()
            beiAbschluss()
        }
    }
    if (reset) {
        val aktiv = verlauf?.aktiverBereich(plan)
        val frei = plan.eintraege.count { !it.fest && (aktiv == null || it.id in aktiv.schritte) }
        SpielHinweis(onDismissRequest = { reset = false },
            title = { Text(if (frei == 1) "1 freien Schritt verwerfen?" else "$frei freie Schritte verwerfen?") },
            text = { Text("Alle freien Schritte dieses Bereichs einschließlich geplanter Verbindungen entfallen. Fixkosten und unterzeichnete Verträge bleiben erhalten.") },
            confirmButton = { TextButton(onClick = { reset = false; beiZuruecksetzen() }) { Text("Verwerfen") } },
            dismissButton = { TextButton(onClick = { reset = false }) { Text("Abbrechen") } })
    }
    bearbeiten?.takeIf { bearbeiteterEintrag != null }?.let { id ->
        if (id in verlauf?.geschuetzt.orEmpty()) {
            ErsatzDialog(id, alternativen, beiBereichsauftrag) { bearbeiten = null }
            return@let
        }
        SpielHinweis(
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

internal fun KartenFeld.planOrt() = "Feld $zeile/$spalte ${haelfte.name.lowercase()}"

internal fun durchlaeufe(anzahl: Long) = if (anzahl == 1L) "1 Durchlauf" else "$anzahl Durchläufe"

internal fun planAktionsText(aktion: SpielAktion): String {
    val interaktion = SpielInteraktionsKatalog.zuordnen(aktion)
    if (aktion is SpielAktion.SeewegEinrichten) return interaktion.beschriftung
    val ort = when (val bezug = interaktion.bezug) {
        is SpielInteraktionsBezug.KartenOrt -> " · " + when (val ort = bezug.ort) {
            is de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt.Ecke -> "Standort (${ort.position.x}, ${ort.position.y})"
            is de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt.Kante -> "Linie (${ort.position.anfang.x}, ${ort.position.anfang.y}) – (${ort.position.ende.x}, ${ort.position.ende.y})"
            is de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt.Feld -> ort.position.planOrt()
        }
        is SpielInteraktionsBezug.Spieler -> " · ${bezug.spieler.wert}"
        is SpielInteraktionsBezug.Angebot -> " · Angebot ${bezug.id}"
        else -> ""
    }
    val details = when (aktion) {
        is SpielAktion.MitAuslandHandeln -> " · ${aktion.menge} ${aktion.rohstoff.zuRohstoffe().str} · ${aktion.preis}"
        is SpielAktion.VerarbeitungAusfuehren -> " · ${durchlaeufe(aktion.laeufe.toLong())}"
        is SpielAktion.AnleiheEmittieren -> " · ${aktion.nennwert}"
        is SpielAktion.AnleiheFreiwilligZurueckkaufen -> " · ${aktion.anleihe.wert} · ${aktion.preis.zuMarkString()}"
        is SpielAktion.LagerAktion.Verlagern -> " · ${aktion.mengen.values.sum()} Einheiten" +
            aktion.erwarteteGebuehr?.let { " · ${it.zuMarkString()} Gebühr" }.orEmpty()
        is SpielAktion.LagerAktion.UeberschussBehandeln ->
            " · ${aktion.exportieren.values.sum()} exportieren · ${aktion.entsorgen.values.sum()} entsorgen"
        is SpielAktion.LagerAktion.Pluendern -> " · ${aktion.mengen.values.sum()} Einheiten · +1 Runde"
        else -> ""
    }
    return interaktion.beschriftung + ort + details
}
