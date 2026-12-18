package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.Bereichsauftrag
import org.junit.Assert.*
import org.junit.Test

class BotHandelTest {
    private val bot = SpielerId("Bot")
    private val mensch = SpielerId("Mensch")
    private val dritte = SpielerId("Dritte")
    private val ware = Rohstoff.NAHRUNG
    private fun sitzung(aktiv: SpielerId = mensch) = SpielSitzung(SpielZustand(
        spieler = listOf(
            Spieler(bot, "Bot", geldkonto = Geld.mark(100), rohstoffe = mapOf(ware to 32), steuerung = SpielerSteuerung.BOT),
            Spieler(mensch, "Mensch", geldkonto = Geld.mark(100), rohstoffe = mapOf(ware to 10)),
            Spieler(dritte, "Dritte", geldkonto = Geld.mark(100))),
        aktiverSpieler = aktiv, rundenzähler = 3,
        zugStatus = ZugStatus(7, aktiv, ZugPhase.Zug, ProzugStatus(begonnen = true)),
        marktpreise = mapOf(ware to Geld.mark(2)),
    ).neuesRegelprofil())
    private val kauf = SpielAktion.HandelsangebotErstellen(mensch, bot,
        geforderteRohstoffe = mapOf(ware to 2), angebotenerGeldbetrag = Geld.mark(5))
    private val verkauf = SpielAktion.HandelsangebotErstellen(bot, mensch,
        angeboteneRohstoffe = mapOf(ware to 2), geforderterGeldbetrag = Geld.mark(4))

    @Test fun ungedeckteDirektangeboteWerdenFreigegebenTeilverkaufBleibtOffen() {
        val s = sitzung(bot)
        s.planungsAktionAnwenden(verkauf.copy(geforderterGeldbetrag = Geld.mark(120))).getOrThrow()
        s.planungsAktionAnwenden(SpielAktion.HandelsangebotErstellen(bot, mensch,
            angebotenerGeldbetrag = Geld.mark(1), geforderteRohstoffe = mapOf(ware to 11))).getOrThrow()
        assertTrue(s.zustand.handelsAngebote.all { it.status == HandelsAngebotStatus.ABGELEHNT })
        assertEquals(32, s.zustand.frei(bot).rohstoffe[ware])
        assertEquals(Geld.mark(100), s.zustand.frei(bot).geld)
        s.planungsAktionAnwenden(verkauf.copy(geforderterGeldbetrag = Geld.mark(120), mindestabnahme = 1)).getOrThrow()
        assertEquals(HandelsAngebotStatus.OFFEN, s.zustand.handelsAngebote.last().status)
    }

    @Test fun zweiStaemmeKostenBeiAllenProfilenAuchInZweiVertraegenSechzehnCent() {
        val hex = KartenHexagon(radius = 2)
        val karte = Spielkarte(id = "wald", name = "Wald", hexagon = hex,
            gelaendefelder = hex.felder().take(12).map { GelaendeFeld(it, GelaendeTyp.WALD) })
        for (profil in BotProfil.entries) {
            val basis = sitzung().zustand
            val s = SpielSitzung(basis.copy(karte = karte, spieler = basis.spieler.map {
                if (it.id != bot) it else it.copy(botProfil = profil, geldkonto = Geld.mark(1),
                    rohstoffe = it.rohstoffe + (Rohstoff.STAMM to 30))
            }))
            fun angebot(n: Int) = s.botAngeboteEinholen(mensch, Rohstoff.STAMM, n, true)
                .single { it.geforderteRohstoffe[Rohstoff.STAMM] == n }
            val paket = angebot(2)
            assertEquals(Geld.cent(16), paket.angebotenerGeldbetrag)
            repeat(2) {
                val einzeln = angebot(1)
                assertEquals(Geld.cent(8), einzeln.angebotenerGeldbetrag)
                val zusage = s.botHandel(einzeln).getOrThrow() as BotHandelsergebnis.Gegenangebot
                assertTrue(zusage.unveraendert)
                s.botHandel(SpielAktion.HandelsangebotAnnehmen(mensch, zusage.id, kuerzel = "M")).getOrThrow()
            }
            assertEquals(basis.frei(mensch).geld - paket.angebotenerGeldbetrag, s.vorschauZustand.frei(mensch).geld)
            assertTrue(s.vorschauZustand.zugHandel.isEmpty())
        }
    }

