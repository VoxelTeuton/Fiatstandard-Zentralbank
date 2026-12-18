package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spieler
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerStil
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class SpielAblageVertragTest {
    private val anna = SpielerId("Anna")
    private val spiel = GespeichertesSpiel(
        id = 7,
        startzustand = SpielZustand(
            spieler = listOf(Spieler(id = anna, name = "Anna")),
        ),
        ereignisse = listOf(
            SpielEreignis.ProzugBegonnen(1L),
        ),
    )

    @Test
    fun speichernLadenBeobachtenUndLoeschenFolgenDemAblagevertrag() = runBlocking {
        val ablage: SpielAblage = ArbeitsspeicherSpielAblage()

        ablage.spielSpeichern(spiel)

        assertEquals(spiel, ablage.spielLaden(spiel.id))
        assertEquals(
            listOf(
                SpielstandUebersicht(
                    id = 7,
                    spielerNamen = listOf("Anna"),
                    runde = 0,
                ),
            ),
            ablage.spielstaendeBeobachten().first(),
        )
        assertEquals(
            true,
            ablage.spielLaden(spiel.id)
                ?.aktuellerZustand()
                ?.zugStatus
                ?.prozug
                ?.begonnen,
        )

        ablage.spielLoeschen(spiel.id)

        assertNull(ablage.spielLaden(spiel.id))
        assertEquals(emptyList<SpielstandUebersicht>(), ablage.spielstaendeBeobachten().first())
    }

    @Test
    fun mk2SpielstandErhaeltEinmalEinUmstellungsereignis() = runBlocking {
        val ablage = ArbeitsspeicherSpielAblage()
        val alt = spiel.copy(engineVersion = "4.3.0-mk2",
            startzustand = spiel.startzustand.copy(bankUndOffshoreRegelnAktiv = false))
        ablage.spielSpeichern(alt)
        val altzustand = alt.aktuellerZustand()
        val geladen = requireNotNull(SpielDienst(ablage).spielLaden(alt.id))
        assertEquals(alt.ereignisse + SpielEreignis.BankUndOffshoreRegelnAktiviert +
            SpielEreignis.DualzugRegelnAktiviert + SpielEreignis.EinzelzugAktiviert, geladen.ereignisse)
        assertEquals(de.teutonstudio.zentralbank.fachlogik.planung.Einzelzug.aktivieren(altzustand.copy(bankUndOffshoreRegelnAktiv = true)), geladen.aktuellerZustand())
        assertEquals(geladen, geladen.fuerAktuelleRegeln())
    }

    @Test
    fun alterSpielstandBleibtGespeichertWirdAberNichtAlsMk2Geladen() = runBlocking {
        val ablage = ArbeitsspeicherSpielAblage()
        val alt = spiel.copy(schemaVersion = 2, engineVersion = "2.0.0")
        ablage.spielSpeichern(alt)

        val fehler = assertThrows(IllegalArgumentException::class.java) {
            runBlocking { SpielDienst(ablage).spielLaden(alt.id) }
        }

        assertEquals(alt, ablage.spielLaden(alt.id))
        assertEquals(true, fehler.message.orEmpty().contains("bleibt unverändert erhalten"))
    }

    @Test
    fun arbeitsbereichHatEigeneRevisionUndBleibtBeiFachaktionErhalten() = runBlocking {
        val ablage = ArbeitsspeicherSpielAblage()
        ablage.spielSpeichern(spiel)
        val dienst = SpielDienst(ablage)
        val fachRevisionVorher = requireNotNull(dienst.spielLaden(spiel.id)).ereignisse.size

        val erster = dienst.arbeitsbereichSpeichern(spiel.id, anna, 1, JsonPrimitive("eins"))
        val zweiter = dienst.arbeitsbereichSpeichern(spiel.id, anna, 1, JsonPrimitive("zwei"))

        assertEquals(1L, erster.revision)
        assertEquals(2L, zweiter.revision)
        assertEquals(fachRevisionVorher, requireNotNull(dienst.spielLaden(spiel.id)).ereignisse.size)
        dienst.aktionAusfuehren(
            spiel.id,
            SpielAktion.SpielerStilSetzen(anna, SpielerStil.AGGRESSIV),
        ).getOrThrow()
        assertEquals(zweiter, dienst.arbeitsbereichLaden(spiel.id, anna))
    }

    private class ArbeitsspeicherSpielAblage : SpielAblage {
        private val spiele = MutableStateFlow<Map<Long, GespeichertesSpiel>>(emptyMap())

        override fun spielstaendeBeobachten() = spiele.map { gespeicherteSpiele ->
            gespeicherteSpiele.values
                .sortedBy { spiel -> spiel.id }
                .map { spiel -> spiel.zuUebersicht() }
        }

        override suspend fun spielLaden(id: Long): GespeichertesSpiel? = spiele.value[id]

        override suspend fun spielSpeichern(spiel: GespeichertesSpiel) {
            spiele.value = spiele.value + (spiel.id to spiel)
        }

        override suspend fun spielLoeschen(id: Long) {
            spiele.value = spiele.value - id
        }
    }
}
