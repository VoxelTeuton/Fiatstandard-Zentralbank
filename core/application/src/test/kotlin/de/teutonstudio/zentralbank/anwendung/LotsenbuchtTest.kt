package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.LagerAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.AussenhandelsAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp.*
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff.*
import de.teutonstudio.zentralbank.fachlogik.start.erstelleStandardSpiel
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

/** Spielprobe zum Entwurf in docs/TUTORIAL.md. Die beiden Nachbarn spielen feste Züge. */
class LotsenbuchtTest {
    private val start = erstelleStandardSpiel(listOf("Mühlheim", "Lehmau", "Eisenfels"))
    private val ich = start.spieler[0].id
    private val nord = start.spieler[1].id
    private val ost = start.spieler[2].id
    private val hbf = KartenEcke(-10, 0)
    private val lehmau = KartenEcke(0, -12)
    private val eisenfels = KartenEcke(10, 0)
    private val kai = KartenEcke(-6, 8)
    private val insel = KartenEcke(0, 16)
    private val innen = angrenzendeFelder(hbf)
    private val lehm = KartenFeld(-1, -7, DreieckHaelfte.OBEN)
    private val eisen = KartenFeld(-2, -4, DreieckHaelfte.OBEN)
    private val brenner = KartenFeld(-1, -6, DreieckHaelfte.UNTEN)
    private val zweiteKohle = KartenFeld(-2, -5, DreieckHaelfte.OBEN)
    private val schreiner = innen[5]
    private val stahlwerk = KartenFeld(0, -5, DreieckHaelfte.OBEN)
    private val bank = KartenFeld(-2, -4, DreieckHaelfte.UNTEN)
    private val viehhof = KartenFeld(1, -5, DreieckHaelfte.UNTEN)
    private val metzger = KartenFeld(1, -5, DreieckHaelfte.OBEN)
    private val bohrturm = KartenFeld(0, -4, DreieckHaelfte.OBEN)
    private val raffinerie = KartenFeld(0, -4, DreieckHaelfte.UNTEN)
    private val lager = KartenFeld(-1, -4, DreieckHaelfte.UNTEN)
    private val korb = rohstoffe(BRETTER to 1, ZIEGEL to 1, STAHL to 1)

    private fun gruendung(baecker: KartenFeld = innen[3]): SpielSitzung {
        val text = requireNotNull(javaClass.getResource("/karten/tutorial/lotsenbucht.json")).readText()
        val karte = Json.decodeFromString<KartenVorlage>(text)
        val vorrat = rohstoffe(NAHRUNG to 6, KOHLE to 6, BRETTER to 6, ZIEGEL to 8, SCHWEROEL to 7)
        val spiel = SpielSitzung(start.copy(
            karte = karte.alsSpielkarte(), warenkorb = korb, inflationsWarenkorb = korb,
            spieler = start.spieler.map { it.copy(geldkonto = Geld.mark(40), rohstoffe = vorrat) },
        ).neuesRegelprofil())
        fun aufbau(id: SpielerId, ort: KartenEcke, anlagen: List<BauteilTyp?>, vararg wege: List<KartenEcke>) {
            val plaetze = angrenzendeFelder(ort)
            spiel.plane(SpielAktion.StartaufstellungBestaetigen(id, buildList {
                add(SpielAktion.HauptbahnhofPlatzieren(id, ort))
                for (weg in wege) (listOf(ort) + weg).zipWithNext { a, b ->
                    add(SpielAktion.SchieneBauen(id, KartenKante.zwischen(a, b)))
                }
                anlagen.forEachIndexed { i, typ ->
                    val feld = if (typ == BAECKER) baecker else plaetze[i]
                    if (typ != null) add(SpielAktion.AnlageErrichten(id, feld, FeldAnlage.Wirtschaftsregion(typ)))
                }
            }))
        }
        aufbau(ich, hbf, listOf(KOHLEMINE, WINDMUEHLE, ACKERBAU, BAECKER, FOERSTER, null),
            (1..4).map { KartenEcke(-10 + it, it * 2) }, (1..5).map { KartenEcke(-10 + 2 * it, 0) })
        aufbau(nord, lehmau, listOf(KOHLEMINE, METZGER, VIEHHOF, ZIEGELBRENNER, null, LEHMINE),
            (1..4).map { KartenEcke(-2 * it, -12) }, (1..5).map { KartenEcke(2 * it, -12) })
        aufbau(ost, eisenfels, listOf(KOHLEMINE, METZGER, VIEHHOF, STAHLFABRIK, null, EISENMINE),
            (1..4).map { KartenEcke(10 - 2 * it, 0) }, (1..4).map { KartenEcke(10 - it, it * 2) },
            listOf(KartenEcke(12, 0)))
        spiel.bau(schreiner, SCHREINER)
        spiel.verarbeite(schreiner, 3)
        return spiel
    }

