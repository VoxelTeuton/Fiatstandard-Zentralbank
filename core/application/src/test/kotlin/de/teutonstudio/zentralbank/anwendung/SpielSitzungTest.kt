package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spieler
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertSame
import de.teutonstudio.zentralbank.fachlogik.ablauf.SpielAblauf
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import org.junit.Test

class SpielSitzungTest {
    private val anna = SpielerId("Anna")
    private val start = SpielZustand(spieler = listOf(Spieler(anna, "Anna")))

    private fun pruefeRundenWieBisher(sitzung: SpielSitzung) {
        val referenz = SpielAblauf(sitzung.startzustand)
        val staende = sortedMapOf(sitzung.startzustand.rundenzähler to sitzung.startzustand)
        for (ereignis in sitzung.fachEreignisse) {
            val stand = referenz.ereignisAnwenden(ereignis).getOrThrow()
            staende[stand.rundenzähler] = stand
        }
        assertEquals(staende.values.toList(), sitzung.rundenZustaende())
    }

    @Test
    fun rundenSnapshotBleibtBeiLadenUndoRedoUndVerzweigungKorrekt() {
        val sitzung = SpielSitzung(start)
        pruefeRundenWieBisher(sitzung)
        sitzung.aktionenAtomarAnwenden(listOf(
            SpielAktion.ProzugBeginnen(1L),
            SpielAktion.ProzugAbschliessen(1L),
            SpielAktion.ZugBeenden,
        )).getOrThrow()
        pruefeRundenWieBisher(sitzung)
        val vorUndo = sitzung.rundenZustaende()
        val geladen = SpielSitzung(start, sitzung.fachEreignisse)
        assertEquals(vorUndo, geladen.rundenZustaende())
        val anzahl = geladen.fachEreignisse.size
        repeat(anzahl) {
            geladen.rueckgaengig()
            pruefeRundenWieBisher(geladen)
        }
        assertEquals(listOf(start), geladen.rundenZustaende())
        repeat(anzahl) {
            geladen.wiederholen().getOrThrow()
            pruefeRundenWieBisher(geladen)
        }
        assertEquals(vorUndo, geladen.rundenZustaende())
        sitzung.rueckgaengig()
        pruefeRundenWieBisher(sitzung)
        assertEquals(1, vorUndo.last().rundenzähler) // frühere Snapshots bleiben unverändert
        sitzung.wiederholen().getOrThrow()
        pruefeRundenWieBisher(sitzung)
        assertEquals(vorUndo, sitzung.rundenZustaende())
        sitzung.rueckgaengig()
        sitzung.ereignisAnwenden(SpielEreignis.WarenkorbGeaendert(mapOf(Rohstoff.BRETTER to 2))).getOrThrow()
        pruefeRundenWieBisher(sitzung)
        assertTrue(sitzung.wiederholen().isFailure)
        val vorFehler = sitzung.rundenZustaende()
        assertTrue(sitzung.aktionAnwenden(SpielAktion.ProzugAbschliessen(999L)).isFailure)
        assertSame(vorFehler, sitzung.rundenZustaende())
        assertTrue(sitzung.legacyEreignisseAtomarAnwenden(listOf(
            SpielEreignis.WarenkorbGeaendert(emptyMap()),
            SpielEreignis.ProzugBegonnen(999L),
        )).isFailure)
        assertSame(vorFehler, sitzung.rundenZustaende())
    }

    @Test
    fun langeHistorieWirdBeiWiederholtenUiAbfragenNichtErneutRekonstruiert() {
        val ereignisse = List(50_000) { index ->
            SpielEreignis.WarenkorbGeaendert(mapOf(Rohstoff.BRETTER to (index % 9 + 1)))
        }
        val sitzung = SpielSitzung(start, ereignisse)
        val snapshot = sitzung.rundenZustaende()
        val startAbfragen = System.nanoTime()
        repeat(10_000) { assertSame(snapshot, sitzung.rundenZustaende()) }
        println("RUNDEN_LASTTEST: 50000 Ereignisse, 10000 UI-Abfragen ms=${(System.nanoTime() - startAbfragen) / 1e6}")
        pruefeRundenWieBisher(sitzung)
        sitzung.ereignisAnwenden(SpielEreignis.WarenkorbGeaendert(emptyMap())).getOrThrow()
        assertEquals(emptyMap<Rohstoff, Int>(), sitzung.rundenZustaende().last().warenkorb)
        assertEquals(mapOf(Rohstoff.BRETTER to (49_999 % 9 + 1)), snapshot.last().warenkorb)
    }

    @Test
    fun atomareAktionenWerdenVollstaendigOderGarNichtUebernommen() {
        val sitzung = SpielSitzung(start)

        val ergebnis = sitzung.aktionenAtomarAnwenden(
            listOf(
                SpielAktion.ProzugBeginnen(1L),
                SpielAktion.ProzugAbschliessen(999L),
            ),
        )

        assertTrue(ergebnis.isFailure)
        assertEquals(start, sitzung.zustand)
        assertTrue(sitzung.fachEreignisse.isEmpty())
    }

    @Test
    fun gleicherStartzustandUndGleicheAktionenErgebenDenselbenHash() {
        fun ausfuehren(): String {
            val sitzung = SpielSitzung(start)
            sitzung.aktionAnwenden(SpielAktion.ProzugBeginnen(1L)).getOrThrow()
            sitzung.aktionAnwenden(SpielAktion.ProzugAbschliessen(1L)).getOrThrow()
            sitzung.aktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
            return sitzung.zustand.stabilerHash()
        }

        assertEquals(ausfuehren(), ausfuehren())
    }

    @Test
    fun undoUndRedoRekonstruierenAusDemEreignisverlauf() {
        val sitzung = SpielSitzung(start)
        sitzung.aktionAnwenden(SpielAktion.ProzugBeginnen(1L)).getOrThrow()
        val begonnen = sitzung.zustand

        sitzung.rueckgaengig()
        assertEquals(start, sitzung.zustand)
        sitzung.wiederholen().getOrThrow()

        assertEquals(begonnen, sitzung.zustand)
    }

    @Test
    fun rundenZustaendeEnthaltenJeRundeDenLetztenAutoritativenStand() {
        val sitzung = SpielSitzung(start)
        sitzung.aktionAnwenden(SpielAktion.ProzugBeginnen(1L)).getOrThrow()
        sitzung.aktionAnwenden(SpielAktion.ProzugAbschliessen(1L)).getOrThrow()
        sitzung.aktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()

        val verlauf = sitzung.rundenZustaende()

        assertEquals(listOf(0, 1), verlauf.map { it.rundenzähler })
        assertEquals(sitzung.zustand, verlauf.last())
    }
}
