package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.anwendung.SpielSitzung
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SeefahrtTest {
    private val ich = Kuestenprobe.bruno
    private val ost = KartenOrt.Ecke(Kuestenprobe.ost)
    private val feld = KartenOrt.Feld(Kuestenprobe.wasserOel)

    @Test fun schiffInselUndAbholungImGleichenBauplan() = runBlocking {
        val stand = Kuestenprobe.mitWasseroel(schiff = false)
        val bau = Bauzustand().apply { oeffnen() }
        fun probe() = projiziereBauauftraege(stand, bau.auftraege).getOrThrow()
        fun waehle(ort: KartenOrt, typ: SpielKartenWerkzeug) {
            bau.tippen(ort)
            val option = bauauswahl(probe(), ort, bau.von).optionen.single { it.werkzeug == typ }
            bau.waehlen(option, ort, bau.entwurf)
        }
        assertEquals(listOf(feld.position), seeauswahl(stand).bauplaetze)
        assertTrue(seeauswahl(stand).frei.isEmpty())
        waehle(ost, SpielKartenWerkzeug.FRACHTER_BAUEN)
        assertEquals(ost.position, seeauswahl(probe()).frei.single().heimathafen)
        waehle(feld, SpielKartenWerkzeug.BOHRTURM)
        assertTrue(seeauswahl(probe()).bauplaetze.isEmpty())
        assertEquals(feld.position, seeauswahl(probe()).inseln.single().feld)
        val vonInsel = bauauswahl(probe(), feld).optionen.single()
        waehle(ost, SpielKartenWerkzeug.FRACHTSCHIFF)
        assertEquals(ost, bau.von)
        waehle(feld, SpielKartenWerkzeug.FRACHTSCHIFF)
        assertNull(bau.von)
        assertEquals(vonInsel.auftrag, bau.auftraege.last())
        val plan = bereiteBauplanVor(BauplanQuelle(stand, bau.auftraege))
        assertEquals(mapOf(Rohstoff.BRETTER to 3, Rohstoff.ZIEGEL to 2, Rohstoff.STAHL to 2), plan.kosten)
        val fertig = plan.lager.getOrThrow()
        val auftrag = fertig.oelauftraege.single()
        assertEquals(ost.position, auftrag.hafen)
        assertEquals(fertig.flotte.single().id, auftrag.schiff)
        assertTrue(seeauswahl(fertig).frei.isEmpty())
        assertFalse(bauauswahl(fertig, ost).optionen.any { it.auftrag == null })

        val sitzung = SpielSitzung(stand)
        val aktionen = bau.auftraege.map { a ->
            listOf(when (val e = a.ereignis) {
                is SpielEreignis.OffshoreAusgefuehrt -> e.aktion
                is SpielEreignis.FrachtschiffGebaut -> SpielAktion.FrachtschiffBauen(ich, e.hafen)
                else -> error("Unerwartetes Ereignis $e")
            })
        }
        sitzung.bauplanAnwenden(aktionen).getOrThrow()
        assertEquals(auftrag, sitzung.vorschauZustand.oelauftraege.single())
        assertTrue(sitzung.zustand.oelauftraege.isEmpty())
        sitzung.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        val weiter = sitzung.zustand.copy(aktiverSpieler = ich, zugStatus = ZugStatus(37, ich, ZugPhase.Zug))
        val geliefert = SpielRegelwerk.wendeAn(weiter, SpielEreignis.ProzugBegonnen(37)).getOrThrow()
        assertEquals(auftrag, geliefert.zugStatus!!.prozug.oelabholungen.single().auftrag)
        assertEquals(1, geliefert.spieler.first { it.id == ich }.rohstoffe[Rohstoff.ROHOEL])
        assertTrue(bauauswahl(geliefert, feld).hinweis.orEmpty().contains("bis Zugende"))
        bau.zurueck()
        assertEquals(1, seeauswahl(probe()).frei.size)
    }

    @Test fun auftragGiltFuerDieGruppeUndLaesstSichAnDerNachbarinselLoesen() {
        val grund = Kuestenprobe.mitWasseroel()
        val nachbar = feld.position.copy(haelfte = DreieckHaelfte.OBEN)
        val karte = requireNotNull(grund.karte)
        val stand = grund.copy(karte = karte.copy(vorkommen = karte.vorkommen +
            RohstoffVorkommen(nachbar, VorkommensArt.WASSEROEL)),
            bohrinseln = listOf(Bohrinsel(feld.position, ich), Bohrinsel(nachbar, ich)))
        val setzen = requireNotNull(bauauswahl(stand, feld, ost).optionen.single().auftrag)
        val aktiv = projiziereBauauftraege(stand, listOf(setzen)).getOrThrow()
        val ziel = KartenOrt.Feld(nachbar)
        val auftrag = aktiv.oelauftraege.single()
        assertEquals(mapOf(feld.position to auftrag, nachbar to auftrag), seeauswahl(aktiv).auftragJeFeld)
        assertTrue(bauauswahl(aktiv, ziel, ost).optionen.isEmpty())
        val loesen = requireNotNull(bauauswahl(aktiv, ziel).optionen.single().auftrag)
        assertEquals("Ölauftrag aufheben", loesen.titel)
        val frei = projiziereBauauftraege(aktiv, listOf(loesen)).getOrThrow()
        assertTrue(frei.oelauftraege.isEmpty())
        assertTrue(seeauswahl(frei).auftragJeFeld.isEmpty())
        assertEquals(grund.flotte, seeauswahl(frei).frei)
    }

    @Test fun zweiterFrachterBrauchtEinenFreienLiegeplatz() {
        val grund = Kuestenprobe.mitWasseroel().copy(bohrinseln = listOf(Bohrinsel(feld.position, ich)))
        val setzen = requireNotNull(bauauswahl(grund, feld, ost).optionen.single().auftrag)
        val schiff = Frachter("frachter-2", ich, ost.position)
        val stand = projiziereBauauftraege(grund, listOf(setzen)).getOrThrow()
            .copy(flotte = grund.flotte + schiff, naechsteSeewegNummer = 3)
        assertEquals(listOf(schiff), seeauswahl(stand).frei)
        val klein = bauauswahl(stand, ost)
        assertTrue(klein.info.orEmpty().contains("Liegeplatz belegt"))
        assertFalse(klein.optionen.any { it.auftrag == null })

        val karte = requireNotNull(stand.karte)
        val ecken = karte.belegung.ecken.map {
            if (it.position == ost.position) it.copy(typ = EckGebaeudeTyp.GROSSHAFEN) else it
        }
        val gross = stand.copy(karte = karte.copy(belegung = karte.belegung.copy(ecken = ecken)))
        assertEquals("Frachter einsetzen", bauauswahl(gross, ost).optionen.single { it.auftrag == null }.titel)
    }

    @Test fun fehlendesWasseroelUndFremdeInselnSindKeineBauplaetze() {
        val stand = Kuestenprobe.mitWasseroel()
        assertFalse(seeauswahl(Kuestenprobe.start()).hatWasseroel)
        assertTrue(bauauswahl(stand, feld, ost).hinweis.orEmpty().contains("zuerst"))
        val fremd = stand.copy(bohrinseln = listOf(Bohrinsel(feld.position, Kuestenprobe.clara)))
        assertTrue(seeauswahl(fremd).bauplaetze.isEmpty())
        assertTrue(seeauswahl(fremd).inseln.isEmpty())
        assertTrue(bauauswahl(fremd, feld, ost).optionen.isEmpty())
        assertTrue(bauauswahl(fremd, feld).optionen.isEmpty())
    }
}
