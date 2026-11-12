package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RohstoffKostenGrafik

import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RegelwerkAbschnitt
import de.teutonstudio.zentralbank.protokoll.ArbeitsbereichAntwortDto

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.Zoom
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.compose.cartesian.data.LineCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer.LineProvider.Companion.series
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielBeobachtung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielerBeobachtung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.AussenhandelsBilanzBeobachtung
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.FeldAnlage
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.schnittstelle.DiagrammLegendenEintrag
import de.teutonstudio.zentralbank.schnittstelle.UmschaltbareDiagrammLegende
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.bauteilIconPfadOderNull
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rohstoffIconPfad
import de.teutonstudio.zentralbank.schnittstelle.farbe
import de.teutonstudio.zentralbank.schnittstelle.lesbareSchriftfarbe
import de.teutonstudio.zentralbank.schnittstelle.markAchsenFormatter
import de.teutonstudio.zentralbank.schnittstelle.rememberDiagrammLegendenStatus
import de.teutonstudio.zentralbank.schnittstelle.rememberLinienMitGepunkteterAktuellerRunde
import de.teutonstudio.zentralbank.schnittstelle.rememberVollrundenachse
import de.teutonstudio.zentralbank.schnittstelle.seriesMitGepunkteterAktuellerRunde
import de.teutonstudio.zentralbank.schnittstelle.stueckAchsenFormatter

/**
 * Vollständige Mehrspieler-HUD. Sie verwendet nur die vom Host gelieferte
 * Beobachtung und konkrete erlaubte Aktionen; der Client leitet keine Aktion
 * aus einer Kartenposition oder einem Preis selbst ab.
 */
