package de.teutonstudio.zentralbank.spielbrett

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rohstoffIconPfad
import de.teutonstudio.zentralbank.schnittstelle.theme.*
import kotlinx.coroutines.*

@Composable
private fun Materialbedarf(kosten: Map<Rohstoff, Int>, fehlt: Map<Rohstoff, Int>) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        kosten.forEach { (art, anzahl) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Image(painterResource(art.rohstoffIconPfad()), art.bauName(), Modifier.size(29.dp))
                Text(anzahl.toString(), fontWeight = FontWeight.Bold)
                fehlt[art]?.let { Text("−$it", color = Color(0xFFFFB499),
                    modifier = Modifier.semantics { contentDescription = "Fehlen $it ${art.bauName()}" }) }
            }
        }
    }
}

@Composable
internal fun Bauleiste(
    ebene: BauEbene, plan: GepruefterBauplan?, stand: SpielZustand,
    beschaffen: ((Rohstoff, Int) -> Unit)?, handel: Bauhandel?,
    ausLager: ((List<List<SpielEreignis>>) -> Boolean)?,
    zukauf: ((List<List<SpielEreignis>>, Map<Rohstoff, Int>) -> Boolean)?,
    modifier: Modifier, schmal: Boolean, kamera: BetrachtungsTransformationsStatus,
) {
    val bau = ebene.bau
    val auftraege = bau.auftraege
    val ort = bau.ort
    val vorwahl = bau.vorauswahl
    val auswahl = ebene.pruefung?.auswahl
    val probe = plan?.projektion?.getOrNull()
    var seefahrt by remember(bau) { mutableStateOf(false) }
    val fehler = bau.fehler ?: plan?.projektion?.exceptionOrNull()?.message ?: auswahl?.hinweis
    val titel = when {
        fehler != null -> fehler
        plan == null || ort != null && auswahl == null -> "Prüfe Bauvorhaben …"
        bau.strecke -> if (ebene.pruefung?.fortsetzungen?.isEmpty() == true) "Keine freie Anschlusskante"
            else "Anschlusskante antippen"
        bau.von != null && ort == null -> stand.frachterZielHinweis()
        auswahl?.info != null -> "Aktion auswählen"
        ebene.ringOffen -> "Bauwerk auswählen"
        vorwahl == BauteilTyp.FRACHTSCHIFF -> "Eigenen Hafen oder freie Küstenecke antippen"
        vorwahl != null -> "Bauort wählen · " + (SpielKartenWerkzeug.entries.find { it.startBauteil == vorwahl }?.beschriftung
            ?: if (vorwahl == BauteilTyp.GROSSHAFEN) "Großhafen" else "Großbahnhof")
        auftraege.lastOrNull()?.ereignis is SpielEreignis.FrachtschiffGebaut ->
            "Frachter im Bauplan · Am Heimathafen „Frachter einsetzen“ wählen"
        auftraege.lastOrNull()?.ereignis is SpielEreignis.OffshoreAusgefuehrt ->
            "${auftraege.last().titel} im Bauplan"
        else -> "Feld, Kante oder Ecke antippen"
    }
    val kannAbbrechen = ort != null || bau.von != null || vorwahl != null || bau.strecke
    BackHandler(enabled = !bau.details) {
        if (kannAbbrechen) bau.auswahlBeenden() else bau.minimieren()
    }
    Surface(modifier.widthIn(max = 1060.dp).fillMaxWidth().testTag("bauleiste"),
        shape = RoundedCornerShape(14.dp), shadowElevation = 5.dp, border = BorderStroke(1.dp, Gold.copy(alpha = .7f)),
        color = Tannengruen, contentColor = Elfenbein) {
        Column(Modifier.padding(6.dp)) {
            val zusammenfassung: @Composable RowScope.() -> Unit = {
                if (stand.mk3 && !bau.strecke) {
                    TextButton(onClick = { seefahrt = true }, enabled = ebene.aktiv && probe != null,
                        modifier = Modifier.testTag("bau-seefahrt"),
                        colors = ButtonDefaults.textButtonColors(contentColor = Gold)) {
                        Text(if (bau.von != null) "Ziele" else "Frachter & Öl", fontWeight = FontWeight.Bold)
                    }
                }
                Text(titel,
                    color = if (fehler == null) Elfenbein else Color(0xFFFFBEA7),
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                if (plan != null && auftraege.isNotEmpty()) {
                    Materialbedarf(plan.kosten, plan.fehlende)
                }
            }
            if (schmal) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                content = zusammenfassung)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SpielTaste("Bauplan (${bau.entwurf.vorhaben.size})", Zeichen.Blatt, Modifier.testTag("bau-details"),
                    grund = Tafelgruen) { bau.details = true }
                if (schmal) Spacer(Modifier.weight(1f))
                else Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                    content = zusammenfassung)
                if (kannAbbrechen) {
                    val text = if (bau.strecke) "Strecke beenden" else "Abbrechen"
                    if (schmal) IconButton(onClick = bau::auswahlBeenden,
                        modifier = Modifier.semantics { contentDescription = text }) { Symbol(Zeichen.Schliessen) }
                    else SpielTaste(text, Zeichen.Schliessen, beiKlick = bau::auswahlBeenden)
                }
                IconButton(onClick = bau::zurueck, enabled = auftraege.isNotEmpty(),
                    modifier = Modifier.testTag("bau-undo").semantics { contentDescription = "Rückgängig" }) {
                    Symbol(Zeichen.LinksDrehen)
                }
                IconButton(onClick = bau::minimieren,
                    modifier = Modifier.semantics { contentDescription = "Baumodus minimieren" }) { Symbol(Zeichen.Minimieren) }
            }
        }
    }
    if (seefahrt && probe != null) SeefahrtDialog(probe, bau.von, { seefahrt = false }) { ziel ->
        seefahrt = false
        if (bau.von == null) bau.auswahlBeenden()
        bau.tippen(ziel)
        val mitte = requireNotNull(probe.karte).hexagon.zentrum
        val punkt = ziel.brettPunkt(mitte)
        kamera.setzeFokus(punkt.x, punkt.z)
    }
    if (bau.details) BauplanDialog(bau, plan, stand, ebene.aktiv, beschaffen, handel, ausLager, zukauf)
}

