package de.teutonstudio.zentralbank.netzwerk

import de.teutonstudio.zentralbank.adapter.json.ArbeitsspeicherSpielAblage
import de.teutonstudio.zentralbank.anwendung.GespeichertesSpiel
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.KartenVorlage
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spieler
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.ProzugStatus
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.fachlogik.modell.ZugStatus
import de.teutonstudio.zentralbank.fachlogik.modell.hasheSpielerPasswort
import de.teutonstudio.zentralbank.protokoll.AktionAusfuehrenAnfrageDto
import de.teutonstudio.zentralbank.protokoll.LobbyErstellenAnfrageDto
import de.teutonstudio.zentralbank.protokoll.LobbyKonfigurationDto
import de.teutonstudio.zentralbank.protokoll.LobbySpielerAendernDto
import de.teutonstudio.zentralbank.protokoll.LobbySpielerRegistrierenDto
import de.teutonstudio.zentralbank.protokoll.SpielBeitretenAnfrageDto
import de.teutonstudio.zentralbank.protokoll.SpielerAnmeldungDto
import de.teutonstudio.zentralbank.protokoll.ArbeitsbereichSpeichernAnfrageDto
import de.teutonstudio.zentralbank.protokoll.zuDto
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GeraeteZuordnungTest {
    @Test
    fun zugwechselAufGeteiltemGeraetBrauchtBeidePasswoerter(): Unit = runBlocking {
        val anna = SpielerId("Anna")
        val bert = SpielerId("Bert")
        val ablage = ArbeitsspeicherSpielAblage()
        ablage.spielSpeichern(
            GespeichertesSpiel(
                id = 7L,
                startzustand = SpielZustand(
                    spieler = listOf(
                        Spieler(anna, "Anna", passwortHash = hasheSpielerPasswort("anna-pw")),
                        Spieler(bert, "Bert", passwortHash = hasheSpielerPasswort("bert-pw")),
                    ),
                    aktiverSpieler = anna,
                    zugStatus = ZugStatus(
                        1L,
                        anna,
                        ZugPhase.Epizug,
                        ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true),
                    ),
                ),
            ),
        )
        val netz = SpielNetzwerkDienst(ablage)
        val sitzung = netz.beitreten(
            7L,
            SpielBeitretenAnfrageDto(
                anmeldungen = listOf(
                    SpielerAnmeldungDto("Anna", "anna-pw"),
                    SpielerAnmeldungDto("Bert", "bert-pw"),
                ),
            ),
        )

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                netz.aktionAusfuehren(
                    7L,
                    sitzung.sessionToken,
                    AktionAusfuehrenAnfrageDto(
                        aktion = SpielAktion.ZugBeenden.zuDto(),
                expectedRevision = sitzung.revision,
                        spielerPasswoerter = mapOf(anna.wert to "anna-pw"),
                    ),
                )
            }
        }

        netz.aktionAusfuehren(
            7L,
            sitzung.sessionToken,
            AktionAusfuehrenAnfrageDto(
                aktion = SpielAktion.ZugBeenden.zuDto(),
                expectedRevision = sitzung.revision,
                spielerPasswoerter = mapOf(
                    anna.wert to "anna-pw",
                    bert.wert to "bert-pw",
                ),
            ),
        )
        assertEquals(bert, ablage.spielLaden(7L)?.aktuellerZustand()?.aktiverSpieler)
    }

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
            assertEquals(alle.spielerId, netz.beobachten(spielId, alle.sessionToken).spieler)

            val einzeln = namen.map { name -> netz.beitreten(spielId, anmeldung(listOf(name))) }
            assertEquals(5, einzeln.map { it.spielerIds.single() }.toSet().size)
            assertEquals(drei.spielerId, netz.beobachten(spielId, drei.sessionToken).spieler)
            assertEquals(zwei.spielerId, netz.beobachten(spielId, zwei.sessionToken).spieler)

            val ersterStand = netz.arbeitsbereichSpeichern(
                spielId,
                einzeln[0].sessionToken,
                anfrage = ArbeitsbereichSpeichernAnfrageDto(
                    inhalt = JsonObject(mapOf("wert" to JsonPrimitive("eins"))),
                ),
            )
            val zweitesAGeraet = netz.beitreten(spielId, anmeldung(listOf("A")))
            assertEquals(ersterStand, netz.arbeitsbereichLaden(spielId, zweitesAGeraet.sessionToken))
            val letzterStand = netz.arbeitsbereichSpeichern(
                spielId,
                zweitesAGeraet.sessionToken,
                anfrage = ArbeitsbereichSpeichernAnfrageDto(
                    inhalt = JsonObject(mapOf("wert" to JsonPrimitive("zwei"))),
                ),
            )
            assertEquals(ersterStand.revision + 1, letzterStand.revision)
            assertEquals(letzterStand, netz.arbeitsbereichLaden(spielId, einzeln[0].sessionToken))
            assertThrows(UngueltigeSpielSitzung::class.java) {
                runBlocking {
                    netz.arbeitsbereichLaden(
                        spielId,
                        einzeln[1].sessionToken,
                        betrachteterSpieler = einzeln[0].spielerId,
                    )
                }
            }
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking {
                    netz.arbeitsbereichSpeichern(
                        spielId,
                        einzeln[0].sessionToken,
                        anfrage = ArbeitsbereichSpeichernAnfrageDto(
                            inhalt = JsonObject(
                                mapOf("events" to JsonArray(List(65) { JsonObject(emptyMap()) })),
                            ),
                        ),
                    )
                }
            }
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking {
                    netz.arbeitsbereichSpeichern(
                        spielId,
                        einzeln[0].sessionToken,
                        anfrage = ArbeitsbereichSpeichernAnfrageDto(
                            inhalt = JsonObject(
                                mapOf("inhalt" to JsonPrimitive("x".repeat(256 * 1024))),
                            ),
                        ),
                    )
                }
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
