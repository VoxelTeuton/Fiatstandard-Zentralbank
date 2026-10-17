package de.teutonstudio.zentralbank.spielui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpielEventArbeitsbereichTest {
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
