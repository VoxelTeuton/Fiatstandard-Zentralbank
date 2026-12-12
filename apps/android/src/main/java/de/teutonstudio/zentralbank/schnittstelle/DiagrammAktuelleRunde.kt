package de.teutonstudio.zentralbank.schnittstelle

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.patrykandpatrick.vico.compose.cartesian.axis.Axis
import com.patrykandpatrick.vico.compose.cartesian.CartesianDrawingContext
import com.patrykandpatrick.vico.compose.cartesian.CartesianMeasuringContext
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisGuidelineComponent
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.ColumnCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.data.LineCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.common.DashedShape
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.LineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.data.ExtraStore
import de.teutonstudio.zentralbank.datenbank.SpielZeitpunkt
import kotlin.math.roundToInt
import kotlin.math.abs

internal data class DiagrammSubrundenDaten(
    val x: List<Double>,
    val y: List<Number>,
    val prognoseAbX: Double,
)

internal val leererDiagrammEintrag = DiagrammLegendenEintrag(
    id = "diagramm-leerzustand",
    bezeichnung = "",
    farbe = Color.Transparent,
)

internal fun bilanzDiagrammYBereich(istLeer: Boolean): CartesianLayerRangeProvider =
    if (istLeer) {
        CartesianLayerRangeProvider.fixed(minY = -1.0, maxY = 1.0)
    } else {
        CartesianLayerRangeProvider.auto()
    }

internal fun rundenDiagrammMaxX(
    zeitpunkt: SpielZeitpunkt,
    rundenAnzahl: Int,
): Double {
    val letzteRunde = (rundenAnzahl - 1).coerceAtLeast(1)
    // Rundendaten bleiben auf der Vollrundenachse. Zugwerte besitzen ihre
    // eigene explizite [PreisZeitpunkt]-Achse und werden nicht hier skaliert.
    return letzteRunde.toDouble()
}

internal fun leeresLinienDiagrammModell(maxX: Number): CartesianChartModel =
    CartesianChartModel(
        LineCartesianLayerModel.build {
            series(
                x = listOf(0.0, maxX.toDouble().coerceAtLeast(1.0)),
                y = listOf(0, 0),
            )
        }
    )

internal fun leeresSaeulenDiagrammModell(maxX: Number): CartesianChartModel =
    CartesianChartModel(
        ColumnCartesianLayerModel.build {
            series(
                x = listOf(0.0, maxX.toDouble().coerceAtLeast(1.0)),
                y = listOf(0, 0),
            )
        }
    )

internal fun rundenXWerteOhneSubrunden(
    anzahl: Int,
): List<Int> {
    require(anzahl >= 0) { "Die Anzahl der Rundenwerte darf nicht negativ sein." }
    return List(anzahl) { runde -> runde }
}

internal fun erweitereDiagrammUmSubrunden(
    x: Collection<Number>,
    y: Collection<Number>,
    zeitpunkt: SpielZeitpunkt,
): DiagrammSubrundenDaten {
    require(x.size == y.size) { "X- und Y-Werte müssen gleich lang sein." }
    // Diese Kompatibilitätsfunktion nimmt ausschließlich Vollrundendaten an.
    // Früher wurden daraus erfundene, duplizierte Subrunden erzeugt. Echte
    // Preisdiagramme verwenden stattdessen PreisSnapshot.zeitpunkt.achsenPosition.
    return DiagrammSubrundenDaten(
        x = x.map(Number::toDouble),
        y = y.toList(),
        prognoseAbX = zeitpunkt.runde.toDouble(),
    )
}