    @Test fun bauangeboteZeigenAlleLieferantenAuchBeiTeilbestandUndBegrenztemBudget() {
        val basis = sitzung().zustand
        val s = SpielSitzung(basis.copy(spieler = basis.spieler.map {
            when (it.id) {
                mensch -> it.copy(geldkonto = Geld.mark(6))
                dritte -> it.copy(steuerung = SpielerSteuerung.BOT, rohstoffe = mapOf(ware to 2))
                else -> it
            }
        }))
        val revision = s.revision
        val bedarf = mapOf(ware to 5, Rohstoff.BRETTER to 2)
        val angebote = s.bauangeboteEinholen(mensch, bedarf)
        assertEquals(mapOf(bot to 3, dritte to 2), angebote.associate { it.empfaenger to it.geforderteRohstoffe.getValue(ware) })
        assertEquals(revision, s.revision)
        assertTrue(s.zustand.handelsAngebote.isEmpty())
        val teil = angebote.single { it.empfaenger == dritte }
        assertEquals(Geld.mark(4), teil.angebotenerGeldbetrag)
        val zusage = s.botHandel(teil).getOrThrow() as BotHandelsergebnis.Gegenangebot
        s.botHandel(SpielAktion.HandelsangebotAnnehmen(mensch, zusage.id, kuerzel = "M")).getOrThrow()
        val rest = s.bauangeboteEinholen(mensch, mapOf(ware to 3)).single()
        assertEquals(bot, rest.empfaenger)
        assertEquals(mapOf(ware to 1), rest.geforderteRohstoffe)
    }

    @Test fun inlandskaufZeigtKleinerePaketeJeLieferantUndBudget() {
        val basis = sitzung().zustand
        val s = SpielSitzung(basis.copy(spieler = basis.spieler.map {
            when (it.id) {
                mensch -> it.copy(geldkonto = Geld.mark(6))
                dritte -> it.copy(steuerung = SpielerSteuerung.BOT, rohstoffe = mapOf(ware to 2))
                else -> it
            }
        }))
        val angebote = s.botAngeboteEinholen(mensch, ware, Int.MAX_VALUE, true)
        assertEquals(mapOf(bot to listOf(3, 1), dritte to listOf(2, 1)),
            angebote.groupBy({ it.empfaenger }, { it.geforderteRohstoffe.getValue(ware) }))
        assertTrue(angebote.all { it.geforderteRohstoffe.keys == setOf(ware) && it.angebotenerGeldbetrag <= Geld.mark(6) })
        assertTrue(s.botAngeboteEinholen(mensch, Rohstoff.EISEN, 1, true).isEmpty())
    }

