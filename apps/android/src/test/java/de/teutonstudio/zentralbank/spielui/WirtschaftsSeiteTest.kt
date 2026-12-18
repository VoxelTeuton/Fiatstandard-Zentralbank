package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.auswertung.AussenhandelsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.LagerOrtBestand
import de.teutonstudio.zentralbank.fachlogik.beobachtung.AussenhandelsBilanzBeobachtung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.RohstoffBilanzBeobachtung
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class WirtschaftsSeiteTest {
    @Test fun preiseEnthaltenAuchBohrinselUndKompletteMaterialkoerbe() {
        val preise = Rohstoff.entries.associateWith { Geld.cent(751) }
        val mengen = Handelsmengen(importe = mapOf(Rohstoff.STAHL to 3L), exporte = mapOf(Rohstoff.DIESEL to 2L))
        val zeilen = preisliste(preise, 2, mengen).values.flatten()
        val soll = Rohstoff.entries.map { it.name } + BauteilTyp.entries.map { it.name } +
            KriegsEinheitTyp.entries.map { it.name } + "BOHRINSEL"
        assertEquals(soll.sorted(), zeilen.map { it.eintrag.id }.sorted())
        for (z in zeilen) {
            assertEquals(Geld.cent(751) * z.bedarf.values.sum(), z.markt)
            for (art in AussenhandelsArt.entries) {
                val summe = z.bedarf.entries.fold(Geld.NULL) { wert, (ware, n) ->
                    wert + AussenhandelsAuswertung.gesamtpreis(preise.getValue(ware), n, 2, art,
                        AussenhandelsAuswertung.bisher(mengen, ware, art))
                }
                assertEquals(summe, if (art == AussenhandelsArt.IMPORT) z.import else z.export)
            }
        }
        val ohneStahl = preisliste(preise - Rohstoff.STAHL, 0, mengen).values.flatten()
        assertEquals(Geld.NULL, ohneStahl.single { it.eintrag.id == "HAUPTBAHNHOF" }.markt)
        assertTrue(ohneStahl.filter { Rohstoff.STAHL in it.bedarf }.all {
            it.markt == null && it.import == null && it.export == null
        })
    }

    @Test fun ohneHafenpunkteBleibenNurDieMarktpreiseSichtbar() {
        val preise = Rohstoff.entries.associateWith { Geld.mark(1) }
        val zeilen = preisliste(preise, 0, Handelsmengen()).values.flatten()
        assertTrue(zeilen.all { it.markt != null && it.import == null && it.export == null })
    }

    @Test fun mengenZaehlenBeideTauschrichtungenUndKeineFremdenBelege() {
        val a = SpielerId("A")
        val b = SpielerId("B")
        val handel = HandelsAngebot(HandelsAngebotId(1), a, angeboteneRohstoffe = mapOf(Rohstoff.BRETTER to 3),
            geforderteRohstoffe = mapOf(Rohstoff.LEHM to 2), erstelltInRunde = 1, erstelltInZug = 1)
        val beleg = Handelsbeleg("H1", 1, 1, ZugPhase.Zug, handel, b, "B")
        val belege = listOf(beleg, beleg.copy(runde = 3))
        fun reihe(id: SpielerId?, art: Rohstoff) = inlandsMengen(belege, id, 3).getValue(art)
        assertEquals(listOf(0L, 3L, 0L, 3L), reihe(a, Rohstoff.BRETTER))
        assertEquals(listOf(0L, -2L, 0L, -2L), reihe(a, Rohstoff.LEHM))
        assertEquals(listOf(0L, 2L, 0L, 2L), reihe(b, Rohstoff.LEHM))
        assertEquals(reihe(b, Rohstoff.LEHM), reihe(null, Rohstoff.LEHM))
        assertTrue(reihe(SpielerId("C"), Rohstoff.BRETTER).all { it == 0L })
    }

    @Test fun preisbilanzTrenntImportUndExportAuchWennSichBeideAufheben() {
        val ware = Rohstoff.BRETTER
        fun bilanz(r: Int, saldo: Long, importe: Long) = AussenhandelsBilanzBeobachtung(r,
            listOf(RohstoffBilanzBeobachtung(ware, Geld.cent(saldo), 0)), mapOf(ware to Geld.cent(importe)))
        val historie = listOf(bilanz(1, -8, 8), bilanz(3, 0, 17))
        fun reihe(fluss: Geldfluss) = auslandsGeld(historie, 3, fluss).getValue(ware).map { it.cent }
        assertEquals(listOf(0L, -8L, -8L, 0L), reihe(Geldfluss.SALDO))
        assertEquals(listOf(0L, 8L, 8L, 17L), reihe(Geldfluss.AUSGABEN))
        assertEquals(listOf(0L, 0L, 0L, 17L), reihe(Geldfluss.EINNAHMEN))
    }

    @Test fun inlandsGeldEinmalJeVertragMitGegensaetzlichenVorzeichen() {
        val a = SpielerId("A")
        val b = SpielerId("B")
        val ware = Rohstoff.BRETTER
        val handel = HandelsAngebot(HandelsAngebotId(1), a, angeboteneRohstoffe = mapOf(ware to 2),
            geforderterGeldbetrag = Geld.cent(16), erstelltInRunde = 1, erstelltInZug = 1)
        val beleg = Handelsbeleg("H1", 1, 1, ZugPhase.Zug, handel, b, "B")
        val paket = handel.copy(angeboteneRohstoffe = mapOf(ware to 1, Rohstoff.LEHM to 3))
        val belege = listOf(beleg, beleg.copy(runde = 2, leistung = paket), beleg.copy(runde = 3))
        assertEquals(listOf(0L, 16L, 16L, 32L), inlandsGeld(belege, a, 3).getValue(ware).map { it.cent })
        assertEquals(-32L, inlandsGeld(belege, b, 3).getValue(ware).last().cent)
        assertEquals(16L, inlandsGeld(belege, null, 3).getValue(null).last().cent)
        assertTrue(inlandsGeld(belege, SpielerId("C"), 3).values.all { it.last().istNull() })
    }

    @Test fun auslandsbilanzZeigtNurDieMengenDerJeweiligenRunde() {
        fun bilanz(runde: Int, menge: Int) = AussenhandelsBilanzBeobachtung(runde,
            listOf(RohstoffBilanzBeobachtung(Rohstoff.STAHL, Geld.mark(70), menge)))
        val werte = auslandsMengen(listOf(bilanz(1, -3), bilanz(3, 5), bilanz(4, 0)), 4)
        assertEquals(listOf(0L, -3L, 0L, 8L, -5L), werte.getValue(Rohstoff.STAHL))
        assertTrue(werte.getValue(Rohstoff.BRETTER).all { it == 0L })
    }

    @Test fun lagerZeigtJeEinheitEinModellBisZurKapazitaet() {
        val ort = KartenEcke(0, 0)
        val depot = LagerOrtBestand(KartenOrt.Ecke(ort), ort, 80, mapOf(Rohstoff.BRETTER to 4), true)
        assertEquals(List(4) { Rohstoff.BRETTER }, depot.stellplaetze())
        assertEquals(80, depot.copy(bestand = mapOf(Rohstoff.MEHL to Int.MAX_VALUE)).stellplaetze().size)
        assertTrue(depot.copy(bestand = emptyMap()).stellplaetze().isEmpty())
    }

    @Test fun schlussansichtBehaeltNurHandelUndFinanzen() {
        val basis = SpielEventReducer.phaseAbgleichen(SpielEventArbeitsbereich(), 3L, "Zug")
        val preise = SpielEventReducer.datenseiteOeffnen(basis, EventDatenseite.PREISE)
        val konto = SpielEventReducer.dialogOeffnen(preise, EventDatenseite.SALDO).nurDatenseiten()
        assertEquals(2, konto.events.size)
        val handel = SpielEventReducer.dialogOeffnen(konto, EventDatenseite.MARKTPLATZ)
        assertEquals(preise.aktivesEventId, handel.aktivesEventId)
        assertNull(basis.nurDatenseiten().aktivesEventId)
    }
}
