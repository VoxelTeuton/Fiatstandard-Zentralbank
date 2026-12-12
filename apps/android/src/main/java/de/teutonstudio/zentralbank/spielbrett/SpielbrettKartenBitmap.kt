package de.teutonstudio.zentralbank.spielbrett

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.KatalogZiel
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.SpielIconCache
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rohstoffIconPfad

internal const val WELTKARTE_BITMAP_BREITE = 320
internal const val WELTKARTE_TITEL_HOEHE = 49
private const val RAND = 10
private const val STATUS_HOEHE = 30
private const val BANK_HOEHE = 106
private const val ABSCHNITTSKOPF_HOEHE = 32
private const val ROHSTOFFZEILEN_HOEHE = 60
private const val ROHSTOFFE_PRO_ZEILE = 5
internal val WELTKARTE_TEXTUR_KAPAZITAET = WELTKARTE_TITEL_HOEHE + RAND + STATUS_HOEHE * 2 +
    3 * (ABSCHNITTSKOPF_HOEHE + ((Rohstoff.entries.size + ROHSTOFFE_PRO_ZEILE - 1) / ROHSTOFFE_PRO_ZEILE) *
        ROHSTOFFZEILEN_HOEHE + RAND)

internal data class WeltkartenInhalt(
    val wirtschaft: WirtschaftsSchwebekarte? = null,
    val kosten: Map<Rohstoff, Int> = emptyMap(),
    val bank: GeschaeftsbankBestand? = null,
    val katalog: KatalogZiel? = null,
    val abrechnung: Boolean = false,
) {
    val titel: String get() = wirtschaft?.titel ?: if (bank != null) "Geschäftsbank" else "Baukosten"
    val status: String get() = listOfNotNull(wirtschaft?.status, wirtschaft?.bezugszeit).joinToString(" · ")

    internal data class Abschnitt(val titel: String, val farbe: Int, val zeilen: List<List<Pair<Rohstoff, Int>>>) {
        val hoehe: Int get() = ABSCHNITTSKOPF_HOEHE + ROHSTOFFZEILEN_HOEHE * zeilen.size + RAND
    }

    val abschnitte: List<Abschnitt> = if (bank != null) emptyList() else listOfNotNull(
        abschnitt("Ertrag", 0xFF254838.toInt(), wirtschaft?.plus.orEmpty()),
        abschnitt("Verbrauch", 0xFF503336.toInt(), wirtschaft?.minus.orEmpty()),
        abschnitt("Baukosten", 0xFF304454.toInt(), kosten),
    )

    val texturHoehe: Int = WELTKARTE_TITEL_HOEHE + RAND + if (bank != null) BANK_HOEHE else
        (if (status.isEmpty()) 0 else STATUS_HOEHE) + abschnitte.sumOf { it.hoehe } +
            if (abrechnung) STATUS_HOEHE else 0

    private fun abschnitt(titel: String, farbe: Int, mengen: Map<Rohstoff, Int>): Abschnitt? {
        val zeilen = Rohstoff.entries.mapNotNull { rohstoff ->
            mengen[rohstoff]?.takeIf { it > 0 }?.let { rohstoff to it }
        }.chunked(ROHSTOFFE_PRO_ZEILE)
        return if (zeilen.isEmpty()) null else Abschnitt(titel, farbe, zeilen)
    }
}

internal fun WeltkartenInhalt.zeichneWeltkarte(context: Context, texturKapazitaet: Int = texturHoehe): Bitmap {
    val bitmap = Bitmap.createBitmap(WELTKARTE_BITMAP_BREITE, texturKapazitaet, Bitmap.Config.ARGB_8888)
    val flaeche = Canvas(bitmap).apply { translate(0f, (texturKapazitaet - texturHoehe).toFloat()) }
    WeltkartenZeichnung(flaeche, context.resources).zeichne(this)
    return bitmap
}

private class WeltkartenZeichnung(private val flaeche: Canvas, private val ressourcen: Resources) {
    private val pinsel = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val schrift = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val iconRahmen = RectF()