    @Test fun inlandsverkaufPrueftDenBedarfAuchWennDerWunschDenEigenenVorratUeberschreitet() {
        val basis = sitzung().zustand
        val hex = KartenHexagon(radius = 3)
        val s = SpielSitzung(basis.copy(spieler = basis.spieler.map {
            if (it.id == bot) it.copy(rohstoffe = mapOf(ware to 1)) else it
        }, karte = Spielkarte(id = "bedarf", name = "Bedarf", hexagon = hex,
            gelaendefelder = hex.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) },
            belegung = KartenBelegung(ecken = listOf(EckBelegung(KartenEcke(0, 0), EckGebaeudeTyp.HAUPTBAHNHOF, bot))))))
        val angebote = s.botAngeboteEinholen(mensch, ware, 99, false)
        assertEquals(listOf(2, 1), angebote.map { it.angeboteneRohstoffe.getValue(ware) })
        assertEquals(Geld.mark(4), angebote.first().geforderterGeldbetrag)
        assertEquals(angebote.reversed(), s.botAngeboteEinholen(mensch, ware, 1, false))
    }

    @Test fun preisanfrageVeraendertNichtsUndLaesstSichAbschliessen() {
        val s = sitzung()
        val vorher = s.revision
        val treffer = s.botAngeboteEinholen(mensch, ware, 2, true)
        assertEquals(listOf(2, 32, 1), treffer.map { it.geforderteRohstoffe.getValue(ware) })
        val alternativ = s.botAngeboteEinholen(mensch, ware, 99, true)
        assertEquals(treffer.drop(1), alternativ)
        val entwurf = alternativ.first()
        assertTrue(entwurf.kuerzel.isEmpty())
        assertEquals(Geld.mark(64), entwurf.angebotenerGeldbetrag)
        assertEquals(vorher, s.revision)
        assertTrue(s.zustand.handelsAngebote.isEmpty())
        val zusage = s.botHandel(entwurf).getOrThrow() as BotHandelsergebnis.Gegenangebot
        assertTrue(zusage.unveraendert)
        assertTrue(s.botHandel(SpielAktion.HandelsangebotAnnehmen(mensch, zusage.id, kuerzel = "M"))
            .getOrThrow() is BotHandelsergebnis.Vereinbart)
    }

    @Test fun botKannNochNichtGebuchtenErloesNichtErneutAnbieten() {
        val s = sitzung(bot)
        s.planungsAktionAnwenden(verkauf.copy(kuerzel = "B")).getOrThrow()
        val id = s.zustand.handelsAngebote.single().id
        s.botHandel(SpielAktion.HandelsangebotAnnehmen(mensch, id, kuerzel = "M")).getOrThrow()
        assertEquals(Geld.mark(100), s.zustand.frei(bot).geld)
        assertEquals(Geld.mark(104), s.vorschauZustand.frei(bot).geld)
        val markt = SpielAktion.HandelsangebotErstellen(bot, geforderteRohstoffe = mapOf(Rohstoff.BRETTER to 1),
            angebotenerGeldbetrag = Geld.mark(104))
        val bots = BotKoordinator(s) { _, _, _, _ -> BotEntscheidung(markt, "Marktangebot") }
        assertTrue(bots.schritt(interaktiv = true))
        assertEquals(mensch, s.zustand.aktiverSpieler)
        assertEquals(Geld.mark(104), s.zustand.frei(bot).geld)
        assertEquals(HandelsAngebotStatus.ANGENOMMEN, s.zustand.handelsAngebote.single().status)
        assertEquals(1, s.zustand.handelsbelege.size)
    }

    @Test fun manuellerAbschlussSchuetztOffeneUndUnterschriebeneVertraege() {
        val s = sitzung(bot)
        val bots = BotKoordinator(s)
        assertTrue(bots.pausiertenZugBeenden(bot, 7).isFailure)
        s.planungsAktionAnwenden(verkauf.copy(kuerzel = "B")).getOrThrow()
        val id = s.zustand.handelsAngebote.single().id
        bots.pause(true)
        assertEquals(bot, bots.status().manuellerZug)
        assertTrue(bots.pausiertenZugBeenden(bot, 6).isFailure)
        assertTrue(bots.pausiertenZugBeenden(mensch, 7).isFailure)
        assertNull(bots.status().handelsblatt)
        assertTrue(bots.pausiertenZugBeenden(bot, 7).isFailure)
        assertTrue(bots.status().letzteChance)
        assertEquals(id, bots.status().handelsblatt)
        assertNull(bots.status().manuellerZug)
        assertTrue(bots.pausiertenZugBeenden(bot, 7).isFailure)
        s.botHandel(SpielAktion.HandelsangebotAnnehmen(mensch, id, kuerzel = "M")).getOrThrow()
        val geladen = s.alsGespeichertesSpiel(1).sitzung()
        val weiter = BotKoordinator(geladen)
        assertEquals(bot, weiter.status().manuellerZug)
        assertTrue(geladen.planEintragAendern(bot, geladen.planFuer(bot)!!.eintraege.single().id).isFailure)
        weiter.pausiertenZugBeenden(bot, 7).getOrThrow()
        assertFalse(weiter.status().pausiert)
        assertEquals(mensch, geladen.zustand.aktiverSpieler)
        assertTrue(weiter.pausiertenZugBeenden(bot, 7).isFailure)
        assertEquals(1, geladen.zustand.handelsbelege.size)
        assertEquals(Geld.mark(104), geladen.zustand.frei(bot).geld)
        assertEquals(SpielerSteuerung.BOT, geladen.zustand.spieler.first().steuerung)
        weiter.pause(true)
        assertNull(weiter.status().manuellerZug)
    }

    @Test fun annahmeIstFestUndWirdNurEinmalGebucht() {
        val s = sitzung()
        val rev = s.revision
        assertTrue(s.botHandel(kauf.copy(kuerzel = "M")).isFailure)
        assertEquals(rev, s.revision)
        val zusage = s.botHandel(kauf).getOrThrow() as BotHandelsergebnis.Gegenangebot
        assertTrue(zusage.unveraendert)
        assertTrue(s.botHandel(kauf, rev).isFailure)
        val offen = s.alsGespeichertesSpiel(1).sitzung()
        assertEquals(zusage.id, offen.botFortschritt.handelsblatt)
        assertTrue(offen.vorschauZustand.handelsbelege.isEmpty())
        assertTrue(offen.einigungen.isEmpty())
        assertEquals("Bot · Bot", offen.zustand.handelsAngebote.last().kuerzel)
        assertTrue(offen.botHandel(SpielAktion.HandelsangebotAnnehmen(mensch, zusage.id)).isFailure)
        val vertrag = offen.botHandel(SpielAktion.HandelsangebotAnnehmen(mensch, zusage.id, kuerzel = "M")).getOrThrow()
        assertTrue(vertrag.toString(), vertrag is BotHandelsergebnis.Vereinbart)
        assertTrue(offen.planFuer(mensch)!!.eintraege.single().fest)
        val beleg = offen.vorschauZustand.handelsbelege.single()
        assertEquals("M", beleg.gegenzeichnung)
        assertEquals("Bot · Bot", beleg.leistung.kuerzel)
        assertFalse(BotKoordinator(offen).schritt(true))
        val geladen = offen.alsGespeichertesSpiel(1).sitzung()
        geladen.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        assertEquals(listOf(beleg), geladen.zustand.handelsbelege)
    }

    @Test fun botUnterzeichnetDieAufhebungMitSeinemEigenenZeichen() {
        val s = sitzung()
        val zusage = s.botHandel(kauf).getOrThrow() as BotHandelsergebnis.Gegenangebot
        s.botHandel(SpielAktion.HandelsangebotAnnehmen(mensch, zusage.id, kuerzel = "M")).getOrThrow()
        val id = s.planFuer(mensch)!!.eintraege.single().id
        s.bereichAendern(mensch, Bereichsauftrag(Bereichsauftrag.Art.RUECKABWICKLUNG,
            schritte = setOf(id), unterschrift = "M")).getOrThrow()
        val vertrag = s.planFuer(mensch)!!.rueckabwicklungen.single()
        assertEquals("Bot · Bot", vertrag.gegenzeichnung)
        assertTrue(vertrag.fertig)
        assertTrue(s.vorschauZustand.handelsbelege.isEmpty())
    }

    @Test fun neuerPreisErfordertErneuteFreigabe() {
        val s = sitzung()
        val ergebnis = s.botHandel(kauf.copy(angebotenerGeldbetrag = Geld.mark(1))).getOrThrow()
        assertTrue(ergebnis.toString(), ergebnis is BotHandelsergebnis.Gegenangebot)
        val id = (ergebnis as BotHandelsergebnis.Gegenangebot).id
        val geladen = s.alsGespeichertesSpiel(1).sitzung()
        assertEquals(id, geladen.botFortschritt.handelsblatt)
        val angebot = geladen.zustand.handelsAngebote.single { it.id == id }
        assertEquals(kauf.geforderteRohstoffe, angebot.angeboteneRohstoffe)
        assertTrue(angebot.geforderterGeldbetrag > Geld.mark(1))
        assertTrue(geladen.vorschauZustand.handelsbelege.isEmpty())
        val antwort = SpielAktion.HandelsangebotAnnehmen(mensch, id, kuerzel = "OK")
        assertTrue(geladen.botHandel(antwort).getOrThrow() is BotHandelsergebnis.Vereinbart)
        assertTrue(geladen.botHandel(antwort).isFailure)
        assertNull(geladen.botFortschritt.handelsblatt)
    }

    @Test fun zuGrosseBestellungErhaeltEinKleineresPaketDerselbenWare() {
        val s = sitzung()
        val antwort = s.botHandel(kauf.copy(geforderteRohstoffe = mapOf(ware to 40),
            angebotenerGeldbetrag = Geld.mark(80))).getOrThrow()
        assertTrue(antwort.toString(), antwort is BotHandelsergebnis.Gegenangebot)
        val neu = s.zustand.handelsAngebote.single { it.status == HandelsAngebotStatus.OFFEN }
        assertEquals(setOf(ware), neu.angeboteneRohstoffe.keys)
        assertTrue(neu.angeboteneRohstoffe.getValue(ware) in 1..32)
        assertTrue(neu.geforderteRohstoffe.isEmpty())
        assertTrue(neu.geforderterGeldbetrag > Geld.NULL)
        assertTrue(s.botHandel(kauf).isFailure)
        assertTrue(s.botHandel(SpielAktion.HandelsangebotAblehnen(mensch, neu.id)).isSuccess)
        assertEquals(32, s.zustand.frei(bot).rohstoffe[ware])
    }

    @Test fun keinBestandFuehrtZurAblehnung() {
        val s = sitzung()
        val antwort = s.botHandel(kauf.copy(geforderteRohstoffe = mapOf(Rohstoff.STAHL to 1))).getOrThrow()
        assertTrue(antwort is BotHandelsergebnis.Abgelehnt)
        assertTrue(s.zustand.handelsAngebote.single().kuerzel.isBlank())
        assertNull(s.botFortschritt.handelsblatt)
        assertTrue(s.vorschauZustand.handelsbelege.isEmpty())
        assertEquals(HandelsAngebotStatus.ABGELEHNT, s.zustand.handelsAngebote.single().status)
        assertEquals(Geld.mark(100), s.zustand.frei(mensch).geld)
    }

    @Test fun spaeterUndLetzteChanceBisZumBotZugende() {
        val s = sitzung(bot)
        val bots = BotKoordinator(s) { stand, _, _, _ ->
            BotEntscheidung(if (stand.handelsAngebote.isEmpty()) verkauf else SpielAktion.ZugBeenden, "Verkauf")
        }
        assertTrue(bots.schritt(true))
        val id = requireNotNull(s.botFortschritt.handelsblatt) { s.botFortschritt }
        assertFalse(bots.schritt(true))
        bots.zurueckstellen(id, false)
        assertFalse(bots.schritt(true))
        assertTrue(s.botFortschritt.toString(), s.botFortschritt.letzteChance)
        val geladen = s.alsGespeichertesSpiel(1).sitzung()
        assertEquals(id, geladen.botFortschritt.handelsblatt)
        val weiter = BotKoordinator(geladen) { _, _, _, _ -> BotEntscheidung(SpielAktion.ZugBeenden, "Fertig") }
        weiter.zurueckstellen(id, true)
        assertTrue(weiter.schritt(true))
        assertEquals(mensch, geladen.zustand.aktiverSpieler)
        assertEquals(HandelsAngebotStatus.ABGELAUFEN, geladen.zustand.handelsAngebote.single().status)
        assertTrue(geladen.botHandel(SpielAktion.HandelsangebotAnnehmen(mensch, id, kuerzel = "M")).isFailure)
    }

    @Test fun zehnCentStattAchtBleibenAuchBeiHoehererNeubewertungEineVerbesserung() {
        val s = sitzung(bot)
        s.planungsAktionAnwenden(verkauf.copy(kuerzel = "B", geforderterGeldbetrag = Geld.cent(8))).getOrThrow()
        val id = s.zustand.handelsAngebote.single().id
        val antwort = s.botHandel(kauf.copy(gegenangebotZu = id, angebotenerGeldbetrag = Geld.cent(10))).getOrThrow()
        assertTrue(antwort is BotHandelsergebnis.Gegenangebot && antwort.unveraendert)
        assertEquals(Geld.cent(10), s.zustand.handelsAngebote.last().geforderterGeldbetrag)
        assertTrue(s.vorschauZustand.handelsbelege.isEmpty())
    }

    @Test fun zehnCentFuerMehrWareSindKeineReinePreisverbesserung() {
        val s = sitzung(bot)
        s.planungsAktionAnwenden(verkauf.copy(kuerzel = "B", geforderterGeldbetrag = Geld.cent(8))).getOrThrow()
        val id = s.zustand.handelsAngebote.single().id
        val antwort = s.botHandel(kauf.copy(gegenangebotZu = id, angebotenerGeldbetrag = Geld.cent(10),
            geforderteRohstoffe = mapOf(ware to 3))).getOrThrow()
        assertFalse(antwort is BotHandelsergebnis.Gegenangebot && antwort.unveraendert)
    }

    @Test fun menschKannImBotZugEinGegenangebotMachen() {
        val s = sitzung(bot)
        s.planungsAktionAnwenden(verkauf.copy(kuerzel = "B")).getOrThrow()
        val id = s.zustand.handelsAngebote.single().id
        val bots = BotKoordinator(s)
        bots.vertragOeffnen(id)
        bots.zurueckstellen(id, false)
        bots.vertragOeffnen(id)
        assertEquals(id, s.botFortschritt.handelsblatt)
        val antwort = s.botHandel(kauf.copy(gegenangebotZu = id)).getOrThrow()
        val zusage = antwort as BotHandelsergebnis.Gegenangebot
        assertTrue(zusage.unveraendert)
        s.botHandel(SpielAktion.HandelsangebotAnnehmen(mensch, zusage.id, kuerzel = "M")).getOrThrow()
        assertTrue(s.planFuer(bot)!!.eintraege.single().fest)
        assertNull(s.botFortschritt.handelsblatt)
        s.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        assertEquals(1, s.zustand.handelsbelege.size)
    }

    @Test fun einAndererBotKannDasDirektangebotNachZugendeNichtAnnehmen() {
        val start = sitzung(bot).zustand
        val s = SpielSitzung(start.copy(spieler = start.spieler.map {
            if (it.id == mensch) it.copy(steuerung = SpielerSteuerung.BOT) else it
        }))
        s.planungsAktionAnwenden(verkauf.copy(kuerzel = "B")).getOrThrow()
        s.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        val a = s.zustand.handelsAngebote.single()
        assertEquals(HandelsAngebotStatus.ABGELAUFEN, a.status)
        assertTrue(s.planungsAktionAnwenden(SpielAktion.HandelsangebotAnnehmen(mensch, a.id, kuerzel = "M")).isFailure)
    }

    @Test fun nachAblehnungKannJederBerechtigteAmMarktplatzKaufen() {
        val s = sitzung(bot)
        s.planungsAktionAnwenden(verkauf.copy(kuerzel = "B")).getOrThrow()
        val direkt = s.zustand.handelsAngebote.single().id
        s.botHandel(SpielAktion.HandelsangebotAblehnen(mensch, direkt)).getOrThrow()
        val neu = BotStrategie().entscheiden(s.vorschauZustand, bot, listOf(SpielAktion.ZugBeenden))!!.aktion
        assertEquals(verkauf.copy(empfaenger = null), neu)
        s.planungsAktionAnwenden((neu as SpielAktion.HandelsangebotErstellen).copy(kuerzel = "B")).getOrThrow()
        s.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        val id = s.zustand.handelsAngebote.last().id
        assertTrue(s.planungsAktionAnwenden(SpielAktion.HandelsangebotAblehnen(mensch, id)).isFailure)
        s.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        assertTrue(s.botHandel(SpielAktion.HandelsangebotAnnehmen(dritte, id, kuerzel = "D")).getOrThrow()
            is BotHandelsergebnis.Vereinbart)
    }

    @Test fun oeffentlichesAngebotBleibtBisZumRundenende() {
        val s = sitzung(bot)
        s.planungsAktionAnwenden(verkauf.copy(empfaenger = null, kuerzel = "B")).getOrThrow()
        s.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        val id = s.zustand.handelsAngebote.single().id
        assertTrue(s.botHandel(SpielAktion.HandelsangebotAblehnen(mensch, id)).isFailure)
        s.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        assertEquals(HandelsAngebotStatus.OFFEN, s.zustand.handelsAngebote.single().status)
        s.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        assertEquals(HandelsAngebotStatus.ABGELAUFEN, s.zustand.handelsAngebote.single().status)
    }

    private fun waldmarkt(partner: SpielerSteuerung): SpielSitzung {
        val hex = KartenHexagon(radius = 5)
        val karte = Spielkarte(id = "wald", name = "Wald", hexagon = hex,
            gelaendefelder = hex.felder().map { GelaendeFeld(it, GelaendeTyp.WALD) })
        val basis = sitzung(bot).zustand
        val waren = mapOf(Rohstoff.STAMM to 3, Rohstoff.BRETTER to 3)
        val s = SpielSitzung(basis.copy(karte = karte, marktpreise = emptyMap(), spieler = listOf(
            basis.spieler.first().copy(rohstoffe = waren),
            basis.spieler.last().copy(steuerung = partner))))
        return s
    }

    @Test fun zweiteWareOhnePreisErscheintOhneWeiterenDialogAmMarkt() {
        val s = waldmarkt(SpielerSteuerung.MENSCH)
        val bots = BotKoordinator(s)
        assertTrue(bots.schritt(true))
        val direkt = requireNotNull(s.botFortschritt.handelsblatt)
        bots.zurueckstellen(direkt, false)
        assertTrue(bots.schritt(true))
        assertNull(s.botFortschritt.handelsblatt)
        val markt = s.zustand.handelsAngebote.single { it.empfaenger == null }
        assertEquals(HandelsAngebotStatus.OFFEN, markt.status)
        assertNotEquals(s.zustand.handelsAngebote.first().angeboteneRohstoffe, markt.angeboteneRohstoffe)
        assertTrue(s.zustand.marktpreise.isEmpty())
    }

    @Test fun botsBildenFehlendePreiseDurchEchteEinzelkaeufe() {
        val s = waldmarkt(SpielerSteuerung.BOT)
        val waren = s.zustand.spieler.first().rohstoffe
        val bots = BotKoordinator(s)
        var schritte = 0
        while (s.zustand.aktiverSpieler == bot && schritte++ < 10)
            assertTrue(s.botFortschritt.meldung, bots.schritt())
        assertEquals(dritte, s.zustand.aktiverSpieler)
        assertEquals(waren.keys, s.zustand.marktpreise.keys)
        assertEquals(2, s.zustand.handelsbelege.size)
        assertEquals(waren.mapValues { 1 }, s.zustand.spieler.last().rohstoffe.filterValues { it > 0 })
    }
}
