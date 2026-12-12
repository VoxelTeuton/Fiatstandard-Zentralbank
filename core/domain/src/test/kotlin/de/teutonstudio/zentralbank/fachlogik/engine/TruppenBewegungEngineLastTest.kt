package de.teutonstudio.zentralbank.fachlogik.engine

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class TruppenBewegungEngineLastTest {
    private val anna = SpielerId("anna")
    private val bert = SpielerId("bert")
    private val grund = Spielkarte(id = "bewegung-engine", name = "Bewegung", hexagon = KartenHexagon(radius = 3))
    private val start = grund.wasserKanten().first()
    private val ziel = grund.wasserKanten().first { sindBenachbarteKanten(start, it) }

    @Test fun zehntausendSchiffeUnterZwanzigtausendEinheitenBewegenSichMitReproduzierbaremErgebnis() {
        val roh = List(20000) { i -> schiff("e-$i", if (i < 10000) anna else bert, start) }
        var gelesen = 0L
        val daten = object : AbstractList<KriegsEinheitBelegung>() {
            override val size get() = roh.size
            override fun get(index: Int): KriegsEinheitBelegung { gelesen++; return roh[index] }
        }
        val vorher = zustand(daten)
        val ids = roh.take(10000).map { it.id }.reversed()
        val aktion = SpielAktion.KriegsEinheitenBewegen(anna, ids, ziel)
        gelesen = 0
        lateinit var ergebnis: SpielSchrittErgebnis
        val dauer = measureNanoTime { ergebnis = StandardSpielEngine().anwenden(vorher, aktion).getOrThrow() }
        val zugriffe = gelesen
        assertEquals(listOf(SpielEreignis.KriegsEinheitenBewegt(anna, ids.sorted(), listOf(ziel))), ergebnis.ereignisse)
        assertEquals(20000, ergebnis.zustand.karte!!.belegung.kriegseinheiten.size)
        assertEquals(10000, ergebnis.zustand.karte!!.belegung.kriegseinheiten.count { it.position == ziel && it.besitzer == anna })
        assertEquals(10000, ergebnis.zustand.karte!!.belegung.kriegseinheiten.count { it.position == start && it.besitzer == bert })
        assertEquals(9, ergebnis.zustand.spieler.first().rohstoffe[Rohstoff.SCHWEROEL])
        assertEquals(vorher, zustand(roh))
        assertEquals(ergebnis.zustand, replay(vorher, ergebnis.ereignisse))
        println("TRUPPEN_ENGINE einheiten=20000 bewegt=10000 ausgangslisten_zugriffe=$zugriffe dauer_ms=${dauer / 1e6} replay=gleich")
        assertTrue("Bewegungsereignisse nicht doppelt anwenden: $zugriffe Zugriffe", zugriffe <= 100000)
    }

    @Test fun ereignisreihenfolgeKampfBelagerungUndEinzelbewegungBleibenReproduzierbar() {
        // Feste Referenzfälle der deterministischen Verlustregel, einschließlich
        // vollständiger Vernichtung und beider möglicher Sieger.
        for ((a, v, nachA, nachV) in listOf(listOf(3, 0, 3, 0), listOf(3, 3, 0, 0), listOf(4, 2, 3, 0), listOf(2, 4, 0, 3))) {
            val einheiten = List(a) { schiff("a-$it", anna, start) } + List(v) { schiff("v-$it", bert, ziel) }
            val gebaeude = listOf(EckBelegung(ziel.ende, EckGebaeudeTyp.HAFEN, bert))
            val vorher = zustand(einheiten, gebaeude).copy(konflikte = setOf(Konflikt(anna, bert)))
            val ids = einheiten.filter { it.besitzer == anna }.map { it.id }
            val erwartet = buildList {
                add(SpielEreignis.KriegsEinheitenBewegt(anna, ids.sorted(), listOf(ziel)))
                if (v > 0) add(SpielEreignis.KampfAufgeloest(anna, bert, KriegsEinheitTyp.KRIEGSSCHIFF, ziel, a, v, nachA, nachV))
                add(SpielEreignis.BelagerungAktualisiert(ziel.ende))
            }
            val ergebnis = StandardSpielEngine().anwenden(vorher, SpielAktion.KriegsEinheitenBewegen(anna, ids.reversed(), ziel)).getOrThrow()
            assertEquals(erwartet, ergebnis.ereignisse)
            assertEquals(replay(vorher, erwartet), ergebnis.zustand)
            assertEquals(nachA, ergebnis.zustand.karte!!.belegung.kriegseinheiten.count { it.besitzer == anna })
            assertEquals(nachV, ergebnis.zustand.karte!!.belegung.kriegseinheiten.count { it.besitzer == bert })
        }
        val vorher = zustand(listOf(schiff("einzeln", anna, start)))
        val einzel = StandardSpielEngine().anwenden(vorher, SpielAktion.KriegsEinheitBewegen(anna, "einzeln", ziel)).getOrThrow()
        assertEquals(listOf(SpielEreignis.KriegsEinheitBewegt(anna, "einzeln", listOf(ziel))), einzel.ereignisse)
        assertEquals(replay(vorher, einzel.ereignisse), einzel.zustand)
    }

    @Test fun abgelehnteBewegungenBehaltenFehlerUndUnveraendertenAusgangszustand() {
        val vorher = zustand(listOf(schiff("a", anna, start), schiff("fremd", bert, start)))
        val faelle = listOf(
            SpielAktion.KriegsEinheitenBewegen(anna, emptyList(), ziel) to "Es muss mindestens eine Kriegseinheit gewählt werden.",
            SpielAktion.KriegsEinheitenBewegen(anna, listOf("a", "a"), ziel) to "Jede Kriegseinheit darf nur einmal gewählt werden.",
            SpielAktion.KriegsEinheitenBewegen(anna, listOf("fehlt"), ziel) to "Die Kriegseinheit fehlt wurde nicht gefunden.",
            SpielAktion.KriegsEinheitenBewegen(anna, listOf("fremd"), ziel) to "Nur der Besitzer darf die Kriegseinheiten bewegen.",
            SpielAktion.KriegsEinheitenBewegen(anna, listOf("a"), start) to "Kriegseinheiten können nur auf eine benachbarte Kante ziehen.")
        val engine = StandardSpielEngine()
        val pruefe = engine.aktionsPruefer(vorher)
        for ((aktion, meldung) in faelle) {
            assertEquals(meldung, engine.anwenden(vorher, aktion).exceptionOrNull()?.message)
            assertEquals(meldung, pruefe(aktion).exceptionOrNull()?.message)
        }
        assertEquals(2, vorher.karte!!.belegung.kriegseinheiten.size)
        assertTrue(vorher.karte!!.belegung.kriegseinheiten.all { it.position == start })
        assertEquals(10, vorher.spieler.first().rohstoffe[Rohstoff.SCHWEROEL])
    }

    @Test fun mehrereGegnerUndBeideEndstandorteWerdenInStabilerReihenfolgeAbgearbeitet() {
        val carla = SpielerId("carla")
        val einheiten = List(4) { schiff("a-$it", anna, start) } +
            List(2) { schiff("b-$it", bert, ziel) } + List(2) { schiff("c-$it", carla, ziel) }
        val vorher = zustand(einheiten, listOf(EckBelegung(ziel.ende, EckGebaeudeTyp.HAFEN, bert),
            EckBelegung(ziel.anfang, EckGebaeudeTyp.HAFEN, carla))).let {
            it.copy(spieler = it.spieler + Spieler(carla, "Carla"), konflikte = setOf(Konflikt(anna, carla), Konflikt(anna, bert)))
        }
        val ids = listOf("a-3", "a-1", "a-2", "a-0")
        val erwartet = listOf(
            SpielEreignis.KriegsEinheitenBewegt(anna, ids.sorted(), listOf(ziel)),
            SpielEreignis.KampfAufgeloest(anna, bert, KriegsEinheitTyp.KRIEGSSCHIFF, ziel, 4, 2, 3, 0),
            SpielEreignis.KampfAufgeloest(anna, carla, KriegsEinheitTyp.KRIEGSSCHIFF, ziel, 3, 2, 1, 0),
            SpielEreignis.BelagerungAktualisiert(ziel.anfang),
            SpielEreignis.BelagerungAktualisiert(ziel.ende))
        val ergebnis = StandardSpielEngine().anwenden(vorher, SpielAktion.KriegsEinheitenBewegen(anna, ids, ziel)).getOrThrow()
        assertEquals(erwartet, ergebnis.ereignisse)
        assertEquals(replay(vorher, erwartet), ergebnis.zustand)
        assertEquals(listOf("a-0"), ergebnis.zustand.karte!!.belegung.kriegseinheiten.map { it.id })
        assertEquals(8, vorher.karte!!.belegung.kriegseinheiten.size)
    }

    private fun schiff(id: String, besitzer: SpielerId, ort: KartenKante) = KriegsEinheitBelegung(id,
        KriegsEinheitTyp.KRIEGSSCHIFF, besitzer, ort = KartenOrt.Kante(ort))
    private fun zustand(einheiten: List<KriegsEinheitBelegung>, ecken: List<EckBelegung> = emptyList()) = SpielZustand(
        spieler = listOf(Spieler(anna, "Anna", rohstoffe = mapOf(Rohstoff.SCHWEROEL to 10)), Spieler(bert, "Bert")),
        karte = grund.copy(belegung = KartenBelegung(ecken = ecken, kriegseinheiten = einheiten)), rundenzähler = 1,
        zugStatus = ZugStatus(1, anna, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
    private fun replay(zustand: SpielZustand, ereignisse: List<SpielEreignis>) = ereignisse.fold(zustand) { z, e -> SpielRegelwerk.wendeAn(z, e).getOrThrow() }
}
