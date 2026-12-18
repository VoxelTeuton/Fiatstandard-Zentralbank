package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.planung.GeplanteBewegung
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import com.google.android.filament.View
import dev.romainguy.kotlin.math.Float4
import io.github.sceneview.math.Position
import io.github.sceneview.math.Transform
import io.github.sceneview.utils.cullingProjectionTransform
import io.github.sceneview.utils.viewTransform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun vorbereitetePfadkarte(
    modell: Spielbrett3DModell,
    geometrie: SpielbrettGeometrie,
    plan: Gleisplan,
    lage: MilitaerLage?,
    bewegungen: List<GeplanteBewegung>,
    modus: PfadModus,
    hafen: KartenEcke?,
): Militaerkarte? = key(remember(modell, geometrie, plan, lage, bewegungen, modus, hafen) { Any() }) {
    produceState<Militaerkarte?>(null) {
        value = withContext(Dispatchers.Default) {
            militaerkarte(modell, geometrie, plan, lage, bewegungen, modus, hafen)
        }
    }.value
}

private data class LinienStil(val art: LinienArt, val farbe: Color, val blockiert: Boolean)
private class Kartenbild(
    val flaeche: Path,
    val linien: Map<LinienStil, Path>,
    val frei: Path,
    val ringe: Map<Color, Path>,
    val spitzen: Map<Color, Path>,
)

/** Die Spitzen liegen zwischen den Kantenmitten und bleiben so neben den Truppen sichtbar. */
private fun Path.pfeilspitze(von: Offset, bis: Offset, dichte: Float) {
    val delta = bis - von
    val laenge = delta.getDistance()
    if (laenge < 3f * dichte) return
    val richtung = delta / laenge
    val groesse = minOf(8f * dichte, laenge * .35f)
    val quer = Offset(-richtung.y, richtung.x) * (groesse * .82f)
    val mitte = (von + bis) * .5f
    val spitze = mitte + richtung * (groesse * .68f)
    val fuss = mitte - richtung * (groesse * .68f)
    moveTo(spitze.x, spitze.y)
    lineTo(fuss.x + quer.x, fuss.y + quer.y)
    lineTo(fuss.x - quer.x, fuss.y - quer.y)
    close()
}

/** Einzig die Aussparungen der pendelnden Frachter ändern sich während der Fahrt. */
internal class Schiffsorte {
    val orte = mutableMapOf<String, BrettPunkt>()
    var revision = 0L
        private set
    fun setze(id: String, ort: BrettPunkt) {
        if (orte.put(id, ort) != ort) revision++
    }
}

/** Dieselbe perspektivische Projektion wie SceneView.worldToScreen, einmal pro Bild ausgelesen. */
internal data class PfadBlick(val matrix: Transform, val breite: Int, val hoehe: Int, val nahgrenze: Float) {
    fun punkt(p: BrettPunkt, y: Float): Offset? = punkt(Float4(p.x, y, p.z, 1f))
    fun punkt(p: Position): Offset? = punkt(Float4(p, 1f))

    private fun punkt(welt: Float4): Offset? {
        val clip = matrix * welt
        if (clip.w <= nahgrenze) return null
        val x = (.5f + .5f * clip.x / clip.w) * breite
        val oben = (.5f - .5f * clip.y / clip.w) * hoehe
        return if (x.isFinite() && oben.isFinite()) Offset(x, oben) else null
    }
}

internal fun View.pfadBlick(): PfadBlick? {
    val ausschnitt = viewport
    if (ausschnitt.width <= 0 || ausschnitt.height <= 0) return null
    val kamera = camera ?: return null
    return PfadBlick(kamera.cullingProjectionTransform * kamera.viewTransform,
        ausschnitt.width, ausschnitt.height, kamera.near)
}

/** Die Zeichenebene bleibt bei Kamerafahrten bestehen, bis das nächste Bild vollständig ist. */
internal class PfadProjektion(private val karte: Militaerkarte, private val dichte: Float) {
    private var bild by mutableStateOf<Kartenbild?>(null)
    private var letzterBlick: PfadBlick? = null

    val schiffsorte = Schiffsorte()
    private var revision = -1L
    private var schiffe by mutableStateOf(Path())