    private fun SpielSitzung.plane(aktion: SpielAktion) {
        planungsAktionAnwenden(aktion).getOrThrow()
    }

    private fun SpielSitzung.bau(feld: KartenFeld, typ: BauteilTyp) {
        plane(SpielAktion.AnlageErrichten(requireNotNull(zustand.aktiverSpieler), feld, FeldAnlage.Wirtschaftsregion(typ)))
    }

    private fun SpielSitzung.verarbeite(feld: KartenFeld, laeufe: Int) {
        plane(SpielAktion.VerarbeitungAusfuehren(zustand.zugStatus!!.zugId, feld, laeufe))
    }

    private fun SpielSitzung.bestand(ware: Rohstoff) = vorschauZustand.spieler.first().rohstoffe[ware] ?: 0

    private fun SpielSitzung.rundenwechsel(konfliktAmPass: Boolean = false) {
        assertEquals(ich, zustand.aktiverSpieler)
        plane(SpielAktion.ZugBeenden)
        for ((ort, laeufe) in listOf(lehmau to 2, eisenfels to 1)) {
            val runde = zustand.rundenzähler
            if (runde == 1) bau(angrenzendeFelder(ort)[4], if (ort == eisenfels) SCHREINER else LAGER)
            if (runde == 2 && ort == eisenfels) bau(KartenFeld(2, 5, DreieckHaelfte.UNTEN), FOERSTER)
            if (runde in 3..4 && ort == eisenfels) verarbeite(angrenzendeFelder(ort)[4], 2)
            if (runde == 4 && ort == eisenfels) bau(KartenFeld(0, 5, DreieckHaelfte.OBEN), LAGER)
            if (runde <= 3) verarbeite(angrenzendeFelder(ort)[3], laeufe)
            if (konfliktAmPass && ort == eisenfels) plane(SpielAktion.KriegErklaeren(ost, ich))
            plane(SpielAktion.ZugBeenden)
        }
        verarbeite(schreiner, if (zustand.rundenzähler % 2 == 0) 2 else 1)
    }

    private fun SpielSitzung.handel(partner: SpielerId, ware: Rohstoff, menge: Int, mark: Long, verkauf: Boolean = false) {
        val nummer = HandelsAngebotId(zustand.naechsteAngebotsNummer)
        val angebot = SpielAktion.HandelsangebotErstellen(partner, ich, kuerzel = if (partner == nord) "LA" else "EF")
        plane(if (verkauf) angebot.copy(geforderteRohstoffe = mapOf(ware to menge), angebotenerGeldbetrag = Geld.mark(mark))
            else angebot.copy(angeboteneRohstoffe = mapOf(ware to menge), geforderterGeldbetrag = Geld.mark(mark)))
        plane(SpielAktion.HandelsangebotAnnehmen(ich, nummer, kuerzel = "MH"))
    }

    private fun SpielSitzung.exportiereStahl() {
        val art = AussenhandelsArt.EXPORT
        val preis = AussenhandelsAuswertung.gesamtpreis(vorschauZustand, ich, STAHL, 1, art)
        plane(SpielAktion.MitAuslandHandeln(ich, STAHL, 1, preis, art))
    }

