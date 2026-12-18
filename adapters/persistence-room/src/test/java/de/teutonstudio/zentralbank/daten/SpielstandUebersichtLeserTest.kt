package de.teutonstudio.zentralbank.daten

import de.teutonstudio.zentralbank.anwendung.GespeichertesSpiel
import de.teutonstudio.zentralbank.anwendung.SpielstandUebersicht
import de.teutonstudio.zentralbank.daten.raumdatenbank.entitaet.SpielstandEntitaet
import de.teutonstudio.zentralbank.daten.zuordnung.zuEntitaet
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SpielstandUebersichtLeserTest {
    private fun spiel(id: Long) = GespeichertesSpiel(id, SpielZustand(
        spieler = List(7) { Spieler(SpielerId("p$it"), "Spieler $it") }, rundenzähler = 123),
        ereignisse = List(50) { SpielEreignis.WarenkorbGeaendert(mapOf(Rohstoff.BRETTER to it % 9 + 1)) })

    @Test
    fun jederSpielstandWirdVorDemNaechstenLesenAusgewertet() = runBlocking {
        val reihenfolge = mutableListOf<String>()
        val leser = SpielstandUebersichtLeser(laden = { id ->
            reihenfolge += "lesen $id"
            spiel(id).zuEntitaet()
        }, auswerten = {
            reihenfolge += "auswerten ${it.spielId}"
            it.zuSichereUebersicht()
        })
        assertEquals(listOf(1L, 2L, 3L), leser.lesen(listOf(1, 2, 3)).map { it.id })
        assertEquals(listOf("lesen 1", "auswerten 1", "lesen 2", "auswerten 2", "lesen 3", "auswerten 3"), reihenfolge)
    }

    @Test
    fun zehntausendArchiveRekonstruierenBeiEinerAenderungNurDenBetroffenenStand() = runBlocking {
        val vorlage = spiel(1).zuEntitaet()
        val daten = (1L..10000L).associateWith { vorlage.copy(spielId = it) }.toMutableMap()
        var auswertungen = 0
        var leseZugriffe = 0
        val leser = SpielstandUebersichtLeser({ leseZugriffe++; daten[it] }, {
            auswertungen++
            it.zuSichereUebersicht()
        })
        val ids = daten.keys.toList()
        val start = System.nanoTime()
        val vorher = leser.lesen(ids)
        val kalt = (System.nanoTime() - start) / 1e6
        assertEquals(10000, auswertungen)
        assertEquals(7, vorher.last().spielerNamen.size)
        daten[10000] = spiel(10000).copy(startzustand = spiel(10000).startzustand.copy(rundenzähler = 124)).zuEntitaet()
        val erneut = System.nanoTime()
        val nachher = leser.lesen(ids)
        val warm = (System.nanoTime() - erneut) / 1e6
        assertEquals(20000, leseZugriffe) // Frische DB-Inhalte bleiben für die Änderungserkennung erforderlich.
        assertEquals(10001, auswertungen)
        assertEquals(10000, nachher.size)
        assertSame(vorher.first(), nachher.first())
        assertEquals(123, vorher.last().runde)
        assertEquals(124, nachher.last().runde)
        val referenzStart = System.nanoTime()
        val referenz = ids.mapNotNull { daten[it] }.map { it.zuSichereUebersicht() }.sortedBy { it.id }
        val referenzZeit = (System.nanoTime() - referenzStart) / 1e6
        assertEquals(referenz, nachher)
        println("ROOM_UEBERSICHT_LASTTEST archive=10000 ereignisse_pro_archiv=50 kalt_ms=$kalt aenderung_ms=$warm direkte_rekonstruktion_ms=$referenzZeit auswertungen=$auswertungen")
    }

    @Test
    fun fehlerhafteArchiveWerdenNachKorrekturErneutPruefbarUndGeloeschteNichtFestgehalten() = runBlocking {
        val daten = mutableMapOf(1L to spiel(1).zuEntitaet().copy(ereignisseJson = "kein JSON"),
            2L to spiel(2).zuEntitaet())
        var auswertungen = 0
        val leser = SpielstandUebersichtLeser({ daten[it] }, { auswertungen++; it.zuSichereUebersicht() })
        assertFalse(leser.lesen(listOf(1, 2)).first().istLadbar)
        assertFalse(leser.lesen(listOf(1, 2)).first().istLadbar)
        assertEquals(2, auswertungen)
        daten[1] = spiel(1).zuEntitaet()
        assertTrue(leser.lesen(listOf(1, 2)).first().istLadbar)
        assertEquals(3, auswertungen)
        daten.remove(1)
        assertEquals(listOf(2L), leser.lesen(listOf(1, 2)).map { it.id })
        daten[1] = spiel(1).zuEntitaet()
        assertTrue(leser.lesen(listOf(1, 2)).first().istLadbar)
        assertEquals(4, auswertungen)
        assertTrue(leser.lesen(emptyList()).isEmpty())
        assertEquals(2, leser.lesen(listOf(1, 2)).size)
        assertEquals(6, auswertungen)
    }

    @Test
    fun alleGespeichertenFelderUndFormatwechselInvalidierenDieUebersicht() = runBlocking {
        val original = spiel(1).zuEntitaet()
        var aktuell = original
        var auswertungen = 0
        val leser = SpielstandUebersichtLeser({ if (it == 1L) aktuell else original.copy(spielId = 2) },
            { auswertungen++; it.zuSichereUebersicht() })
        leser.lesen(listOf(1, 2))
        val aenderungen = listOf(original.copy(formatVersion = 1), original.copy(startzustandJson = "ungueltig"),
            original.copy(ereignisseJson = "ungueltig"), original.copy(arbeitsbereicheJson = "ungueltig"),
            original.copy(planungJson = "ungueltig"))
        aenderungen.forEach { neu ->
            aktuell = neu
            assertEquals(neu.zuSichereUebersicht(), leser.lesen(listOf(1, 2)).first())
            aktuell = original
            assertTrue(leser.lesen(listOf(1, 2)).first().istLadbar)
        }
        assertEquals(12, auswertungen)
    }

    @Test
    fun feldgrenzenUndUnicodeErzeugenKeineGleicheCacheIdentitaetBeiVerschiedenenInhalten() = runBlocking {
        var daten = SpielstandEntitaet(1, 4, "ab", "c", "😀", "")
        var auswertungen = 0
        val stabil = daten.copy(spielId = 2)
        val leser = SpielstandUebersichtLeser({ if (it == 1L) daten else stabil }, {
            auswertungen++
            SpielstandUebersicht(it.spielId, listOf(it.startzustandJson, it.ereignisseJson, it.arbeitsbereicheJson), 1)
        })
        val vorher = leser.lesen(listOf(1, 2)).first()
        daten = daten.copy(startzustandJson = "a", ereignisseJson = "bc")
        val grenze = leser.lesen(listOf(1, 2)).first()
        assertNotEquals(vorher.spielerNamen, grenze.spielerNamen)
        daten = daten.copy(arbeitsbereicheJson = "😁")
        assertEquals("😁", leser.lesen(listOf(1, 2)).first().spielerNamen.last())
        assertEquals(4, auswertungen)
    }

    @Test
    fun einEinzelnesGrossesArchivBrauchtKeineZusaetzlicheInhaltspruefsumme() = runBlocking {
        val daten = spiel(1).copy(ereignisse = List(50000) {
            SpielEreignis.WarenkorbGeaendert(mapOf(Rohstoff.BRETTER to it % 9 + 1))
        }).zuEntitaet()
        var auswertungen = 0
        val leser = SpielstandUebersichtLeser({ daten }, { auswertungen++; it.zuSichereUebersicht() })
        assertEquals(leser.lesen(listOf(1)), leser.lesen(listOf(1)))
        assertEquals(2, auswertungen)
    }

}
