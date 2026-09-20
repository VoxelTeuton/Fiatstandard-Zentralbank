package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import java.io.File
import java.security.MessageDigest
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class RegelwerkVerzeichnisTest {
    private val raw = File("src/main/res/raw")
    private val index = Json.decodeFromString<RegelwerkVerzeichnis>(File(raw, "handbuch_abschnitte.json").readText())

    @Test fun navigationGehoertZurAusgeliefertenPdfFassung() {
        val bytes = File(raw, "handbuch.pdf").readBytes()
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        assertEquals(hash, index.pruefsumme)
        assertTrue(bytes.decodeToString().startsWith("%PDF-"))
    }

    @Test fun jedeAufrufstelleHatEinEindeutigesGueltigesZiel() {
        assertEquals(index.abschnitte.size, index.abschnitte.map { it.kennung }.toSet().size)
        RegelwerkAbschnitt.entries.forEach { abschnitt ->
            val ziel = index.abschnitte.single { it.kennung == abschnitt.kennung }
            assertTrue(ziel.seite in index.seiten.indices)
            assertTrue(ziel.hoehe in 0f..1f)
        }
        assertEquals(49, index.abschnitte.count { it.kennung.startsWith("art:") })
    }

    @Test fun allePdfVerweiseLiegenAufDerSeiteUndFuehrenInsDokument() {
        assertTrue(index.seiten.sumOf { it.verweise.size } > 100)
        index.seiten.forEach { seite ->
            assertTrue(seite.verhaeltnis > 1f)
            seite.verweise.forEach { verweis ->
                assertTrue(verweis.ziel.seite in index.seiten.indices)
                assertTrue(verweis.ziel.hoehe in 0f..1f)
                assertTrue(verweis.links >= 0f && verweis.links + verweis.breite <= 1f)
                assertTrue(verweis.oben >= 0f && verweis.oben + verweis.hoehe <= 1f)
            }
        }
    }
}