    fun zeichne(inhalt: WeltkartenInhalt) {
        val hoehe = inhalt.texturHoehe.toFloat()
        pinsel.color = 0xEE15232F.toInt()
        flaeche.drawRoundRect(1f, 1f, 319f, hoehe - 1f, 13f, 13f, pinsel)
        pinsel.color = 0xFF415466.toInt()
        pinsel.style = Paint.Style.STROKE
        pinsel.strokeWidth = 2f
        flaeche.drawRoundRect(2f, 2f, 318f, hoehe - 2f, 12f, 12f, pinsel)
        pinsel.style = Paint.Style.FILL

        val titelFarbe = if (inhalt.katalog == null) Color.WHITE else 0xFFC9E5FF.toInt()
        text(inhalt.titel, 13f, 34f, 30f, if (inhalt.katalog == null) 294f else 266f, titelFarbe)
        if (inhalt.katalog != null) text("›", 285f, 34f, 30f, 21f, titelFarbe)
        if (inhalt.bank != null) {
            zeichneBank(inhalt.bank)
            return
        }

        var oben = WELTKARTE_TITEL_HOEHE.toFloat()
        if (inhalt.status.isNotEmpty()) {
            text(inhalt.status, 14f, oben + 19f, 20f, 292f, 0xFFB6C7D5.toInt())
            oben += STATUS_HOEHE
        }
        inhalt.abschnitte.forEach { abschnitt ->
            zeichneAbschnitt(abschnitt, oben)
            oben += abschnitt.hoehe
        }
        if (inhalt.abrechnung) text("Abrechnung öffnen ›", 14f, oben + 21f, 20f, 292f, 0xFFC9E5FF.toInt())
    }

    private fun zeichneBank(bestand: GeschaeftsbankBestand) {
        pinsel.color = 0xFF304454.toInt()
        flaeche.drawRoundRect(10f, 49f, 310f, 98f, 8f, 8f, pinsel)
        val anleihen = if (bestand.anleihen == 1) "1 Anleihe" else "${bestand.anleihen} Anleihen"
        text(anleihen, 18f, 86f, 37f, 284f)
        text("Rundenzinsen", 15f, 122f, 21f, 290f, 0xFFB6C7D5.toInt())
        text(bestand.rundenzinsen.zuMarkString(), 15f, 150f, 27f, 290f)
    }

    private fun zeichneAbschnitt(abschnitt: WeltkartenInhalt.Abschnitt, oben: Float) {
        pinsel.color = abschnitt.farbe
        flaeche.drawRoundRect(10f, oben, 310f, oben + abschnitt.hoehe - RAND, 8f, 8f, pinsel)
        text(abschnitt.titel, 17f, oben + 24f, 23f, 286f)

        val spaltenBreite = 300f / ROHSTOFFE_PRO_ZEILE
        val iconGroesse = 34
        abschnitt.zeilen.forEachIndexed { index, zeile ->
            val zeileOben = oben + ABSCHNITTSKOPF_HOEHE + index * ROHSTOFFZEILEN_HOEHE
            zeile.forEachIndexed { spalte, (rohstoff, menge) ->
                val mitte = 10f + spaltenBreite * (spalte + 0.5f)
                val icon = SpielIconCache.laden(ressourcen, rohstoff.rohstoffIconPfad(), iconGroesse)
                iconRahmen.set(mitte - iconGroesse / 2f, zeileOben, mitte + iconGroesse / 2f, zeileOben + iconGroesse)
                flaeche.drawBitmap(icon, null, iconRahmen, pinsel)
                val zahl = menge.toString()
                schrift.color = Color.WHITE
                schrift.textAlign = Paint.Align.CENTER
                schrift.textSize = 21f
                schrift.textScaleX = 1f
                schrift.textScaleX = minOf(1f, (spaltenBreite - 5f) / schrift.measureText(zahl))
                flaeche.drawText(zahl, mitte, zeileOben + 55f, schrift)
            }
        }
    }

    private fun text(
        inhalt: String,
        links: Float,
        basislinie: Float,
        groesse: Float,
        breite: Float,
        farbe: Int = Color.WHITE,
    ) {
        schrift.textAlign = Paint.Align.LEFT
        schrift.textScaleX = 1f
        schrift.textSize = groesse
        schrift.color = farbe
        val textBreite = schrift.measureText(inhalt)
        if (textBreite > breite) schrift.textSize = maxOf(groesse * 0.76f, groesse * breite / textBreite)
        val anzeige = TextUtils.ellipsize(inhalt, schrift, breite, TextUtils.TruncateAt.END).toString()
        flaeche.drawText(anzeige, links, basislinie, schrift)
    }
}
