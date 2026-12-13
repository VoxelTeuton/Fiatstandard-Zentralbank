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
    fun rohstoffvorschauIstOptionalUndNurFuerDenEigenenPlanSichtbar() = runBlocking {
        val ablage = ArbeitsspeicherSpielAblage()
        ablage.spielSpeichern(GespeichertesSpiel(7, start.copy(dualzugRegelnAktiv = true)))
        val dienst = SpielNetzwerkDienst(ablage)
        val a = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = "Anna"))
        val b = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = "Bert"))
        val angebot = SpielAktion.HandelsangebotErstellen(anna, bert,
            angeboteneRohstoffe = mapOf(Rohstoff.HOLZ to 1), geforderterGeldbetrag = Geld.mark(1))
        val offen = dienst.aktionAusfuehren(7, a.sessionToken, AktionAusfuehrenAnfrageDto(
            aktion = angebot.zuDto(), expectedRevision = 0))
        val id = ablage.spielLaden(7)!!.aktuellerZustand().handelsAngebote.single().id
        dienst.aktionAusfuehren(7, b.sessionToken, AktionAusfuehrenAnfrageDto(
            aktion = SpielAktion.HandelsangebotAnnehmen(bert, id).zuDto(), expectedRevision = offen.revision))
        assertNull(dienst.beobachten(7, a.sessionToken).rohstoffPlan)
        assertNull(dienst.beobachten(7, b.sessionToken, mitRohstoffPlan = true).rohstoffPlan)
        val eigeneSicht = dienst.beobachten(7, a.sessionToken, mitRohstoffPlan = true)
        assertEquals(2, eigeneSicht.rohstoffPlan?.phasenstart?.get(Rohstoff.HOLZ))
        assertEquals(1, eigeneSicht.rohstoffPlan?.mitPlan?.get(Rohstoff.HOLZ))
        val aktualisiert = dienst.planAendern(7, a.sessionToken, null,
            PlanAendernAnfrageDto(expectedRevision = eigeneSicht.revision), mitRohstoffPlan = true)
        assertEquals(2, aktualisiert.rohstoffPlan?.mitPlan?.get(Rohstoff.HOLZ))
    }

    @Test
    fun lagerberichtUndBuchungVerwendenDenselbenWlanPlanstand() = runBlocking {
        val hexagon = KartenHexagon(radius = 4)
        val haupt = KartenEcke(0, 0)
        val bahnhof = KartenEcke(4, 0)
        val mitte = KartenEcke(2, 0)
        val feld = angrenzendeFelder(bahnhof).first()
        val basis = start.copy(
            spieler = start.spieler.map { if (it.id == anna) it.copy(geldkonto = Geld.mark(10)) else it },
            karte = Spielkarte(id = "lager-wlan", name = "Lager WLAN", hexagon = hexagon,
                gelaendefelder = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) },
                belegung = KartenBelegung(
                    ecken = listOf(EckBelegung(haupt, EckGebaeudeTyp.HAUPTBAHNHOF, anna),
                        EckBelegung(bahnhof, EckGebaeudeTyp.BAHNHOF, anna)),
                    kanten = listOf(KantenBelegung(KartenKante.zwischen(haupt, mitte), erbautVon = anna),
                        KantenBelegung(KartenKante.zwischen(mitte, bahnhof), erbautVon = anna)),
                    felder = listOf(FeldBelegung(feld, FeldAnlage.Wirtschaftsregion(BauteilTyp.LAGER))),
                )),
            zonenwirtschaftAktiv = true,
            lagerwirtschaft = Lagerwirtschaft(gebaeude = listOf(LagerGebaeude(feld, bahnhof, anna))),
            marktpreise = mapOf(Rohstoff.HOLZ to Geld.mark(10)),
        )
        val ordner = java.nio.file.Files.createTempDirectory("lager-wlan")
        val ablage = de.teutonstudio.zentralbank.adapter.json.JsonDateiSpielAblage(ordner)
        ablage.spielSpeichern(GespeichertesSpiel(7, basis))
        val dienst = SpielNetzwerkDienst(ablage)
        val a = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = "Anna"))
        val b = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = "Bert"))
        val aktion = SpielAktion.LagerAktion.Verlagern(anna, KartenOrt.Ecke(haupt), KartenOrt.Feld(feld),
            mapOf(Rohstoff.HOLZ to 1))
        val anfrage = LagerberichtAnfrageDto(expectedRevision = 0, aktion = aktion)
        val bericht = dienst.lagerbericht(7, a.sessionToken, null, anfrage)
        assertEquals(Geld.cent(2), bericht.gebuehr)
        assertTrue(runCatching { dienst.lagerbericht(7, b.sessionToken, null, anfrage) }.isFailure)
        val geplant = dienst.aktionAusfuehren(7, a.sessionToken, AktionAusfuehrenAnfrageDto(
            aktion = aktion.copy(erwarteteGebuehr = bericht.gebuehr).zuDto(), expectedRevision = 0,
        ))
        assertTrue(ablage.spielLaden(7)!!.ereignisse.isEmpty())
        assertEquals(listOf(1, 1), dienst.beobachten(7, a.sessionToken).beobachtung.lager!!
            .eigeneLager.map { it.bestand[Rohstoff.HOLZ] })
        assertTrue(runCatching { dienst.lagerbericht(7, a.sessionToken, null, anfrage) }.exceptionOrNull() is RevisionKonflikt)
        dienst.aktionAusfuehren(7, a.sessionToken, AktionAusfuehrenAnfrageDto(
            aktion = SpielAktion.ZugBeenden.zuDto(), expectedRevision = geplant.revision,
        ))
        val replay = de.teutonstudio.zentralbank.adapter.json.JsonDateiSpielAblage(ordner)
            .spielLaden(7)!!.aktuellerZustand()
        assertEquals(Geld.cent(2), replay.bankkonto)
        assertEquals(1, replay.lagerwirtschaft!!.gebaeude.single().bestand[Rohstoff.HOLZ])
    }

    @Test
    fun startaufstellungWirdAlsEinKommandoUebernommen() = runBlocking {
        val hexagon = KartenHexagon(radius = 3)
        val rest = mapOf(BauteilTyp.HAUPTBAHNHOF to 1, BauteilTyp.EISENBAHNLINIE to 1)
        val basis = SpielZustand(
            spieler = start.spieler,
            karte = Spielkarte(id = "aufbau", name = "Aufbau", hexagon = hexagon,
                gelaendefelder = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }),
            spielabschnitt = Spielabschnitt.RUNDE_NULL,
            rundeNullRestbestand = mapOf(anna to rest, bert to rest),
        )
        val ablage = ArbeitsspeicherSpielAblage()
        ablage.spielSpeichern(GespeichertesSpiel(7, basis))
        val dienst = SpielNetzwerkDienst(ablage)
        val a = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = "Anna"))
        val b = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = "Bert"))
        val ecke = KartenEcke(0, 0)
        val bahnhof = SpielAktion.HauptbahnhofPlatzieren(anna, ecke)
        val schiene = SpielAktion.SchieneBauen(anna, KartenKante.zwischen(ecke, KartenEcke(2, 0)))

        assertNotNull(dienst.beobachten(7, a.sessionToken).beobachtung.startaufstellung)
        assertNull(dienst.beobachten(7, b.sessionToken).beobachtung.startaufstellung)
        val unvollstaendig = AktionAusfuehrenAnfrageDto(
            aktion = SpielAktion.StartaufstellungBestaetigen(anna, listOf(bahnhof)).zuDto(), expectedRevision = 0,
        )
        assertTrue(runCatching { dienst.aktionAusfuehren(7, a.sessionToken, unvollstaendig) }.isFailure)
        assertEquals(basis, ablage.spielLaden(7)!!.aktuellerZustand())
        val fertig = unvollstaendig.copy(
            aktion = SpielAktion.StartaufstellungBestaetigen(anna, listOf(bahnhof, schiene)).zuDto(),
            commandId = "aufstellung",
        )
        val antwort = dienst.aktionAusfuehren(7, a.sessionToken, fertig)
        assertEquals(antwort, dienst.aktionAusfuehren(7, a.sessionToken, fertig))
        val danach = ablage.spielLaden(7)!!.aktuellerZustand()
        assertEquals(bert, danach.aktiverSpieler)
        assertEquals(1, danach.karte!!.belegung.ecken.size)
        assertEquals(1, danach.karte!!.belegung.kanten.size)
    }

    @Test
    fun waffenstillstandsantwortVerlangtRichtigenSpielerUndAktuelleRevision() = runBlocking {
        val krieg = KriegId("krieg")
        val ablage = ArbeitsspeicherSpielAblage()
        ablage.spielSpeichern(GespeichertesSpiel(7, start.copy(konflikte = setOf(Konflikt(anna, bert, krieg)))))
        val dienst = SpielNetzwerkDienst(ablage)
        val a = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = "Anna"))
        val b = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = "Bert"))
        val angebot = AktionAusfuehrenAnfrageDto(aktion = SpielAktion.WaffenstillstandAnbieten(anna, krieg, bert).zuDto())
        val zuerst = dienst.aktionAusfuehren(7, a.sessionToken, angebot)
        val antwort = AktionAusfuehrenAnfrageDto(
            aktion = SpielAktion.WaffenstillstandAblehnen(bert, krieg, anna).zuDto(), expectedRevision = zuerst.revision,
        )
        assertTrue(runCatching { dienst.aktionAusfuehren(7, a.sessionToken, antwort) }.isFailure)
        assertTrue(runCatching { dienst.aktionAusfuehren(7, b.sessionToken, antwort.copy(expectedRevision = null)) }.isFailure)
        dienst.aktionAusfuehren(7, b.sessionToken, antwort)
        val neu = dienst.aktionAusfuehren(7, a.sessionToken, angebot)
        val verspätet = runCatching { dienst.aktionAusfuehren(7, b.sessionToken, antwort) }
        assertTrue(verspätet.exceptionOrNull() is RevisionKonflikt)
        assertTrue(runCatching {
            dienst.aktionAusfuehren(7, a.sessionToken, AktionAusfuehrenAnfrageDto(
                aktion = SpielAktion.ZugBeenden.zuDto(), expectedRevision = neu.revision,
            ))
        }.isFailure)
        dienst.aktionAusfuehren(7, b.sessionToken, antwort.copy(expectedRevision = neu.revision))
        assertTrue(ablage.spielLaden(7)!!.aktuellerZustand().konflikte.single().waffenstillstandsAngebote.isEmpty())
    }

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
