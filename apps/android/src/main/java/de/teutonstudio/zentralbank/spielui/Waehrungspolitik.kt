package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.R
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import com.patrykandpatrick.vico.compose.cartesian.*
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.*
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.ShapeComponent
import com.patrykandpatrick.vico.compose.common.data.ExtraStore
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.fachlogik.beobachtung.InflationswertBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.*
import de.teutonstudio.zentralbank.schnittstelle.kategorien.unverarbeiteteRohstoffe
import de.teutonstudio.zentralbank.schnittstelle.kategorien.verarbeiteteRohstoffe
import de.teutonstudio.zentralbank.schnittstelle.rememberVollrundenachse
import de.teutonstudio.zentralbank.schnittstelle.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class Einzelpreis(val reihe: Inflationsreihe, val symbol: Int?)

private val rohstoffpreise = (unverarbeiteteRohstoffe + verarbeiteteRohstoffe).map { ware ->
    Einzelpreis(Inflationsreihe(ware.name, ware.zuRohstoffe().str.replaceFirstChar(Char::uppercase),
        mapOf(ware to 1)), ware.rohstoffIconPfad())
}

private val baupreise by lazy {
    val kosten = gebaeudekosten()
    (KatalogBereich.INFRASTRUKTUR.eintraege() + KatalogBereich.WIRTSCHAFT.eintraege()).mapNotNull { eintrag ->
        kosten[eintrag.id]?.let { Einzelpreis(Inflationsreihe(eintrag.id, eintrag.titel, it), eintrag.symbol) }
    }
}

private data class Inflationsdiagramm(
    val verlauf: Inflationsverlauf,
    val linien: List<String>,
    val modell: CartesianChartModel?,
)

private object Rundenbereich : CartesianLayerRangeProvider by CartesianLayerRangeProvider.auto() {
    override fun getMinX(minX: Double, maxX: Double, extraStore: ExtraStore) = kotlin.math.floor(minX)
    override fun getMaxX(minX: Double, maxX: Double, extraStore: ExtraStore) = kotlin.math.ceil(maxX)
}

internal class Rundenpunkte(private val punkt: LineCartesianLayer.Point) : LineCartesianLayer.PointProvider {
    override fun getPoint(entry: LineCartesianLayerModel.Entry, seriesIndex: Int, extraStore: ExtraStore) =
        punkt.takeIf { entry.x % 1.0 == 0.0 }

    override fun getLargestPoint(extraStore: ExtraStore) = punkt
}

/** Amtliche Werte bleiben bis zum nächsten Rundenwechsel konstant. */
private object Rundenstufen : LineCartesianLayer.Interpolator {
    override fun interpolate(
        context: CartesianDrawingContext,
        path: Path,
        points: List<Offset>,
        visibleIndexRange: IntRange,
    ) {
        for (i in visibleIndexRange) {
            val punkt = points[i]
            if (i == visibleIndexRange.first) {
                path.moveTo(punkt.x, punkt.y)
            } else {
                val vorher = points[i - 1]
                if (vorher.y != punkt.y) path.lineTo(punkt.x, vorher.y)
                path.lineTo(punkt.x, punkt.y)
            }
        }
    }
}

private fun diagramm(verlauf: Inflationsverlauf): Inflationsdiagramm {
    val abschnitte = verlauf.reihen.keys.flatMap { id -> verlauf.abschnitte(id).map { id to it } }
    val modell = if (abschnitte.isEmpty()) null else CartesianChartModel(LineCartesianLayerModel.build {
        for ((id, bereich) in abschnitte) {
            val werte = verlauf.reihen.getValue(id)
            series(x = bereich.map { verlauf.zeitpunkte[it].x }, y = bereich.map { werte[it]!!.rate.wert / 100.0 })
        }
    })
    return Inflationsdiagramm(verlauf, abschnitte.map { it.first }, modell)
}

