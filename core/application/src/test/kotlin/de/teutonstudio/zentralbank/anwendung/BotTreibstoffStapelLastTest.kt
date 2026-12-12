package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class BotTreibstoffStapelLastTest {
    @Test fun zwanzigtausendSchiffeOhneTreibstoffLassenDenBotAnDenMenschenUebergeben() = pruefen(0, false)

    @Test fun zwanzigtausendBezahlbareAberBlockierteSchiffeLassenDenBotAnDenMenschenUebergeben() = pruefen(1, true)

    private fun pruefen(treibstoff: Int, blockiert: Boolean) {
        val bot = SpielerId("bot")
        val mensch = SpielerId("mensch")
        val grund = Spielkarte(id = "bot-ohne-treibstoff", name = "Bot", hexagon = KartenHexagon(radius = 3))
        val start = grund.wasserKanten().first()
        val kueste = grund.copy(gelaendefelder = listOf(GelaendeFeld(angrenzendeFelder(start).first(), GelaendeTyp.EBENE)))
        val ziele = kueste.gelaendefelder.flatMap { it.position.kanten() }.filter {
            sindBenachbarteKanten(start, it) && kueste.istBefahrbar(KriegsEinheitTyp.KRIEGSSCHIFF, it)
        }
        assertTrue(ziele.isNotEmpty())
        val gegner = if (!blockiert) emptyList() else ziele.mapIndexed { index, ziel ->
            KriegsEinheitBelegung("gegner-$index", KriegsEinheitTyp.KRIEGSSCHIFF, mensch, ort = KartenOrt.Kante(ziel))
        }
        val einheiten = List(20000) { KriegsEinheitBelegung("s-$it", KriegsEinheitTyp.KRIEGSSCHIFF, bot, ort = KartenOrt.Kante(start)) } + gegner
        val basis = SpielZustand(spieler = listOf(Spieler(bot, "Bot", steuerung = SpielerSteuerung.BOT,
            rohstoffe = if (treibstoff == 0) emptyMap() else mapOf(Rohstoff.SCHWEROEL to treibstoff)), Spieler(mensch, "Mensch")),
            karte = kueste.copy(
                belegung = KartenBelegung(kriegseinheiten = einheiten)), rundenzähler = 1,
            zugStatus = ZugStatus(1, bot, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
        for (angepasst in listOf(false, true)) {
            val sitzung = SpielSitzung(basis)
            val strategie = BotStrategie()
            var aufrufe = 0
            val koordinator = if (!angepasst) BotKoordinator(sitzung) else BotKoordinator(sitzung, entscheide = { stand, id, aktionen, ausgeschlossen ->
                aufrufe++
                assertFalse(aktionen.any { it is SpielAktion.KriegsEinheitBewegen || it is SpielAktion.KriegsEinheitenBewegen })
                strategie.entscheiden(stand, id, aktionen, ausgeschlossen)
            })
            val dauer = measureNanoTime {
                assertTrue(koordinator.schritt())
            }
            assertFalse(sitzung.botFortschritt.pausiert)
            assertEquals(mensch, sitzung.zustand.aktiverSpieler)
            assertEquals(einheiten.size, sitzung.zustand.karte!!.belegung.kriegseinheiten.size)
            assertEquals(einheiten, basis.karte!!.belegung.kriegseinheiten)
            if (angepasst) assertEquals(1, aufrufe)
            println("BOT_TREIBSTOFF_STAPEL truppen=20000 schweröl=$treibstoff blockiert=$blockiert angepasst=$angepasst dauer_ms=${dauer / 1e6}")
        }
    }
}
