package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import de.teutonstudio.zentralbank.schnittstelle.theme.BlattFarben
import kotlin.math.sign

internal class WirtschaftsFarben(val blatt: BlattFarben) {
    private val dunkel = blatt.papier.luminance() < .5f
    val ertrag = if (dunkel) Color(0xFF72D7AA) else Color(0xFF167050)
    val einsatz = if (dunkel) Color(0xFF8FCAFF) else Color(0xFF235E97)
    val versorgung = if (dunkel) Color(0xFFFFAB54) else Color(0xFFBD5300)
}

private val gestrichelt = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))
private val schrift = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
private val planDichte = Density(1f)

/** Der Schaft überlappt nur die breite Basis. So bleibt die Spitze auch bei runden Linienenden frei. */
internal class WirtschaftsPfeilkopf(val spitze: Offset, nachLinks: Boolean = false, skala: Float = 1f) {
    private val richtung = if (nachLinks) -skala else skala
    val schaftende = spitze - Offset(8f * richtung, 0f)
    val dreieck = Path().apply {
        val basisX = spitze.x - 9f * richtung
        moveTo(spitze.x, spitze.y)
        lineTo(basisX, spitze.y - 5f * skala)
        lineTo(basisX, spitze.y + 5f * skala)
        close()
    }
}

