package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.ablauf.SpielAblauf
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
    @Test fun gemeinsamErreichbareBankTeiltIhreDreiPlaetzeUndGibtBeiTilgungEinenFrei() {
        val basis = mitBanksicherheit()
        val karte = requireNotNull(basis.karte)
        val bank = karte.belegung.felder.single().position
        val ecken = karte.belegung.ecken + EckBelegung(bank.ecken()[1], EckGebaeudeTyp.HAUPTBAHNHOF, bert)
        val start = basis.copy(karte = karte.copy(belegung = karte.belegung.copy(ecken = ecken)),
            bankUndOffshoreRegelnAktiv = true, rundenzähler = 1)
        val engine = StandardSpielEngine()
        fun emission(spieler: SpielerId) =
            SpielAktion.AnleiheEmittieren(spieler, Geld.mark(2), 500, 3)

        assertEquals(3, AnleihenAuswertung.freieGeschaeftsbankPlaetze(start, anna))
        assertEquals(3, AnleihenAuswertung.freieGeschaeftsbankPlaetze(start, bert))
        val emittiert = engine.anwenden(start, emission(anna)).getOrThrow().zustand
        val id = emittiert.bankAnleihen.single()
        assertEquals(mapOf(id to bank), emittiert.anleiheBankstandorte)
        assertEquals(2, AnleihenAuswertung.freieGeschaeftsbankPlaetze(emittiert, bert))
        val fällig = emittiert.copy(rundenzähler = 5, zugStatus = ZugStatus(2, anna, ZugPhase.Prozug))
        val angefangen = engine.anwenden(fällig,
            SpielAktion.ProzugBeginnen(2)).getOrThrow().zustand
        val aufstockung = SpielAktion.AnleiheAufstocken(
            anna, id, Geld.mark(3), 500, 3,
        )
        val vorher = angefangen.spieler.first().geldkonto
        val abgeloest = engine.anwenden(angefangen, aufstockung).getOrThrow()
        val neu = abgeloest.zustand
        val neueId = neu.bankAnleihen.single()
        assertFalse(id in neu.anleihen)
        assertEquals(mapOf(neueId to bank), neu.anleiheBankstandorte)
        assertEquals(vorher + Geld.mark(1), neu.spieler.first().geldkonto)
        assertEquals(listOf(id), neu.zugStatus!!.prozug.beglicheneVerbindlichkeiten.map { it.anleihe })
        assertEquals(neu, SpielAblauf(angefangen, abgeloest.ereignisse).zustand)
        assertEquals(3, AnleihenAuswertung.bankModellstufe(5, 5, 9))

        val getilgt = engine.anwenden(angefangen, SpielAktion
            .VerbindlichkeitBegleichen(2, angefangen.zugStatus!!.prozug.verbindlichkeiten.single().id)).getOrThrow().zustand
        assertTrue(getilgt.anleiheBankstandorte.isEmpty())
        assertEquals(3, AnleihenAuswertung.freieGeschaeftsbankPlaetze(getilgt, bert))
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
