package de.teutonstudio.zentralbank.schnittstelle.kategorien

import de.teutonstudio.zentralbank.fachlogik.auswertung.RundenAuswertung
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.bauteilIconPfadOderNull
import de.teutonstudio.zentralbank.R
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rohstoffIconPfad
import de.teutonstudio.zentralbank.spielui.archiv
import de.teutonstudio.zentralbank.schnittstelle.anzeigeText
import de.teutonstudio.zentralbank.fachlogik.modell.Basispunkte
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.belegeFuer
import de.teutonstudio.zentralbank.fachlogik.modell.frei
import de.teutonstudio.zentralbank.spielui.ArchivTaste
import de.teutonstudio.zentralbank.spielui.Wertetabelle
import de.teutonstudio.zentralbank.datenbank.zuMark
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RohstoffKostenGrafik
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.alsDomainRohstoffKosten

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import de.teutonstudio.zentralbank.schnittstelle.theme.SpielAuswahlmenue
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.times
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.Zoom
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.compose.cartesian.data.ColumnCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.data.LineCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer.LineProvider.Companion.series
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import de.teutonstudio.zentralbank.datenbank.Bauteil
import de.teutonstudio.zentralbank.datenbank.Ausland
import de.teutonstudio.zentralbank.datenbank.Rohstoffe
import de.teutonstudio.zentralbank.datenbank.Zahlungsmittel
import de.teutonstudio.zentralbank.datenbank.HandelsDaten
import de.teutonstudio.zentralbank.datenbank.Handelslinie
import de.teutonstudio.zentralbank.datenbank.JuristischePerson
import de.teutonstudio.zentralbank.datenbank.Spiel
import de.teutonstudio.zentralbank.datenbank.SpielZeitpunkt
import de.teutonstudio.zentralbank.datenbank.Spieler
import de.teutonstudio.zentralbank.datenbank.TestSpiel
import de.teutonstudio.zentralbank.datenbank.Verwaltungsstandort
import de.teutonstudio.zentralbank.datenbank.Wirtschaftsregionen
import de.teutonstudio.zentralbank.datenbank.entries
import de.teutonstudio.zentralbank.schnittstelle.farbe
import de.teutonstudio.zentralbank.schnittstelle.lesbareSchriftfarbe
import de.teutonstudio.zentralbank.datenbank.summeGeld
import de.teutonstudio.zentralbank.schnittstelle.DiagrammLegendenEintrag
import de.teutonstudio.zentralbank.schnittstelle.ModiPad15
import de.teutonstudio.zentralbank.schnittstelle.ModiPad5
import de.teutonstudio.zentralbank.schnittstelle.UmschaltbareDiagrammLegende
import de.teutonstudio.zentralbank.schnittstelle.bilanzDiagrammYBereich
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.zeigeBauteilPreis
import de.teutonstudio.zentralbank.schnittstelle.auslandFarbe
import de.teutonstudio.zentralbank.schnittstelle.eingabe.WarenkorbBearbeitenDialog
import de.teutonstudio.zentralbank.schnittstelle.erhalteSpielerFarben
import de.teutonstudio.zentralbank.schnittstelle.ganzzahligerStueckAchsenItemPlacer
import de.teutonstudio.zentralbank.schnittstelle.leererDiagrammEintrag
import de.teutonstudio.zentralbank.schnittstelle.leeresLinienDiagrammModell
import de.teutonstudio.zentralbank.schnittstelle.leeresSaeulenDiagrammModell
import de.teutonstudio.zentralbank.schnittstelle.markAchsenFormatter
import de.teutonstudio.zentralbank.schnittstelle.rememberDiagrammLegendenStatus
import de.teutonstudio.zentralbank.schnittstelle.rememberExklusivenDiagrammLegendenStatus
import de.teutonstudio.zentralbank.schnittstelle.rememberLinienMitGepunkteterAktuellerRunde
import de.teutonstudio.zentralbank.schnittstelle.rememberRundenachse
import de.teutonstudio.zentralbank.schnittstelle.rememberSaeulenMitGepunkteterAktuellerRunde
import de.teutonstudio.zentralbank.schnittstelle.rememberVollrundenachse
import de.teutonstudio.zentralbank.schnittstelle.richtungsAchsenFormatter
import de.teutonstudio.zentralbank.schnittstelle.rundenDiagrammMaxX
import de.teutonstudio.zentralbank.schnittstelle.rundenXWerteOhneSubrunden
import de.teutonstudio.zentralbank.schnittstelle.seriesMitGepunkteterAktuellerRunde