    @Test fun baeckerImAussenringVerbrauchtZweiNahrungAusDemLager() {
        val aussen = KartenFeld(0, -9, DreieckHaelfte.UNTEN)
        val spiel = gruendung(baecker = aussen)
        val bereich = spiel.planAuswertung(ich)!!.verlauf!!.bereiche.single()
        assertEquals(1, bereich.laufgrenzen.single { it.feld == aussen }.maximum)
        assertEquals(2, bereich.pflichten.single().bedarf[NAHRUNG])
        assertEquals(4, bereich.ende.rohstoffe[NAHRUNG])
        assertEquals(2, bereich.ende.rohstoffe[GETREIDE])
    }

    private fun ersteMinen() = gruendung().apply {
        val bereich = planAuswertung(ich)!!.verlauf!!.bereiche.single()
        assertTrue(bereich.pflichten.single().bedarf.isEmpty())
        assertEquals(3, bereich.laufgrenzen.count { it.benutzt == 3 && it.maximum == 3 })
        assertEquals(6, bestand(NAHRUNG))
        assertEquals(6, bestand(KOHLE))
        assertEquals(9, bestand(BRETTER))
        assertEquals(6, bestand(ZIEGEL))
        bau(lehm, LEHMINE)
        bau(eisen, EISENMINE)
        assertEquals(3, bestand(BRETTER))
        assertEquals(2, bestand(ZIEGEL))
        assertEquals(0, bestand(LEHM))
    }

    @Test fun alleZiegelOhneLehmineVerbautBlockiertDenAusbau() = with(gruendung()) {
        bau(eisen, EISENMINE)
        bau(zweiteKohle, KOHLEMINE)
        bau(stahlwerk, STAHLFABRIK)
        rundenwechsel()
        assertEquals(0, bestand(LEHM))
        assertEquals(0, bestand(ZIEGEL))
        assertEquals(0, AussenhandelsAuswertung.hafenpunkte(zustand, ich))
        bau(lehm, LEHMINE)
        assertEquals(-2, bestand(ZIEGEL))
        assertTrue(planungsAktionAnwenden(SpielAktion.ZugBeenden).isFailure)
        handel(nord, ZIEGEL, 2, 8)
        rundenwechsel()
        assertEquals(Geld.mark(32), zustand.spieler.first().geldkonto)
        assertEquals(2, bestand(LEHM))
    }

    @Test fun mitLehmKannDerBrennerNochImBauzugDieEigenenZiegelDecken() = with(ersteMinen()) {
        plane(SpielAktion.AnlageErrichten(ich, bank, FeldAnlage.Geschaeftsbank))
        rundenwechsel()
        assertEquals(2, bestand(LEHM))
        assertEquals(0, bestand(ZIEGEL))
        bau(brenner, ZIEGELBRENNER)
        assertEquals(-2, bestand(ZIEGEL))
        verarbeite(brenner, 2)
        assertEquals(0, bestand(ZIEGEL))
        plane(SpielAktion.ZugBeenden)
    }

    private fun ersteZiegel() = ersteMinen().apply {
        rundenwechsel()
        assertEquals(7, bestand(BRETTER))
        assertEquals(2, bestand(LEHM))
        assertEquals(2, bestand(EISEN))
        bau(brenner, ZIEGELBRENNER)
        assertEquals(0, bestand(ZIEGEL))
        verarbeite(brenner, 2)
        assertEquals(2, bestand(ZIEGEL))
    }

    @Test fun stahlVorDerZweitenKohlemineZehrtVomVorrat() = with(ersteZiegel()) {
        bau(stahlwerk, STAHLFABRIK)
        verarbeite(stahlwerk, 2)
        assertEquals(4, bestand(STAHL))
        assertEquals(4, bestand(KOHLE))
        plane(SpielAktion.ZugBeenden)
    }

    private fun bisZurEigenversorgung() = ersteZiegel().apply {
        bau(zweiteKohle, KOHLEMINE)
        rundenwechsel()
        assertEquals(8, bestand(KOHLE))
        verarbeite(brenner, 2)
        bau(stahlwerk, STAHLFABRIK)
        verarbeite(stahlwerk, 2)
        assertEquals(0, bestand(BRETTER))
        assertEquals(0, bestand(ZIEGEL))
        assertEquals(4, bestand(STAHL))
        assertEquals(6, bestand(NAHRUNG))
        assertEquals(6, bestand(KOHLE))
        rundenwechsel()
        assertEquals(4, zustand.rundenzähler)
        assertEquals(4, bestand(BRETTER))
        assertEquals(2, bestand(LEHM))
        assertEquals(8, bestand(KOHLE))
        assertEquals(Geld.mark(40), zustand.spieler.first().geldkonto)
        assertTrue(zustand.handelsbelege.isEmpty())
        assertEquals(Geld.NULL, zustand.auslandskonto)
    }

