package de.teutonstudio.zentralbank.fachlogik.engine

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class MarktRegressionsTest {
    private val ada = SpielerId("ada")
    private val bruno = SpielerId("bruno")
    private val engine = StandardSpielEngine(automatischenProzugBeginnen = false)
    private val basis = SpielZustand(
        spieler = listOf(
            Spieler(ada, "Ada", geldkonto = Geld.mark(100)),
            Spieler(bruno, "Bruno", rohstoffe = mapOf(Rohstoff.DIESEL to 8)),
        ),
        aktiverSpieler = bruno,
        zugStatus = ZugStatus(1L, bruno, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)),
        warenkorb = mapOf(Rohstoff.DIESEL to 1),
        rundenzähler = 1,
        leitzins = Basispunkte.prozent(2),
    )

    @Test
    fun ersterHandelNachRundenwechselSetztPreisOhneRueckwirkendeInflation() {
        val zweiteRunde = spiele(basis, SpielAktion.ZugBeenden)
        assertFalse(Rohstoff.DIESEL in zweiteRunde.marktpreise)
        val mitNullEintrag = zweiteRunde.copy(marktpreise = mapOf(Rohstoff.DIESEL to Geld.NULL))
        for (start in listOf(zweiteRunde, mitNullEintrag)) {
            val gekauft = kaufeDiesel(start)
            assertEquals(Geld.mark(8), gekauft.marktpreise[Rohstoff.DIESEL])
            assertTrue(gekauft.rundenStartMarktpreise.isEmpty())
            val dritteRunde = rundeBeenden(gekauft)
            assertNull(dritteRunde.rundenwerte.last().preisinflation)
            assertEquals(Geld.mark(8), dritteRunde.rundenStartMarktpreise[Rohstoff.DIESEL])
        }
    }

    @Test
    fun vergleichskorbAendertWederInflationNochLeitzins() {
        val dritteRunde = rundeBeenden(kaufeDiesel(spiele(basis, SpielAktion.ZugBeenden)))
        val gehandelt = spiele(dritteRunde, SpielAktion.RohstoffHandeln(ada, bruno, Rohstoff.DIESEL, 1, Geld.mark(10)))
        val erwartet = rundeBeenden(gehandelt).rundenwerte.last()
        for (vergleich in listOf(emptyMap(), mapOf(Rohstoff.NAHRUNG to 5))) {
            val geaendert = spiele(gehandelt, SpielAktion.WarenkorbAendern(vergleich))
            assertEquals(vergleich, geaendert.warenkorb)
            assertEquals(basis.inflationsWarenkorb, geaendert.inflationsWarenkorb)
            assertEquals(erwartet, rundeBeenden(geaendert).rundenwerte.last())
        }
        assertEquals(Basispunkte.prozent(25), erwartet.preisinflation)
        assertEquals(Basispunkte.prozent(4), erwartet.leitzins)
    }

    private fun kaufeDiesel(start: SpielZustand): SpielZustand {
        val angebot = spiele(start, SpielAktion.HandelsangebotErstellen(
            bruno, ada, angeboteneRohstoffe = mapOf(Rohstoff.DIESEL to 4), geforderterGeldbetrag = Geld.mark(32),
        ))
        return spiele(angebot, SpielAktion.HandelsangebotAnnehmen(ada, angebot.handelsAngebote.single().id))
    }

    private fun rundeBeenden(start: SpielZustand): SpielZustand {
        var stand = start
        while (stand.rundenzähler == start.rundenzähler) {
            val zug = requireNotNull(stand.zugStatus)
            stand = spiele(stand, SpielAktion.ProzugBeginnen(zug.zugId))
            stand = spiele(stand, SpielAktion.ProzugAbschliessen(zug.zugId))
            stand = spiele(stand, SpielAktion.ZugBeenden)
        }
        return stand
    }

    private fun spiele(zustand: SpielZustand, aktion: SpielAktion) =
        engine.anwenden(zustand, aktion).getOrThrow().zustand
}
