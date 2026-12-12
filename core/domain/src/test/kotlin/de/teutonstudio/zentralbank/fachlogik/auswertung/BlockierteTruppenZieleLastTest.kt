package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class BlockierteTruppenZieleLastTest {
    private val anna = SpielerId("Anna")
    private val bert = SpielerId("Bert")

    private fun basis(anzahl: Int, fremderTyp: KriegsEinheitTyp = KriegsEinheitTyp.KRIEGSSCHIFF): SpielZustand {
        val grund = Spielkarte(id = "blockierte-ziele", name = "Blockierte Ziele", hexagon = KartenHexagon(radius = 3))
        val start = grund.wasserKanten().first()
        val land = listOf(GelaendeFeld(angrenzendeFelder(start).first(), GelaendeTyp.EBENE))
        val kueste = grund.copy(gelaendefelder = land)
        val ziele = kueste.hexagon.felder().flatMap { it.kanten() }.distinct().filter {
            sindBenachbarteKanten(start, it) && kueste.istBefahrbar(KriegsEinheitTyp.KRIEGSSCHIFF, it) &&
                kueste.istBefahrbar(fremderTyp, it)
        }
        assertTrue(ziele.isNotEmpty())
        val truppen = List(anzahl) { KriegsEinheitBelegung("s-$it", KriegsEinheitTyp.KRIEGSSCHIFF, anna, ort = KartenOrt.Kante(start)) } +
            ziele.mapIndexed { index, ziel -> KriegsEinheitBelegung("gegner-$index", fremderTyp, bert, ort = KartenOrt.Kante(ziel)) }
        return SpielZustand(spieler = listOf(Spieler(anna, "Anna", rohstoffe = mapOf(Rohstoff.SCHWEROEL to 1)), Spieler(bert, "Bert")),
            karte = kueste.copy(belegung = KartenBelegung(kriegseinheiten = truppen)), rundenzähler = 1,
            zugStatus = ZugStatus(1, anna, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
    }

    @Test fun blockierteZieleErzeugenAuchMitTreibstoffKeineBewegungskandidaten() {
        val zustand = basis(12)
        var gruppen = 0
        var einzelne = 0
        val dauer = measureNanoTime { AktionsAuswertung.erlaubteAktionen(zustand, anna) {
            if (it is SpielAktion.KriegsEinheitenBewegen) gruppen++
            if (it is SpielAktion.KriegsEinheitBewegen) einzelne++
            false
        } }
        println("BLOCKIERTE_KANDIDATEN truppen=12 schweröl=1 gruppen=$gruppen einzelne=$einzelne dauer_ms=${dauer / 1e6}")
        assertEquals(0, gruppen)
        assertEquals(0, einzelne)
    }

    @Test fun zwanzigtausendBlockierteSchiffeBehaltenDieUebrigenAktionenUndNeueSnapshots() {
        val zustand = basis(20000)
        val ohneEigene = zustand.copy(karte = zustand.karte!!.copy(belegung = zustand.karte!!.belegung.copy(
            kriegseinheiten = zustand.karte!!.belegung.kriegseinheiten.filter { it.besitzer != anna })))
        val erwartet = AktionsAuswertung.erlaubteAktionen(ohneEigene, anna).aktionen
        lateinit var bekommen: List<SpielAktion>
        val dauer = measureNanoTime { bekommen = AktionsAuswertung.erlaubteAktionen(zustand, anna).aktionen }
        assertEquals(erwartet, bekommen)
        assertTrue(AktionsAuswertung.erlaubteAktionenVomTyp(zustand, anna, SpielAktion.KriegsEinheitenBewegen::class).aktionen.isEmpty())
        assertEquals(20000 + ohneEigene.karte!!.belegung.kriegseinheiten.size, zustand.karte!!.belegung.kriegseinheiten.size)
        println("BLOCKIERTE_GROSS truppen=20000 schweröl=1 aktionen=${bekommen.size} dauer_ms=${dauer / 1e6}")
    }

    @Test fun kriegWaffenstillstandFremderTypUndHandelslinieErhaltenAlleEngineErgebnisse() {
        val engine = StandardSpielEngine()
        val grund = basis(5)
        val konflikt = Konflikt(anna, bert)
        val frieden = grund
        val krieg = grund.copy(konflikte = setOf(konflikt))
        val stillstand = grund.copy(konflikte = setOf(konflikt.copy(waffenstillstaende = setOf(SpielerPaar.aus(anna, bert)))))
        val andererTyp = basis(5, KriegsEinheitTyp.PANZER)
        val ring = KartenFeld(0, 0, DreieckHaelfte.UNTEN).kanten().toList()
        val mitHandelslinie = grund.copy(spieler = grund.spieler.map {
            if (it.id == anna) it.copy(rohstoffe = it.rohstoffe + (Rohstoff.DIESEL to 1)) else it
        }, karte = grund.karte!!.copy(
            gelaendefelder = grund.karte!!.hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) },
            belegung = KartenBelegung(
            kriegseinheiten = grund.karte!!.belegung.kriegseinheiten.filter { it.besitzer == anna }.map {
                it.copy(typ = KriegsEinheitTyp.PANZER, ort = KartenOrt.Kante(ring.first()))
            },
            kanten = ring.map { KantenBelegung(it) },
            ecken = listOf(EckBelegung(ring.first().anfang, EckGebaeudeTyp.BAHNHOF, bert)))))
        assertTrue(ring.all { KartenAuswertung.gewalthaber(mitHandelslinie.karte!!, it) == bert })
        val entfernt = grund.copy(karte = grund.karte!!.copy(belegung = grund.karte!!.belegung.copy(
            kriegseinheiten = grund.karte!!.belegung.kriegseinheiten.filter { it.besitzer == anna })))
        for ((zustand, hatBewegungen) in listOf(frieden to false, krieg to true, stillstand to false,
            andererTyp to true, mitHandelslinie to false, mitHandelslinie.copy(konflikte = setOf(konflikt)) to true,
            entfernt to true, frieden to false, krieg to true)) {
            val ids = zustand.karte!!.belegung.kriegseinheiten.filter { it.besitzer == anna }.map { it.id }.sorted()
            val start = zustand.karte!!.belegung.kriegseinheiten.first { it.besitzer == anna }.position
            val ziele = zustand.karte!!.hexagon.felder().flatMap { it.kanten() }.distinct().filter { sindBenachbarteKanten(start, it) }
            val legal = buildList {
                for (maske in 1 until (1 shl ids.size)) {
                    val teil = ids.filterIndexed { index, _ -> maske and (1 shl index) != 0 }
                    ziele.forEach { ziel ->
                        val aktion = if (teil.size == 1) SpielAktion.KriegsEinheitBewegen(anna, teil.single(), ziel)
                            else SpielAktion.KriegsEinheitenBewegen(anna, teil, ziel)
                        if (engine.pruefe(zustand, aktion).isSuccess) add(aktion)
                    }
                }
            }.sortedBy(AktionsAuswertung::aktionsSchluessel)
            val gruppen = legal.filterIsInstance<SpielAktion.KriegsEinheitenBewegen>().groupBy { it.naechsteKante }
                .values.map { it.maxBy { aktion -> aktion.ids.size } }
            val erwartet = (legal.filterIsInstance<SpielAktion.KriegsEinheitBewegen>() + gruppen)
                .sortedBy(AktionsAuswertung::aktionsSchluessel)
            val bekommen = AktionsAuswertung.erlaubteAktionen(zustand, anna).aktionen.filter {
                it is SpielAktion.KriegsEinheitBewegen || it is SpielAktion.KriegsEinheitenBewegen
            }
            assertEquals(erwartet, bekommen)
            assertEquals(hatBewegungen, bekommen.isNotEmpty())
        }
    }

    @Test fun verteilteTruppenPruefenZieleOhneWiederholteVollstaendigeTruppensuche() {
        val hex = KartenHexagon(radius = 32)
        val land = hex.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        val kanten = land.flatMap { it.position.kanten() }.distinct()
        val roh = kanten.take(3000).mapIndexed { index, kante ->
            KriegsEinheitBelegung("p-$index", KriegsEinheitTyp.PANZER, if (index % 2 == 0) anna else bert, ort = KartenOrt.Kante(kante))
        }
        val quelle = object : AbstractList<KriegsEinheitBelegung>() {
            var gelesen = 0L
            override val size get() = roh.size
            override fun get(index: Int) = roh[index].also { gelesen++ }
        }
        val karte = Spielkarte(id = "ziel-pruefung-verteilung", name = "Verteilung", hexagon = hex,
            gelaendefelder = land, belegung = KartenBelegung(kriegseinheiten = quelle))
        val zustand = basis(0).copy(karte = karte, spieler = listOf(
            Spieler(anna, "Anna", rohstoffe = mapOf(Rohstoff.DIESEL to 50)), Spieler(bert, "Bert")))
        val alleKanten = kanten.toSet()
        val feindlich = roh.filter { it.besitzer == bert }.map { it.position }.toSet()
        val erwartet = roh.filter { it.besitzer == anna }.sumOf { einheit ->
            listOf(einheit.position.anfang, einheit.position.ende).flatMap { ecke ->
                benachbarteEcken(ecke).map { KartenKante.zwischen(ecke, it) }
            }.distinct().count { it != einheit.position && it in alleKanten && it !in feindlich }
        }
        assertTrue(erwartet > 1000)
        repeat(2) { durchlauf ->
            quelle.gelesen = 0
            var bekommen = 0
            val dauer = measureNanoTime { AktionsAuswertung.erlaubteAktionen(zustand, anna) {
                if (it is SpielAktion.KriegsEinheitBewegen) bekommen++
                false
            } }
            assertEquals(erwartet, bekommen)
            assertTrue("Quellzugriffe bleiben linear: ${quelle.gelesen}", quelle.gelesen <= roh.size * 3L)
            println("BLOCKIERTE_VERTEILT truppen=3000 durchlauf=$durchlauf einzelziele=$bekommen quelllesungen=${quelle.gelesen} dauer_ms=${dauer / 1e6}")
        }
    }

    @Test fun abbruchBeiDerZielpruefungWirdNichtAlsBlockadeVerschluckt() {
        val ursprung = basis(1)
        val roh = ursprung.karte!!.belegung.kriegseinheiten
        var abbruchAktiv = false
        var gelesen = 0
        val quelle = object : AbstractList<KriegsEinheitBelegung>() {
            override val size get() = roh.size
            override fun get(index: Int): KriegsEinheitBelegung {
                if (abbruchAktiv && ++gelesen > roh.size) throw java.util.concurrent.CancellationException("Zielprüfung abgebrochen")
                return roh[index]
            }
        }
        val zustand = ursprung.copy(karte = ursprung.karte!!.copy(belegung = KartenBelegung(kriegseinheiten = quelle)))
        abbruchAktiv = true
        val fehler = assertThrows(java.util.concurrent.CancellationException::class.java) {
            AktionsAuswertung.erlaubteAktionenVomTyp(zustand, anna, SpielAktion.KriegsEinheitBewegen::class)
        }
        assertEquals("Zielprüfung abgebrochen", fehler.message)
        assertEquals(roh.size + 1, gelesen)
    }
}
