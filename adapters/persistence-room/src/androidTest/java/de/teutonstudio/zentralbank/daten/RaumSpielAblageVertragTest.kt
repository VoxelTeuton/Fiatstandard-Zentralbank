package de.teutonstudio.zentralbank.daten

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.teutonstudio.zentralbank.anwendung.GespeichertesSpiel
import de.teutonstudio.zentralbank.daten.zuordnung.zuEntitaet
import de.teutonstudio.zentralbank.anwendung.SpielAblage
import de.teutonstudio.zentralbank.datenbank.AppDatabase
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.DreieckHaelfte
import de.teutonstudio.zentralbank.fachlogik.modell.FeldAnlage
import de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spieler
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.async
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RaumSpielAblageVertragTest {
    private lateinit var datenbank: AppDatabase
    private lateinit var ablage: SpielAblage

    @Before
    fun oeffnen() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        datenbank = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        ablage = RaumSpielAblage(datenbank)
    }

    @After
    fun schliessen() = datenbank.close()

    @Test
    fun speichernLadenBeobachtenUndLoeschenFolgenDemApplicationPort() = runBlocking {
        val gespeichert = GespeichertesSpiel(
            id = 5,
            startzustand = SpielZustand(
                spieler = listOf(Spieler(SpielerId("Anna"), "Anna")),
            ),
            ereignisse = listOf(SpielEreignis.ProzugBegonnen(1L)),
        )

        ablage.spielSpeichern(gespeichert)
        assertEquals(gespeichert, ablage.spielLaden(5))
        assertEquals(listOf(5L), ablage.spielstaendeBeobachten().first().map { it.id })

        ablage.spielLoeschen(5)
        assertNull(ablage.spielLaden(5))
    }

    @Test
    fun nichtRekonstruierbarerSpielstandBleibtSichtbarStattFlowAbzubrechen() = runBlocking {
        val anna = SpielerId("Anna")
        val gespeichert = GespeichertesSpiel(
            id = 6,
            startzustand = SpielZustand(
                spieler = listOf(Spieler(anna, "Anna")),
            ),
            // Absichtlich historisch inkonsistenter Verlauf: Eine Feldanlage ohne Spielkarte.
            // Genau diese Klasse von Replay-Fehlern darf die Spielstandliste nicht mehr beenden.
            ereignisse = listOf(
                SpielEreignis.NeutraleAnlageErrichtet(
                    errichter = anna,
                    feld = KartenFeld(1, -7, DreieckHaelfte.OBEN),
                    anlage = FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF),
                ),
            ),
        )

        ablage.spielSpeichern(gespeichert)

        val uebersicht = ablage.spielstaendeBeobachten().first().single { it.id == 6L }

        assertEquals(listOf("Anna"), uebersicht.spielerNamen)
        assertTrue(!uebersicht.istLadbar)
        assertNotNull(uebersicht.ladeFehler)

        // Auch ein defekter Eintrag bleibt administrierbar und kann entfernt werden.
        ablage.spielLoeschen(6)
        assertNull(ablage.spielLaden(6))
    }

    @Test
    fun grosseSpaltenUndUnicodeBleibenJenseitsEinesCursorWindowsVollstaendig() = runBlocking {
        val text = "ab😀ä漢".repeat(300000)
        val mittel = "🙂Zeile\n漢".repeat(80000)
        val entitaet = de.teutonstudio.zentralbank.daten.raumdatenbank.entitaet.SpielstandEntitaet(
            99, 4, text, mittel, "Ende" + mittel, mittel + "Ende")
        assertTrue(text.toByteArray(Charsets.UTF_8).size > 2 * 1024 * 1024)
        val dao = datenbank.spielstandDao()
        dao.spielstandSpeichern(entitaet)
        assertEquals(listOf(99L), dao.spielstandIdsBeobachten().first())
        assertEquals(entitaet, dao.spielstandLaden(99))
        dao.spielstandLoeschen(99)
        assertNull(dao.spielstandLaden(99))
    }


    @Test
    fun aenderungEinesVorhandenenSpielstandsAktualisiertDieLaufendeUebersicht() = runBlocking {
        withTimeout(10000) {
            val gespeichert = GespeichertesSpiel(8, SpielZustand(
                spieler = listOf(Spieler(SpielerId("Anna"), "Anna")), rundenzähler = 1))
            ablage.spielSpeichern(gespeichert)
            val ersteEmission = CompletableDeferred<Unit>()
            val naechste = async {
                ablage.spielstaendeBeobachten().onEach { liste ->
                    if (liste.single().runde == 1) ersteEmission.complete(Unit)
                }.first { liste -> liste.single().runde == 2 }
            }
            ersteEmission.await()
            ablage.spielSpeichern(gespeichert.copy(startzustand = gespeichert.startzustand.copy(rundenzähler = 2)))
            assertEquals(listOf(8L), naechste.await().map { it.id })
            assertEquals(2, ablage.spielstaendeBeobachten().first().single().runde)
        }
    }


    @Test
    fun externerSchreiberAendertNurDieBetroffeneGecachteUebersicht() = runBlocking {
        withTimeout(10000) {
            val erster = GespeichertesSpiel(1, SpielZustand(
                spieler = listOf(Spieler(SpielerId("Anna"), "Anna")), rundenzähler = 10))
            val zweiter = erster.copy(id = 2, startzustand = erster.startzustand.copy(rundenzähler = 20))
            ablage.spielSpeichern(erster)
            ablage.spielSpeichern(zweiter)
            val ersteEmission = CompletableDeferred<List<de.teutonstudio.zentralbank.anwendung.SpielstandUebersicht>>()
            val beobachtet = async {
                ablage.spielstaendeBeobachten().onEach { liste ->
                    if (liste.first().runde == 10) ersteEmission.complete(liste)
                }.first { liste -> liste.first().runde == 11 }
            }
            val vorher = ersteEmission.await()
            // Gleiche ID-Menge und gleiche JSON-Zeichenlänge, Änderung außerhalb der Ablageinstanz.
            datenbank.spielstandDao().spielstandSpeichern(
                erster.copy(startzustand = erster.startzustand.copy(rundenzähler = 11)).zuEntitaet())
            val nachher = beobachtet.await()
            assertEquals(listOf(1L, 2L), nachher.map { it.id })
            assertEquals(11, nachher.first().runde)
            assertSame(vorher.last(), nachher.last())
        }
    }

}
