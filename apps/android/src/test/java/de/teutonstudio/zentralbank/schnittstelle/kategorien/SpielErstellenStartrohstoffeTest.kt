package de.teutonstudio.zentralbank.schnittstelle.kategorien

import de.teutonstudio.zentralbank.daten.zuordnung.zuSpielZustand
import de.teutonstudio.zentralbank.datenbank.Ausland
import de.teutonstudio.zentralbank.datenbank.Geschäftsbank
import de.teutonstudio.zentralbank.fachlogik.generierung.KartenRessourcen
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.start.SpielVorlagen
import de.teutonstudio.zentralbank.protokoll.LobbyKonfigurationDto
import de.teutonstudio.zentralbank.schnittstelle.kategorien.SpielanlageSeite.*
import org.junit.Assert.*
import org.junit.Test

class SpielErstellenStartrohstoffeTest {
    private val testkarte = KartenVorlage(id = "test-vorlage", name = "Testkarte")

    @Test fun standardFuerAlleSiebenPlaetzeUndLobbyEntsprichtDerVorlage() {
        val standard = SpielVorlagen.FREIER_AUFBAU
        val lokal = SpielanlageEntwurf()
        assertEquals(3, lokal.spieleranzahl)
        assertEquals(Besetzung.MENSCHEN, lokal.besetzung)
        lokal.anzahlAendern(7)
        val zustand = lokal.spielDaten(testkarte).zuSpielZustand()
        assertEquals(7, zustand.spieler.size)
        zustand.spieler.forEach {
            assertEquals(standard.startGuthaben, it.geldkonto)
            assertEquals(standard.startRohstoffe, it.rohstoffe)
            assertEquals(standard.startBauteile, it.bauteile)
            assertEquals(standard.startBauteile, zustand.rundeNullRestbestand?.get(it.id))
            assertTrue(it.passwortHash.isEmpty())
        }
        assertEquals(standard.leitzins, zustand.leitzins)
        assertEquals(5, zustand.geldpolitik.inflationsRunden)
        assertEquals(standard.warenkorb, zustand.warenkorb)
        assertEquals(Basispunkte(50), zustand.geldpolitik.normaleAbweichung)
        assertEquals(Basispunkte(200), zustand.geldpolitik.starkeAbweichung)
        val wlan = SpielanlageEntwurf(Gastgeber())
        assertEquals(LobbyKonfigurationDto(karte = testkarte), wlan.lobbyDaten(testkarte))
    }

    @Test fun ersteUmschaltungKopiertGemeinsameWerteUndBeideVariantenBleibenErhalten() {
        val gemeinsam = Verteilung(12500L)
        val einzelne = gemeinsam.umschalten(true).ersetzen(1, 20000L)
        assertEquals(12500L, einzelne[6])
        val neueVorgabe = einzelne.umschalten(false).ersetzen(0, 13000L)
        assertEquals(13000L, neueVorgabe[1])
        assertEquals(20000L, neueVorgabe.umschalten(true)[1])
        assertEquals(12500L, neueVorgabe.umschalten(true)[0])
    }

