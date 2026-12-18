package de.teutonstudio.zentralbank.datenbank

import de.teutonstudio.zentralbank.anwendung.BotKoordinator
import de.teutonstudio.zentralbank.anwendung.SpielSitzung
import de.teutonstudio.zentralbank.anwendung.SpielerArbeitsbereichDatensatz
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerSteuerung
import de.teutonstudio.zentralbank.fachlogik.modell.Spieler as FachSpieler
import org.junit.Assert.*
import org.junit.Test

class SpielstandSicherungTest {
    @Test
    fun grosseHistorieUndUebersichtBleibenAnDerGesichertenRevision() {
        val sitzung = SpielSitzung(SpielZustand(
            spieler = listOf(FachSpieler(SpielerId("Anna"), "Anna")), rundenzähler = 999),
            List(50000) { SpielEreignis.WarenkorbGeaendert(mapOf(Rohstoff.BRETTER to (it % 9 + 1))) })
        val stand = sitzung.zustand
        val sicherung = sitzung.sicherungsSnapshot(42, emptyMap())
        assertEquals(50000, sicherung.spielstand.ereignisse.size)
        assertEquals(stand, sicherung.spielstand.aktuellerZustand())
        assertEquals(sicherung.spielstand.zuUebersicht(), sicherung.uebersicht)
        sitzung.ereignisAnwenden(SpielEreignis.WarenkorbGeaendert(mapOf(Rohstoff.NAHRUNG to 7))).getOrThrow()
        assertEquals(stand, sicherung.spielstand.aktuellerZustand())
        assertEquals(50000, sicherung.spielstand.ereignisse.size)
        val neu = sitzung.sicherungsSnapshot(42, emptyMap())
        assertEquals(50001, neu.spielstand.ereignisse.size)
        assertEquals(mapOf(Rohstoff.NAHRUNG to 7), neu.spielstand.aktuellerZustand().warenkorb)
    }

    @Test
    fun spaetereArbeitsbereicheUndBotPauseVeraendernKeinenVorherigenSnapshot() {
        val mensch = SpielSitzung(SpielZustand(spieler = listOf(FachSpieler(SpielerId("Anna"), "Anna"))))
        val bereiche = mutableMapOf("Anna" to SpielerArbeitsbereichDatensatz(revision = 1))
        val vorher = mensch.sicherungsSnapshot(7, bereiche)
        bereiche["Anna"] = SpielerArbeitsbereichDatensatz(revision = 2)
        assertEquals(1L, vorher.spielstand.arbeitsbereiche.getValue("Anna").revision)
        val bot = SpielSitzung(SpielZustand(spieler = listOf(FachSpieler(SpielerId("Bot"), "Bot", steuerung = SpielerSteuerung.BOT))))
        val bots = BotKoordinator(bot)
        bots.pause(true)
        val pausiert = bot.sicherungsSnapshot(8, bereiche)
        bots.pause(false)
        assertTrue(pausiert.spielstand.sitzung().botFortschritt.pausiert)
        assertFalse(bot.sicherungsSnapshot(8, bereiche).spielstand.sitzung().botFortschritt.pausiert)
    }
}