fun LineCartesianLayerModel.BuilderScope.seriesMitGepunkteterAktuellerRunde(
    x: Collection<Number>,
    y: Collection<Number>,
    aktuelleRundeX: Number? = null,
    zeitpunkt: SpielZeitpunkt? = null,
) {
    require(x.size == y.size) { "X- und Y-Werte müssen gleich lang sein." }
    if (x.isEmpty()) return

    val subrundenDaten = zeitpunkt?.let { aktuellerZeitpunkt ->
        erweitereDiagrammUmSubrunden(x, y, aktuellerZeitpunkt)
    }
    val xWerte = subrundenDaten?.x ?: x.toList()
    val yWerte = subrundenDaten?.y ?: y.toList()
    val prognoseAbX = subrundenDaten?.prognoseAbX
        ?: (aktuelleRundeX ?: xWerte.last()).toDouble()
    val prognoseIndex = xWerte.indexOfFirst { wert -> wert.toDouble() >= prognoseAbX }
        .takeIf { it >= 0 }
        ?: xWerte.lastIndex
    val historischeAnzahl = prognoseIndex.coerceAtLeast(1)
    val gepunkteterStart = (prognoseIndex - 1).coerceAtLeast(0)

    series(
        x = xWerte.take(historischeAnzahl),
        y = yWerte.take(historischeAnzahl),
    )
    series(
        x = xWerte.drop(gepunkteterStart),
        y = yWerte.drop(gepunkteterStart),
    )
}

fun ColumnCartesianLayerModel.BuilderScope.seriesMitSubrundenPrognose(
    x: Collection<Number>,
    y: Collection<Number>,
    zeitpunkt: SpielZeitpunkt,
) {
    val daten = erweitereDiagrammUmSubrunden(x, y, zeitpunkt)
    series(x = daten.x, y = daten.y)
}

@Composable
@Suppress("UNUSED_PARAMETER")
fun rememberRundenachse(
    zeitpunkt: SpielZeitpunkt,
): HorizontalAxis<Axis.Position.Horizontal.Bottom> {
    // Die Datenreihen enthalten Vollrunden, keine nach Spielerzahl skalierten Subrunden.
    val itemPlacer = remember {
        HorizontalAxis.ItemPlacer.aligned(spacing = { 1 })
    }
    return HorizontalAxis.rememberBottom(
        valueFormatter = vollrundenAchsenFormatter,
        itemPlacer = itemPlacer,
    )
}

internal val vollrundenAchsenFormatter = CartesianValueFormatter { _, value, _ ->
    value.roundToInt().toString()
}

@Composable
fun rememberVollrundenachse(): HorizontalAxis<Axis.Position.Horizontal.Bottom> {
    // Der Vico-Placer berücksichtigt Labelbreite und Zoom. Eine Beschriftung
    // für jede Runde erzeugt bei langen Verläufen tausende Texte pro Bild.
    val itemPlacer = remember { HorizontalAxis.ItemPlacer.aligned(spacing = { 1 }) }
    val hilfslinie = rememberAxisGuidelineComponent(
        shape = DashedShape(
            shape = CircleShape,
            dashLength = 2.dp,
            gapLength = 4.dp,
        )
    )
    return HorizontalAxis.rememberBottom(
        valueFormatter = vollrundenAchsenFormatter,
        guideline = hilfslinie,
        itemPlacer = itemPlacer,
    )
}

@Composable
fun rememberLinienMitGepunkteterAktuellerRunde(
    eintraege: List<DiagrammLegendenEintrag>,
): List<LineCartesianLayer.Line> = eintraege.flatMap { eintrag ->
    val farbe = eintrag.farbe
    val fuellung = remember(farbe) {
        LineCartesianLayer.LineFill.single(Fill(farbe))
    }
    val interpolator = remember {
        DichteabhaengigerLinienInterpolator
    }
    listOf(
        LineCartesianLayer.rememberLine(
            fill = fuellung,
            interpolator = interpolator,
        ),
        LineCartesianLayer.rememberLine(
            fill = fuellung,
            stroke = LineCartesianLayer.LineStroke.Dashed(
                cap = StrokeCap.Round,
                dashLength = 2.dp,
                gapLength = 4.dp,
            ),
            interpolator = interpolator,
        ),
    )
}

internal object DichteabhaengigerLinienInterpolator : LineCartesianLayer.Interpolator {
    private val kurve = LineCartesianLayer.Interpolator.cubic(curvature = 0.5f)

