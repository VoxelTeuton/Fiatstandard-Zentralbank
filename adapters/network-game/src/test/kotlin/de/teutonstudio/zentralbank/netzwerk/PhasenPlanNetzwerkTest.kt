package de.teutonstudio.zentralbank.netzwerk

import de.teutonstudio.zentralbank.adapter.json.ArbeitsspeicherSpielAblage
import de.teutonstudio.zentralbank.anwendung.GespeichertesSpiel
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.EinigungsStatus
import de.teutonstudio.zentralbank.fachlogik.planung.Bereichsauftrag
import de.teutonstudio.zentralbank.protokoll.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PhasenPlanNetzwerkTest {
    private val anna = SpielerId("Anna")
    private val bert = SpielerId("Bert")
    private val start = SpielZustand(
        einzelzug = true, dualzugRegelnAktiv = true,
        spieler = listOf(Spieler(anna, "Anna", rohstoffe = mapOf(Rohstoff.BRETTER to 2)),
            Spieler(bert, "Bert", geldkonto = Geld.mark(10))),
        zugStatus = ZugStatus(1, anna, ZugPhase.Zug, ProzugStatus(begonnen = true)),
    )

    @Test
    fun rundenwerteSindOptionalUndBleibenBeiPlanAenderungenErhalten() = runBlocking {
        val ablage = ArbeitsspeicherSpielAblage()
        val werte = listOf(Rundenwerte(2, mapOf(Rohstoff.BRETTER to Geld.cent("123456789012345678901")),
            Basispunkte(200), Basispunkte(-125)))
        ablage.spielSpeichern(GespeichertesSpiel(7, start.copy(
            dualzugRegelnAktiv = true, bankUndOffshoreRegelnAktiv = true, rundenzähler = 2, rundenwerte = werte,
            preisHistorie = listOf(PreisSnapshot(PreisZeitpunkt(2, 0, 2, 1), emptyMap(),
                mapOf(Rohstoff.BRETTER to Geld.mark(13)))))))
        val dienst = SpielNetzwerkDienst(ablage)
        val token = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = "Anna")).sessionToken
        val router = SpielNetzwerkRouter(dienst)
        val json = kotlinx.serialization.json.Json { classDiscriminator = "art" }
        fun abfragen(pfad: String): String {
            val antwort = router.bearbeiten(NetzwerkAnfrage("GET", "/api/v1/games/7/$pfad",
                mapOf("Authorization" to "Bearer $token")))
            assertEquals(antwort.inhalt, 200, antwort.status)
            return antwort.inhalt
        }
        assertFalse(abfragen("observation").contains("\"rundenwerte\""))
        val sicht = json.decodeFromString<SpielBeobachtungAntwortDto>(abfragen("observation?spieler=Anna&rundenwerte=1"))
        assertEquals(werte, sicht.rundenwerte)
        assertFalse(abfragen("observation?rundenwerte=1").contains("kapitalverlauf"))
        val kapital = json.decodeFromString<SpielBeobachtungAntwortDto>(abfragen("observation?kapital=1")).kapitalverlauf!!
        assertEquals(sicht.beobachtung.spieler.map { it.id }, kapital.map { it.id })
        assertEquals(sicht.beobachtung.spieler.map { it.marktwert }, kapital.map { it.punkte.single().marktwert })
        assertFalse(abfragen("observation?rundenwerte=1").contains("\"zwischenpreise\""))
        assertFalse(abfragen("observation").contains("\"bankangebote\""))
        val mitZuegen = json.decodeFromString<SpielBeobachtungAntwortDto>(
            abfragen("observation?rundenwerte=1&zwischenpreise=1&bankdetails=1"))
        assertEquals(0, mitZuegen.beobachtung.bankangebote?.size)
        assertEquals(mapOf(Rohstoff.BRETTER to Geld.mark(13)), mitZuegen.beobachtung.preisHistorie.single().zwischenpreise)
        val neu = dienst.planAendern(7, token, null,
            PlanAendernAnfrageDto(expectedRevision = sicht.revision), mitRundenwerten = true, mitZwischenpreisen = true, mitBankdetails = true)
        assertEquals(mitZuegen.beobachtung.bankangebote, neu.beobachtung.bankangebote)
        assertEquals(werte, neu.rundenwerte)
        assertEquals(mitZuegen.beobachtung.preisHistorie, neu.beobachtung.preisHistorie)
    }

    @Test
    fun rueckabwicklungBrauchtBeideGeraeteUndGibtReservierungFrei() = runBlocking {
        val dritte = Spieler(SpielerId("Clara"), "Clara")
        val sitzung = de.teutonstudio.zentralbank.anwendung.SpielSitzung(
            start.copy(aktiverSpieler = anna, spieler = start.spieler + dritte, rundenzähler = 2).neuesRegelprofil())
        sitzung.lokalerVertrag(SpielAktion.HandelsangebotErstellen(anna, bert,
            angeboteneRohstoffe = mapOf(Rohstoff.BRETTER to 1), geforderterGeldbetrag = Geld.mark(2), kuerzel = "A"), "B").getOrThrow()
        val id = sitzung.planFuer(anna)!!.eintraege.single().id
        val ablage = ArbeitsspeicherSpielAblage()
        ablage.spielSpeichern(sitzung.alsGespeichertesSpiel(7))
        val dienst = SpielNetzwerkDienst(ablage)
        val a = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = "Anna")).sessionToken
        val b = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = "Bert")).sessionToken
        val c = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = "Clara")).sessionToken
        suspend fun senden(token: String, art: Bereichsauftrag.Art, zeichen: String) = dienst.planAendern(
            7, token, null, PlanAendernAnfrageDto(expectedRevision = dienst.beobachten(7, token).revision,
                bereich = Bereichsauftrag(art, schritte = setOf(id), unterschrift = zeichen)), mitPlanVerlauf = true)
        assertTrue(runCatching { senden(a, Bereichsauftrag.Art.AUSPLANEN, "") }.isFailure)
        assertTrue(runCatching { senden(b, Bereichsauftrag.Art.GEGENZEICHNEN, "B") }.isFailure)
        val offen = senden(a, Bereichsauftrag.Art.RUECKABWICKLUNG, "Anna")
        assertEquals(id, offen.plan!!.eintraege.single().id)
        assertEquals(Geld.mark(2), offen.planVerlauf!!.bereiche.single().ende.geld)
        assertEquals("Anna", dienst.beobachten(7, b).gegenzeichnungen.single().unterschrift)
        val clara = dienst.beobachten(7, c)
        assertTrue(clara.gegenzeichnungen.isEmpty())
        assertTrue(clara.beobachtung.handelsbelege.isEmpty())
        assertEquals(offen.beobachtung.handelsbelege.single(), clara.beobachtung.fremdeVertraege.handel.single())
        assertEquals(0, offen.beobachtung.fremdeVertraege.anzahl)
        for (falsch in listOf(a, c)) assertTrue(runCatching { senden(falsch, Bereichsauftrag.Art.GEGENZEICHNEN, "B") }.isFailure)
        assertTrue(runCatching { senden(b, Bereichsauftrag.Art.GEGENZEICHNEN, " ") }.isFailure)
        senden(b, Bereichsauftrag.Art.ABBRECHEN, "")
        assertTrue(dienst.beobachten(7, b).gegenzeichnungen.isEmpty())
        senden(a, Bereichsauftrag.Art.RUECKABWICKLUNG, "Anna")
        senden(b, Bereichsauftrag.Art.GEGENZEICHNEN, "Bert")
        val neu = dienst.beobachten(7, a, mitPlanVerlauf = true)
        assertEquals(0, dienst.beobachten(7, c).beobachtung.fremdeVertraege.anzahl)
        assertTrue(neu.plan!!.eintraege.isEmpty())
        assertEquals(EinigungsStatus.AUFGEHOBEN, neu.einigungen.single().status)
        assertEquals(Geld.NULL, neu.planVerlauf!!.bereiche.single().ende.geld)
        assertEquals(2, neu.beobachtung.freiVerfuegbar!!.rohstoffe[Rohstoff.BRETTER])
        assertEquals("Bert", neu.plan!!.rueckabwicklungen.single().gegenzeichnung)
        assertTrue(runCatching { senden(b, Bereichsauftrag.Art.GEGENZEICHNEN, "Bert") }.isFailure)
    }

    @Test
    fun vertragImZugplanIstAuchFuerDritteImArchiv() = runBlocking {
        val dritte = Spieler(SpielerId("Clara"), "Clara")
        val sitzung = de.teutonstudio.zentralbank.anwendung.SpielSitzung(
            start.copy(aktiverSpieler = anna, spieler = start.spieler + dritte, rundenzähler = 2).neuesRegelprofil())
        val zeichnung = AnleiheZeichnung("Urkunde", AnleiheUnterschriften("Verkäufer", "Käufer"))
        sitzung.planungsAktionAnwenden(SpielAktion.AnleiheEmittieren(anna, Geld.cent(125), 200, 3,
            Geld.cent(3), KontoId.Spieler(bert), zeichnung = zeichnung)).getOrThrow()
        val ablage = ArbeitsspeicherSpielAblage()
        ablage.spielSpeichern(sitzung.alsGespeichertesSpiel(7))
        val dienst = SpielNetzwerkDienst(ablage)
        for (person in listOf(anna, bert, dritte.id)) {
            val token = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = person.wert)).sessionToken
            val sicht = dienst.beobachten(7, token, mitBankdetails = true).beobachtung
            assertNotNull(sicht.finanzierung)
            if (person == dritte.id) {
                assertTrue(sicht.anleiheVertraege.isEmpty())
                assertEquals(zeichnung.vertrag, sicht.fremdeVertraege.anleihen.single().unterschriften)
            } else {
                assertEquals(0, sicht.fremdeVertraege.anzahl)
                val vertrag = sicht.anleiheVertraege.single()
                assertEquals(zeichnung.vertrag, vertrag.unterschriften)
                assertEquals(zeichnung.emittent, vertrag.anleihe.emittentenZeichen)
                assertEquals(Geld.cent(3), vertrag.anleihe.zinsbetrag)
            }
        }
    }

    @Test
    fun rohstoffvorschauIstOptionalUndNurFuerDenEigenenPlanSichtbar() = runBlocking {
        val ablage = ArbeitsspeicherSpielAblage()
        ablage.spielSpeichern(GespeichertesSpiel(7, start.copy(dualzugRegelnAktiv = true)))
        val dienst = SpielNetzwerkDienst(ablage)
        val a = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = "Anna"))
        val b = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = "Bert"))
        val angebot = SpielAktion.HandelsangebotErstellen(anna, bert,
            angeboteneRohstoffe = mapOf(Rohstoff.BRETTER to 1), geforderterGeldbetrag = Geld.mark(1))
        val offen = dienst.aktionAusfuehren(7, a.sessionToken, AktionAusfuehrenAnfrageDto(
            aktion = angebot.zuDto(), expectedRevision = 0))
        val id = ablage.spielLaden(7)!!.aktuellerZustand().handelsAngebote.single().id
        dienst.aktionAusfuehren(7, b.sessionToken, AktionAusfuehrenAnfrageDto(
            aktion = SpielAktion.HandelsangebotAnnehmen(bert, id).zuDto(), expectedRevision = offen.revision))
        assertNull(dienst.beobachten(7, a.sessionToken).rohstoffPlan)
        assertNull(dienst.beobachten(7, b.sessionToken, mitRohstoffPlan = true).rohstoffPlan)
        assertNull(dienst.beobachten(7, a.sessionToken).planVerlauf)
        assertNull(dienst.beobachten(7, b.sessionToken, mitPlanVerlauf = true).planVerlauf)
        val eigeneSicht = dienst.beobachten(7, a.sessionToken, mitRohstoffPlan = true, mitPlanVerlauf = true)
        val verlauf = requireNotNull(eigeneSicht.planVerlauf)
        assertEquals(2, verlauf.anfang.rohstoffe[Rohstoff.BRETTER])
        assertEquals(1, verlauf.nachSchritt.values.single().rohstoffe[Rohstoff.BRETTER])
        assertEquals(2, eigeneSicht.rohstoffPlan?.phasenstart?.get(Rohstoff.BRETTER))
        assertEquals(1, eigeneSicht.rohstoffPlan?.mitPlan?.get(Rohstoff.BRETTER))
        val aktualisiert = dienst.planAendern(7, a.sessionToken, null,
            PlanAendernAnfrageDto(expectedRevision = eigeneSicht.revision), mitRohstoffPlan = true)
        assertEquals(2, aktualisiert.rohstoffPlan?.mitPlan?.get(Rohstoff.BRETTER))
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
            marktpreise = mapOf(Rohstoff.BRETTER to Geld.mark(10)),
        )
        val ordner = java.nio.file.Files.createTempDirectory("lager-wlan")
        val ablage = de.teutonstudio.zentralbank.adapter.json.JsonDateiSpielAblage(ordner)
        ablage.spielSpeichern(GespeichertesSpiel(7, basis))
        val dienst = SpielNetzwerkDienst(ablage)
        val a = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = "Anna"))
        val b = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = "Bert"))
        val aktion = SpielAktion.LagerAktion.Verlagern(anna, KartenOrt.Ecke(haupt), KartenOrt.Feld(feld),
            mapOf(Rohstoff.BRETTER to 1))
        val anfrage = LagerberichtAnfrageDto(expectedRevision = 0, aktion = aktion)
        val bericht = dienst.lagerbericht(7, a.sessionToken, null, anfrage)
        assertEquals(Geld.cent(2), bericht.gebuehr)
        assertTrue(runCatching { dienst.lagerbericht(7, b.sessionToken, null, anfrage) }.isFailure)
        val geplant = dienst.aktionAusfuehren(7, a.sessionToken, AktionAusfuehrenAnfrageDto(
            aktion = aktion.copy(erwarteteGebuehr = bericht.gebuehr).zuDto(), expectedRevision = 0,
        ))
        assertTrue(ablage.spielLaden(7)!!.ereignisse.isEmpty())
        val liste = dienst.beobachten(7, a.sessionToken).beobachtung.lager!!
        assertEquals(listOf(1, 1), liste.eigeneLager.map { it.bestand[Rohstoff.BRETTER] })
        assertNull(liste.lagerNachPlan)
        val router = SpielNetzwerkRouter(dienst)
        fun vorschau(token: String): SpielBeobachtungAntwortDto {
            val antwort = router.bearbeiten(NetzwerkAnfrage("GET", "/api/v1/games/7/observation?lagerplan=1",
                mapOf("Authorization" to "Bearer $token")))
            assertEquals(antwort.inhalt, 200, antwort.status)
            return kotlinx.serialization.json.Json { classDiscriminator = "art" }.decodeFromString(antwort.inhalt)
        }
        assertEquals(liste.eigeneLager, vorschau(a.sessionToken).beobachtung.lager!!.lagerNachPlan)
        assertNull(vorschau(b.sessionToken).beobachtung.lager!!.lagerNachPlan)
        assertTrue(runCatching { dienst.lagerbericht(7, a.sessionToken, null, anfrage) }.exceptionOrNull() is RevisionKonflikt)
        dienst.aktionAusfuehren(7, a.sessionToken, AktionAusfuehrenAnfrageDto(
            aktion = SpielAktion.ZugBeenden.zuDto(), expectedRevision = geplant.revision,
        ))
        val replay = de.teutonstudio.zentralbank.adapter.json.JsonDateiSpielAblage(ordner)
            .spielLaden(7)!!.aktuellerZustand()
        assertEquals(Geld.cent(2), replay.bankkonto)
        assertEquals(1, replay.lagerwirtschaft!!.gebaeude.single().bestand[Rohstoff.BRETTER])
    }

    @Test
    fun startaufstellungWirdAlsEinKommandoUebernommen() = runBlocking {
        val hexagon = KartenHexagon(radius = 3)
        val rest = mapOf(BauteilTyp.HAUPTBAHNHOF to 1, BauteilTyp.EISENBAHNLINIE to 1)
        val basis = SpielZustand(
        einzelzug = true, dualzugRegelnAktiv = true,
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
    fun unterschriftenSindSitzUndRevisionZugeordnetUndUeberstehenNeustart() = runBlocking {
        val krieg = Konflikt(anna, bert, KriegId("krieg"))
        val sieg = Belagerungssieg(krieg.id, KartenEcke(0, 0), EckGebaeudeTyp.HAFEN, anna, bert,
            3, mapOf(Rohstoff.KOHLE to 3))
        val ablage = ArbeitsspeicherSpielAblage()
        ablage.spielSpeichern(GespeichertesSpiel(7, start.copy(rundenzähler = 5, konflikte = setOf(krieg),
            offeneSiege = listOf(sieg)), ereignisse = listOf(SpielEreignis.BelagerungGewonnen(krieg.id))))
        val dienst = SpielNetzwerkDienst(ablage)
        val a = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = "Anna"))
        val b = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = "Bert"))
        val v = dienst.beobachten(7, a.sessionToken).beobachtung.kriegsurkunden.single().vertrag
        fun anfrage(id: SpielerId, revision: Long?) = AktionAusfuehrenAnfrageDto(
            aktion = SpielAktion.KriegsurkundeBeantworten(id, v.id, 1, zeichen = id.wert).zuDto(),
            expectedRevision = revision)
        val revision = ablage.spielLaden(7)!!.revision
        val angeboten = dienst.aktionAusfuehren(7, a.sessionToken, anfrage(anna, revision))
        val beleg = dienst.beobachten(7, b.sessionToken).beobachtung.kriegsurkunden.single()
        val dritte = SpielerId("Clara")
        assertTrue(ablage.spielLaden(7)!!.aktuellerZustand().fremdeVertraegeFuer(dritte).frieden.isEmpty())
        assertTrue(beleg.darfZeichnen(bert))
        assertEquals(setOf(anna), beleg.unterschriften.keys)
        val antwort = anfrage(bert, angeboten.revision)
        assertTrue(runCatching { dienst.aktionAusfuehren(7, a.sessionToken, antwort) }.isFailure)
        assertTrue(runCatching { dienst.aktionAusfuehren(7, b.sessionToken, anfrage(bert, null)) }.isFailure)
        assertTrue(runCatching { dienst.aktionAusfuehren(7, b.sessionToken, anfrage(bert, revision)) }
            .exceptionOrNull() is RevisionKonflikt)
        dienst.aktionAusfuehren(7, b.sessionToken, antwort)
        val json = kotlinx.serialization.json.Json { classDiscriminator = "art" }
        val text = json.encodeToString(GespeichertesSpiel.serializer(), ablage.spielLaden(7)!!)
        val neu = json.decodeFromString(GespeichertesSpiel.serializer(), text).aktuellerZustand()
        assertTrue(neu.konflikte.isEmpty())
        assertEquals(krieg.teilnehmer, neu.kriegsurkunden.single().unterschriften.keys)
        assertEquals(neu.kriegsurkunden, neu.fremdeVertraegeFuer(dritte).frieden)
        assertEquals(listOf(sieg), neu.kriegsurkunden.single().siege)
        assertEquals(neu.friedensvertraege.single(), neu.kriegsurkunden.single().vertrag)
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
                angeboteneRohstoffe = mapOf(Rohstoff.BRETTER to 1), geforderterGeldbetrag = Geld.mark(1)).zuDto()))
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
