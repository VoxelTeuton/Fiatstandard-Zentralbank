package de.teutonstudio.zentralbank.netzwerk

import de.teutonstudio.zentralbank.adapter.json.ArbeitsspeicherSpielAblage
import de.teutonstudio.zentralbank.anwendung.GespeichertesSpiel
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.EinigungsStatus
import de.teutonstudio.zentralbank.protokoll.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PhasenPlanNetzwerkTest {
    private val anna = SpielerId("Anna")
    private val bert = SpielerId("Bert")
    private val start = SpielZustand(
        spieler = listOf(Spieler(anna, "Anna", rohstoffe = mapOf(Rohstoff.HOLZ to 2)),
            Spieler(bert, "Bert", geldkonto = Geld.mark(10))),
        zugStatus = ZugStatus(1, anna, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)),
    )

    @Test
    fun entwürfeSindPrivatRevisionenGeschuetztUndAbschlussIdempotent() = runBlocking {
        val ablage = ArbeitsspeicherSpielAblage()
        ablage.spielSpeichern(GespeichertesSpiel(7, start))
        val dienst = SpielNetzwerkDienst(ablage)
        val a = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = "Anna"))
        val b = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = "Bert"))
        val aktion = SpielAktion.SpielerStilSetzen(anna, SpielerStil.AGGRESSIV)
        dienst.aktionAusfuehren(7, a.sessionToken, AktionAusfuehrenAnfrageDto(aktion = aktion.zuDto(), expectedRevision = 0))
        val eigeneSicht = dienst.beobachten(7, a.sessionToken)
        assertEquals(SpielerStil.AGGRESSIV, eigeneSicht.beobachtung.eigeneWirtschaft.spielstil)
        assertEquals(1, eigeneSicht.plan!!.eintraege.size)
        val fremdeSicht = dienst.beobachten(7, b.sessionToken)
        assertNull(fremdeSicht.plan)
        assertEquals(SpielerStil.VORSICHTIG, fremdeSicht.beobachtung.spieler.first().spielstil)
        assertTrue(ablage.spielLaden(7)!!.ereignisse.isEmpty())
        assertThrows(RevisionKonflikt::class.java) { runBlocking {
            dienst.planAendern(7, a.sessionToken, null, PlanAendernAnfrageDto(expectedRevision = 0))
        } }
        assertThrows(IllegalArgumentException::class.java) { runBlocking {
            dienst.planAendern(7, b.sessionToken, null, PlanAendernAnfrageDto(expectedRevision = eigeneSicht.revision))
        } }
        val anfrage = AktionAusfuehrenAnfrageDto(aktion = SpielAktion.ZugBeenden.zuDto(),
            commandId = "abschluss-einmal", expectedRevision = eigeneSicht.revision)
        val ergebnis = dienst.aktionAusfuehren(7, a.sessionToken, anfrage)
        val anzahl = ablage.spielLaden(7)!!.ereignisse.size
        assertEquals(ergebnis, dienst.aktionAusfuehren(7, a.sessionToken, anfrage))
        assertEquals(anzahl, ablage.spielLaden(7)!!.ereignisse.size)
        assertEquals(bert, ablage.spielLaden(7)!!.aktuellerZustand().aktiverSpieler)
    }

    @Test
    fun gegenparteiKannSofortAnnehmenUndSiehtSpaetereAufhebung() = runBlocking {
        val ablage = ArbeitsspeicherSpielAblage()
        ablage.spielSpeichern(GespeichertesSpiel(7, start))
        val dienst = SpielNetzwerkDienst(ablage)
        val a = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = "Anna"))
        val b = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = "Bert"))
        dienst.aktionAusfuehren(7, a.sessionToken, AktionAusfuehrenAnfrageDto(
            aktion = SpielAktion.HandelsangebotErstellen(anna, bert,
                angeboteneRohstoffe = mapOf(Rohstoff.HOLZ to 1), geforderterGeldbetrag = Geld.mark(1)).zuDto()))
        val angebot = ablage.spielLaden(7)!!.aktuellerZustand().handelsAngebote.single()
        val vorAnnahme = ablage.spielLaden(7)!!.aktuellerZustand()
        dienst.aktionAusfuehren(7, b.sessionToken, AktionAusfuehrenAnfrageDto(
            aktion = SpielAktion.HandelsangebotAnnehmen(bert, angebot.id).zuDto()))
        assertEquals(vorAnnahme, ablage.spielLaden(7)!!.aktuellerZustand())
        assertEquals(EinigungsStatus.AUSSTEHEND, dienst.beobachten(7, b.sessionToken).einigungen.single().status)
        val plan = dienst.beobachten(7, a.sessionToken)
        dienst.planAendern(7, a.sessionToken, null, PlanAendernAnfrageDto(
            expectedRevision = plan.revision, eintragId = plan.plan!!.eintraege.single().id))
        assertEquals(EinigungsStatus.AUFGEHOBEN, dienst.beobachten(7, b.sessionToken).einigungen.single().status)
        assertEquals(vorAnnahme.spieler, ablage.spielLaden(7)!!.aktuellerZustand().spieler)
    }
}
