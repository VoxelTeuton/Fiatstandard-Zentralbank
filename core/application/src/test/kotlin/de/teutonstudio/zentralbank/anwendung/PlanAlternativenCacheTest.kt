package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.*
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.*
import java.util.concurrent.atomic.*

class PlanAlternativenCacheTest {
    private val anna = SpielerId("Anna")
    private val bert = SpielerId("Bert")
    private val standard = StandardSpielEngine(automatischenProzugBeginnen = false)
    private val basis = SpielZustand(spieler = listOf(
        Spieler(anna, "Anna", geldkonto = Geld.mark(100000), rohstoffe = mapOf(Rohstoff.BRETTER to 100000)),
        Spieler(bert, "Bert", geldkonto = Geld.mark(100000), rohstoffe = mapOf(Rohstoff.BRETTER to 100000))),
        marktpreise = mapOf(Rohstoff.BRETTER to Geld.mark(1)),
        zugStatus = ZugStatus(1, anna, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
    private fun kaufen(menge: Int = 1) = SpielAktion.RohstoffHandeln(anna, bert, Rohstoff.BRETTER, menge, Geld.mark(1))
    private fun plan() = PhasenPlan(anna, 1, ZugPhase.Epizug, 0, List(1000) { index ->
        PlanEintrag("p$index", if (index % 2 == 0) kaufen() else kaufen().copy(kaeufer = bert, verkaeufer = anna))
    })
    private fun kandidaten(zustand: SpielZustand): List<SpielAktion> = List(2000) { index ->
        kaufen(zustand.spieler.first().rohstoffe.getValue(Rohstoff.BRETTER) + index)
    }

    private inner class ZaehlEngine : SpielEngine by standard {
        val anwendungen = AtomicInteger()
        val auswahl = AtomicInteger()
        val tor = AtomicReference<Tor?>()
        override fun anwenden(zustand: SpielZustand, aktion: SpielAktion): Result<SpielSchrittErgebnis> {
            anwendungen.incrementAndGet()
            return standard.anwenden(zustand, aktion)
        }
        override fun erlaubteAktionen(zustand: SpielZustand, spieler: SpielerId): List<SpielAktion> {
            auswahl.incrementAndGet()
            tor.getAndSet(null)?.let { it.begonnen.countDown(); check(it.freigabe.await(5, TimeUnit.SECONDS)) }
            return kandidaten(zustand)
        }
    }
    private class Tor { val begonnen = CountDownLatch(1); val freigabe = CountDownLatch(1) }

    @Test fun hundertEditorAbfragenWertenDenTausendschrittePraefixNurEinmalAus() {
        val engine = ZaehlEngine()
        val plan = plan()
        val sitzung = SpielSitzung(basis, engine = engine, planungen = mapOf(anna.wert to plan))
        engine.anwendungen.set(0)
        val erwartet = kandidaten(PhasenPlanAuswertung.auswerten(basis, plan.copy(eintraege = plan.eintraege.dropLast(1)), standard).vorschau)
        val start = System.nanoTime()
        val erste = sitzung.planAlternativen(anna, "p999")
        repeat(100) { assertSame(erste, sitzung.planAlternativen(anna, "p999")) }
        assertEquals(erwartet, erste)
        assertEquals(2000, erste.size)
        assertEquals(999, engine.anwendungen.get())
        assertEquals(1, engine.auswahl.get())
        println("PLAN_ALTERNATIVEN_LASTTEST schritte=1000 alternativen=2000 warm_abfragen=100 engine_schritte=${engine.anwendungen.get()} dauer_ms=${(System.nanoTime() - start) / 1e6}")
    }

    @Test fun echteStandardAlternativenBleibenNachAenderungBasiswechselUndoUndRedoKorrekt() {
        val anleihe = Anleihe(AnleiheId("a1"), anna, Geld.mark(10), 0, 3)
        val start = basis.copy(anleihen = mapOf(anleihe.id to anleihe), bankAnleihen = listOf(anleihe.id))
        val plan = plan().copy(eintraege = plan().eintraege.dropLast(1) + PlanEintrag("p999",
            SpielAktion.AnleiheFreiwilligZurueckkaufen(anna, anleihe.id, Geld.mark(10))))
        val sitzung = SpielSitzung(start, planungen = mapOf(anna.wert to plan))
        fun pruefen(): List<SpielAktion> {
            val aktuell = requireNotNull(sitzung.planFuer(anna))
            val index = aktuell.eintraege.indexOfFirst { it.id == "p999" }
            val prefix = PhasenPlanAuswertung.auswerten(sitzung.zustand, aktuell.copy(eintraege = aktuell.eintraege.take(index)), standard).vorschau
            val erwartet = standard.erlaubteAktionen(prefix, anna).filter { it is SpielAktion.AnleiheFreiwilligZurueckkaufen }
            val erhalten = sitzung.planAlternativen(anna, "p999")
            assertEquals(erwartet, erhalten)
            assertFalse(erhalten.isEmpty())
            return erhalten
        }
        val alt = pruefen()
        sitzung.planEintragAendern(anna, "p0", kaufen(3)).getOrThrow()
        assertNotSame(alt, pruefen())
        sitzung.ereignisAnwenden(SpielEreignis.WarenkorbGeaendert(mapOf(Rohstoff.BRETTER to 7))).getOrThrow()
        pruefen()
        sitzung.rueckgaengig(); pruefen()
        sitzung.wiederholen().getOrThrow(); pruefen()
        assertTrue(sitzung.planAlternativen(bert, "p999").isEmpty())
        assertTrue(sitzung.planAlternativen(anna, "fehlt").isEmpty())
        sitzung.planZuruecksetzen(anna).getOrThrow()
        assertTrue(sitzung.planAlternativen(anna, "p999").isEmpty())
    }

    @Test fun alterHintergrundAuftragBlockiertKeinePlanAenderungUndErsetztKeinenFrischenCache() {
        val engine = ZaehlEngine()
        val sitzung = SpielSitzung(basis, engine = engine, planungen = mapOf(anna.wert to plan()))
        val tor = Tor()
        engine.tor.set(tor)
        val pool = Executors.newFixedThreadPool(2)
        try {
            val alt = pool.submit<List<SpielAktion>> { sitzung.planAlternativen(anna, "p999") }
            assertTrue(tor.begonnen.await(5, TimeUnit.SECONDS))
            pool.submit { sitzung.planEintragAendern(anna, "p0", kaufen(3)).getOrThrow() }.get(5, TimeUnit.SECONDS)
            val frisch = pool.submit<List<SpielAktion>> { sitzung.planAlternativen(anna, "p999") }.get(5, TimeUnit.SECONDS)
            tor.freigabe.countDown()
            assertNotEquals(frisch, alt.get(5, TimeUnit.SECONDS))
            val anzahl = engine.auswahl.get()
            assertSame(frisch, sitzung.planAlternativen(anna, "p999"))
            assertEquals(anzahl, engine.auswahl.get())
        } finally { tor.freigabe.countDown(); pool.shutdownNow() }
    }
}
