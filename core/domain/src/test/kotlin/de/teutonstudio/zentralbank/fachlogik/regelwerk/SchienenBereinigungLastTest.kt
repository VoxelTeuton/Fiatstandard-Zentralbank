package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.KartenAenderungsGrund
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class SchienenBereinigungLastTest {
    @Test fun zerstoerungBereinigtTausendSchienenOhneWiederholtenNetzaufbau() {
        val anna = SpielerId("Anna")
        val hexagon = KartenHexagon(radius = 32)
        val land = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        val positionen = land.map { it.position }.toSet()
        val schienen = land.flatMap { it.position.kanten() }.distinct()
            .filter { angrenzendeFelder(it).all { feld -> feld in positionen } }.take(1000)
            .mapIndexed { i, k -> KantenBelegung(k, if (i % 10 == 0) BauwerkZustand.ZERSTOERT else BauwerkZustand.INTAKT) }
        var gelesen = 0
        val gezaehlt = object : AbstractList<KantenBelegung>() {
            override val size get() = schienen.size
            override fun get(index: Int): KantenBelegung { gelesen++; return schienen[index] }
        }
        val gebaeude = EckBelegung(schienen.first().position.anfang, EckGebaeudeTyp.HAUPTBAHNHOF, anna)
        val karte = Spielkarte(id = "bereinigung", name = "Bereinigung", hexagon = hexagon, gelaendefelder = land,
            belegung = KartenBelegung(ecken = listOf(gebaeude), kanten = gezaehlt))
        val zustand = SpielZustand(spieler = listOf(Spieler(anna, "Anna")), karte = karte, rundenzähler = 1,
            zugStatus = ZugStatus(1, anna, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
        val zwischen = karte.copy(belegung = karte.belegung.copy(ecken = listOf(gebaeude.copy(besitzer = null, zustand = BauwerkZustand.ZERSTOERT))))
        val erwartet = schienen.filter { it.zustand != BauwerkZustand.INTAKT ||
            KartenAuswertung.verbundeneSpieler(zwischen, it.position).isNotEmpty() }
        gelesen = 0
        lateinit var neu: SpielZustand
        val dauer = measureNanoTime {
            neu = KartenRegelwerk.bauwerkZustandAendern(zustand, SpielEreignis.KartenBauwerkZustandGeaendert(
                anna, KartenOrt.Ecke(gebaeude.position), BauwerkZustand.ZERSTOERT, KartenAenderungsGrund.REGELFOLGE))
        }
        val zugriffe = gelesen
        println("SCHIENEN_BEREINIGUNG schienen=1000 intakt=900 listenzugriffe=$zugriffe dauer_ms=${dauer / 1e6}")
        assertEquals(erwartet, requireNotNull(neu.karte).belegung.kanten)
        assertEquals(100, erwartet.size)
        assertEquals(1000, karte.belegung.kanten.size)
        assertEquals(BauwerkZustand.INTAKT, karte.belegung.ecken.single().zustand)
        assertEquals(zustand.spieler, neu.spieler)
        assertTrue("Schienenliste wurde $zugriffe Mal gelesen", zugriffe <= 20 * schienen.size)
    }
    @Test fun abrissUndZerstoerungBehaltenVerbundeneGemischteUndVerzweigteRouten() {
        val anna = SpielerId("Anna")
        val bernd = SpielerId("Bernd")
        val punkte = (0..4).map { KartenEcke(it * 2, 0) }
        val kette = punkte.zipWithNext(KartenKante::zwischen)
        val zweig = KartenKante.zwischen(punkte[2], KartenEcke(5, 2))
        val ring = KartenFeld(0, 0, DreieckHaelfte.UNTEN).kanten()
        val hexagon = KartenHexagon(radius = 8)
        val land = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        for (linien in listOf(kette, kette + zweig, (kette + ring).distinct())) {
            for (status in BauwerkZustand.entries) for (ruinen in listOf(false, true)) {
                val schienen = linien.mapIndexed { i, k -> KantenBelegung(k,
                    if (ruinen && i % 2 == 0) BauwerkZustand.ZERSTOERT else BauwerkZustand.INTAKT) }
                val a = EckBelegung(punkte.first(), EckGebaeudeTyp.HAUPTBAHNHOF, anna)
                val b = EckBelegung(punkte.last(), EckGebaeudeTyp.HAUPTBAHNHOF,
                    if (status == BauwerkZustand.ZERSTOERT) null else bernd, status)
                val karte = Spielkarte(id = "routen", name = "Routen", hexagon = hexagon, gelaendefelder = land,
                    belegung = KartenBelegung(ecken = listOf(a, b), kanten = schienen))
                val zustand = SpielZustand(spieler = listOf(Spieler(anna, "Anna"), Spieler(bernd, "Bernd")), karte = karte,
                    rundenzähler = 1, zugStatus = ZugStatus(1, anna, ZugPhase.Epizug,
                        ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
                for (abriss in listOf(false, true)) {
                    if (abriss && schienen.count { it.position.anfang == a.position || it.position.ende == a.position } > 2) continue
                    val zwischen = karte.copy(belegung = karte.belegung.copy(ecken = if (abriss) listOf(b)
                        else listOf(a.copy(besitzer = null, zustand = BauwerkZustand.ZERSTOERT), b)))
                    val erwartet = schienen.filter { it.zustand != BauwerkZustand.INTAKT ||
                        KartenAuswertung.verbundeneSpieler(zwischen, it.position).isNotEmpty() }
                    val neu = if (abriss) KartenRegelwerk.belegungEntfernen(zustand,
                        SpielEreignis.KartenBelegungEntfernt(anna, KartenOrt.Ecke(a.position), KartenAenderungsGrund.REGELFOLGE))
                    else KartenRegelwerk.bauwerkZustandAendern(zustand,
                        SpielEreignis.KartenBauwerkZustandGeaendert(anna, KartenOrt.Ecke(a.position),
                            BauwerkZustand.ZERSTOERT, KartenAenderungsGrund.REGELFOLGE))
                    assertEquals("Abriss=$abriss Status=$status Ruinen=$ruinen", erwartet, requireNotNull(neu.karte).belegung.kanten)
                    assertEquals(schienen, karte.belegung.kanten)
                    assertEquals(BauwerkZustand.INTAKT, karte.belegung.ecken.first().zustand)
                }
            }
        }
    }

}
