package de.teutonstudio.zentralbank.netzwerk

import de.teutonstudio.zentralbank.adapter.json.ArbeitsspeicherSpielAblage
import de.teutonstudio.zentralbank.fachlogik.modell.KartenVorlage
import de.teutonstudio.zentralbank.protokoll.LobbyErstellenAnfrageDto
import de.teutonstudio.zentralbank.protokoll.LobbyKonfigurationDto
import de.teutonstudio.zentralbank.protokoll.LobbySpielerAendernDto
import de.teutonstudio.zentralbank.protokoll.LobbySpielerRegistrierenDto
import de.teutonstudio.zentralbank.protokoll.SpielBeitretenAnfrageDto
import de.teutonstudio.zentralbank.protokoll.SpielerAnmeldungDto
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GeraeteZuordnungTest {
    @Test
    fun fortsetzungslobbyKannVonFuenfAufEinsUeberDreiPlusZweiZuEinzelgeraetenWechseln(): Unit =
        runBlocking {
            val ablage = ArbeitsspeicherSpielAblage()
            val lobbyDienst = MehrspielerLobbyDienst(ablage)
            val lobby = lobbyDienst.erstellen(
                LobbyErstellenAnfrageDto(
                    konfiguration = LobbyKonfigurationDto(
                        name = "Zuordnung",
                        maximaleSpieler = 5,
                        karte = KartenVorlage(id = "test", name = "Test"),
                        startBauteile = emptyMap(),
                    ),
                ),
            )
            val namen = listOf("A", "B", "C", "D", "E")
            val sitzungen = namen.mapIndexed { index, name ->
                lobbyDienst.spielerRegistrieren(
                    lobby.lobbyId,
                    LobbySpielerRegistrierenDto(
                        name = name,
                        passwort = "pw-$name",
                        farbe = farben[index],
                    ),
                )
            }
            sitzungen.forEach {
                lobbyDienst.spielerAendern(
                    lobby.lobbyId,
                    it.sessionToken,
                    LobbySpielerAendernDto(bereit = true),
                )
            }
            val spielId = lobbyDienst.starten(lobby.lobbyId, lobby.hostToken).spielId.toLong()
            val netz = SpielNetzwerkDienst(ablage)

            val alle = netz.beitreten(spielId, anmeldung(namen))
            assertEquals(5, alle.spielerIds.size)

            val drei = netz.beitreten(spielId, anmeldung(namen.take(3)))
            val zwei = netz.beitreten(spielId, anmeldung(namen.drop(3)))
            assertEquals(3, drei.spielerIds.size)
            assertEquals(2, zwei.spielerIds.size)
            assertThrows(UngueltigeSpielSitzung::class.java) {
                runBlocking { netz.beobachten(spielId, alle.sessionToken) }
            }

            val einzeln = namen.map { name -> netz.beitreten(spielId, anmeldung(listOf(name))) }
            assertEquals(5, einzeln.map { it.spielerIds.single() }.toSet().size)
            assertThrows(UngueltigeSpielSitzung::class.java) {
                runBlocking { netz.beobachten(spielId, drei.sessionToken) }
            }
            assertThrows(UngueltigeSpielSitzung::class.java) {
                runBlocking { netz.beobachten(spielId, zwei.sessionToken) }
            }
            Unit
        }

    @Test
    fun falschesPasswortKannKeineFortsetzungssitzungUebernehmen(): Unit = runBlocking {
        val ablage = ArbeitsspeicherSpielAblage()
        val lobbyDienst = MehrspielerLobbyDienst(ablage)
        val lobby = lobbyDienst.erstellen(
            LobbyErstellenAnfrageDto(
                konfiguration = LobbyKonfigurationDto(
                    maximaleSpieler = 3,
                    karte = KartenVorlage(id = "test", name = "Test"),
                    startBauteile = emptyMap(),
                ),
            ),
        )
        val namen = listOf("A", "B", "C")
        namen.forEachIndexed { index, name ->
            val sitzung = lobbyDienst.spielerRegistrieren(
                lobby.lobbyId,
                LobbySpielerRegistrierenDto(
                    name = name,
                    passwort = "pw-$name",
                    farbe = farben[index],
                ),
            )
            lobbyDienst.spielerAendern(
                lobby.lobbyId,
                sitzung.sessionToken,
                LobbySpielerAendernDto(bereit = true),
            )
        }
        val spielId = lobbyDienst.starten(lobby.lobbyId, lobby.hostToken).spielId.toLong()

        assertThrows(UngueltigeSpielerAnmeldung::class.java) {
            runBlocking {
                SpielNetzwerkDienst(ablage).beitreten(
                    spielId,
                    SpielBeitretenAnfrageDto(
                        anmeldungen = listOf(SpielerAnmeldungDto("A", "falsch")),
                    ),
                )
            }
        }
        Unit
    }

    private fun anmeldung(namen: List<String>) = SpielBeitretenAnfrageDto(
        anmeldungen = namen.map { SpielerAnmeldungDto(it, "pw-$it") },
    )

    private companion object {
        val farben = listOf("ORANGE", "OCKER", "GRUEN", "TUERKIS", "BLAU")
    }
}
