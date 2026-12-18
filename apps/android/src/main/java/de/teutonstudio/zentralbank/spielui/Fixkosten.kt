package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.schnittstelle.theme.SpielHinweis
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.*

internal fun PlanVerlauf.aktiverBereich(plan: PhasenPlan) =
    bereiche.firstOrNull { it.ort == plan.auswahl || plan.auswahl in it.standorte } ?: bereiche.firstOrNull()

internal fun VerwaltungsVerpflichtung.name(): String {
    val name = when (typ) {
        EckGebaeudeTyp.GROSSBAHNHOF -> "Großbahnhof"
        EckGebaeudeTyp.GROSSHAFEN -> "Großhafen"
        else -> typ.name.lowercase().replaceFirstChar(Char::uppercase)
    }
    return "$name (${id.ecke.x}, ${id.ecke.y})"
}

private fun List<Map<Rohstoff, Int>>.summe() = Rohstoff.entries.associateWith { art ->
    sumOf { it[art] ?: 0 }
}.filterValues { it != 0 }

@Composable
internal fun Matrix.Fixkosten(
    b: Bereichsplan, unversorgt: Set<KartenEcke>, status: PlanStatus, offen: Boolean,
    umschalten: () -> Unit, details: (VerwaltungsVerpflichtung) -> Unit, senden: (Bereichsauftrag) -> Unit,
) {
    val aktiv = b.pflichten.filterNot { it.id.ecke in unversorgt }
    val bedarf = aktiv.map { it.bedarf }.summe()
    val geld = b.zahlungen.fold(Geld.NULL) { summe, v -> summe + v.betrag }
    if (status == PlanStatus.ALLES) Zeile(if (offen) "▾ Fixkosten" else "▸ Fixkosten", PlanBestand(-geld, bedarf.mapValues { -it.value }),
        Modifier.testTag("plan_fixkosten").semantics { stateDescription = if (offen) "Ausgeklappt" else "Eingeklappt" }
            .clickable(role = Role.Button, onClick = umschalten), delta = true, werteAnzeigen = !offen,
        hinweis = "Instandhaltung · ${aktiv.size} von ${b.pflichten.size} versorgt · ${b.zahlungen.size} Zahlungen")
    if (offen || status != PlanStatus.ALLES) {
        b.pflichten.filter { status.zeigt(it.id.ecke !in unversorgt) }.forEach { v ->
            Standort(v, v.id.ecke !in unversorgt, { details(v) }, senden)
        }
        if (status.zeigt(true)) b.zahlungen.forEach { Zahlung(it) }
    } else if (b.ertraege.isNotEmpty()) Zeile("Abbauerträge", PlanBestand(Geld.NULL, b.ertraege), delta = true,
        hinweis = "Nach Eigenversorgung")
}

@Composable
internal fun Matrix.Standort(v: VerwaltungsVerpflichtung, aktiv: Boolean, details: () -> Unit, senden: (Bereichsauftrag) -> Unit) {
    val ort = v.id.ecke
    val saldo = v.auszahlbarerErtrag + v.bedarf.mapValues { -it.value }
    Zeile(v.name(), PlanBestand(Geld.NULL, saldo),
        Modifier.testTag("plan_restbedarf:${ort.x}:${ort.y}").clickable(role = Role.Button, onClick = details),
        delta = true, hinweis = if (aktiv) "Instandhaltung · Bedarf und Ertrag" else "Ungeplant · Nicht versorgt",
        geplant = aktiv, schalten = { senden(planAuftrag(it, ort)) }, schalterId = "ort:${ort.x}:${ort.y}")
}

@Composable
internal fun Matrix.Zahlung(v: FaelligeVerbindlichkeit) {
    val art = if (v.id.art == VerbindlichkeitArt.RUECKKAUF) "Rückkauf" else "Zinsen"
    Zeile("$art · ${v.id.anleihe.wert}", PlanBestand(-v.betrag, emptyMap()), delta = true, hinweis = "Fällige Zahlung")
}

