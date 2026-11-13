package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class FeldAnlagenModellLastTest {
    @Test fun vieleAnlagenNutzenEineGemeinsameTransportauswertung() {
        val hexagon = KartenHexagon(radius = 16)
        val land = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        val positionen = land.map { it.position }.toSet()
        val schienen = land.flatMap { it.position.kanten() }.distinct()
            .filter { angrenzendeFelder(it).all { feld -> feld in positionen } }.take(1000).map(::KantenBelegung)
        val spieler = listOf(SpielerId("Anna"), SpielerId("Bernd"))
        val ecken = schienen.flatMap { listOf(it.position.anfang, it.position.ende) }.distinct().take(40)
            .mapIndexed { i, ecke -> EckBelegung(ecke,
                if (i < 2) EckGebaeudeTyp.HAUPTBAHNHOF else EckGebaeudeTyp.GROSSBAHNHOF, spieler[i % 2]) }
        val anlagen = land.take(600).mapIndexed { i, feld -> FeldBelegung(feld.position,
            FeldAnlage.Abbaueinheit(Rohstoff.NAHRUNG), AnlagenZustand.entries[i % 3]) }
        var gelesen = 0
        val gezaehlt = object : AbstractList<KantenBelegung>() {
            override val size get() = schienen.size
            override fun get(index: Int): KantenBelegung { gelesen++; return schienen[index] }
        }
        val karte = Spielkarte(id = "anlagen-last", name = "Anlagen", hexagon = hexagon,
            gelaendefelder = land, belegung = KartenBelegung(ecken = ecken, kanten = gezaehlt, felder = anlagen))
        val erwartet = anlagen.map { anlage ->
            KartenAuswertung.effektiverZustand(karte, anlage) to
                KartenAuswertung.anschlussStaerke(karte, anlage.position).keys.map(SpielerId::wert).toSet()
        }
        gelesen = 0
        lateinit var modell: Spielbrett3DModell
        val dauer = measureNanoTime { modell = karte.zu3DModell(spielerReihenfolge = spieler) }
        println("FELDANLAGEN_MODELL anlagen=${anlagen.size} schienen=${schienen.size} schienenlesungen=$gelesen dauer_ms=${dauer / 1e6}")
        assertEquals(anlagen.map { it.position.zu3DPosition() }, modell.feldObjekte.map { it.position })
        modell.feldObjekte.forEachIndexed { i, objekt ->
            val zustand = when (erwartet[i].first) {
                AnlagenZustand.AKTIV -> ObjektDarstellungsZustand.INTAKT
                AnlagenZustand.VERLASSEN -> ObjektDarstellungsZustand.VERLASSEN
                AnlagenZustand.ZERSTOERT -> ObjektDarstellungsZustand.ZERSTOERT
            }
            assertEquals(zustand, objekt.typ.zustand)
            assertEquals(erwartet[i].second, objekt.typ.spieler)
        }
        assertTrue("Schienenliste wurde $gelesen Mal gelesen", gelesen <= 6 * schienen.size)
    }
}
