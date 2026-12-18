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
            Spieler(bert, "Bert", rohstoffe = mapOf(Rohstoff.BRETTER to 2)),
        ),
        zugStatus = ZugStatus(1, anna, phase, ProzugStatus(
            begonnen = phase == ZugPhase.Epizug, erfolgreichAbgeschlossen = phase == ZugPhase.Epizug,
        )),
    )
    private fun kaufen() = SpielAktion.RohstoffHandeln(anna, bert, Rohstoff.BRETTER, 1, Geld.mark(1))
    private fun weitergeben() = SpielAktion.RohstoffHandeln(bert, anna, Rohstoff.BRETTER, 1, Geld.mark(1))

    @Test
    fun rohstoffvorschauFolgtGespeichertemPlanUndSetztDenStartwertBeimPhasenwechsel() {
        val sitzung = SpielSitzung(start(ZugPhase.Prozug))
        fun anzeigen(s: SpielSitzung) = requireNotNull(s.phasenRohstoffBestand(anna))
        assertEquals(emptyMap<Rohstoff, Int>(), anzeigen(sitzung).phasenstart)
        sitzung.planungsAktionAnwenden(kaufen()).getOrThrow()
        assertEquals(1, anzeigen(sitzung).mitPlan[Rohstoff.BRETTER])
        assertEquals(emptyMap<Rohstoff, Int>(), anzeigen(sitzung).ohnePlan)
        assertEquals(emptyMap<Rohstoff, Int>(), sitzung.zustand.spieler.first().rohstoffe)
        assertNull(sitzung.phasenRohstoffBestand(bert))

        fun laden(s: SpielSitzung) = Json.decodeFromString<GespeichertesSpiel>(
            Json.encodeToString(s.alsGespeichertesSpiel(7)),
        ).sitzung()
        val geladen = laden(sitzung)
        assertEquals(anzeigen(sitzung), anzeigen(geladen))
        val eintrag = geladen.planFuer(anna)!!.eintraege.single()
        geladen.planEintragAendern(anna, eintrag.id, (kaufen() as SpielAktion.RohstoffHandeln).copy(menge = 2)).getOrThrow()
        assertEquals(2, anzeigen(geladen).mitPlan[Rohstoff.BRETTER])
        geladen.planungsAktionAnwenden(SpielAktion.ProzugAbschliessen(1)).getOrThrow()
        assertEquals(ZugPhase.Epizug, anzeigen(geladen).phase)
        assertEquals(2, anzeigen(geladen).phasenstart[Rohstoff.BRETTER])
        geladen.planungsAktionAnwenden(weitergeben()).getOrThrow()
        assertEquals(1, anzeigen(geladen).mitPlan[Rohstoff.BRETTER])
        val neuGeladen = laden(geladen)
        assertEquals(anzeigen(geladen), anzeigen(neuGeladen))
        neuGeladen.planZuruecksetzen(anna).getOrThrow()
        assertEquals(2, anzeigen(neuGeladen).mitPlan[Rohstoff.BRETTER])
    }

    @Test
    fun spielstand44AktiviertNeueRegelnImLaufendenEpizugUndErhaeltPlan() {
        val sitzung = SpielSitzung(start(ZugPhase.Prozug))
        sitzung.planungsAktionAnwenden(SpielAktion.ProzugAbschliessen(1)).getOrThrow()
        sitzung.planungsAktionAnwenden(kaufen()).getOrThrow()
        val alt = sitzung.alsGespeichertesSpiel(7).copy(engineVersion = "4.4.0-mk2")
        val neu = alt.fuerAktuelleRegeln()

        assertEquals(alt.ereignisse + de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis.DualzugRegelnAktiviert +
            de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis.EinzelzugAktiviert, neu.ereignisse)
        assertEquals(alt.planungen.mapValues { it.value.copy(phase = ZugPhase.Zug, basisRevision = neu.revision) }, neu.planungen)
        assertEquals(de.teutonstudio.zentralbank.fachlogik.planung.Einzelzug.aktivieren(alt.aktuellerZustand()), neu.aktuellerZustand())
        assertEquals(sitzung.phasenRohstoffBestand(anna)?.copy(phase = ZugPhase.Zug), neu.sitzung().phasenRohstoffBestand(anna))
        assertEquals(neu, neu.fuerAktuelleRegeln())
    }

    @Test
    fun offeneWaffenstillstaendeBlockierenDenZugBisZurLetztenSofortigenEntscheidung() {
        val clara = SpielerId("Clara")
        val krieg = KriegId("krieg")
        val basis = start().let { it.copy(
            spieler = it.spieler + Spieler(clara, "Clara"),
            konflikte = setOf(Konflikt(anna, bert, krieg, verteidiger = setOf(bert, clara))),
        ) }
        val alt = SpielSitzung(basis)
        alt.planungsAktionAnwenden(SpielAktion.WaffenstillstandAnbieten(anna, krieg, bert)).getOrThrow()
        alt.planungsAktionAnwenden(SpielAktion.WaffenstillstandAnbieten(clara, krieg, anna)).getOrThrow()
        alt.planungsAktionAnwenden(kaufen()).getOrThrow()
        val sitzung = Json.decodeFromString<GespeichertesSpiel>(
            Json.encodeToString(alt.alsGespeichertesSpiel(1)),
        ).sitzung()
        val bisher = sitzung.zustand
        val plan = sitzung.planFuer(anna)
        val revision = sitzung.revision
        assertTrue(sitzung.planungsAktionAnwenden(SpielAktion.ZugBeenden).isFailure)
        assertTrue(sitzung.ereignisAnwenden(de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis.ZugBeendet).isFailure)
        assertEquals(bisher, sitzung.zustand)
        assertEquals(plan, sitzung.planFuer(anna))
        assertEquals(revision, sitzung.revision)
        assertTrue(sitzung.planungsAktionAnwenden(SpielAktion.WaffenstillstandAblehnen(clara, krieg, anna)).isFailure)

        val ablehnen = SpielAktion.WaffenstillstandAblehnen(bert, krieg, anna)
        assertEquals(1, sitzung.planungsAktionAnwenden(ablehnen).getOrThrow().ereignisse.size)
        assertTrue(sitzung.planungsAktionAnwenden(ablehnen).isFailure)
        assertTrue(sitzung.planungsAktionAnwenden(SpielAktion.ZugBeenden).isFailure)
        assertFalse(SpielAktion.ZugBeenden in sitzung.erlaubteAktionen(anna))
        sitzung.planungsAktionAnwenden(SpielAktion.WaffenstillstandZurueckziehen(clara, krieg, anna)).getOrThrow()
        sitzung.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        assertEquals(bert, sitzung.zustand.aktiverSpieler)
    }

    @Test
    fun einUnbeteiligterAktiverSpielerBlockiertAlteAngeboteNichtUndNeueWerdenAbgelehnt() {
        val clara = SpielerId("Clara")
        val krieg = KriegId("krieg")
        val basis = start().let { it.copy(
            spieler = it.spieler + Spieler(clara, "Clara"),
            konflikte = setOf(Konflikt(bert, clara, krieg)),
        ) }
        val sitzung = SpielSitzung(basis)
        assertTrue(sitzung.planungsAktionAnwenden(SpielAktion.WaffenstillstandAnbieten(bert, krieg, clara)).isFailure)

        val historisch = listOf(de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
            .WaffenstillstandAngeboten(krieg, bert, clara))
        val alt = GespeichertesSpiel(1, basis, historisch, engineVersion = "4.1.0-mk2")
        val aktuell = alt.fuerAktuelleWaffenstillstandsregeln()
        assertEquals(AKTUELLE_ENGINE_VERSION, aktuell.engineVersion)
        assertEquals(historisch, aktuell.ereignisse.take(1))
        assertTrue(aktuell.aktuellerZustand().konflikte.single().waffenstillstandsAngebote.isEmpty())
        assertEquals(aktuell, aktuell.fuerAktuelleWaffenstillstandsregeln())
        aktuell.sitzung().planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
    }

    @Test
    fun uebernommenesAngebotSperrtDenProzugabschlussNicht() {
        val krieg = KriegId("krieg")
        val basis = start(ZugPhase.Prozug).copy(konflikte = setOf(Konflikt(
            anna, bert, krieg,
            waffenstillstandsAngebote = listOf(WaffenstillstandsAngebot(bert, anna, 1)),
        )))
        val alt = GespeichertesSpiel(1, basis, engineVersion = "4.1.0-mk2")
        val sitzung = alt.fuerAktuelleWaffenstillstandsregeln().sitzung()
        assertTrue(sitzung.planungsAktionAnwenden(SpielAktion.WaffenstillstandAnbieten(anna, krieg, bert)).isFailure)
        sitzung.planungsAktionAnwenden(SpielAktion.ProzugAbschliessen(1)).getOrThrow()
        assertEquals(ZugPhase.Epizug, sitzung.zustand.zugStatus!!.phase)
        assertTrue(sitzung.planungsAktionAnwenden(SpielAktion.ZugBeenden).isFailure)
        sitzung.planungsAktionAnwenden(SpielAktion.WaffenstillstandAblehnen(anna, krieg, bert)).getOrThrow()
        sitzung.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
    }

    @Test
    fun antwortDesAktivenSpielersIstSofortVerbindlichUndBeendetDenKrieg() {
        val krieg = KriegId("krieg")
        val sitzung = SpielSitzung(start().copy(konflikte = setOf(Konflikt(anna, bert, krieg))))
        sitzung.planungsAktionAnwenden(SpielAktion.WaffenstillstandAnbieten(bert, krieg, anna)).getOrThrow()
        val antwort = SpielAktion.WaffenstillstandAnnehmen(anna, krieg, bert)
        assertEquals(1, sitzung.planungsAktionAnwenden(antwort).getOrThrow().ereignisse.size)
        assertTrue(sitzung.zustand.konflikte.isEmpty())
        assertTrue(sitzung.planFuer(anna)!!.eintraege.isEmpty())
        assertTrue(sitzung.einigungen.isEmpty())
    }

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
        assertEquals(1, sitzung.vorschauZustand.spieler.first().rohstoffe[Rohstoff.BRETTER])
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
            angeboteneRohstoffe = mapOf(Rohstoff.BRETTER to 1), geforderterGeldbetrag = Geld.mark(1))).getOrThrow()
        val angebot = sitzung.zustand.handelsAngebote.single()
        val vorEinigung = sitzung.zustand
        sitzung.planungsAktionAnwenden(SpielAktion.HandelsangebotAnnehmen(anna, angebot.id)).getOrThrow()
        assertEquals(vorEinigung, sitzung.zustand)
        assertEquals(EinigungsStatus.AUSSTEHEND, sitzung.einigungen.single().status)
        assertEquals(1, sitzung.vorschauZustand.spieler.first().rohstoffe[Rohstoff.BRETTER])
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