/** Alle Maße einschließlich der Schrift liegen im selben Koordinatensystem wie die Modellplätze. */
internal fun DrawScope.zeichneWirtschaftsPlan(farben: WirtschaftsFarben, messer: TextMeasurer) {
    val plan = WirtschaftsGraph
    val papier = farben.blatt.papier
    fun text(wort: String, mitte: Offset, farbe: Color, stil: TextStyle = schrift) {
        val layout = messer.measure(wort, stil, density = planDichte)
        drawText(layout, farbe, mitte - Offset(layout.size.width / 2f, layout.size.height / 2f))
    }
    fun karte(rechteck: Rect, grund: Color, rand: Color) {
        val rundung = CornerRadius(10f)
        drawRoundRect(grund, rechteck.topLeft, rechteck.size, rundung)
        drawRoundRect(rand, rechteck.topLeft, rechteck.size, rundung, style = Stroke(1.3f))
    }
    fun menge(punkt: Offset, menge: Int?, farbe: Color) {
        if (menge == null) return
        drawCircle(papier, 11f, punkt)
        drawCircle(farbe, 10.5f, punkt, style = Stroke(1.4f))
        text(menge.toString(), punkt, farbe)
    }

    fun zeichneWeg(weg: Path, farbe: Color) {
        drawPath(weg, papier, style = Stroke(6f))
        drawPath(weg, farbe, style = Stroke(2.6f, cap = StrokeCap.Round))
    }

    val orange = farben.versorgung
    fun leitung(weg: Path) {
        // An Kreuzungen bleibt die darunterliegende Leitung optisch getrennt.
        drawPath(weg, papier, style = Stroke(8f))
        drawPath(weg, orange, style = Stroke(2.5f, pathEffect = gestrichelt))
    }
    fun abzweig(start: Offset, ende: Offset, anzahl: Int? = null) {
        val kopf = WirtschaftsPfeilkopf(ende)
        leitung(Path().apply { moveTo(start.x, start.y); lineTo(kopf.schaftende.x, ende.y) })
        drawCircle(orange, 3.2f, start)
        drawPath(kopf.dreieck, orange)
        menge((start + ende) / 2f, anzahl, orange)
    }
    // Drei getrennte Zuleitungen links, je eine gemeinsame Mengenleitung rechts.
    for ((ware, x) in listOf("NAHRUNG" to 949f, "KOHLE" to 930f, "SCHWEROEL" to 912f)) {
        val quelle = plan.knoten.getValue(ware).rahmen
        val eingaenge = plan.koerbe.mapNotNull { korb ->
            val index = korb.modelle.indexOfFirst { it.id == ware }
            if (index < 0) null else korb.rahmen.centerLeft +
                Offset(-2f, (index - (korb.modelle.size - 1) / 2f) * 23f)
        }
        val y = when (ware) {
            "NAHRUNG" -> quelle.bottom + 18f
            "SCHWEROEL" -> quelle.top - 6f
            else -> quelle.center.y
        }
        leitung(Path().apply {
            when (ware) {
                "NAHRUNG" -> moveTo(quelle.center.x, quelle.bottom)
                "SCHWEROEL" -> moveTo(quelle.center.x, quelle.top)
                else -> moveTo(quelle.right, y)
            }
            if (ware != "KOHLE") lineTo(quelle.center.x, y)
            lineTo(x, y)
            moveTo(x, minOf(y, eingaenge.minOf { it.y }))
            lineTo(x, maxOf(y, eingaenge.maxOf { it.y }))
        })
        for (ziel in eingaenge) abzweig(Offset(x, ziel.y), ziel)
    }
    for ((korb, pfeile) in plan.versorgung) {
        val x = korb.rahmen.right + 22f
        leitung(Path().apply {
            moveTo(korb.rahmen.right, korb.mitte.y)
            lineTo(x, korb.mitte.y)
            moveTo(x, pfeile.minOf { it.nach.mitte.y })
            lineTo(x, pfeile.maxOf { it.nach.mitte.y })
        })
        for (pfeil in pfeile) {
            abzweig(Offset(x, pfeil.nach.mitte.y), pfeil.nach.rahmen.centerLeft - Offset(2f, 0f), pfeil.menge)
        }
    }

    for (pfeil in plan.produktion) {
        val von = pfeil.von
        val nach = pfeil.nach
        val farbe = if (pfeil.art == WirtschaftsFluss.ERTRAG) farben.ertrag else farben.einsatz
        val versatz = (nach.mitte.y - von.mitte.y).sign * 15f
        val start = von.rahmen.centerRight + Offset(2f, versatz)
        val eingang = if (von.id == "EISEN") -15f else -versatz
        val ende = nach.rahmen.centerLeft + Offset(-2f, eingang)
        val kopf = WirtschaftsPfeilkopf(ende)
        val lang = ende.x - start.x > 100f
        val bogenEnde = if (lang) ende.x - 38f else kopf.schaftende.x
        // Kurze Bögen bleiben unter der mittigen Mengenangabe symmetrisch.
        val bogenStart = if (lang) maxOf(start.x, bogenEnde - 72f) else start.x + (ende.x - bogenEnde)
        val mitteX = (bogenStart + bogenEnde) / 2f
        val weg = Path().apply {
            moveTo(start.x, start.y)
            lineTo(bogenStart, start.y)
            cubicTo(mitteX, start.y, mitteX, ende.y, bogenEnde, ende.y)
            if (lang) lineTo(kopf.schaftende.x, ende.y)
        }
        val label = if (lang) Offset(ende.x - 24f, ende.y) else (start + ende) / 2f
        zeichneWeg(weg, farbe)
        drawPath(kopf.dreieck, farbe)
        menge(label, pfeil.menge, farbe)
    }

    fun Sammelpfeil.zeichnen(farbe: Color) {
        val koepfe = ziele.map { (ziel, anzahl) ->
            WirtschaftsPfeilkopf(ziel.rahmen.centerLeft - Offset(2f, 0f)) to anzahl
        }
        val weg = Path().apply {
            if (verbindung != null) {
                val (oben, unten) = verbindung
                // Die Kurven verlassen die Karten senkrecht und treffen die gemeinsame Linie tangential.
                val ende = oben.x + 10f
                for (start in listOf(oben, unten)) {
                    moveTo(start.x, start.y)
                    cubicTo(start.x, start.y + (mitteY - start.y) * .68f, ende - 6f, mitteY, ende, mitteY)
                }
                lineTo(abzweigX, mitteY)
            } else {
                val startX = quellen.maxOf { it.rahmen.right } + 2f
                val mitteX = (startX + abzweigX) / 2f
                for (quelle in quellen) {
                    val startY = quelle.mitte.y + (mitteY - quelle.mitte.y).sign * 15f
                    moveTo(quelle.rahmen.right + 2f, startY)
                    lineTo(startX, startY)
                    cubicTo(mitteX, startY, mitteX, mitteY, abzweigX, mitteY)
                }
            }
            for ((kopf, _) in koepfe) {
                val ende = kopf.schaftende
                moveTo(abzweigX, mitteY)
                if (ende.y != mitteY) {
                    val x = (abzweigX + geradeAbX) / 2f
                    cubicTo(x, mitteY, x, ende.y, geradeAbX, ende.y)
                }
                lineTo(ende.x, ende.y)
            }
        }
        zeichneWeg(weg, farbe)
        for ((kopf, anzahl) in koepfe) {
            drawPath(kopf.dreieck, farbe)
            menge(kopf.spitze - Offset(24f, 0f), anzahl, farbe)
        }
    }
    plan.metzgerEingang.zeichnen(farben.einsatz)
    plan.raffinerieAusgang.zeichnen(farben.ertrag)

    for (knoten in plan.alleKnoten.values) {
        if (knoten.warenkorb) {
            val r = knoten.rahmen
            drawRoundRect(orange.copy(alpha = .07f), r.topLeft, r.size, CornerRadius(10f))
            drawRoundRect(orange, r.topLeft, r.size, CornerRadius(10f),
                style = Stroke(2.6f, pathEffect = gestrichelt))
        } else karte(knoten.rahmen,
            if (knoten.istGebaeude) farben.blatt.urkunde else farben.blatt.auswahl,
            if (knoten.istGebaeude) farben.blatt.text.copy(alpha = .35f) else farben.ertrag.copy(alpha = .64f))
        val beschriftung = knoten.mitte + Offset(0f, 22f)
        if (knoten.modelle.size > 1) {
            val breite = knoten.rahmen.width / knoten.modelle.size
            for ((index, modell) in knoten.modelle.withIndex()) {
                val x = knoten.rahmen.left + (index + .5f) * breite
                text(modell.titel, Offset(x, beschriftung.y), farben.blatt.text, schrift.copy(fontSize = 12.sp))
            }
        } else if (knoten.id == "SYNTHETIK_RAFFINERIE") {
            text("Synthetik-", beschriftung - Offset(0f, 7f), farben.blatt.text, schrift.copy(fontSize = 14.sp))
            text("Raffinerie", beschriftung + Offset(0f, 7f), farben.blatt.text, schrift.copy(fontSize = 14.sp))
        } else {
            val titel = knoten.modelle.single().titel
            text(titel, beschriftung, farben.blatt.text, if (titel.length >= 12) schrift.copy(fontSize = 14.sp) else schrift)
        }
    }
}