@Composable
internal fun FixkostenDialog(b: Bereichsplan, v: VerwaltungsVerpflichtung, aktiv: Boolean, schliessen: () -> Unit) {
    SpielHinweis(onDismissRequest = schliessen, title = { Text(v.name()) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                fun Map<Rohstoff, Int>.anzeige() = warenText().ifEmpty { "0" }
                if (!aktiv) {
                    Text("Die Instandhaltung ist für diesen Zug ausgesetzt. Bedarf, Ertrag und Verarbeitung entfallen.")
                    Kennzahl("Bedarf bei Versorgung", v.bedarf.anzeige())
                    Kennzahl("Ertrag bei Versorgung", v.auszahlbarerErtrag.anzeige())
                    return@Column
                }
                Kennzahl("Bruttobedarf", listOf(v.bedarf, v.eigenversorgung).summe().anzeige())
                Kennzahl("Örtlicher Abbau", b.abbau.filter { it.standort == v.id.ecke }.map { it.mengen }.summe().anzeige())
                for (grenze in b.laufgrenzen.filter { it.ort == v.id.ecke }) {
                    val typ = grenze.typ.planName()
                    val laeufe = b.eigenproduktion.filter { it.standort.feld == grenze.feld }
                    Text("$typ · Feld ${grenze.feld.zeile}/${grenze.feld.spalte}", style = MaterialTheme.typography.titleMedium)
                    for (lauf in laeufe) {
                        val rezept = grenze.typ.rezepte.firstOrNull { it.zutat == lauf.zutat } ?: grenze.typ.rezepte.first()
                        val ein = rezept.verbrauch.mapValues { it.value * lauf.laeufe }.anzeige()
                        val aus = rezept.ertrag.mapValues { it.value * lauf.laeufe }.anzeige()
                        Text("${lauf.laeufe} × Eigenversorgung · $ein → $aus")
                    }
                    Kennzahl("Freie Läufe", "${(grenze.maximum - grenze.benutzt).coerceAtLeast(0)} von ${grenze.maximum}")
                }
                Kennzahl("Eigenversorgung", v.eigenversorgung.anzeige())
                Kennzahl("Restbedarf", v.bedarf.anzeige())
                Kennzahl("Freier Ertrag", v.auszahlbarerErtrag.anzeige())
            }
        },
        confirmButton = { TextButton(onClick = schliessen) { Text("Zum Zugplan") } })
}

@Composable
internal fun ErsatzDialog(id: String, alternativen: List<SpielAktion>?, senden: (Bereichsauftrag) -> Unit, schliessen: () -> Unit) {
    var auswahl by remember(id) { mutableStateOf(emptyList<SpielAktion>()) }
    SpielHinweis(onDismissRequest = schliessen, title = { Text("Verbindung ersetzen") },
        text = {
            LazyColumn(Modifier.heightIn(max = 480.dp)) {
                item {
                    Text("Wähle die Ersatzstrecke in Baureihenfolge. Alle bisherigen Standorte müssen verbunden bleiben.")
                    if (alternativen == null) Text("Wege werden geprüft …")
                    else if (alternativen.isEmpty()) Text("Keine Ersatzstrecke verfügbar. Du kannst zuerst weitere Schienen auf der Karte planen.")
                }
                items(alternativen.orEmpty()) { aktion ->
                    val index = auswahl.indexOf(aktion)
                    TextButton(onClick = { auswahl = if (index < 0) auswahl + aktion else auswahl - aktion }) {
                        Text((if (index < 0) "" else "${index + 1}. ") + planAktionsText(aktion))
                    }
                }
            }
        },
        confirmButton = { Button(enabled = auswahl.isNotEmpty(), onClick = {
            senden(Bereichsauftrag(Bereichsauftrag.Art.ERSETZEN, schritte = setOf(id), ersatz = auswahl))
            schliessen()
        }) { Text("Ersatz prüfen und übernehmen") } },
        dismissButton = { TextButton(onClick = schliessen) { Text("Abbrechen") } })
}
