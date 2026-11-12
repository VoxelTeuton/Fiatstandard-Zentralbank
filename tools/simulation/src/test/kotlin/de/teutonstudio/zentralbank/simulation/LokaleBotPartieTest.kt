package de.teutonstudio.zentralbank.simulation

import de.teutonstudio.zentralbank.anwendung.*
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class LokaleBotPartieTest {
    @Test fun botsPlatzierenInRundeNullUndUebergebenAnEinenMenschen() {
        for (anzahl in listOf(3, 7)) {
            val start = SzenarioKatalog.szenario("generiert-startaufstellung-$anzahl").startzustand(42)
            val letzter = start.spieler.last().id
            val sitzung = SpielSitzung(start.copy(spieler = start.spieler.mapIndexed { index, p ->
                p.copy(steuerung = if (p.id == letzter) SpielerSteuerung.MENSCH else SpielerSteuerung.BOT,
                    botProfil = BotProfil.entries[index % 3])
            }))
            val bots = BotKoordinator(sitzung)
            var schritte = 0
            while (bots.schritt() && schritte++ < 32) { }
            assertFalse(sitzung.botFortschritt.meldung, sitzung.botFortschritt.pausiert)
            assertEquals(letzter, sitzung.zustand.aktiverSpieler)
            assertEquals(anzahl - 1, sitzung.zustand.karte!!.belegung.ecken.size)
            assertTrue(sitzung.zustand.spieler.last().steuerung == SpielerSteuerung.MENSCH)
        }
    }
    @Test fun dreiProfileVerwendenDieGemeinsamePolicyAuchInKriegsszenarien() {
        for (profil in BotProfil.entries) {
            val s = SzenarioKatalog.szenario("generiert-vollstaendig-3").startzustand(42)
            val id = s.aktiverSpieler!!
            val sitzung = SpielSitzung(s.copy(spieler = s.spieler.map { p ->
                if (p.id == id) p.copy(steuerung = SpielerSteuerung.BOT, botProfil = profil) else p
            }))
            val bots = BotKoordinator(sitzung)
            var schritte = 0
            while (sitzung.zustand.aktiverSpieler == id && bots.schritt() && schritte++ < 70) { }
            assertFalse(sitzung.botFortschritt.meldung, sitzung.botFortschritt.pausiert)
            assertTrue(sitzung.fachEreignisse.isNotEmpty())
            val geladen = sitzung.alsGespeichertesSpiel(1).sitzung()
            assertEquals(sitzung.zustand, geladen.zustand)
        }
    }
    @Test fun nurBotsKoennenDieStartaufstellungOhneMenschlichenPlatzAbschliessen() {
        for (anzahl in listOf(3, 7)) {
            val basis = SzenarioKatalog.szenario("generiert-startaufstellung-$anzahl").startzustand(42)
            val sitzung = SpielSitzung(basis.copy(spieler = basis.spieler.map {
                it.copy(steuerung = SpielerSteuerung.BOT)
            }))
            val bots = BotKoordinator(sitzung)
            var schritte = 0
            while (sitzung.zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL && schritte++ < anzahl * 2) {
                assertTrue(sitzung.botFortschritt.meldung, bots.schritt())
            }
            assertEquals(Spielabschnitt.REGULAER, sitzung.zustand.spielabschnitt)
            assertEquals(anzahl, sitzung.zustand.karte!!.belegung.ecken.size)
            assertFalse(sitzung.botFortschritt.pausiert)
        }
    }

}
