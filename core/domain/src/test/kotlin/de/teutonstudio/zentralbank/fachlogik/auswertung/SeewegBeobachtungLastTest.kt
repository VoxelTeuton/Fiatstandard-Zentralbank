package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class SeewegBeobachtungLastTest {
    private fun blockadenReferenz(karte: Spielkarte, spieler: SpielerId, konflikte: Set<Konflikt>): Set<KartenEcke> =
        karte.belegung.kriegseinheiten.asSequence()
            .filter { it.typ == KriegsEinheitTyp.KRIEGSSCHIFF && it.besitzer != spieler }
            .filter { einheit -> konflikte.any { it.betrifft(spieler, einheit.besitzer) &&
                !it.hatWaffenstillstand(spieler, einheit.besitzer) } }
            .flatMap { sequenceOf(it.position.anfang, it.position.ende) }
            .filter { ecke -> karte.belegung.ecken.any { it.position == ecke &&
                it.typ in setOf(EckGebaeudeTyp.HAFEN, EckGebaeudeTyp.GROSSHAFEN) } }.toSet()

    @Test fun tausendSchiffeTeilenHafenUndBlockadepruefungJeBesitzer() {
        val grund = Spielkarte(id = "schiffsbeobachtung", name = "Schiffe", hexagon = KartenHexagon(radius = 32))
        val belegt = mutableSetOf<KartenEcke>()
        val kanten = buildList {
            for (kante in grund.wasserKanten()) {
                if (kante.anfang in belegt || kante.ende in belegt) continue
                add(kante); belegt.add(kante.anfang); belegt.add(kante.ende)
                if (size == 1000) break
            }
        }
        assertEquals(1000, kanten.size)
        val anna = SpielerId("Anna")
        val bernd = SpielerId("Bernd")
        val schiffe = kanten.mapIndexed { i, k -> SeewegBelegung("s$i", k.anfang, k.ende,
            if (i % 2 == 0) anna else bernd, if (i % 3 == 0) FrachtRichtung.B_NACH_A else FrachtRichtung.A_NACH_B) }
        val haefen = schiffe.flatMap { listOf(EckBelegung(it.hafenA, EckGebaeudeTyp.HAFEN, it.besitzer),
            EckBelegung(it.hafenB, EckGebaeudeTyp.HAFEN, it.besitzer)) }
        var gelesen = 0
        val gezaehlt = object : AbstractList<EckBelegung>() {
            override val size get() = haefen.size
            override fun get(index: Int): EckBelegung { gelesen++; return haefen[index] }
        }
        val einheiten = kanten.takeLast(16).mapIndexed { i, k -> KriegsEinheitBelegung("k$i", KriegsEinheitTyp.KRIEGSSCHIFF,
            bernd, ort = KartenOrt.Kante(k)) }
        val karte = grund.copy(belegung = KartenBelegung(ecken = gezaehlt, seewege = schiffe, kriegseinheiten = einheiten))
        val krieg = Konflikt(anna, bernd)
        val zustand = SpielZustand(spieler = listOf(Spieler(anna, "Anna"), Spieler(bernd, "Bernd")),
            karte = karte, konflikte = setOf(krieg))
        val blockiert = listOf(anna, bernd).associateWith { blockadenReferenz(karte, it, zustand.konflikte) }
        gelesen = 0
        lateinit var beobachtung: de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielBeobachtung
        val dauer = measureNanoTime { beobachtung = BeobachtungsAuswertung.fuerSpieler(zustand, anna) }
        val messLesungen = gelesen
        println("SEEWEG_BEOBACHTUNG schiffe=1000 haefen=2000 hafenlesungen=$messLesungen dauer_ms=${dauer / 1e6}")
        val brett = requireNotNull(beobachtung.karte)
        assertEquals(2000, brett.eckBauwerke.size)
        assertEquals(schiffe.sortedBy { it.id }.map { it.id }, brett.seewege.map { it.id })
        val original = schiffe.associateBy { it.id }
        val kanteNachId = schiffe.mapIndexed { i, s -> s.id to kanten[i] }.toMap()
        brett.seewege.forEach { schiff ->
            val s = original.getValue(schiff.id)
            assertEquals(s.hafenA !in blockiert.getValue(s.besitzer) && s.hafenB !in blockiert.getValue(s.besitzer), schiff.aktiv)
            assertEquals(s.richtung, schiff.richtung)
            assertEquals(listOf(kanteNachId.getValue(s.id)), schiff.route)
        }
        assertTrue(brett.seewege.any { !it.aktiv })
        assertTrue(brett.seewege.any { it.aktiv })
        assertTrue("Hafenliste wurde $messLesungen Mal gelesen", messLesungen <= 25 * haefen.size)
    }
    @Test fun hafenwechselWaffenstillstandUndEhemaligeBesitzerWerdenFrischAusgewertet() {
        val anna = SpielerId("Anna")
        val bernd = SpielerId("Bernd")
        val grund = Spielkarte(id = "hafenwechsel", name = "Hafenwechsel", hexagon = KartenHexagon(radius = 4))
        val benutzt = mutableSetOf<KartenEcke>()
        val kanten = grund.wasserKanten().filter { k ->
            if (k.anfang in benutzt || k.ende in benutzt) false
            else { benutzt.add(k.anfang); benutzt.add(k.ende); true }
        }.take(3)
        val schiffe = kanten.mapIndexed { i, k -> SeewegBelegung("s$i", k.anfang, k.ende,
            if (i < 2) anna else bernd, FrachtRichtung.entries[i % 2]) }
        val haefen = schiffe.flatMap { listOf(EckBelegung(it.hafenA, EckGebaeudeTyp.HAFEN, it.besitzer),
            EckBelegung(it.hafenB, EckGebaeudeTyp.GROSSHAFEN, it.besitzer)) }
        val karte = grund.copy(belegung = KartenBelegung(ecken = haefen, seewege = schiffe,
            kriegseinheiten = listOf(KriegsEinheitBelegung("gegner", KriegsEinheitTyp.KRIEGSSCHIFF, bernd,
                ort = KartenOrt.Kante(kanten.first())))))
        val grundZustand = SpielZustand(spieler = listOf(Spieler(anna, "Anna"), Spieler(bernd, "Bernd")), karte = karte)
        val krieg = Konflikt(anna, bernd)
        val ruhe = krieg.copy(waffenstillstaende = setOf(SpielerPaar.aus(anna, bernd)))
        fun mitEcken(ecken: List<EckBelegung>) = grundZustand.copy(karte = karte.copy(belegung = karte.belegung.copy(ecken = ecken)))
        val faelle = listOf(grundZustand, grundZustand.copy(konflikte = setOf(krieg)),
            grundZustand.copy(konflikte = setOf(ruhe)),
            mitEcken(haefen.mapIndexed { i, h -> if (i == 0) h.copy(besitzer = null, zustand = BauwerkZustand.ZERSTOERT) else h }),
            mitEcken(haefen.mapIndexed { i, h -> if (i == 2) h.copy(zustand = BauwerkZustand.BELAGERT) else h }),
            mitEcken(haefen.mapIndexed { i, h -> if (i == 0) h.copy(besitzer = bernd) else h }),
            mitEcken(haefen.drop(1)),
            grundZustand.copy(ausgeschiedeneSpieler = setOf(anna)),
            grundZustand.copy(spieler = listOf(Spieler(bernd, "Bernd"))))
        val vorher = BeobachtungsAuswertung.fuerSpieler(grundZustand, bernd)
        for (snapshot in faelle) {
            val k = requireNotNull(snapshot.karte)
            val beobachtung = requireNotNull(BeobachtungsAuswertung.fuerSpieler(snapshot, bernd).karte)
            assertEquals(3, beobachtung.seewege.size)
            for (s in beobachtung.seewege) {
                val blockiert = blockadenReferenz(k, s.besitzer, snapshot.konflikte)
                assertEquals(blockiert, ErreichbarkeitsAuswertung.blockierteHaefen(k, s.besitzer, snapshot.konflikte))
                val eigene = k.belegung.ecken.filter { it.besitzer == s.besitzer && it.zustand == BauwerkZustand.INTAKT &&
                    it.typ in setOf(EckGebaeudeTyp.HAFEN, EckGebaeudeTyp.GROSSHAFEN) }.map { it.position }.toSet()
                assertEquals(s.hafenA in eigene && s.hafenB in eigene && s.hafenA !in blockiert && s.hafenB !in blockiert, s.aktiv)
            }
        }
        assertEquals(vorher, BeobachtungsAuswertung.fuerSpieler(grundZustand, bernd))
        val leer = grundZustand.copy(karte = karte.copy(belegung = karte.belegung.copy(seewege = emptyList())))
        assertTrue(requireNotNull(BeobachtungsAuswertung.fuerSpieler(leer, bernd).karte).seewege.isEmpty())
    }

}
