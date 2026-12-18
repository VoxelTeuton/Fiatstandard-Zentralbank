package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import java.math.RoundingMode
import androidx.compose.runtime.Composable
import de.teutonstudio.zentralbank.fachlogik.auswertung.AussenhandelsAuswertung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielBeobachtung
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.modell.Handelsmengen
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand

private val preisFormat = Regex("""[0-9]+([,.][0-9]{0,2})?""")

/** Immer aus der letzten manuellen Eingabe rechnen. So bleibt auch 10 ℳ für 3 Stück
 * nach beliebig vielen Mengenänderungen exakt derselbe Preis für 3 Stück. */
internal fun vereinbarterPreis(text: String, bezugsmenge: Int, menge: Int): Geld? {
    if (!preisFormat.matches(text.trim()) || bezugsmenge <= 0 || menge <= 0) return null
    val cent = geldEingabe(text).centWert * menge.toBigInteger()
    return Geld.cent((cent + (bezugsmenge / 2).toBigInteger()) / bezugsmenge.toBigInteger())
}

internal fun preisabweichung(preis: Geld, markt: Geld): String {
    val prozent = (preis - markt).centWert.toBigDecimal().movePointRight(2)
        .divide(markt.centWert.toBigDecimal(), 1, RoundingMode.HALF_UP)
    val vorzeichen = if (prozent.signum() > 0) "+" else ""
    return vorzeichen + prozent.toPlainString().replace('.', ',') + " %"
}

internal fun marktangebot(
    ich: SpielerId, partner: SpielerId, ware: Rohstoff, menge: Int, kauf: Boolean, preis: Geld,
): SpielAktion.HandelsangebotErstellen {
    val waren = mapOf(ware to menge)
    return SpielAktion.HandelsangebotErstellen(
        ich, partner,
        angeboteneRohstoffe = if (kauf) emptyMap() else waren,
        geforderteRohstoffe = if (kauf) waren else emptyMap(),
        angebotenerGeldbetrag = if (kauf) preis else Geld.NULL,
        geforderterGeldbetrag = if (kauf) Geld.NULL else preis,
    )
}

internal fun SpielBeobachtung.konditionen() =
    Handelskonditionen(markt.preise.associate { it.rohstoff to it.preis }, hafenpunkte, zugHandel)

internal fun SpielZustand.konditionen(ich: SpielerId) = Handelskonditionen(marktpreise,
    AussenhandelsAuswertung.hafenpunkte(this, ich), AussenhandelsAuswertung.mengen(this, ich))

internal class Handelskonditionen(
    private val preise: Map<Rohstoff, Geld>,
    private val punkte: Int,
    private val mengen: Handelsmengen,
) {
    @Composable
    fun Hafenvergleich(ware: Rohstoff, menge: Int) {
        val markt = preise[ware]
        if (markt == null || markt <= Geld.NULL || punkte == 0) {
            Kennzahl("Import / Export", if (punkte == 0) "Kein freier, versorgter Seehafen" else "Kein Marktpreis", ware)
            return
        }
        for (art in AussenhandelsArt.entries) {
            val preis = AussenhandelsAuswertung.gesamtpreis(markt, menge, punkte, art,
                AussenhandelsAuswertung.bisher(mengen, ware, art))
            val import = art == AussenhandelsArt.IMPORT
            val differenz = if (import) preis - markt * menge else markt * menge - preis
            Kennzahl(if (import) "Import" else "Export",
                "${preis.zuMarkString()} (${if (import) "+" else "−"}${differenz.zuMarkString()})", ware)
        }
    }

    @Composable
    fun Vergleich(gabe: VertragsLeistung, erhalt: VertragsLeistung) {
        fun wert(seite: VertragsLeistung): Geld? {
            var summe = seite.geld
            for ((ware, n) in seite.waren) {
                val markt = preise[ware]?.takeIf { it > Geld.NULL } ?: return null
                summe += markt * n
            }
            return summe
        }
        val verkauf = erhalt.waren.isEmpty()
        val basis = wert(if (verkauf) gabe else erhalt)
        val preis = wert(if (verkauf) erhalt else gabe)
        val abweichung = if (preis == null || basis == null || basis <= Geld.NULL) "Kein Marktpreis"
            else "${basis.zuMarkString()} · ${preisabweichung(preis, basis)}"
        Kennzahl(if (gabe.waren.isNotEmpty() && erhalt.waren.isNotEmpty()) "Tauschwert" else "Marktpreis", abweichung)
        for ((ware, n) in gabe.waren.entries + erhalt.waren.entries) Hafenvergleich(ware, n)
    }
}
