package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import de.teutonstudio.zentralbank.schnittstelle.theme.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.Saver
import kotlinx.serialization.json.Json
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Alignment
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.LagerBeobachtung
import de.teutonstudio.zentralbank.fachlogik.auswertung.LagerAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.LagerOrtBestand
import de.teutonstudio.zentralbank.fachlogik.auswertung.LagerVerlagerungsbericht
import de.teutonstudio.zentralbank.fachlogik.auswertung.TransportAbschnitt
import de.teutonstudio.zentralbank.fachlogik.modell.*
import java.math.BigDecimal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private val ortSpeicher = Saver<KartenOrt?, String>(
    save = { it?.let { ort -> Json.encodeToString(KartenOrt.serializer(), ort) } },
    restore = { Json.decodeFromString(KartenOrt.serializer(), it) },
)

@Composable
internal fun LagerDialog(zustand: SpielZustand, beiAktion: (SpielAktion) -> Boolean, beiSchliessen: () -> Unit) {
    val spieler = zustand.aktiverSpieler ?: zustand.ergebnis?.gewinner ?: return
    val beobachtung = remember(zustand, spieler) { LagerAuswertung.beobachtung(zustand, spieler, mitLagerplan = true) } ?: return
    LagerDialog(beobachtung, spieler, zustand.zugStatus?.phase,
        zustand.spieler.first { it.id == spieler }.geldkonto, zustand,
        marktpreise = zustand.marktpreise,
        beiBericht = { LagerAuswertung.verlagerung(zustand, spieler, it.von, it.nach, it.mengen).getOrThrow() },
        beiAktion = beiAktion, beiSchliessen = beiSchliessen,
    )
}

@Composable
internal fun LagerDialog(
    beobachtung: LagerBeobachtung,
    spieler: SpielerId,
    phase: ZugPhase?,
    saldo: Geld,
    standKennung: Any,
    marktpreise: Map<Rohstoff, Geld>,
    beiBericht: suspend (SpielAktion.LagerAktion.Verlagern) -> LagerVerlagerungsbericht,
    beiAktion: (SpielAktion) -> Boolean,
    beiSchliessen: () -> Unit,
) {
    val lager = beobachtung.eigeneLager
    val epizug = phase in listOf(ZugPhase.Zug, ZugPhase.Epizug)
    var quelle by rememberSaveable(spieler.wert, stateSaver = ortSpeicher) { mutableStateOf<KartenOrt?>(null) }
    var ziel by rememberSaveable(spieler.wert, stateSaver = ortSpeicher) { mutableStateOf<KartenOrt?>(null) }
    var ansicht by rememberSaveable(spieler.wert) { mutableStateOf(false) }
    var ort3d by rememberSaveable(spieler.wert, stateSaver = ortSpeicher) { mutableStateOf<KartenOrt?>(null) }
    val modell = ansicht && lager.isNotEmpty()
    val quelldaten = lager.firstOrNull { it.ort == quelle }
    val zieldaten = lager.firstOrNull { it.ort == ziel }

    SpielVollbildDialog("Vorräte nach Lagerort", beiSchliessen, hauptseite = true, darstellung = Darstellung.TABELLE,
        reiter = if (lager.isEmpty()) null else ({
            DialogReiterLeiste(listOf(DialogReiter.VORRAETE, DialogReiter.LAGER_3D),
                if (modell) DialogReiter.LAGER_3D else DialogReiter.VORRAETE) { ansicht = it == DialogReiter.LAGER_3D }
        }),
        kontext = listOfNotNull(spieler.wert, phase?.toString()).joinToString(" · ")) {
        val seiten = rememberSaveableStateHolder()
        seiten.SaveableStateProvider(if (modell) "3d" else "liste") {
            if (modell) {
                androidx.activity.compose.BackHandler { ansicht = false }
                LagerAnsicht(beobachtung.lagerNachPlan ?: lager, ort3d ?: quelle, marktpreise,
                    nachPlan = beobachtung.lagerNachPlan != null,
                    ueberhang = beobachtung.ueberschuesse.sumOf { it.menge.toLong() }) { ort3d = it }
            } else if (epizug && quelldaten != null && zieldaten != null) {
                androidx.activity.compose.BackHandler { ziel = null }
                LagerVerlagerung(spieler, quelldaten, zieldaten, saldo, beobachtung.rohstoffeMitPreis, standKennung,
                    beiBericht, beiZurueck = { ziel = null }) { aktion ->
                    if (beiAktion(aktion)) {
                        quelle = null
                        ziel = null
                    }
                }
            } else BlattBereich {
                Leseblatt(Modifier.align(Alignment.TopCenter).widthIn(max = 850.dp).fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        beobachtung.fehlendeFolgerunde?.let { fehlt ->
                            Text("Rohstoffmangel der kommenden Runde", style = MaterialTheme.typography.titleMedium)
                            Text(if (beobachtung.lagerNachPlan == null) "Instandhaltung nach Vorräten und Eigenproduktion"
                                else "Instandhaltung nach Zugplan und Eigenproduktion")
                            if (fehlt.isEmpty()) Text("Alle Standorte gedeckt") else LagerBestand(fehlt)
                            HorizontalDivider()
                        }
                        if (lager.isEmpty()) Text("Keine Lager verfügbar.")
                        for (ort in lager) {
                            Text(ort.ort.lagerTitel(), style = MaterialTheme.typography.titleSmall)
                            Text("${ort.bestand.values.sumOf { it.toLong() }} / ${ort.kapazitaet} Einheiten · " +
                                if (ort.angeschlossen) "Angeschlossen" else "Abgetrennt")
                            LagerMarktwert(ort, marktpreise)
                            LagerBestand(ort.bestand)
                            if (epizug && ort.bestand.isNotEmpty() && lager.any { it.ort != ort.ort && it.frei > 0 }) {
                                TextButton(onClick = {
                                    quelle = ort.ort
                                    ziel = null
                                }) { Text("Von hier verlagern") }
                            }
                        }
                        if (epizug && quelldaten != null) {
                            HorizontalDivider()
                            Text("Ziel für ${quelldaten.ort.lagerTitel()} wählen")
                            lager.filter { it.ort != quelldaten.ort && it.frei > 0 }.forEach { ort ->
                                TextButton(onClick = { ziel = ort.ort }) { Text("${ort.ort.lagerTitel()} · ${ort.frei} frei") }
                            }
                        }
                        if (phase != null && phase != ZugPhase.Epizug) LagerUeberschussInhalt(beobachtung, spieler, beiAktion)
                        beobachtung.offeneBeute.forEach {
                            Text("Beute an ${it.standort.x}/${it.standort.y} · ${it.mengen.mengenText()}")
                        }
                        beobachtung.beuteVerluste.forEach {
                            Text("Runde ${it.runde} · Verlorene Beute · ${it.mengen.mengenText()}")
                        }
                        if (epizug) LagerPluenderInhalt(beobachtung, spieler, beiAktion)
                    }
                }
            }
        }
    }
}

