package de.teutonstudio.zentralbank.datenbank

import kotlinx.coroutines.*
import de.teutonstudio.zentralbank.anwendung.GespeichertesSpiel
import de.teutonstudio.zentralbank.anwendung.SpielSitzung
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.Spieler as FachSpieler
import org.junit.Assert.*
import org.junit.Test

class SpielstandAblageReihenfolgeTest {
    @Test
    fun hundertWartendeVollsnapshotsSpeichernDenLetztenVerlaufOhneAndereSpieleZuVerlieren() = runBlocking {
        withTimeout(10000) {
            val folge = SpielstandAblageReihenfolge()
            val betreten = CompletableDeferred<Unit>()
            val freigabe = CompletableDeferred<Unit>()
            val geschrieben = mutableListOf<Pair<Long, Int>>()
            val dateien = mutableMapOf<Long, List<Int>>()
            folge.vormerken(1, 1)
            val erster = launch(Dispatchers.Default) {
                assertTrue(folge.ausfuehren(1, 1, zwischenstand = true) {
                    betreten.complete(Unit)
                    freigabe.await()
                    geschrieben += 1L to 1
                    dateien[1] = listOf(1)
                })
            }
            betreten.await()
            val jobs = (2..100).map { nummer ->
                val kompletterVerlauf = (1..nummer).toList()
                folge.vormerken(1, nummer.toLong())
                launch(Dispatchers.Default) {
                    folge.ausfuehren(1, nummer.toLong(), zwischenstand = true) {
                        geschrieben += 1L to nummer
                        dateien[1] = kompletterVerlauf
                    }
                }
            }
            folge.vormerken(2, 101)
            val anderesSpiel = launch(Dispatchers.Default) {
                assertTrue(folge.ausfuehren(2, 101, zwischenstand = true) {
                    geschrieben += 2L to 101
                    dateien[2] = listOf(101)
                })
            }
            freigabe.complete(Unit)
            erster.join(); jobs.joinAll(); anderesSpiel.join()
            assertEquals(listOf(1, 100), geschrieben.filter { it.first == 1L }.map { it.second })
            assertEquals((1..100).toList(), dateien[1])
            assertEquals(listOf(101), dateien[2])
            assertEquals(3, geschrieben.size)
        }
    }

    @Test
    fun beendenWartetAufEineEchteSicherungAuchWennEinNeuererAuftragNurVorgemerktIst() = runBlocking {
        withTimeout(10000) {
            val folge = SpielstandAblageReihenfolge()
            folge.vormerken(1, 2)
            folge.vormerken(1, 3)
            val betreten = CompletableDeferred<Unit>()
            val freigabe = CompletableDeferred<Unit>()
            var gespeichert = 0
            val beenden = async(Dispatchers.Default) {
                folge.ausfuehren(1, 2) {
                    betreten.complete(Unit)
                    freigabe.await()
                    gespeichert = 2
                }
            }
            betreten.await()
            assertFalse(beenden.isCompleted)
            assertEquals(0, gespeichert)
            freigabe.complete(Unit)
            assertTrue(beenden.await())
            assertEquals(2, gespeichert)
            assertTrue(folge.ausfuehren(1, 3, zwischenstand = true) { gespeichert = 3 })
            assertEquals(3, gespeichert)
        }
    }

    @Test
    fun spaeterEintreffendeAlteVorbereitungOderSpeicherungUeberschreibtKeineNeuereRevision() = runBlocking {
        val folge = SpielstandAblageReihenfolge()
        folge.vormerken(1, 100)
        folge.vormerken(1, 5)
        var gespeichert = 0
        assertFalse(folge.ausfuehren(1, 5, zwischenstand = true) { gespeichert = 5 })
        assertTrue(folge.ausfuehren(1, 100) { gespeichert = 100 })
        assertFalse(folge.ausfuehren(1, 99) { gespeichert = 99 })
        assertEquals(100, gespeichert)
    }

    @Test
    fun loeschenVerhindertDieWiederherstellungDurchVerspaeteteAlteAuftraege() = runBlocking {
        val folge = SpielstandAblageReihenfolge()
        var datei: String? = "vorher"
        folge.vormerken(1, 1)
        folge.vormerken(1, 2)
        assertFalse(folge.ausfuehren(1, 1, zwischenstand = true) { datei = "alt" })
        assertTrue(folge.ausfuehren(1, 2) { datei = null })
        assertFalse(folge.ausfuehren(1, 1) { datei = "wiederhergestellt" })
        assertNull(datei)
    }

    @Test
    fun fehlgeschlageneSchreibvorgaengeWerdenNichtAlsGesichertGewertetUndSperrenKeineWiederholung() = runBlocking {
        val folge = SpielstandAblageReihenfolge()
        folge.vormerken(1, 1)
        try {
            folge.ausfuehren(1, 1) { error("Speicherfehler") }
            fail("Der Speicherfehler muss beim Aufrufer ankommen")
        } catch (fehler: IllegalStateException) {
            assertEquals("Speicherfehler", fehler.message)
        }
        var gespeichert = false
        assertTrue(folge.ausfuehren(1, 1) { gespeichert = true })
        assertTrue(gespeichert)
    }

    @Test
    fun neuererAuftragSichertNachRueckgaengigAuchEinenKuerzerenVerlauf() = runBlocking {
        val sitzung = SpielSitzung(
            SpielZustand(spieler = List(3) { FachSpieler(SpielerId("p$it"), "Spieler $it") }), List(3) {
                SpielEreignis.WarenkorbGeaendert(mapOf(Rohstoff.BRETTER to it + 1))
            })
        val vorUndo = sitzung.sicherungsSnapshot(42, emptyMap()).spielstand
        sitzung.rueckgaengig()
        val nachUndo = sitzung.sicherungsSnapshot(42, emptyMap()).spielstand
        val folge = SpielstandAblageReihenfolge()
        folge.vormerken(42, 1)
        folge.vormerken(42, 2)
        var datei: GespeichertesSpiel? = null
        assertFalse(folge.ausfuehren(42, 1, zwischenstand = true) { datei = vorUndo })
        assertTrue(folge.ausfuehren(42, 2, zwischenstand = true) { datei = nachUndo })
        assertEquals(3, vorUndo.ereignisse.size)
        assertEquals(2, requireNotNull(datei).ereignisse.size)
        assertEquals(sitzung.zustand, requireNotNull(datei).aktuellerZustand())
    }

}
