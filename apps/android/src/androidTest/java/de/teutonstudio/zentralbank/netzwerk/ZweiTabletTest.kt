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
            assertEquals(mapOf(Rohstoff.HOLZ to 1, Rohstoff.ZIEGEL to 2), stand.spieler.first().rohstoffe)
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
