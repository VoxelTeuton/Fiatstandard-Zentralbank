package de.teutonstudio.zentralbank.schnittstelle.kategorien

import de.teutonstudio.zentralbank.daten.zuordnung.zuSpielZustand
import de.teutonstudio.zentralbank.datenbank.Ausland
import de.teutonstudio.zentralbank.datenbank.Geschäftsbank
import de.teutonstudio.zentralbank.datenbank.Rohstoffe
import de.teutonstudio.zentralbank.datenbank.Spiel
import de.teutonstudio.zentralbank.datenbank.Verwaltungsstandort
import de.teutonstudio.zentralbank.fachlogik.modell.BotProfil
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.KartenVorlage
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerSteuerung
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpielErstellenStartrohstoffeTest {
    @Test
    fun gemeinsameAuswahlWirdAllenSpielernGleichZugeordnet() {
        val gemeinsam = mapOf(
            Rohstoffe.NAHRUNG to 4,
            Rohstoffe.KOHLE to 3,
            Rohstoffe.STAHL to 0,
        )

        val zugeordnet = startRohstoffeZuordnen(
            spielerNamen = listOf("Anna", "Bert"),
            unterschiedlich = false,
            proSpieler = emptyList(),
            gemeinsam = gemeinsam,
        )

        val erwartet = mapOf(Rohstoffe.NAHRUNG to 4, Rohstoffe.KOHLE to 3)
        assertEquals(erwartet, zugeordnet["Anna"])
        assertEquals(erwartet, zugeordnet["Bert"])
    }

    @Test
    fun unterschiedlicheAuswahlBleibtSpielerbezogen() {
        val zugeordnet = startRohstoffeZuordnen(
            spielerNamen = listOf("Anna", "Bert"),
            unterschiedlich = true,
            proSpieler = listOf(
                mapOf(Rohstoffe.NAHRUNG to 2),
                mapOf(Rohstoffe.SCHWERÖL to 1),
            ),
            gemeinsam = emptyMap(),
        )

        assertEquals(mapOf(Rohstoffe.NAHRUNG to 2), zugeordnet["Anna"])
        assertEquals(mapOf(Rohstoffe.SCHWERÖL to 1), zugeordnet["Bert"])
    }

    @Test
    fun rohstoffUndGebaeudemodiWerdenUnabhaengigUebernommen() {
        for (gleicheRohstoffe in listOf(false, true)) {
            for (gleicheBauteile in listOf(false, true)) {
                val entwurf = SpielanlageEntwurf(vorbelegteKarte = testkarte)
                entwurf.spieleranzahl = 7
                entwurf.plaetze.last().name = "Verdeckter Platz"
                entwurf.plaetze.last().rohstoffe[Rohstoffe.KOHLE] = "33"
                entwurf.spieleranzahl = 3
                entwurf.gleicheRohstoffe = gleicheRohstoffe
                entwurf.gleicheBauteile = gleicheBauteile
                val ersterPlatz = entwurf.plaetze.first()
                ersterPlatz.name = " Anna "
                ersterPlatz.startguthaben = "148"
                ersterPlatz.botProfil = BotProfil.AGGRESSIV
                ersterPlatz.rohstoffe[Rohstoffe.NAHRUNG] = "11"
                ersterPlatz.rohstoffe[Rohstoffe.EISEN] = ""
                ersterPlatz.bauteile[Verwaltungsstandort.BAHNHOF] = 2
                entwurf.gemeinsameRohstoffe[Rohstoffe.NAHRUNG] = "15"
                entwurf.gemeinsameBauteile[Verwaltungsstandort.BAHNHOF] = 4

                var erstellt: Spiel? = null
                val anlegen: (Spiel, (Boolean) -> Unit) -> Unit = { spiel, fertig ->
                    erstellt = spiel
                    fertig(true)
                }
                repeat(3) { entwurf.weiter(anlegen) }
                if (!gleicheBauteile) {
                    assertEquals(SpielanlageSeite.BAUTEILE, entwurf.seite)
                    entwurf.weiter(anlegen)
                }
                assertEquals(SpielanlageSeite.FERTIG, entwurf.seite)
                val spiel = requireNotNull(erstellt)
                assertEquals(listOf("Anna", "Spieler 2", "Spieler 3"), spiel.spielerStringListe)
                assertEquals(mapOf(Rohstoffe.NAHRUNG to if (gleicheRohstoffe) 15 else 11, Rohstoffe.KOHLE to 6), spiel.startRohstoffe["Anna"])
                assertEquals(if (gleicheRohstoffe) 15 else 6, spiel.startRohstoffe["Spieler 2"]?.get(Rohstoffe.NAHRUNG))
                val (anna, spieler2) = spiel.spielerListe
                assertEquals(if (gleicheBauteile) 4 else 2, anna.erhalteBauteilSaldoZurRunde(bauteil = Verwaltungsstandort.BAHNHOF))
                assertEquals(if (gleicheBauteile) 4 else 0, spieler2.erhalteBauteilSaldoZurRunde(bauteil = Verwaltungsstandort.BAHNHOF))
                val fachSpieler = spiel.zuSpielZustand().spieler
                assertEquals(Geld.mark(148), fachSpieler.first().geldkonto)
                assertEquals(BotProfil.AGGRESSIV, fachSpieler.first().botProfil)
                assertEquals(SpielerSteuerung.MENSCH, fachSpieler[1].steuerung)
                assertTrue(fachSpieler.all { it.passwortHash.isEmpty() })

                entwurf.spieleranzahl = 7
                assertEquals("Verdeckter Platz", entwurf.aktivePlaetze.last().name)
                assertEquals("33", entwurf.aktivePlaetze.last().rohstoffe[Rohstoffe.KOHLE])
            }
        }
    }

    @Test
    fun ungueltigeNamenBlockierenDieErsteSeite() {
        val entwurf = SpielanlageEntwurf()
        val ersterPlatz = entwurf.plaetze.first()
        for (name in listOf(" ", " Spieler 2 ", Geschäftsbank.name, Ausland.name)) {
            ersterPlatz.name = name
            assertFalse(entwurf.spielernamenGueltig)
            entwurf.weiter { _, _ -> error("Spielanlage bei ungültigem Namen") }
            assertEquals(SpielanlageSeite.SPIELER, entwurf.seite)
        }
    }

    @Test
    fun spielanlageKannNachFehlerWiederholtWerdenAberLaeuftNieDoppelt() {
        val entwurf = SpielanlageEntwurf(SpielanlageSeite.BAUTEILE, testkarte)
        entwurf.nurBotsSetzen(true)
        var aufrufe = 0
        var beiErgebnis: ((Boolean) -> Unit)? = null
        val anlegen: (Spiel, (Boolean) -> Unit) -> Unit = { spiel, fertig ->
            assertTrue(spiel.spielerListe.all { it.botProfil == BotProfil.VORSICHTIG })
            aufrufe += 1
            beiErgebnis = fertig
        }
        entwurf.weiter(anlegen)
        entwurf.weiter(anlegen)
        assertEquals(1, aufrufe)
        beiErgebnis?.invoke(false)
        assertEquals(SpielanlageSeite.BAUTEILE, entwurf.seite)
        entwurf.weiter(anlegen)
        beiErgebnis?.invoke(true)
        assertEquals(2, aufrufe)
        assertEquals(SpielanlageSeite.FERTIG, entwurf.seite)
    }

    private val testkarte = KartenVorlage(id = "test-vorlage", name = "Testkarte")
}
