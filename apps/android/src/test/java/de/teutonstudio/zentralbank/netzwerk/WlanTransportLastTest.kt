package de.teutonstudio.zentralbank.netzwerk

import de.teutonstudio.zentralbank.anwendung.*
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.protokoll.*
import de.teutonstudio.zentralbank.spielui.SpielEvent
import de.teutonstudio.zentralbank.spielui.SpielEventArbeitsbereich
import de.teutonstudio.zentralbank.spielui.SpielEventArbeitsbereichCodec
import de.teutonstudio.zentralbank.spielui.SpielEventInhalt
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicReference
import kotlin.system.measureTimeMillis

class WlanTransportLastTest {
    @Test fun verspaeteteEchteHttpAntwortStelltVerlasseneSitzungNichtWiederHer() = runBlocking {
        val spieler = List(7) { Spieler(SpielerId("p$it"), "Spieler $it") }
        val gespeichert = GespeichertesSpiel(7, SpielZustand(spieler = spieler),
            ereignisse = List(50000) { SpielEreignis.WarenkorbGeaendert(mapOf(Rohstoff.HOLZ to 1)) })
        val ablage = JsonTestAblage(gespeichert)
        WlanMehrspielerLaufzeit.verbindungVerlassen()
        WlanSpielHost(SpielNetzwerkDienst(ablage), 7).use { host ->
            host.starten()
            try {
                assertTrue(WlanMehrspielerLaufzeit.beitreten(WlanEndpunkt("127.0.0.1", host.port, 7), spieler[0].name))
                assertNotNull(WlanMehrspielerLaufzeit.zustand.value.beobachtung)
                val tor = ablage.naechsteLadungAnhalten()
                val aktualisierung = async { WlanMehrspielerLaufzeit.aktualisieren() }
                try {
                    withTimeout(10000) { tor.begonnen.await() }
                    WlanMehrspielerLaufzeit.verbindungVerlassen()
                } finally { tor.freigabe.complete(Unit) }
                withTimeout(10000) { aktualisierung.await() }
                val getrennt = WlanMehrspielerLaufzeit.zustand.value
                assertNull(getrennt.sitzung)
                assertNull(getrennt.beobachtung)
                assertNull(getrennt.erlaubteAktionen)
                assertNull(getrennt.arbeitsbereich)
                assertNull(getrennt.fehler)
                assertEquals("WLAN-Verbindung verlassen.", getrennt.meldung)
            } finally { WlanMehrspielerLaufzeit.verbindungVerlassen() }
        }
    }

