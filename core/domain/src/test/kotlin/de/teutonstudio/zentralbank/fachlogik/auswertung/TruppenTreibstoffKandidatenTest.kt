package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class TruppenTreibstoffKandidatenTest {
    private val anna = SpielerId("Anna")
    private val bert = SpielerId("Bert")

    private fun zustand(anzahl: Int, treibstoff: Int = 0): SpielZustand {
        val grund = Spielkarte(id = "treibstoff", name = "Treibstoff", hexagon = KartenHexagon(radius = 3))
        val start = grund.wasserKanten().first()
        val karte = grund.copy(gelaendefelder = listOf(GelaendeFeld(angrenzendeFelder(start).first(), GelaendeTyp.EBENE)),
            belegung = KartenBelegung(kriegseinheiten = List(anzahl) {
                KriegsEinheitBelegung("s-$it", KriegsEinheitTyp.KRIEGSSCHIFF, anna, ort = KartenOrt.Kante(start))
            }))
        return SpielZustand(spieler = listOf(Spieler(anna, "Anna", rohstoffe = mapOf(Rohstoff.SCHWEROEL to treibstoff)), Spieler(bert, "Bert")),
            karte = karte, rundenzähler = 1,
            zugStatus = ZugStatus(1, anna, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
    }

    @Test fun ohneTreibstoffEntstehenKeineUnbrauchbarenBewegungskandidaten() {
        val basis = zustand(12)
        var gruppen = 0
        var einzelne = 0
        val dauer = measureNanoTime { AktionsAuswertung.erlaubteAktionen(basis, anna) {
            if (it is SpielAktion.KriegsEinheitenBewegen) gruppen++
            if (it is SpielAktion.KriegsEinheitBewegen) einzelne++
            false
        } }
        println("TREIBSTOFF_KANDIDATEN truppen=12 treibstoff=0 gruppen=$gruppen einzelne=$einzelne dauer_ms=${dauer / 1e6}")
        assertEquals(0, gruppen)
        assertEquals(0, einzelne)
    }

    @Test fun zwanzigtausendSchiffeOhneTreibstoffBehaltenAlleUebrigenAktionen() {
        val basis = zustand(20000)
        val ohneTruppen = basis.copy(karte = basis.karte!!.copy(belegung = KartenBelegung()))
        val erwartet = AktionsAuswertung.erlaubteAktionen(ohneTruppen, anna).aktionen
        lateinit var aktionen: List<SpielAktion>
        val dauer = measureNanoTime { aktionen = AktionsAuswertung.erlaubteAktionen(basis, anna).aktionen }
        assertEquals(erwartet, aktionen)
        assertTrue(AktionsAuswertung.erlaubteAktionenVomTyp(basis, anna, SpielAktion.KriegsEinheitenBewegen::class).aktionen.isEmpty())
        assertTrue(AktionsAuswertung.erlaubteAktionenVomTyp(basis, anna, SpielAktion.KriegsEinheitBewegen::class).aktionen.isEmpty())
        assertEquals(20000, basis.karte!!.belegung.kriegseinheiten.size)
        assertEquals(0, basis.spieler.first().rohstoffe.getValue(Rohstoff.SCHWEROEL))
        println("TREIBSTOFF_GROSS truppen=20000 aktionen=${aktionen.size} dauer_ms=${dauer / 1e6}")
    }

    @Test fun zielanfragenUndMaximalBezahlbareGruppenEntsprechenDerEngine() {
        val engine = StandardSpielEngine()
        var gruppenMitFuenfEinheiten = 0
        for (typ in KriegsEinheitTyp.entries) for (gelaende in listOf(GelaendeTyp.EBENE, GelaendeTyp.GEBIRGE)) {
            val hex = KartenHexagon(radius = 2)
            val grund = Spielkarte(id = "gruppen", name = "Gruppen", hexagon = hex,
                gelaendefelder = hex.felder().filterIndexed { index, _ -> index % 4 != 0 }.map { GelaendeFeld(it, gelaende) })
            val landkanten = grund.gelaendefelder.flatMap { it.position.kanten() }.distinct()
            val start = landkanten.first { grund.istBefahrbar(typ, it) }
            val schienenkante = landkanten.first { sindBenachbarteKanten(start, it) }
            val ziele = hex.felder().flatMap { it.kanten() }.distinct().filter { sindBenachbarteKanten(start, it) }
            val ids = listOf("u-0", "u-10", "u-2", "u-3", "u-4")
            val einheiten = ids.map { KriegsEinheitBelegung(it, typ, anna, ort = KartenOrt.Kante(start)) }
            for (schiene in listOf<BauwerkZustand?>(null, BauwerkZustand.INTAKT, BauwerkZustand.ZERSTOERT)) {
                val karte = grund.copy(belegung = KartenBelegung(kriegseinheiten = einheiten,
                    kanten = if (schiene == null) emptyList() else listOf(KantenBelegung(schienenkante, schiene))))
                for (vorrat in listOf(0, 1, 2, 3, 4, 5, 9, 13, Int.MAX_VALUE)) {
                    val basis = zustand(0).copy(karte = karte, spieler = listOf(
                        Spieler(anna, "Anna", rohstoffe = mapOf(typ.bewegungsRohstoff to vorrat)), Spieler(bert, "Bert")))
                    val legal = buildList {
                        for (maske in 1 until (1 shl ids.size)) {
                            val teil = ids.filterIndexed { index, _ -> maske and (1 shl index) != 0 }
                            if (teil.size < 2) continue
                            val referenz = ziele.mapNotNull { ziel ->
                                val aktion = SpielAktion.KriegsEinheitenBewegen(anna, teil, ziel)
                                aktion.takeIf { engine.pruefe(basis, it).isSuccess }
                            }
                            assertEquals(referenz.sortedBy(AktionsAuswertung::aktionsSchluessel),
                                AktionsMenueAuswertung.legaleEinzelschritte(basis, anna, teil.toSet(), engine))
                            addAll(referenz)
                        }
                    }.sortedBy(AktionsAuswertung::aktionsSchluessel)
                    val erwartet = legal.groupBy { it.naechsteKante }.values.map { it.maxBy { aktion -> aktion.ids.size } }
                        .sortedBy(AktionsAuswertung::aktionsSchluessel)
                    val bekommen = AktionsAuswertung.erlaubteAktionenVomTyp(basis, anna, SpielAktion.KriegsEinheitenBewegen::class).aktionen
                    assertEquals("typ=$typ gelaende=$gelaende schiene=$schiene vorrat=$vorrat", erwartet, bekommen)
                    gruppenMitFuenfEinheiten += bekommen.count { (it as SpielAktion.KriegsEinheitenBewegen).ids.size == 5 && vorrat == 1 }
                }
            }
        }
        assertTrue("Rabattierte Großgruppen für einen Rohstoff bleiben erhalten", gruppenMitFuenfEinheiten > 0)
    }

    @Test fun viertausendPanzerAufGebirgeBildenKeineUnbezahlbarenTeilgruppen() {
        val hex = KartenHexagon(radius = 3)
        val start = hex.felder().first().kanten().first()
        val karte = Spielkarte(id = "gebirgs-stapel", name = "Gebirge", hexagon = hex,
            gelaendefelder = hex.felder().map { GelaendeFeld(it, GelaendeTyp.GEBIRGE) },
            belegung = KartenBelegung(kriegseinheiten = List(4096) {
                KriegsEinheitBelegung("p-$it", KriegsEinheitTyp.PANZER, anna, ort = KartenOrt.Kante(start))
            }))
        val basis = zustand(0).copy(karte = karte, spieler = listOf(
            Spieler(anna, "Anna", rohstoffe = mapOf(Rohstoff.DIESEL to 8)), Spieler(bert, "Bert")))
        lateinit var gruppen: List<SpielAktion>
        val dauer = measureNanoTime { gruppen = AktionsAuswertung.erlaubteAktionenVomTyp(basis, anna, SpielAktion.KriegsEinheitenBewegen::class).aktionen }
        assertTrue(gruppen.isEmpty())
        val ziel = karte.gelaendefelder.flatMap { it.position.kanten() }.first { sindBenachbarteKanten(start, it) }
        assertTrue(StandardSpielEngine().pruefe(basis, SpielAktion.KriegsEinheitBewegen(anna, "p-0", ziel)).isSuccess)
        assertEquals(4096, basis.karte!!.belegung.kriegseinheiten.size)
        println("TREIBSTOFF_GEBIRGE truppen=4096 diesel=8 gruppen=0 dauer_ms=${dauer / 1e6}")
    }
}
