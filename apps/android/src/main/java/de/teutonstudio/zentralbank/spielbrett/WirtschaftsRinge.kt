package de.teutonstudio.zentralbank.spielbrett

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.modell.*

data class Wirtschaftsring(
    val standort: KartenEcke, val besitzer: SpielerId, val farbe: Color, val faktor: Int, val felder: List<KartenFeld>,
    private val festeFaktorfarbe: Boolean = false,
) {
    // Einmal gegen Weiß mischen, damit die Geländefarbe den Faktor nicht verfälscht.
    val ton = when {
        festeFaktorfarbe || faktor == 3 -> farbe.copy(alpha = 1f)
        faktor == 2 -> farbe.copy(alpha = .7f).compositeOver(Color.White)
        else -> farbe.copy(alpha = .4f).compositeOver(Color.White)
    }
}

internal fun wirtschaftsringe(
    standort: KartenEcke, besitzer: SpielerId, farbe: Color, faktoren: Map<KartenFeld, Int>,
): List<Wirtschaftsring> = faktoren.entries.groupBy({ it.value }, { it.key }).map { (faktor, felder) ->
    Wirtschaftsring(standort, besitzer, farbe, faktor, felder)
}

// Über dem Boden, unter Gleisen und Gebäuden. Tiefentest und Perspektive übernimmt die Spielszene.
private const val RING_HOEHE = AUFLAGEN_HOEHE + OBERFLAECHEN_ABSTAND + .015f

internal class WirtschaftsFlaechen(
    val meshes: Map<Color, GelaendeMeshDaten> = emptyMap(),
    val schilder: List<Pair<Wirtschaftsring, List<GrundDreieck>>> = emptyList(),
)

/** Pro Spieler zählt der stärkste Anschluss. Bei mehreren Spielern bekommt jeder
 * einen gleich großen Dreiecksanteil, damit keine Mischfarbe einen neuen Besitzer suggeriert. */
internal fun wirtschaftsflaechen(
    ringe: List<Wirtschaftsring>, geometrie: SpielbrettGeometrie,
): WirtschaftsFlaechen {
    val belegung = mutableMapOf<KartenFeld, MutableMap<SpielerId, Wirtschaftsring>>()
    for (ring in ringe) for (feld in ring.felder) {
        val jeSpieler = belegung.getOrPut(feld) { mutableMapOf() }
        if (ring.faktor > (jeSpieler[ring.besitzer]?.faktor ?: 0)) jeSpieler[ring.besitzer] = ring
    }
    val gruppen = mutableMapOf<Color, MutableList<GrundDreieck>>()
    // Auch zwei gleichfarbige Ringe desselben Standorts bekommen jeweils ein eigenes Schild.
    val schilder = java.util.IdentityHashMap<Wirtschaftsring, MutableList<GrundDreieck>>()
    for ((feld, jeSpieler) in belegung) {
        // Den Rand des ganzen Felds freilassen. Bei mehreren Spielern
        // schließen die Farbanteile innerhalb dieses Rands lückenlos an.
        val grund = geometrie.dreieck(feld.zu3DPosition())
        val dreieck = grund.copy(ecken = grund.eingerueckteEcken(.04f))
        if (jeSpieler.size == 1) {
            val ring = jeSpieler.values.first()
            gruppen.getOrPut(ring.ton) { mutableListOf() }.add(dreieck)
            schilder.getOrPut(ring) { mutableListOf() }.add(dreieck)
            continue
        }
        val spieler = jeSpieler.values.sortedBy { it.besitzer.wert }
        val (a, b, c) = dreieck.ecken
        fun entlang(von: BrettPunkt, bis: BrettPunkt, t: Float) = von + (bis - von) * t
        // Je ein Schildanker pro Spieler, unabhängig von der Anzahl der Streifen.
        spieler.forEachIndexed { index, ring ->
            val links = entlang(a, b, index.toFloat() / spieler.size)
            val rechts = entlang(a, b, (index + 1f) / spieler.size)
            schilder.getOrPut(ring) { mutableListOf() }.add(dreieck.copy(ecken = listOf(links, rechts, c)))
        }

        // Beide Feldorientierungen haben dieselbe schräge Kante. Vom oberen
        // zum unteren Ende nimmt die Streifenlänge erst linear zu, dann ab.
        // Ganze Farbfolgen je Hälfte geben jeder Farbe genau dieselbe Fläche.
        val oben = if (dreieck.position.ausrichtung == DreieckAusrichtung.UNTEN) b else a
        val unten = c
        val spitze = if (oben == b) a else b
        val halb = spieler.size * maxOf(1, 6 / spieler.size)
        var innen = oben
        var aussen = oben
        for (i in 1..2 * halb) {
            val t = i.toFloat() / halb
            val neuInnen = entlang(oben, unten, t / 2)
            val neuAussen = if (i <= halb) entlang(oben, spitze, t) else entlang(spitze, unten, t - 1)
            val teile = gruppen.getOrPut(spieler[(i - 1) % spieler.size].ton) { mutableListOf() }
            if (i > 1) teile.add(dreieck.copy(ecken = listOf(innen, aussen, neuInnen)))
            if (i < 2 * halb) teile.add(dreieck.copy(ecken = listOf(aussen, neuAussen, neuInnen)))
            innen = neuInnen
            aussen = neuAussen
        }
    }
    return WirtschaftsFlaechen(
        gruppen.mapValues { (_, teile) -> requireNotNull(erstelleFlachesDreiecksMesh(teile.asSequence(), RING_HOEHE)) },
        ringe.sortedByDescending { it.faktor }.mapNotNull { ring ->
            schilder[ring]?.let { ring to it }
        },
    )
}

private val hintergrund = Color(0xEC102520)

@Composable
internal fun WirtschaftsFaktoren(
    flaechen: WirtschaftsFlaechen, belegt: Set<DreieckPosition>, blick: State<PfadBlick?>, modifier: Modifier,
    vorschau: Boolean = false,
) {
    val schrift = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    } }
    Canvas(modifier.testTag("wirtschaftsringe")) {
        val kamera = blick.value ?: return@Canvas
        val radius = 11.dp.toPx()
        val mindestabstand = if (vorschau) 1.6f * radius else 3 * radius
        val schilder = mutableListOf<Pair<Offset, Wirtschaftsring>>()
        for ((ring, felder) in flaechen.schilder) {
            for (feld in felder) {
                if (feld.position in belegt) continue
                val mitte = kamera.punkt(feld.mittelpunkt, RING_HOEHE) ?: continue
                if (mitte.x !in radius..size.width - radius || mitte.y !in radius..size.height - radius) continue
                val ecke = kamera.punkt(feld.ecken.first(), RING_HOEHE) ?: continue
                if ((ecke - mitte).getDistance() < mindestabstand) continue
                if (schilder.any { (ort, _) -> (ort - mitte).getDistance() < 3 * radius }) continue
                schilder += mitte to ring
                break
            }
        }
        schrift.textSize = 12.dp.toPx()
        for ((mitte, ring) in schilder) {
            val faktor = ring.faktor
            drawCircle(ring.farbe, radius, mitte)
            drawCircle(hintergrund, radius - 1.5.dp.toPx(), mitte)
            schrift.color = Color.White.toArgb()
            drawContext.canvas.nativeCanvas.drawText("×$faktor", mitte.x,
                mitte.y - (schrift.ascent() + schrift.descent()) / 2f, schrift)
        }
    }
}