    @Test fun folgezugErwirtschaftetAlleBaustoffeOhneDieReserveAnzutasten() = with(bisZurEigenversorgung()) {
        verarbeite(brenner, 2)
        verarbeite(stahlwerk, 2)
        assertEquals(4, bestand(BRETTER))
        assertEquals(2, bestand(ZIEGEL))
        assertEquals(8, bestand(STAHL))
        assertEquals(6, bestand(NAHRUNG))
        assertEquals(6, bestand(KOHLE))
        plane(SpielAktion.ZugBeenden)
    }

    private fun SpielSitzung.finanzierung(runde: Int) {
        when (runde) {
            4 -> {
                handel(nord, STAHL, 1, 10, verkauf = true)
                handel(nord, BRETTER, 3, 15)
                handel(nord, ZIEGEL, 2, 8)
            }
            5 -> {
                handel(ost, BRETTER, 3, 15)
                handel(nord, ZIEGEL, 2, 8)
                plane(SpielAktion.AnlageErrichten(ich, bank, FeldAnlage.Geschaeftsbank))
            }
            6 -> {
                plane(SpielAktion.AnleiheEmittieren(ich, Geld.mark(10), 200, 2, zeichnung =
                    AnleiheZeichnung("MH", AnleiheUnterschriften("MH", AnleiheUnterschriften.BANK))))
                handel(ost, BRETTER, 1, 6)
                handel(nord, ZIEGEL, 2, 8)
            }
        }
    }

    private fun SpielSitzung.preisProZiegel() = AussenhandelsAuswertung.gesamtpreis(
        vorschauZustand, ich, ZIEGEL, 1, AussenhandelsArt.IMPORT,
    )

    private fun SpielSitzung.ausbau(mitHandel: Boolean) {
        val kaiRunde = if (mitHandel) 6 else 8
        val metzgerRunde = if (mitHandel) 4 else 5
        val oelStart = metzgerRunde + 1
        for (runde in 4..kaiRunde + 4) {
            assertEquals(runde, zustand.rundenzähler)
            verarbeite(brenner, 2)
            if (mitHandel) finanzierung(runde)
            if (runde == 4) bau(viehhof, VIEHHOF)
            if (runde == metzgerRunde) bau(metzger, METZGER)
            if (runde >= 5) verarbeite(metzger, 2)
            if (runde == oelStart) bau(bohrturm, BOHRTURM)
            if (runde == oelStart + 1) bau(raffinerie, RAFFINERIE)
            if (runde > oelStart) verarbeite(raffinerie, if (runde >= kaiRunde + 3) 2 else 1)
            when (runde - kaiRunde) {
                0 -> {
                    verarbeite(stahlwerk, if (mitHandel) 2 else 1)
                    plane(SpielAktion.EckGebaeudeBauen(ich, kai, EckGebaeudeTyp.HAFEN))
                    plane(SpielAktion.FrachtschiffBauen(ich, kai))
                }
                1 -> {
                    if (mitHandel) {
                        // Nur Bretter steigen um 20 %. Acht Zugwechsel mit je drei Waren.
                        assertEquals(Geld.mark(6), zustand.marktpreise[BRETTER])
                        assertEquals(Basispunkte(83), zustand.rundenwerte.last().preisinflation)
                        assertEquals(Basispunkte.NULL, zustand.leitzins)
                        assertEquals(Geld.mark(4), zustand.marktpreise[ZIEGEL])
                        assertEquals(Geld.cent(520), preisProZiegel())
                        assertEquals(Geld.NULL, zustand.spieler.first().geldkonto)
                    }
                    val anschluss = Seeanschluss(kai, zustand.flotte.single().id)
                    plane(SpielAktion.EckGebaeudeBauen(ich, insel, EckGebaeudeTyp.HAFEN, anschluss))
                    if (mitHandel) {
                        assertEquals(Geld.cent(460), preisProZiegel())
                        exportiereStahl()
                    }
                }
                2 -> {
                    bau(angrenzendeFelder(insel)[4], BOHRTURM)
                    if (mitHandel) {
                        // (20 % für Bretter − 15 % für Stahl) / 33 Vergleiche.
                        assertEquals(Geld.cent(850), zustand.marktpreise[STAHL])
                        assertEquals(Basispunkte(15), zustand.rundenwerte.last().preisinflation)
                        assertEquals(Basispunkte.NULL, zustand.leitzins)
                        verarbeite(stahlwerk, 1)
                        exportiereStahl()
                    }
                }
                3 -> bau(lager, LAGER)
            }
            if (runde >= kaiRunde + 2) {
                assertEquals(1, vorschauZustand.karte!!.belegung.seewege.size)
                assertEquals(2, AussenhandelsAuswertung.hafenpunkte(vorschauZustand, ich))
            }
            for (rest in LagerAuswertung.ueberschuesse(vorschauZustand, ich)) {
                plane(SpielAktion.LagerAktion.UeberschussBehandeln(ich, rest.standort, emptyMap(), rohstoffe(STAMM to rest.menge)))
            }
            if (runde == kaiRunde + 4) plane(SpielAktion.ZugBeenden) else rundenwechsel()
        }
        assertNull(zustand.ergebnis)
    }