@Composable
internal fun Waehrungspolitik(
    runde: Int,
    leitzins: Basispunkte,
    preisinflation: Basispunkte?,
    warenkorb: Map<Rohstoff, Int>,
    rundenwerte: List<Rundenwerte>?,
    historie: List<InflationswertBeobachtung> = emptyList(),
    zugpreise: List<Zugpreisstand> = emptyList(),
    gleitendeInflation: Boolean = true,
    inflationsRunden: Int = 5,
) {
    val zeitraum = if (inflationsRunden == 1) "1 Runde" else "$inflationsRunden Runden"
    val preise = remember(rundenwerte) { rundenwerte.orEmpty().associateBy { it.runde } }
    val standard = remember(warenkorb) { listOf(Leitzinsreihe) + inflationskoerbe(warenkorb) }
    val alle = remember(standard) { standard + (rohstoffpreise + baupreise).map { it.reihe } }
    val dunkel = blattFarben.papier.luminance() < .5f
    val farben = remember(alle, dunkel) {
        val palette = if (dunkel) listOf(0xFFF7F5EB, 0xFFFFD88B, 0xFF78DCCC, 0xFF9ABAFF, 0xFFFFA080, 0xFFEAB0FC)
            else listOf(0xFF293649, 0xFF865809, 0xFF007162, 0xFF2855AF, 0xFFBF421B, 0xFF892A91)
        alle.mapIndexed { i, reihe ->
            reihe.id to (palette.getOrNull(i)?.let { Color(it) }
                ?: Color.hsv((i * 137.5f) % 360, if (dunkel) .52f else .8f, if (dunkel) .96f else .63f))
        }.toMap()
    }
    var sichtbar by rememberSaveable { mutableStateOf(arrayListOf(Leitzinsreihe.id, "fest")) }
    val auswahl = remember(alle, sichtbar) { alle.filter { it.id in sichtbar } }
    fun waehlen(id: String, allein: Boolean) {
        sichtbar = when {
            allein -> arrayListOf(id)
            id in sichtbar -> ArrayList(sichtbar - id)
            else -> ArrayList(sichtbar + id)
        }
    }

    val quelle = remember(rundenwerte, historie, zugpreise, auswahl, gleitendeInflation, inflationsRunden) { Any() }
    val aktuell by key(quelle) {
        produceState<Inflationsdiagramm?>(null) {
            value = withContext(Dispatchers.Default) { diagramm(inflationsverlauf(auswahl, rundenwerte, historie, zugpreise,
                inflationsRunden.takeIf { gleitendeInflation })) }
        }
    }
    val scroll = rememberVicoScrollState()
    val zoom = rememberVicoZoomState(initialZoom = Zoom.Content)
    DokumentBereich(dokument = {
        Leseblatt(Modifier.fillMaxWidth().testTag("waehrungspolitik")) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Kennwert("Leitzins", leitzins.zuProzentString())
                    Kennwert("Preisinflation", preisinflation?.zuProzentString() ?: "–")
                    Kennwert("Runde", runde.toString())
                }
                HorizontalDivider()
                val daten = aktuell
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically) {
                    Text("Leitzins und Inflation", style = MaterialTheme.typography.titleLarge)
                    if (daten?.modell != null) {
                        val verlauf = daten.verlauf
                        Wertetabelle("Leitzins und Inflation", verlauf.zeitpunkte.size, auswahl.map { it.titel },
                            zeitpunkt = { verlauf.zeitpunkte[it].beschriftung }) { i, spalte ->
                            verlauf.reihen.getValue(auswahl[spalte].id)[i]?.text()
                        }
                    }
                }
                when {
                    auswahl.isEmpty() -> Text("Wähle mindestens eine Kurve aus.")
                    daten == null -> Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                        LinearProgressIndicator()
                    }
                    daten.modell == null -> Text("Für die Auswahl fehlen noch Rundenwerte.")
                    else -> {
                        val linien = daten.linien.map { id ->
                            val farbe = farben.getValue(id)
                            LineCartesianLayer.rememberLine(
                                fill = LineCartesianLayer.LineFill.single(Fill(farbe)),
                                interpolator = if (id == Leitzinsreihe.id || id == "fest") Rundenstufen
                                    else LineCartesianLayer.Interpolator.Sharp,
                                pointProvider = remember(farbe) {
                                    val punkt = ShapeComponent(Fill(farbe), CircleShape)
                                    Rundenpunkte(LineCartesianLayer.Point(punkt, 5.dp))
                                },
                            )
                        }
                        CartesianChartHost(
                            modifier = Modifier.fillMaxWidth().height(220.dp).testTag("inflationsdiagramm"),
                            chart = rememberCartesianChart(
                                rememberLineCartesianLayer(
                                    lineProvider = LineCartesianLayer.LineProvider.series(*linien.toTypedArray()),
                                    rangeProvider = Rundenbereich,
                                ),
                                bottomAxis = rememberVollrundenachse(),
                                endAxis = VerticalAxis.rememberEnd(valueFormatter = prozentAchse),
                                getXStep = { 1.0 },
                            ),
                            model = daten.modell, scrollState = scroll, zoomState = zoom,
                        )
                    }
                }
                if (rundenwerte == null) Text("Der Host liefert nur den Verlauf des festen Warenkorbs.")
                Text("Kreise markieren Rundenwechsel. Tippen schaltet Kurven um, langes Drücken zeigt eine einzeln.",
                    style = MaterialTheme.typography.bodyMedium)
                val letzterStand = daten?.verlauf?.zeitpunkte?.lastOrNull()
                letzterStand?.zug?.let { zug ->
                    Text("Runde ${zug.runde} · nach Zug ${zug.zugId}",
                        style = MaterialTheme.typography.titleSmall)
                }
                @Composable
                fun Eintrag(reihe: Waehrungsreihe, titel: String = reihe.titel) {
                    val wert = daten?.verlauf?.takeIf { letzterStand?.runde == runde }
                        ?.reihen?.get(reihe.id)?.lastOrNull()
                    val hinweis = when {
                        reihe.id !in sichtbar -> null
                        reihe is Inflationsreihe && reihe.mengen.isEmpty() -> "Korb leer"
                        wert != null -> wert.text()
                        else -> "–"
                    }
                    val symbol = when (reihe.id) {
                        "leitzins" -> R.drawable.katalog_mark
                        "erzeuger", "erzeuger-teil" -> R.drawable.wirtschaftseinheit_foerster
                        "verbraucher", "verbraucher-teil" -> R.drawable.rohstoff_nahrung
                        else -> R.drawable.market
                    }
                    ReihenZeile(reihe, farben.getValue(reihe.id), reihe.id in sichtbar, hinweis, symbol,
                        modifier = Modifier.testTag("inflation:${reihe.id}"), waehlen = ::waehlen, titel = titel)
                }
                val nachId = standard.associateBy { it.id }
                Eintrag(Leitzinsreihe)
                Eintrag(nachId.getValue("fest"))
                if (rundenwerte != null) Eintrag(nachId.getValue("rundenrate"))
                if (gleitendeInflation) {
                    Text("Nach jedem Zug zählt die Preisänderung zum vorigen Zug. Der Durchschnitt umfasst bis zu $zeitraum. Jede Ware zählt mit ihrer Menge " +
                        "im festen Warenkorb. Fehlt ein Vergleichspreis, entfällt nur diese Ware in diesem Zug.",
                        style = MaterialTheme.typography.bodyMedium)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    fun umschalten(ids: List<String>) {
                        sichtbar = ArrayList(if (ids.all { it in sichtbar }) sichtbar - ids else sichtbar + (ids - sichtbar))
                    }
                    Korbschalter("Teilwarenkorb", listOf("erzeuger-teil", "verbraucher-teil"), sichtbar, ::umschalten)
                    Korbschalter("Einheitswarenkorb", listOf("erzeuger", "verbraucher"), sichtbar, ::umschalten)
                }
                for ((id, titel) in listOf("erzeuger" to "Erzeugerpreise", "verbraucher" to "Verbraucherpreise")) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { Eintrag(nachId.getValue("$id-teil"), titel) }
                        Box(Modifier.weight(1f)) { Eintrag(nachId.getValue(id), titel) }
                    }
                }
                for (reihe in auswahl) if (reihe.id !in nachId) Eintrag(reihe)
                if (rundenwerte != null) Text("Die Rundenänderung zeigt auch Zwischenpreise seit Rundenbeginn. " +
                    "Im Warenkorb zählen nur Waren mit Preisen an beiden Zeitpunkten.",
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
    }, seite = {
        Leseblatt(Modifier.fillMaxWidth()) {
            var gebaeude by rememberSaveable { mutableStateOf(false) }
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Einzelpreise", style = MaterialTheme.typography.titleLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(!gebaeude, { gebaeude = false }, label = { Text("Rohstoffe") })
                    FilterChip(gebaeude, { gebaeude = true }, label = { Text("Gebäude") })
                }
                if (gebaeude) {
                    Text("Gesamter Bauwert einschließlich Grundgebäude. Der kostenlose Hauptbahnhof entfällt.",
                        style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text("Fester Inflationswarenkorb", style = MaterialTheme.typography.titleMedium)
                    Text("Preisänderung gegenüber früheren Runden.",
                        style = MaterialTheme.typography.bodyMedium)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
                        Text("Ware", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                        ProzentSpalte("1 Runde")
                        if (inflationsRunden > 1) ProzentSpalte(zeitraum)
                    }
                }
                for (eintrag in if (gebaeude) baupreise else rohstoffpreise) {
                    val reihe = eintrag.reihe
                    val ware = if (gebaeude) null else reihe.mengen.keys.single()
                    if (ware == unverarbeiteteRohstoffe.first()) Gruppentitel("Erzeuger · unverarbeitet")
                    if (ware == verarbeiteteRohstoffe.first()) Gruppentitel("Verbraucher · verarbeitet")
                    ReihenZeile(reihe, farben.getValue(reihe.id), reihe.id in sichtbar,
                        ware?.let { "${warenkorb.getOrDefault(it, 0)} ×" }, eintrag.symbol,
                        Modifier.testTag("einzelpreis:${reihe.id}"), ::waehlen,
                        inflation = ware?.let { art -> listOf(1, inflationsRunden).distinct().map { abstand ->
                            rohstoffinflation(preise, runde, art, abstand)?.let { wert ->
                                (if (wert.wert > 0) "+" else "") + wert.zuProzentString()
                            } ?: "–"
                        } })
                }
            }
        }
    })
}

