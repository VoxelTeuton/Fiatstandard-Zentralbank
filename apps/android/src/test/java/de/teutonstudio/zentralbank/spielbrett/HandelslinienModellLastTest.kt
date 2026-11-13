package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class HandelslinienModellLastTest {
    @Test fun vieleHandelslinienWerdenMitGemeinsamemKontrollnetzZugeordnet() {
        val hexagon = KartenHexagon(radius = 32)
        val land = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        val landPositionen = land.map { it.position }.toSet()
        val schienen = land.flatMap { it.position.kanten() }.distinct()
            .filter { angrenzendeFelder(it).all { feld -> feld in landPositionen } }
            .take(1500).map(::KantenBelegung)
        val spieler = listOf(SpielerId("Anna"), SpielerId("Bernd"))
        val bauwerke = schienen.flatMap { listOf(it.position.anfang, it.position.ende) }.distinct().take(80)
            .mapIndexed { i, ecke -> EckBelegung(ecke, EckGebaeudeTyp.BAHNHOF, spieler[i % 2]) }
        var gelesen = 0
        val gezaehlt = object : AbstractList<KantenBelegung>() {
            override val size get() = schienen.size
            override fun get(index: Int): KantenBelegung { gelesen++; return schienen[index] }
        }
        val karte = Spielkarte(id = "schienen-last", name = "Schienen", hexagon = hexagon,
            gelaendefelder = land, belegung = KartenBelegung(ecken = bauwerke, kanten = gezaehlt))
        // Einzelabfragen sind die bestehende fachliche Referenz für Farbe und Infos.
        val erwartet = schienen.map { schiene ->
            val verbunden = KartenAuswertung.verbundeneSpieler(karte, schiene.position)
            val kontrolle = KartenAuswertung.gewalthaber(karte, schiene.position)
                ?: schiene.erbautVon ?: spieler.firstOrNull { it in verbunden }
                ?: verbunden.minByOrNull(SpielerId::wert)
            verbunden.map(SpielerId::wert).toSet() to (kontrolle?.wert ?: "neutral")
        }
        gelesen = 0
        lateinit var modell: Spielbrett3DModell
        val dauer = measureNanoTime { modell = karte.zu3DModell(spielerReihenfolge = spieler) }
        println("HANDELSLINIEN_MODELL schienen=${schienen.size} listenzugriffe=$gelesen dauer_ms=${dauer / 1e6}")
        assertEquals(schienen.map { it.position }, modell.kantenObjekte.map { it.position })
        modell.kantenObjekte.forEachIndexed { index, objekt ->
            assertEquals(erwartet[index].first, objekt.typ.spieler)
            assertEquals(erwartet[index].second, objekt.typ.infos.first { it.bezeichnung == "Spieler" }.wert)
        }
        assertTrue("Schienenliste wurde $gelesen Mal gelesen", gelesen <= 3 * schienen.size)
    }
}