private val mengenSpeicher = Saver<Map<Rohstoff, String>, ArrayList<String>>(
    save = { werte -> Rohstoff.entries.mapTo(arrayListOf()) { werte[it].orEmpty() } },
    restore = { werte -> Rohstoff.entries.zip(werte).toMap() },
)

@Composable
private fun LagerUeberschussInhalt(beobachtung: LagerBeobachtung, spieler: SpielerId, beiAktion: (SpielAktion) -> Boolean) {
    for (ueberschuss in beobachtung.ueberschuesse) {
        androidx.compose.runtime.key(ueberschuss.standort) {
            var eingaben by rememberSaveable(ueberschuss, stateSaver = mengenSpeicher) { mutableStateOf(emptyMap<Rohstoff, String>()) }
            val mengen = eingaben.mengen()
            val export = mengen.filter { (art, menge) -> ueberschuss.standort == null &&
                menge >= beobachtung.exportMindestmengen.getOrDefault(art, Int.MAX_VALUE) }
            val entsorgen = mengen - export.keys
            HorizontalDivider()
            Text("Überschuss · ${ueberschuss.menge} Einheiten",
                style = MaterialTheme.typography.titleSmall)
            Text(ueberschuss.standort?.let { "Zone ${it.x}/${it.y}" } ?: "Reich")
            Text("Wähle die Mengen zur Abgabe. Der Rest bleibt für die Einlagerung vorgemerkt.")
            LagerMengen(ueberschuss.bestand, eingaben) { eingaben = it }
            if (export.isNotEmpty()) Text("Export · ${export.mengenText()}")
            if (entsorgen.isNotEmpty()) Text("Entsorgung · ${entsorgen.mengenText()}")
            Button(
                onClick = {
                    beiAktion(SpielAktion.LagerAktion.UeberschussBehandeln(spieler, ueberschuss.standort, export, entsorgen))
                },
                enabled = mengen.isNotEmpty() && mengen.values.sumOf { it.toLong() } <= ueberschuss.menge &&
                    mengen.all { (art, menge) -> menge <= ueberschuss.bestand.getOrDefault(art, 0) },
            ) { Text("Abgabe vormerken") }
        }
    }
}