private val prozentAchse = CartesianValueFormatter { _, wert, _ ->
    java.math.BigDecimal.valueOf(wert).setScale(2, java.math.RoundingMode.HALF_UP)
        .stripTrailingZeros().toPlainString().replace('.', ',') + " %"
}

@Composable
private fun Kennwert(titel: String, wert: String) {
    Column {
        Text(titel, style = MaterialTheme.typography.labelLarge)
        Text(wert, style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"))
    }
}

@Composable
private fun RowScope.Korbschalter(
    titel: String, ids: List<String>, sichtbar: List<String>, umschalten: (List<String>) -> Unit,
) {
    val zustand = when {
        ids.all { it in sichtbar } -> ToggleableState.On
        ids.none { it in sichtbar } -> ToggleableState.Off
        else -> ToggleableState.Indeterminate
    }
    Column(Modifier.weight(1f)) {
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().triStateToggleable(zustand, role = Role.Checkbox, onClick = { umschalten(ids) })
            .heightIn(min = 48.dp).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TriStateCheckbox(state = zustand, onClick = null)
            Text(titel, style = MaterialTheme.typography.titleSmall, color = blattFarben.messing)
        }
    }
}

@Composable
private fun Gruppentitel(titel: String) {
    HorizontalDivider()
    Text(titel, style = MaterialTheme.typography.titleSmall, color = blattFarben.messing)
}