internal val MarktDiagrammZoom = SemanticsPropertyKey<Float>("MarktDiagrammZoom")
internal val MarktDiagrammScroll = SemanticsPropertyKey<Float>("MarktDiagrammScroll")
internal val MarktDiagrammReihen = SemanticsPropertyKey<List<String>>("MarktDiagrammReihen")
internal val MarktDiagrammKorbpreise = SemanticsPropertyKey<List<List<Int>>>("MarktDiagrammKorbpreise")

private enum class MarktpreisKategorie(
    val titel: String,
    val überschrift: String,
) {
    HANDELSGUETER("Preishistorie", "Preishistorie"),
    HANDELSDIFFERENZ("Innenbilanz", "Innenbilanz (kumuliert)"),
}

private enum class WarenkorbReihe {
    PREISINFLATIONSKORB,
    WARENKORB,
}

private enum class HandelsdifferenzEinheit(
    val titel: String,
    val achsenEinheit: String,
) {
    STUECK("Stk", "Stk"),
    MARK("ℳ", "ℳ"),
}

private val warenkorbMarktfarbe = Color(0xFF75658A)
private val preisinflationswarenkorbFarbe = Color(0xFF4D7A70)

private fun List<Map<Rohstoffe, Zahlungsmittel>>.zuWarenkorbpreisen(
    warenkorb: Map<Rohstoffe, Int>,
    preisinflationswarenkorb: Map<Rohstoffe, Int>,
): List<Map<WarenkorbReihe, Zahlungsmittel>> = map { preise ->
    mapOf(
        WarenkorbReihe.PREISINFLATIONSKORB to
            preisinflationswarenkorb.entries.summeGeld { (rohstoff, anzahl) ->
                (preise[rohstoff] ?: Zahlungsmittel()) * anzahl
            },
        WarenkorbReihe.WARENKORB to warenkorb.entries.summeGeld { (rohstoff, anzahl) ->
            (preise[rohstoff] ?: Zahlungsmittel()) * anzahl
        },
    )
}

@Composable
private fun List<List<Int>>.zuLinienChart(
    zeitpunkt: SpielZeitpunkt,
): CartesianChartModel? {
    val reihen = filter { werte -> werte.isNotEmpty() }
    return remember(reihen, zeitpunkt) {
        if (reihen.isEmpty()) return@remember null
        CartesianChartModel(
            LineCartesianLayerModel.build {
                reihen.forEach { werte ->
                    seriesMitGepunkteterAktuellerRunde(
                        x = werte.indices.toList(),
                        y = werte,
                        zeitpunkt = zeitpunkt,
                    )
                }
            }
        )
    }
}

@Composable
private fun List<Map<Rohstoffe, Int>>.zuStueckDifferenzChart(
    rohstoffe: List<Rohstoffe>,
): CartesianChartModel? = remember(this, rohstoffe) {
    if (isEmpty() || rohstoffe.isEmpty()) return@remember null
    CartesianChartModel(
        ColumnCartesianLayerModel.build {
            rohstoffe.forEach { rohstoff ->
                series(
                    x = rundenXWerteOhneSubrunden(size),
                    y = map { differenz -> differenz[rohstoff] ?: 0 },
                )
            }
        }
    )
}

private fun <A> List<Map<A, Zahlungsmittel>>.werteFuer(arg: A): List<Int> =
    map { werte -> werte[arg]?.toIntOderNull() ?: 0 }