@Composable
private fun LagerVerlagerung(
    spieler: SpielerId,
    quelle: LagerOrtBestand,
    ziel: LagerOrtBestand,
    saldo: Geld,
    mitPreis: Set<Rohstoff>,
    standKennung: Any,
    beiBericht: suspend (SpielAktion.LagerAktion.Verlagern) -> LagerVerlagerungsbericht,
    beiZurueck: () -> Unit,
    beiAktion: (SpielAktion) -> Unit,
) {
    var eingaben by rememberSaveable(quelle.ort, ziel.ort, stateSaver = mengenSpeicher) { mutableStateOf(emptyMap<Rohstoff, String>()) }
    val mengen = eingaben.mengen().filterKeys { it in mitPreis }
    val aktion = SpielAktion.LagerAktion.Verlagern(spieler, quelle.ort, ziel.ort, mengen)
    var bericht by remember(standKennung, aktion) { mutableStateOf<Result<LagerVerlagerungsbericht>?>(null) }
    LaunchedEffect(standKennung, aktion) {
        if (mengen.isNotEmpty()) {
            delay(180)
            bericht = runCatching { beiBericht(aktion) }.onFailure { if (it is CancellationException) throw it }
        }
    }
    val hatGeld = bericht?.getOrNull()?.let { saldo >= it.gebuehr } == true
    EntscheidungsBereich(liste = {
        Leseblatt(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Von ${quelle.ort.lagerTitel()}", style = MaterialTheme.typography.titleLarge)
                Text("Ziel · ${ziel.ort.lagerTitel()} · ${ziel.frei} frei")
                val ohnePreis = quelle.bestand.keys - mitPreis
                if (ohnePreis.isNotEmpty()) Text("Marktpreis fehlt · ${ohnePreis.joinToString { it.lagerName() }}",
                    style = MaterialTheme.typography.bodySmall)
                LagerMengen(quelle.bestand.filterKeys { it in mitPreis }, eingaben) { eingaben = it }
                TextButton(onClick = beiZurueck) { Text("Ziel ändern") }
            }
        }
    }, detail = {
        Text("Transportvorschau", style = MaterialTheme.typography.titleLarge)
        if (mengen.isEmpty()) Text("Gib die Mengen ein, die du verlagern möchtest.")
        else if (bericht == null) Text("Route und Gebühr werden geprüft …")
        bericht?.getOrNull()?.let { angebot ->
            Text("${quelle.ort.lagerTitel()} → ${ziel.ort.lagerTitel()}", style = MaterialTheme.typography.titleMedium)
            angebot.mengen.forEach { (art, anzahl) ->
                val start = quelle.bestand.getOrDefault(art, 0)
                val ende = ziel.bestand.getOrDefault(art, 0)
                Kennzahl("${art.lagerName()} · Quelle", "$start → ${start - anzahl}", art)
                Kennzahl("${art.lagerName()} · Ziel", "$ende → ${ende + anzahl}", art)
            }
            Kennzahl("Mark nach Gebühr", "${saldo.kurz()} → ${(saldo - angebot.gebuehr).kurz()}")
            LagerBerichtInhalt(angebot)
        }
        bericht?.exceptionOrNull()?.message?.let { Text(it, color = Gold) }
        bericht?.getOrNull()?.takeUnless { hatGeld }?.let {
            Text("Für die Gebühr fehlen ${(it.gebuehr - saldo).zuMarkString()}.", color = Gold)
        }
    }, aktionen = {
        SpielTaste("Verlagerung vormerken", Zeichen.Ende, Modifier.fillMaxWidth(), betont = true, aktiv = hatGeld) {
            bericht?.getOrNull()?.let { beiAktion(aktion.copy(erwarteteGebuehr = it.gebuehr)) }
        }
    })
}