    fun aktualisiere(blick: PfadBlick) {
        val neu = blick != letzterBlick
        if (!neu && revision == schiffsorte.revision) return
        fun kreis(ort: BrettPunkt, y: Float, radius: Float, minimum: Float): Rect? {
            val mitte = blick.punkt(ort, y) ?: return null
            val rechts = blick.punkt(ort + BrettPunkt(radius, 0f), y) ?: return null
            val oben = blick.punkt(ort + BrettPunkt(0f, radius), y) ?: return null
            val r = maxOf((rechts - mitte).getDistance(), (oben - mitte).getDistance(), minimum * dichte)
            return Rect(mitte, r)
        }
        revision = schiffsorte.revision
        if (schiffsorte.orte.isNotEmpty()) {
            val maske = Path()
            for (ort in schiffsorte.orte.values) {
                kreis(ort, WASSER_DREIECK_HOEHE, FRACHTER_LAENGE * .57f, 3f)?.let { maske.addOval(it) }
            }
            schiffe = maske
        }
        if (!neu) return
        val frei = Path()
        val ringe = mutableMapOf<Color, Path>()
        for ((ort, y, radius, farbe) in karte.standorte) {
            val rand = kreis(ort, y, radius, if (farbe == null) 1f else 5f) ?: continue
            frei.addOval(rand)
            if (farbe != null) ringe.getOrPut(farbe) { Path() }.addOval(rand)
        }
        val flaeche = Path()
        for (kontur in karte.schraffur) {
            val orte = kontur.mapNotNull { blick.punkt(it, LinienArt.GRENZE.hoehe) }
            if (orte.size != kontur.size || orte.isEmpty()) continue
            flaeche.moveTo(orte.first().x, orte.first().y)
            for (i in 1 until orte.size) flaeche.lineTo(orte[i].x, orte[i].y)
            flaeche.close()
        }
        val spitzen = mutableMapOf<Color, Path>()
        val pfade = linkedMapOf<LinienStil, Path>()
        for ((art, farbe, punkte, blockiert, spur) in karte.linien) {
            val stil = LinienStil(art, farbe, blockiert)
            val pfad = pfade.getOrPut(stil) { Path() }
            val orte = punkte.map { blick.punkt(it, art.hoehe) }
            var stift = false
            for ((i, ort) in orte.withIndex()) {
                if (ort == null) {
                    stift = false
                    continue
                }
                var ziel = ort
                if (spur != 0f) {
                    val delta = (orte.getOrNull(i + 1) ?: ort) - (orte.getOrNull(i - 1) ?: ort)
                    val laenge = delta.getDistance()
                    if (laenge > .001f) ziel += Offset(-delta.y, delta.x) * (spur * 3.7f * dichte / laenge)
                }
                if (stift && art.pfeil) {
                    spitzen.getOrPut(farbe) { Path() }.pfeilspitze(requireNotNull(orte[i - 1]), ort, dichte)
                }
                if (stift) pfad.lineTo(ziel.x, ziel.y) else pfad.moveTo(ziel.x, ziel.y)
                stift = true
            }
        }
        letzterBlick = blick
        bild = Kartenbild(flaeche, pfade, frei, ringe, spitzen)
    }

    @Composable
    fun Ebene(modifier: Modifier) {
        Canvas(modifier) {
            val inhalt = bild ?: return@Canvas
            clipPath(inhalt.frei, ClipOp.Difference) {
                clipPath(schiffe, ClipOp.Difference) {
                    if (!inhalt.flaeche.isEmpty) {
                        drawPath(inhalt.flaeche, Color(0x2440342C))
                        clipPath(inhalt.flaeche) {
                            var x = -size.height
                            while (x < size.width) {
                                drawLine(Color(0x62FFF6DC), Offset(x, size.height), Offset(x + size.height, 0f), 1.15.dp.toPx())
                                x += 6.dp.toPx()
                            }
                        }
                    }
                    // Erst alle Einfassungen, damit auch an Farbübergängen keine dunklen Nähte entstehen.
                    for (art in LinienArt.entries) for (schicht in 0..2) {
                        for ((stil, pfad) in inhalt.linien) {
                            if (stil.art != art) continue
                            val farbe = when (schicht) {
                                0 -> Color(0xDD151E25)
                                1 -> Color(0xEEFFF9DF)
                                else -> stil.farbe
                            }
                            val breite = (if (art == LinienArt.GRENZE || art == LinienArt.HAFENAUSWAHL || art.pfeil) 4f else 2.4f) + (2 - schicht) * 1.35f
                            drawPath(pfad, farbe, alpha = if (stil.blockiert) .36f else 1f, style = Stroke(
                                width = breite.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round,
                            ))
                        }
                    }
                }
            }
            for ((farbe, pfad) in inhalt.spitzen) {
                drawPath(pfad, Color(0xFF151E25), style = Stroke(4.dp.toPx(), join = StrokeJoin.Round))
                drawPath(pfad, Color(0xFFFFF9DF), style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
                drawPath(pfad, farbe)
            }
            for ((farbe, ring) in inhalt.ringe) {
                drawPath(ring, Color(0xDDFFF9DF), style = Stroke(3.9.dp.toPx()))
                drawPath(ring, farbe, style = Stroke(2.5.dp.toPx()))
            }
        }
    }
}