    @Test fun alleVerteilungsartenSindUnabhaengigUndNurAktivePlaetzeWerdenUebernommen() {
        for (individuellesGeld in listOf(false, true)) for (eigeneRohstoffe in listOf(false, true))
            for (eigeneGebaeude in listOf(false, true)) {
                val e = SpielanlageEntwurf(vorbelegteKarte = testkarte)
                e.anzahlAendern(7)
                e.plaetze.last().name = "Reserve"
                e.anzahlAendern(3)
                e.plaetze.first().name = " Anna "
                e.plaetze.first().botProfil = BotProfil.AGGRESSIV
                e.weiter()
                e.bearbeiten(AUSSTATTUNG)
                val standard = Startausstattung()
                val rohstoffe = standard.rohstoffe.gemeinsam
                val teile = standard.gebaeude.gemeinsam
                e.ausstattungEntwurf = Startausstattung(
                    geld = standard.geld.umschalten(individuellesGeld).ersetzen(0, 14800L),
                    rohstoffe = standard.rohstoffe.umschalten(eigeneRohstoffe)
                        .ersetzen(0, rohstoffe + (Rohstoff.NAHRUNG to 11)),
                    gebaeude = standard.gebaeude.umschalten(eigeneGebaeude)
                        .ersetzen(0, teile + (BauteilTyp.BAHNHOF to 2)),
                )
                e.uebernehmen()
                val spiel = e.spielDaten(testkarte)
                assertEquals(listOf("Anna", "Spieler 2", "Spieler 3"), spiel.spielerStringListe)
                val (anna, bert) = spiel.zuSpielZustand().spieler
                assertEquals(BotProfil.AGGRESSIV, anna.botProfil)
                assertEquals(SpielerSteuerung.MENSCH, bert.steuerung)
                assertEquals(Geld.mark(148), anna.geldkonto)
                assertEquals(11, anna.rohstoffe[Rohstoff.NAHRUNG])
                assertEquals(2, anna.bauteile[BauteilTyp.BAHNHOF])
                assertEquals(Geld.mark(if (individuellesGeld) 100 else 148), bert.geldkonto)
                assertEquals(if (eigeneRohstoffe) 6 else 11, bert.rohstoffe[Rohstoff.NAHRUNG])
                assertEquals(if (eigeneGebaeude) null else 2, bert.bauteile[BauteilTyp.BAHNHOF])
                e.anzahlAendern(7)
                assertEquals("Reserve", e.aktivePlaetze.last().name)
            }
    }

    @Test fun ungueltigeNamenUndFehlendesPasswortBlockierenWeiter() {
        val e = SpielanlageEntwurf()
        for (name in listOf(" ", " Spieler 2 ", Geschäftsbank.name, Ausland.name)) {
            e.plaetze.first().name = name
            assertFalse(e.spielerGueltig)
            e.weiter()
            assertEquals(SPIELER, e.seite)
        }
        val host = Gastgeber().apply { name = "Anna" }
        val wlan = SpielanlageEntwurf(host)
        wlan.weiter()
        assertEquals(SPIELER, wlan.seite)
        host.passwort = "Test"
        wlan.weiter()
        assertEquals(START, wlan.seite)
    }

    @Test fun kleinsterPassenderGlobusBisZurManuellenWahl() {
        val e = SpielanlageEntwurf()
        e.weiter()
        listOf("kompakt", "kompakt", "klein", "mittel", "gross").forEachIndexed { index, groesse ->
            e.anzahlAendern(index + 3)
            assertTrue(requireNotNull(e.vorschlagDatei).endsWith("-$groesse.json"))
            e.vorgeschlagen(KartenRessourcen.vorlage(requireNotNull(e.vorschlagDatei)))
            assertEquals(globusVorschlag(index + 3).vorlagenId, e.karte?.id)
        }
        e.bearbeiten(KARTENWAHL)
        e.kartenEntwurf = testkarte
        e.zurueck()
        assertNotEquals(testkarte, e.karte)
        e.bearbeiten(KARTENWAHL)
        e.kartenEntwurf = testkarte
        e.uebernehmen()
        e.zurueck()
        e.anzahlAendern(3)
        e.vorgeschlagen(KartenRessourcen.vorlage(globusVorschlag(3).dateiname))
        assertEquals(testkarte, e.karte)
        assertNull(e.vorschlagDatei)
    }

    @Test fun inflationszeitraumWirdImLokalenSpielGespeichert() {
        val e = SpielanlageEntwurf()
        e.weiter()
        e.bearbeiten(WIRTSCHAFT)
        e.wirtschaftEntwurf = Gruendungswirtschaft(inflationsRunden = "3")
        e.uebernehmen()
        assertEquals(3, e.spielDaten(testkarte).zuSpielZustand().geldpolitik.inflationsRunden)
    }