@Composable
private fun LagerBerichtInhalt(bericht: LagerVerlagerungsbericht) {
    val schiene = BigDecimal(bericht.warenwert.centWert).movePointLeft(5) * BigDecimal(bericht.schienen)
    val fracht = BigDecimal(bericht.warenwert.centWert).movePointLeft(4) * BigDecimal(bericht.frachter)
    Text("Warenwert · ${bericht.warenwert.zuMarkString()}")
    for ((art, menge) in bericht.mengen) {
        Text("$menge ${art.lagerName()} × ${bericht.marktpreise.getValue(art).zuMarkString()}")
    }
    Text("${bericht.schienen} Schienenkanten × 0,1 % · ${schiene.stripTrailingZeros().toPlainString().replace('.', ',')} Mark")
    Text("${bericht.frachter} Frachtrouten × 1 % · ${fracht.stripTrailingZeros().toPlainString().replace('.', ',')} Mark")
    Text("Gebühr · ${bericht.gebuehr.zuMarkString()} · Ziel frei ${bericht.zielFrei}")
    if (bericht.weg.isNotEmpty()) Text(bericht.weg.joinToString(" → ") {
        when (it) {
            is TransportAbschnitt.Handelslinie -> "${it.kante.anfang.x}/${it.kante.anfang.y}–${it.kante.ende.x}/${it.kante.ende.y}"
            is TransportAbschnitt.Frachtschiff -> it.seewegId
        }
    }, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun LagerPluenderInhalt(beobachtung: LagerBeobachtung, spieler: SpielerId, beiAktion: (SpielAktion) -> Boolean) {
    val ziele = beobachtung.pluenderbareLager
    if (ziele.isEmpty()) return
    val frei = beobachtung.eigeneLager.filter { it.angeschlossen }.sumOf { it.frei }
    var ziel by rememberSaveable(spieler.wert, stateSaver = ortSpeicher) { mutableStateOf<KartenOrt?>(null) }
    Text("Belagerte Lager · $frei Einheiten frei", style = MaterialTheme.typography.titleSmall)
    for (lager in ziele) {
        TextButton(onClick = { ziel = if (ziel == lager.ort) null else lager.ort }) {
            Text("Plündern · ${lager.ort.lagerTitel()}")
        }
        if (lager.ort == ziel) {
            var eingaben by rememberSaveable(lager.ort, stateSaver = mengenSpeicher) { mutableStateOf(emptyMap<Rohstoff, String>()) }
            val mengen = eingaben.mengen()
            LagerMengen(lager.bestand, eingaben) { eingaben = it }
            Text("Die Plünderung verlängert die Belagerung um eine Runde.")
            Button(
                onClick = {
                    if (beiAktion(SpielAktion.LagerAktion.Pluendern(spieler, lager.standort, lager.ort, mengen))) ziel = null
                },
                enabled = mengen.isNotEmpty() && mengen.values.sumOf { it.toLong() } <= frei &&
                    mengen.all { (art, menge) -> menge <= lager.bestand.getOrDefault(art, 0) },
            ) { Text("Plünderung vormerken") }
        }
    }
}

@Composable
private fun LagerMengen(
    bestand: Map<Rohstoff, Int>,
    eingaben: Map<Rohstoff, String>,
    beiAenderung: (Map<Rohstoff, String>) -> Unit,
) {
    Rohstoff.entries.filter { bestand.getOrDefault(it, 0) > 0 }.forEach { art ->
        OutlinedTextField(
            value = eingaben[art].orEmpty(),
            onValueChange = { if (it.length <= 9 && it.all(Char::isDigit)) beiAenderung(eingaben + (art to it)) },
            label = { Text("${art.lagerName()} · ${bestand.getValue(art)} verfügbar") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
    }
}

private fun Map<Rohstoff, String>.mengen() = mapNotNull { (art, text) ->
    text.toIntOrNull()?.takeIf { it > 0 }?.let { art to it }
}.toMap()

private fun Map<Rohstoff, Int>.mengenText() = entries.joinToString(" · ") { (art, menge) -> "$menge ${art.lagerName()}" }
internal fun Rohstoff.lagerName() = zuRohstoffe().str.replaceFirstChar(Char::uppercase)

internal fun KartenOrt.lagerTitel(): String = when (this) {
    is KartenOrt.Ecke -> "Hauptbahnhof ${position.x}/${position.y}"
    is KartenOrt.Feld -> "Lager ${position.zeile}/${position.spalte} ${position.haelfte.name.lowercase()}"
    is KartenOrt.Kante -> "Handelslinie"
}
