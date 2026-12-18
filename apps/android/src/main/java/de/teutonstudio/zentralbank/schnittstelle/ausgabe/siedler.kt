package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import de.teutonstudio.zentralbank.schnittstelle.anzeigeText
import de.teutonstudio.zentralbank.spielui.Wertetabelle
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.height
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import de.teutonstudio.zentralbank.schnittstelle.theme.SpielAuswahlmenue
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.times
import com.cheonjaeung.compose.grid.SimpleGridCells
import com.cheonjaeung.compose.grid.VerticalGrid
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.Zoom
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.compose.cartesian.data.LineCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import de.teutonstudio.zentralbank.R

import de.teutonstudio.zentralbank.datenbank.Zahlungsmittel
import de.teutonstudio.zentralbank.daten.zuordnung.zuBauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt
import de.teutonstudio.zentralbank.datenbank.Bauteil
import de.teutonstudio.zentralbank.datenbank.Rohstoffe
import de.teutonstudio.zentralbank.datenbank.Spiel
import de.teutonstudio.zentralbank.datenbank.Spieler
import de.teutonstudio.zentralbank.datenbank.SpielerAblaufArt
import de.teutonstudio.zentralbank.datenbank.SpielerAblaufEintrag
import de.teutonstudio.zentralbank.datenbank.TestSpiel
import de.teutonstudio.zentralbank.datenbank.entries
import de.teutonstudio.zentralbank.datenbank.zuMark
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.schnittstelle.AblaufDialog
import de.teutonstudio.zentralbank.schnittstelle.DiagrammLegendenEintrag
import de.teutonstudio.zentralbank.schnittstelle.ModiPad10
import de.teutonstudio.zentralbank.schnittstelle.ModiPad15
import de.teutonstudio.zentralbank.schnittstelle.ModiPad5
import de.teutonstudio.zentralbank.schnittstelle.UmschaltbareDiagrammLegende
import de.teutonstudio.zentralbank.schnittstelle.erhalteSpielerFarben
import de.teutonstudio.zentralbank.schnittstelle.leererDiagrammEintrag
import de.teutonstudio.zentralbank.schnittstelle.leeresLinienDiagrammModell
import de.teutonstudio.zentralbank.schnittstelle.lesbareSchriftfarbe
import de.teutonstudio.zentralbank.schnittstelle.farbe
import de.teutonstudio.zentralbank.schnittstelle.markAchsenFormatter
import de.teutonstudio.zentralbank.schnittstelle.mitAblaufRundentrenner
import de.teutonstudio.zentralbank.schnittstelle.rememberDiagrammLegendenStatus
import de.teutonstudio.zentralbank.schnittstelle.rememberAblaufSpaltenbreite
import de.teutonstudio.zentralbank.schnittstelle.rememberLinienMitGepunkteterAktuellerRunde
import de.teutonstudio.zentralbank.schnittstelle.rememberRundenachse
import de.teutonstudio.zentralbank.schnittstelle.rundenDiagrammMaxX
import de.teutonstudio.zentralbank.schnittstelle.seriesMitGepunkteterAktuellerRunde
import de.teutonstudio.zentralbank.schnittstelle.domain.LaufenderKriegAnzeige
import de.teutonstudio.zentralbank.schnittstelle.domain.laufendeKriegeFuer
import de.teutonstudio.zentralbank.schnittstelle.domain.zuDiagrammMark
import de.teutonstudio.zentralbank.schnittstelle.domain.zuSpielerGeldverlaufMitLegacyFallback
import java.util.Locale
import kotlin.math.abs

private val spielerKartenMindestbreite = 280.dp

