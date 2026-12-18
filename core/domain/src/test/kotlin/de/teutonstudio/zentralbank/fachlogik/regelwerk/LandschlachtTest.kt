package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.ablauf.SpielAblauf
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class LandschlachtTest {
    private val a = SpielerId("a")
    private val b = SpielerId("b")
    private val krieg = Konflikt(a, b)
    private val paar = SpielerPaar.aus(a, b)
    private val feld = KartenFeld(0, 0, DreieckHaelfte.UNTEN)
    private val k = feld.kanten()
    private val land = KriegsEinheitTyp.PANZER
    private val see = KriegsEinheitTyp.KRIEGSSCHIFF
    private val start = SpielZustand(
        spieler = listOf(Spieler(a, "Anna", farbe = SpielerFarbe.BLAU), Spieler(b, "Bert")),
        konflikte = setOf(krieg), rundenzähler = 7,
        zugStatus = ZugStatus(9, a, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)),
        karte = Spielkarte(id = "test", name = "Test", hexagon = KartenHexagon(radius = 3),
            gelaendefelder = listOf(GelaendeFeld(feld, GelaendeTyp.EBENE)),
            belegung = KartenBelegung(kriegseinheiten = buildList {
                for (i in k.indices) for (id in listOf(a, b)) {
                    val anzahl = if (i == 0 && id == a) 2 else 1
                    repeat(anzahl) {
                        add(KriegsEinheitBelegung("$i-$id-$it", if (i == 1) see else land, id, ort = KartenOrt.Kante(k[i])))
                    }
                }
            })),
    )
    private val sieg = SpielEreignis.KampfAufgeloest(a, b, land, k[0], 2, 1, 1, 0)

    @Test fun nurLetztesLandereignisZaehltAuchNachRuecknahmeUndLaden() {
        val ablauf = SpielAblauf(start)
        val stand = ablauf.ereignisAnwenden(sieg).getOrThrow()
        val erste = Landschlacht(krieg.id, paar, k[0], 7, a)
        assertEquals(erste, stand.letzteLandschlachten.single())
        assertEquals(listOf(3, 2, 1, 0), (7..10).map(erste::nachwirkung))
        assertEquals(stand, Json.decodeFromString<SpielZustand>(Json.encodeToString(stand)))
        assertFalse(Json.encodeToString(start).contains("letzteLandschlachten"))
        assertTrue(Json.decodeFromString<SpielZustand>(Json.encodeToString(start)).letzteLandschlachten.isEmpty())
        val seeschlacht = SpielEreignis.KampfAufgeloest(a, b, see, k[1], 1, 1, 0, 0)
        val remis = SpielEreignis.KampfAufgeloest(b, a, land, k[2], 1, 1, 0, 0)
        assertEquals(erste, ablauf.ereignisAnwenden(seeschlacht).getOrThrow().letzteLandschlachten.single())
        val ende = ablauf.ereignisAnwenden(remis).getOrThrow()
        assertEquals(Landschlacht(krieg.id, paar, k[2], 7, null), ende.letzteLandschlachten.single())
        assertEquals(erste, ablauf.rueckgaengig().letzteLandschlachten.single())
        assertEquals(ende, ablauf.wiederholen().getOrThrow())
        assertEquals(ende, SpielAblauf(start, listOf(sieg, seeschlacht, remis)).zustand)
    }

    @Test fun sichtIstOptionalUndFriedenEntferntNachwirkung() {
        val ablauf = SpielAblauf(start, listOf(sieg))
        val sicht = BeobachtungsAuswertung.fuerSpieler(ablauf.zustand, a, mitMilitaer = true)
        assertEquals(SpielerFarbe.BLAU, sicht.militaer!!.farben[a])
        assertEquals(ablauf.zustand.letzteLandschlachten, sicht.militaer!!.landschlachten)
        assertNull(BeobachtungsAuswertung.fuerSpieler(ablauf.zustand, a).militaer)
        ablauf.ereignisAnwenden(SpielEreignis.WaffenstillstandAngeboten(krieg.id, a, b)).getOrThrow()
        ablauf.ereignisAnwenden(SpielEreignis.WaffenstillstandGeschlossen(krieg.id, paar, b)).getOrThrow()
        assertTrue(ablauf.zustand.letzteLandschlachten.isEmpty())
        assertTrue(ablauf.zustand.konflikte.isEmpty())
    }
}
