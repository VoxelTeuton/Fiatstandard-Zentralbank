package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.spielui.kartenAuswahlSchluessel
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class HafenbauTest {
    private val bruno = Kuestenprobe.bruno
    private val ost = KartenOrt.Ecke(Kuestenprobe.ost)
    private val west = KartenOrt.Ecke(Kuestenprobe.west)

    @Test fun frachterUndHafenImSelbenPlanOhneSchiene() = runBlocking {
        val grund = Kuestenprobe.start(stahl = 4, schiff = false)
        val karte = requireNotNull(grund.karte)
        val stand = grund.copy(karte = karte.copy(belegung = karte.belegung.copy(kanten = emptyList())))
        val bau = Bauzustand().apply { oeffnen(BauteilTyp.FRACHTSCHIFF) }
        bau.tippen(ost)
        val schiff = bauauswahl(stand, ost, vorauswahl = bau.vorauswahl).optionen.single()
        bau.waehlen(schiff, ost, bau.entwurf)
        val mitSchiff = bereiteBauplanVor(BauplanQuelle(stand, bau.auftraege)).projektion.getOrThrow()
        bau.tippen(ost)
        val fahrt = bauauswahl(mitSchiff, ost, vorauswahl = BauteilTyp.FRACHTSCHIFF).optionen
            .single { it.werkzeug == SpielKartenWerkzeug.FRACHTSCHIFF }
        bau.waehlen(fahrt, ost, bau.entwurf)
        assertEquals(ost, bau.von)
        bau.tippen(west)
        val hafen = bauauswahl(mitSchiff, west, bau.von).optionen.single()
        assertEquals("Hafen über See", hafen.titel)
        bau.waehlen(hafen, west, bau.entwurf)
        val plan = bereiteBauplanVor(BauplanQuelle(stand, bau.auftraege))
        assertEquals(mapOf(Rohstoff.BRETTER to 1, Rohstoff.ZIEGEL to 2, Rohstoff.STAHL to 4), plan.kosten)
        val fertig = plan.lager.getOrThrow()
        val belegung = requireNotNull(fertig.karte).belegung
        assertTrue(belegung.kanten.isEmpty())
        assertEquals(EckGebaeudeTyp.HAFEN, belegung.eckenNachPosition.getValue(west.position).typ)
        val route = belegung.seewege.single()
        assertEquals(fertig.flotte.single().id, route.id)
        assertEquals(FrachtRichtung.BEIDE, route.richtung)
        assertEquals(setOf(ost.position, west.position), setOf(route.hafenA, route.hafenB))
        assertNull(bau.von)
    }

    @Test fun direkteKuestenwahlMitFrachterOderHafenUndImWlan() {
        val s = Kuestenprobe.start(2)
        for (typ in listOf(null, BauteilTyp.FRACHTSCHIFF, BauteilTyp.HAFEN)) {
            val option = bauauswahl(s, west, vorauswahl = typ).optionen.single()
            val auftrag = requireNotNull(option.auftrag)
            assertEquals(BauteilTyp.HAFEN.kosten, auftrag.kosten)
            assertEquals(Kuestenprobe.bau.seeanschluss, (auftrag.ereignis as SpielEreignis.EckGebaeudeGebaut).seeanschluss)
        }
        assertEquals("bau:Hafen über See", Kuestenprobe.bau.kartenAuswahlSchluessel())
        assertTrue(bauauswahl(Kuestenprobe.start(2, false), west).hinweis.orEmpty().contains("Frachter"))
        assertTrue(bauauswahl(s, KartenOrt.Ecke(KartenEcke(-6, -4)), ost).optionen.isEmpty())
    }

    @Test fun starthafenBestimmtDenFrachterAuchBeiMehrerenSchiffen() {
        val s = Kuestenprobe.start(2)
        val karte = requireNotNull(s.karte)
        val anderer = KartenEcke(8, 0)
        val zuerst = Frachter("frachter-2", bruno, anderer)
        val stand = s.copy(flotte = listOf(zuerst) + s.flotte, naechsteSeewegNummer = 3,
            karte = karte.copy(belegung = karte.belegung.copy(ecken = karte.belegung.ecken +
                EckBelegung(anderer, EckGebaeudeTyp.HAFEN, bruno))))
        val auftrag = requireNotNull(bauauswahl(stand, west, ost).optionen.single().auftrag)
        assertEquals(Kuestenprobe.bau.seeanschluss, (auftrag.ereignis as SpielEreignis.EckGebaeudeGebaut).seeanschluss)
        val route = requireNotNull(bauauswahl(stand, KartenOrt.Ecke(anderer), ost).optionen.single().auftrag)
        assertEquals("frachter-1", (route.ereignis as SpielEreignis.SeewegEingerichtet).id)
        val ohne = stand.copy(flotte = listOf(zuerst))
        assertFalse(bauauswahl(ohne, ost).optionen.any { it.werkzeug == SpielKartenWerkzeug.FRACHTSCHIFF })
        assertTrue(bauauswahl(ohne, west, ost).optionen.isEmpty())
        val direkt = requireNotNull(bauauswahl(ohne, west).optionen.single().auftrag)
        assertEquals(Seeanschluss(anderer, zuerst.id), (direkt.ereignis as SpielEreignis.EckGebaeudeGebaut).seeanschluss)
    }
}