@Composable
fun SpielerBilanz(
    spiel: Spiel,
    rundenZustaende: List<SpielZustand>,
) {
    val geldverlauf = remember(spiel.aktuelleRunde, rundenZustaende) {
        rundenZustaende.zuSpielerGeldverlaufMitLegacyFallback(spiel)
    }
    val zeitpunkt = spiel.aktuellerZeitpunkt
    val spielerListe = spiel.spielerListe
    Card(modifier = ModiPad5) {
        val spielerFarben = erhalteSpielerFarben(spielerListe)

        val scrollState = rememberVicoScrollState()
        val zoomState = rememberVicoZoomState(initialZoom = remember { Zoom.Content })

        val endAxis = VerticalAxis.rememberEnd(
            valueFormatter = markAchsenFormatter,
        )
        val bottomAxis = rememberRundenachse(zeitpunkt)

        val serien = remember(spielerListe, geldverlauf) {
            spielerListe.mapNotNull { spieler ->
                val yWerte: List<Number> = geldverlauf.map { stand ->
                    stand.entries.firstOrNull { it.key.wert == spieler.name }
                        ?.value?.zuDiagrammMark() ?: 0.0
                }

                if (yWerte.isEmpty()) null else spieler to yWerte
            }
        }

        val legende = spielerListe.map { spieler ->
            DiagrammLegendenEintrag(
                id = "spieler:${spieler.name}",
                bezeichnung = spieler.name,
                symbol = R.drawable.siedler,
                farbe = spielerFarben[spieler] ?: Color.Black,
            )
        }
        val legendenStatus = rememberDiagrammLegendenStatus(legende)
        val sichtbareSerien = serien.filter { (spieler, _) ->
            legendenStatus.istSichtbar("spieler:${spieler.name}")
        }

        val chartModel = remember(sichtbareSerien, geldverlauf.size, zeitpunkt) {
            if (sichtbareSerien.isEmpty()) {
                leeresLinienDiagrammModell(
                    rundenDiagrammMaxX(zeitpunkt, geldverlauf.size),
                )
            } else {
                CartesianChartModel(
                    LineCartesianLayerModel.build {
                        sichtbareSerien.forEach { (_, yWerte) ->
                            seriesMitGepunkteterAktuellerRunde(
                                x = yWerte.indices.toList(),
                                y = yWerte,
                                zeitpunkt = zeitpunkt,
                            )
                        }
                    }
                )
            }
        }
        val diagrammEintraege = sichtbareSerien.map { (spieler, _) ->
            DiagrammLegendenEintrag(
                id = "spieler:${spieler.name}",
                bezeichnung = spieler.name,
                symbol = R.drawable.siedler,
                farbe = spielerFarben[spieler] ?: Color.Black,
            )
        }.ifEmpty { listOf(leererDiagrammEintrag) }

        Column(modifier = ModiPad5) {
            CartesianChartHost(
                modifier = ModiPad5,
                chart = rememberCartesianChart(
                    rememberLineCartesianLayer(
                        lineProvider = LineCartesianLayer.LineProvider.series(
                            rememberLinienMitGepunkteterAktuellerRunde(
                                diagrammEintraege,
                            )
                        )
                    ),
                    endAxis = endAxis,
                    bottomAxis = bottomAxis,
                ),
                model = chartModel,
                scrollState = scrollState,
                zoomState = zoomState,
            )

            Wertetabelle("Kontostände", geldverlauf.size, sichtbareSerien.map { it.first.name }) { runde, spalte ->
                val name = sichtbareSerien[spalte].first.name
                geldverlauf[runde].entries.firstOrNull { it.key.wert == name }?.value?.zuMarkString()
            }
            if (legende.isNotEmpty()) {
                UmschaltbareDiagrammLegende(
                    eintraege = legende,
                    status = legendenStatus,
                )
            }
        }
    }
}