@Composable
fun WlanPartieHud(
    ui: SpielUiZustand,
    beiAktion: (SpielInteraktion) -> Unit,
    beiVerlassen: () -> Unit,
    modifier: Modifier = Modifier,
    geraeteSpieler: List<String> = emptyList(),
    betrachteterSpieler: String? = null,
    beiSpielerwechsel: (String) -> Unit = {},
    arbeitsbereichAntwort: ArbeitsbereichAntwortDto? = null,
    beiArbeitsbereichAenderung: (SpielEventArbeitsbereich) -> Unit = {},
    beiEntwurfAusfuehren: ((SpielInteraktion, (Boolean) -> Unit) -> Unit)? = null,
    planAntwort: de.teutonstudio.zentralbank.protokoll.SpielBeobachtungAntwortDto? = null,
    beiPlanAendern: (String?, SpielAktion?) -> Unit = { _, _ -> },
    beiLegacyPreisAendern: (String, Geld) -> Unit = { _, _ -> },
    beiPlanAlternativen: (String, (List<SpielAktion>) -> Unit) -> Unit = { _, ergebnis -> ergebnis(emptyList()) },
) {
    val beobachtung = ui.beobachtung ?: run {
        SpielUiBildschirm(ui, beiAktion, modifier)
        return
    }
    var arbeitsbereich by remember(beobachtung.betrachtenderSpieler) {
        mutableStateOf(SpielEventArbeitsbereich())
    }
    var arbeitsbereichFehler by remember(beobachtung.betrachtenderSpieler) { mutableStateOf<String?>(null) }
    LaunchedEffect(
        arbeitsbereichAntwort?.revision,
        beobachtung.betrachtenderSpieler,
        beobachtung.zug?.zugId,
        beobachtung.zug?.phase,
    ) {
        val geladen = arbeitsbereichAntwort
            ?.takeIf { it.spieler == beobachtung.betrachtenderSpieler.wert }
            ?.let { antwort ->
                arbeitsbereichFehler = null
                SpielEventArbeitsbereichCodec.dekodieren(antwort.eventSchemaVersion, antwort.inhalt)
                    .onFailure { arbeitsbereichFehler = "Der Arbeitsbereich konnte nicht wiederhergestellt werden." }
                    .getOrDefault(SpielEventArbeitsbereich())
            } ?: arbeitsbereich
        val abgeglichen = SpielEventReducer.phaseAbgleichen(
            geladen,
            beobachtung.zug?.zugId?.takeIf { beobachtung.runde > 0 },
            beobachtung.zug?.phase?.toString()?.takeIf { beobachtung.runde > 0 },
        )
        val validiert = SpielEventReducer.neuValidieren(abgeglichen, ui.revision) { event ->
            when (val inhalt = event.inhalt) {
                is SpielEventInhalt.Aktionsentwurf ->
                    ui.erlaubteAktionen.any { it.toString() == inhalt.felder["aktion"] }
                is SpielEventInhalt.Kartenentwurf ->
                    ui.erlaubteAktionen.any { it.kartenAuswahlSchluessel() == inhalt.werkzeug }
                else -> true
            }
        }
        arbeitsbereich = validiert
        if (validiert != geladen) beiArbeitsbereichAenderung(validiert)
    }
    fun speichern(neu: SpielEventArbeitsbereich) {
        arbeitsbereich = neu
        beiArbeitsbereichAenderung(neu)
    }
    fun kartenEntwurfOeffnen(schluessel: String) {
        speichern(
            SpielEventReducer.entwurfOeffnen(
                arbeitsbereich,
                SpielEventInhalt.Kartenentwurf(
                    werkzeug = schluessel,
                    ortsauswahlAktiv = true,
                ),
                basisRevision = arbeitsbereichAntwort?.revision,
            ),
        )
    }
    fun aktionsEntwurfOeffnen(interaktion: SpielInteraktion) {
        speichern(
            SpielEventReducer.entwurfOeffnen(
                arbeitsbereich,
                SpielEventInhalt.Aktionsentwurf(
                    aktionsart = interaktion.beschriftung,
                    felder = mapOf("aktion" to interaktion.aktion.toString()),
                ),
                basisRevision = ui.revision,
            ),
        )
    }
    val aktivesEvent = arbeitsbereich.events.firstOrNull { it.id == arbeitsbereich.aktivesEventId }
    val kartenAuswahl = (aktivesEvent?.inhalt as? SpielEventInhalt.Kartenentwurf)?.werkzeug
    val eigeneWirtschaft = beobachtung.eigeneWirtschaft
    val istAmZug = beobachtung.zug?.aktiverSpieler == beobachtung.betrachtenderSpieler
    val auswahlAktiv = remember(ui.erlaubteAktionen, kartenAuswahl) {
        kartenAuswahl?.let { schluessel ->
            ui.erlaubteAktionen.any { it.kartenAuswahlSchluessel() == schluessel }
        } ?: true
    }
    LaunchedEffect(auswahlAktiv) {
        if (!auswahlAktiv && aktivesEvent?.inhalt is SpielEventInhalt.Kartenentwurf) {
            speichern(SpielEventReducer.schliessen(arbeitsbereich, aktivesEvent.id))
        }
    }

    SpielEventHost(
        arbeitsbereich = arbeitsbereich,
        beiAenderung = ::speichern,
        modifier = modifier.fillMaxSize(),
        spielbrett = {
            SpielUiBildschirm(
                ui = ui,
                beiAktion = beiAktion,
                modifier = Modifier.fillMaxSize(),
                interaktionSichtbar = { interaktion ->
                    kartenAuswahl == null || interaktion.aktion.kartenAuswahlSchluessel() == kartenAuswahl
                },
                globaleAktionenSichtbar = false,
            )
            if (geraeteSpieler.size > 1) {
                Row(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = 76.dp, end = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    geraeteSpieler.forEach { spieler ->
                        if (spieler == betrachteterSpieler) Button(onClick = {}) { Text(spieler) }
                        else TextButton(onClick = { beiSpielerwechsel(spieler) }) { Text(spieler) }
                    }
                }
            }
            WlanKopfLeiste(beobachtung, eigeneWirtschaft, Modifier.align(Alignment.TopCenter))
            WlanSeitenLeiste(
                istAmZug = istAmZug,
                beiBereich = { bereich ->
                    if (bereich == WlanHudBereich.AKTIONEN) {
                        arbeitsbereich.events.firstOrNull { it.istPhase }?.let {
                            speichern(SpielEventReducer.umschalten(arbeitsbereich, it.id))
                        }
                    } else {
                        val seite = when (bereich) {
                            WlanHudBereich.SALDO -> EventDatenseite.SALDO
                            WlanHudBereich.SCHULDEN -> EventDatenseite.SCHULDEN
                            WlanHudBereich.MARKTPLATZ -> EventDatenseite.MARKTPLATZ
                            WlanHudBereich.AUSSENHANDEL -> EventDatenseite.AUSSENHANDEL
                            WlanHudBereich.AKTIONEN -> error("bereits behandelt")
                        }
                        speichern(SpielEventReducer.datenseiteOeffnen(arbeitsbereich, seite))
                    }
                },
                beiAuswahlAufheben = {
                    aktivesEvent?.takeIf { it.inhalt is SpielEventInhalt.Kartenentwurf }?.let {
                        speichern(SpielEventReducer.schliessen(arbeitsbereich, it.id))
                    }
                },
                beiVerlassen = beiVerlassen,
                modifier = Modifier.align(Alignment.CenterStart),
            )
        },
    ) { event, _ ->
        when (val inhalt = event.inhalt) {
            is SpielEventInhalt.Phase -> Column {
                planAntwort?.plan?.let { plan ->
                    PhasenPlanUebersicht(
                        plan, planAntwort.planKonflikte,
                        beiAendern = { id, ersatz -> beiPlanAendern(id, ersatz) },
                        beiZuruecksetzen = { beiPlanAendern(null, null) },
                        beiAbschluss = { beiAktion(SpielInteraktionsKatalog.zuordnen(
                            if (plan.phase == ZugPhase.Prozug) SpielAktion.ProzugAbschliessen(plan.zugId) else SpielAktion.ZugBeenden,
                        )) },
                        beiAlternativen = beiPlanAlternativen,
                        beiLegacyPreisAendern = beiLegacyPreisAendern,
                    )
                }
                planAntwort?.einigungen.orEmpty().forEach { einigung ->
                    Text(planAktionsText(einigung.aktion) + ": " + when (einigung.status) {
                        de.teutonstudio.zentralbank.fachlogik.planung.EinigungsStatus.AUSSTEHEND -> "wartet auf Phasenabschluss"
                        de.teutonstudio.zentralbank.fachlogik.planung.EinigungsStatus.AUFGEHOBEN -> "aufgehoben"
                        de.teutonstudio.zentralbank.fachlogik.planung.EinigungsStatus.AUSGEFUEHRT -> "ausgeführt"
                    })
                }
                WlanAktionen(
                aktionen = ui.erlaubteAktionen,
                istAmZug = istAmZug,
                beiAktion = ::aktionsEntwurfOeffnen,
                beiKartenAuswahl = ::kartenEntwurfOeffnen,
            )
            }
            is SpielEventInhalt.Datenseite -> when (inhalt.seite) {
                EventDatenseite.SALDO -> WlanSaldo(beobachtung)
                EventDatenseite.SCHULDEN -> WlanSchulden(beobachtung, ui.erlaubteAktionen, ::aktionsEntwurfOeffnen)
                EventDatenseite.MARKTPLATZ -> WlanMarktplatz(
                    beobachtung = beobachtung,
                    aktionen = ui.erlaubteAktionen,
                    beiAktion = ::aktionsEntwurfOeffnen,
                    beiKartenAuswahl = ::kartenEntwurfOeffnen,
                )
                EventDatenseite.AUSSENHANDEL -> WlanAussenhandel(
                    beobachtung = beobachtung,
                    aktionen = ui.erlaubteAktionen,
                    beiAktion = ::aktionsEntwurfOeffnen,
                )
            }
            is SpielEventInhalt.Aktionsentwurf -> {
                val aktion = ui.erlaubteAktionen.firstOrNull { it.toString() == inhalt.felder["aktion"] }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(inhalt.aktionsart, style = MaterialTheme.typography.titleMedium)
                    Text(if (aktion == null) "Diese Aktion ist im aktuellen Spielstand nicht mehr erlaubt." else "Aktion zur Planung hinzufügen.")
                    Button(
                        enabled = aktion != null,
                        onClick = {
                            aktion?.let {
                                val interaktion = SpielInteraktionsKatalog.zuordnen(it)
                                val ausfuehren = beiEntwurfAusfuehren
                                if (ausfuehren == null) beiAktion(interaktion)
                                else ausfuehren(interaktion) { erfolgreich ->
                                    if (erfolgreich) {
                                        speichern(SpielEventReducer.schliessen(arbeitsbereich, event.id))
                                    } else {
                                        speichern(SpielEventReducer.aktualisieren(
                                            arbeitsbereich,
                                            event.copy(
                                                ungueltig = true,
                                                meldung = "Die Aktion wurde vom Host abgelehnt.",
                                            ),
                                        ))
                                    }
                                }
                            }
                        },
                    ) { Text("Übernehmen") }
                }
            }
            is SpielEventInhalt.Kartenentwurf -> Text("${inhalt.werkzeug.anzeigename()} auf dem Spielbrett auswählen.")
            is SpielEventInhalt.Handelsentwurf -> Text("Handelsentwurf")
            is SpielEventInhalt.Anleiheentwurf -> Text("Anleiheentwurf")
        }
    }

    arbeitsbereichFehler?.let {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {},
            title = { Text("Arbeitsbereich beschädigt") },
            text = { Text(it) },
            confirmButton = {
                Button(onClick = {
                    arbeitsbereichFehler = null
                    speichern(SpielEventArbeitsbereich())
                }) { Text("Diesen Arbeitsbereich zurücksetzen") }
            },
        )
    }
}

