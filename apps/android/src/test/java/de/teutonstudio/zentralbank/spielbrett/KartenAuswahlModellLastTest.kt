package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.TopologieFeldBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class KartenAuswahlModellLastTest {
    @Test fun vieleAuswahlwechselBehaltenDasVollstaendigeModellOhneNeueKartenzuordnung() {
        val anna = SpielerId("anna")
        val bert = SpielerId("bert")
        val hexagon = KartenHexagon(radius = 32)
        val land = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.entries[it.haelfte.ordinal % GelaendeTyp.entries.size]) }
        val positionen = land.map { it.position }.toSet()
        val kanten = land.flatMap { it.position.kanten() }.distinct()
        val schienen = kanten.filter { angrenzendeFelder(it).all { p -> p in positionen } }.take(1000).map(::KantenBelegung)
        val gebaeude = kanten.flatMap { listOf(it.anfang, it.ende) }.distinct().take(100)
            .mapIndexed { i, e -> EckBelegung(e, EckGebaeudeTyp.BAHNHOF, if (i % 2 == 0) anna else bert) }
        val anlagen = land.take(600).mapIndexed { i, f -> FeldBelegung(f.position,
            FeldAnlage.Abbaueinheit(Rohstoff.NAHRUNG), AnlagenZustand.entries[i % 3]) }
        val truppen = List(20000) { KriegsEinheitBelegung("e-$it", KriegsEinheitTyp.PANZER,
            if (it % 2 == 0) anna else bert, ort = KartenOrt.Kante(kanten[it % 1000])) }
        val karte = Spielkarte(id = "auswahl-last", name = "Auswahl", hexagon = hexagon, gelaendefelder = land,
            belegung = KartenBelegung(ecken = gebaeude, kanten = schienen, felder = anlagen, kriegseinheiten = truppen))
        val zustand = SpielZustand(spieler = listOf(Spieler(anna, "Anna"), Spieler(bert, "Bert")), karte = karte)
        val roh = requireNotNull(BeobachtungsAuswertung.fuerSpieler(zustand, anna).karte)
        var gelesen = 0L
        val felder = object : AbstractList<TopologieFeldBeobachtung>() {
            override val size get() = roh.felder.size
            override fun get(index: Int): TopologieFeldBeobachtung { gelesen++; return roh.felder[index] }
        }
        val beobachtung = roh.copy(felder = felder)
        val spieler = listOf(anna, bert)
        val basis = beobachtung.zu3DModell(spielerReihenfolge = spieler)
        val orte = (0 until 30).map { i -> when (i % 3) {
            0 -> KartenOrt.Feld(land[i].position)
            1 -> KartenOrt.Ecke(gebaeude[i].position)
            else -> KartenOrt.Kante(kanten[i])
        } } + listOf(null)
        var vorherNanos = 0L
        var nachherNanos = 0L
        var vorherLesen = 0L
        var nachherLesen = 0L
        orte.forEach { ort ->
            lateinit var erwartet: Spielbrett3DModell
            gelesen = 0
            vorherNanos += measureNanoTime { erwartet = beobachtung.zu3DModell(spielerReihenfolge = spieler, hervorhebung = ort) }
            vorherLesen += gelesen
            lateinit var erhalten: Spielbrett3DModell
            gelesen = 0
            nachherNanos += measureNanoTime { erhalten = basis.mitKartenAuswahl(ort) }
            nachherLesen += gelesen
            assertEquals(erwartet, erhalten)
            assertSame(basis.auflagen, erhalten.auflagen)
            if (ort !is KartenOrt.Ecke) assertSame(basis.eckObjekte, erhalten.eckObjekte)
            if (ort !is KartenOrt.Kante) assertSame(basis.kantenObjekte, erhalten.kantenObjekte)
            if (ort !is KartenOrt.Feld) assertSame(basis.feldObjekte, erhalten.feldObjekte)
        }
        assertEquals(31L * 6144, vorherLesen)
        assertEquals(0L, nachherLesen)
        assertSame(basis, basis.mitKartenAuswahl(null))
        assertEquals(1000, basis.kantenObjekte.count { it.objektIds.isNotEmpty() })
        assertEquals(20000, basis.kantenObjekte.sumOf { it.objektIds.size })
        println("KARTEN_AUSWAHL land=6144 schienen=1000 anlagen=600 truppen=20000 wechsel=31 feldlesungen_vorher=$vorherLesen nachher=$nachherLesen vorher_ms=${vorherNanos / 1e6} nachher_ms=${nachherNanos / 1e6}")
    }
}
