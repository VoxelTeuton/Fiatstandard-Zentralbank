package de.teutonstudio.zentralbank.datenbank

import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class AnleihenAnzeigeCacheTest {
    private val anna = Spieler("Anna", emptyMap())
    private val bernd = Spieler("Bernd", emptyMap())

    @Test fun zweitausendAnleihenUeberTausendRundenBleibenBeiHundertUiAbfragenVollstaendig() {
        val anleihen = List(2000) { Anleihe(anna, (it + 1).toZahlungsmittel(), 2.toZahlungsmittel(), 4) }
        val buchungen = mutableListOf<Set<Handel>>(
            anleihen.map { Anleihenhandel(anna, Geschäftsbank, it, it.sondervermögen) }.toSet(),
            anleihen.map { Anleihenhandel(Geschäftsbank, bernd, it, it.sondervermögen) }.toSet(),
            anleihen.map { Anleihenhandel(bernd, anna, it, it.sondervermögen) }.toSet(),
        ).also { while (it.size < 1000) it.add(emptySet()) }
        val runden = MutableList(1000) { Runde(it, 2f) }
        val register = Handelsregister(buchungen)
        val spiel = Spiel(runden, listOf(anna, bernd), inflationsziel = Triple(2f, 1f, 3f), handel = register, konflikt = Kriegsregister())
        val verlaeufe = buchungen.flatMapIndexed { runde, menge -> menge.filterIsInstance<Anleihenhandel>().map { runde to it } }
            .groupBy { it.second.anleihe }.mapValues { it.value.toMap() }
        val erwartet = anleihen.map { anleihe ->
            val verlauf = verlaeufe.getValue(anleihe)
            AnleiheAnzeige(0, anna, verlauf.maxBy { it.key }.value.erwerber, anleihe, verlauf)
        }.toSet()
        var erste = emptySet<AnleiheAnzeige>()
        val kalt = measureNanoTime { erste = spiel.anleihen }
        assertEquals(erwartet, erste)
        val warm = measureNanoTime { repeat(100) { assertEquals(erste, spiel.anleihen) } }
        assertSame(erste, spiel.anleihen)
        println("ANLEIHEN_ANZEIGE_LASTTEST anleihen=2000 runden=1000 buchungen=6000 abfragen=100 kalt_ms=${kalt / 1e6} wiederholung_ms=${warm / 1e6}")
    }

    @Test fun glaeubigerAbfrageBeiGrossenRundenabstaenden() {
        val anleihe = Anleihe(anna, 10.toZahlungsmittel(), 1.toZahlungsmittel(), 4)
        val roh = linkedMapOf(0 to Anleihenhandel(anna, Geschäftsbank, anleihe, 10.toZahlungsmittel()),
            2 to Anleihenhandel(Geschäftsbank, bernd, anleihe, 11.toZahlungsmittel()))
        var zugriffe = 0
        val verlauf = object : Map<Int, Anleihenhandel> by roh {
            override fun get(key: Int): Anleihenhandel? { zugriffe++; return roh[key] }
        }
        assertEquals(bernd, verlauf.gläubiger(1000000))
        println("ANLEIHEN_GLAEUBIGER_LASTTEST buchungen=2 runde=1000000 map_zugriffe=$zugriffe")
        assertEquals(1, zugriffe)
    }

    @Test fun buchungenUndNeueRundenErneuernDieAnzeigeOhneAlteSnapshotsZuVeraendern() {
        val anleihe = Anleihe(anna, 10.toZahlungsmittel(), 1.toZahlungsmittel(), 4)
        val register = Handelsregister(mutableListOf(setOf(Anleihenhandel(anna, Geschäftsbank, anleihe, 10.toZahlungsmittel())), emptySet()))
        val runden = mutableListOf(Runde(0, 2f), Runde(1, 2f))
        val spiel = Spiel(runden, listOf(anna, bernd), inflationsziel = Triple(2f, 1f, 3f), handel = register, konflikt = Kriegsregister())
        val zuerst = spiel.anleihen
        spiel.aktualisiereAktivenSpieler(bernd.name)
        spiel.aktualisiereWarenkorb(mapOf(Rohstoffe.BRETTER to 7))
        assertSame(zuerst, spiel.anleihen)
        register.fuegeHandelZurAktuellenRundeHinzu(Anleihenhandel(Geschäftsbank, bernd, anleihe, 11.toZahlungsmittel()))
        val verkauft = spiel.anleihen
        assertNotSame(zuerst, verkauft)
        assertEquals(bernd, verkauft.single().aktuellerBesitzer)
        assertEquals(Geschäftsbank, zuerst.single().aktuellerBesitzer)
        assertEquals(setOf(0), zuerst.single().handelsverlauf.keys)
        register.neueRundenDatenDefinieren(setOf(Anleihenhandel(bernd, anna, anleihe, 12.toZahlungsmittel())))
        runden.add(Runde(2, 2f))
        val neu = spiel.anleihen
        assertEquals(anna, neu.single().aktuellerBesitzer)
        assertEquals(setOf(0, 1, 2), neu.single().handelsverlauf.keys)
        assertEquals(bernd, verkauft.single().aktuellerBesitzer)
        assertSame(neu, spiel.anleihen)
        assertEquals(bernd, register.erhalteAnleihenAnzeigen(1).single().aktuellerBesitzer)
        assertEquals(anna, register.erhalteAnleihenAnzeigen(3).single().aktuellerBesitzer)
    }

    @Test fun leereVerlaeufeGrenzrundenUndStartguthabenBleibenEindeutig() {
        val anleihe = Anleihe(anna, 10.toZahlungsmittel(), 1.toZahlungsmittel(), 4)
        val emission = Anleihenhandel(anna, Geschäftsbank, anleihe, 10.toZahlungsmittel())
        val verlauf = linkedMapOf(100 to Anleihenhandel(bernd, anna, anleihe, 12.toZahlungsmittel()),
            0 to emission, 50 to Anleihenhandel(Geschäftsbank, bernd, anleihe, 11.toZahlungsmittel()))
        assertNull(verlauf.gläubiger(-1))
        assertEquals(Geschäftsbank, verlauf.gläubiger(25))
        assertEquals(bernd, verlauf.gläubiger(50))
        assertEquals(anna, verlauf.gläubiger(Int.MAX_VALUE))
        assertNull(emptyMap<Int, Anleihenhandel>().gläubiger(1))
        assertEquals(Geschäftsbank, mapOf(Int.MIN_VALUE to emission).gläubiger(Int.MIN_VALUE))
        val startgeld = Anleihe(anna, Zahlungsmittel(), (-100).toZahlungsmittel(), 1)
        val register = Handelsregister(setOf(emission, Anleihenhandel(anna, Geschäftsbank, startgeld, Zahlungsmittel())))
        assertEquals(listOf(anleihe), register.erhalteAnleihenAnzeigen(1).map { it.anleihe })
        assertTrue(register.erhalteAnleihenAnzeigen(0).isEmpty())
    }

    @Test fun natuerlichSortierteRegisterNutzenDenRundenindexUndAndereMapsBleibenKorrekt() {
        val anleihe = Anleihe(anna, 10.toZahlungsmittel(), 1.toZahlungsmittel(), 4)
        val emission = Anleihenhandel(anna, Geschäftsbank, anleihe, 10.toZahlungsmittel())
        val verkauf = Anleihenhandel(Geschäftsbank, bernd, anleihe, 11.toZahlungsmittel())
        var indexAbfragen = 0
        val index = object : java.util.TreeMap<Int, Anleihenhandel>() {
            override fun floorEntry(key: Int): MutableMap.MutableEntry<Int, Anleihenhandel>? {
                indexAbfragen++
                return super.floorEntry(key)
            }
        }.also { it[0] = emission; it[500] = verkauf }
        assertEquals(bernd, index.gläubiger(1000000))
        assertEquals(1, indexAbfragen)
        val umgekehrt = java.util.TreeMap<Int, Anleihenhandel>(reverseOrder()).also { it.putAll(index) }
        assertEquals(Geschäftsbank, umgekehrt.gläubiger(100))
        assertEquals(bernd, umgekehrt.gläubiger(500))
        val register = Handelsregister(mutableListOf(setOf(emission), setOf(verkauf)))
        assertTrue(register.erhalteRelevanteAnleihenhandel(anleihe) is java.util.NavigableMap<*, *>)
    }
}
