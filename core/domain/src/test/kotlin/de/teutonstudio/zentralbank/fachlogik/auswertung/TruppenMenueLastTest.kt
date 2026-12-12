package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class TruppenMenueLastTest {
    private val anna = SpielerId("anna")
    private val bert = SpielerId("bert")

    @Test fun tausendStapelUnterZwanzigtausendEinheitenBleibenVollstaendigAuswaehlbar() {
        val hexagon = KartenHexagon(radius = 32)
        val felder = hexagon.felder()
        val kanten = felder.flatMap { it.kanten() }.distinct()
        val roh = List(20000) { i -> KriegsEinheitBelegung("e-$i", KriegsEinheitTyp.KRIEGSSCHIFF,
            if (i % 20 < 10) anna else bert, ort = KartenOrt.Kante(kanten[i / 20])) }
        var lesezugriffe = 0L
        val einheiten = object : AbstractList<KriegsEinheitBelegung>() {
            override val size get() = roh.size
            override fun get(index: Int): KriegsEinheitBelegung { lesezugriffe++; return roh[index] }
        }
        val karte = Spielkarte(id = "menue-last", name = "Menü", hexagon = hexagon,
            belegung = KartenBelegung(kriegseinheiten = einheiten))
        val zustand = zustand(karte)
        val eintraege = AktionsMenueAuswertung.eintraege(zustand, AktionsMenueBereich.TRUPPEN)
        assertEquals(1000, eintraege.size)
        assertEquals(10000, eintraege.sumOf { it.einheitenIds.size })
        assertEquals(roh.filter { it.besitzer == anna }.map { it.id }.toSet(), eintraege.flatMap { it.einheitenIds }.toSet())
        lesezugriffe = 0
        val dauer = measureNanoTime {
            eintraege.forEach { eintrag ->
                val ids = eintrag.einheitenIds.toSet()
                val start = roh.first { it.id == eintrag.einheitenIds.first() }.position
                val erwartet = kanten.filter { it != start && (it.anfang == start.anfang || it.anfang == start.ende ||
                    it.ende == start.anfang || it.ende == start.ende) }
                    .sortedWith(compareBy({ it.anfang.y }, { it.anfang.x }, { it.ende.y }, { it.ende.x }))
                assertEquals(erwartet, AktionsMenueAuswertung.bewegungsZiele(zustand, ids))
                // Auch eine echte Teilgruppe erhält dieselben lokalen Ziele.
                assertEquals(erwartet, AktionsMenueAuswertung.bewegungsZiele(zustand, ids.take(3).toSet()))
            }
        }
        println("TRUPPEN_MENUE einheiten=20000 stapel=1000 zielabrufe=2000 einheiten_lesezugriffe=$lesezugriffe dauer_ms=${dauer / 1e6}")
        assertEquals("Der Index soll die Einheiten genau einmal lesen", 20000L, lesezugriffe)
    }

    @Test fun ungueltigeAuswahlenUndBelegungswechselBehaltenIhreZiele() {
        val hexagon = KartenHexagon(radius = 2)
        val felder = hexagon.felder()
        val land = felder.filterIndexed { i, _ -> i % 3 != 0 }.map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        val start = land.first().position.kanten().first()
        val anders = land.last().position.kanten().first()
        val a = KriegsEinheitBelegung("a", KriegsEinheitTyp.PANZER, anna, ort = KartenOrt.Kante(start))
        val roh = listOf(a, a.copy(id = "b"), a.copy(id = "fremd", besitzer = bert), a.copy(id = "anders", ort = KartenOrt.Kante(anders)))
        val grund = Spielkarte(id = "menue-matrix", name = "Menü", hexagon = hexagon, gelaendefelder = land,
            belegung = KartenBelegung(kriegseinheiten = roh))
        for (daten in listOf(roh, roh.drop(1), roh.map { it.copy(besitzer = bert) }, roh.map { it.copy(ort = KartenOrt.Kante(anders)) }, emptyList())) {
            val karte = grund.copy(belegung = grund.belegung.copy(kriegseinheiten = daten))
            for (ids in listOf(emptySet(), setOf("a"), setOf("a", "b"), setOf("a", "fremd"), setOf("a", "anders"), setOf("a", "fehlt"))) {
                val ausgewaehlt = daten.filter { it.id in ids }
                val startReferenz = ausgewaehlt.map { it.position }.distinct().singleOrNull()
                val erwartet = if (ausgewaehlt.size != ids.size || ausgewaehlt.any { it.besitzer != anna } || startReferenz == null) emptyList()
                else felder.flatMap { it.kanten() }.distinct().filter { sindBenachbarteKanten(startReferenz, it) && karte.istBefahrbar(KriegsEinheitTyp.PANZER, it) }
                    .sortedWith(compareBy({ it.anfang.y }, { it.anfang.x }, { it.ende.y }, { it.ende.x }))
                assertEquals("IDs=$ids Daten=$daten", erwartet, AktionsMenueAuswertung.bewegungsZiele(zustand(karte), ids))
            }
        }
        assertTrue(AktionsMenueAuswertung.bewegungsZiele(zustand(grund).copy(zugStatus = ZugStatus(1, anna, ZugPhase.Prozug)), setOf("a")).isEmpty())
    }

    private fun zustand(karte: Spielkarte) = SpielZustand(spieler = listOf(Spieler(anna, "Anna"), Spieler(bert, "Bert")),
        karte = karte, rundenzähler = 1, zugStatus = ZugStatus(1, anna, ZugPhase.Epizug))
}
