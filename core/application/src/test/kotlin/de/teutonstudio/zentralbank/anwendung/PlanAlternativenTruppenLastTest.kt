package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class PlanAlternativenTruppenLastTest {
    @Test fun fahrtalternativenBehaltenDieImPlanAusgewaehltenSchiffe() {
        val anna = SpielerId("anna")
        val wasser = Spielkarte(id = "plan-flotte", name = "Plan", hexagon = KartenHexagon(radius = 3))
        val start = KartenKante.zwischen(KartenEcke(0, 0), KartenEcke(2, 0))
        val flotte = List(20_000) { KriegsEinheitBelegung("s-$it", KriegsEinheitTyp.KRIEGSSCHIFF, anna,
            ort = KartenOrt.Kante(start)) }
        val basis = SpielZustand(spieler = listOf(Spieler(anna, "Anna", rohstoffe = mapOf(Rohstoff.SCHWEROEL to 1))),
            karte = wasser.copy(belegung = KartenBelegung(kriegseinheiten = flotte)), rundenzähler = 1,
            zugStatus = ZugStatus(1, anna, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
        val ziele = wasser.wasserKanten().filter { sindBenachbarteKanten(start, it) }
        assertEquals(10, ziele.size)
        val ids = flotte.filterIndexed { index, _ -> index % 2 == 1 }.map { it.id }.sorted()
        val ersteFahrt = SpielAktion.KriegsEinheitenBewegen(anna, ids, ziele.first())
        val plan = PhasenPlan(anna, 1, ZugPhase.Epizug, 0, listOf(PlanEintrag("fahrt", ersteFahrt)))
        val sitzung = SpielSitzung(basis, planungen = mapOf(anna.wert to plan))
        val alternativen = sitzung.planAlternativen(anna, "fahrt")
        assertEquals(ziele.map { ersteFahrt.copy(naechsteKante = it) }.toSet(), alternativen.toSet())
        val neueFahrt = ersteFahrt.copy(naechsteKante = ziele.last())
        sitzung.planEintragAendern(anna, "fahrt", neueFahrt).getOrThrow()
        val ausgewaehlt = ids.toSet()
        assertTrue(sitzung.vorschauZustand.karte!!.belegung.kriegseinheiten.all {
            it.position == if (it.id in ausgewaehlt) neueFahrt.naechsteKante else start
        })
    }

    @Test fun finanzAlternativenErzeugenBeiZehntausendEigenenTruppenKeineGruppenteilmengen() {
        val anna = SpielerId("anna")
        val bert = SpielerId("bert")
        val grund = Spielkarte(id = "plan-stapel", name = "Plan", hexagon = KartenHexagon(radius = 3))
        val position = grund.wasserKanten().first()
        // An der Küste gibt es auch im bisherigen globalen Kandidatenraum
        // Bewegungsziele. Der Test darf nicht über eine leere Zielmenge abkürzen.
        val land = listOf(GelaendeFeld(angrenzendeFelder(position).first(), GelaendeTyp.EBENE))
        val einheiten = List(20000) { i -> KriegsEinheitBelegung("e-$i", KriegsEinheitTyp.KRIEGSSCHIFF,
            if (i < 10000) anna else bert, ort = KartenOrt.Kante(position)) }
        val karte = grund.copy(gelaendefelder = land, belegung = KartenBelegung(kriegseinheiten = einheiten))
        val anleihe = Anleihe(AnleiheId("a1"), anna, Geld.mark(10), 0, 3)
        val basis = SpielZustand(spieler = listOf(Spieler(anna, "Anna", geldkonto = Geld.mark(1000),
            rohstoffe = mapOf(Rohstoff.SCHWEROEL to 10)), Spieler(bert, "Bert")), karte = karte,
            anleihen = mapOf(anleihe.id to anleihe), bankAnleihen = listOf(anleihe.id), rundenzähler = 1,
            zugStatus = ZugStatus(1, anna, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
        val aktion = SpielAktion.AnleiheFreiwilligZurueckkaufen(anna, anleihe.id, anleihe.nennwert)
        val plan = PhasenPlan(anna, 1, ZugPhase.Epizug, 0, listOf(PlanEintrag("rueckkauf", aktion)))
        val sitzung = SpielSitzung(basis, planungen = mapOf(anna.wert to plan))
        lateinit var alternativen: List<SpielAktion>
        val dauer = measureNanoTime { alternativen = sitzung.planAlternativen(anna, "rueckkauf") }
        assertEquals(listOf(aktion), alternativen)
        repeat(100) { assertSame(alternativen, sitzung.planAlternativen(anna, "rueckkauf")) }
        assertEquals(20000, sitzung.zustand.karte!!.belegung.kriegseinheiten.size)
        assertEquals(plan, sitzung.planFuer(anna))
        println("PLAN_ALTERNATIVEN_TRUPPEN einheiten=20000 eigener_stapel=10000 alternativen=${alternativen.size} dauer_ms=${dauer / 1e6}")
    }
}
