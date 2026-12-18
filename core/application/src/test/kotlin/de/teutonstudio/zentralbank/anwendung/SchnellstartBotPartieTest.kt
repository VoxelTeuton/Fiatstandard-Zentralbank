package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.ZustandsInvarianten
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.start.erstelleSchnellspiel
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class SchnellstartBotPartieTest(private val seed: Long) {
    companion object {
        @JvmStatic @Parameterized.Parameters(name = "Seed {0}")
        fun seeds(): List<Array<Long>> = (0L..9L).map { arrayOf(it) }
    }

    @Test fun botsWartenAufDenMenschlichenStartplatz() {
        val start = erstelleSchnellspiel(seed)
        val sitzung = SpielSitzung(start)
        assertFalse(BotKoordinator(sitzung).schritt())
        assertEquals(start, sitzung.zustand)
        assertFalse(sitzung.botFortschritt.pausiert)
    }

    @Test fun nachMenschlichemAufbauSpielenDieBotsBisZumNaechstenMenschenzug() {
        val start = erstelleSchnellspiel(seed)
        val mensch = start.spieler.first()
        val probe = start.copy(spieler = start.spieler.map {
            if (it.id == mensch.id) it.copy(steuerung = SpielerSteuerung.BOT) else it
        })
        val vorbereiten = SpielSitzung(probe)
        val helfer = BotKoordinator(vorbereiten)
        var schritte = 0
        while (vorbereiten.zustand.aktiverSpieler == mensch.id && schritte++ < 20) {
            assertTrue(vorbereiten.botFortschritt.meldung, helfer.schritt())
        }
        val gemischt = vorbereiten.zustand.copy(spieler = vorbereiten.zustand.spieler.map {
            if (it.id == mensch.id) it.copy(steuerung = SpielerSteuerung.MENSCH) else it
        })
        val sitzung = SpielSitzung(gemischt)
        val bots = BotKoordinator(sitzung)
        schritte = 0
        while (sitzung.zustand.aktiverSpieler != mensch.id && schritte++ < 150) {
            assertTrue(sitzung.botFortschritt.meldung, bots.schritt())
        }
        assertEquals(Spielabschnitt.REGULAER, sitzung.zustand.spielabschnitt)
        assertEquals(mensch.id, sitzung.zustand.aktiverSpieler)
        assertFalse(sitzung.botFortschritt.pausiert)
        val vorher = sitzung.zustand
        assertFalse(bots.schritt())
        assertEquals(vorher, sitzung.zustand)
    }

    @Test fun zufaelligeSchnellstartsWerdenAufgebautUndWeitergespielt() {
        // Der menschliche Platz erhält nur im Test dieselbe Policy, damit komplette
        // Runden ohne UI-Eingaben durchlaufen. Einrichtung und Gegner bleiben identisch.
        run {
            val start = erstelleSchnellspiel(seed).let { s -> s.copy(spieler = s.spieler.map {
                it.copy(steuerung = SpielerSteuerung.BOT)
            }) }
            var sitzung = SpielSitzung(start)
            var bots = BotKoordinator(sitzung)
            var schritte = 0
            while (sitzung.zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL && schritte < 150) {
                assertTrue("Seed $seed: ${sitzung.botFortschritt.meldung}", bots.schritt())
                schritte++
                if (schritte == 5) {
                    val daten = sitzung.alsGespeichertesSpiel(1L, seed)
                    sitzung = Json.decodeFromString<GespeichertesSpiel>(Json.encodeToString(daten)).sitzung()
                    bots = BotKoordinator(sitzung)
                }
            }
            val aufbau = sitzung.zustand
            println("SCHNELLSTART_AUFBAU seed=$seed spieler=${start.spieler.size} schritte=$schritte")
            assertEquals("Seed $seed", Spielabschnitt.REGULAER, aufbau.spielabschnitt)
            val karte = requireNotNull(aufbau.karte)
            assertEquals(start.spieler.size * 5, karte.belegung.felder.size)
            assertEquals(start.spieler.size * 9, karte.belegung.kanten.size)
            for (p in start.spieler) {
                val ertrag = KartenAuswertung.abbauErtrag(karte, p.id)
                assertTrue("Seed $seed ${p.id}: $ertrag", ertrag.values.sum() > 0)
            }
            while (sitzung.zustand.ergebnis == null && sitzung.zustand.rundenzähler < 21 && schritte < 7500) {
                val ok = bots.schritt()
                if (!ok) {
                    val diagnose = java.nio.file.Files.createTempFile("schnellstart-$seed-", ".json").toFile()
                    diagnose.writeText(Json.encodeToString(sitzung.alsGespeichertesSpiel(1L, seed)))
                    println("SCHNELLSTART_FEHLER seed=$seed schritte=$schritte fortschritt=${sitzung.botFortschritt} diagnose=$diagnose")
                    val stand = sitzung.vorschauZustand
                    val id = requireNotNull(stand.aktiverSpieler)
                    BotStrategie().entscheiden(stand, id, BotAktionsAuswahl.erlaubteAktionen(stand, id),
                        sitzung.botFortschritt.ausgefuehrt)
                }
                assertTrue("Seed $seed Runde ${sitzung.zustand.rundenzähler}: ${sitzung.botFortschritt.meldung}", ok)
                schritte++
                if (sitzung.zustand.rundenzähler < 3) {
                    assertTrue("Seed $seed: Ausfall bereits in den ersten beiden Runden", sitzung.zustand.ausgeschiedeneSpieler.isEmpty())
                }
            }
            assertFalse("Seed $seed: ${sitzung.botFortschritt.meldung}", sitzung.botFortschritt.pausiert)
            assertTrue("Seed $seed erreicht nur ${sitzung.zustand.rundenzähler}",
                sitzung.zustand.ergebnis != null || sitzung.zustand.rundenzähler >= 21)
            assertTrue(ZustandsInvarianten.pruefe(sitzung.zustand).isSuccess)
            println("SCHNELLSTART seed=$seed spieler=${start.spieler.size} karte=${karte.name} " +
                "schritte=$schritte runde=${sitzung.zustand.rundenzähler} ausgeschieden=${sitzung.zustand.ausgeschiedeneSpieler}")
        }
    }
}