private enum class WlanHudBereich(val titel: String) {
    SALDO("Saldo"),
    SCHULDEN("Schulden"),
    MARKTPLATZ("Marktplatz"),
    AUSSENHANDEL("Außenhandel"),
    AKTIONEN("Aktionen"),
}

@Composable
private fun WlanKopfLeiste(
    beobachtung: SpielBeobachtung,
    spieler: SpielerBeobachtung,
    modifier: Modifier,
) {
    Surface(
        modifier = modifier.padding(start = 136.dp, end = 12.dp, top = 12.dp).fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        tonalElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.padding(8.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.width(135.dp)) {
                Text("Ansicht: ${spieler.name}", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(spieler.geld.zuMarkString(), style = MaterialTheme.typography.labelMedium)
                val aktiverName = beobachtung.zug?.aktiverSpieler?.let { id ->
                    beobachtung.spieler.firstOrNull { it.id == id }?.name ?: id.wert
                } ?: "–"
                Text(
                    "Aktiv: $aktiverName · Runde ${beobachtung.runde} · " +
                        (beobachtung.zug?.phase?.anzeigename() ?: "kein Zug"),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Rohstoff.entries.forEach { rohstoff ->
                val menge = spieler.rohstoffe.firstOrNull { it.rohstoff == rohstoff }?.menge ?: 0
                val farbe = rohstoff.farbe
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = farbe,
                    contentColor = farbe.lesbareSchriftfarbe(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Image(
                            painter = painterResource(rohstoff.rohstoffIconPfad()),
                            contentDescription = rohstoff.anzeigename(),
                            modifier = Modifier.height(26.dp),
                            contentScale = ContentScale.Fit,
                        )
                        Text(rohstoff.anzeigename(), style = MaterialTheme.typography.labelSmall)
                        Text(menge.toString(), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun WlanSeitenLeiste(
    istAmZug: Boolean,
    beiBereich: (WlanHudBereich) -> Unit,
    beiAuswahlAufheben: () -> Unit,
    beiVerlassen: () -> Unit,
    modifier: Modifier,
) {
    Surface(
        modifier = modifier.padding(start = 12.dp, top = 72.dp, bottom = 12.dp),
        shape = MaterialTheme.shapes.large,
        tonalElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier.padding(7.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            WlanHudBereich.entries.forEach { bereich ->
                OutlinedButton(onClick = { beiBereich(bereich) }, modifier = Modifier.fillMaxWidth()) {
                    Text(bereich.titel)
                }
            }
            if (!istAmZug) Text("Handel verfügbar\nBau und Krieg warten auf deinen Zug.", style = MaterialTheme.typography.labelSmall)
            TextButton(onClick = beiAuswahlAufheben) { Text("Kartenauswahl aufheben") }
            TextButton(onClick = beiVerlassen) { Text("Verbindung verlassen") }
        }
    }
}

@Composable
private fun WlanSaldo(beobachtung: SpielBeobachtung) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        beobachtung.spieler.forEach { spieler ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(spieler.name, style = MaterialTheme.typography.titleMedium)
                    Text("Geld: ${spieler.geld.zuMarkString()} · Marktwert: ${spieler.marktwert.zuMarkString()}")
                    Text("Rohstoffe: ${spieler.rohstoffe.filter { it.menge > 0 }.joinToString { "${it.rohstoff.anzeigename()} ${it.menge}" }.ifBlank { "keine" }}")
                    Text("Bauteile: ${spieler.bauteile.filter { it.menge > 0 }.joinToString { "${it.bauteil.anzeigename()} ${it.menge}" }.ifBlank { "keine" }}")
                }
            }
        }
    }
}

@Composable
private fun WlanSchulden(
    beobachtung: SpielBeobachtung,
    aktionen: List<SpielAktion>,
    beiAktion: (SpielInteraktion) -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        beobachtung.spieler.flatMap { it.offeneEigeneAnleihen }.forEach { anleihe ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("${anleihe.emittent.wert}: ${anleihe.nennwert.zuMarkString()}")
                    Text("Zins ${anleihe.zinsBasispunkte / 100.0}% · fällig in Runde ${anleihe.faelligkeitsRunde}")
                }
            }
        }
        if (beobachtung.spieler.all { it.offeneEigeneAnleihen.isEmpty() }) Text("Keine offenen Anleihen.")
        WlanAktionsListe(
            aktionen.filter { it is SpielAktion.AnleiheFreiwilligZurueckkaufen || it is SpielAktion.AnleiheAufstocken || it is SpielAktion.AnleiheEmittieren },
            beiAktion,
        )
    }
}

@Composable
private fun WlanMarktplatz(
    beobachtung: SpielBeobachtung,
    aktionen: List<SpielAktion>,
    beiAktion: (SpielInteraktion) -> Unit,
    beiKartenAuswahl: (String) -> Unit,
) {
    val bauKarten = remember(aktionen) { aktionen.mapNotNull { it.kartenAuswahlSchluessel() }.distinct() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Rohstoffpreise", style = MaterialTheme.typography.titleMedium)
        WlanPreisDiagramm(beobachtung)
        beobachtung.markt.preise.forEach { preis ->
            val farbe = preis.rohstoff.farbe
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = farbe,
                    contentColor = farbe.lesbareSchriftfarbe(),
                ),
            ) {
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(preis.rohstoff.rohstoffIconPfad()),
                            contentDescription = preis.rohstoff.anzeigename(),
                            modifier = Modifier.height(32.dp),
                            contentScale = ContentScale.Fit,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(preis.rohstoff.anzeigename())
                    }
                    Text(preis.preis.zuMarkString(), fontWeight = FontWeight.Bold)
                }
            }
        }
        Text("Gebäude wählen", style = MaterialTheme.typography.titleMedium)
        if (bauKarten.isEmpty()) Text("Bauen ist nur im eigenen Epizug verfügbar.")
        bauKarten.filter { it.startsWith("bau:") }.forEach { schluessel ->
            WlanBauKarte(
                schluessel = schluessel,
                aktion = aktionen.first { it.kartenAuswahlSchluessel() == schluessel },
                beiKlick = { beiKartenAuswahl(schluessel) },
            )
        }
        Text("Handelsangebote", style = MaterialTheme.typography.titleMedium)
        WlanAktionsListe(aktionen.filterIsInstance<SpielAktion.HandelsangebotErstellen>(), beiAktion)
    }
}

