package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.lang.management.ManagementFactory
import java.security.MessageDigest

class BotStartPlanerLastTest {
    @Test fun vollstaendigeBaufolgenBleibenMitKohleVorausschauDeterministisch() {
        val json = Json { classDiscriminator = "art"; ignoreUnknownKeys = true }
        val basis = json.decodeFromString<SpielZustand>(
            requireNotNull(javaClass.getResource("/bot/begrenzte-vorkommen.json")).readText())
        val sechs = basis.copy(rundeNullRestbestand = basis.rundeNullRestbestand!!.mapValues { (_, rest) ->
            rest + mapOf(BauteilTyp.BOHRTURM to 1, BauteilTyp.KOHLEMINE to 1, BauteilTyp.EISENMINE to 1)
        })
        val hex = KartenHexagon(radius = 7)
        val gleichstand = basis.copy(
            rundeNullRestbestand = basis.spieler.associate { it.id to mapOf(
                BauteilTyp.HAUPTBAHNHOF to 1, BauteilTyp.BAHNHOF to 1,
                BauteilTyp.EISENBAHNLINIE to 6, BauteilTyp.VIEHHOF to 3) },
            karte = Spielkarte(formatVersion = 3, id = "gleiche-standorte", name = "Gleiche Standorte", hexagon = hex,
                gelaendefelder = hex.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }))
        // Referenzen nach der absichtlichen Kohle-Vorausschau: Der Drei-Anlagen-
        // Fall ändert seine Standortentscheidung; sechs Anlagen und Gleichstand
        // behalten ihre bisherigen vollständigen, geordneten Baufolgen.
        val erwartet = mapOf(
            "drei" to "32da7546d10f0e6f2164d7a4bc997bc69435b7888ba3e0183648af9909ab8b99",
            "sechs" to "48151ec12d62d41cd8e103f76d52921d163d79bc153c9f51ebfcf23c2948cc1b",
            "gleichstand" to "aa6f753ea858a487db51c1ece426bdc02b7d6fc3d4ab2a495678db2f7449cd11")
        val mx = ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean
        fun bytes(): Long? = mx?.takeIf { it.isThreadAllocatedMemorySupported && it.isThreadAllocatedMemoryEnabled }
            ?.getThreadAllocatedBytes(Thread.currentThread().id)?.takeIf { it >= 0 }
        repeat(3) { lauf ->
            for ((name, stand) in listOf("drei" to basis, "sechs" to sechs, "gleichstand" to gleichstand)) {
                val unveraendert = json.encodeToString(stand)
                val id = requireNotNull(stand.aktiverSpieler)
                val aktionen = BotAktionsAuswahl.erlaubteAktionen(stand, id)
                val vorherBytes = bytes()
                val start = System.nanoTime()
                val entscheidung = requireNotNull(BotStartPlaner().planen(stand, stand.spieler.single { it.id == id }, aktionen))
                val dauer = (System.nanoTime() - start) / 1e6
                val allokiert = vorherBytes?.let { vorher -> bytes()?.minus(vorher) }
                val folge = listOf(entscheidung.aktion) + entscheidung.folgePlan
                val hash = MessageDigest.getInstance("SHA-256").digest(json.encodeToString(folge).toByteArray())
                    .joinToString("") { "%02x".format(it) }
                println("BOT_STARTPLAN lauf=$lauf name=$name schritte=${folge.size} ms=$dauer bytes=$allokiert sha256=$hash")
                assertEquals("$name Lauf $lauf", erwartet.getValue(name), hash)
                var referenz = stand
                for (aktion in folge) referenz = StandardSpielEngine(false).anwenden(referenz, aktion).getOrThrow().zustand
                assertEquals(stand.spieler[1].id, referenz.aktiverSpieler)
                assertTrue(referenz.rundeNullRestbestand?.get(id).orEmpty().values.all { it == 0 })
                assertEquals(unveraendert, json.encodeToString(stand))
            }
        }
    }
}
