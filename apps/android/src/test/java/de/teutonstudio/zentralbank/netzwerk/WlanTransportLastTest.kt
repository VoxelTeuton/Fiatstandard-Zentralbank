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

    @Test fun zweiHttpClientsErhaltenGrosseKarteUndNachfolgendeRevisionVollstaendig() = runBlocking {
        val spieler = List(7) { Spieler(SpielerId("p$it"), "Spieler $it") }
        val hexagon = KartenHexagon(radius = 32)
        val land = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        val positionen = land.map { it.position }.toSet()
        val schienen = land.flatMap { it.position.kanten() }.distinct()
            .filter { angrenzendeFelder(it).all { f -> f in positionen } }.take(1000)
            .mapIndexed { i, k -> KantenBelegung(k, erbautVon = spieler[i % 7].id) }
        val gebaeude = schienen.flatMap { listOf(it.position.anfang, it.position.ende) }.distinct().take(140)
            .mapIndexed { i, ecke -> EckBelegung(ecke,
                if (i < 7) EckGebaeudeTyp.HAUPTBAHNHOF else EckGebaeudeTyp.GROSSBAHNHOF, spieler[i % 7].id) }
        val anlagen = land.take(600).mapIndexed { i, f -> FeldBelegung(f.position,
            FeldAnlage.Abbaueinheit(Rohstoff.NAHRUNG), AnlagenZustand.entries[i % 3]) }
        val einheiten = schienen.take(64).mapIndexed { i, k -> KriegsEinheitBelegung("panzer-$i",
            KriegsEinheitTyp.PANZER, spieler[1].id, ort = KartenOrt.Kante(k.position)) }
        val karte = Spielkarte(id = "http-lastkarte", name = "Große Karte", hexagon = hexagon,
            gelaendefelder = land, belegung = KartenBelegung(ecken = gebaeude, kanten = schienen,
                felder = anlagen, kriegseinheiten = einheiten))
        val zustand = SpielZustand(spieler = spieler, karte = karte, rundenzähler = 1,
            marktpreise = Rohstoff.entries.associateWith { Geld.cent(101L + it.ordinal * 2) },
            zugStatus = ZugStatus(1, spieler[0].id, ZugPhase.Epizug,
                ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
        val gespeichert = GespeichertesSpiel(7, zustand)
        val ablage = JsonTestAblage(gespeichert)
        WlanSpielHost(SpielNetzwerkDienst(ablage), 7).use { host ->
            host.starten()
            val clients = List(2) { WlanSpielClient(WlanEndpunkt("127.0.0.1", host.port, 7)) }
            val sitzungen = clients.mapIndexed { i, c -> c.beitreten(spieler[i].name) }
            val erwartet = spieler.take(2).map {
                de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung.fuerSpieler(zustand, it.id)
            }
            val dauer = measureTimeMillis {
                coroutineScope {
                    clients.mapIndexed { i, client -> async {
                        repeat(3) {
                            val antwort = withTimeout(60000) { client.beobachten(sitzungen[i].sessionToken) }
                            assertEquals(0L, antwort.revision)
                            assertEquals(erwartet[i], antwort.beobachtung)
                            val brett = requireNotNull(antwort.beobachtung.karte)
                            assertEquals(6144, brett.felder.size)
                            assertEquals(1000, brett.handelslinien.size)
                            assertEquals(600, brett.feldAnlagen.size)
                            assertEquals(64, brett.kriegseinheiten.size)
                            assertEquals(7, brett.erreichbarkeit.size)
                        }
                    } }.awaitAll()
                }
            }
            repeat(2) { runde ->
                val token = sitzungen[0].sessionToken
                val beobachtungMs = measureTimeMillis { assertEquals(erwartet[0], clients[0].beobachten(token).beobachtung) }
                val aktionenMs = measureTimeMillis { assertEquals(0L, clients[0].erlaubteAktionen(token).revision) }
                val bereichMs = measureTimeMillis { assertNotNull(clients[0].arbeitsbereichLaden(token)) }
                println("WLAN_KARTEN_TEILAUFRUFE lauf=$runde beobachtung_ms=$beobachtungMs aktionen_ms=$aktionenMs arbeitsbereich_ms=$bereichMs")
            }
            WlanMehrspielerLaufzeit.verbindungVerlassen()
            try {
                val uiBeitritt = measureTimeMillis {
                    assertTrue(withTimeout(60000) {
                        WlanMehrspielerLaufzeit.beitreten(WlanEndpunkt("127.0.0.1", host.port, 7), spieler[0].name)
                    })
                }
                val uiVorher = WlanMehrspielerLaufzeit.zustand.value
                assertNull(uiVorher.fehler)
                assertEquals(erwartet[0], requireNotNull(uiVorher.beobachtung).beobachtung)
                assertEquals(0L, requireNotNull(uiVorher.erlaubteAktionen).revision)
                assertNotNull(uiVorher.arbeitsbereich)
                val neueKarte = karte.copy(name = "Geänderte große Karte", belegung = karte.belegung.copy(
                    ecken = gebaeude.mapIndexed { i, h -> if (i == 0) h.copy(besitzer = null, zustand = BauwerkZustand.ZERSTOERT) else h },
                    felder = anlagen.dropLast(1)))
                val neu = gespeichert.copy(startzustand = zustand.copy(karte = neueKarte,
                    konflikte = setOf(Konflikt(spieler[0].id, spieler[1].id))), planungsRevision = 1)
                // Der Transporttest ersetzt den autoritativen Ablage-Snapshot. Er
                // behauptet damit keine Ausführung dieser Änderungen durch eine Spielaktion.
                ablage.spielSpeichern(neu)
                val erwartetNeu = spieler.take(2).map {
                    de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung.fuerSpieler(neu.startzustand, it.id)
                }
                val neueAntworten = coroutineScope {
                    clients.mapIndexed { i, c -> async { c.beobachten(sitzungen[i].sessionToken) } }.awaitAll()
                }
                neueAntworten.forEachIndexed { i, antwort ->
                    assertEquals(1L, antwort.revision)
                    assertEquals(erwartetNeu[i], antwort.beobachtung)
                    assertNotEquals(erwartet[i], antwort.beobachtung)
                    val brett = requireNotNull(antwort.beobachtung.karte)
                    assertEquals(599, brett.feldAnlagen.size)
                    assertTrue(brett.erreichbarkeit.single { it.spieler == spieler[0].id }.ecken.isEmpty())
                    assertTrue(antwort.beobachtung.spieler.first().erreichbareWirtschaftsstandorte.isEmpty())
                }
                assertEquals(600, requireNotNull(erwartet.first().karte).feldAnlagen.size)
                assertFalse(requireNotNull(erwartet.first().karte).erreichbarkeit.first { it.spieler == spieler[0].id }.ecken.isEmpty())
                val uiAktualisierung = measureTimeMillis {
                    withTimeout(60000) { WlanMehrspielerLaufzeit.aktualisieren() }
                }
                val uiNachher = WlanMehrspielerLaufzeit.zustand.value
                assertNull(uiNachher.fehler)
                assertEquals(erwartetNeu[0], requireNotNull(uiNachher.beobachtung).beobachtung)
                assertEquals(1L, requireNotNull(uiNachher.beobachtung).revision)
                assertEquals(1L, requireNotNull(uiNachher.erlaubteAktionen).revision)
                assertNotNull(uiNachher.arbeitsbereich)
                println("WLAN_KARTEN_LAUFZEIT beitritt_ms=$uiBeitritt aktualisieren_ms=$uiAktualisierung beobachtung_aktionen_arbeitsbereich=korrekt")
                val konfliktAktionenMs = measureTimeMillis {
                    assertEquals(1L, clients[0].erlaubteAktionen(sitzungen[0].sessionToken).revision)
                }
                println("WLAN_KARTEN_KONFLIKT aktionsabruf_ms=$konfliktAktionenMs")
                val groesse = Json.encodeToString(erwartet.first()).toByteArray(Charsets.UTF_8).size
                println("WLAN_KARTEN_HTTP clients=2 land=6144 schienen=1000 anlagen=600 spieler=7 panzer=64 polls_pro_client=3 beobachtung_json_bytes=$groesse poll_dauer_ms=$dauer revision_0_zu_1=korrekt")
            } finally { WlanMehrspielerLaufzeit.verbindungVerlassen() }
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
