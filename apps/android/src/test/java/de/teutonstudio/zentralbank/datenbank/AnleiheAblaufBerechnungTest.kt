package de.teutonstudio.zentralbank.datenbank

import org.junit.Assert.*
import org.junit.Test
import java.util.TreeMap
import kotlin.system.measureNanoTime

class AnleiheAblaufBerechnungTest {
    private val anna = Spieler("Anna", emptyMap())
    private val bernd = Spieler("Bernd", emptyMap())

    private fun referenz(anzeige: AnleiheAnzeige): List<AnleiheAblaufEintrag> {
        val verlauf = TreeMap(anzeige.handelsverlauf)
        return buildList {
            verlauf.forEach { (runde, handel) -> if (runde < anzeige.faelligkeit) {
                add(AnleiheAblaufEintrag(runde, if (runde == anzeige.emittiert) AnleiheAblaufArt.EMISSION else AnleiheAblaufArt.HANDEL,
                    handel.besitzer, handel.erwerber, handel.preis))
            } }
            for (runde in (anzeige.emittiert + 1) until anzeige.faelligkeit) {
                verlauf.floorEntry(runde)?.value?.erwerber?.let {
                    add(AnleiheAblaufEintrag(runde, AnleiheAblaufArt.ZINS, anzeige.schuldiger, it, anzeige.unvermoegen))
                }
            }
            verlauf.floorEntry(anzeige.faelligkeit)?.value?.erwerber?.let {
                add(AnleiheAblaufEintrag(anzeige.faelligkeit, AnleiheAblaufArt.RUECKKAUF, anzeige.schuldiger, it, anzeige.sondervermoegen))
            }
        }.sortedWith(compareBy<AnleiheAblaufEintrag> { it.runde }.thenBy { it.art.reihenfolge })
    }

    @Test fun zehntausendZinsrundenUndBuchungenEntsprechenVollstaendigDerReferenz() {
        val anleihe = Anleihe(anna, 1000.toZahlungsmittel(), 10.toZahlungsmittel(), 10000)
        fun besitzer(runde: Int): JuristischePerson = when (runde % 3) { 0 -> Geschäftsbank; 1 -> bernd; else -> anna }
        val roh = (9999 downTo 0).associateWith { runde ->
            Anleihenhandel(if (runde == 0) anna else besitzer(runde - 1), besitzer(runde), anleihe, (1000 + runde).toZahlungsmittel())
        }
        var eintragsLesen = 0
        val verlauf = object : Map<Int, Anleihenhandel> by roh {
            override val entries: Set<Map.Entry<Int, Anleihenhandel>> get() = object : AbstractSet<Map.Entry<Int, Anleihenhandel>>() {
                override val size get() = roh.size
                override fun iterator(): Iterator<Map.Entry<Int, Anleihenhandel>> {
                    val original = roh.entries.iterator()
                    return object : Iterator<Map.Entry<Int, Anleihenhandel>> {
                        override fun hasNext() = original.hasNext()
                        override fun next(): Map.Entry<Int, Anleihenhandel> { eintragsLesen++; return original.next() }
                    }
                }
            }
        }
        val anzeige = AnleiheAnzeige(0, anna, besitzer(9999), anleihe, verlauf)
        val erwartet = referenz(anzeige.copy(handelsverlauf = roh))
        var erhalten = emptyList<AnleiheAblaufEintrag>()
        val dauer = measureNanoTime { erhalten = anzeige.erhalteAblauf() }
        assertEquals(erwartet, erhalten)
        assertEquals(20001, erhalten.size)
        assertEquals(10000, erhalten.count { it.art == AnleiheAblaufArt.ZINS })
        println("ANLEIHE_ABLAUF_BERECHNUNG runden=10000 buchungen=10000 eintraege=${erhalten.size} verlaufseintraege_gelesen=$eintragsLesen dauer_ms=${dauer / 1e6}")
        assertEquals(10000, eintragsLesen)
    }