    @Test fun wirtschaftPrueftFelderUndUebernimmtNurBestaetigteAenderungen() {
        assertFalse(Gruendungswirtschaft(leitzins = "2,00", ziel = "2.0").weichtVomStandardAb())
        assertNull("1,234".hundertstel())
        assertNull("1e8".hundertstel())
        assertEquals(275L, "2,75".hundertstel())
        val e = SpielanlageEntwurf(Gastgeber().apply { name = "Anna"; passwort = "Test" })
        e.weiter()
        e.bearbeiten(WIRTSCHAFT)
        for (falsch in listOf(Gruendungswirtschaft(warenkorb = emptyMap()), Gruendungswirtschaft(leitzins = "x"),
            Gruendungswirtschaft(inflationsRunden = "0"), Gruendungswirtschaft(inflationsRunden = "1,5"),
            Gruendungswirtschaft(normal = "3"), Gruendungswirtschaft(stufen = "2/2 0,5/1"))) {
            e.wirtschaftEntwurf = falsch
            e.uebernehmen()
            assertEquals(WIRTSCHAFT, e.seite)
        }
        e.wirtschaftEntwurf = Gruendungswirtschaft(leitzins = "11")
        e.zurueck()
        assertEquals(200, e.lobbyDaten(testkarte).leitzinsBasispunkte)
        e.bearbeiten(WIRTSCHAFT)
        e.wirtschaftEntwurf = Gruendungswirtschaft(leitzins = "3,75", ziel = "2.5", stufen = "0,5/1 2/2",
            warenkorb = mapOf(Rohstoff.KOHLE to 4), inflationsRunden = "7")
        e.uebernehmen()
        e.bearbeiten(AUSSTATTUNG)
        e.ausstattungEntwurf = Startausstattung(geld = Verteilung(11099L))
        e.uebernehmen()
        val dto = e.lobbyDaten(testkarte)
        assertEquals(375, dto.leitzinsBasispunkte)
        assertEquals(7, dto.inflationsRunden)
        assertEquals(250, dto.inflationszielBasispunkte)
        assertEquals(listOf(Zinsstufe(50, 100), Zinsstufe(200, 200)), dto.zinsstufen)
        assertEquals(mapOf("KOHLE" to 4), dto.warenkorb)
        assertEquals("11099", dto.startGuthabenCent)
    }

    @Test fun besetzungUndEinmaligerStartMitWiederholungNachFehler() {
        val e = SpielanlageEntwurf(vorbelegteKarte = testkarte)
        e.anzahlAendern(7)
        e.plaetze.last().botProfil = BotProfil.AGGRESSIV
        e.anzahlAendern(3)
        e.anzahlAendern(7)
        assertEquals(BotProfil.AGGRESSIV, e.plaetze.last().botProfil)
        e.besetzen(Besetzung.MENSCHEN)
        e.anzahlAendern(3)
        e.besetzen(Besetzung.GEGEN_BOTS)
        e.anzahlAendern(7)
        assertNull(e.plaetze.first().botProfil)
        assertTrue(e.aktivePlaetze.drop(1).all { it.botProfil == BotProfil.VORSICHTIG })
        e.besetzen(Besetzung.ZUSCHAUEN)
        e.weiter()
        var aufrufe = 0
        repeat(2) { e.starten { aufrufe++ } }
        assertEquals(1, aufrufe)
        assertTrue(e.spielDaten(testkarte).spielerListe.all { it.botProfil == BotProfil.VORSICHTIG })
        e.abgeschlossen(false)
        assertEquals(START, e.seite)
        e.starten { aufrufe++ }
        e.abgeschlossen(true)
        assertEquals(2, aufrufe)
        assertEquals(FERTIG, e.seite)
    }
}
