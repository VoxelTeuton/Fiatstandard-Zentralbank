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
    fun ungepreisteWarenVerhindernWederWarenkorbrateNochZinsanpassung() {
        val preise = mapOf(Rohstoff.DIESEL to Geld.mark(8))
        val start = basis.copy(rundenzähler = 3,
            inflationsWarenkorb = mapOf(Rohstoff.DIESEL to 2, Rohstoff.BRETTER to 5),
            marktpreise = preise, rundenStartMarktpreise = preise,
            marktpreisBeobachtungen = mapOf(Rohstoff.DIESEL to listOf(Geld.mark(10))))
        val werte = de.teutonstudio.zentralbank.fachlogik.auswertung.RundenAuswertung.naechsteRundenwerte(start)
        assertEquals(Basispunkte.prozent(25), werte.preisinflation)
        assertEquals(Basispunkte.prozent(4), werte.leitzins)
    }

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
            assertEquals(Basispunkte.NULL, dritteRunde.rundenwerte.last().preisinflation)
            assertEquals(Geld.mark(8), dritteRunde.rundenStartMarktpreise[Rohstoff.DIESEL])
        }
    }

    @Test
    fun zwischenpreiseFolgenDenAbgeschlossenenZuegenBisZumRundenwechsel() {
        val start = basis.copy(
            spieler = basis.spieler + Spieler(SpielerId("clara"), "Clara"),
            rundenzähler = 3, aktiverSpieler = ada,
            zugStatus = basis.zugStatus!!.copy(spieler = ada),
            marktpreise = mapOf(Rohstoff.DIESEL to Geld.mark(8)),
            rundenStartMarktpreise = mapOf(Rohstoff.DIESEL to Geld.mark(8)),
        )
        fun handel(s: SpielZustand, preis: Long) = spiele(s,
            SpielAktion.RohstoffHandeln(ada, bruno, Rohstoff.DIESEL, 1, Geld.mark(preis)))
        fun epizug(s: SpielZustand): SpielZustand {
            val id = s.zugStatus!!.zugId
            return spiele(spiele(s, SpielAktion.ProzugBeginnen(id)), SpielAktion.ProzugAbschliessen(id))
        }
        val erster = spiele(handel(start, 10), SpielAktion.ZugBeenden)
        val zweiter = spiele(handel(epizug(erster), 14), SpielAktion.ZugBeenden)
        assertEquals(listOf(Geld.mark(10), Geld.mark(12)), zweiter.preisHistorie.map {
            it.zwischenpreise?.get(Rohstoff.DIESEL)
        })
        assertTrue(zweiter.preisHistorie.all { it.marktpreise == start.marktpreise })
        assertEquals(start.leitzins, zweiter.leitzins)
        assertTrue(zweiter.rundenwerte.isEmpty())
        val ende = spiele(epizug(zweiter), SpielAktion.ZugBeenden)
        assertNull(ende.preisHistorie.last().zwischenpreise)
        assertEquals(Geld.mark(12), ende.rundenwerte.single().marktpreise[Rohstoff.DIESEL])
        assertEquals(Basispunkte.prozent(50), ende.rundenwerte.single().preisinflation)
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