@Composable
private fun LeeresMarktpreisDiagramm(zeitpunkt: SpielZeitpunkt) {
    Card(modifier = ModiPad5) {
        Column(modifier = ModiPad5) {
            Text(
                text = MarktpreisKategorie.HANDELSGUETER.überschrift,
                fontSize = 24.sp,
                modifier = ModiPad5,
            )
            Text(
                text = "Noch kein Marktpreis. Der erste abgeschlossene Spielerhandel " +
                    "legt den Preis des jeweiligen Rohstoffs fest.",
                modifier = ModiPad5,
            )
            CartesianChartHost(
                modifier = ModiPad5,
                chart = rememberCartesianChart(
                    rememberLineCartesianLayer(
                        lineProvider = series(
                            *rememberLinienMitGepunkteterAktuellerRunde(
                                listOf(leererDiagrammEintrag),
                            ).toTypedArray(),
                        ),
                    ),
                    endAxis = VerticalAxis.rememberEnd(
                        valueFormatter = markAchsenFormatter,
                    ),
                    bottomAxis = rememberRundenachse(zeitpunkt),
                ),
                model = leeresLinienDiagrammModell(
                    rundenDiagrammMaxX(zeitpunkt, rundenAnzahl = 0),
                ),
                scrollState = rememberVicoScrollState(),
                zoomState = rememberVicoZoomState(initialZoom = Zoom.Content),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun zeigeMarktplatz(
    spiel: Spiel,
    onTrade: (HandelsDaten) -> Unit = {},
    onWarenkorbAendern: (Map<Rohstoffe, Int>) -> Unit = {},
    beiBauteilKlick: (Bauteil) -> Unit = {},
    listenZustand: LazyGridState = rememberLazyGridState(
        cacheWindow = remember { LazyLayoutCacheWindow(aheadFraction = 0.5f, behindFraction = 0.5f) },
    ),
    fachzustand: SpielZustand? = null,
    beiHandel: (() -> Unit)? = null,
) {
    val marktpreise = spiel.marktpreise
    val inflationsWarenkorb = fachzustand?.inflationsWarenkorb?.mapKeys { it.key.zuRohstoffe() }
        ?: spiel.preisinflationswarenkorb
    val bauwerkMarktpreise = remember(marktpreise) { spiel.bauwerkMarktpreise }
    var marktpreisKategorie by remember { mutableStateOf(MarktpreisKategorie.HANDELSGUETER) }
    var handelsdifferenzEinheit by remember {
        mutableStateOf(HandelsdifferenzEinheit.STUECK)
    }
    var warenkorbDialogOffen by remember { mutableStateOf(false) }
    val isBuying = remember { mutableStateOf(false) }
    val isSelling = remember { mutableStateOf(false) }

    val inputResource = remember { mutableStateOf<Rohstoffe?>(null) }
    val inputPrice = remember { mutableFloatStateOf(0f) }
    val inputAmount = remember { mutableIntStateOf(0) }
    val inputAmountText = remember { mutableStateOf("") }
    val eingabeSpieler = remember { mutableStateOf<String?>(null) }

    val rohstoffe = Rohstoffe.entries.toList()
    val bauwerke = remember {
        listOf(
            Wirtschaftsregionen.entries.toList(),
            Verwaltungsstandort.entries.toList(),
            Handelslinie.entries.toList(),
        ).flatten()
    }
    val warenkorbReihen = WarenkorbReihe.entries.toList()
    val warenkorbpreise = remember(
        marktpreise,
        spiel.warenkorb,
        inflationsWarenkorb,
    ) {
        marktpreise.zuWarenkorbpreisen(
            warenkorb = spiel.warenkorb,
            preisinflationswarenkorb = inflationsWarenkorb,
        )
    }
    val rohstoffLegende = rohstoffe.map { rohstoff ->
        DiagrammLegendenEintrag(
            id = "rohstoff:${rohstoff.name}",
            symbol = rohstoff.rohstoffIconPfad(),
            bezeichnung = rohstoff.str,
            farbe = rohstoff.farbe,
        )
    }
    val bauwerkLegende = bauwerke.map { bauwerk ->
        DiagrammLegendenEintrag(
            id = "bauwerk:${bauwerk.str}",
            bezeichnung = bauwerk.anzeigeText,
            symbol = bauwerk.bauteilIconPfadOderNull(),
            farbe = bauwerk.farbe,
        )
    }
    val warenkorbLegende = listOf(
        DiagrammLegendenEintrag(
            id = "preisinflationswarenkorb",
            bezeichnung = "Inflationswarenkorb",
            symbol = R.drawable.market,
            farbe = preisinflationswarenkorbFarbe,
        ),
        DiagrammLegendenEintrag(
            id = "warenkorb",
            bezeichnung = "Vergleichskorb",
            symbol = R.drawable.handel,
            farbe = warenkorbMarktfarbe,
        ),
    )
    val handelsgueterLegende = rohstoffLegende + bauwerkLegende + warenkorbLegende
    val handelsgueterWerte = remember(
        marktpreise,
        bauwerkMarktpreise,
        warenkorbpreise,
    ) {
        rohstoffe.map { rohstoff -> marktpreise.werteFuer(rohstoff) } +
            bauwerke.map { bauwerk -> bauwerkMarktpreise.werteFuer(bauwerk) } +
            warenkorbReihen.map { reihe -> warenkorbpreise.werteFuer(reihe) }
    }
    val spielerFarben = erhalteSpielerFarben(spiel.spielerListe)
    val handelspersonen: List<JuristischePerson> =
        spiel.spielerListe.map { spieler -> spieler as JuristischePerson } + Ausland
    val spielerLegende = handelspersonen.map { person ->
        DiagrammLegendenEintrag(
            id = "handelsdifferenz-spieler:${person.name}",
            bezeichnung = person.name,
            symbol = if (person == Ausland) R.drawable.foreign else R.drawable.siedler,
            farbe = when (person) {
                is Spieler -> spielerFarben.getValue(person)
                Ausland -> auslandFarbe
                else -> Color.Gray
            },
        )
    }
    val spielerLegendenStatus = rememberExklusivenDiagrammLegendenStatus(spielerLegende)
    val ausgewaehlteHandelsperson = spielerLegende
        .firstOrNull { eintrag -> spielerLegendenStatus.istSichtbar(eintrag.id) }
        ?.let { eintrag ->
            handelspersonen.firstOrNull { person ->
                eintrag.id == "handelsdifferenz-spieler:${person.name}"
            }
        }

    val legende = when (marktpreisKategorie) {
        MarktpreisKategorie.HANDELSGUETER -> handelsgueterLegende
        MarktpreisKategorie.HANDELSDIFFERENZ -> rohstoffLegende
    }

    val legendenStatus = rememberDiagrammLegendenStatus(legende)
    val sichtbareIndizes = legende.indices.filter { index ->
        legendenStatus.istSichtbar(legende[index].id)
    }
    val sichtbareLegende = sichtbareIndizes.map(legende::get)
    val differenzen = if (marktpreisKategorie == MarktpreisKategorie.HANDELSDIFFERENZ) {
        ausgewaehlteHandelsperson?.let { person ->
            when (handelsdifferenzEinheit) {
                HandelsdifferenzEinheit.STUECK -> spiel.erhalteRohstoffHandelsstueckDifferenz(person).stueckJeRunde()
                HandelsdifferenzEinheit.MARK -> spiel.erhalteRohstoffHandelsmarkDifferenz(person)
            }
        }
    } else null
    val chartModel = if (sichtbareIndizes.isEmpty()) {
        null
    } else {
        when (marktpreisKategorie) {
            MarktpreisKategorie.HANDELSGUETER -> sichtbareIndizes
                .map(handelsgueterWerte::get)
                .zuLinienChart(spiel.aktuellerZeitpunkt)

            MarktpreisKategorie.HANDELSDIFFERENZ -> differenzen
                ?.let { differenz ->
                    val ausgewaehlteRohstoffe = sichtbareIndizes.map(rohstoffe::get)
                    when (handelsdifferenzEinheit) {
                        HandelsdifferenzEinheit.STUECK -> differenz
                            .zuStueckDifferenzChart(
                                ausgewaehlteRohstoffe,
                            )

                        HandelsdifferenzEinheit.MARK -> {
                            ausgewaehlteRohstoffe.map { rohstoff ->
                                differenz.map { runde -> runde[rohstoff] ?: 0 }
                            }.zuLinienChart(spiel.aktuellerZeitpunkt)
                        }
                    }
                }
        }
    }

    val diagrammEintraege = if (chartModel == null) {
        listOf(leererDiagrammEintrag)
    } else {
        sichtbareLegende
    }
    val rundenAnzahl = when (marktpreisKategorie) {
        MarktpreisKategorie.HANDELSGUETER -> handelsgueterWerte
            .maxOfOrNull(List<Int>::size)
            ?: 0

        MarktpreisKategorie.HANDELSDIFFERENZ -> marktpreise.size
    }
    val dargestelltesChartModel = chartModel ?: if (
        marktpreisKategorie == MarktpreisKategorie.HANDELSDIFFERENZ &&
        handelsdifferenzEinheit == HandelsdifferenzEinheit.STUECK
    ) {
        leeresSaeulenDiagrammModell((rundenAnzahl - 1).coerceAtLeast(1))
    } else {
        leeresLinienDiagrammModell(
            rundenDiagrammMaxX(spiel.aktuellerZeitpunkt, rundenAnzahl),
        )
    }
    val istLeereInnenhandelsbilanz =
        marktpreisKategorie == MarktpreisKategorie.HANDELSDIFFERENZ &&
            chartModel == null
    val yBereich = remember(istLeereInnenhandelsbilanz) {
        bilanzDiagrammYBereich(istLeer = istLeereInnenhandelsbilanz)
    }
    val linien = rememberLinienMitGepunkteterAktuellerRunde(diagrammEintraege)

    val linienScroll = rememberVicoScrollState()
    val linienZoom = rememberVicoZoomState(initialZoom = Zoom.Content)
    val stueckScroll = rememberVicoScrollState()
    val stueckZoom = rememberVicoZoomState(initialZoom = Zoom.Content)

    val bilanzModifier = ModiPad5.graphicsLayer().testTag("markt_diagramm").semantics {
        val stueck = marktpreisKategorie == MarktpreisKategorie.HANDELSDIFFERENZ &&
            handelsdifferenzEinheit == HandelsdifferenzEinheit.STUECK
        this[MarktDiagrammZoom] = if (stueck) stueckZoom.value else linienZoom.value
        this[MarktDiagrammScroll] = if (stueck) stueckScroll.value else linienScroll.value
        this[MarktDiagrammReihen] = legendenStatus.sichtbareIds.toList()
        this[MarktDiagrammKorbpreise] = handelsgueterWerte.takeLast(warenkorbReihen.size)
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (marktpreise.isEmpty()) 280.dp else 360.dp),
        state = listenZustand,
        modifier = Modifier.fillMaxSize(),
    ) {
        if (fachzustand != null) {
            if (beiHandel != null) {
                item(key = "handel", span = { GridItemSpan(maxLineSpan) }) {
                    androidx.compose.material3.TextButton(onClick = beiHandel) { Text("Handel vereinbaren") }
                }
            }
            val aktiv = fachzustand.aktiverSpieler
            if (fachzustand.mk3 && aktiv != null) {
                item(key = "frei", span = { GridItemSpan(maxLineSpan) }) {
                    Text("${aktiv.wert} · Frei ${fachzustand.frei(aktiv).geld.zuMarkString()} · Regeln ${fachzustand.regelVersion}",
                        Modifier.padding(12.dp))
                }
                item(key = "urkunden", span = { GridItemSpan(maxLineSpan) }) { ArchivTaste(fachzustand.belegeFuer(aktiv), fachzustand.archiv(aktiv)) }
            }
            item(key = "geldpolitik", span = { GridItemSpan(maxLineSpan) }) {
                WarenkorbStatus(
                    fachzustand.inflationsWarenkorb,
                    fachzustand.warenkorb,
                    fachzustand.leitzins,
                    RundenAuswertung.aktuellePreisinflation(fachzustand),
                    Modifier.padding(12.dp),
                )
            }
        }
        item(key = "diagramm", span = { GridItemSpan(maxLineSpan) }, contentType = "diagramm") {
            if (marktpreise.isNotEmpty()) {
                Card(
                    modifier = ModiPad5.clickable {
                        isBuying.value = false
                        isSelling.value = false
                    }
                ) {
                    Column {
                        Row(
                            modifier = ModiPad5.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FlowRow(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                MarktpreisKategorie.entries.forEach { kategorie ->
                                    FilterChip(
                                        selected = marktpreisKategorie == kategorie,
                                        onClick = { marktpreisKategorie = kategorie },
                                        label = { Text(kategorie.titel) },
                                    )
                                }
                            }
                            if (marktpreisKategorie == MarktpreisKategorie.HANDELSDIFFERENZ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    HandelsdifferenzEinheit.entries.forEach { einheit ->
                                        FilterChip(
                                            selected = handelsdifferenzEinheit == einheit,
                                            onClick = { handelsdifferenzEinheit = einheit },
                                            label = { Text(einheit.titel) },
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = if (marktpreisKategorie == MarktpreisKategorie.HANDELSDIFFERENZ &&
                                handelsdifferenzEinheit == HandelsdifferenzEinheit.STUECK)
                                "Innenmengenbilanz je Runde" else marktpreisKategorie.überschrift,
                            fontSize = 24.sp,
                            modifier = ModiPad5,
                        )

                        if (
                            marktpreisKategorie == MarktpreisKategorie.HANDELSDIFFERENZ &&
                            handelsdifferenzEinheit == HandelsdifferenzEinheit.STUECK
                        ) {
                            CartesianChartHost(
                                modifier = bilanzModifier,
                                chart = rememberCartesianChart(
                                    rememberColumnCartesianLayer(
                                        columnProvider =
                                            rememberSaeulenMitGepunkteterAktuellerRunde(
                                                eintraege = diagrammEintraege,
                                                prognoseAbX = spiel.aktuellerZeitpunkt.runde,
                                            ),
                                        rangeProvider = yBereich,
                                    ),
                                    endAxis = VerticalAxis.rememberEnd(
                                        valueFormatter = richtungsAchsenFormatter(
                                            positiveRichtung = "Verkauf",
                                            negativeRichtung = "Einkauf",
                                            einheit = handelsdifferenzEinheit.achsenEinheit,
                                        ),
                                        itemPlacer = if (
                                            handelsdifferenzEinheit ==
                                                HandelsdifferenzEinheit.STUECK
                                        ) {
                                            ganzzahligerStueckAchsenItemPlacer
                                        } else {
                                            VerticalAxis.ItemPlacer.step()
                                        },
                                    ),
                                    bottomAxis = rememberVollrundenachse(),
                                ),
                                model = dargestelltesChartModel,
                                scrollState = stueckScroll,
                                zoomState = stueckZoom
                            )
                        } else {
                            CartesianChartHost(
                                modifier = bilanzModifier,
                                chart = rememberCartesianChart(
                                    rememberLineCartesianLayer(
                                        lineProvider = series(*linien.toTypedArray()),
                                        rangeProvider = yBereich,
                                    ),
                                    endAxis = VerticalAxis.rememberEnd(
                                        valueFormatter = if (
                                            marktpreisKategorie ==
                                                MarktpreisKategorie.HANDELSDIFFERENZ
                                        ) {
                                            richtungsAchsenFormatter(
                                                positiveRichtung = "Verkauf",
                                                negativeRichtung = "Einkauf",
                                                einheit = HandelsdifferenzEinheit.MARK.achsenEinheit,
                                            )
                                        } else {
                                            markAchsenFormatter
                                        },
                                    ),
                                    bottomAxis = rememberRundenachse(spiel.aktuellerZeitpunkt),
                                ),
                                model = dargestelltesChartModel,
                                scrollState = linienScroll,
                                zoomState = linienZoom
                            )
                        }

                        if (marktpreisKategorie == MarktpreisKategorie.HANDELSGUETER) {
                            Wertetabelle("Preisverlauf", rundenAnzahl, sichtbareLegende.map { it.bezeichnung }) { runde, spalte ->
                                val index = sichtbareIndizes[spalte]
                                val werk = index - rohstoffe.size
                                val preis = when {
                                    index < rohstoffe.size -> marktpreise.getOrNull(runde)?.get(rohstoffe[index])
                                    werk < bauwerke.size -> bauwerkMarktpreise.getOrNull(runde)?.get(bauwerke[werk])
                                    else -> warenkorbpreise.getOrNull(runde)?.get(warenkorbReihen[werk - bauwerke.size])
                                }
                                preis?.zuMark()
                            }
                            val gruppen = listOf(
                                "Rohstoffe" to rohstoffLegende.map { it.id }.toSet(),
                                "Land" to Wirtschaftsregionen.entries.map { "bauwerk:${it.str}" }.toSet(),
                                "Ecken" to Verwaltungsstandort.entries.map { "bauwerk:${it.str}" }.toSet(),
                                "Linien" to Handelslinie.entries.map { "bauwerk:${it.str}" }.toSet(),
                                "Warenkörbe" to warenkorbLegende.map { it.id }.toSet(),
                            )
                            gruppen.forEach { (titel, ids) ->
                                val istWarenkorbGruppe = titel == "Warenkörbe"
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = titel,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (istWarenkorbGruppe) {
                                        TextButton(onClick = { warenkorbDialogOffen = true }) {
                                            Text("Vergleichskorb bearbeiten")
                                        }
                                    }
                                    Switch(
                                        checked = ids.any(legendenStatus::istSichtbar),
                                        onCheckedChange = { sichtbar ->
                                            legendenStatus.sichtbarkeitSetzen(ids, sichtbar)
                                        },
                                    )
                                }
                                UmschaltbareDiagrammLegende(
                                    eintraege = legende.filter { eintrag -> eintrag.id in ids },
                                    status = legendenStatus,
                                )
                            }
                        } else {
                            differenzen?.let { daten ->
                                val einheit = if (handelsdifferenzEinheit == HandelsdifferenzEinheit.STUECK) "Stück" else "ℳ"
                                Wertetabelle("Handelsdifferenz · ${ausgewaehlteHandelsperson?.name}", daten.size,
                                    sichtbareLegende.map { it.bezeichnung }) { runde, spalte ->
                                    "${daten[runde][rohstoffe[sichtbareIndizes[spalte]]] ?: 0} $einheit"
                                }
                            }
                            UmschaltbareDiagrammLegende(
                                eintraege = legende,
                                status = legendenStatus,
                            )
                        }
                        if (marktpreisKategorie == MarktpreisKategorie.HANDELSDIFFERENZ) {
                            Text(
                                text = "Spieler / Ausland",
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 12.dp, top = 4.dp),
                            )
                            UmschaltbareDiagrammLegende(
                                eintraege = spielerLegende,
                                status = spielerLegendenStatus,
                                beiKlick = { eintrag ->
                                    spielerLegendenStatus.nurAnzeigen(eintrag.id)
                                },
                                beiLangemKlick = { eintrag ->
                                    spielerLegendenStatus.nurAnzeigen(eintrag.id)
                                },
                                klickBeschreibung = "Spieler oder Ausland auswählen",
                                langerKlickBeschreibung = "Spieler oder Ausland auswählen",
                            )
                        }
                    }
                }
            } else {
                LeeresMarktpreisDiagramm(spiel.aktuellerZeitpunkt)
            }
        }
        if (marktpreise.isNotEmpty()) {
            items(Bauteil.entries.toList(), key = { "bauwerk:${it.str}" }, contentType = { "bauwerk" }) { bauwerk ->
                zeigeBauteilPreis(
                    bauteil = bauwerk,
                    hAnzahl = 7,
                    modifier = ModiPad5,
                    marktpreise = spiel.aktuelleBauwerkBewertungspreise,
                    nicht_null_preise = false,
                    nicht_null_zeilen = false,
                    beiKlick = beiBauteilKlick,
                )
            }
        } else {
            item(key = "hinweis", span = { GridItemSpan(maxLineSpan) }) {
                Text("Baukatalog · Geldwerte folgen nach der ersten Preisbildung", fontSize = 20.sp, modifier = ModiPad5)
            }
            items(Bauteil.entries.toList(), key = { "bauwerk:${it.str}" }, contentType = { "bauwerk" }) { bauteil ->
                Card(
                    modifier = ModiPad5,
                    onClick = { beiBauteilKlick(bauteil) },
                    colors = CardDefaults.cardColors(
                        containerColor = bauteil.farbe,
                        contentColor = bauteil.farbe.lesbareSchriftfarbe(),
                    ),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(bauteil.anzeigeText, fontWeight = FontWeight.Bold)
                        Text(
                            bauteil.kosten.entries
                                .filter { it.value > 0 }
                                .joinToString { (rohstoff, menge) -> "$menge ${rohstoff.str}" }
                                .ifBlank { "Keine Rohstoffkosten" },
                        )
                        RohstoffKostenGrafik(bauteil.kosten.alsDomainRohstoffKosten())
                        Text("Marktwert: noch nicht bestimmbar")
                    }
                }
            }
        }

        if (isBuying.value || isSelling.value) {
            item(key = "handel", span = { GridItemSpan(maxLineSpan) }) {
                Card(modifier = ModiPad5) {
                    Column(
                        modifier = ModiPad5,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val gewählterRohstoff = inputResource.value
                        val gewählterSpieler = eingabeSpieler.value
                        val saldo = spiel.spielerSaldo.lastOrNull()?.map { it.key.name to it.value }?.toMap() ?: emptyMap()

                        val art = if(isBuying.value) "Kauf" else "Verkauf"
                        Text(
                            text = "$art von ${gewählterRohstoff?.str ?: "?"} für %.2f ℳ je".format(inputPrice.floatValue),
                            fontSize = 15.sp
                        )

                        var expandedPlayer by remember { mutableStateOf(false) }

                        Box(
                            modifier = ModiPad15.clickable { expandedPlayer = !expandedPlayer }
                        ) {
                            Text(
                                text = gewählterSpieler ?: "Spieler wählen",
                                fontSize = 25.sp
                            )
                        }

                        SpielAuswahlmenue(
                            expanded = expandedPlayer,
                            onDismissRequest = { expandedPlayer = false }
                        ) {
                            spiel.spielerStringListe.forEach { spieler ->
                                DropdownMenuItem(
                                    text = { Text(text = spieler) },
                                    onClick = {
                                        eingabeSpieler.value = spieler
                                        expandedPlayer = false
                                    }
                                )
                            }
                        }

                        if (gewählterSpieler != null) {
                            Text(text = "$gewählterSpieler hat noch ${saldo[gewählterSpieler] ?: 0} Mark")
                        }

                        TextField(
                            value = inputAmountText.value,
                            onValueChange = { newAmount ->
                                val gefiltert = newAmount.filter { it.isDigit() }
                                inputAmountText.value = gefiltert
                                inputAmount.intValue = gefiltert.toIntOrNull() ?: 0
                            },
                            label = {
                                Text("Anzahl an ${gewählterRohstoff?.str ?: "Rohstoff"} eingeben")
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number
                            )
                        )

                        if (
                            gewählterSpieler != null &&
                            gewählterRohstoff != null &&
                            inputAmount.intValue > 0
                        ) {
                            Box(
                                modifier = ModiPad5.clickable {
                                    if (isBuying.value) {
    /*                                    onTrade(
                                            HandelsDaten(0,0,gewählterSpieler to "-ausland-",gewählterRohstoff to inputAmount.intValue,
                                                Zahlungsmittel(inputPrice.floatValue.toInt()))
                                        )*/
                                    } else if (isSelling.value) {
    /*                                    onTrade(
                                            HandelsDaten(0,0,"-ausland-" to gewählterSpieler,gewählterRohstoff to inputAmount.intValue,
                                                Zahlungsmittel(inputPrice.floatValue.toInt()))
                                        )*/
                                    }

                                    isBuying.value = false
                                    isSelling.value = false
                                    inputResource.value = null
                                    eingabeSpieler.value = null
                                    inputAmount.intValue = 0
                                    inputAmountText.value = ""
                                }
                            ) {
                                Text(text = "Speichern", fontSize = 30.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    if (warenkorbDialogOffen) {
        WarenkorbBearbeitenDialog(
            warenkorb = spiel.warenkorb,
            titel = "Vergleichskorb bearbeiten",
            beiAbbruch = { warenkorbDialogOffen = false },
            beiSpeichern = { neuerWarenkorb ->
                onWarenkorbAendern(neuerWarenkorb)
                warenkorbDialogOffen = false
            },
        )
    }
}

@Composable
internal fun WarenkorbStatus(
    inflationsWarenkorb: Map<Rohstoff, Int>,
    vergleichsWarenkorb: Map<Rohstoff, Int>,
    leitzins: Basispunkte,
    preisinflation: Basispunkte?,
    modifier: Modifier = Modifier,
) {
    fun inhalt(korb: Map<Rohstoff, Int>) = korb.entries.sortedBy { it.key }.joinToString(", ") {
        "${it.value} × ${it.key.zuRohstoffe().str}"
    }.ifEmpty { "leer" }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Inflationswarenkorb (fest) · ${inhalt(inflationsWarenkorb)}")
        Text("Vergleichskorb · ${inhalt(vergleichsWarenkorb)}")
        Text("Preisinflation · ${preisinflation?.zuProzentString() ?: "noch nicht festgestellt"}")
        Text("Leitzins · ${leitzins.zuProzentString()}")
    }
}

@Preview(
    widthDp = 1920/2,
    heightDp = 1080
)
@Composable
private fun PreviewMarktplatz() {
    val spiel = remember { TestSpiel }
    Column {
        zeigeMarktplatz(spiel)
    }
}