    override fun interpolate(
        context: CartesianDrawingContext,
        path: Path,
        points: List<Offset>,
        visibleIndexRange: IntRange,
    ) {
        if (visibleIndexRange.isEmpty()) return
        val grenze = with(context.density) { 2.dp.toPx() }
        val dicht = (visibleIndexRange.first + 1..visibleIndexRange.last).all { index ->
            abs(points[index].x - points[index - 1].x) <= grenze
        }
        // Bei dicht liegenden Runden sind die Bögen kaum sichtbar, aber teuer zu
        // rastern. Jeder Punkt bleibt im Pfad; beim Zoom kehren die Bögen zurück.
        val interpolator = if (dicht) LineCartesianLayer.Interpolator.Sharp else kurve
        interpolator.interpolate(context, path, points, visibleIndexRange)
    }
}

@Composable
internal fun rememberEmissionsSaeulenMitGepunkteterAktuellerRunde(
    eintraege: List<DiagrammLegendenEintrag>,
    prognoseAbX: Number,
    dicke: Dp = 8.dp,
): ColumnCartesianLayer {
    val provider = rememberSaeulenAnbieter(eintraege, prognoseAbX, dicke, formCache = true)
    return remember(provider, dicke) { EmissionsSaeulenLayer(provider, dicke) }
}

/** Vico summiert sonst für jede Serie erneut alle vorhergehenden Säulenbreiten. */
private class EmissionsSaeulenLayer(
    provider: ColumnCartesianLayer.ColumnProvider,
    private val dicke: Dp,
) : ColumnCartesianLayer(provider) {
    override fun CartesianMeasuringContext.getCumulatedThickness(count: Int): Float = (dicke * count).pixels
}

@Composable
fun rememberSaeulenMitGepunkteterAktuellerRunde(
    eintraege: List<DiagrammLegendenEintrag>,
    prognoseAbX: Number,
    dicke: Dp = 8.dp,
): ColumnCartesianLayer.ColumnProvider {
    return rememberSaeulenAnbieter(eintraege, prognoseAbX, dicke, formCache = false)
}

@Composable
private fun rememberSaeulenAnbieter(
    eintraege: List<DiagrammLegendenEintrag>,
    prognoseAbX: Number,
    dicke: Dp,
    formCache: Boolean,
): ColumnCartesianLayer.ColumnProvider {
    val farbenIndex = remember(eintraege) { saeulenFarbenIndex(eintraege.map { it.farbe }) }
    val normaleSaeulen = farbenIndex.farben.map { farbe ->
        rememberLineComponent(fill = Fill(farbe), thickness = dicke)
    }
    val punktForm = remember(formCache) {
        val basis = DashedShape(shape = CircleShape, dashLength = 2.dp, gapLength = 4.dp)
        if (formCache) DiagrammFormCache(basis) else basis
    }
    val aktuelleSaeulen = farbenIndex.farben.map { farbe ->
        rememberLineComponent(
            fill = Fill(farbe),
            thickness = dicke,
            shape = punktForm,
        )
    }
    val prognoseStart = prognoseAbX.toDouble()

    return remember(farbenIndex, normaleSaeulen, aktuelleSaeulen, prognoseStart) {
        object : ColumnCartesianLayer.ColumnProvider {
            override fun getColumn(
                entry: ColumnCartesianLayerModel.Entry,
                seriesIndex: Int,
                extraStore: ExtraStore,
            ): LineComponent {
                val saeulen = if (entry.x >= prognoseStart) aktuelleSaeulen else normaleSaeulen
                return saeulen[farbenIndex.serieZuFarbe[seriesIndex % farbenIndex.serieZuFarbe.size]]
            }

            override fun getWidestSeriesColumn(
                seriesIndex: Int,
                extraStore: ExtraStore,
            ): LineComponent = normaleSaeulen[farbenIndex.serieZuFarbe[seriesIndex % farbenIndex.serieZuFarbe.size]]
        }
    }
}
