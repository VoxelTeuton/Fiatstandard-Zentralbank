package de.teutonstudio.zentralbank.netzwerk

import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.anwendung.GespeichertesSpiel
import de.teutonstudio.zentralbank.daten.RoomSpielPersistenz
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.protokoll.*
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Zwei getrennte Prozesse auf zwei Tablets. ADB startet nur die beiden Rollen. */
class ZweiTabletTest {
    private val args = InstrumentationRegistry.getArguments()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val id = 121203L
    private val port = 39417
    private val bluetooth = args.getString("transport") == "bluetooth"

    @Test fun hafenpartie() = runBlocking {
        assumeTrue(context.packageName.endsWith(".mk3test") && args.containsKey("rolle"))
        withTimeout(100_000) {
            if (args.getString("rolle") == "host") host() else gast()
        }
    }

    /** Echte HTTP-Verbindung mit drei getrennten Sitzungen, auch auf einem einzelnen Emulator. */
    @Test fun hafenUeberLokalenWlanHost() = runBlocking {
        assumeTrue(context.packageName.endsWith(".mk3test"))
        val ablage = RoomSpielPersistenz.oeffnen(context).spielAblage
        val spielId = System.currentTimeMillis()
        ablage.spielSpeichern(GespeichertesSpiel(spielId, Kuestenprobe.start(), seed = 12))
        try {
            WlanSpielHost(SpielNetzwerkDienst(ablage), spielId).use { server ->
                server.starten()
                val ziel = WlanEndpunkt("127.0.0.1", server.port, spielId)
                val client = WlanSpielClient(ziel)
                val bruno = client.beitreten("Bruno").sessionToken
                val clara = client.beitreten("Clara").sessionToken
                val anna = client.beitreten("Anna").sessionToken
                suspend fun buchen(token: String, aktion: SpielAktion, revision: Long, id: String) =
                    client.aktionAusfuehren(token, AktionAusfuehrenAnfrageDto(
                        aktion = aktion.zuDto(), expectedRevision = revision, commandId = id))
                for (leer in listOf("", "   ", "stift1:xxxx", "x".repeat(25))) {
                    assertTrue(runCatching { buchen(bruno, Kuestenprobe.angebot.copy(kuerzel = leer), 0, "leer") }.isFailure)
                    assertEquals(0L, client.beobachten(bruno).revision)
                }
                val offen = buchen(bruno, Kuestenprobe.angebot, 0, "angebot")
                assertEquals(listOf("Bruno"), offen.zustand.spieler.map { it.id })
                val reserviert = client.beobachten(bruno)
                for (leer in listOf("", "  ")) {
                    assertTrue(runCatching {
                        buchen(clara, Kuestenprobe.annahme.copy(kuerzel = leer), offen.revision, "ungueltig")
                    }.isFailure)
                    assertEquals(reserviert, client.beobachten(bruno))
                }
                val angenommen = buchen(clara, Kuestenprobe.annahme, offen.revision, "annahme")
                assertEquals(angenommen, buchen(clara, Kuestenprobe.annahme, offen.revision, "annahme"))
                val bau = buchen(bruno, Kuestenprobe.bau, angenommen.revision, "bau")
                val vorschau = client.beobachten(bruno)
                val verlauf = requireNotNull(vorschau.planVerlauf)
                val schritte = requireNotNull(vorschau.plan).eintraege.map { verlauf.nachSchritt.getValue(it.id) }
                assertEquals(listOf(Geld.mark(91), Geld.mark(71), Geld.mark(71)),
                    (listOf(verlauf.anfang) + schritte).map { it.geld })
                assertEquals(listOf(0, 2, 0), (listOf(verlauf.anfang) + schritte).map { it.rohstoffe[Rohstoff.STAHL] ?: 0 })
                assertEquals(1, schritte.last().rohstoffe[Rohstoff.BRETTER])
                assertEquals(2, schritte.last().rohstoffe[Rohstoff.ZIEGEL])
                fun privat(sicht: SpielBeobachtungAntwortDto) {
                    assertNull(sicht.plan)
                    assertNull(sicht.planVerlauf)
                    assertNull(sicht.rohstoffPlan)
                    assertTrue(sicht.beobachtung.handelsbelege.isEmpty())
                }
                privat(client.beobachten(anna))
                val auftraege = WlanAuftraege()
                val ende = WlanAuftrag(ziel, "Bruno", bau.revision, SpielAktion.ZugBeenden.zuDto())
                var ersteId = ""
                assertTrue(runCatching {
                    auftraege.senden(ende) { id ->
                        ersteId = id
                        assertFalse(auftraege.senden(ende) { fail("Doppelter Abschluss") })
                        buchen(bruno, SpielAktion.ZugBeenden, bau.revision, id)
                        throw java.io.IOException("Antwort verloren")
                    }
                }.exceptionOrNull() is java.io.IOException)
                val neu = client.beitreten("Bruno").sessionToken
                assertTrue(auftraege.senden(ende) { id ->
                    assertEquals(ersteId, id)
                    val quittung = buchen(neu, SpielAktion.ZugBeenden, bau.revision, id)
                    assertTrue(quittung.ereignisse.isEmpty())
                    assertEquals(listOf("Bruno"), quittung.zustand.spieler.map { it.id })
                })
                assertTrue(runCatching { buchen(neu, SpielAktion.ZugBeenden, bau.revision, "veraltet") }.isFailure)
                val nachher = client.beobachten(clara)
                assertEquals(Geld.mark(20), nachher.beobachtung.eigeneWirtschaft.geld)
                assertEquals("H-12-03", nachher.beobachtung.handelsbelege.single().nummer)
                assertEquals(1, nachher.beobachtung.karte!!.seewege.size)
                privat(client.beobachten(anna))
            }
        } finally {
            ablage.spielLoeschen(spielId)
        }
    }