@Composable
fun zeigeSpieler(
    spiel: Spiel,
    spielZustand: SpielZustand? = null,
    rundenZustaende: List<SpielZustand> = listOfNotNull(spielZustand),
    konfliktAktionenAktiv: Boolean,
    onDeclareWar: (Pair<String, String>) -> Unit,
    onDeclarePeace: (Pair<String, String>) -> Unit,
) {
    val siedlerFarben = erhalteSpielerFarben(spiel.spielerListe)
    var isWarExpanded by remember { mutableStateOf(false) }
    var isPeaceExpanded by remember { mutableStateOf(false) }
    val aktiverAggressor = spielZustand?.aktiverSpieler?.let { aktiverSpieler ->
        spielZustand.spieler.firstOrNull { it.id == aktiverSpieler }?.name
    }
    val moeglicheVerteidigerNamen = remember(spielZustand) {
        val zustand = spielZustand ?: return@remember emptySet<String>()
        val aggressor = zustand.aktiverSpieler ?: return@remember emptySet<String>()
        zustand.spieler
            .filter { kandidat ->
                kandidat.id != aggressor &&
                    kandidat.id !in zustand.ausgeschiedeneSpieler &&
                    zustand.konflikte.none { konflikt -> konflikt.betrifft(aggressor, kandidat.id) }
            }
            .map { it.name }
            .toSet()
    }
    val moeglicheVerteidiger = spiel.spielerListe.filter { it.name in moeglicheVerteidigerNamen }

    if (!isWarExpanded && !isPeaceExpanded) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SpielerBilanz(spiel, rundenZustaende)
            VerticalGrid(
                columns = SimpleGridCells.Adaptive(spielerKartenMindestbreite),
                horizontalArrangement = Arrangement.Center,
                verticalArrangement = Arrangement.Center,
            ) {
                spiel.spielerListe.forEach { spieler ->
                    val farbe = siedlerFarben[spieler] ?: Color.Black
                    val fachSpieler = spielZustand?.spieler?.firstOrNull { it.name == spieler.name }
                    val rest = if (spielZustand?.spielabschnitt == Spielabschnitt.RUNDE_NULL && fachSpieler != null) {
                        spielZustand.rundeNullRestbestand?.get(fachSpieler.id)
                    } else null
                    zeigeSpielerDaten(
                        siedlerName = spieler.name,
                        siedlerFarbe = farbe,
                        bauwerke = gebauteBauteile(
                            if (spielZustand != null && fachSpieler != null) remember(spielZustand, fachSpieler.id) {
                                BeobachtungsAuswertung.bauwerksbestand(spielZustand, fachSpieler)
                            } else spieler.erhalteBauSaldoZurRunde().mapKeys { it.key.zuBauteilTyp() },
                            rest,
                        ),
                        ablauf = spiel.erhalteSpielerAblauf(spieler),
                        laufendeKriege = spielZustand?.laufendeKriegeFuer(spieler.name).orEmpty(),
                        istBearbeitbar = false,
                        onManipulateData = { _, _, _ -> },
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(
                    onClick = { isWarExpanded = true },
                    enabled = konfliktAktionenAktiv &&
                        aktiverAggressor != null &&
                        moeglicheVerteidiger.isNotEmpty(),
                ) {
                    Text("Krieg erklären")
                }
                Button(
                    onClick = { isPeaceExpanded = true },
                    enabled = konfliktAktionenAktiv,
                ) {
                    Text("Frieden schließen")
                }
            }
        }
    } else if (isWarExpanded) {
        Card(modifier = Modifier.padding(25.dp)) {
            val dialogAggressor = remember { aktiverAggressor }
            val dialogVerteidiger = remember { moeglicheVerteidiger }
            val inputVerteidiger = remember {
                mutableStateOf(dialogVerteidiger.firstOrNull()?.name ?: "Spieler wählen")
            }
            val verteidigerGueltig = dialogVerteidiger.any { it.name == inputVerteidiger.value }
            val dialogNochAktuell = dialogAggressor != null && dialogAggressor == aktiverAggressor

            Column {
                Text(
                    text = "Kriegserklärung",
                    fontSize = 40.sp,
                    modifier = ModiPad10,
                )

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.padding(15.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    item { Text(text = "Aggressor: ", fontSize = 25.sp) }
                    item {
                        Text(
                            text = dialogAggressor ?: "Kein aktiver Spieler",
                            fontSize = 25.sp,
                            modifier = ModiPad15,
                        )
                    }

                    item { Text(text = "Verteidiger: ", fontSize = 25.sp) }
                    item { spielerAuswahl(dialogVerteidiger, inputVerteidiger) }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                ) {
                    Button(
                        enabled = konfliktAktionenAktiv && dialogNochAktuell && verteidigerGueltig,
                        onClick = {
                            val aggressor = requireNotNull(dialogAggressor)
                            onDeclareWar(aggressor to inputVerteidiger.value)
                            isWarExpanded = false
                        },
                    ) {
                        Text("Krieg erklären", fontSize = 24.sp)
                    }
                    Button(onClick = { isWarExpanded = false }) {
                        Text("Abbrechen", fontSize = 24.sp)
                    }
                }
            }
        }
    } else if (isPeaceExpanded) {
        Card(modifier = Modifier.padding(25.dp)) {
            val inputSpielerA = remember { mutableStateOf("Spieler wählen") }
            val inputSpielerB = remember { mutableStateOf("Spieler wählen") }

            Column {
                Text(
                    text = "Frieden schließen",
                    fontSize = 40.sp,
                    modifier = ModiPad10,
                )

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.padding(15.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    item { Text(text = "Spieler A: ", fontSize = 25.sp) }
                    item { spielerAuswahl(spiel.spielerListe, inputSpielerA) }

                    item { Text(text = "Spieler B: ", fontSize = 25.sp) }
                    item { spielerAuswahl(spiel.spielerListe, inputSpielerB) }
                }

                Column(
                    modifier = Modifier.fillMaxWidth().clickable {
                        onDeclarePeace(inputSpielerA.value to inputSpielerB.value)
                        isPeaceExpanded = false
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "Frieden schließen",
                        fontSize = 30.sp,
                        modifier = ModiPad10
                    )
                }
            }
        }
    }
}

@Composable
fun spielerAuswahl(
    spielerListe: List<Spieler>,
    eingabe: MutableState<String>,
    ausgeklappt: MutableState<Boolean> = remember { mutableStateOf(false) }
) {
    Box(modifier = ModiPad15.clickable { ausgeklappt.value = !ausgeklappt.value }) {
        Text(text = eingabe.value, fontSize = 25.sp)
    }
    SpielAuswahlmenue(
        expanded = ausgeklappt.value,
        onDismissRequest = { ausgeklappt.value = false }
    ) { spielerListe.forEach { DropdownMenuItem(
        text = { Text(text = it.name) },
        onClick = {
            eingabe.value = it.name
            ausgeklappt.value = false
        }
    ) } }
}