    @Test fun zweiHttpClientsMitGrossemVerlaufPrivatenArbeitsbereichenUndPlan() = runBlocking {
        val spieler = List(7) { Spieler(SpielerId("p$it"), "Spieler $it") }
        val gespeichert = GespeichertesSpiel(7, SpielZustand(spieler = spieler, rundenzähler = 1,
            zugStatus = ZugStatus(1, spieler[0].id, ZugPhase.Epizug,
                ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true))),
            ereignisse = List(50000) { SpielEreignis.WarenkorbGeaendert(mapOf(Rohstoff.HOLZ to it % 10 + 1)) })
        val ablage = JsonTestAblage(gespeichert)
        val dienst = SpielNetzwerkDienst(ablage)
        WlanSpielHost(dienst, 7).use { host ->
            host.starten()
            val clients = List(2) { WlanSpielClient(WlanEndpunkt("127.0.0.1", host.port, 7)) }
            val sitzungen = clients.mapIndexed { i, client -> client.beitreten(spieler[i].name) }
            val bereiche = List(2) { person -> SpielEventArbeitsbereich(events = List(64) { index ->
                SpielEvent("p$person:$index", SpielEventInhalt.Kartenentwurf(
                    werkzeug = "krieg:Einheit bewegen", ersterOrt = "Feld $index", zielOrt = "Feld ${index + 1}",
                    ausgewaehlteTruppen = List(100) { "p$person:einheit:$index:$it" },
                ), basisRevision = 50000)
            }) }
            val inhalte = bereiche.map(SpielEventArbeitsbereichCodec::kodieren)
            clients.forEachIndexed { i, client ->
                val antwort = client.arbeitsbereichSpeichern(sitzungen[i].sessionToken,
                    anfrage = ArbeitsbereichSpeichernAnfrageDto(inhalt = inhalte[i]))
                assertEquals(inhalte[i], antwort.inhalt)
            }
            val fremderZugriff = runCatching {
                clients[0].arbeitsbereichLaden(sitzungen[0].sessionToken, spieler[1].id.wert)
            }.exceptionOrNull()
            assertTrue("Der fremde Arbeitsbereich darf über HTTP nicht lesbar sein", fremderZugriff is java.io.IOException)
            val dauer = measureTimeMillis {
                coroutineScope {
                    clients.mapIndexed { i, client -> async {
                        repeat(3) {
                            val token = sitzungen[i].sessionToken
                            val beobachtung = client.beobachten(token)
                            assertEquals(50000L, beobachtung.revision)
                            assertEquals(7, beobachtung.beobachtung.spieler.size)
                            assertEquals(spieler[i].id, beobachtung.beobachtung.betrachtenderSpieler)
                            val aktionen = client.erlaubteAktionen(token)
                            assertEquals(50000L, aktionen.revision)
                            assertEquals(gespeichert.sitzung().erlaubteAktionen(spieler[i].id).map { it.zuDto() }, aktionen.aktionen)
                            val bereich = client.arbeitsbereichLaden(token)
                            assertEquals(inhalte[i], bereich.inhalt)
                            assertEquals(bereiche[i], SpielEventArbeitsbereichCodec.dekodieren(bereich.eventSchemaVersion, bereich.inhalt).getOrThrow())
                            assertNotEquals(inhalte[1 - i], bereich.inhalt)
                        }
                    } }.awaitAll()
                }
            }
            val aktion = AktionAusfuehrenAnfrageDto(aktion = SpielAktion.SpielerStilSetzen(spieler[0].id,
                SpielerStil.AGGRESSIV).zuDto(), expectedRevision = 50000, commandId = "lasttest-plan")
            val ergebnis = clients[0].aktionAusfuehren(sitzungen[0].sessionToken, aktion)
            assertEquals(ergebnis, clients[0].aktionAusfuehren(sitzungen[0].sessionToken, aktion))
            val eigene = clients[0].beobachten(sitzungen[0].sessionToken)
            val fremde = clients[1].beobachten(sitzungen[1].sessionToken)
            assertEquals(1, eigene.plan!!.eintraege.size)
            assertEquals(SpielerStil.AGGRESSIV, eigene.beobachtung.eigeneWirtschaft.spielstil)
            assertNull(fremde.plan)
            assertEquals(SpielerStil.VORSICHTIG, fremde.beobachtung.spieler.first().spielstil)
            val persistiert = requireNotNull(ablage.spielLaden(7))
            assertEquals(50000, persistiert.ereignisse.size)
            assertEquals(gespeichert.ereignisse, persistiert.ereignisse)
            clients.forEachIndexed { i, client -> assertEquals(inhalte[i], client.arbeitsbereichLaden(sitzungen[i].sessionToken).inhalt) }
            val groessen = inhalte.map { Json.encodeToString(it).toByteArray(Charsets.UTF_8).size }
            println("WLAN_HTTP_LASTTEST clients=2 ereignisse=50000 events_pro_client=64 arbeitsbereich_bytes=$groessen poll_runden=3 dauer_ms=$dauer")
        }
    }

    /** Jede Abfrage dekodiert einen neuen vollständigen Datensatz; kein Objektidentitäts-Cache. */
    private class JsonTestAblage(spiel: GespeichertesSpiel) : SpielAblage {
        private val mutex = Mutex()
        private var inhalt = Json.encodeToString(spiel)
        class LadeTor {
            val begonnen = CompletableDeferred<Unit>()
            val freigabe = CompletableDeferred<Unit>()
        }
        private val naechstesTor = AtomicReference<LadeTor?>()
        fun naechsteLadungAnhalten() = LadeTor().also { check(naechstesTor.compareAndSet(null, it)) }
        override fun spielstaendeBeobachten() = flowOf(emptyList<SpielstandUebersicht>())
        override suspend fun spielLaden(id: Long): GespeichertesSpiel? {
            val tor = naechstesTor.getAndSet(null)
            val daten = mutex.withLock { Json.decodeFromString<GespeichertesSpiel>(inhalt).takeIf { it.id == id } }
            tor?.let { it.begonnen.complete(Unit); it.freigabe.await() }
            return daten
        }
        override suspend fun spielSpeichern(spiel: GespeichertesSpiel) = mutex.withLock { inhalt = Json.encodeToString(spiel) }
        override suspend fun spielLoeschen(id: Long) { error("Im Transporttest nicht vorgesehen") }
    }
}