@Composable
private fun Streckenvorschau(strecke: Bauvorhaben) {
    var aufgeklappt by remember(strecke) { mutableStateOf(false) }
    val kosten = remember(strecke) { strecke.kosten }
    Text(remember(strecke) { strecke.streckenLage() }, style = MaterialTheme.typography.bodySmall)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp),
        itemVerticalAlignment = Alignment.CenterVertically) {
        Text("Baukosten · ${kosten.alsKostenText()}", style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { aufgeklappt = !aufgeklappt }) {
            Text(if (aufgeklappt) "Kanten ausblenden" else "Kanten anzeigen")
        }
    }
    if (aufgeklappt) Text(strecke.auftraege.joinToString("\n") { it.ziel.anzeigeText() },
        style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun BauplanDialog(
    bau: Bauzustand, plan: GepruefterBauplan?, stand: SpielZustand, aktiv: Boolean,
    beschaffen: ((Rohstoff, Int) -> Unit)?, handel: Bauhandel?, ausLager: ((List<List<SpielEreignis>>) -> Boolean)?,
    zukauf: ((List<List<SpielEreignis>>, Map<Rohstoff, Int>) -> Boolean)?,
) {
    val entwurf = bau.entwurf
    val auftraege = entwurf.auftraege
    val ereignisse = entwurf.vorhaben.map { vorhaben -> vorhaben.auftraege.map { it.ereignis } }
    val bestand = stand.spieler.firstOrNull { it.id == stand.aktiverSpieler }?.rohstoffe.orEmpty()
    val scope = rememberCoroutineScope()
    var angebote by remember(entwurf) { mutableStateOf(false) }
    LaunchedEffect(plan?.quelle) { if (plan?.fehlende?.isEmpty() == true) angebote = false }
    fun zurueck() {
        if (angebote) angebote = false else bau.details = false
    }
    var loeschen by remember { mutableStateOf(false) }
    var beschaeftigt by remember(plan?.quelle) { mutableStateOf(false) }
    val aktuell by rememberUpdatedState(plan?.quelle)
    val bereit = aktiv && !beschaeftigt && auftraege.isNotEmpty() && plan != null
    fun uebernehmen(mitEinkauf: Boolean) {
        if (!bereit || beschaeftigt || plan.quelle != aktuell || auftraege !== bau.auftraege) return
        beschaeftigt = true
        val ok = if (mitEinkauf) zukauf?.invoke(ereignisse, plan.fehlende) else ausLager?.invoke(ereignisse)
        if (ok == true) bau.verwerfen() else {
            bau.fehler = "Übernahme abgelehnt. Der Entwurf bleibt erhalten."
            beschaeftigt = false
        }
    }
    SpielDialog(onDismissRequest = ::zurueck, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.padding(14.dp).widthIn(max = 650.dp).fillMaxWidth().fillMaxHeight(.87f),
            shape = RoundedCornerShape(16.dp)) {
            Column {
                Row(Modifier.fillMaxWidth().background(Tannengruen).padding(horizontal = 15.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (angebote) "Angebote für den Bauplan" else "Bauplan · ${entwurf.vorhaben.size} Vorhaben", Modifier.weight(1f), color = Elfenbein,
                        style = MaterialTheme.typography.titleLarge)
                    SpielTaste(if (angebote) "Zum Bauplan" else "Zur Karte", Zeichen.Zurueck, beiKlick = ::zurueck)
                }
                if (angebote && handel != null) {
                    if (plan == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else Bauangebote(plan, handel, Modifier.weight(1f).fillMaxWidth())
                    return@Column
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (auftraege.isEmpty()) item { Text("Der Bauplan ist leer.") }
                    itemsIndexed(entwurf.vorhaben) { index, vorhaben ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${index + 1}. ${vorhaben.titel}", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                            TextButton(modifier = Modifier.semantics {
                                contentDescription = "Vorhaben ${index + 1} entfernen"
                            }, enabled = bereit, onClick = {
                                if (beschaeftigt) return@TextButton
                                beschaeftigt = true
                                val rest = entwurf.ohne(index)
                                scope.launch {
                                    val probe = withContext(Dispatchers.Default) {
                                        projiziereBauauftraege(stand, rest.auftraege) { ensureActive() }
                                    }
                                    if (aktuell != plan?.quelle || bau.auftraege !== auftraege) return@launch
                                    if (probe.isSuccess) bau.entferne(rest)
                                    else bau.fehler = "Ein späteres Vorhaben benötigt diesen Schritt. " +
                                        probe.exceptionOrNull()?.message.orEmpty()
                                    beschaeftigt = false
                                }
                            }) { Text("Entfernen") }
                        }
                        val auftrag = vorhaben.einzelauftrag
                        if (auftrag == null) Streckenvorschau(vorhaben)
                        else Bauvorschau(auftrag.ziel, auftrag.ereignis, auftrag.kosten, emptyMap(), plan?.projektion?.getOrNull())
                        HorizontalDivider(Modifier.padding(top = 8.dp))
                    }
                    if (plan != null && auftraege.isNotEmpty()) item {
                        Text("Bedarf und Lager", style = MaterialTheme.typography.titleMedium)
                        plan.kosten.forEach { (art, anzahl) ->
                            val fehlt = plan.fehlende[art] ?: 0
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Image(painterResource(art.rohstoffIconPfad()), null, Modifier.size(32.dp))
                                Text("${art.bauName()} · $anzahl benötigt · ${bestand[art] ?: 0} im Lager",
                                    Modifier.weight(1f).padding(horizontal = 8.dp))
                                if (fehlt > 0) TextButton(enabled = beschaffen != null, onClick = {
                                    bau.details = false
                                    beschaffen?.invoke(art, fehlt)
                                }) { Text("$fehlt beschaffen") }
                            }
                        }
                        Text("Marktwert · ${marktpreisSumme(plan.kosten, stand.marktpreise).alsPreisText()}")
                        if (plan.fehlende.isNotEmpty()) {
                            Text("Fehlmenge · ${plan.fehlende.alsKostenText()}", color = blattFarben.warnung)
                            plan.einkauf.getOrNull()?.forEach {
                                Text("${it.menge} × ${it.rohstoff.bauName()} · ${it.preis.zuMarkString()}")
                            }
                        }
                    }
                }
                val problem = bau.fehler ?: plan?.projektion?.exceptionOrNull()?.message
                    ?: plan?.einkauf?.exceptionOrNull()?.message
                if (problem != null) Text(problem, Modifier.padding(horizontal = 16.dp), color = blattFarben.warnung)
                FlowRow(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { loeschen = true }, enabled = auftraege.isNotEmpty()) { Text("Verwerfen") }
                    if (plan != null && plan.fehlende.isNotEmpty()) {
                        if (handel != null) OutlinedButton(onClick = { angebote = true }, enabled = bereit,
                            modifier = Modifier.testTag("bau-angebote-einholen")) { Text("Angebote einholen") }
                        val preis = plan.einkauf.getOrNull()?.fold(Geld.NULL) { summe, e -> summe + e.preis }
                        Button(onClick = { uebernehmen(true) }, enabled = bereit && zukauf != null && preis != null) {
                            Text(if (preis == null) "Zukauf nicht möglich" else "Mit Zukauf für ${preis.zuMarkString()} in den Zugplan")
                        }
                    } else Button(onClick = { uebernehmen(false) },
                        enabled = bereit && ausLager != null && plan?.lager?.isSuccess == true) {
                        Text("Aus Lager in den Zugplan")
                    }
                }
            }
        }
    }
    if (loeschen) SpielHinweis(onDismissRequest = { loeschen = false }, title = { Text("Bauentwurf verwerfen?") },
        confirmButton = { TextButton(onClick = bau::verwerfen) { Text("Verwerfen") } },
        dismissButton = { TextButton(onClick = { loeschen = false }) { Text("Abbrechen") } })
}

@Composable
internal fun EinheitenAuswahl(modifier: Modifier, auswahl: (SpielKartenWerkzeug) -> Unit) {
    var offen by remember { mutableStateOf(false) }
    Surface(modifier, shape = RoundedCornerShape(12.dp), color = Tannengruen) {
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            SpielTaste("Einheiten", Zeichen.Ebenen, betont = offen) { offen = !offen }
            if (offen) listOf(SpielKartenWerkzeug.PANZER_BAUEN, SpielKartenWerkzeug.KRIEGSSCHIFF_BAUEN).forEach {
                SpielTaste(it.beschriftung, Zeichen.Neu) { auswahl(it) }
            }
        }
    }
}