@Composable
private fun ReihenZeile(
    reihe: Waehrungsreihe, farbe: Color, aktiv: Boolean, wert: String?, symbol: Int? = null,
    modifier: Modifier = Modifier, waehlen: (String, Boolean) -> Unit, titel: String = reihe.titel,
    inflation: List<String>? = null,
) {
    Row(modifier.fillMaxWidth().background(if (aktiv) blattFarben.auswahl else blattFarben.papier, MaterialTheme.shapes.small)
        .semantics { toggleableState = ToggleableState(aktiv) }
        .combinedClickable(role = Role.Checkbox, onClickLabel = "Kurve umschalten",
            onLongClickLabel = "Nur diese Kurve anzeigen", onClick = { waehlen(reihe.id, false) },
            onLongClick = { waehlen(reihe.id, true) })
        .heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Box(Modifier.size(11.dp).background(if (aktiv) farbe else blattFarben.text.copy(alpha = .2f), CircleShape))
        if (symbol != null) Image(rememberSpielIcon(symbol, 32.dp), null, Modifier.size(32.dp))
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically) {
            Text(titel, Modifier.padding(end = 6.dp), style = MaterialTheme.typography.bodyMedium)
            if (wert != null) Text(wert, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"))
        }
        inflation?.let { werte ->
            Row { werte.forEach { ProzentSpalte(it) } }
        }
    }
}

@Composable
private fun ProzentSpalte(text: String) {
    Text(text, Modifier.width(78.dp), textAlign = TextAlign.End,
        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
}
