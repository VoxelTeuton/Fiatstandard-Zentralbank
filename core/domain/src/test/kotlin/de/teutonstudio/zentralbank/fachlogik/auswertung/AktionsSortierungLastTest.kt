package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random
import kotlin.system.measureNanoTime

class AktionsSortierungLastTest {
    @Test fun grosseGemischteKandidatenlisteBehaeltExakteJsonReihenfolgeMitEinmaligerKodierung() {
        val zufall = Random(91283)
        val spieler = listOf(SpielerId("Anna"), SpielerId("Ökonom 雪"), SpielerId("Spieler \"drei\""))
        val kandidaten = List(20000) { i ->
            val id = spieler[i % spieler.size]
            val ecke = KartenEcke((i % 100) * 2, i / 100 * 2)
            val kante = KartenKante.zwischen(ecke, ecke.copy(x = ecke.x + 2))
            when (i % 6) {
                0 -> SpielAktion.EckGebaeudeBauen(id, ecke, EckGebaeudeTyp.BAHNHOF)
                1 -> SpielAktion.SchieneBauen(id, kante)
                2 -> SpielAktion.AnlageErrichten(id, KartenFeld(i / 200, i % 200, DreieckHaelfte.OBEN), FeldAnlage.Wirtschaftsregion(BauteilTyp.RAFFINERIE))
                3 -> SpielAktion.KriegsEinheitBauen(id, KriegsEinheitTyp.PANZER, kante)
                4 -> SpielAktion.BelegungAbreissen(id, KartenOrt.Kante(kante))
                else -> SpielAktion.KriegsEinheitBewegen(id, "Truppe 雪-$i", kante)
            }
        }.shuffled(zufall)
        var alteKodierungen = 0
        lateinit var erwartet: List<SpielAktion>
        val vorher = measureNanoTime {
            erwartet = kandidaten.sortedBy { alteKodierungen++; AktionsAuswertung.aktionsSchluessel(it) }
        }
        var neueKodierungen = 0
        lateinit var bekommen: List<SpielAktion>
        val nachher = measureNanoTime {
            bekommen = AktionsAuswertung.sortierteKandidaten(kandidaten) {
                neueKodierungen++; AktionsAuswertung.aktionsSchluessel(it)
            }
        }
        assertEquals(erwartet, bekommen)
        assertEquals(kandidaten.size, neueKodierungen)
        assertTrue(alteKodierungen > neueKodierungen * 10)
        println("AKTIONS_SORTIERUNG kandidaten=20000 kodierungen_vorher=$alteKodierungen kodierungen_nachher=$neueKodierungen referenz_ms=${vorher / 1e6} gemeinsam_ms=${nachher / 1e6}")
    }

    @Test fun gleicheSchluesselDoppelteAktionenUndLeereListenBleibenStabil() {
        val anna = SpielerId("Anna")
        val a = SpielAktion.SpielerStilSetzen(anna, SpielerStil.AGGRESSIV)
        val b = SpielAktion.SpielerStilSetzen(anna, SpielerStil.VORSICHTIG)
        val eingabe = listOf(b, a, b, a)
        assertEquals(eingabe, AktionsAuswertung.sortierteKandidaten(eingabe) { "gleich" })
        assertEquals(eingabe.sortedBy(AktionsAuswertung::aktionsSchluessel), AktionsAuswertung.sortierteKandidaten(eingabe))
        assertTrue(AktionsAuswertung.sortierteKandidaten(emptyList()).isEmpty())
        assertEquals(listOf(a), AktionsAuswertung.sortierteKandidaten(listOf(a)))
    }
}
