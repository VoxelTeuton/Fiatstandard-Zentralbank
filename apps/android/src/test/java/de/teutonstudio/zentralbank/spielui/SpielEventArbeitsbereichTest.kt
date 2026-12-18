package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpielEventArbeitsbereichTest {
    @Test
    fun gespeicherteFeldBauentwuerfeOeffnenDenAckerbau() {
        val karte = SpielEventInhalt.Kartenentwurf("FELD", zielOrt = "FELD", geplanterBau = "FELD")
        val alt = SpielEventArbeitsbereich(events = listOf(SpielEvent("bau", karte)))
        val neu = SpielEventArbeitsbereichCodec.dekodieren(SPIEL_EVENT_SCHEMA_VERSION,
            SpielEventArbeitsbereichCodec.kodieren(alt)).getOrThrow()
        assertEquals(karte.copy(werkzeug = "ACKERBAU", geplanterBau = "ACKERBAU"), neu.events.single().inhalt)
    }

    @Test
    fun belagerungZeigtDenWechselNachAllenVollenRunden() {
        val ort = KartenEcke(0, 0)
        val a = SpielerId("A")
        val b = Belagerung(ort, SpielerId("B"), mapOf(a to 1), 1, 0, a, 1)
        for (runde in 1..4) {
            val stand = b.copy(fortschrittRunden = (runde - 2).coerceAtLeast(0))
            val text = belagerungsinfos(listOf(stand), runde) { EckGebaeudeTyp.BAHNHOF }.getValue(ort)
            assertTrue(text.endsWith("Beginn von Runde 5"))
        }
        assertTrue(belagerungsinfos(listOf(b.copy(zusatzRunden = 1)), 1) { EckGebaeudeTyp.HAUPTBAHNHOF }
            .getValue(ort).endsWith("Beginn von Runde 10"))
        assertTrue(belagerungsinfos(listOf(b), 1) { null }.isEmpty())
    }

    @Test
    fun nachLadenNurNeueFassungOderGegenzeichnungAnzeigen() {
        val a = SpielerId("A")
        val b = SpielerId("B")
        val k = Konflikt(a, b)
        val v = Friedensvertrag(FriedensvertragId("frieden-1"), k.id, k.teilnehmer, setOf(a), setOf(b))
        val sieg = Belagerungssieg(k.id, KartenEcke(0, 0), EckGebaeudeTyp.BAHNHOF, a, b, 3, emptyMap())
        val u = Kriegsurkunde(5, Friedensart.ANGEBOT, listOf(sieg), v)
        val alt = SpielEventArbeitsbereich(geleseneUrkunden = setOf(u.meldungFuer(b)))
        val neu = SpielEventArbeitsbereichCodec.dekodieren(SPIEL_EVENT_SCHEMA_VERSION,
            SpielEventArbeitsbereichCodec.kodieren(alt)).getOrThrow()
        val gelesen = SpielEventReducer.phaseAbgleichen(neu, 7, "Zug").geleseneUrkunden
        assertTrue(u.meldungFuer(b) in gelesen)
        assertFalse(u.copy(stand = Friedensstand.ANGEBOTEN).meldungFuer(b) in gelesen)
        assertFalse(u.copy(fassung = 2).meldungFuer(b) in gelesen)
        assertTrue(beitrittshinweise(listOf(k.copy(sperren = listOf(
            Beitrittssperre(a, KriegsSeite.VERTEIDIGER, 25)))), a, 25).isEmpty())
    }

    @Test
    fun datenseitenSindSingletonsUndEntwuerfeDuerfenParallelExistieren() {
        var arbeitsbereich = SpielEventArbeitsbereich()
        arbeitsbereich = SpielEventReducer.datenseiteOeffnen(arbeitsbereich, EventDatenseite.SALDO)
        arbeitsbereich = SpielEventReducer.datenseiteOeffnen(arbeitsbereich, EventDatenseite.SALDO)
        arbeitsbereich = SpielEventReducer.entwurfOeffnen(
            arbeitsbereich,
            SpielEventInhalt.Handelsentwurf(gegenstand = "KOHLE"),
            id = "handel-1",
        )
        arbeitsbereich = SpielEventReducer.entwurfOeffnen(
            arbeitsbereich,
            SpielEventInhalt.Handelsentwurf(gegenstand = "EISEN"),
            id = "handel-2",
        )

        assertEquals(1, arbeitsbereich.events.count { it.inhalt is SpielEventInhalt.Datenseite })
        assertEquals(2, arbeitsbereich.events.count { it.inhalt is SpielEventInhalt.Handelsentwurf })
        assertEquals("handel-2", arbeitsbereich.aktivesEventId)
    }

    @Test
    fun reiterTeilenEinenPlatzUndSetzenJedenDialogSeparatFort() {
        var stand = SpielEventReducer.entwurfOeffnen(SpielEventArbeitsbereich(),
            SpielEventInhalt.Handelsentwurf(gegenstand = "BRETTER"), id = "unfertig")
        fun waehlen(seite: EventDatenseite) {
            stand = SpielEventReducer.datenseiteOeffnen(stand, seite)
        }
        fun fortsetzen(start: EventDatenseite, erwartet: EventDatenseite) {
            stand = SpielEventReducer.dialogOeffnen(SpielEventReducer.minimieren(stand), start)
            val aktiv = stand.events.single { it.id == stand.aktivesEventId }
            assertEquals(erwartet, (aktiv.inhalt as SpielEventInhalt.Datenseite).seite)
        }
        waehlen(EventDatenseite.MARKTPLATZ)
        waehlen(EventDatenseite.AUSSENHANDEL)
        waehlen(EventDatenseite.SALDO)
        waehlen(EventDatenseite.SCHULDEN)
        fortsetzen(EventDatenseite.MARKTPLATZ, EventDatenseite.AUSSENHANDEL)
        fortsetzen(EventDatenseite.SALDO, EventDatenseite.SCHULDEN)
        waehlen(EventDatenseite.WAEHRUNGSPOLITIK)
        stand = SpielEventArbeitsbereichCodec.dekodieren(
            SPIEL_EVENT_SCHEMA_VERSION, SpielEventArbeitsbereichCodec.kodieren(stand),
        ).getOrThrow()
        fortsetzen(EventDatenseite.SALDO, EventDatenseite.WAEHRUNGSPOLITIK)
        assertEquals(3, stand.events.size)
        stand = SpielEventReducer.schliessen(stand, requireNotNull(stand.aktivesEventId))
        fortsetzen(EventDatenseite.SALDO, EventDatenseite.SALDO)
        assertEquals("unfertig", stand.events.first().id)
    }

    @Test
    fun fokusMinimierungUndPhasenwechselSindDeterministisch() {
        var arbeitsbereich = SpielEventReducer.phaseAbgleichen(
            SpielEventArbeitsbereich(),
            zugId = 7,
            phase = "Prozug",
        )
        val prozugId = requireNotNull(arbeitsbereich.aktivesEventId)
        arbeitsbereich = SpielEventReducer.umschalten(arbeitsbereich, prozugId)
        assertNull(arbeitsbereich.aktivesEventId)

        arbeitsbereich = SpielEventReducer.phaseAbgleichen(arbeitsbereich, 7, "Prozug")
        assertNull(arbeitsbereich.aktivesEventId)
        arbeitsbereich = SpielEventReducer.phaseAbgleichen(arbeitsbereich, 7, "Epizug")
        assertEquals("phase:7:Epizug", arbeitsbereich.aktivesEventId)
        assertEquals(1, arbeitsbereich.events.count { it.istPhase })
        assertEquals("phase:7:Epizug", arbeitsbereich.events.first().id)
    }

    @Test
    fun phaseIstNichtSchliessbarUndEntwurfWirdNeuValidiert() {
        var arbeitsbereich = SpielEventReducer.phaseAbgleichen(
            SpielEventArbeitsbereich(),
            zugId = 9,
            phase = "Epizug",
        )
        arbeitsbereich = SpielEventReducer.entwurfOeffnen(
            arbeitsbereich,
            SpielEventInhalt.Kartenentwurf(
                werkzeug = "Seeweg",
                ersterOrt = "Hafen A",
                zielOrt = "Hafen B",
                ausgewaehlteTruppen = listOf("T1"),
            ),
            basisRevision = 2,
            id = "karte",
        )
        val nachSchliessen = SpielEventReducer.schliessen(arbeitsbereich, "phase:9:Epizug")
        assertTrue(nachSchliessen.events.any { it.id == "phase:9:Epizug" })

        val validiert = SpielEventReducer.neuValidieren(arbeitsbereich, 3) { it.id != "karte" }
        val karte = validiert.events.single { it.id == "karte" }
        assertTrue(karte.ungueltig)
        assertFalse(karte.meldung.isNullOrBlank())
        assertEquals("Hafen A", (karte.inhalt as SpielEventInhalt.Kartenentwurf).ersterOrt)
    }

    @Test
    fun codecErhaeltTypisierteTeilzustaendeUndLehntFremdesSchemaAb() {
        val original = SpielEventArbeitsbereich(
            aktivesEventId = "handel",
            events = listOf(
                SpielEvent(
                    id = "handel",
                    inhalt = SpielEventInhalt.Handelsentwurf(
                        besitzer = "Ausland",
                        erwerber = "Ada",
                        gegenstand = "STAHL",
                        menge = 3,
                        gesamtpreisCent = "1200",
                    ),
                    veraendert = true,
                ),
            ),
        )
        val json = SpielEventArbeitsbereichCodec.kodieren(original)
        assertEquals(original, SpielEventArbeitsbereichCodec.dekodieren(1, json).getOrThrow())
        assertTrue(SpielEventArbeitsbereichCodec.dekodieren(99, json).isFailure)
    }
}