    @Test fun beideHaefenDreiZuegeOhneZukaufOderKreditVersorgt() = with(bisZurEigenversorgung()) {
        ausbau(mitHandel = false)
        assertEquals(12, zustand.rundenzähler)
        assertTrue(zustand.handelsbelege.isEmpty())
        assertTrue(zustand.anleiheVertraege.isEmpty())
        assertEquals(Geld.NULL, zustand.auslandskonto)
        assertEquals(Geld.mark(40), zustand.spieler.first().geldkonto)
    }

    @Test fun freiwilligerHandelUndAnleiheBeschleunigenDieUeberfahrt() = with(bisZurEigenversorgung()) {
        ausbau(mitHandel = true)
        assertEquals(10, zustand.rundenzähler)
        assertTrue(zustand.anleihen.isEmpty())
        assertEquals(Geld.cent(532), zustand.spieler.first().geldkonto)
    }

    @Test fun bankplatzAmEigenenGleisUndWaffenstillstandInDerUebungskopie() {
        val original = bisZurEigenversorgung().apply { rundenwechsel() }
        val kopie = original.alsGespeichertesSpiel(1).sitzung()
        with(kopie) {
            verarbeite(brenner, 2)
            val luecke = KartenKante.zwischen(KartenEcke(0, 0), KartenEcke(2, 0))
            val filiale = KartenFeld(0, 0, DreieckHaelfte.UNTEN)
            plane(SpielAktion.SchieneBauen(ich, luecke))
            plane(SpielAktion.AnlageErrichten(ich, filiale, FeldAnlage.Geschaeftsbank))
            val angebot = AnleihenAuswertung.bankangebote(vorschauZustand, ich).single()
            assertEquals(filiale, angebot.standort)
            assertEquals(1, angebot.frei)
            assertEquals(2, angebot.maxLaufzeit)
            assertTrue(AnleihenAuswertung.bankangebote(vorschauZustand, ost).isEmpty())
            rundenwechsel(konfliktAmPass = true)
            val krieg = zustand.konflikte.single().id
            plane(SpielAktion.WaffenstillstandAnbieten(ich, krieg, ost))
            assertTrue(planungsAktionAnwenden(SpielAktion.ZugBeenden).isFailure)
            plane(SpielAktion.WaffenstillstandAnnehmen(ost, krieg, ich))
            plane(SpielAktion.ZugBeenden)
            assertTrue(zustand.konflikte.isEmpty())
            assertEquals(setOf(ich, ost), zustand.friedensvertraege.single().unentschiedeneTeilnehmer)
        }
        assertEquals(5, original.zustand.rundenzähler)
        assertTrue(original.zustand.friedensvertraege.isEmpty())
        assertTrue(AnleihenAuswertung.bankangebote(original.zustand, ich).isEmpty())
    }
}
