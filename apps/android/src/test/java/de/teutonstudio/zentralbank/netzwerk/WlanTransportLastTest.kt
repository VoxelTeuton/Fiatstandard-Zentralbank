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
    @Test fun kompakterHttpAbrufErhaeltZehntausenderStapelTeilgruppenUndRevisionsschutz() = runBlocking {
        val anna = SpielerId("anna")
        val bert = SpielerId("bert")
        val grund = Spielkarte(id = "wlan-stapel", name = "WLAN-Stapel", hexagon = KartenHexagon(radius = 32))
        val start = grund.wasserKanten().first()
        val einheiten = List(20000) { KriegsEinheitBelegung("e-$it", KriegsEinheitTyp.KRIEGSSCHIFF,
            if (it < 10000) anna else bert, ort = KartenOrt.Kante(start)) }
        val zustand = SpielZustand(einzelzug = true, dualzugRegelnAktiv = true, spieler = listOf(Spieler(anna, "Anna", rohstoffe = mapOf(Rohstoff.SCHWEROEL to 20)), Spieler(bert, "Bert")),
            karte = grund.copy(gelaendefelder = listOf(GelaendeFeld(angrenzendeFelder(start).first(), GelaendeTyp.EBENE)),
                belegung = KartenBelegung(kriegseinheiten = einheiten)), rundenzähler = 1,
            zugStatus = ZugStatus(1, anna, ZugPhase.Zug, ProzugStatus(begonnen = true)))
        val ablage = JsonTestAblage(GespeichertesSpiel(7, zustand))
        WlanMehrspielerLaufzeit.verbindungVerlassen()
        WlanSpielHost(SpielNetzwerkDienst(ablage), 7).use { host ->
            host.starten()
            try {
                val endpunkt = WlanEndpunkt("127.0.0.1", host.port, 7)
                val client = WlanSpielClient(endpunkt)
                val sitzung = client.beitreten("Anna")
                val fremd = client.beitreten("Bert")
                lateinit var kompakt: ErlaubteAktionenDto
                val abruf = measureTimeMillis { kompakt = client.erlaubteAktionen(sitzung.sessionToken, bewegungenAlsAuswahl = true) }
                assertEquals(einheiten.take(10000).map { it.id }.sorted(), kompakt.bewegungsStapel!!.single().einheitenIds)
                assertEquals(start, kompakt.bewegungsStapel!!.single().position)
                assertTrue(kompakt.aktionen.map { it.zuDomain() }.none { it is SpielAktion.KriegsEinheitBewegen || it is SpielAktion.KriegsEinheitenBewegen })
                assertTrue(client.erlaubteAktionen(fremd.sessionToken, bewegungenAlsAuswahl = true).bewegungsStapel!!.isEmpty())
                val alle = kompakt.bewegungsStapel!!.single().einheitenIds.toSet()
                lateinit var ziele: ErlaubteAktionenDto
                val pruefung = measureTimeMillis { ziele = client.bewegungsZiele(sitzung.sessionToken, null, alle, 0) }
                assertTrue(ziele.aktionen.isNotEmpty())
                assertTrue(ziele.aktionen.all { (it.zuDomain() as SpielAktion.KriegsEinheitenBewegen).ids == alle.sorted() })
                val teil = setOf("e-9999", "e-2", "e-517")
                val teilAntwort = client.bewegungsZiele(sitzung.sessionToken, null, teil, 0)
                assertTrue(teilAntwort.aktionen.isNotEmpty())
                assertTrue(teilAntwort.aktionen.all { (it.zuDomain() as SpielAktion.KriegsEinheitenBewegen).ids == teil.sorted() })
                assertTrue(client.bewegungsZiele(fremd.sessionToken, null, teil, 0).aktionen.isEmpty())
                assertTrue(client.bewegungsZiele(sitzung.sessionToken, null, setOf("e-0", "e-10000"), 0).aktionen.isEmpty())
                assertTrue(client.bewegungsZiele(sitzung.sessionToken, null, setOf("fehlt"), 0).aktionen.isEmpty())
                assertTrue(client.bewegungsZiele(sitzung.sessionToken, null, emptySet(), 0).aktionen.isEmpty())
                assertTrue(runCatching { client.bewegungsZiele(sitzung.sessionToken, null, teil, -1) }.exceptionOrNull() is java.io.IOException)
                assertTrue(runCatching { client.bewegungsZiele("ungueltig", null, teil, 0) }.exceptionOrNull() is java.io.IOException)
                lateinit var uiSitzung: de.teutonstudio.zentralbank.netzwerk.WlanMehrspielerZustand
                val beitritt = measureTimeMillis {
                    assertTrue(WlanMehrspielerLaufzeit.beitreten(endpunkt, "Anna"))
                    uiSitzung = WlanMehrspielerLaufzeit.zustand.value
                }
                assertNull(uiSitzung.fehler)
                assertEquals(10000, uiSitzung.erlaubteAktionen!!.bewegungsStapel!!.single().einheitenIds.size)
                assertEquals(teilAntwort.aktionen.map { it.zuDomain() }, WlanMehrspielerLaufzeit.bewegungsZiele(teil, 0))
                val fernziel = WlanMehrspielerLaufzeit.bewegungsZiele(teil, 0, mitReichweite = true)
                    .filterIsInstance<SpielAktion.KriegsEinheitenBewegen>().first { !sindBenachbarteKanten(start, it.naechsteKante) }
                val kosten = requireNotNull(WlanMehrspielerLaufzeit.bewegungskosten(teil, 0, fernziel.naechsteKante))
                assertEquals(teil.size, kosten.anzahl)
                assertEquals(Rohstoff.SCHWEROEL, kosten.typ.bewegungsRohstoff)
                assertEquals(20, kosten.verfuegbar)
                assertTrue(kosten.abschnitte.all { it.menge == 1 })
                assertTrue(runCatching {
                    client.bewegungsZiele(fremd.sessionToken, null, teil, 0, kostenziel = fernziel.naechsteKante)
                }.exceptionOrNull() is java.io.IOException)
                client.aktionAusfuehren(sitzung.sessionToken, AktionAusfuehrenAnfrageDto(
                    aktion = fernziel.zuDto(), expectedRevision = 0, commandId = "wlan-teilgruppe"))
                val danach = client.beobachten(sitzung.sessionToken)
                assertEquals(teil.sorted(), (danach.plan!!.eintraege.single().aktion as SpielAktion.KriegsEinheitenBewegen).ids)
                val pfeil = danach.planVerlauf!!.bewegungen.single()
                assertEquals(start, pfeil.start)
                assertTrue(pfeil.weg.size > 1)
                assertEquals(fernziel.naechsteKante, pfeil.weg.last())
                assertEquals(pfeil.weg, kosten.abschnitte.map { it.kante })
                assertEquals(pfeil.weg.size, kosten.gesamt)
                val rueckweg = client.bewegungsZiele(sitzung.sessionToken, null, teil, danach.revision,
                    kostenziel = pfeil.weg.first()).bewegungskosten!!
                assertEquals(20 - kosten.gesamt, rueckweg.verfuegbar)
                val neu = client.erlaubteAktionen(sitzung.sessionToken, bewegungenAlsAuswahl = true)
                assertEquals(danach.revision, neu.revision)
                assertEquals(listOf(3, 9997), neu.bewegungsStapel!!.map { it.einheitenIds.size }.sorted())
                assertTrue(runCatching { client.bewegungsZiele(sitzung.sessionToken, null, teil, 0) }.exceptionOrNull() is java.io.IOException)
                val fremdeSicht = client.beobachten(fremd.sessionToken)
                assertNull(fremdeSicht.plan)
                assertTrue(fremdeSicht.planVerlauf?.bewegungen.isNullOrEmpty())
                assertEquals(KartenOrt.Kante(start), fremdeSicht.beobachtung.karte!!.kriegseinheiten.first { it.id == "e-2" }.ort)
                WlanMehrspielerLaufzeit.aktualisieren()
                val tor = ablage.naechsteLadungAnhalten()
                val verzoegert = async { runCatching { WlanMehrspielerLaufzeit.bewegungsZiele(teil, danach.revision) } }
                try {
                    withTimeout(10000) { tor.begonnen.await() }
                    WlanMehrspielerLaufzeit.verbindungVerlassen()
                } finally { tor.freigabe.complete(Unit) }
                assertTrue(withTimeout(10000) { verzoegert.await() }.isFailure)
                assertNull(WlanMehrspielerLaufzeit.zustand.value.sitzung)
                println("WLAN_TRUPPENAUSWAHL einheiten=20000 eigener_stapel=10000 kompakt_ms=$abruf ziele=${ziele.aktionen.size} pruefung_ms=$pruefung ui_beitritt_ms=$beitritt teilgruppe=korrekt revision_und_sitzungswechsel=geschuetzt")
            } finally { WlanMehrspielerLaufzeit.verbindungVerlassen() }
        }
    }

    @Test fun kleinerKompakterAbrufBehaeltAlteAktionenUndVollstaendigeTeilgruppenauswahl() = runBlocking {
        val anna = SpielerId("anna")
        val grund = Spielkarte(id = "wlan-klein", name = "WLAN", hexagon = KartenHexagon(radius = 2))
        val start = grund.wasserKanten().first()
        val zustand = SpielZustand(einzelzug = true, dualzugRegelnAktiv = true, spieler = listOf(Spieler(anna, "Anna", rohstoffe = mapOf(Rohstoff.SCHWEROEL to 20))),
            karte = grund.copy(gelaendefelder = listOf(GelaendeFeld(angrenzendeFelder(start).first(), GelaendeTyp.EBENE)),
                belegung = KartenBelegung(kriegseinheiten = List(3) { KriegsEinheitBelegung("e-$it", KriegsEinheitTyp.KRIEGSSCHIFF, anna, ort = KartenOrt.Kante(start)) })),
            rundenzähler = 1, zugStatus = ZugStatus(1, anna, ZugPhase.Zug, ProzugStatus(begonnen = true)))
        WlanSpielHost(SpielNetzwerkDienst(JsonTestAblage(GespeichertesSpiel(7, zustand))), 7).use { host ->
            host.starten()
            val client = WlanSpielClient(WlanEndpunkt("127.0.0.1", host.port, 7))
            val token = client.beitreten("Anna").sessionToken
            val alt = client.erlaubteAktionen(token)
            val kompakt = client.erlaubteAktionen(token, bewegungenAlsAuswahl = true)
            assertEquals(alt.aktionen.filterNot { val a = it.zuDomain(); a is SpielAktion.KriegsEinheitBewegen || a is SpielAktion.KriegsEinheitenBewegen }, kompakt.aktionen)
            assertNull(alt.bewegungsStapel)
            val roh = roheAntwort(host.port, "/api/v1/games/7/actions", token, null).second.toString(Charsets.UTF_8)
            assertFalse(Json.parseToJsonElement(roh).jsonObject.containsKey("bewegungsStapel"))
            val engine = de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine()
            val kanten = grund.hexagon.felder().flatMap { it.kanten() }.distinct()
            for (maske in 1..7) {
                val ids = (0..2).filter { maske and (1 shl it) != 0 }.map { "e-$it" }
                val erwartet = kanten.map { ziel -> if (ids.size == 1) SpielAktion.KriegsEinheitBewegen(anna, ids.single(), ziel)
                    else SpielAktion.KriegsEinheitenBewegen(anna, ids, ziel) }.filter { engine.pruefe(zustand, it).isSuccess }
                    .sortedBy(de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung::aktionsSchluessel)
                val erreichbar = client.bewegungsZiele(token, null, ids.toSet(), 0, mitReichweite = true)
                fun ziel(aktion: SpielAktion) = when (aktion) {
                    is SpielAktion.KriegsEinheitBewegen -> aktion.naechsteKante
                    is SpielAktion.KriegsEinheitenBewegen -> aktion.naechsteKante
                    else -> error("Keine Bewegung")
                }
                assertEquals(erwartet.map(::ziel).toSet(), erreichbar.erreichbareKanten!!.toSet())
                assertEquals(erwartet.filter { sindBenachbarteKanten(start, ziel(it)) },
                    client.bewegungsZiele(token, null, ids.toSet(), 0).aktionen.map { it.zuDomain() })
            }
        }
    }

    @Test fun verspaeteteEchteHttpAntwortStelltVerlasseneSitzungNichtWiederHer() = runBlocking {
        val spieler = List(7) { Spieler(SpielerId("p$it"), "Spieler $it") }
        val gespeichert = GespeichertesSpiel(7, SpielZustand(spieler = spieler),
            ereignisse = List(50000) { SpielEreignis.WarenkorbGeaendert(mapOf(Rohstoff.BRETTER to 1)) })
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
        val gespeichert = GespeichertesSpiel(7, SpielZustand(einzelzug = true, dualzugRegelnAktiv = true, spieler = spieler, rundenzähler = 1,
            zugStatus = ZugStatus(1, spieler[0].id, ZugPhase.Zug,
                ProzugStatus(begonnen = true))),
            ereignisse = List(50000) { SpielEreignis.WarenkorbGeaendert(mapOf(Rohstoff.BRETTER to it % 10 + 1)) })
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
        val zustand = SpielZustand(einzelzug = true, dualzugRegelnAktiv = true, spieler = spieler, karte = karte, rundenzähler = 1,
            marktpreise = Rohstoff.entries.associateWith { Geld.cent(101L + it.ordinal * 2) },
            zugStatus = ZugStatus(1, spieler[0].id, ZugPhase.Zug,
                ProzugStatus(begonnen = true)))
        val gespeichert = GespeichertesSpiel(7, zustand)
        val ablage = JsonTestAblage(gespeichert)
        WlanSpielHost(SpielNetzwerkDienst(ablage), 7).use { host ->
            host.starten()
            val clients = List(2) { WlanSpielClient(WlanEndpunkt("127.0.0.1", host.port, 7)) }
            val sitzungen = clients.mapIndexed { i, c -> c.beitreten(spieler[i].name) }
            val erwartet = spieler.take(2).map {
                de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung.fuerSpieler(zustand, it.id, mitBankdetails = true, mitMilitaer = true)
            }
            val pfad = "/api/v1/games/7/observation"
            val identisch = roheAntwort(host.port, pfad, sitzungen[0].sessionToken, null)
            val gzip = roheAntwort(host.port, pfad, sitzungen[0].sessionToken, "br, GZip; q=0.8")
            assertNull(identisch.first["content-encoding"])
            assertEquals("gzip", gzip.first["content-encoding"])
            assertEquals(gzip.second.size.toString(), gzip.first["content-length"])
            assertEquals("Accept-Encoding", gzip.first["vary"])
            val entpackt = java.util.zip.GZIPInputStream(gzip.second.inputStream()).use { it.readBytes() }
            assertArrayEquals(identisch.second, entpackt)
            assertFalse(entpackt.toString(Charsets.UTF_8).contains("\"militaer\""))
            assertFalse(entpackt.toString(Charsets.UTF_8).contains("\"finanzierung\""))
            assertEquals(erwartet[0].copy(militaer = null, finanzierung = null), Json { classDiscriminator = "art" }
                .decodeFromString<SpielBeobachtungAntwortDto>(entpackt.toString(Charsets.UTF_8)).beobachtung)
            assertTrue("Große Karten müssen auf der Leitung deutlich kleiner werden", gzip.second.size < identisch.second.size / 3)
            val ausgeschlossen = roheAntwort(host.port, pfad, sitzungen[0].sessionToken, "gzip;q=0, *;q=1")
            assertNull(ausgeschlossen.first["content-encoding"])
            assertArrayEquals(identisch.second, ausgeschlossen.second)
            val klein = roheAntwort(host.port, pfad, "ungueltig", "gzip")
            assertNull(klein.first["content-encoding"])
            assertTrue(klein.second.size < 4096)
            println("WLAN_KARTEN_KOMPRESSION identity_bytes=${identisch.second.size} gzip_bytes=${gzip.second.size} inhalt=bytegleich")
            val dauer = measureTimeMillis {
                coroutineScope {
                    clients.mapIndexed { i, client -> async {
                        repeat(3) {
                            val antwort = withTimeout(60000) { client.beobachten(sitzungen[i].sessionToken) }
                            assertEquals(0L, antwort.revision)
                            assertEquals(erwartet[i], antwort.beobachtung)
                            assertEquals(1000, requireNotNull(antwort.beobachtung.militaer).schienen.size)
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
                    de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung.fuerSpieler(neu.startzustand, it.id, mitBankdetails = true, mitMilitaer = true)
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

    private fun roheAntwort(port: Int, pfad: String, token: String, kodierung: String?): Pair<Map<String, String>, ByteArray> =
        java.net.Socket("127.0.0.1", port).use { socket ->
            socket.soTimeout = 8000
            val anfrage = buildString {
                append("GET $pfad HTTP/1.1\r\nHost: localhost\r\nAuthorization: Bearer $token\r\n")
                if (kodierung != null) append("accept-encoding: $kodierung\r\n")
                append("Connection: close\r\n\r\n")
            }
            socket.getOutputStream().write(anfrage.toByteArray(Charsets.ISO_8859_1))
            val antwort = socket.getInputStream().readBytes().toString(Charsets.ISO_8859_1)
            val trennung = antwort.indexOf("\r\n\r\n")
            assertTrue(trennung > 0)
            val kopf = antwort.substring(0, trennung).split("\r\n")
            val felder = kopf.drop(1).associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
            val bytes = antwort.substring(trennung + 4).toByteArray(Charsets.ISO_8859_1)
            assertEquals(bytes.size.toString(), felder["content-length"])
            felder to bytes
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