@Composable
fun zeigeSpielerDaten(
    siedlerName: String,
    siedlerFarbe: Color,
    siedlerBauteile: Map<out Bauteil, Int> = Bauteil.entries.associateWith { 0 },
    ablauf: List<SpielerAblaufEintrag> = emptyList(),
    laufendeKriege: List<LaufenderKriegAnzeige> = emptyList(),
    istBearbeitbar: Boolean = true,
    bauwerke: Map<BauteilTyp, Int>? = null,
    onManipulateData: (String, Bauteil, Boolean) -> Unit
) {
    val isPlayerExpanded = remember { mutableStateOf(false) }
    var zeigeAblaufDialog by remember { mutableStateOf(false) }

    val playerBauteilAmount = remember(siedlerBauteile) {
        mutableStateMapOf<Bauteil, Int>().apply {
            Bauteil.entries.forEach { bauteil ->
                this[bauteil] = siedlerBauteile[bauteil] ?: 0
            }
        }
    }

    Card(
        modifier = Modifier
            .padding(5.dp)
            .widthIn(min = spielerKartenMindestbreite)
            .fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = siedlerFarbe,
            contentColor = siedlerFarbe.lesbareSchriftfarbe(),
        ),
        onClick = {
            if (istBearbeitbar) {
                isPlayerExpanded.value = !isPlayerExpanded.value
            } else {
                zeigeAblaufDialog = true
            }
        },
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = ModiPad5.fillMaxWidth()) {
                Text(
                    text = siedlerName,
                    fontSize = 20.sp,
                    modifier = ModiPad5.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )

                if (isPlayerExpanded.value && istBearbeitbar) {
                    Bauteil.entries.forEach { bauteil ->
                        val amount = playerBauteilAmount[bauteil] ?: 0
                        BauteilMengenZeile(
                            bezeichnung = bauteil.anzeigeText,
                            anzahl = amount,
                        ) {
                            val modi = Modifier.padding(horizontal = 5.dp)
                            Image(
                                painter = painterResource(id = R.drawable.plus),
                                contentDescription = null,
                                modifier = modi.clickable {
                                    playerBauteilAmount[bauteil] = amount + 1
                                    onManipulateData(siedlerName, bauteil, true)
                                }
                            )

                            Image(
                                painter = painterResource(id = R.drawable.minus),
                                contentDescription = null,
                                alpha = 0.5f,
                                modifier = modi.clickable {
                                    playerBauteilAmount[bauteil] = amount - 1
                                    onManipulateData(siedlerName, bauteil, false)
                                }
                            )
                        }
                    }
                } else {
                    SaldoBauwerke(bauwerke ?: playerBauteilAmount.mapKeys { it.key.zuBauteilTyp() })
                }
            }
        }
    }
    if (zeigeAblaufDialog) {
        AblaufDialog(
            titel = "Spielerablauf · $siedlerName",
            breitenAnteil = 0.78f,
            onDismiss = { zeigeAblaufDialog = false },
        ) {
            SpielerAblauf(ablauf, laufendeKriege)
        }
    }
}

@Composable
private fun BauteilMengenZeile(
    bezeichnung: String,
    anzahl: Int,
    aktionen: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = ModiPad5.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = bezeichnung,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Start,
        )
        Text(
            text = ":",
            modifier = Modifier.width(24.dp),
            textAlign = TextAlign.Center,
        )
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "$anzahl Stk", textAlign = TextAlign.End)
            aktionen?.invoke()
        }
    }
}

