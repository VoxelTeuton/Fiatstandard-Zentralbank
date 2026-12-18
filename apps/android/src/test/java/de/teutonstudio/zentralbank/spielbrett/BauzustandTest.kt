package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.planung.baukosten
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class BauzustandTest {
    private val anna = SpielerId("anna")
    private val start = KartenEcke(0, 0)
    private val mitte = KartenEcke(-2, 0)
    private val erste = KartenOrt.Kante(KartenKante.zwischen(start, mitte))
    private val zweite = KartenOrt.Kante(KartenKante.zwischen(mitte, KartenEcke(-4, 0)))

    @Test fun warnungBeimHafenbauUndAusbauNurAmBinnenmeer() {
        val grundlage = requireNotNull(spiel().karte)
        val see = angrenzendeFelder(start)
        val karte = grundlage.copy(gelaendefelder = grundlage.gelaendefelder.filterNot { it.position in see },
            belegung = KartenBelegung(ecken = listOf(EckBelegung(mitte, EckGebaeudeTyp.HAFEN, anna))))
        val bau = SpielEreignis.EckGebaeudeGebaut(anna, mitte, EckGebaeudeTyp.HAFEN)
        val ausbau = SpielEreignis.EckGebaeudeAufgewertet(anna, mitte, EckGebaeudeTyp.GROSSHAFEN)
        assertTrue(bau.istBinnenhafenbau(karte))
        assertTrue(ausbau.istBinnenhafenbau(karte))
        assertFalse(bau.copy(typ = EckGebaeudeTyp.BAHNHOF).istBinnenhafenbau(karte))
        assertTrue(karte.zu3DModell().eckObjekte.single().typ.infos.any { it.wert == BINNENHAFEN_WARNUNG })
        val offen = karte.copy(gelaendefelder = karte.gelaendefelder.filterNot {
            it.position.zeile == 0 && it.position.spalte >= 0
        })
        assertFalse(bau.istBinnenhafenbau(offen))
        assertFalse(ausbau.istBinnenhafenbau(offen))
        assertFalse(offen.zu3DModell().eckObjekte.single().typ.infos.any { it.wert == BINNENHAFEN_WARNUNG })
    }

    private fun spiel(): SpielZustand {
        val hex = KartenHexagon(radius = 5)
        return SpielZustand(
            spieler = listOf(Spieler(anna, "Anna", rohstoffe = emptyMap()), Spieler(SpielerId("bert"), "Bert")),
            rundenzähler = 1, aktiverSpieler = anna,
            zugStatus = ZugStatus(1, anna, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)),
            karte = Spielkarte(id = "entwurf", name = "Test", hexagon = hex,
                gelaendefelder = hex.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) },
                belegung = KartenBelegung(ecken = listOf(EckBelegung(start, EckGebaeudeTyp.HAUPTBAHNHOF, anna)))),
        )
    }

    @Test fun oelwasserPlantDirektEineBohrinselUndZeigtSieImEntwurf() = runBlocking {
        val s = spiel().neuesRegelprofil()
        val karte = requireNotNull(s.karte)
        val feld = karte.hexagon.felder().first()
        val ort = KartenOrt.Feld(feld)
        val stand = s.copy(zonenwirtschaftAktiv = true, karte = karte.copy(
            gelaendefelder = karte.gelaendefelder.filterNot { it.position == feld },
            vorkommen = listOf(RohstoffVorkommen(feld, VorkommensArt.WASSEROEL))))
        val option = bauauswahl(stand, ort).optionen.single()
        assertEquals("Bohrinsel", option.titel)
        val bau = Bauzustand().apply { oeffnen(); tippen(ort) }
        val basis = bau.entwurf
        bau.waehlen(option, ort, basis)
        assertNull(bau.ort)
        bau.tippen(ort)
        bau.waehlen(option, ort, basis)
        val ereignis = bau.auftraege.single().ereignis as SpielEreignis.OffshoreAusgefuehrt
        assertEquals(SpielAktion.Offshore.BohrinselBauen(anna, feld), ereignis.aktion)
        val plan = bereiteBauplanVor(BauplanQuelle(stand, bau.auftraege))
        assertEquals(BauteilTyp.BOHRTURM.kosten, plan.kosten)
        assertEquals(plan.kosten, ereignis.aktion.baukosten())
        val probe = plan.projektion.getOrThrow()
        assertEquals(feld, probe.bohrinseln.single().feld)
        assertTrue(bauauswahl(probe, ort).hinweis.orEmpty().contains("bereits bebaut"))
        assertTrue(stand.karte!!.zu3DModell().mitOffshore(null, probe.bohrinseln).feldObjekte.any {
            it.position == feld.zu3DPosition() && it.typ.modellAsset == SpielbrettModellAsset.BOHRINSEL
        })
        bau.zurueck()
        assertTrue(bau.auftraege.isEmpty())
    }

    @Test fun einseitigeKuestenkanteErlaubtNormaleSchienen() {
        val stand = spiel()
        val karte = requireNotNull(stand.karte)
        val nachbarn = angrenzendeFelder(erste.position)
        for (wasser in listOf(nachbarn.take(1), nachbarn.takeLast(1))) {
            val probe = karte.copy(gelaendefelder = karte.gelaendefelder.filterNot { it.position in wasser })
            val auswahl = bauauswahl(stand.copy(karte = probe), erste)
            assertFalse(requireNotNull(auswahl.optionen.single().auftrag).bruecke)
        }
    }

    @Test fun streckenplanungFuehrtUeberEineBrueckeBisAnDasAndereUfer() = runBlocking {
        val stand = spiel()
        val karte = requireNotNull(stand.karte)
        val wasser = angrenzendeFelder(zweite.position)
        val probe = stand.copy(karte = karte.copy(gelaendefelder = karte.gelaendefelder.filterNot { it.position in wasser }))
        val zufahrt = schiene(probe, erste)
        val ufer = projiziereBauauftraege(probe, listOf(zufahrt)).getOrThrow()
        assertTrue(zweite.position in anschluesse(ufer, erste.position))
        val bruecke = schiene(ufer, zweite)
        assertEquals("Eisenbahnbrücke", bruecke.titel)
        assertEquals(zufahrt.kosten, bruecke.kosten)
        val weiter = projiziereBauauftraege(probe, listOf(zufahrt, bruecke)).getOrThrow()
        val anschluss = KartenKante.zwischen(KartenEcke(-4, 0), KartenEcke(-6, 0))
        assertTrue(anschluss in anschluesse(weiter, zweite.position))
        val modell = requireNotNull(weiter.karte).zu3DModell()
        assertEquals(bruecke.titel, modell.kantenObjekte.single { it.position == zweite.position }.typ.name)
        val brett = berechneSpielbrettGeometrie(modell.hexagon)
        val plan = brett.gleisplan(modell.kantenObjekte, modell.eckObjekte, modell.auflagen)
        assertNotNull(plan.strecken.getValue(zweite.position).brueckenmitte)
        assertNull(plan.strecken.getValue(erste.position).brueckenmitte)
    }

    @Test fun abrissVerguetetSechzigProzentGenauEinmal() {
        val stand = spiel().copy(marktpreise = mapOf(Rohstoff.BRETTER to Geld.mark(4), Rohstoff.STAHL to Geld.mark(11)))
        val bau = requireNotNull(bauauswahl(stand, erste).optionen.single().auftrag)
        val probe = projiziereBauauftraege(stand, listOf(bau)).getOrThrow()
        val abriss = requireNotNull(bauauswahl(probe, erste).optionen.single().auftrag)
        assertEquals(Geld.mark(9), abriss.erloes)
        val nach = projiziereBauauftraege(probe, listOf(abriss)).getOrThrow()
        assertTrue(requireNotNull(nach.karte).belegung.kanten.isEmpty())
        assertEquals(Geld.mark(9), nach.spieler.first().geldkonto)
        assertEquals(Geld.mark(-9), nach.auslandskonto)
        assertTrue(projiziereBauauftraege(nach, listOf(abriss)).isFailure)
    }

    @Test fun schieneOhneVorratErlaubtNurRegelkonformeAnschluesse() = runBlocking {
        val stand = spiel()
        val option = bauauswahl(stand, erste).optionen.single()
        assertEquals(SpielKartenWerkzeug.SCHIENE, option.werkzeug)
        assertTrue(bauauswahl(stand, zweite).optionen.isEmpty())
        val auftrag = requireNotNull(option.auftrag)
        val plan = bereiteBauplanVor(BauplanQuelle(stand, listOf(auftrag)))
        val probe = plan.projektion.getOrThrow()
        assertEquals(auftrag.kosten, plan.fehlende)
        assertTrue(plan.lager.isFailure)
        assertEquals(SpielKartenWerkzeug.KANTE_ENTFERNEN, bauauswahl(probe, erste).optionen.single().werkzeug)
        assertTrue(zweite.position in anschluesse(probe, erste.position))
        assertFalse(erste.position in anschluesse(probe, erste.position))
        val anschluss = requireNotNull(bauauswahl(probe, zweite).optionen.single().auftrag)
        assertTrue(projiziereBauauftraege(stand, listOf(auftrag, anschluss)).isSuccess)
        assertTrue(projiziereBauauftraege(stand, listOf(anschluss)).isFailure)
        assertEquals(1, bauauswahl(stand, erste).optionen.size)
    }

    private fun schiene(stand: SpielZustand, ort: KartenOrt.Kante) =
        requireNotNull(bauauswahl(stand, ort).optionen.single().auftrag)

    @Test fun streckeZaehltAlsEinVorhabenUndLaesstSichMitAllenSchienenEntfernen() = runBlocking {
        val stand = spiel()
        val bau = Bauzustand()
        bau.oeffnen()
        val a = schiene(stand, erste)
        val b = schiene(projiziereBauauftraege(stand, listOf(a)).getOrThrow(), zweite)
        bau.hinzufuegen(a)
        bau.hinzufuegen(b)
        bau.minimieren()
        bau.oeffnen()
        val strecke = bau.entwurf.vorhaben.single()
        assertEquals(listOf(a, b), strecke.auftraege)
        assertEquals("(0, 0) – (-4, 0)", strecke.streckenLage())
        assertEquals(a.kosten.mapValues { it.value * 2 }, strecke.kosten)
        val plan = bereiteBauplanVor(BauplanQuelle(stand, bau.auftraege))
        assertEquals(strecke.kosten, plan.kosten)
        assertEquals(strecke.kosten, plan.fehlende)
        assertEquals(2, plan.projektion.getOrThrow().karte!!.belegung.kanten.size)

        val feld = KartenOrt.Feld(angrenzendeFelder(start).first())
        val hof = requireNotNull(bauauswahl(stand, feld, vorauswahl = BauteilTyp.VIEHHOF).optionen.single().auftrag)
        bau.hinzufuegen(hof)
        val rest = bau.entwurf.ohne(0)
        assertTrue(projiziereBauauftraege(stand, rest.auftraege).isSuccess)
        bau.entferne(rest)
        assertEquals(listOf(hof), bau.auftraege)
        assertEquals(hof.kosten, bereiteBauplanVor(BauplanQuelle(stand, bau.auftraege)).kosten)
        assertTrue(bau.details)
        assertFalse(bau.strecke)
    }

    @Test fun rueckgaengigVerkuerztNurDieAktiveStreckeUndBeachtetStreckenenden() {
        val stand = spiel()
        val bau = Bauzustand()
        bau.oeffnen()
        val a = schiene(stand, erste)
        val b = schiene(projiziereBauauftraege(stand, listOf(a)).getOrThrow(), zweite)
        bau.hinzufuegen(a)
        bau.hinzufuegen(b)
        bau.zurueck()
        assertEquals(erste.position, bau.letzteKante)
        assertEquals(a.kosten, bau.entwurf.vorhaben.single().kosten)
        bau.auswahlBeenden()
        bau.hinzufuegen(b)
        assertEquals(2, bau.entwurf.vorhaben.size)
        assertTrue(projiziereBauauftraege(stand, bau.entwurf.ohne(0).auftraege).isFailure)
        assertEquals(listOf(a), bau.entwurf.ohne(1).auftraege)
        bau.zurueck()
        assertEquals(listOf(a), bau.auftraege)
        assertFalse(bau.strecke)
        assertNull(bau.letzteKante)
    }

    @Test fun ringZeigtEinzelneGebaeudeDirektNebenGruppenMitMehrerenGebaeuden() {
        val stand = spiel()
        val feld = KartenOrt.Feld(angrenzendeFelder(start).first())
        val karte = stand.karte!!.copy(vorkommen = listOf(RohstoffVorkommen(feld.position, VorkommensArt.ROHOEL)))
        val optionen = bauauswahl(stand.copy(karte = karte), feld).optionen
        assertTrue(optionen.size > 6)
        val ring = bauringEintraege(optionen)
        val bohrturm = ring.single { it.option.werkzeug == SpielKartenWerkzeug.BOHRTURM }
        assertNull(bohrturm.gruppe)
        assertEquals("Bohrturm", bohrturm.titel)
        assertEquals("Viehhof", ring.single { it.option.werkzeug == SpielKartenWerkzeug.VIEHHOF }.titel)
        val gruppe = ring.single { it.gruppe == "Verarbeitung" }
        val untermenue = bauringEintraege(optionen, gruppe.gruppe)
        assertTrue(untermenue.all { it.gruppe == null })
        assertEquals(optionen.filter { it.gruppe() == "Verarbeitung" }, untermenue.map { it.option })
        assertEquals(optionen.take(6), bauringEintraege(optionen.take(6)).map { it.option })
    }

    @Test fun landwirtschaftBietetDieKompletteBrotketteAufDerEbeneAn() {
        val stand = spiel().neuesRegelprofil()
        val feld = KartenOrt.Feld(angrenzendeFelder(start).first())
        val optionen = bauauswahl(stand, feld).optionen
        val gruppe = bauringEintraege(optionen).single { it.gruppe == "Landwirtschaft" }
        val auswahl = bauringEintraege(optionen, gruppe.gruppe)
        assertTrue(auswahl.size <= 6)
        for ((typ, titel) in mapOf(BauteilTyp.ACKERBAU to "Ackerbau", BauteilTyp.WINDMUEHLE to "Windmühle",
                BauteilTyp.BAECKER to "Bäcker")) {
            val option = auswahl.single { it.titel == titel }.option
            assertEquals(typ, option.werkzeug.startBauteil)
            assertEquals(option, bauauswahl(stand, feld, vorauswahl = typ).optionen.single())
        }
    }

    @Test fun feldAuswahlUndKatalogVerwendenDenselbenEntwurf() {
        val stand = spiel()
        val feld = KartenOrt.Feld(angrenzendeFelder(start).first())
        val alle = bauauswahl(stand, feld).optionen
        assertTrue(alle.size > 1)
        assertTrue(alle.groupBy { it.gruppe() }.values.all { it.size <= 6 })
        val vorwahl = bauauswahl(stand, feld, vorauswahl = BauteilTyp.VIEHHOF).optionen.single()
        assertTrue(vorwahl in alle)
        assertTrue(bauauswahl(stand, erste, vorauswahl = BauteilTyp.VIEHHOF).optionen.isEmpty())
        val bau = Bauzustand()
        bau.oeffnen(BauteilTyp.VIEHHOF)
        bau.tippen(feld)
        assertTrue(bau.auftraege.isEmpty())
        bau.hinzufuegen(requireNotNull(vorwahl.auftrag))
        bau.minimieren()
        assertFalse(bau.offen)
        assertNull(bau.vorauswahl)
        bau.oeffnen()
        bau.hinzufuegen(requireNotNull(bauauswahl(stand, erste).optionen.single().auftrag))
        assertEquals(erste.position, bau.letzteKante)
        bau.zurueck()
        assertFalse(bau.strecke)
        assertEquals(feld, bau.auftraege.single().ziel)
        bau.verwerfen()
        assertTrue(bau.auftraege.isEmpty())
    }
}
