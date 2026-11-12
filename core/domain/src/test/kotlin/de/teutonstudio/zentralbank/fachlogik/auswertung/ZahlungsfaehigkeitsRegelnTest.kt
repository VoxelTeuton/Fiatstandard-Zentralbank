package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class ZahlungsfaehigkeitsRegelnTest {
    private val anna = SpielerId("anna")
    private val bert = SpielerId("bert")
    private fun mitBanksicherheit(): SpielZustand {
        val hex = KartenHexagon(radius = 3)
        val felder = hex.felder()
        val feld = felder.first()
        val schuld = Anleihe(AnleiheId("schuld"), anna, Geld.mark(5), 10000, 3)
        return SpielZustand(
            spieler = listOf(Spieler(anna, "Anna"), Spieler(bert, "Bert", anleihen = listOf(schuld.id))),
            karte = Spielkarte(id = "bank", name = "Bank", hexagon = hex,
                gelaendefelder = felder.map { GelaendeFeld(it, GelaendeTyp.EBENE) },
                belegung = KartenBelegung(
                    ecken = listOf(EckBelegung(feld.ecken().first(), EckGebaeudeTyp.HAUPTBAHNHOF, anna)),
                    felder = listOf(FeldBelegung(feld, FeldAnlage.Geschaeftsbank)))),
            anleihen = mapOf(schuld.id to schuld),
            marktpreise = Rohstoff.entries.associateWith { Geld.mark(20) },
            zugStatus = ZugStatus(1, anna, ZugPhase.Prozug, ProzugStatus(begonnen = true,
                verbindlichkeiten = listOf(FaelligeVerbindlichkeit(
                    VerbindlichkeitId(schuld.id, 1, VerbindlichkeitArt.UNVERMOEGEN), anna,
                    KontoId.Spieler(bert), Geld.mark(5))))))
    }
    @Test fun zulaessigeEmissionRettetAuchBeiLeeremBankkonto() {
        val s = mitBanksicherheit()
        assertEquals(Geld.NULL, s.bankkonto)
        assertTrue(AnleihenAuswertung.freieGeschaeftsbankPlaetze(s, anna) > 0)
        val p = ZahlungsfaehigkeitsAuswertung.plan(s, anna)
        assertTrue(p.anleiheMoeglich)
        assertFalse(p.automatischeAbwicklungNoetig)
    }
    @Test fun freierBankplatzOhneBewertbareSicherheitIstKeineRettung() {
        val p = ZahlungsfaehigkeitsAuswertung.plan(mitBanksicherheit().copy(marktpreise = emptyMap()), anna)
        assertFalse(p.anleiheMoeglich)
        assertTrue(p.automatischeAbwicklungNoetig)
    }
    @Test fun fehlenderPreisDesPflichtrohstoffsIstKeinKostenloserImport() {
        val basis = mitBanksicherheit()
        val ecke = basis.karte!!.belegung.ecken.single().position
        val s = basis.copy(zugStatus = ZugStatus(1, anna, ZugPhase.Prozug, ProzugStatus(begonnen = true,
            verwaltungsVerpflichtungen = listOf(VerwaltungsVerpflichtung(
                VerwaltungsVerpflichtungId(1, ecke), EckGebaeudeTyp.HAUPTBAHNHOF,
                mapOf(Rohstoff.NAHRUNG to 3))))), marktpreise = basis.marktpreise - Rohstoff.NAHRUNG)
        assertTrue(ZahlungsfaehigkeitsAuswertung.plan(s, anna).automatischeAbwicklungNoetig)
    }
}