@Composable
private fun WlanPreisDiagramm(beobachtung: SpielBeobachtung) {
    val historie = beobachtung.preisHistorie
    if (historie.isEmpty()) {
        Text("Noch keine Preisentwicklung vorhanden.")
        return
    }
    val legende = remember(historie) {
        Rohstoff.entries.map { rohstoff ->
            DiagrammLegendenEintrag(
                id = "wlan-preis:${rohstoff.name}",
                bezeichnung = rohstoff.anzeigename(),
                farbe = rohstoff.farbe,
            )
        }
    }
    val legendenStatus = rememberDiagrammLegendenStatus(legende)
    val sichtbare = legende.filter { legendenStatus.istSichtbar(it.id) }
    val modell = remember(historie, sichtbare) {
        val reihen = sichtbare.mapNotNull { eintrag ->
            val rohstoff = Rohstoff.valueOf(eintrag.id.substringAfter(':'))
            historie.mapNotNull { snapshot ->
                snapshot.preise.firstOrNull { it.rohstoff == rohstoff }?.let { preis ->
                    snapshot.zeitpunkt.achsenPosition to preis.preis.zuDiagrammMark()
                }
            }.takeIf { it.isNotEmpty() }
        }
        if (reihen.isEmpty()) null else CartesianChartModel(
            LineCartesianLayerModel.build {
                reihen.forEach { werte ->
                    seriesMitGepunkteterAktuellerRunde(
                        x = werte.map(Pair<Int, Double>::first),
                        y = werte.map(Pair<Int, Double>::second),
                        aktuelleRundeX = werte.last().first,
                    )
                }
            },
        )
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(8.dp)) {
            Text("Preishistorie", style = MaterialTheme.typography.titleMedium)
            if (modell == null) {
                Text("Für die gewählten Rohstoffe liegen noch keine Preiswerte vor.")
            } else {
                CartesianChartHost(
                    modifier = Modifier.fillMaxWidth().height(280.dp),
                    chart = rememberCartesianChart(
                        rememberLineCartesianLayer(
                            lineProvider = series(*rememberLinienMitGepunkteterAktuellerRunde(sichtbare).toTypedArray()),
                        ),
                        endAxis = VerticalAxis.rememberEnd(valueFormatter = markAchsenFormatter),
                        bottomAxis = rememberVollrundenachse(),
                    ),
                    model = modell,
                    scrollState = rememberVicoScrollState(),
                    zoomState = rememberVicoZoomState(initialZoom = Zoom.Content),
                )
            }
            UmschaltbareDiagrammLegende(legende, legendenStatus)
        }
    }
}

