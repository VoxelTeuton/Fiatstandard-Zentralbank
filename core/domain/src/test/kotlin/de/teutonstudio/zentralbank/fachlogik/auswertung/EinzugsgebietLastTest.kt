package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import java.lang.management.ManagementFactory

class EinzugsgebietLastTest {
    /** Bisherige Kantensuche als unabhängige Referenz für die direkte Nachbarschaft. */
    private fun referenz(karte: Spielkarte, ecke: KartenEcke, radius: Int): Set<KartenFeld> {
        val erreicht = angrenzendeFelder(ecke).filterTo(mutableSetOf()) { it in karte.landNachPosition }
        var rand = erreicht.toSet()
        repeat((radius - 1).coerceAtLeast(0)) {
            val neu = rand.asSequence().flatMap { it.kanten().asSequence() }
                .flatMap { angrenzendeFelder(it).asSequence() }
                .filter { it in karte.landNachPosition && it !in erreicht }.toSet()
            erreicht.addAll(neu)
            rand = neu
        }
        return erreicht
    }

    @Test fun gelochteKartenInselnUndRaenderBehaltenFelderUndReihenfolge() {
        val hex = KartenHexagon(radius = 5)
        val alle = hex.felder()
        val muster = listOf(alle, alle.filterIndexed { index, _ -> index % 5 != 0 },
            alle.filter { it.haelfte == DreieckHaelfte.OBEN }, alle.take(1), emptyList())
        val ecken = alle.flatMap { it.ecken() }.distinct().filterIndexed { index, _ -> index % 3 == 0 } +
            listOf(KartenEcke(-100, 0), KartenEcke(100, 0), KartenEcke(1, 1))
        var anfragen = 0
        for (land in muster) {
            val karte = Spielkarte(id = "einzug", name = "Einzug", hexagon = hex,
                gelaendefelder = land.map { GelaendeFeld(it, GelaendeTyp.EBENE) })
            for (ecke in ecken) for (radius in listOf(-2, 0, 1, 2, 3, 5, 9)) {
                assertEquals("Land ${land.size}, Ecke $ecke, Radius $radius",
                    referenz(karte, ecke, radius).toList(), KartenAuswertung.felderImEinzugsgebiet(karte, ecke, radius).toList())
                anfragen++
            }
        }
        println("EINZUG_REFERENZEN anfragen=$anfragen")
    }

    @Test fun grosseKoordinatenUndUeberlaeufeBehaltenDieReferenz() {
        val grenze = (Int.MAX_VALUE / 8 + 1) * 2
        for (zentrum in listOf(KartenEcke(-1_500_000_000, 0), KartenEcke(1_500_000_000, 0),
            KartenEcke(-grenze, 0), KartenEcke(grenze, 0), KartenEcke(0, -grenze), KartenEcke(0, grenze))) {
            val hex = KartenHexagon(zentrum = zentrum, radius = 3)
            val karte = Spielkarte(id = "einzug-verschoben", name = "Verschoben", hexagon = hex,
                gelaendefelder = hex.felder().map { GelaendeFeld(it, GelaendeTyp.WALD) })
            val ecken = karte.gelaendefelder.flatMap { it.position.ecken() }.distinct()
            for (ecke in ecken) for (radius in listOf(0, 1, 2, 3, 5)) {
                assertEquals(referenz(karte, ecke, radius).toList(),
                    KartenAuswertung.felderImEinzugsgebiet(karte, ecke, radius).toList())
            }
        }
        val leer = Spielkarte(id = "einzug-grenze", name = "Grenze", hexagon = KartenHexagon(radius = 3))
        for (ecke in listOf(KartenEcke(Int.MAX_VALUE, 0), KartenEcke(Int.MIN_VALUE, 0),
            KartenEcke(0, Int.MAX_VALUE), KartenEcke(0, Int.MIN_VALUE))) {
            val alt = runCatching { referenz(leer, ecke, 3).toList() }
            val neu = runCatching { KartenAuswertung.felderImEinzugsgebiet(leer, ecke, 3).toList() }
            assertEquals(alt.getOrNull(), neu.getOrNull())
            assertEquals(alt.exceptionOrNull()?.javaClass, neu.exceptionOrNull()?.javaClass)
            assertEquals(alt.exceptionOrNull()?.message, neu.exceptionOrNull()?.message)
        }
    }

    @Test fun grosseKarteVermeidetKantenUndRuecksucheJeNachbar() {
        val hex = KartenHexagon(radius = 58)
        val karte = Spielkarte(id = "einzug-gross", name = "Großer Einzug", hexagon = hex,
            gelaendefelder = hex.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) })
        val ecken = karte.gelaendefelder.flatMap { it.position.ecken() }.distinct()
            .filterIndexed { index, _ -> index % 39 == 0 }.take(256)
        val erwartet = ecken.map { referenz(karte, it, 3).toList() }
        for ((index, ecke) in ecken.withIndex()) {
            assertEquals(erwartet[index], KartenAuswertung.felderImEinzugsgebiet(karte, ecke, 3).toList())
        }
        val mx = ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean
        fun bytes(): Long? = mx?.takeIf { it.isThreadAllocatedMemorySupported && it.isThreadAllocatedMemoryEnabled }
            ?.getThreadAllocatedBytes(Thread.currentThread().id)?.takeIf { it >= 0 }
        fun messen(lauf: Int, direkt: Boolean): Long? {
            val vorher = bytes()
            val start = System.nanoTime()
            val anzahl = ecken.sumOf { ecke ->
                (if (direkt) KartenAuswertung.felderImEinzugsgebiet(karte, ecke, 3) else referenz(karte, ecke, 3)).size
            }
            val ms = (System.nanoTime() - start) / 1e6
            val allokiert = vorher?.let { alt -> bytes()?.minus(alt) }
            assertEquals(erwartet.sumOf { it.size }, anzahl)
            println("EINZUG_LAST lauf=$lauf direkt=$direkt land=${karte.gelaendefelder.size} anfragen=${ecken.size} ms=$ms bytes=$allokiert")
            return allokiert
        }
        repeat(3) { lauf ->
            val alt: Long?
            val neu: Long?
            if (lauf % 2 == 0) { alt = messen(lauf, false); neu = messen(lauf, true) }
            else { neu = messen(lauf, true); alt = messen(lauf, false) }
            if (lauf > 0 && alt != null && neu != null) assertTrue("Kanten-Zwischenobjekte müssen entfallen: $alt / $neu", neu < alt * .75)
        }
    }
}
