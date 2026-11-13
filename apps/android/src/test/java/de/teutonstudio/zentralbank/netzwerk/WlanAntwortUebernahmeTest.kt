package de.teutonstudio.zentralbank.netzwerk

import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.protokoll.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class WlanAntwortUebernahmeTest {
    private val sitzung = SpielSitzungDto(spielId = "7", spielerId = "p0", sessionToken = "erste-sitzung", revision = 0)
    private val sicht = BeobachtungsAuswertung.fuerSpieler(SpielZustand(spieler =
        List(7) { Spieler(SpielerId("p$it"), "Spieler $it") }), SpielerId("p0"))
    private fun beobachtung(revision: Long) = SpielBeobachtungAntwortDto(spielId = "7", spieler = "p0", revision = revision, beobachtung = sicht)
    private fun aktionen(revision: Long) = ErlaubteAktionenDto(spielId = "7", spieler = "p0", revision = revision, aktionen = emptyList())
    private fun bereich(revision: Long) = ArbeitsbereichAntwortDto(spielId = "7", spieler = "p0", revision = revision,
        inhalt = buildJsonObject { put("events", JsonArray(List(64) { index -> buildJsonObject {
            put("id", "$index"); put("eingabe", "Revision $revision · Entwurf $index 😀 ".repeat(30))
        } })) })

    @Test fun verspaeteteAbfragenSetzenKeineRevisionOderLokaleEingabeZurueck() {
        val aktuell = WlanMehrspielerZustand(sitzung = sitzung).antwortenUebernehmen(sitzung,
            beobachtung(100), aktionen(100), bereich(20))
        assertSame(aktuell, aktuell.antwortenUebernehmen(sitzung, beobachtung(99), aktionen(98), bereich(19)))
        val gespeichert = aktuell.arbeitsbereichUebernehmen(sitzung, bereich(21))
        val abfrage = gespeichert.antwortenUebernehmen(sitzung, beobachtung(101), aktionen(101), bereich(20))
        assertEquals(101L, abfrage.beobachtung!!.revision)
        assertEquals(101L, abfrage.erlaubteAktionen!!.revision)
        assertSame(gespeichert.arbeitsbereich, abfrage.arbeitsbereich)
        assertSame(abfrage, abfrage.arbeitsbereichUebernehmen(sitzung, bereich(19)))
        val nurBereich = abfrage.antwortenUebernehmen(sitzung, beobachtung(100), aktionen(100), bereich(22))
        assertSame(abfrage.beobachtung, nurBereich.beobachtung)
        assertSame(abfrage.erlaubteAktionen, nurBereich.erlaubteAktionen)
        assertEquals(bereich(22), nurBereich.arbeitsbereich)
    }

    @Test fun hundertUeberlappendeAntwortenUndSpeichernBehaltenDenNeuestenStand() = runBlocking {
        val zustand = MutableStateFlow(WlanMehrspielerZustand(sitzung = sitzung))
        val freigaben = List(100) { CompletableDeferred<Unit>() }
        val antworten = List(100) { index -> Triple(beobachtung(index + 1L), aktionen(index + 1L), bereich(index + 1L)) }
        val jobs = antworten.mapIndexed { index, antwort -> async(Dispatchers.Default) {
            freigaben[index].await()
            zustand.update { vorher ->
                val nachher = vorher.antwortenUebernehmen(sitzung, antwort.first, antwort.second, antwort.third)
                assertTrue((nachher.beobachtung?.revision ?: 0) >= (vorher.beobachtung?.revision ?: 0))
                assertTrue((nachher.erlaubteAktionen?.revision ?: 0) >= (vorher.erlaubteAktionen?.revision ?: 0))
                assertTrue((nachher.arbeitsbereich?.revision ?: 0) >= (vorher.arbeitsbereich?.revision ?: 0))
                nachher
            }
        } }
        val gespeicherterBereich = bereich(2000)
        zustand.update { it.arbeitsbereichUebernehmen(sitzung, gespeicherterBereich) }
        freigaben.asReversed().forEach { it.complete(Unit) }
        jobs.awaitAll()
        assertEquals(100L, zustand.value.beobachtung!!.revision)
        assertEquals(100L, zustand.value.erlaubteAktionen!!.revision)
        assertSame(gespeicherterBereich, zustand.value.arbeitsbereich)
        assertEquals(64, (zustand.value.arbeitsbereich!!.inhalt.jsonObject["events"] as JsonArray).size)
    }

    @Test fun antwortenVorTrennungSpielerwechselOderNeuanmeldungBleibenOhneWirkung() {
        val vorher = WlanMehrspielerZustand(sitzung = sitzung, meldung = "Aktueller Zustand")
        listOf(null, sitzung.copy(sessionToken = "neue-sitzung"), sitzung.copy(spielerId = "p1"),
            sitzung.copy(spielId = "8")).forEach { neu ->
            val aktuell = vorher.copy(sitzung = neu)
            assertSame(aktuell, aktuell.antwortenUebernehmen(sitzung, beobachtung(999), aktionen(999), bereich(999)))
            assertSame(aktuell, aktuell.arbeitsbereichUebernehmen(sitzung, bereich(999)))
        }
        assertSame(vorher, vorher.antwortenUebernehmen(sitzung, beobachtung(1).copy(spieler = "p1"), aktionen(1), bereich(1)))
        assertSame(vorher, vorher.antwortenUebernehmen(sitzung, beobachtung(1), aktionen(1).copy(spielId = "8"), bereich(1)))
        assertSame(vorher, vorher.arbeitsbereichUebernehmen(sitzung, bereich(1).copy(spieler = "p1")))
    }

    @Test fun erfolgreicheGleicheAbfrageLoeschtFehlerAberEineAlteAbfrageNicht() {
        val aktuell = WlanMehrspielerZustand(sitzung = sitzung).antwortenUebernehmen(sitzung,
            beobachtung(100), aktionen(100), bereich(20)).copy(fehler = "Zeitweilig nicht erreichbar")
        assertSame(aktuell, aktuell.antwortenUebernehmen(sitzung, beobachtung(99), aktionen(99), bereich(19)))
        val erholt = aktuell.antwortenUebernehmen(sitzung, beobachtung(100), aktionen(100), bereich(20))
        assertNull(erholt.fehler)
        assertSame(aktuell.beobachtung, erholt.beobachtung)
        assertSame(aktuell.arbeitsbereich, erholt.arbeitsbereich)
    }
}
