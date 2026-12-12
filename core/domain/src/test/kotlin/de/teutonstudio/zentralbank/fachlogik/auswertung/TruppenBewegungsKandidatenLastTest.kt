package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class TruppenBewegungsKandidatenLastTest {
    private val anna = SpielerId("Anna")
    private val bernd = SpielerId("Bernd")
    private val kantenOrdnung = compareBy<KartenKante>({ it.anfang.y }, { it.anfang.x }, { it.ende.y }, { it.ende.x })

    @Test fun vieleVerteilteTruppenBehaltenAlleBewegungskandidaten() {
        val hexagon = KartenHexagon(radius = 32)
        val land = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        val kanten = land.flatMap { it.position.kanten() }.distinct().sortedWith(kantenOrdnung)
        val einheiten = kanten.filterIndexed { i, _ -> i % 31 == 0 }.take(256).mapIndexed { i, k ->
            KriegsEinheitBelegung("panzer-$i", KriegsEinheitTyp.PANZER, anna, ort = KartenOrt.Kante(k))
        }
        assertEquals(256, einheiten.size)
        val zustand = zustand(Spielkarte(id = "bewegung-last", name = "Bewegung", hexagon = hexagon,
            gelaendefelder = land, belegung = KartenBelegung(kriegseinheiten = einheiten)), rohstoffe = 50)
        val erwartet = referenz(zustand)
        val bekommen = mutableListOf<SpielAktion>()
        val dauer = measureNanoTime {
            AktionsAuswertung.erlaubteAktionen(zustand, anna) { aktion ->
                if (istBewegung(aktion)) bekommen += aktion
                false // Hier nur den Kandidatenaufbau messen, keine Einzelsimulationen.
            }
        }
        assertEquals(erwartet.sortedBy(AktionsAuswertung::aktionsSchluessel), bekommen.sortedBy(AktionsAuswertung::aktionsSchluessel))
        assertTrue(bekommen.size > 1000)
        println("TRUPPEN_KANDIDATEN land=${land.size} truppen=${einheiten.size} bewegungen=${bekommen.size} aufbau_ms=${dauer / 1e6}")
    }

    @Test fun gruppenKuestenLueckenUndNeueSnapshotsEntsprechenUngefilterterEngineReferenz() {
        val hexagon = KartenHexagon(radius = 2)
        val alle = hexagon.felder()
        var hatGruppenBewegung = false
        var hatEinzelBewegung = false
        for (luecken in listOf(false, true)) {
            val land = alle.filterIndexed { i, _ -> i % 5 != 0 && (!luecken || i % 3 != 0) }.map { GelaendeFeld(it, GelaendeTyp.EBENE) }
            val grund = Spielkarte(id = "bewegung-matrix", name = "Bewegung", hexagon = hexagon, gelaendefelder = land)
            val panzerOrt = land.first().position.kanten().first()
            val schiffOrt = alle.flatMap { it.kanten() }.first { grund.istBefahrbar(KriegsEinheitTyp.KRIEGSSCHIFF, it) }
            for (anzahl in listOf(1, 3)) for (rohstoffe in listOf(0, 50)) for (krieg in listOf(false, true)) {
                val einheiten = List(anzahl) { i -> KriegsEinheitBelegung("p$i", KriegsEinheitTyp.PANZER, anna, ort = KartenOrt.Kante(panzerOrt)) } +
                    List(2) { i -> KriegsEinheitBelegung("s$i", KriegsEinheitTyp.KRIEGSSCHIFF, anna, ort = KartenOrt.Kante(schiffOrt)) } +
                    KriegsEinheitBelegung("fremd", KriegsEinheitTyp.PANZER, bernd, ort = KartenOrt.Kante(panzerOrt))
                val karte = grund.copy(belegung = KartenBelegung(kriegseinheiten = einheiten))
                val zustand = zustand(karte, rohstoffe).copy(konflikte = if (krieg) setOf(Konflikt(anna, bernd)) else emptySet())
                val engine = StandardSpielEngine()
                val legal = referenz(zustand).filter { engine.pruefe(zustand, it).isSuccess }
                    .sortedBy(AktionsAuswertung::aktionsSchluessel)
                val gruppen = legal.filterIsInstance<SpielAktion.KriegsEinheitenBewegen>()
                    .groupBy {
                        val einheit = karte.belegung.kriegseinheitenNachId.getValue(it.ids.first())
                        Triple(einheit.typ, einheit.position, it.naechsteKante)
                    }.values.map { it.maxBy { aktion -> aktion.ids.size } }
                val erwartet = (legal.filterIsInstance<SpielAktion.KriegsEinheitBewegen>() + gruppen)
                    .sortedBy(AktionsAuswertung::aktionsSchluessel)
                val bekommen = AktionsAuswertung.erlaubteAktionen(zustand, anna).aktionen.filter(::istBewegung)
                assertEquals("Lücken=$luecken Anzahl=$anzahl Rohstoffe=$rohstoffe Krieg=$krieg", erwartet, bekommen)
                hatGruppenBewegung = hatGruppenBewegung || bekommen.any { it is SpielAktion.KriegsEinheitenBewegen }
                hatEinzelBewegung = hatEinzelBewegung || bekommen.any { it is SpielAktion.KriegsEinheitBewegen }
            }
        }
        assertTrue(hatGruppenBewegung)
        assertTrue(hatEinzelBewegung)
    }

    @Test fun zwanzigtausendFreiBeweglicheSchiffeLiefernZieleFuerDieKonkreteAuswahl() {
        val wasser = Spielkarte(id = "freie-flotte", name = "Freie Flotte", hexagon = KartenHexagon(radius = 3))
        val start = KartenKante.zwischen(KartenEcke(0, 0), KartenEcke(2, 0))
        val schiffe = List(20_000) { KriegsEinheitBelegung("s-$it", KriegsEinheitTyp.KRIEGSSCHIFF, anna,
            ort = KartenOrt.Kante(start)) }
        val karte = wasser.copy(belegung = KartenBelegung(kriegseinheiten = schiffe))
        val zustand = zustand(karte, rohstoffe = 1)
        val alleIds = schiffe.map { it.id }.sorted()
        val ziele = wasser.wasserKanten().filter { sindBenachbarteKanten(start, it) }.toSet()
        assertEquals(10, ziele.size)

        val engine = StandardSpielEngine()
        val angebot: List<SpielAktion>
        val angebotDauer = measureNanoTime { angebot = engine.erlaubteAktionen(zustand, anna) }
        val gruppen = angebot.filterIsInstance<SpielAktion.KriegsEinheitenBewegen>()
        assertEquals(ziele.size, gruppen.size)
        assertEquals(ziele, gruppen.map { it.naechsteKante }.toSet())
        assertTrue(gruppen.all { it.ids == alleIds })
        assertEquals(schiffe.size * ziele.size, angebot.count { it is SpielAktion.KriegsEinheitBewegen })
        assertEquals(gruppen, engine.erlaubteAktionenVomTyp(zustand, anna, SpielAktion.KriegsEinheitenBewegen::class))

        for (auswahl in listOf(alleIds, schiffe.filterIndexed { index, _ -> index % 2 == 1 }.map { it.id }.sorted())) {
            val bewegungen: List<SpielAktion>
            val zielDauer = measureNanoTime { bewegungen = AktionsMenueAuswertung.legaleBewegungen(zustand, anna, auswahl.toSet()) }
            val erwartet = ziele.map { SpielAktion.KriegsEinheitenBewegen(anna, auswahl, it) }.toSet()
            assertEquals(ziele.size, bewegungen.size)
            assertEquals(erwartet, bewegungen.toSet())
            val bewegung = bewegungen.first() as SpielAktion.KriegsEinheitenBewegen
            val gefahren = engine.anwenden(zustand, bewegung).getOrThrow().zustand
            val gewaehlt = auswahl.toSet()
            assertTrue(gefahren.karte!!.belegung.kriegseinheiten.all {
                it.position == if (it.id in gewaehlt) bewegung.naechsteKante else start
            })
            assertEquals(0, gefahren.spieler.first().rohstoffe.getOrDefault(Rohstoff.SCHWEROEL, 0))
            println("FLOTTEN_LAST schiffe=${schiffe.size} auswahl=${auswahl.size} ziele=${bewegungen.size} " +
                "gruppen_im_aktionsraum=${gruppen.size} aktionsraum_ms=${angebotDauer / 1e6} ziele_ms=${zielDauer / 1e6}")
        }
    }

    @Test fun alleStandorteEinschliesslichOffenerSeeEntsprechenEngineReferenz() {
        val hexagon = KartenHexagon(radius = 3)
        val felder = hexagon.felder()
        val kanten = felder.flatMap { it.kanten() }.distinct()
        for (muster in 0..2) {
            val land = felder.filterIndexed { i, _ -> muster == 0 || muster == 1 && i % 3 != 0 }
                .map { GelaendeFeld(it, GelaendeTyp.EBENE) }
            val grund = Spielkarte(id = "standorte", name = "Standorte", hexagon = hexagon, gelaendefelder = land)
            for (typ in KriegsEinheitTyp.entries) for (ort in kanten.filter { grund.istBefahrbar(typ, it) }) {
                val karte = grund.copy(belegung = KartenBelegung(kriegseinheiten = listOf(
                    KriegsEinheitBelegung("einheit", typ, anna, ort = KartenOrt.Kante(ort)))))
                val zustand = zustand(karte, rohstoffe = 50)
                val bekommen = mutableListOf<SpielAktion>()
                AktionsAuswertung.erlaubteAktionen(zustand, anna) {
                    if (istBewegung(it)) bekommen += it
                    false
                }
                val erwartet = referenz(zustand).filter { StandardSpielEngine().pruefe(zustand, it).isSuccess }
                assertEquals("Muster=$muster Typ=$typ Ort=$ort", erwartet, bekommen)
            }
        }
    }

    @Test fun aktionsauswahlBietetOffeneSeeFuerEinzelneSchiffeUndVerbaendeAn() {
        val hexagon = KartenHexagon(radius = 2)
        val wasser = Spielkarte(id = "offene-see", name = "Offene See", hexagon = hexagon)
        val start = wasser.wasserKanten().first()
        val schiffe = List(2) { KriegsEinheitBelegung("s-$it", KriegsEinheitTyp.KRIEGSSCHIFF, anna,
            ort = KartenOrt.Kante(start)) }
        val karte = wasser.copy(belegung = KartenBelegung(kriegseinheiten = schiffe))
        val zustand = zustand(karte, rohstoffe = 1)
        val angeboten = AktionsAuswertung.erlaubteAktionen(zustand, anna).aktionen
        val ziele = wasser.wasserKanten().filter { sindBenachbarteKanten(start, it) }
        val ids = schiffe.map { it.id }
        assertTrue(ziele.isNotEmpty())
        for (ziel in ziele) {
            val einzeln = SpielAktion.KriegsEinheitBewegen(anna, ids.first(), ziel)
            val gemeinsam = SpielAktion.KriegsEinheitenBewegen(anna, ids, ziel)
            assertTrue(einzeln in angeboten)
            assertTrue(gemeinsam in angeboten)
            assertTrue(einzeln in AktionsMenueAuswertung.legaleBewegungen(zustand, anna, setOf(ids.first())))
            assertTrue(gemeinsam in AktionsMenueAuswertung.legaleBewegungen(zustand, anna, ids.toSet()))
        }
    }

    @Test fun blockierterSchiffsstapelErzeugtKeineTeilgruppen() {
        val hexagon = KartenHexagon(radius = 2)
        val kanten = hexagon.felder().flatMap { it.kanten() }.distinct()
        val start = kanten.first()
        val schiffe = List(256) { KriegsEinheitBelegung("s-$it", KriegsEinheitTyp.KRIEGSSCHIFF, anna,
            ort = KartenOrt.Kante(start)) }
        val sperren = kanten.filter { sindBenachbarteKanten(start, it) }.mapIndexed { index, kante ->
            KriegsEinheitBelegung("sperre-$index", KriegsEinheitTyp.KRIEGSSCHIFF, bernd, ort = KartenOrt.Kante(kante))
        }
        val wasser = Spielkarte(id = "wasser-stapel", name = "Wasser", hexagon = hexagon,
            belegung = KartenBelegung(kriegseinheiten = schiffe + sperren))
        var bewegungen = 0
        AktionsAuswertung.erlaubteAktionen(zustand(wasser, rohstoffe = 1), anna) {
            if (istBewegung(it)) bewegungen++
            false
        }
        assertEquals(0, bewegungen)
    }

    private fun zustand(karte: Spielkarte, rohstoffe: Int = 0) = SpielZustand(
        spieler = listOf(Spieler(anna, "Anna", rohstoffe = mapOf(Rohstoff.DIESEL to rohstoffe, Rohstoff.SCHWEROEL to rohstoffe)), Spieler(bernd, "Bernd")),
        karte = karte, rundenzähler = 1,
        zugStatus = ZugStatus(1, anna, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))

    /** Globale Kantensuche und sämtliche Teilmengen als Referenz für den lokalen Aufbau. */
    private fun referenz(zustand: SpielZustand): List<SpielAktion> = buildList {
        val karte = requireNotNull(zustand.karte)
        val kanten = karte.hexagon.felder().flatMap { it.kanten() }.distinct().sortedWith(kantenOrdnung)
        val eigene = karte.belegung.kriegseinheiten.filter { it.besitzer == anna }.sortedBy { it.id }
        eigene.forEach { einheit -> kanten.filter { sindBenachbarteKanten(einheit.position, it) }.forEach {
            add(SpielAktion.KriegsEinheitBewegen(anna, einheit.id, it))
        } }
        eigene.groupBy { it.typ to it.position }.values.forEach { gruppe ->
            if (gruppe.size < 2) return@forEach
            val ids = gruppe.map { it.id }.sorted()
            for (maske in 1 until (1 shl ids.size)) {
                val teil = ids.filterIndexed { i, _ -> maske and (1 shl i) != 0 }
                if (teil.size >= 2) kanten.filter { sindBenachbarteKanten(gruppe.first().position, it) }.forEach {
                    add(SpielAktion.KriegsEinheitenBewegen(anna, teil, it))
                }
            }
        }
    }

    private fun istBewegung(aktion: SpielAktion) = aktion is SpielAktion.KriegsEinheitBewegen || aktion is SpielAktion.KriegsEinheitenBewegen
}