    @Test fun sparseVerlaeufeBeruecksichtigenHandelAmZinstagUndAmFaelligkeitstag() {
        val anleihe = Anleihe(anna, 1000.toZahlungsmittel(), 10.toZahlungsmittel(), 10000)
        val verlauf = linkedMapOf(
            10002 to Anleihenhandel(Geschäftsbank, anna, anleihe, 900.toZahlungsmittel()),
            10001 to Anleihenhandel(bernd, Geschäftsbank, anleihe, 901.toZahlungsmittel()),
            5000 to Anleihenhandel(Geschäftsbank, bernd, anleihe, 902.toZahlungsmittel()),
            0 to Anleihenhandel(anna, Geschäftsbank, anleihe, 1000.toZahlungsmittel()),
        )
        val anzeige = AnleiheAnzeige(0, anna, anna, anleihe, verlauf)
        val erhalten = anzeige.erhalteAblauf()
        assertEquals(referenz(anzeige), erhalten)
        assertEquals(bernd, erhalten.single { it.runde == 5000 && it.art == AnleiheAblaufArt.ZINS }.an)
        assertEquals(Geschäftsbank, erhalten.single { it.art == AnleiheAblaufArt.RUECKKAUF }.an)
        assertFalse(erhalten.any { it.runde > anzeige.faelligkeit })
    }

    @Test fun begrenzterAblaufEntsprichtDerVollstaendigenReferenzBisZurGrenze() {
        val anleihe = Anleihe(anna, 100.toZahlungsmittel(), 3.toZahlungsmittel(), 12)
        val anzeige = AnleiheAnzeige(2, anna, bernd, anleihe, linkedMapOf(
            16 to Anleihenhandel(anna, Geschäftsbank, anleihe, 98.toZahlungsmittel()),
            15 to Anleihenhandel(bernd, anna, anleihe, 97.toZahlungsmittel()),
            8 to Anleihenhandel(Geschäftsbank, bernd, anleihe, 96.toZahlungsmittel()),
            2 to Anleihenhandel(anna, Geschäftsbank, anleihe, 100.toZahlungsmittel()),
        ))
        val vollstaendig = referenz(anzeige)
        for (grenze in listOf(Int.MIN_VALUE, -1, 0, 2, 3, 7, 8, 14, 15, 16, Int.MAX_VALUE)) {
            assertEquals("bis Runde $grenze", vollstaendig.filter { it.runde <= grenze }, anzeige.erhalteAblauf(grenze))
        }
        assertEquals(vollstaendig, anzeige.erhalteAblauf())
        assertTrue(anzeige.copy(handelsverlauf = emptyMap()).erhalteAblauf(10).isEmpty())
    }

    @Test fun eineMilliardeZukuenftigeZinsrundenWerdenBeiHistorischerAbfrageNichtErzeugt() {
        val anleihe = Anleihe(anna, 100.toZahlungsmittel(), 3.toZahlungsmittel(), 1_000_000_000)
        val anzeige = AnleiheAnzeige(0, anna, Geschäftsbank, anleihe,
            mapOf(0 to Anleihenhandel(anna, Geschäftsbank, anleihe, 100.toZahlungsmittel())))
        val erhalten = anzeige.erhalteAblauf(bisRunde = 2)
        assertEquals(listOf(0, 1, 2), erhalten.map { it.runde })
        assertEquals(listOf(AnleiheAblaufArt.EMISSION, AnleiheAblaufArt.ZINS, AnleiheAblaufArt.ZINS), erhalten.map { it.art })
    }

    @Test fun fehlendeFrueheBuchungenLeereVerlaeufeUndNullLaufzeitBleibenKorrekt() {
        val anleihe = Anleihe(anna, 100.toZahlungsmittel(), 0.toZahlungsmittel(), 4)
        val anzeige = AnleiheAnzeige(2, anna, bernd, anleihe, mapOf(5 to Anleihenhandel(anna, bernd, anleihe, 100.toZahlungsmittel())))
        val erhalten = anzeige.erhalteAblauf()
        assertEquals(referenz(anzeige), erhalten)
        assertEquals(listOf(5, 5, 6, 7), erhalten.map { it.runde })
        assertTrue(anzeige.copy(handelsverlauf = emptyMap()).erhalteAblauf().isEmpty())
        val sofort = Anleihe(anna, 100.toZahlungsmittel(), 1.toZahlungsmittel(), 0)
        val kurz = AnleiheAnzeige(2, anna, bernd, sofort, mapOf(2 to Anleihenhandel(anna, bernd, sofort, 100.toZahlungsmittel())))
        assertEquals(referenz(kurz), kurz.erhalteAblauf())
    }
}
