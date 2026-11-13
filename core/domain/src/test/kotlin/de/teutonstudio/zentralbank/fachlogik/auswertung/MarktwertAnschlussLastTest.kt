package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class MarktwertAnschlussLastTest {
    @Test fun grosseSachwertbewertungTeiltTransportanschluesseUndBehaeltExakteWerte() {
        val spieler = List(7) { Spieler(SpielerId("p$it"), "Spieler $it") }
        val hexagon = KartenHexagon(radius = 32)
        val land = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        val positionen = land.map { it.position }.toSet()
        val schienen = land.flatMap { it.position.kanten() }.distinct()
            .filter { angrenzendeFelder(it).all { f -> f in positionen } }.take(1000)
            .mapIndexed { i, k -> KantenBelegung(k, erbautVon = spieler[i % 7].id) }
        val gebaeude = schienen.flatMap { listOf(it.position.anfang, it.position.ende) }.distinct().take(140)
            .mapIndexed { i, e -> EckBelegung(e, if (i < 7) EckGebaeudeTyp.HAUPTBAHNHOF else EckGebaeudeTyp.GROSSBAHNHOF,
                if (i == 0) null else spieler[i % 7].id, if (i == 0) BauwerkZustand.ZERSTOERT else BauwerkZustand.INTAKT) }
        var gelesen = 0
        val gezaehlt = object : AbstractList<KantenBelegung>() {
            override val size get() = schienen.size
            override fun get(index: Int): KantenBelegung { gelesen++; return schienen[index] }
        }
        val karte = Spielkarte(id = "marktwert", name = "Marktwert", hexagon = hexagon, gelaendefelder = land,
            belegung = KartenBelegung(ecken = gebaeude, kanten = gezaehlt, felder = land.take(600).mapIndexed { i, f ->
                FeldBelegung(f.position, FeldAnlage.Abbaueinheit(Rohstoff.NAHRUNG), AnlagenZustand.entries[i % 3]) }))
        val zustand = SpielZustand(spieler = spieler, karte = karte,
            marktpreise = Rohstoff.entries.associateWith { Geld.cent(10001L + it.ordinal * 2) },
            konflikte = setOf(Konflikt(spieler[0].id, spieler[1].id)))
        val ids = spieler.take(2).map { it.id }
        gelesen = 0
        lateinit var erwartet: List<Geld>
        val vorher = measureNanoTime { erwartet = ids.map { id -> MarktAuswertung.spielerMarktwert(zustand, id) { k, feld ->
            KartenAuswertung.angeschlosseneSpieler(k, feld, zustand.konflikte)
        } } }
        val vorherGelesen = gelesen
        gelesen = 0
        lateinit var bekommen: List<Geld>
        val nachher = measureNanoTime { bekommen = ids.map { MarktAuswertung.spielerMarktwert(zustand, it) } }
        val nachherGelesen = gelesen
        assertEquals(erwartet, bekommen)
        assertTrue(bekommen.any { it > Geld.NULL })
        assertTrue(nachherGelesen <= 20 * schienen.size)
        assertTrue(vorherGelesen > nachherGelesen * 10)
        println("MARKTWERT_ANSCHLUSS anlagen=600 schienen=1000 spieler=7 bewertungen=2 lesungen_vorher=$vorherGelesen lesungen_nachher=$nachherGelesen referenz_ms=${vorher / 1e6} gemeinsam_ms=${nachher / 1e6}")
    }
}
