package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.Bereichsauftrag
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class AnleiheVertragTest {
    private val a = SpielerId("A")
    private val b = SpielerId("B")
    private val c = SpielerId("C")
    private val kauf = AnleiheUnterschriften("A-Verkauf", "B-Kauf")
    private val ausgabe = SpielAktion.AnleiheEmittieren(a, Geld.cent(2025), 500, 3,
        Geld.cent(101), KontoId.Spieler(b), zeichnung = AnleiheZeichnung("A-Urkunde", kauf))
    private fun start() = SpielZustand(spieler = listOf(a,b,c).map { Spieler(it, it.wert, geldkonto = Geld.mark(100)) },
        aktiverSpieler = a, rundenzähler = 3, zugStatus = zug(a)).neuesRegelprofil()
    private fun zug(id: SpielerId) = ZugStatus(7, id, ZugPhase.Zug, ProzugStatus(begonnen = true))
    private val engine = StandardSpielEngine(false)

    @Test fun rueckabwicklungBleibtBisZurUnterschriftDerGegenparteiOffen() {
        val s = SpielSitzung(start())
        s.planungsAktionAnwenden(ausgabe).getOrThrow()
        val id = s.planFuer(a)!!.eintraege.single().id
        val antrag = Bereichsauftrag(Bereichsauftrag.Art.RUECKABWICKLUNG, schritte = setOf(id), unterschrift = "A")
        val antwort = antrag.copy(art = Bereichsauftrag.Art.GEGENZEICHNEN, unterschrift = "B")
        assertTrue(s.bereichAendern(a, antrag.copy(art = Bereichsauftrag.Art.AUSPLANEN)).isFailure)
        s.bereichAendern(a, antrag).getOrThrow()
        val geladen = Json.decodeFromString<GespeichertesSpiel>(Json.encodeToString(s.alsGespeichertesSpiel(1))).sitzung()
        assertEquals(1, geladen.vorschauZustand.anleihen.size)
        assertTrue(geladen.bereichAendern(a, antwort).isFailure)
        assertTrue(geladen.bereichAendern(c, antwort).isFailure)
        assertTrue(geladen.bereichAendern(b, antwort.copy(unterschrift = " ")).isFailure)
        geladen.bereichAendern(b, antwort).getOrThrow()
        assertTrue(geladen.planFuer(a)!!.eintraege.isEmpty())
        assertTrue(geladen.vorschauZustand.anleihen.isEmpty())
        geladen.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        val gespeichert = geladen.alsGespeichertesSpiel(1)
        assertTrue(gespeichert.aktuellerZustand().anleiheVertraege.isEmpty())
        val buchung = gespeichert.ereignisse.filterIsInstance<SpielEreignis.ZugplanGebucht>().single()
        assertTrue(buchung.rueckabwicklungen.single().fertig)
    }

    @Test fun ausgabeUndWeiterverkaufBehaltenGetrennteUnterschriften() {
        val sitzung = SpielSitzung(start())
        assertTrue(sitzung.planungsAktionAnwenden(ausgabe.copy(zeichnung = null)).isFailure)
        assertTrue(sitzung.aktionAnwenden(ausgabe.copy(zeichnung = null)).isFailure)
        sitzung.planungsAktionAnwenden(ausgabe).getOrThrow()
        val schritt = sitzung.planFuer(a)!!.eintraege.single()
        assertTrue(schritt.fest)
        assertTrue(sitzung.planEintragAendern(a, schritt.id, ausgabe.copy(nennwert = Geld.mark(30))).isFailure)
        val geladen = sitzung.alsGespeichertesSpiel(1).sitzung()
        val neu = geladen.vorschauZustand.anleihen.values.single()
        assertEquals("A-Urkunde", neu.emittentenZeichen)
        assertEquals(kauf, geladen.vorschauZustand.anleiheVertraege.single().unterschriften)
        geladen.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        val stand = geladen.alsGespeichertesSpiel(2).sitzung().zustand
        assertEquals(1, stand.anleiheVertraege.size)
        val weiter = SpielSitzung(stand.copy(aktiverSpieler = b, zugStatus = zug(b)))
        val verkauf = SpielEreignis.AnleiheVerkauft(neu.id, b, KontoId.Spieler(c), Geld.mark(19),
            unterschriften = AnleiheUnterschriften("B-Verkauf", "C-Kauf"))
        assertTrue(weiter.legacyEreignisPlanen(verkauf.copy(unterschriften = null)).isFailure)
        weiter.legacyEreignisPlanen(verkauf).getOrThrow()
        assertTrue(weiter.planLegacyPreisAendern(b, weiter.planFuer(b)!!.eintraege.single().id, Geld.mark(1)).isFailure)
        val gespeichert = Json.encodeToString(SpielZustand.serializer(), weiter.vorschauZustand)
        val nachher = Json.decodeFromString(SpielZustand.serializer(), gespeichert)
        assertEquals("A-Urkunde", nachher.anleihen.getValue(neu.id).emittentenZeichen)
        assertEquals(listOf(kauf, verkauf.unterschriften), nachher.anleiheVertraege.map { it.unterschriften })
        assertEquals(1, BeobachtungsAuswertung.fuerSpieler(nachher, a).anleiheVertraege.size)
        assertEquals(2, BeobachtungsAuswertung.fuerSpieler(nachher, b).anleiheVertraege.size)
        assertEquals(1, BeobachtungsAuswertung.fuerSpieler(nachher, c).anleiheVertraege.size)
    }

    @Test fun angebotBenoetigtZweiteZeichnungUndIstVorherNurEinEntwurf() {
        val ausgestellt = engine.anwenden(start(), ausgabe).getOrThrow().zustand
        val papier = ausgestellt.anleihen.keys.single()
        val verkaeufer = ausgestellt.copy(aktiverSpieler = b, zugStatus = zug(b))
        val entwurf = SpielAktion.AnleihenangebotErstellen(b, c, papier, Geld.mark(18))
        assertTrue(engine.anwenden(verkaeufer, entwurf).isFailure)
        val offen = engine.anwenden(verkaeufer, entwurf.copy(verkaeuferZeichen = "V")).getOrThrow().zustand
        val kaeufer = offen.copy(aktiverSpieler = c, zugStatus = zug(c))
        val antwort = SpielAktion.AnleihenangebotAnnehmen(c, offen.anleihenAngebote.single().id)
        assertTrue(antwort in AktionsAuswertung.erlaubteAktionen(kaeufer, c).aktionen)
        assertTrue(engine.anwenden(kaeufer, antwort).isFailure)
        val danach = engine.anwenden(kaeufer, antwort.copy(kaeuferZeichen = "K")).getOrThrow().zustand
        assertEquals(AnleiheUnterschriften("V", "K"), danach.anleiheVertraege.last().unterschriften)
        assertEquals("A-Urkunde", danach.anleihen.getValue(papier).emittentenZeichen)
    }

    private val papier = Anleihe(AnleiheId("a1"), a, Geld.cent(2025), 500, 4,
        zinsbetrag = Geld.cent(101), emissionsRunde = 2, emittentenZeichen = "Urkunde")
    private fun mitPapier(bank: Boolean, bot: Boolean = false) = start().copy(
        zugStatus = ZugStatus(7, a, ZugPhase.Zug),
        anleihen = mapOf(papier.id to papier),
        bankAnleihen = if (bank) listOf(papier.id) else emptyList(),
        spieler = start().spieler.map { if (!bank && it.id == b) it.copy(anleihen = listOf(papier.id),
            steuerung = if (bot) SpielerSteuerung.BOT else SpielerSteuerung.MENSCH) else it },
    )

    @Test fun bankZeichnetGegenUndDerUrspruenglicheZinsWirdWiederFaellig() {
        val s = SpielSitzung(mitPapier(true))
        val vorher = s.vorschauZustand.frei(a).geld
        s.planungsAktionAnwenden(SpielAktion.AnleiheFreiwilligZurueckkaufen(a, papier.id, papier.nennwert,
            unterschriften = AnleiheUnterschriften(AnleiheUnterschriften.BANK, "Kauf"))).getOrThrow()
        val id = s.planFuer(a)!!.eintraege.single().id
        s.bereichAendern(a, Bereichsauftrag(Bereichsauftrag.Art.RUECKABWICKLUNG,
            schritte = setOf(id), unterschrift = "A")).getOrThrow()
        val aufhebung = s.planFuer(a)!!.rueckabwicklungen.single()
        assertTrue(aufhebung.fertig)
        assertEquals(AnleiheUnterschriften.BANK, aufhebung.gegenzeichnung)
        assertEquals(vorher, s.vorschauZustand.frei(a).geld)
        assertTrue(papier.id in s.vorschauZustand.anleihen)
    }

    @Test fun bankRueckkaufLaesstDenOffenenRundenzinsAuchNachNeuladenEntfallen() {
        val sitzung = SpielSitzung(mitPapier(true))
        val aktion = SpielAktion.AnleiheFreiwilligZurueckkaufen(a, papier.id, papier.nennwert)
        assertTrue(aktion in AktionsAuswertung.erlaubteAktionen(sitzung.vorschauZustand, a).aktionen)
        val kauf = aktion.copy(unterschriften = AnleiheUnterschriften(AnleiheUnterschriften.BANK, "Kauf"))
        assertTrue(sitzung.planungsAktionAnwenden(kauf.copy(preis = Geld.cent(1))).isFailure)
        assertTrue(sitzung.planungsAktionAnwenden(aktion).isFailure)
        sitzung.planungsAktionAnwenden(kauf).getOrThrow()
        val vorschau = sitzung.vorschauZustand
        assertEquals(Geld.cent(7975), vorschau.frei(a).geld)
        assertTrue(vorschau.anleihen.isEmpty() && vorschau.bankAnleihen.isEmpty())
        assertTrue(sitzung.planungsAktionAnwenden(kauf).isFailure)
        val geladen = sitzung.alsGespeichertesSpiel(2).sitzung()
        geladen.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        val fertig = geladen.alsGespeichertesSpiel(3).sitzung().zustand
        assertEquals(Geld.cent(7975), fertig.frei(a).geld)
        assertEquals(Geld.cent(2025), fertig.bankkonto)
        assertEquals(papier, fertig.anleiheVertraege.single().anleihe)
        val sicht = BeobachtungsAuswertung.fuerSpieler(fertig, a)
        assertTrue(sicht.zahlungskalender.isEmpty() && sicht.eigeneWirtschaft.offeneEigeneAnleihen.isEmpty())
    }

    @Test fun nurDerZinsDesZurueckgekauftenPapiersWirdFrei() {
        val zweite = papier.copy(id = AnleiheId("a2"), zinsbetrag = Geld.cent(75))
        val basis = mitPapier(true)
        val stand = basis.copy(anleihen = basis.anleihen + (zweite.id to zweite),
            bankAnleihen = listOf(papier.id, zweite.id), spieler = basis.spieler.map {
                if (it.id == a) it.copy(geldkonto = Geld.mark(21)) else it
            })
        val sitzung = SpielSitzung(stand)
        val vorher = sitzung.vorschauZustand
        assertEquals(Geld.cent(1924), vorher.frei(a).geld)
        val sicht = BeobachtungsAuswertung.fuerSpieler(vorher, a, mitBankdetails = true)
        val rahmen = de.teutonstudio.zentralbank.fachlogik.beobachtung.Bankrahmen(sicht)
        assertEquals(papier.nennwert, rahmen.verfuegbar(sicht.eigeneWirtschaft.offeneEigeneAnleihen.single { it.id == papier.id }))
        val kauf = SpielAktion.AnleiheFreiwilligZurueckkaufen(a, papier.id, papier.nennwert,
            AnleiheUnterschriften(AnleiheUnterschriften.BANK, "Kauf"))
        sitzung.planungsAktionAnwenden(kauf).getOrThrow()
        val vorschau = sitzung.vorschauZustand
        assertEquals(Geld.NULL, vorschau.frei(a).geld)
        assertEquals(Geld.cent(75), vorschau.entwurf!!.vorgemerkt)
        assertEquals(zweite.id, vorschau.zugStatus!!.prozug.verbindlichkeiten.single().id.anleihe)
        sitzung.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        assertEquals(Geld.NULL, sitzung.zustand.frei(a).geld)
        assertEquals(Geld.mark(21), sitzung.zustand.bankkonto)
        assertEquals(1, sitzung.zustand.anleihen.getValue(zweite.id).geleisteteZinszahlungen)
    }

    @Test fun bereitsGebuchteZuegeBehaltenIhreDamalsGezahltenZinsen() {
        val sitzung = SpielSitzung(mitPapier(true))
        val kauf = SpielAktion.AnleiheFreiwilligZurueckkaufen(a, papier.id, papier.nennwert,
            AnleiheUnterschriften(AnleiheUnterschriften.BANK, "Kauf"))
        sitzung.planungsAktionAnwenden(kauf).getOrThrow()
        sitzung.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        val neu = sitzung.alsGespeichertesSpiel(7)
        val alt = neu.copy(ereignisse = neu.ereignisse.map {
            if (it is SpielEreignis.ZugplanGebucht) it.copy(zinsentfall = false) else it
        })
        assertEquals(Geld.cent(2126), alt.sitzung().zustand.bankkonto)
        assertEquals(Geld.cent(2025), neu.sitzung().zustand.bankkonto)
    }

    @Test fun regulaereTilgungKannNichtNochEinmalAlsRueckkaufGebuchtWerden() {
        val sitzung = SpielSitzung(mitPapier(true).copy(rundenzähler = papier.faelligkeitsRunde))
        val kauf = SpielAktion.AnleiheFreiwilligZurueckkaufen(a, papier.id, papier.nennwert,
            AnleiheUnterschriften(AnleiheUnterschriften.BANK, "Kauf"))
        assertTrue(sitzung.planungsAktionAnwenden(kauf).isFailure)
        sitzung.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        assertEquals(papier.nennwert, sitzung.zustand.bankkonto)
        assertTrue(sitzung.zustand.anleihen.isEmpty())
    }

    @Test fun privaterRueckkaufIstEinHandelZumVereinbartenPreis() {
        val sitzung = SpielSitzung(mitPapier(false))
        val aktion = SpielAktion.AnleiheFreiwilligZurueckkaufen(a, papier.id, Geld.cent(1830))
        assertTrue(sitzung.planungsAktionAnwenden(aktion).isFailure)
        val zeichen = AnleiheUnterschriften("B-Verkauf", "A-Kauf")
        sitzung.planungsAktionAnwenden(aktion.copy(unterschriften = zeichen)).getOrThrow()
        sitzung.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        val fertig = sitzung.zustand
        assertEquals(Geld.cent(8170), fertig.frei(a).geld)
        assertEquals(Geld.cent(11830), fertig.frei(b).geld)
        assertEquals(zeichen, fertig.anleiheVertraege.single().unterschriften)
        assertTrue(fertig.anleihen.isEmpty() && fertig.spieler.all { it.anleihen.isEmpty() })
    }

    @Test fun normalerAngebotshandelMitDemEmittentenLoestDasPapierEin() {
        val antrag = SpielAktion.AnleihenangebotErstellen(b, a, papier.id, Geld.mark(18), verkaeuferZeichen = "B")
        val offen = engine.anwenden(mitPapier(false), antrag).getOrThrow().zustand
        val mehr = engine.anwenden(offen, antrag.copy(empfaenger = c)).getOrThrow().zustand
        val kauf = SpielAktion.AnleihenangebotAnnehmen(a, mehr.anleihenAngebote.first().id, kaeuferZeichen = "A")
        val sitzung = SpielSitzung(mehr)
        sitzung.planungsAktionAnwenden(kauf).getOrThrow()
        sitzung.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        val fertig = sitzung.zustand
        assertEquals(Geld.cent(8200), fertig.frei(a).geld)
        assertEquals(Geld.cent(11800), fertig.frei(b).geld)
        assertTrue(fertig.anleihen.isEmpty())
        assertEquals(listOf(HandelsAngebotStatus.ANGENOMMEN, HandelsAngebotStatus.ABGELAUFEN),
            fertig.anleihenAngebote.map { it.status })
        assertEquals(Geld.mark(18), fertig.anleiheVertraege.single().preis)
    }

    @Test fun botMussDemVerkaufVorDerUnterschriftZustimmen() {
        val sitzung = SpielSitzung(mitPapier(false, bot = true))
        val stand = sitzung.vorschauZustand
        assertNull(stand.botRueckkaufZeichen(papier.id, Geld.mark(1)))
        val zusage = requireNotNull(stand.botRueckkaufZeichen(papier.id, papier.nennwert))
        val kauf = SpielAktion.AnleiheFreiwilligZurueckkaufen(a, papier.id, papier.nennwert,
            AnleiheUnterschriften(zusage, "Kauf"))
        assertTrue(sitzung.planungsAktionAnwenden(kauf.copy(preis = Geld.mark(1))).isFailure)
        sitzung.planungsAktionAnwenden(kauf).getOrThrow()
        assertTrue(sitzung.vorschauZustand.anleihen.isEmpty())
    }

    @Test fun unvollstaendigeFreigabenSindUngueltig() {
        assertTrue(runCatching { AnleiheZeichnung(" ", kauf) }.isFailure)
        assertTrue(runCatching { AnleiheUnterschriften("V", "") }.isFailure)
        assertTrue(runCatching { AnleiheUnterschriften("stift1:fehler", "K") }.isFailure)
    }
}