@Composable
internal fun SpielerAblauf(
    ablauf: List<SpielerAblaufEintrag>,
    laufendeKriege: List<LaufenderKriegAnzeige>,
) {
    var eingeklappteRunden by remember(ablauf) { mutableStateOf(emptySet<Int>()) }
    var geschaeftspartnerFilter by remember(ablauf, laufendeKriege) { mutableStateOf<String?>(null) }
    var rohstoffFilter by remember(ablauf) { mutableStateOf<String?>(null) }
    var minRundeEingabe by remember(ablauf) {
        mutableStateOf("0")
    }
    var geschaeftspartnerMenueOffen by remember { mutableStateOf(false) }
    var rohstoffMenueOffen by remember { mutableStateOf(false) }
    val tabellenScrollState = rememberScrollState()
    val geschaeftspartnerOptionen = remember(ablauf, laufendeKriege) {
        (ablauf.map { eintrag -> eintrag.geschaeftspartner } + laufendeKriege.flatMap { it.gegnerNamen })
            .distinct()
            .sorted()
    }
    val rohstoffOptionen = remember(ablauf) {
        ablauf.map { eintrag -> eintrag.rohstoffOderVorgang }.distinct().sorted()
    }
    val minRunde = minRundeEingabe.toIntOrNull() ?: 0
    val sichtbareKriege = remember(laufendeKriege, geschaeftspartnerFilter) {
        laufendeKriege.filter { krieg ->
            geschaeftspartnerFilter == null ||
                krieg.betrifftGeschaeftspartner(requireNotNull(geschaeftspartnerFilter))
        }
    }
    val filterung = rememberSpielerAblaufFilterung(ablauf, geschaeftspartnerFilter, rohstoffFilter, minRunde)
    val gefilterterAblauf = filterung.eintraege
    val rundenGruppen = filterung.rundenGruppen
    val minRundenSaldo = filterung.minRundenSaldo
    val breitentexte = remember(filterung, sichtbareKriege) {
        SpielerAblaufBreitentexte(
            runden = gefilterterAblauf.map { eintrag -> eintrag.runde.toString() } +
                sichtbareKriege.map { krieg -> "seit R${krieg.begonnenInRunde}" },
            partner = gefilterterAblauf.map { eintrag -> eintrag.geschaeftspartner } +
                sichtbareKriege.map { krieg -> krieg.geschaeftspartnerText } +
                rundenGruppen.values.map { zeilen -> "${zeilen.size} Zeilen" } +
                "kumulativ",
            vorgaenge = gefilterterAblauf
                .filter { eintrag -> eintrag.ablaufRohstoff() == null }
                .map(SpielerAblaufEintrag::ablaufVorgangstext) +
                sichtbareKriege.map { krieg -> krieg.vorgangText } +
                listOf("eingeklappt", "Saldo zum Rundenende"),
            rohstoffe = gefilterterAblauf
                .filter { eintrag -> eintrag.ablaufRohstoff() != null }
                .map(SpielerAblaufEintrag::ablaufVorgangstext),
            preise = gefilterterAblauf.map { eintrag -> eintrag.preis.zuMark() } +
                rundenGruppen.values.map { zeilen ->
                    "Saldo: ${zeilen.fold(Zahlungsmittel()) { summe, zeile -> summe + zeile.preis }.zuMark()}"
                } + listOf(minRundenSaldo.zuMark(), "Saldo: ${minRundenSaldo.zuMark()}", "–"),
        )
    }
    val spaltenbreiten = SpielerAblaufSpaltenbreiten(
        runde = maxOf(
            rememberAblaufSpaltenbreite(listOf("Runde"), 12.sp),
            rememberAblaufSpaltenbreite(
                breitentexte.runden,
                13.sp,
            ),
        ),
        geschaeftspartner = maxOf(
            rememberAblaufSpaltenbreite(
                listOf("Geschäftspartner: ${geschaeftspartnerFilter ?: "Alle"} ▾"),
                12.sp,
            ),
            rememberAblaufSpaltenbreite(
                breitentexte.partner,
                13.sp,
            ),
        ),
        vorgang = maxOf(
            rememberAblaufSpaltenbreite(
                listOf("Handelsgüter: ${rohstoffFilter ?: "Alle"} ▾"),
                12.sp,
            ),
            rememberAblaufSpaltenbreite(
                breitentexte.vorgaenge,
                13.sp,
            ),
            rememberAblaufSpaltenbreite(
                breitentexte.rohstoffe,
                13.sp,
                34.dp,
            ),
        ),
        preis = maxOf(
            rememberAblaufSpaltenbreite(listOf("Preis"), 12.sp),
            rememberAblaufSpaltenbreite(
                breitentexte.preise,
                13.sp,
            ),
        ),
    )
    val tabellenbreite = spaltenbreiten.runde + spaltenbreiten.geschaeftspartner +
        spaltenbreiten.vorgang + spaltenbreiten.preis
    val sichtbareRunden = rundenGruppen.keys
    val alleRundenEingeklappt = sichtbareRunden.isNotEmpty() &&
        sichtbareRunden.all(eingeklappteRunden::contains)
    val beiAllenRundenKlick = {
        eingeklappteRunden = if (alleRundenEingeklappt) {
            emptySet()
        } else {
            sichtbareRunden.toSet()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (ablauf.isEmpty() && laufendeKriege.isEmpty()) {
            Text(
                text = "Noch keine Abläufe",
                modifier = Modifier.padding(8.dp),
            )
        } else {
            OutlinedTextField(
                value = minRundeEingabe,
                onValueChange = { neu ->
                    if (neu.all(Char::isDigit)) minRundeEingabe = neu
                },
                label = { Text("minRunde") },
                supportingText = { Text("Kleinste dargestellte Runde") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .width(minOf(320.dp, tabellenbreite))
                    .padding(bottom = 5.dp),
            )
            Box(Modifier.weight(1f).horizontalScroll(tabellenScrollState)) {
                LazyColumn(Modifier.width(tabellenbreite).fillMaxHeight()) {
                    item(key = "kopf", contentType = "kopf") {
                        SpielerAblaufKopfzeile(
                            geschaeftspartnerFilter = geschaeftspartnerFilter,
                            geschaeftspartnerOptionen = geschaeftspartnerOptionen,
                            geschaeftspartnerMenueOffen = geschaeftspartnerMenueOffen,
                            rohstoffFilter = rohstoffFilter,
                            rohstoffOptionen = rohstoffOptionen,
                            rohstoffMenueOffen = rohstoffMenueOffen,
                            spaltenbreiten = spaltenbreiten,
                            beiRundenKlick = beiAllenRundenKlick,
                            onGeschaeftspartnerMenue = { geschaeftspartnerMenueOffen = it },
                            onGeschaeftspartnerFilter = {
                                geschaeftspartnerFilter = it
                                geschaeftspartnerMenueOffen = false
                            },
                            onRohstoffMenue = { rohstoffMenueOffen = it },
                            onRohstoffFilter = {
                                rohstoffFilter = it
                                rohstoffMenueOffen = false
                            },
                        )
                    }
                    itemsIndexed(sichtbareKriege, key = { index, _ -> "krieg:$index" }, contentType = { _, _ -> "krieg" }) { index, krieg ->
                        SpielerAblaufTabellenzeile(
                            runde = "seit R${krieg.begonnenInRunde}",
                            geschaeftspartner = krieg.geschaeftspartnerText,
                            rohstoffOderVorgang = krieg.vorgangText,
                            preis = "–",
                            hintergrund = MaterialTheme.colorScheme.errorContainer,
                            spaltenbreiten = spaltenbreiten,
                            vorgangsfarbe = MaterialTheme.colorScheme.onErrorContainer,
                            obereRundentrennung = index > 0,
                        )
                    }
                    rundenGruppen.entries.forEachIndexed { rundenIndex, (runde, zeilen) ->
                        val istEingeklappt = runde in eingeklappteRunden
                        val hatKumulativeZeile = minRunde > 0 && runde == minRunde
                        val beiRundenKlick = {
                            eingeklappteRunden = if (istEingeklappt) {
                                eingeklappteRunden - runde
                            } else {
                                eingeklappteRunden + runde
                            }
                        }
                        if (istEingeklappt) {
                            item(key = "runde:$runde", contentType = "zusammenfassung") {
                                val saldo = if (minRunde > 0 && runde == minRunde) {
                                    minRundenSaldo
                                } else {
                                    zeilen.fold(Zahlungsmittel()) { summe, zeile -> summe + zeile.preis }
                                }
                                SpielerAblaufTabellenzeile(
                                    runde = runde.toString(),
                                    geschaeftspartner = "${zeilen.size} Zeilen",
                                    rohstoffOderVorgang = "eingeklappt",
                                    preis = "Saldo: ${saldo.zuMark()}",
                                    hintergrund = MaterialTheme.colorScheme.surfaceVariant,
                                    spaltenbreiten = spaltenbreiten,
                                    beiRundenKlick = beiRundenKlick,
                                    istKompakt = true,
                                    obereRundentrennung = rundenIndex > 0 || sichtbareKriege.isNotEmpty(),
                                )
                            }
                        } else {
                            if (hatKumulativeZeile) {
                                item(key = "kumulativ:$runde", contentType = "zusammenfassung") {
                                    SpielerAblaufTabellenzeile(
                                        runde = runde.toString(),
                                        geschaeftspartner = "kumulativ",
                                        rohstoffOderVorgang = "Saldo zum Rundenende",
                                        preis = minRundenSaldo.zuMark(),
                                        hintergrund = MaterialTheme.colorScheme.surfaceVariant,
                                        spaltenbreiten = spaltenbreiten,
                                        beiRundenKlick = beiRundenKlick,
                                        istKompakt = true,
                                        obereRundentrennung = rundenIndex > 0 || sichtbareKriege.isNotEmpty(),
                                    )
                                }
                            }
                            itemsIndexed(zeilen, key = { index, _ -> "buchung:$runde:$index" }, contentType = { _, _ -> "buchung" }) { zeilenIndex, eintrag ->
                                val rendite = eintrag.erwarteteAnleihenRenditeProzent
                                val rohstoff = eintrag.ablaufRohstoff()
                                SpielerAblaufTabellenzeile(
                                    runde = eintrag.runde.toString(),
                                    geschaeftspartner = eintrag.geschaeftspartner,
                                    rohstoffOderVorgang = eintrag.ablaufVorgangstext(),
                                    preis = eintrag.preis.zuMark(),
                                    hintergrund = if (eintrag.preis < Zahlungsmittel()) {
                                        Color(0xFFE8CACA)
                                    } else {
                                        Color(0xFFD2E2CE)
                                    },
                                    spaltenbreiten = spaltenbreiten,
                                    rohstoff = rohstoff,
                                    vorgangsfarbe = rohstoff?.farbe ?: rendite?.renditeFarbe(),
                                    beiRundenKlick = beiRundenKlick,
                                    obereRundentrennung = (rundenIndex > 0 || sichtbareKriege.isNotEmpty()) &&
                                        !hatKumulativeZeile && zeilenIndex == 0,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class SpielerAblaufBreitentexte(
    val runden: List<String>,
    val partner: List<String>,
    val vorgaenge: List<String>,
    val rohstoffe: List<String>,
    val preise: List<String>,
)

private data class SpielerAblaufSpaltenbreiten(
    val runde: Dp,
    val geschaeftspartner: Dp,
    val vorgang: Dp,
    val preis: Dp,
)

@Composable
private fun SpielerAblaufTabellenzeile(
    runde: String,
    geschaeftspartner: String,
    rohstoffOderVorgang: String,
    preis: String,
    hintergrund: Color,
    spaltenbreiten: SpielerAblaufSpaltenbreiten,
    istKopfzeile: Boolean = false,
    beiRundenKlick: (() -> Unit)? = null,
    istKompakt: Boolean = false,
    rohstoff: Rohstoffe? = null,
    vorgangsfarbe: Color? = null,
    obereRundentrennung: Boolean = false,
) {
    CompositionLocalProvider(LocalContentColor provides hintergrund.lesbareSchriftfarbe()) {
        Row(
            modifier = Modifier
                .background(hintergrund)
                .mitAblaufRundentrenner(obereRundentrennung),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TabellenZelle(
                text = runde,
                modifier = Modifier.width(spaltenbreiten.runde),
                istKopfzeile = istKopfzeile,
                beiKlick = beiRundenKlick,
                istKompakt = istKompakt,
            )
            TabellenZelle(
                text = geschaeftspartner,
                modifier = Modifier.width(spaltenbreiten.geschaeftspartner),
                istKopfzeile = istKopfzeile,
                istKompakt = istKompakt,
            )
            HandelsgutTabellenZelle(
                text = rohstoffOderVorgang,
                rohstoff = rohstoff,
                modifier = Modifier.width(spaltenbreiten.vorgang),
                istKompakt = istKompakt,
                textfarbe = vorgangsfarbe,
            )
            TabellenZelle(
                text = preis,
                modifier = Modifier.width(spaltenbreiten.preis),
                textAlign = TextAlign.End,
                istKopfzeile = istKopfzeile,
                istKompakt = istKompakt,
            )
        }
    }
}

@Composable
private fun HandelsgutTabellenZelle(
    text: String,
    rohstoff: Rohstoffe?,
    modifier: Modifier,
    istKompakt: Boolean,
    textfarbe: Color?,
) {
    Row(
        modifier = modifier
            .border(0.5.dp, Color(0xFF9A9A9A))
            .padding(
                horizontal = 4.dp,
                vertical = if (istKompakt) 1.dp else 4.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (rohstoff != null) {
            Image(
                painter = rememberSpielIcon(rohstoff.zuPfad(), if (istKompakt) 13.dp else 16.dp),
                contentDescription = rohstoff.str,
                modifier = Modifier
                    .size(if (istKompakt) 13.dp else 16.dp)
                    .padding(end = 3.dp),
            )
        }
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            fontSize = if (istKompakt) 11.sp else 13.sp,
            textAlign = TextAlign.Start,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = textfarbe ?: LocalContentColor.current,
        )
    }
}

@Composable
private fun SpielerAblaufKopfzeile(
    geschaeftspartnerFilter: String?,
    geschaeftspartnerOptionen: List<String>,
    geschaeftspartnerMenueOffen: Boolean,
    rohstoffFilter: String?,
    rohstoffOptionen: List<String>,
    rohstoffMenueOffen: Boolean,
    spaltenbreiten: SpielerAblaufSpaltenbreiten,
    beiRundenKlick: () -> Unit,
    onGeschaeftspartnerMenue: (Boolean) -> Unit,
    onGeschaeftspartnerFilter: (String?) -> Unit,
    onRohstoffMenue: (Boolean) -> Unit,
    onRohstoffFilter: (String?) -> Unit,
) {
    val hintergrund = MaterialTheme.colorScheme.surfaceVariant
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
        Row(
            modifier = Modifier.background(hintergrund),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TabellenZelle(
                text = "Runde",
                modifier = Modifier.width(spaltenbreiten.runde),
                istKopfzeile = true,
                beiKlick = beiRundenKlick,
            )
            AblaufFilterZelle(
                label = "Geschäftspartner",
                auswahl = geschaeftspartnerFilter,
                optionen = geschaeftspartnerOptionen,
                menueOffen = geschaeftspartnerMenueOffen,
                onMenueAendern = onGeschaeftspartnerMenue,
                onAuswahl = onGeschaeftspartnerFilter,
                modifier = Modifier.width(spaltenbreiten.geschaeftspartner),
            )
            AblaufFilterZelle(
                label = "Handelsgüter",
                auswahl = rohstoffFilter,
                optionen = rohstoffOptionen,
                menueOffen = rohstoffMenueOffen,
                onMenueAendern = onRohstoffMenue,
                onAuswahl = onRohstoffFilter,
                modifier = Modifier.width(spaltenbreiten.vorgang),
            )
            TabellenZelle(
                text = "Preis",
                modifier = Modifier.width(spaltenbreiten.preis),
                textAlign = TextAlign.End,
                istKopfzeile = true,
            )
        }
    }
}

@Composable
private fun AblaufFilterZelle(
    label: String,
    auswahl: String?,
    optionen: List<String>,
    menueOffen: Boolean,
    onMenueAendern: (Boolean) -> Unit,
    onAuswahl: (String?) -> Unit,
    modifier: Modifier,
) {
    Box(modifier = modifier) {
        TabellenZelle(
            text = "$label: ${auswahl ?: "Alle"} ▾",
            modifier = Modifier.fillMaxWidth(),
            istKopfzeile = true,
            beiKlick = { onMenueAendern(true) },
        )
        SpielAuswahlmenue(
            expanded = menueOffen,
            onDismissRequest = { onMenueAendern(false) },
        ) {
            // Feste Grenzen beantworten die intrinsischen Größenabfragen des Menüs.
            // Auch sehr viele unterschiedliche Vorgänge bleiben einzeln erreichbar.
            LazyColumn(Modifier.width(360.dp).height(minOf(400.dp, ((optionen.size.toLong() + 1) * 48f).dp))
                .semantics { contentDescription = "$label auswählen" }) {
                item(key = "alle", contentType = "option") {
                    DropdownMenuItem(text = { Text("Alle") }, onClick = { onAuswahl(null) })
                }
                itemsIndexed(optionen, key = { index, _ -> "option:$index" }, contentType = { _, _ -> "option" }) { _, option ->
                    DropdownMenuItem(text = { Text(option) }, onClick = { onAuswahl(option) })
                }
            }
        }
    }
}

@Composable
private fun TabellenZelle(
    text: String,
    modifier: Modifier,
    textAlign: TextAlign = TextAlign.Center,
    istKopfzeile: Boolean = false,
    beiKlick: (() -> Unit)? = null,
    istKompakt: Boolean = false,
    textfarbe: Color? = null,
) {
    val zellenModifier = if (beiKlick == null) modifier else modifier.clickable(onClick = beiKlick)
    Text(
        text = text,
        modifier = zellenModifier
            .border(0.5.dp, Color(0xFF9A9A9A))
            .padding(
                horizontal = 4.dp,
                vertical = when {
                    istKopfzeile -> 5.dp
                    istKompakt -> 1.dp
                    else -> 4.dp
                },
            ),
        fontSize = when {
            istKopfzeile -> 12.sp
            istKompakt -> 11.sp
            else -> 13.sp
        },
        textAlign = textAlign,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        color = textfarbe ?: LocalContentColor.current,
    )
}

private fun Float.alsRendite(): String {
    val normalisiert = if (abs(this) < 0.05f) 0f else this
    return if (normalisiert == 0f) {
        "0,0 %"
    } else {
        String.format(Locale.GERMANY, "%+.1f %%", normalisiert)
    }
}

private fun SpielerAblaufEintrag.ablaufVorgangstext(): String {
    anleihenAnzeigeZusatz?.let { zusatz ->
        return "$rohstoffOderVorgang ($zusatz)"
    }
    val rendite = erwarteteAnleihenRenditeProzent
    return if (rendite != null) {
        "$rohstoffOderVorgang (${rendite.alsRendite()})"
    } else {
        anzahl?.let { menge -> "$rohstoffOderVorgang ($menge Stk)" }
            ?: rohstoffOderVorgang
    }
}

private fun SpielerAblaufEintrag.ablaufRohstoff(): Rohstoffe? =
    if (art == SpielerAblaufArt.ROHSTOFFHANDEL) {
        Rohstoffe.entries.firstOrNull { rohstoff -> rohstoff.str == rohstoffOderVorgang }
    } else {
        null
    }

private fun Float.renditeFarbe(): Color? = when {
    this >= 0.05f -> Color(0xFF2E7D32)
    this <= -0.05f -> Color(0xFFB3261E)
    else -> null
}



@Preview(
    widthDp = 1920/2,
    heightDp = 1080
)
@Composable
fun SpielerPreview() {
    val spiel = remember { TestSpiel }
    Column {
        zeigeSpieler(
            spiel = spiel,
            konfliktAktionenAktiv = true,
            onDeclareWar = {},
            onDeclarePeace = {},
        )
    }
}
