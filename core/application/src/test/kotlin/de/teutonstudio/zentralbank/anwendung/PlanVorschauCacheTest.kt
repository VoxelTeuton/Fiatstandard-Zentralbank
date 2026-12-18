package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.*
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.*
import org.junit.Assert.*
import org.junit.Test

class PlanVorschauCacheTest {
    private val anna = SpielerId("Anna")
    private val bert = SpielerId("Bert")
    private val basis = SpielZustand(
        spieler = listOf(Spieler(anna, "Anna", geldkonto = Geld.mark(100000), rohstoffe = mapOf(Rohstoff.BRETTER to 100000)),
            Spieler(bert, "Bert", geldkonto = Geld.mark(100000), rohstoffe = mapOf(Rohstoff.BRETTER to 100000))),
        zugStatus = ZugStatus(1, anna, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)),
    )
    private val standard = StandardSpielEngine(automatischenProzugBeginnen = false)
    private fun kaufen(menge: Int = 1) = SpielAktion.RohstoffHandeln(anna, bert, Rohstoff.BRETTER, menge, Geld.mark(1))

    @Test
    fun zehntausendUiAbfragenWertenTausendSchritteNurEinmalAus() {
        var anwendungen = 0
        val engine = object : SpielEngine by standard {
            override fun anwenden(zustand: SpielZustand, aktion: SpielAktion): Result<SpielSchrittErgebnis> {
                anwendungen++
                return standard.anwenden(zustand, aktion)
            }
        }
        val plan = PhasenPlan(anna, 1, ZugPhase.Epizug, 0, List(1000) { i ->
            PlanEintrag("p$i", if (i % 2 == 0) kaufen() else kaufen().copy(kaeufer = bert, verkaeufer = anna))
        })
        val sitzung = SpielSitzung(basis, engine = engine, planungen = mapOf(anna.wert to plan))
        val snapshot = sitzung.planAuswertung(anna)
        assertEquals(1000, anwendungen)
        val start = System.nanoTime()
        repeat(10000) {
            assertSame(snapshot, sitzung.planAuswertung(anna))
            assertSame(snapshot?.vorschau, sitzung.vorschauZustand)
        }
        println("PLAN_LASTTEST: 1000 Schritte, 10000 UI-Abfragen ms=${(System.nanoTime() - start) / 1e6}")
        assertEquals(1000, anwendungen)
        sitzung.planungsAktionAnwenden(kaufen(3)).getOrThrow()
        assertEquals(2001, anwendungen) // Prüfung und Veröffentlichung nutzen dieselbe Auswertung.
        assertEquals(100003, sitzung.vorschauZustand.spieler.first().rohstoffe[Rohstoff.BRETTER])
        assertEquals(100000, snapshot?.vorschau?.spieler?.first()?.rohstoffe?.get(Rohstoff.BRETTER))
    }

    @Test
    fun bearbeitenAblehnenBasiswechselUndoRedoUndZuruecksetzenLiefernFrischeVorschau() {
        val sitzung = SpielSitzung(basis)
        fun pruefe() {
            val plan = requireNotNull(sitzung.planFuer(anna))
            val referenz = PhasenPlanAuswertung.auswerten(sitzung.zustand, plan, standard)
            assertEquals(referenz, sitzung.planAuswertung(anna))
            assertEquals(referenz.vorschau, sitzung.vorschauZustand)
        }
        sitzung.planungsAktionAnwenden(kaufen(3)).getOrThrow()
        val alt = requireNotNull(sitzung.planAuswertung(anna))
        val id = requireNotNull(sitzung.planFuer(anna)).eintraege.single().id
        sitzung.planEintragAendern(anna, id, kaufen(2)).getOrThrow()
        pruefe()
        assertEquals(100003, alt.vorschau.spieler.first().rohstoffe[Rohstoff.BRETTER])
        assertEquals(100002, sitzung.vorschauZustand.spieler.first().rohstoffe[Rohstoff.BRETTER])
        assertTrue(sitzung.planungsAktionAnwenden(kaufen(Int.MAX_VALUE)).isFailure)
        pruefe()
        sitzung.ereignisAnwenden(SpielEreignis.WarenkorbGeaendert(mapOf(Rohstoff.BRETTER to 7))).getOrThrow()
        pruefe()
        assertEquals(mapOf(Rohstoff.BRETTER to 7), sitzung.vorschauZustand.warenkorb)
        sitzung.rueckgaengig()
        pruefe()
        assertEquals(basis.warenkorb, sitzung.vorschauZustand.warenkorb)
        sitzung.wiederholen().getOrThrow()
        pruefe()
        val geladen = SpielSitzung(basis, sitzung.fachEreignisse, planungen = sitzung.planungen)
        assertEquals(sitzung.vorschauZustand, geladen.vorschauZustand)
        sitzung.planZuruecksetzen(anna).getOrThrow()
        pruefe()
        assertEquals(sitzung.zustand, sitzung.vorschauZustand)
    }
}
