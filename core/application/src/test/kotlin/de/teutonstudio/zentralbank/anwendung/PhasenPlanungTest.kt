package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.EinigungsStatus
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class PhasenPlanungTest {
    private val anna = SpielerId("Anna")
    private val bert = SpielerId("Bert")
    private fun start(phase: ZugPhase = ZugPhase.Epizug) = SpielZustand(
        spieler = listOf(
            Spieler(anna, "Anna", geldkonto = Geld.mark(10)),
            Spieler(bert, "Bert", rohstoffe = mapOf(Rohstoff.HOLZ to 2)),
        ),
        zugStatus = ZugStatus(1, anna, phase, ProzugStatus(
            begonnen = phase == ZugPhase.Epizug, erfolgreichAbgeschlossen = phase == ZugPhase.Epizug,
        )),
    )
    private fun kaufen() = SpielAktion.RohstoffHandeln(anna, bert, Rohstoff.HOLZ, 1, Geld.mark(1))
    private fun weitergeben() = SpielAktion.RohstoffHandeln(bert, anna, Rohstoff.HOLZ, 1, Geld.mark(1))

    @Test
    fun prozugVorlageSchliesstDiePhaseNichtAb() {
        val sitzung = SpielSitzung(start(ZugPhase.Prozug))
        val variante = de.teutonstudio.zentralbank.fachlogik.auswertung.ProzugAuswertung.plan(sitzung.vorschauZustand)!!
            .varianten.first { it.ausfuehrbar }
        sitzung.planungsAktionAnwenden(SpielAktion.ProzugVarianteAnwenden(1, variante.schritte)).getOrThrow()
        assertEquals(ZugPhase.Prozug, sitzung.zustand.zugStatus!!.phase)
        assertTrue(sitzung.fachEreignisse.isEmpty())
        assertTrue(sitzung.planungen.isNotEmpty())
        sitzung.planungsAktionAnwenden(SpielAktion.ProzugAbschliessen(1)).getOrThrow()
        assertEquals(ZugPhase.Epizug, sitzung.zustand.zugStatus!!.phase)
    }

    @Test
    fun einzelaktionenSindNurVorschauUndZuruecksetzenErhaeltVerbindlichenStand() {
        val basis = start()
        val sitzung = SpielSitzung(basis)
        sitzung.planungsAktionAnwenden(kaufen()).getOrThrow()
        assertEquals(basis, sitzung.zustand)
        assertTrue(sitzung.fachEreignisse.isEmpty())
        assertEquals(1, sitzung.vorschauZustand.spieler.first().rohstoffe[Rohstoff.HOLZ])
        sitzung.planZuruecksetzen(anna).getOrThrow()
        assertEquals(basis, sitzung.vorschauZustand)
        assertTrue(sitzung.planFuer(anna)!!.eintraege.isEmpty())
    }

    @Test
    fun entfernteVoraussetzungMarkiertFolgeschrittUndBlockiertAbschlussOhneTeiluebernahme() {
        val basis = start()
        val sitzung = SpielSitzung(basis)
        sitzung.planungsAktionAnwenden(kaufen()).getOrThrow()
        sitzung.planungsAktionAnwenden(weitergeben()).getOrThrow()
        val eintraege = sitzung.planFuer(anna)!!.eintraege
        sitzung.planEintragAendern(anna, eintraege.first().id).getOrThrow()
        assertEquals(eintraege.last().id, sitzung.planAuswertung(anna)!!.konflikte.single().eintragId)
        assertTrue(sitzung.planungsAktionAnwenden(SpielAktion.ZugBeenden).isFailure)
        assertEquals(basis, sitzung.zustand)
        assertTrue(sitzung.fachEreignisse.isEmpty())
        sitzung.planEintragAendern(anna, eintraege.last().id).getOrThrow()
        assertTrue(sitzung.planAuswertung(anna)!!.konflikte.isEmpty())
    }

    @Test
    fun bearbeitungWertetAbhaengigkeitenNeuAus() {
        val sitzung = SpielSitzung(start())
        sitzung.planungsAktionAnwenden(kaufen().copy(menge = 2)).getOrThrow()
        sitzung.planungsAktionAnwenden(weitergeben().copy(menge = 2)).getOrThrow()
        val eintraege = sitzung.planFuer(anna)!!.eintraege
        sitzung.planEintragAendern(anna, eintraege.first().id, kaufen()).getOrThrow()
        assertEquals(eintraege.last().id, sitzung.planAuswertung(anna)!!.konflikte.single().eintragId)
        sitzung.planEintragAendern(anna, eintraege.last().id, weitergeben()).getOrThrow()
        assertTrue(sitzung.planAuswertung(anna)!!.konflikte.isEmpty())
    }

    @Test
    fun prozugWirdSeparatUebernommenUndEpizugVerwerfenErhaeltIhn() {
        val sitzung = SpielSitzung(start(ZugPhase.Prozug))
        sitzung.planungsAktionAnwenden(kaufen()).getOrThrow()
        val erwartet = sitzung.vorschauZustand.spieler
        sitzung.planungsAktionAnwenden(SpielAktion.ProzugAbschliessen(1)).getOrThrow()
        assertEquals(ZugPhase.Epizug, sitzung.zustand.zugStatus!!.phase)
        assertEquals(erwartet, sitzung.zustand.spieler)
        val nachProzug = sitzung.zustand
        sitzung.planungsAktionAnwenden(weitergeben()).getOrThrow()
        sitzung.planZuruecksetzen(anna).getOrThrow()
        assertEquals(nachProzug, sitzung.zustand)
        assertEquals(nachProzug, sitzung.vorschauZustand)
    }

    @Test
    fun epizugAbschlussUebernimmtVorschauGenauEinmalUndBeginntKeineNaechsteProduktion() {
        val sitzung = SpielSitzung(start())
        sitzung.planungsAktionAnwenden(kaufen()).getOrThrow()
        val erwartet = sitzung.vorschauZustand.spieler
        sitzung.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        assertEquals(erwartet, sitzung.zustand.spieler)
        assertEquals(bert, sitzung.zustand.aktiverSpieler)
        assertFalse(sitzung.zustand.zugStatus!!.prozug.begonnen)
        val anzahl = sitzung.fachEreignisse.size
        assertTrue(sitzung.planungsAktionAnwenden(SpielAktion.ZugBeenden).isFailure)
        assertEquals(anzahl, sitzung.fachEreignisse.size)
    }

    @Test
    fun verhandlungSofortAberAusfuehrungErstBeimAbschlussUndRuecknahmeSichtbar() {
        val sitzung = SpielSitzung(start())
        sitzung.planungsAktionAnwenden(SpielAktion.HandelsangebotErstellen(bert, anna,
            angeboteneRohstoffe = mapOf(Rohstoff.HOLZ to 1), geforderterGeldbetrag = Geld.mark(1))).getOrThrow()
        val angebot = sitzung.zustand.handelsAngebote.single()
        val vorEinigung = sitzung.zustand
        sitzung.planungsAktionAnwenden(SpielAktion.HandelsangebotAnnehmen(anna, angebot.id)).getOrThrow()
        assertEquals(vorEinigung, sitzung.zustand)
        assertEquals(EinigungsStatus.AUSSTEHEND, sitzung.einigungen.single().status)
        assertEquals(1, sitzung.vorschauZustand.spieler.first().rohstoffe[Rohstoff.HOLZ])
        assertTrue(sitzung.planungsAktionAnwenden(SpielAktion.HandelsangebotAnnehmen(anna, angebot.id)).isFailure)
        sitzung.planZuruecksetzen(anna).getOrThrow()
        assertEquals(EinigungsStatus.AUFGEHOBEN, sitzung.einigungen.single().status)
        assertEquals(vorEinigung.spieler, sitzung.zustand.spieler)
        sitzung.planungsAktionAnwenden(SpielAktion.HandelsangebotAnnehmen(anna, angebot.id)).getOrThrow()
        sitzung.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        assertEquals(EinigungsStatus.AUSGEFUEHRT, sitzung.einigungen.last().status)
        assertEquals(HandelsAngebotStatus.ANGENOMMEN, sitzung.zustand.handelsAngebote.single().status)
    }

    @Test
    fun gespeicherterEntwurfWirdNachLadenWiederhergestelltUndNeuGeprueft() {
        val sitzung = SpielSitzung(start())
        sitzung.planungsAktionAnwenden(kaufen()).getOrThrow()
        val gespeichert = sitzung.alsGespeichertesSpiel(7)
        val json = Json { classDiscriminator = "art" }
        val geladen = json.decodeFromString<GespeichertesSpiel>(json.encodeToString(gespeichert)).sitzung()
        assertEquals(sitzung.planungen, geladen.planungen)
        assertEquals(sitzung.vorschauZustand, geladen.vorschauZustand)
        assertTrue(geladen.fachEreignisse.isEmpty())
        // Ein fremder, verbindlicher Handel verbraucht die zuvor nur geplanten Waren.
        geladen.aktionAnwenden(kaufen().copy(menge = 2)).getOrThrow()
        assertFalse(geladen.planAuswertung(anna)!!.konflikte.isEmpty())
    }
}