    private suspend fun host() {
        val ablage = RoomSpielPersistenz.oeffnen(context).spielAblage
        ablage.spielSpeichern(GespeichertesSpiel(id, Kuestenprobe.start(), seed = 12))
        val dienst = SpielNetzwerkDienst(ablage)
        WlanSpielHost(dienst, id).use { server ->
            if (bluetooth) server.bluetoothStarten(BluetoothSpiel.adapter(context)) else server.starten(port)
            val token = dienst.beitreten(id, SpielBeitretenAnfrageDto(spielerName = "Bruno")).sessionToken
            suspend fun buchen(aktion: SpielAktion, revision: Long, kennung: String) =
                dienst.aktionAusfuehren(id, token, AktionAusfuehrenAnfrageDto(aktion = aktion.zuDto(),
                    expectedRevision = revision, commandId = kennung))
            buchen(Kuestenprobe.angebot, 0, "angebot")
            android.util.Log.i("FiatProbe", "Bereit")
            while (ablage.spielLaden(id)!!.einigungen.isEmpty()) delay(250)
            val vorher = dienst.beobachten(id, token)
            assertEquals(Geld.mark(71), vorher.beobachtung.eigeneWirtschaft.geld)
            val bau = buchen(Kuestenprobe.bau, vorher.revision, "bau")
            assertEquals(bau, buchen(Kuestenprobe.bau, vorher.revision, "bau"))
            assertTrue(runCatching { buchen(Kuestenprobe.bau, vorher.revision, "kollision") }.isFailure)
            buchen(SpielAktion.ZugBeenden, bau.revision, "ende")
            val gespeichert = RoomSpielPersistenz.oeffnen(context).spielAblage.spielLaden(id)!!
            val stand = gespeichert.aktuellerZustand()
            assertEquals(12L, gespeichert.seed)
            assertEquals(Geld.mark(71), stand.spieler.first().geldkonto)
            assertEquals(Geld.mark(20), stand.spieler[1].geldkonto)
            assertEquals(1, stand.karte!!.belegung.seewege.size)
            assertEquals(mapOf(Rohstoff.BRETTER to 1, Rohstoff.ZIEGEL to 2), stand.spieler.first().rohstoffe)
            assertEquals(HandelsAngebotStatus.ANGENOMMEN, stand.handelsAngebote.single().status)
            while (ablage.spielLaden(id)!!.arbeitsbereiche["Clara"] == null) delay(250)
            delay(1500)
        }
    }

    private suspend fun gast() {
        val ziel = if (bluetooth) {
            val name = requireNotNull(args.getString("partner"))
            BluetoothSpiel.geraete(context).singleOrNull { it.first.contains(name, ignoreCase = true) }?.second
                ?: error("Das gekoppelte Host-Tablet fehlt.")
        } else requireNotNull(args.getString("ip"))
        val client = WlanSpielClient(WlanEndpunkt(ziel, port, id))
        val token = client.beitreten("Clara").sessionToken
        val vorher = client.beobachten(token)
        assertEquals(1, vorher.beobachtung.angebote.size)
        val anfrage = AktionAusfuehrenAnfrageDto(aktion = Kuestenprobe.annahme.zuDto(),
            expectedRevision = vorher.revision, commandId = "annahme")
        val antwort = client.aktionAusfuehren(token, anfrage)
        assertEquals(antwort, client.aktionAusfuehren(token, anfrage))
        val neu = client.beitreten("Clara").sessionToken
        assertEquals(antwort, client.aktionAusfuehren(neu, anfrage))
        var sicht = client.beobachten(neu)
        while (sicht.beobachtung.karte!!.seewege.isEmpty()) {
            delay(300)
            sicht = client.beobachten(neu)
        }
        assertEquals("frachter-1", sicht.beobachtung.karte!!.seewege.single().id)
        assertEquals(Geld.mark(20), sicht.beobachtung.eigeneWirtschaft.geld)
        assertEquals(Geld.mark(71), sicht.beobachtung.spieler.first().geld)
        assertEquals(1, sicht.einigungen.size)
        val beleg = sicht.beobachtung.handelsbelege.single()
        assertEquals("H-12-03", beleg.nummer)
        assertEquals("B", beleg.leistung.kuerzel)
        assertEquals("C", beleg.gegenzeichnung)
        client.arbeitsbereichSpeichern(neu, anfrage = ArbeitsbereichSpeichernAnfrageDto())
    }
}
