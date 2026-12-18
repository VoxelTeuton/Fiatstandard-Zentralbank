package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.*
import de.teutonstudio.zentralbank.fachlogik.auswertung.AussenhandelsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.ZugAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.*
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class EinzelzugTest {
    private val id = Kuestenprobe.bruno
    private val ost = Kuestenprobe.ost
    private val west = Kuestenprobe.west
    private fun start(kohle: Int = 4, getrennt: Boolean = false): SpielZustand {
        val s = Kuestenprobe.start()
        val karte = requireNotNull(s.karte)
        val belegung = karte.belegung
        return s.copy(
            zugStatus = ZugStatus(34, id, ZugPhase.Zug),
            zonenwirtschaftAktiv = true, lagerwirtschaft = Lagerwirtschaft(),
            spieler = s.spieler.map { if (it.id != id) it else it.copy(rohstoffe = rohstoffe(
                Rohstoff.NAHRUNG to 5, Rohstoff.KOHLE to kohle, Rohstoff.SCHWEROEL to 2, Rohstoff.BRETTER to 2,
                Rohstoff.STAHL to 1)) },
            marktpreise = Rohstoff.entries.associateWith { Geld.mark(1) },
            karte = if (!getrennt) karte else karte.copy(belegung = belegung.copy(
                ecken = belegung.ecken + EckBelegung(west, EckGebaeudeTyp.HAFEN, id)))
        )
    }

    private fun SpielSitzung.verlauf() = requireNotNull(planAuswertung(id)!!.verlauf) { planAuswertung(id)!!.konflikte.toString() }
    private fun SpielSitzung.planen(a: SpielAktion) = planungsAktionAnwenden(a).getOrThrow()
    private fun SpielSitzung.import(art: Rohstoff) = planen(SpielAktion.MitAuslandHandeln(id, art, 1,
        AussenhandelsAuswertung.gesamtpreis(vorschauZustand, id, art, 1, AussenhandelsArt.IMPORT), AussenhandelsArt.IMPORT))

    @Test fun langerBauplanPrueftJedeZeileEinmalUndBuchtDenAbriss() {
        val standard = StandardSpielEngine(false)
        var aufrufe = 0
        val engine = object : SpielEngine by standard {
            override fun anwenden(zustand: SpielZustand, aktion: SpielAktion): Result<SpielSchrittErgebnis> {
                aufrufe++
                return standard.anwenden(zustand, aktion)
            }
        }
        val basis = start()
        val s = SpielSitzung(basis.copy(spieler = basis.spieler.map {
            if (it.id != id) it else it.copy(rohstoffe = it.rohstoffe + mapOf(Rohstoff.BRETTER to 50, Rohstoff.STAHL to 50))
        }), engine = engine)
        val kante = KartenKante.zwischen(Kuestenprobe.hbf, KartenEcke(2, -8))
        val paar = listOf(SpielAktion.SchieneBauen(id, kante), SpielAktion.BelegungAbreissen(id, KartenOrt.Kante(kante)))
        s.bauplanAnwenden(List(50) { paar }).getOrThrow()
        assertEquals(100, aufrufe)
        assertEquals(Geld.mark(151), s.vorschauZustand.spieler.first().geldkonto)
        s.planen(SpielAktion.ZugBeenden)
        assertEquals(Geld.mark(151), s.zustand.spieler.first().geldkonto)
        assertEquals(s.zustand, s.alsGespeichertesSpiel(1).aktuellerZustand())
    }

    @Test fun mangelBeruecksichtigtDenPlanUndTrenntDieNetze() {
        val s = SpielSitzung(start(9, getrennt = true))
        fun mangel() = requireNotNull(BeobachtungsAuswertung.fuerSpieler(
            s.vorschauZustand, id, mitLagerplan = true).lager?.fehlendeFolgerunde)
        // Im Hauptbereich bleibt Kohle übrig, der abgetrennte Hafen hat keine.
        assertEquals(1, mangel()[Rohstoff.KOHLE])
        s.planen(SpielAktion.SeewegEinrichten(id, ost, west, frachter = "frachter-1"))
        assertEquals(1, mangel()[Rohstoff.KOHLE])
        s.import(Rohstoff.KOHLE)
        assertFalse(Rohstoff.KOHLE in mangel())
    }

    @Test fun lagerVorschauZeigtDenZugabschlussOhneVorratZuBuchen() {
        val s = SpielSitzung(start())
        fun lager() = requireNotNull(BeobachtungsAuswertung.fuerSpieler(s.vorschauZustand, id, mitLagerplan = true).lager)
        val vorher = lager()
        s.import(Rohstoff.BRETTER)
        val danach = lager()
        assertEquals(vorher.eigeneLager, danach.eigeneLager)
        assertEquals(vorher.lagerNachPlan!!.single().bestand.getOrDefault(Rohstoff.BRETTER, 0) + 1,
            danach.lagerNachPlan!!.single().bestand[Rohstoff.BRETTER])
        assertNull(BeobachtungsAuswertung.fuerSpieler(s.vorschauZustand, id).lager?.lagerNachPlan)
        assertNull(BeobachtungsAuswertung.fuerSpieler(s.vorschauZustand, Kuestenprobe.clara, mitLagerplan = true).lager?.lagerNachPlan)
        s.planen(SpielAktion.ZugBeenden)
        assertEquals(danach.lagerNachPlan, BeobachtungsAuswertung.fuerSpieler(s.zustand, id).lager?.eigeneLager)
    }

    @Test fun rueckabwicklungEinesTeilkaufsAendertKeineAndereUrkunde() {
        val basis = Kuestenprobe.start(stahl = 4)
        val s = SpielSitzung(basis.copy(spieler = basis.spieler.map { it.copy(geldkonto = Geld.mark(100)) }))
        val kaeufer = Kuestenprobe.clara
        s.planen(SpielAktion.HandelsangebotErstellen(id, kaeufer, angeboteneRohstoffe = mapOf(Rohstoff.STAHL to 4),
            geforderterGeldbetrag = Geld.mark(40), mindestabnahme = 1, kuerzel = "B"))
        s.planen(Kuestenprobe.annahme.copy(teilmenge = 1))
        s.planen(Kuestenprobe.annahme)
        val zweiter = s.vorschauZustand.handelsbelege.last()
        val erster = s.planFuer(id)!!.eintraege.first()
        val antrag = Bereichsauftrag(Bereichsauftrag.Art.RUECKABWICKLUNG, schritte = setOf(erster.id), unterschrift = "B")
        s.bereichAendern(id, antrag).getOrThrow()
        s.bereichAendern(kaeufer, antrag.copy(art = Bereichsauftrag.Art.GEGENZEICHNEN, unterschrift = "C")).getOrThrow()
        assertEquals(zweiter, s.vorschauZustand.handelsbelege.single())
        assertEquals(3, zweiter.leistung.angeboteneRohstoffe[Rohstoff.STAHL])
        s.planen(Kuestenprobe.annahme.copy(teilmenge = 1))
        val nummern = listOf("H-12-03-2", "H-12-03-3")
        assertEquals(nummern, s.planFuer(id)!!.eintraege.map { it.einigungId })
        s.planen(SpielAktion.ZugBeenden)
        val neu = Json.decodeFromString<GespeichertesSpiel>(Json.encodeToString(s.alsGespeichertesSpiel(1)))
        assertEquals(nummern, neu.aktuellerZustand().handelsbelege.map { it.nummer })
    }

    @Test fun hafenbauAufDemSeewegBelastetDenStarthafenAuchOhneBahnnetz() {
        val basis = start()
        val karte = requireNotNull(basis.karte)
        val lokal = rohstoffe(Rohstoff.BRETTER to 1, Rohstoff.ZIEGEL to 2, Rohstoff.STAHL to 2,
            Rohstoff.NAHRUNG to 1, Rohstoff.KOHLE to 1, Rohstoff.SCHWEROEL to 1)
        val s = SpielSitzung(basis.copy(
            karte = karte.copy(belegung = karte.belegung.copy(kanten = emptyList())),
            zonenLager = listOf(ZonenLager(id, ost, lokal))))
        s.bauplanAnwenden(listOf(listOf(Kuestenprobe.bau))).getOrThrow()
        val inseln = s.verlauf().bereiche.single { west in it.standorte }
        assertEquals(setOf(ost, west), inseln.standorte)
        assertTrue(inseln.ende.rohstoffe.values.all { it == 0 })
        assertTrue(s.verlauf().sperren.toString(), s.verlauf().sperren.isEmpty())
        s.planen(SpielAktion.ZugBeenden)
        val gespeichert = Json.encodeToString(s.alsGespeichertesSpiel(1))
        val nachher = Json.decodeFromString<GespeichertesSpiel>(gespeichert).aktuellerZustand()
        val belegung = requireNotNull(nachher.karte).belegung
        assertTrue(belegung.kanten.isEmpty())
        assertEquals("frachter-1", belegung.seewege.single().id)
        assertEquals(2, nachher.spieler.first().rohstoffe[Rohstoff.SCHWEROEL])
    }

    @Test fun bauplanMitZukaufBleibtNachLadenUndEinzelentfernungGruppiert() {
        val basis = Kuestenprobe.start().copy(marktpreise = mapOf(Rohstoff.STAHL to Geld.mark(10)))
        val s = SpielSitzung(basis)
        val einkauf = SpielAktion.MitAuslandHandeln(id, Rohstoff.STAHL, 2, Geld.cent(2655), AussenhandelsArt.IMPORT)
        val bau = Kuestenprobe.bau
        assertTrue(s.bauplanAnwenden(listOf(listOf(bau), listOf(bau)), listOf(einkauf)).isFailure)
        assertTrue(s.planFuer(id)!!.eintraege.isEmpty())
        s.bauplanAnwenden(listOf(listOf(bau)), listOf(einkauf)).getOrThrow()
        val schritte = s.planFuer(id)!!.eintraege
        assertEquals(listOf(0, 1), schritte.map { it.bauplan?.vorhaben })
        assertEquals(schritte.first().bauplan!!.id, schritte.last().bauplan!!.id)
        val daten = Json.encodeToString(s.alsGespeichertesSpiel(1))
        val geladen = Json.decodeFromString<GespeichertesSpiel>(daten).sitzung()
        assertEquals(schritte, geladen.planFuer(id)!!.eintraege)
        // Ein entfernter Einkauf darf wie andere Fehlbestände den Abschluss sperren.
        s.planEintragAendern(id, schritte.first().id).getOrThrow()
        assertTrue(s.verlauf().bereiche.any { (it.ende.rohstoffe[Rohstoff.STAHL] ?: 0) < 0 })
        assertTrue(s.planungsAktionAnwenden(SpielAktion.ZugBeenden).isFailure)
        geladen.planEintragAendern(id, schritte.last().id).getOrThrow()
        assertEquals(schritte.take(1), geladen.planFuer(id)!!.eintraege)
        geladen.bauplanAnwenden(listOf(listOf(bau))).getOrThrow()
        assertNotEquals(schritte.first().bauplan!!.id, geladen.planFuer(id)!!.eintraege.last().bauplan!!.id)
    }

    @Test fun aussenhandelsurkundenBleibenEinzelnPrivatUndWerdenBeimLadenRekonstruiert() {
        val s = SpielSitzung(start())
        val ware = Rohstoff.BRETTER
        s.import(ware)
        s.import(ware)
        val export = AussenhandelsAuswertung.gesamtpreis(s.vorschauZustand, id, ware, 1, AussenhandelsArt.EXPORT)
        s.planen(SpielAktion.MitAuslandHandeln(id, ware, 1, export, AussenhandelsArt.EXPORT))
        assertTrue(s.zustand.aussenhandelsbelege.isEmpty())
        val vorschau = s.vorschauZustand.aussenhandelsbelegeFuer(id)
        assertEquals(3, vorschau.size)
        assertTrue(vorschau.all { it.geplant && it.runde == s.zustand.rundenzähler && it.zug == 34L })
        assertTrue(vorschau[1].preis > vorschau[0].preis)
        assertEquals(export, vorschau.last().preis)
        s.planEintragAendern(id, s.planFuer(id)!!.eintraege[1].id).getOrThrow()
        s.planen(SpielAktion.ZugBeenden)
        val neu = Json.decodeFromString<GespeichertesSpiel>(Json.encodeToString(s.alsGespeichertesSpiel(1))).sitzung()
        val wirklich = BeobachtungsAuswertung.fuerSpieler(neu.zustand, id).aussenhandelsbelege
        assertEquals(listOf(vorschau.first(), vorschau.last()).map { it.copy(geplant = false) }, wirklich)
        assertTrue(BeobachtungsAuswertung.fuerSpieler(neu.zustand, Kuestenprobe.clara).aussenhandelsbelege.isEmpty())
    }

    @Test fun inaktiveZeilenBleibenBeimLadenErhaltenUndFehlenImGebuchtenZug() {
        val s = SpielSitzung(start(1))
        val hbf = Kuestenprobe.hbf
        val pause = Bereichsauftrag(Bereichsauftrag.Art.AUSPLANEN, ort = hbf)
        assertTrue(s.verlauf().sperren.isNotEmpty())
        s.bereichAendern(id, pause).getOrThrow()
        assertTrue(s.verlauf().sperren.isEmpty())
        val vorrat = s.verlauf().bereiche.single().ende.rohstoffe
        assertEquals(4, vorrat[Rohstoff.NAHRUNG])
        assertTrue(s.bereichAendern(id, pause.copy(ort = west)).isFailure)
        s.import(Rohstoff.BRETTER)
        s.import(Rohstoff.BRETTER)
        val beide = s.planFuer(id)!!.eintraege
        val schritt = pause.copy(ort = null, schritte = setOf(beide.first().id))
        s.bereichAendern(id, schritt).getOrThrow()
        val geladen = Json.decodeFromString<GespeichertesSpiel>(Json.encodeToString(s.alsGespeichertesSpiel(1))).sitzung()
        assertEquals(setOf(hbf), geladen.planFuer(id)!!.unversorgt)
        val zeilen = geladen.planFuer(id)!!.eintraege
        assertEquals(listOf(false, true), zeilen.map { it.geplant })
        assertEquals(beide.first().aktion, zeilen.last().aktion)
        assertEquals(vorrat, geladen.verlauf().nachSchritt.getValue(zeilen.first().id).rohstoffe)
        geladen.bereichAendern(id, schritt.copy(art = Bereichsauftrag.Art.EINPLANEN)).getOrThrow()
        assertEquals(beide, geladen.planFuer(id)!!.eintraege)
        geladen.bereichAendern(id, pause.copy(art = Bereichsauftrag.Art.EINPLANEN)).getOrThrow()
        assertTrue(geladen.verlauf().sperren.isNotEmpty())
        val vorschau = s.vorschauZustand.spieler.first()
        s.planen(SpielAktion.ZugBeenden)
        assertEquals(vorschau, s.zustand.spieler.first())
        val buchung = s.fachEreignisse.filterIsInstance<SpielEreignis.ZugplanGebucht>().single()
        assertEquals(setOf(hbf), buchung.unversorgt)
        assertEquals(1, s.zustand.aussenhandelsbelegeFuer(id).size)
        assertEquals(s.zustand, Json.decodeFromString<GespeichertesSpiel>(Json.encodeToString(s.alsGespeichertesSpiel(2))).aktuellerZustand())
    }

    @Test fun ohneVersorgtenSeehafenSindEinfuhrUndAusfuhrImBereichGesperrt() {
        val s = SpielSitzung(start(getrennt = true))
        val ware = Rohstoff.BRETTER
        val angebote = AussenhandelsArt.entries.map { art ->
            val preis = AussenhandelsAuswertung.gesamtpreis(s.vorschauZustand, id, ware, 1, art)
            SpielAktion.MitAuslandHandeln(id, ware, 1, preis, art)
        }
        val pause = Bereichsauftrag(Bereichsauftrag.Art.AUSPLANEN, ost)
        s.bereichAendern(id, pause).getOrThrow()
        val stand = s.vorschauZustand
        assertEquals(0, BeobachtungsAuswertung.fuerSpieler(stand, id).hafenpunkte)
        assertEquals(0, s.verlauf().bereiche.single { it.ort == null }.hafenpunkte)
        assertTrue(s.erlaubteAktionenOhneTruppenbewegungen(stand, id).none { it is SpielAktion.MitAuslandHandeln })
        for (angebot in angebote) {
            assertThrows(IllegalArgumentException::class.java) {
                AussenhandelsAuswertung.gesamtpreis(stand, id, ware, 1, angebot.art)
            }
            assertTrue(s.planungsAktionAnwenden(angebot).isFailure)
        }
        assertTrue(s.planFuer(id)!!.eintraege.isEmpty())
        s.bereichAendern(id, Bereichsauftrag(Bereichsauftrag.Art.WAEHLEN, west)).getOrThrow()
        assertEquals(1, AussenhandelsAuswertung.hafenpunkte(s.vorschauZustand, id))
        s.bereichAendern(id, pause.copy(ort = west)).getOrThrow()
        assertEquals(0, AussenhandelsAuswertung.hafenpunkte(s.vorschauZustand, id))
        assertTrue(s.planungsAktionAnwenden(angebote.first()).isFailure)
    }

    @Test fun nurVersorgteHaefenBestimmenDiePreiseAuchFuerBereitsGeplanteGeschaefte() {
        val basis = start(getrennt = true)
        val karte = requireNotNull(basis.karte)
        val s = SpielSitzung(basis.copy(karte = karte.copy(belegung = karte.belegung.copy(
            ecken = karte.belegung.ecken.map { if (it.position == west) it.copy(typ = EckGebaeudeTyp.GROSSHAFEN) else it },
        ))))
        s.planen(SpielAktion.SeewegEinrichten(id, ost, west, frachter = "frachter-1"))
        val ware = Rohstoff.BRETTER
        s.import(ware)
        s.planen(SpielAktion.MitAuslandHandeln(id, ware, 1, Geld.cent(90), AussenhandelsArt.EXPORT))
        fun pruefe(punkte: Int, aufschlag: Long) {
            assertEquals(punkte, s.verlauf().bereiche.single().hafenpunkte)
            assertEquals(punkte, AussenhandelsAuswertung.hafenpunkte(s.vorschauZustand, id))
            assertTrue(s.planAuswertung(id)!!.konflikte.isEmpty())
            assertEquals(listOf(Geld.cent(100 + aufschlag), Geld.cent(100 - aufschlag)),
                s.vorschauZustand.aussenhandelsbelege.map { it.preis })
        }
        pruefe(3, 10)
        val pause = Bereichsauftrag(Bereichsauftrag.Art.AUSPLANEN, ost)
        val aktiv = pause.copy(art = Bereichsauftrag.Art.EINPLANEN)
        s.bereichAendern(id, pause).getOrThrow()
        pruefe(2, 15)
        s.bereichAendern(id, pause.copy(ort = west)).getOrThrow()
        assertEquals(0, s.verlauf().bereiche.single().hafenpunkte)
        assertEquals(2, s.planAuswertung(id)!!.konflikte.size)
        assertTrue(s.vorschauZustand.aussenhandelsbelege.isEmpty())
        assertTrue(s.planungsAktionAnwenden(SpielAktion.ZugBeenden).isFailure)
        s.bereichAendern(id, aktiv).getOrThrow()
        pruefe(1, 30)
        s.planen(SpielAktion.ZugBeenden)
        val geladen = Json.decodeFromString<GespeichertesSpiel>(Json.encodeToString(s.alsGespeichertesSpiel(1)))
        assertEquals(listOf(Geld.cent(130), Geld.cent(70)), geladen.aktuellerZustand().aussenhandelsbelege.map { it.preis })
    }

    @Test fun nurHistorischeBuchungenDuerfenDenFrueherenHafentarifBehalten() {
        val basis = start()
        val s = SpielSitzung(basis)
        s.import(Rohstoff.BRETTER)
        val ereignisse = s.planAuswertung(id)!!.ereignisse
        val beginn = SpielRegelwerk.wendeAn(basis, ereignisse.first()).getOrThrow()
        val buchung = (ereignisse.last() as SpielEreignis.ZugplanGebucht).copy(unversorgt = setOf(ost))
        assertTrue(SpielRegelwerk.wendeAn(beginn, buchung).isFailure)

        val alt = GespeichertesSpiel(1, basis, listOf(ereignisse.first(), buchung.copy(hafenversorgung = false)))
        val daten = Json.encodeToString(alt)
        assertFalse(daten.contains("hafenversorgung"))
        val geladen = Json.decodeFromString<GespeichertesSpiel>(daten).aktuellerZustand()
        assertEquals(Geld.cent(130), geladen.aussenhandelsbelege.single().preis)
    }

    @Test fun hafenpreiseFolgenDemPlanAuchNachEntfernenUndLaden() {
        val sitzung = SpielSitzung(start())
        val ware = Rohstoff.BRETTER
        fun preis(art: AussenhandelsArt) =
            AussenhandelsAuswertung.gesamtpreis(sitzung.vorschauZustand, id, ware, 1, art)
        val erster = preis(AussenhandelsArt.IMPORT)
        val export = preis(AussenhandelsArt.EXPORT)
        sitzung.import(ware)
        assertTrue(preis(AussenhandelsArt.IMPORT) > erster)
        assertEquals(export, preis(AussenhandelsArt.EXPORT))
        assertEquals(erster, AussenhandelsAuswertung.gesamtpreis(sitzung.vorschauZustand, id,
            Rohstoff.KOHLE, 1, AussenhandelsArt.IMPORT))
        sitzung.import(ware)
        val plan = sitzung.planFuer(id)!!
        sitzung.planEintragAendern(id, plan.eintraege.first().id).getOrThrow()
        assertEquals(erster, (sitzung.planFuer(id)!!.eintraege.single().aktion as SpielAktion.MitAuslandHandeln).preis)
        val geladen = sitzung.alsGespeichertesSpiel(1).sitzung()
        assertEquals(1L, geladen.vorschauZustand.zugHandel.getValue(id).importe[ware])
        geladen.planen(SpielAktion.ZugBeenden)
        assertTrue(geladen.zustand.zugHandel.isEmpty())
    }

    @Test fun pausierterBotZugBleibtBisZurDeckungDerFixkostenGesperrt() {
        val basis = start(3)
        val s = SpielSitzung(basis.copy(spieler = basis.spieler.map {
            if (it.id == id) it.copy(steuerung = SpielerSteuerung.BOT) else it
        }))
        val bots = BotKoordinator(s)
        bots.pause(true)
        assertTrue(bots.pausiertenZugBeenden(id, 34).isFailure)
        assertTrue(bots.status().pausiert)
        assertTrue(s.fachEreignisse.isEmpty())
        s.import(Rohstoff.KOHLE)
        bots.pausiertenZugBeenden(id, 34).getOrThrow()
        assertEquals(Kuestenprobe.clara, s.zustand.aktiverSpieler)
        assertFalse(bots.status().pausiert)
    }

    @Test fun verarbeitungWaehltDasFeldUndTeiltDieRestlaeufeZwischenRezepten() {
        val basis = start(getrennt = true)
        val karte = requireNotNull(basis.karte)
        val metzger = angrenzendeFelder(west).first { it.zeile < 0 && it in karte.hexagon.felder() }
        val stahl = angrenzendeFelder(ost).first { it.zeile < 0 }
        val s = SpielSitzung(basis.copy(karte = karte.copy(nahrungskette = true,
            belegung = karte.belegung.copy(felder = listOf(
                FeldBelegung(metzger, FeldAnlage.Wirtschaftsregion(BauteilTyp.METZGER)),
                FeldBelegung(stahl, FeldAnlage.Wirtschaftsregion(BauteilTyp.STAHLFABRIK)),
            )))))
        fun grenzen() = s.verlauf().bereiche.flatMap { it.laufgrenzen }
        fun rezepte() = de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung
            .wirtschaftsAktionen(s.vorschauZustand, id).filterIsInstance<SpielAktion.VerarbeitungAusfuehren>()
        val quelle = s.vorschauZustand.entwurf?.quelle
        val ort = grenzen().single { it.feld == metzger }
        assertEquals(west, ort.ort)
        assertEquals(setOf(Rohstoff.FLEISCH, Rohstoff.FISCH), rezepte().filter { it.feld == metzger }.map { it.zutat }.toSet())
        assertEquals(1, rezepte().count { it.feld == stahl })
        val wlan = s.erlaubteAktionenOhneTruppenbewegungen(s.vorschauZustand, id)
        assertEquals(rezepte().toSet(), wlan.filterIsInstance<SpielAktion.VerarbeitungAusfuehren>().toSet())
        repeat(ort.maximum - ort.benutzt) { index ->
            val zutat = if (index % 2 == 0) Rohstoff.FISCH else Rohstoff.FLEISCH
            s.planen(rezepte().single { it.feld == metzger && it.zutat == zutat })
            assertEquals(quelle, s.vorschauZustand.entwurf?.quelle)
            assertEquals(ort.benutzt + index + 1, grenzen().single { it.feld == metzger }.benutzt)
        }
        assertTrue(rezepte().none { it.feld == metzger })
        assertTrue(s.verlauf().sperren.isNotEmpty())
    }

    @Test fun automatikBeachtetFixkostenUndBereichUndBleibtNachSpeichernBearbeitbar() {
        val basis = start(5, getrennt = true)
        val karte = requireNotNull(basis.karte)
        val feld = angrenzendeFelder(ost).first { it.zeile < 0 }
        val anderes = angrenzendeFelder(west).first { it.zeile < 0 && it in karte.hexagon.felder() }
        val typ = BauteilTyp.STAHLFABRIK
        val betrieb = AutomatikBetrieb(feld, typ)
        val bestand = basis.spieler.map { if (it.id != id) it else
            it.copy(rohstoffe = it.rohstoffe + (Rohstoff.EISEN to 10)) }
        val grund = basis.copy(spieler = bestand, karte = karte.copy(nahrungskette = true,
            belegung = karte.belegung.copy(felder = listOf(feld, anderes).map {
                FeldBelegung(it, FeldAnlage.Wirtschaftsregion(typ))
            })))
        val s = SpielSitzung(grund)
        val grenzen = s.verlauf().bereiche.flatMap { it.laufgrenzen }
        val maximum = grenzen.single { it.feld == feld }.maximum
        val kohle = s.verlauf().bereiche.single { it.ort == null }.ende.rohstoffe.getValue(Rohstoff.KOHLE)
        assertTrue(kohle > 0)
        val an = Bereichsauftrag(Bereichsauftrag.Art.AUTOMATIK_AN, betrieb = betrieb)
        s.bereichAendern(id, an.copy(betrieb = betrieb.copy(feld = anderes))).getOrThrow()
        assertTrue(s.planFuer(id)!!.eintraege.isEmpty())
        s.bereichAendern(id, an).getOrThrow()
        val zeilen = s.planFuer(id)!!.eintraege
        assertEquals(minOf(maximum, kohle), zeilen.size)
        assertTrue(zeilen.all { it.automatisch && it.aktion == SpielAktion.VerarbeitungAusfuehren(34, feld) })
        assertEquals(kohle - minOf(maximum, kohle), s.verlauf().bereiche.single { it.ort == null }.ende.rohstoffe.getOrDefault(Rohstoff.KOHLE, 0))
        val geladen = Json.decodeFromString<GespeichertesSpiel>(
            Json.encodeToString(GespeichertesSpiel.serializer(), s.alsGespeichertesSpiel(1))).sitzung()
        assertEquals(s.planFuer(id), geladen.planFuer(id))
        geladen.planEintragAendern(id, zeilen.first().id).getOrThrow()
        assertEquals(zeilen.drop(1), geladen.planFuer(id)!!.eintraege)
        val gesetzt = geladen.vorschauZustand.spieler.single { it.id == id }.automatik
        assertEquals(2, gesetzt.size)
        val folge = SpielSitzung(grund.copy(spieler = bestand.map { if (it.id == id) it.copy(automatik = gesetzt) else it }))
        assertEquals(zeilen, folge.planFuer(id)!!.eintraege)
        assertEquals(zeilen, SpielSitzung(folge.startzustand).planFuer(id)!!.eintraege)
        folge.bereichAendern(id, an.copy(art = Bereichsauftrag.Art.AUTOMATIK_AUS)).getOrThrow()
        assertTrue(folge.planFuer(id)!!.eintraege.isEmpty())
        assertFalse(betrieb in folge.planFuer(id)!!.automatik)
    }

    @Test fun automatikWirdAlsEinstellungGebuchtUndFehlendeZutatenFuehrenZuKeinenLaeufen() {
        val grund = start(6)
        val karte = requireNotNull(grund.karte)
        val feld = angrenzendeFelder(ost).first { it.zeile < 0 }
        val typ = BauteilTyp.STAHLFABRIK
        val s = SpielSitzung(grund.copy(karte = karte.copy(belegung = karte.belegung.copy(
            felder = listOf(FeldBelegung(feld, FeldAnlage.Wirtschaftsregion(typ)))))))
        val betrieb = AutomatikBetrieb(feld, typ)
        s.bereichAendern(id, Bereichsauftrag(Bereichsauftrag.Art.AUTOMATIK_AN, betrieb = betrieb)).getOrThrow()
        assertTrue(s.planFuer(id)!!.eintraege.isEmpty())
        assertTrue(s.verlauf().bereiche.single().laufgrenzen.single().automatik)
        s.planen(SpielAktion.ZugBeenden)
        val neu = Json.decodeFromString<GespeichertesSpiel>(
            Json.encodeToString(GespeichertesSpiel.serializer(), s.alsGespeichertesSpiel(2))).sitzung()
        assertEquals(setOf(betrieb), neu.zustand.spieler.single { it.id == id }.automatik)
    }

    @Test fun kostenSindPflichtUndEineSpaetereDeckungGenuegt() {
        val s = SpielSitzung(start(3))
        assertEquals(2, s.verlauf().bereiche.single().pflichten.size)
        assertEquals(-1, s.verlauf().bereiche.single().ende.rohstoffe[Rohstoff.KOHLE])
        assertFalse(ZugAuswertung.kannZugBeenden(s.vorschauZustand))
        assertTrue(s.planungsAktionAnwenden(SpielAktion.ZugBeenden).isFailure)
        assertTrue(s.fachEreignisse.isEmpty())
        s.import(Rohstoff.KOHLE)
        val bilanz = s.vorschauZustand.aussenhandelsHistorie.last()
        assertTrue(bilanz.importausgaben!!.getValue(Rohstoff.KOHLE) > Geld.NULL)
        assertEquals(-bilanz.geldNachRohstoff.getValue(Rohstoff.KOHLE), bilanz.importausgaben!![Rohstoff.KOHLE])
        assertTrue(s.verlauf().sperren.toString(), s.verlauf().sperren.isEmpty())
        assertTrue(ZugAuswertung.kannZugBeenden(s.vorschauZustand))
        val vorher = s.vorschauZustand.spieler.first()
        s.planen(SpielAktion.ZugBeenden)
        assertEquals(vorher, s.zustand.spieler.first())
        assertEquals(Kuestenprobe.clara, s.zustand.aktiverSpieler)
        assertEquals(1, s.zustand.preisHistorie.size)
        assertEquals(1, s.fachEreignisse.count { it == SpielEreignis.ZugBeendet })
        val gespeichert = Json.encodeToString(GespeichertesSpiel.serializer(), s.alsGespeichertesSpiel(1))
        assertEquals(s.zustand, Json.decodeFromString<GespeichertesSpiel>(gespeichert).aktuellerZustand())
    }

    @Test fun kohleImNebenbereichUndEinCentFehlbetragSperrenDenGanzenZug() {
        val basis = start(3, true)
        val s = SpielSitzung(basis.copy(spieler = basis.spieler.map { if (it.id == id) it.copy(geldkonto = Geld.cent(259)) else it }))
        assertEquals(2, s.verlauf().bereiche.size)
        assertTrue(s.verlauf().sperren.isNotEmpty())
        s.bereichAendern(id, Bereichsauftrag(Bereichsauftrag.Art.WAEHLEN, west)).getOrThrow()
        s.import(Rohstoff.SCHWEROEL)
        s.import(Rohstoff.NAHRUNG)
        assertEquals(Geld.cent(-1), s.verlauf().bereiche.first().ende.geld)
        assertTrue(s.planungsAktionAnwenden(SpielAktion.ZugBeenden).isFailure)
        assertEquals(2, s.planFuer(id)!!.eintraege.size)
    }

    @Test fun verbindungVereinigtPlaeneUndErsatzIstAtomar() {
        val s = SpielSitzung(start(getrennt = true))
        val route = SpielAktion.SeewegEinrichten(id, ost, west, frachter = "frachter-1")
        s.planen(route)
        val eintrag = s.verlauf().geschuetzt.single()
        assertEquals(3, s.verlauf().bereiche.single().pflichten.size)
        assertTrue(s.planEintragAendern(id, eintrag).isFailure)
        val pausieren = Bereichsauftrag(Bereichsauftrag.Art.AUSPLANEN, schritte = setOf(eintrag))
        s.bereichAendern(id, pausieren).getOrThrow()
        assertEquals(2, s.verlauf().bereiche.size)
        assertTrue(s.verlauf().geschuetzt.isEmpty())
        assertFalse(s.planFuer(id)!!.eintraege.single().geplant)
        s.bereichAendern(id, pausieren.copy(art = Bereichsauftrag.Art.EINPLANEN)).getOrThrow()
        assertEquals(1, s.verlauf().bereiche.size)
        assertEquals(eintrag, s.verlauf().geschuetzt.single())
        val alt = s.planFuer(id)
        val ersatz = Bereichsauftrag(Bereichsauftrag.Art.ERSETZEN, schritte = setOf(eintrag),
            ersatz = listOf(route.copy(frachter = "unbekannt")))
        assertTrue(s.bereichAendern(id, ersatz).isFailure)
        assertEquals(alt, s.planFuer(id))
        s.bereichAendern(id, ersatz.copy(ersatz = listOf(route.copy(hafenA = west, hafenB = ost)))).getOrThrow()
        assertEquals(1, s.verlauf().bereiche.size)
        assertEquals(FrachtRichtung.BEIDE, s.vorschauZustand.karte!!.belegung.seewege.single().richtung)
        s.bereichAendern(id, Bereichsauftrag(Bereichsauftrag.Art.AUFLOESEN, schritte = s.verlauf().geschuetzt)).getOrThrow()
        assertEquals(2, s.verlauf().bereiche.size)
        assertTrue(s.planFuer(id)!!.eintraege.isEmpty())
    }

    @Test fun faelligeAnleihenWerdenNurEinmalAufDemReichskontoGebucht() {
        val zinsen = Anleihe(AnleiheId("zins"), id, Geld.mark(100), 500, 5, emissionsRunde = 11)
        val rueckkauf = Anleihe(AnleiheId("kauf"), id, Geld.mark(20), 500, 1, emissionsRunde = 10)
        val anleihen = listOf(zinsen, rueckkauf).associateBy { it.id }
        val s = SpielSitzung(start().copy(anleihen = anleihen, bankAnleihen = anleihen.keys.toList()))
        assertEquals(2, s.verlauf().bereiche.single().zahlungen.size)
        assertEquals(Geld.mark(66), s.verlauf().bereiche.single().ende.geld)
        assertEquals(Geld.mark(91), s.zustand.spieler.first().geldkonto)
        assertTrue(rueckkauf.id in s.vorschauZustand.anleihen)
        s.planen(SpielAktion.ZugBeenden)
        assertEquals(Geld.mark(66), s.zustand.spieler.first().geldkonto)
        assertEquals(1, s.zustand.anleihen.getValue(zinsen.id).geleisteteZinszahlungen)
        assertFalse(rueckkauf.id in s.zustand.anleihen)
    }

    @Test fun handelsangebotReserviertNurImBereichDesAnbieters() {
        val basis = start(getrennt = true).copy(lagerwirtschaft = null, zonenLager = listOf(
            ZonenLager(id, west, mapOf(Rohstoff.BRETTER to 1))))
        val s = SpielSitzung(basis)
        s.bereichAendern(id, Bereichsauftrag(Bereichsauftrag.Art.WAEHLEN, west)).getOrThrow()
        val angebot = SpielAktion.HandelsangebotErstellen(id, Kuestenprobe.clara,
            angeboteneRohstoffe = mapOf(Rohstoff.BRETTER to 1), geforderteRohstoffe = mapOf(Rohstoff.STAHL to 1))
        s.planen(angebot)
        assertEquals(west, s.zustand.handelsAngebote.single().bereich)
        assertEquals(0, s.vorschauZustand.frei(id).rohstoffe[Rohstoff.BRETTER])
        assertTrue(s.planungsAktionAnwenden(angebot).isFailure)
        s.bereichAendern(id, Bereichsauftrag(Bereichsauftrag.Art.WAEHLEN)).getOrThrow()
        assertEquals(2, s.vorschauZustand.frei(id).rohstoffe[Rohstoff.BRETTER])
        s.planen(Kuestenprobe.annahme)
        assertEquals(1, s.verlauf().bereiche.single { it.ort == west }.ende.rohstoffe[Rohstoff.STAHL])
        assertEquals(2, s.verlauf().bereiche.first().ende.rohstoffe[Rohstoff.BRETTER])
    }

    @Test fun eigenkapitalZaehltAnlagenUndSchienenAusVorschauUndGebuchterKarte() {
        val basis = start(6)
        val karte = requireNotNull(basis.karte)
        val luecke = karte.belegung.kanten[1]
        val betrieb = BauteilTyp.VIEHHOF
        val schiene = BauteilTyp.EISENBAHNLINIE
        val s = SpielSitzung(basis.copy(
            karte = karte.copy(belegung = karte.belegung.copy(kanten = karte.belegung.kanten - luecke)),
            spieler = basis.spieler.map { if (it.id != id) it else it.copy(
                bauteile = it.bauteile + mapOf(betrieb to 7, schiene to 2),
                rohstoffe = it.rohstoffe + mapOf(Rohstoff.BRETTER to 5, Rohstoff.ZIEGEL to 3)) },
            zonenLager = listOf(ZonenLager(id, ost, mapOf(Rohstoff.STAHL to 1)))))
        fun pruefen(stand: SpielZustand, km: Int, anzahl: Int) {
            val sicht = BeobachtungsAuswertung.fuerSpieler(stand, id)
            val bestand = sicht.spieler.single { it.id == id }.bauteile.associate { it.bauteil to it.menge }
            assertEquals(km, bestand.getValue(schiene))
            assertEquals(anzahl, bestand.getValue(betrieb))
            assertTrue(sicht.spieler.single { it.id == Kuestenprobe.clara }.bauteile.none {
                it.bauteil in listOf(schiene, betrieb) && it.menge > 0 })
        }
        pruefen(s.zustand, 3, 0)
        s.planen(SpielAktion.SchieneBauen(id, luecke.position))
        val feld = angrenzendeFelder(ost).first { it.zeile < 0 }
        s.planen(SpielAktion.AnlageErrichten(id, feld, FeldAnlage.Wirtschaftsregion(betrieb)))
        pruefen(s.vorschauZustand, 4, 1)
        pruefen(s.zustand, 3, 0)
        s.planen(SpielAktion.ZugBeenden)
        pruefen(s.alsGespeichertesSpiel(2).aktuellerZustand(), 4, 1)
    }

    @Test fun letzteSchieneWirdAusBeidenBereichenBezahlt() {
        val basis = start()
        val karte = requireNotNull(basis.karte)
        val luecke = karte.belegung.kanten[1]
        val s = SpielSitzung(basis.copy(
            karte = karte.copy(belegung = karte.belegung.copy(kanten = karte.belegung.kanten - luecke)),
            spieler = basis.spieler.map { it.copy(rohstoffe = it.rohstoffe - Rohstoff.STAHL) },
            zonenLager = listOf(ZonenLager(id, ost, mapOf(Rohstoff.STAHL to 1)))))
        assertEquals(2, s.verlauf().bereiche.size)
        assertTrue(s.verlauf().sperren.isNotEmpty())
        s.planen(SpielAktion.SchieneBauen(id, luecke.position))
        assertEquals(1, s.verlauf().geschuetzt.size)
        val ende = s.verlauf().bereiche.single().ende.rohstoffe
        assertEquals(1, ende[Rohstoff.BRETTER])
        assertEquals(0, ende.getOrDefault(Rohstoff.STAHL, 0))
        s.planen(SpielAktion.ZugBeenden)
        assertEquals(ende, s.zustand.spieler.first().rohstoffe)
        val journal = s.alsGespeichertesSpiel(1, 123).historie().journal.filter { it.spieler == id }
        assertEquals(-1, journal.sumOf { it.rohstoffe[Rohstoff.STAHL] ?: 0 })
        assertEquals(-1, journal.sumOf { it.rohstoffe[Rohstoff.BRETTER] ?: 0 })
    }

    @Test fun alteEreignisseUndOffeneSchritteBleibenEinmalig() {
        val alt = start().copy(einzelzug = false, zugStatus = ZugStatus(34, id, ZugPhase.Prozug))
        val beginn = SpielEreignis.ProzugBegonnen(34)
        val versorgt = SpielEreignis.VerwaltungsstandortVersorgt(34, Kuestenprobe.hbf)
        val plan = PhasenPlan(id, 34, ZugPhase.Prozug, 2, listOf(
            PlanEintrag("pflicht", SpielAktion.VerwaltungsstandortVersorgen(34, ost))))
        val datei = GespeichertesSpiel(1, alt, listOf(beginn, versorgt), planungen = mapOf(id.wert to plan))
        val neu = datei.fuerAktuelleRegeln()
        assertEquals(neu, neu.fuerAktuelleRegeln())
        val s = neu.sitzung()
        assertEquals(ZugPhase.Zug, s.planFuer(id)!!.phase)
        assertTrue(s.planFuer(id)!!.eintraege.isEmpty())
        assertEquals(1, s.verlauf().bereiche.single().ende.rohstoffe[Rohstoff.NAHRUNG])
        s.planen(SpielAktion.ZugBeenden)
        assertEquals(1, s.zustand.spieler.first().rohstoffe[Rohstoff.NAHRUNG])
    }
}
