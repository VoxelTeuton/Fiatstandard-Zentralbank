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
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.SpielIconCache
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rohstoffIconPfad

internal const val WELTKARTE_BITMAP_BREITE = 320
internal const val WELTKARTE_BITMAP_HOEHE = 176

internal data class WeltkartenInhalt(
    val wirtschaft: WirtschaftsSchwebekarte? = null,
    val kosten: Map<Rohstoff, Int> = emptyMap(),
    val bank: GeschaeftsbankBestand? = null,
)

internal fun WeltkartenInhalt.zeichneWeltkarte(context: Context): Bitmap {
    val bitmap = Bitmap.createBitmap(WELTKARTE_BITMAP_BREITE, WELTKARTE_BITMAP_HOEHE, Bitmap.Config.ARGB_8888)
    WeltkartenZeichnung(Canvas(bitmap), context.resources).zeichne(this)
    return bitmap
}

private class WeltkartenZeichnung(private val flaeche: Canvas, private val ressourcen: Resources) {
    private val pinsel = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val schrift = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val iconRahmen = RectF()

    fun zeichne(inhalt: WeltkartenInhalt) {
        pinsel.color = 0xEE15232F.toInt()
        flaeche.drawRoundRect(1f, 1f, 319f, 175f, 13f, 13f, pinsel)
        pinsel.color = 0xFF415466.toInt()
        pinsel.style = Paint.Style.STROKE
        pinsel.strokeWidth = 2f
        flaeche.drawRoundRect(2f, 2f, 318f, 174f, 12f, 12f, pinsel)
        pinsel.style = Paint.Style.FILL

        val wirtschaft = inhalt.wirtschaft
        val bank = inhalt.bank ?: wirtschaft?.bankBestand
        val titel = wirtschaft?.titel ?: if (bank != null) "Geschäftsbank" else "Baukosten"
        text(titel, 13f, 31f, 24f, 294f)
        if (bank != null) {
            zeichneBank(bank)
            return
        }

        val status = listOfNotNull(wirtschaft?.status, wirtschaft?.bezugszeit).joinToString(" · ")
        if (status.isNotEmpty()) text(status, 14f, 50f, 15f, 292f, 0xFFB6C7D5.toInt())
        if (wirtschaft != null) {
            mengenZeile("+ Ertrag", wirtschaft.plus, 59f, 0xFF254838.toInt())
            mengenZeile("− Verbrauch", wirtschaft.minus, 96f, 0xFF503336.toInt())
        }
        if (inhalt.kosten.values.any { it > 0 }) {
            mengenZeile("Kosten", inhalt.kosten, if (wirtschaft == null) 75f else 133f, 0xFF304454.toInt())
        }
    }

    private fun zeichneBank(bestand: GeschaeftsbankBestand) {
        pinsel.color = 0xFF304454.toInt()
        flaeche.drawRoundRect(10f, 46f, 310f, 111f, 8f, 8f, pinsel)
        val anleihen = if (bestand.anleihen == 1) "1 Anleihe" else "${bestand.anleihen} Anleihen"
        text(anleihen, 19f, 90f, 34f, 282f)
        text("Rundenzinsen", 15f, 135f, 17f, 290f, 0xFFB6C7D5.toInt())
        text(bestand.rundenzinsen.zuMarkString(), 15f, 159f, 23f, 290f)
    }

    private fun mengenZeile(titel: String, mengen: Map<Rohstoff, Int>, oben: Float, farbe: Int) {
        pinsel.color = farbe
        flaeche.drawRoundRect(10f, oben, 310f, oben + 33f, 6f, 6f, pinsel)
        text(titel, 15f, oben + 22f, 14f, 78f)

        val vorhanden = Rohstoff.entries.filter { (mengen[it] ?: 0) > 0 }
        if (vorhanden.isEmpty()) {
            text("—", 104f, oben + 22f, 14f, 28f)
            return
        }
        val spaltenBreite = minOf(45f, 206f / vorhanden.size)
        pinsel.alpha = 255
        vorhanden.forEachIndexed { index, rohstoff ->
            val mitte = 99f + spaltenBreite * (index + 0.5f)
            val icon = SpielIconCache.laden(ressourcen, rohstoff.rohstoffIconPfad(), 16)
            iconRahmen.set(mitte - 8f, oben + 1f, mitte + 8f, oben + 17f)
            flaeche.drawBitmap(icon, null, iconRahmen, pinsel)
            val zahl = mengen.getValue(rohstoff).toString()
            schrift.color = Color.WHITE
            schrift.textAlign = Paint.Align.CENTER
            schrift.textSize = 13f
            schrift.textScaleX = 1f
            schrift.textScaleX = minOf(1f, (spaltenBreite - 2f) / schrift.measureText(zahl))
            flaeche.drawText(zahl, mitte, oben + 30f, schrift)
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
        val anzeige = TextUtils.ellipsize(inhalt, schrift, breite, TextUtils.TruncateAt.END).toString()
        flaeche.drawText(anzeige, links, basislinie, schrift)
    }
}
