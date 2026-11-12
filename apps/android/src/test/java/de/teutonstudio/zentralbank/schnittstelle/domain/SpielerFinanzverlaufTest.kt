package de.teutonstudio.zentralbank.schnittstelle.domain

import de.teutonstudio.zentralbank.daten.zuordnung.zuSpielZustand
import de.teutonstudio.zentralbank.datenbank.TestSpiel
import de.teutonstudio.zentralbank.fachlogik.modell.Anleihe
import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheId
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spieler
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.KontoId
import org.junit.Assert.assertEquals
import org.junit.Test

class SpielerFinanzverlaufTest {
    @Test
    fun geldDiagrammBehaeltFachwerteUndLegacyProjektionOhneSachwertsuche() {
        val fach = listOf(
            SpielZustand(spieler = listOf(Spieler(SpielerId("A"), "A", geldkonto = Geld.mark(100)))),
            SpielZustand(spieler = listOf(Spieler(SpielerId("A"), "A", geldkonto = Geld.mark(250))), rundenzähler = 1),
        )
        assertEquals(fach.zuSpielerFinanzverlaufMitLegacyFallback(TestSpiel).map { it.geld },
            fach.zuSpielerGeldverlaufMitLegacyFallback(TestSpiel))
        val legacy = listOf(TestSpiel.zuSpielZustand())
        assertEquals(legacy.zuSpielerFinanzverlaufMitLegacyFallback(TestSpiel).map { it.geld },
            legacy.zuSpielerGeldverlaufMitLegacyFallback(TestSpiel))
        assertEquals(TestSpiel.letzteSchuldenProjektionsrunde + 1,
            legacy.zuSpielerGeldverlaufMitLegacyFallback(TestSpiel).size)
    }

    @Test
    fun grosserVerlaufEntsprichtBisherigerSchuldenberechnung() {
        val spieler = List(7) { Spieler(SpielerId("S$it"), "Spieler $it") }
        val anleihen = List(10_000) { index ->
            Anleihe(
                AnleiheId("A$index"), spieler[index % 7].id,
                Geld.mark((100 + index % 100).toLong()), 375, 12,
                geleisteteZinszahlungen = index % 13,
            )
        }
        val zustand = SpielZustand(
            spieler = spieler,
            anleihen = anleihen.associateBy { it.id },
            bankAnleihen = anleihen.filterIndexed { index, _ -> index % 2 == 0 }.map { it.id },
        )
        val startReferenz = System.nanoTime()
        val erwartet = spieler.associate { s ->
            val eigene = anleihen.filter { it.emittent == s.id }
            fun schuld(liste: List<Anleihe>) = liste.fold(Geld.NULL) { summe, a ->
                summe + a.nennwert + AnleihenAuswertung.zinszahlung(a) *
                    (a.laufzeitRunden - a.geleisteteZinszahlungen).coerceAtLeast(0)
            }
            s.id to (schuld(eigene) to schuld(eigene.filter {
                AnleihenAuswertung.besitzer(zustand, it.id) == KontoId.Bank
            }))
        }
        val referenzNanos = System.nanoTime() - startReferenz
        val start = System.nanoTime()
        val verlauf = List(100) { zustand.copy(rundenzähler = it) }.zuSpielerFinanzverlauf()
        val optimiertNanos = System.nanoTime() - start
        verlauf.forEachIndexed { runde, stand ->
            assertEquals(runde, stand.runde)
            erwartet.forEach { (id, schuld) ->
                assertEquals(schuld.first, stand.schulden.getValue(id))
                assertEquals(schuld.second, stand.bankschulden.getValue(id))
            }
        }
        println("FINANZ_LASTTEST: 7 Spieler, 10000 Anleihen, Referenz/eine Runde ms=${referenzNanos / 1e6}, optimiert/100 Runden ms=${optimiertNanos / 1e6}")
    }

    @Test
    fun verwendetDomainGeldUndOffeneBankschuldStattLegacyTabellen() {
        val anna = SpielerId("Anna")
        val anleiheId = AnleiheId("A-1")
        val zustand = SpielZustand(
            spieler = listOf(Spieler(anna, "Anna", geldkonto = Geld.mark(275))),
            anleihen = mapOf(
                anleiheId to Anleihe(
                    id = anleiheId,
                    emittent = anna,
                    nennwert = Geld.mark(100),
                    zinsBasispunkte = 500,
                    laufzeitRunden = 3,
                    geleisteteZinszahlungen = 1,
                ),
            ),
            bankAnleihen = listOf(anleiheId),
            rundenzähler = 2,
        )

        val stand = listOf(zustand).zuSpielerFinanzverlauf().single()

        assertEquals(275.0, stand.geld.getValue(anna).zuDiagrammMark(), 0.0)
        assertEquals(110.0, stand.schulden.getValue(anna).zuDiagrammMark(), 0.0)
        assertEquals(110.0, stand.bankschulden.getValue(anna).zuDiagrammMark(), 0.0)
    }

    @Test
    fun verwendetBeimTestspielDieVollstaendigenLegacyRunden() {
        val verlauf = listOf(TestSpiel.zuSpielZustand())
            .zuSpielerFinanzverlaufMitLegacyFallback(TestSpiel)

        assertEquals(
            maxOf(TestSpiel.aktuelleRunde, TestSpiel.letzteSchuldenProjektionsrunde + 1),
            verlauf.size,
        )
        assertEquals(TestSpiel.spielerStringListe.toSet(), verlauf.first().geld.keys.map { it.wert }.toSet())
        assertEquals(TestSpiel.letzteSchuldenProjektionsrunde, verlauf.last().runde)
    }
}