@Composable
private fun WlanBauKarte(
    schluessel: String,
    aktion: SpielAktion,
    beiKlick: () -> Unit,
) {
    val bauteil = aktion.zuBauteilTypOderNull()
    val farbe = bauteil?.farbe ?: MaterialTheme.colorScheme.secondaryContainer
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = beiKlick,
        colors = CardDefaults.cardColors(
            containerColor = farbe,
            contentColor = farbe.lesbareSchriftfarbe(),
        ),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            bauteil?.bauteilIconPfadOderNull()?.let { pfad ->
                Image(
                    painter = painterResource(pfad),
                    contentDescription = schluessel.anzeigename(),
                    modifier = Modifier.height(46.dp),
                    contentScale = ContentScale.Fit,
                )
                Spacer(Modifier.width(12.dp))
            }
            Column {
                Text(schluessel.anzeigename(), style = MaterialTheme.typography.titleMedium)
                bauteil?.kosten?.takeIf { it.isNotEmpty() }?.let { kosten ->
                    Text(kosten.entries.joinToString { "${it.value} ${it.key.anzeigename()}" })
                    RohstoffKostenGrafik(kosten)
                }
            }
        }
    }
}

@Composable
private fun WlanAussenhandel(
    beobachtung: SpielBeobachtung,
    aktionen: List<SpielAktion>,
    beiAktion: (SpielInteraktion) -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Außenhandel", style = MaterialTheme.typography.titleMedium)
        Text("Handel ist auch außerhalb des eigenen Zuges möglich.")
        WlanAussenhandelsBilanz(beobachtung.aussenhandelsHistorie)
        Rohstoff.entries.forEach { rohstoff ->
            val preis = beobachtung.markt.preise.firstOrNull { it.rohstoff == rohstoff }?.preis
            val rohstoffAktionen = aktionen.filterIsInstance<SpielAktion.MitAuslandHandeln>().filter { it.rohstoff == rohstoff }
            val farbe = rohstoff.farbe
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = farbe,
                    contentColor = farbe.lesbareSchriftfarbe(),
                ),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(rohstoff.rohstoffIconPfad()),
                            contentDescription = rohstoff.anzeigename(),
                            modifier = Modifier.height(36.dp),
                            contentScale = ContentScale.Fit,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(rohstoff.anzeigename(), style = MaterialTheme.typography.titleMedium)
                    }
                    Text("Marktpreis: ${preis?.zuMarkString() ?: "–"}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rohstoffAktionen.forEach { aktion ->
                            Button(onClick = { beiAktion(SpielInteraktionsKatalog.zuordnen(aktion)) }) {
                                Text(if (aktion.art == AussenhandelsArt.IMPORT) "Import" else "Export")
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class WlanBilanzEinheit(val titel: String) { MARK("Preis"), STUECK("Stk") }

@Composable
private fun WlanAussenhandelsBilanz(historie: List<AussenhandelsBilanzBeobachtung>) {
    if (historie.isEmpty()) {
        Text("Noch kein Außenhandel verbucht.")
        return
    }
    var einheit by remember { mutableStateOf(WlanBilanzEinheit.MARK) }
    val legende = remember(historie) {
        Rohstoff.entries.map { rohstoff ->
            DiagrammLegendenEintrag(
                id = "wlan-aussen:${rohstoff.name}",
                bezeichnung = rohstoff.anzeigename(),
                farbe = rohstoff.farbe,
            )
        }
    }
    val status = rememberDiagrammLegendenStatus(legende)
    val sichtbare = legende.filter { status.istSichtbar(it.id) }
    val modell = remember(historie, sichtbare, einheit) {
        val reihen = sichtbare.map { eintrag ->
            val rohstoff = Rohstoff.valueOf(eintrag.id.substringAfter(':'))
            historie.map { bilanz ->
                val wert = bilanz.werte.firstOrNull { it.rohstoff == rohstoff }
                bilanz.runde to when (einheit) {
                    WlanBilanzEinheit.MARK -> wert?.geld?.zuDiagrammMark() ?: 0.0
                    WlanBilanzEinheit.STUECK -> (wert?.menge ?: 0).toDouble()
                }
            }
        }
        CartesianChartModel(
            LineCartesianLayerModel.build {
                reihen.forEach { werte ->
                    seriesMitGepunkteterAktuellerRunde(
                        x = werte.map(Pair<Int, Double>::first),
                        y = werte.map(Pair<Int, Double>::second),
                        aktuelleRundeX = werte.last().first,
                    )
                }
            },
        )
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(8.dp)) {
            Text("Außenhandelsbilanz (kumuliert)", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WlanBilanzEinheit.entries.forEach { auswahl ->
                    FilterChip(
                        selected = einheit == auswahl,
                        onClick = { einheit = auswahl },
                        label = { Text(auswahl.titel) },
                    )
                }
            }
            CartesianChartHost(
                modifier = Modifier.fillMaxWidth().height(280.dp),
                chart = rememberCartesianChart(
                    rememberLineCartesianLayer(
                        lineProvider = series(*rememberLinienMitGepunkteterAktuellerRunde(sichtbare).toTypedArray()),
                    ),
                    endAxis = VerticalAxis.rememberEnd(
                        valueFormatter = if (einheit == WlanBilanzEinheit.MARK) {
                            markAchsenFormatter
                        } else {
                            stueckAchsenFormatter
                        },
                    ),
                    bottomAxis = rememberVollrundenachse(),
                ),
                model = modell,
                scrollState = rememberVicoScrollState(),
                zoomState = rememberVicoZoomState(initialZoom = Zoom.Content),
            )
            UmschaltbareDiagrammLegende(legende, status)
        }
    }
}

@Composable
private fun WlanAktionen(
    aktionen: List<SpielAktion>,
    istAmZug: Boolean,
    beiAktion: (SpielInteraktion) -> Unit,
    beiKartenAuswahl: (String) -> Unit,
) {
    val kriegsKarten = remember(aktionen) {
        aktionen.mapNotNull { it.kartenAuswahlSchluessel() }.filter { it.startsWith("krieg:") }.distinct()
    }
    val direkte = remember(aktionen) { aktionen.filter { it.kartenAuswahlSchluessel() == null } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Allgemeine Aktionen", style = MaterialTheme.typography.titleMedium)
        WlanAktionsListe(direkte, beiAktion)
        Text("Kriegshandlungen", style = MaterialTheme.typography.titleMedium)
        if (!istAmZug) Text("Kriegshandlungen sind nur im eigenen Epizug möglich.")
        kriegsKarten.forEach { schluessel ->
            Button(onClick = { beiKartenAuswahl(schluessel) }, modifier = Modifier.fillMaxWidth()) {
                Text(schluessel.anzeigename())
            }
        }
    }
}

@Composable
private fun WlanAktionsListe(aktionen: List<SpielAktion>, beiAktion: (SpielInteraktion) -> Unit) {
    aktionen.forEach { aktion ->
        OutlinedButton(
            onClick = { beiAktion(SpielInteraktionsKatalog.zuordnen(aktion)) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(SpielInteraktionsKatalog.zuordnen(aktion).beschriftung) }
    }
}

private fun SpielAktion.kartenAuswahlSchluessel(): String? = when (this) {
    is SpielAktion.HauptbahnhofPlatzieren -> "bau:Hauptbahnhof"
    is SpielAktion.EckGebaeudeBauen -> "bau:${typ.anzeigename()}"
    is SpielAktion.EckGebaeudeAufwerten -> "bau:${zu.anzeigename()} aufwerten"
    is SpielAktion.SchieneBauen -> "bau:Eisenbahnlinie"
    is SpielAktion.AnlageErrichten -> "bau:${anlage.anzeigename()}"
    is SpielAktion.BelegungAbreissen -> "bau:Belegung entfernen"
    is SpielAktion.SeewegEinrichten -> "bau:Seeweg einrichten"
    is SpielAktion.VerwaltungsruineReparieren -> "bau:Verwaltungsruine reparieren"
    is SpielAktion.VerwaltungsruineAbreissen -> "bau:Verwaltungsruine abreißen"
    is SpielAktion.KriegsEinheitBauen -> "krieg:${typ.name.lowercase().anzeigename()} bauen"
    is SpielAktion.KriegsEinheitEinsetzen -> "krieg:Einheit einsetzen"
    is SpielAktion.KriegsEinheitBewegen,
    is SpielAktion.KriegsEinheitenBewegen -> "krieg:Einheit bewegen"
    else -> null
}

private fun SpielAktion.zuBauteilTypOderNull(): BauteilTyp? = when (this) {
    is SpielAktion.HauptbahnhofPlatzieren -> BauteilTyp.HAUPTBAHNHOF
    is SpielAktion.EckGebaeudeBauen -> typ.zuBauteilTyp()
    is SpielAktion.EckGebaeudeAufwerten -> zu.zuBauteilTyp()
    is SpielAktion.SchieneBauen -> BauteilTyp.EISENBAHNLINIE
    is SpielAktion.AnlageErrichten -> when (val feldAnlage = anlage) {
        is FeldAnlage.Wirtschaftsregion -> feldAnlage.bauteil
        FeldAnlage.Geschaeftsbank -> BauteilTyp.GESCHAEFTSBANK
        is FeldAnlage.Abbaueinheit -> null
    }
    else -> null
}

private fun EckGebaeudeTyp.zuBauteilTyp(): BauteilTyp = when (this) {
    EckGebaeudeTyp.HAUPTBAHNHOF -> BauteilTyp.HAUPTBAHNHOF
    EckGebaeudeTyp.BAHNHOF -> BauteilTyp.BAHNHOF
    EckGebaeudeTyp.GROSSBAHNHOF -> BauteilTyp.GROSSBAHNHOF
    EckGebaeudeTyp.HAFEN -> BauteilTyp.HAFEN
    EckGebaeudeTyp.GROSSHAFEN -> BauteilTyp.GROSSHAFEN
}

private fun String.anzeigename(): String = substringAfter(':').replace('_', ' ')
    .replaceFirstChar { it.uppercase() }

private fun Rohstoff.anzeigename(): String = name.lowercase().anzeigename()
private fun BauteilTyp.anzeigename(): String = name.lowercase().anzeigename()
private fun EckGebaeudeTyp.anzeigename(): String = name.lowercase().anzeigename()
private fun FeldAnlage.anzeigename(): String = when (this) {
    is FeldAnlage.Wirtschaftsregion -> bauteil.anzeigename()
    is FeldAnlage.Abbaueinheit -> rohstoff.anzeigename()
    FeldAnlage.Geschaeftsbank -> "Geschäftsbank"
}
private fun ZugPhase.anzeigename(): String = when (this) {
    ZugPhase.Prozug -> "Prozug"
    ZugPhase.Epizug -> "Epizug"
}

private fun Geld.zuDiagrammMark(): Double {
    val wert = centWert.toDouble() / 100.0
    return when {
        wert == Double.POSITIVE_INFINITY -> Double.MAX_VALUE
        wert == Double.NEGATIVE_INFINITY -> -Double.MAX_VALUE
        else -> wert
    }
}
