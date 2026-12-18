package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class FriedensordnungTest {
    private val a = SpielerId("a")
    private val b = SpielerId("b")
    private val c = SpielerId("c")
    private val d = SpielerId("d")
    private val krieg = Konflikt(a, b, KriegId("k"), setOf(a, c), setOf(b, d))
    private val engine = StandardSpielEngine(false)
    private fun sieg(ziel: SpielerId = b, angreifer: SpielerId = c,
                     typ: EckGebaeudeTyp = EckGebaeudeTyp.HAUPTBAHNHOF) =
        Belagerungssieg(krieg.id, KartenEcke(0, 0), typ, angreifer, ziel, typ.belagerungsRunden, emptyMap())
    private fun start(vararg siege: Belagerungssieg): SpielZustand {
        val schulden = listOf(Anleihe(AnleiheId("x"), a, Geld.mark(30), 200, 15),
            Anleihe(AnleiheId("y"), c, Geld.mark(20), 300, 12))
        return SpielZustand(spieler = krieg.teilnehmer.map { Spieler(it, it.wert) },
            konflikte = setOf(krieg), aktiverSpieler = d, zugStatus = ZugStatus(5, d, ZugPhase.Zug),
            rundenzähler = 10, anleihen = schulden.associateBy { it.id }, bankAnleihen = schulden.map { it.id },
            offeneSiege = siege.toList(), leitzins = Basispunkte(250)).neuesRegelprofil()
    }
    private fun antwort(s: SpielZustand, id: SpielerId, nein: Boolean = false, fassung: Int = 1) =
        engine.anwenden(s, SpielAktion.KriegsurkundeBeantworten(id, s.kriegsurkunden.single().vertrag.id,
            fassung, nein, if (nein) "" else id.wert)).map { it.zustand }

    @Test fun hauptparteiUebernimmtAuchDieSchuldenDerSiegreichenAlliierten() {
        val s = Friedensordnung.entscheiden(start(sieg()), krieg.id)
        assertTrue(s.konflikte.isEmpty() && s.ausgeschiedeneSpieler.isEmpty())
        assertEquals(setOf(a, c), s.friedensvertraege.single().gewinner)
        assertEquals(setOf(b), s.friedensvertraege.single().verlierer)
        assertEquals(5000L, s.anleihen.values.sumOf { it.nennwert.cent })
        assertTrue(s.anleihen.values.all { it.emittent == b && it.zinsBasispunkte >= 250 })
        assertTrue(antwort(s, b, true).isFailure)
        val quittiert = antwort(s, b).getOrThrow()
        assertEquals(s.anleihen, quittiert.anleihen)
        assertTrue(antwort(quittiert, b).isFailure)
    }

    @Test fun freiwilligerVertragBrauchtAlleUnterschriftenUndKannAbgelehntWerden() {
        val s = Friedensordnung.entscheiden(start(sieg(typ = EckGebaeudeTyp.BAHNHOF)), krieg.id)
        assertTrue(antwort(s, b).isFailure)
        val angebot = antwort(s, c).getOrThrow()
        assertEquals(KriegsStatus.FRIEDEN_ANGEBOTEN, angebot.konflikte.single().status)
        val nein = antwort(angebot, b, true).getOrThrow()
        assertEquals(KriegsStatus.AKTIV, nein.konflikte.single().status)
        assertEquals(1, nein.konflikte.size)
        assertTrue(nein.friedensvertraege.isEmpty())
        assertEquals(s.anleihen, nein.anleihen)
        assertTrue(antwort(nein, b).isFailure)
        val neu = Friedensordnung.abgleichen(angebot.copy(leitzins = Basispunkte(400)))
        assertTrue(antwort(neu, b).isFailure)
        assertTrue(neu.kriegsurkunden.single().unterschriften.isEmpty())
        val drei = antwort(antwort(angebot, a).getOrThrow(), b).getOrThrow()
        assertEquals(s.anleihen, drei.anleihen)
        val ende = antwort(drei, d).getOrThrow()
        assertTrue(ende.konflikte.isEmpty())
        assertEquals(4, ende.kriegsurkunden.single().unterschriften.size)
        assertTrue(ende.anleihen.values.all { it.emittent in setOf(b, d) })
    }

    @Test fun alliierteScheidenOhneSchuldAusUndKoennenErstNachFuenfzehnRundenZurueck() {
        val s = start()
        for (neu in listOf(Friedensordnung.entscheiden(start(sieg(d)), krieg.id),
            engine.anwenden(s, SpielAktion.KriegKapitulieren(d, krieg.id)).getOrThrow().zustand)) {
            assertEquals(s.anleihen, neu.anleihen)
            assertEquals(setOf(b), neu.konflikte.single().verteidiger)
            assertTrue(neu.friedensvertraege.single().schuldUebertragungen.isEmpty())
            val beitritt = SpielAktion.KriegsAllianzBeitreten(d, krieg.id, KriegsSeite.VERTEIDIGER)
            assertTrue(engine.pruefe(neu.copy(rundenzähler = 24), beitritt).isFailure)
            assertTrue(engine.pruefe(neu.copy(rundenzähler = 25), beitritt).isSuccess)
            assertTrue(engine.pruefe(neu, beitritt.copy(seite = KriegsSeite.AGGRESSOREN)).isSuccess)
        }
    }

    @Test fun sperreGiltAuchBeiAutomatischemBeitrittAberNurInDiesemKrieg() {
        val s = Friedensordnung.austreten(start(), krieg.id, c).copy(aktiverSpieler = c, zugStatus = ZugStatus(5, c, ZugPhase.Zug))
        assertTrue(engine.pruefe(s, SpielAktion.KriegErklaeren(c, b)).isFailure)
        val anderer = krieg.copy(id = KriegId("anderer"), aggressoren = setOf(a), verteidiger = setOf(b))
        assertTrue(engine.pruefe(s.copy(konflikte = s.konflikte + anderer),
            SpielAktion.KriegsAllianzBeitreten(c, anderer.id, KriegsSeite.AGGRESSOREN)).isSuccess)
    }

    @Test fun gleichzeitigeHauptbahnhofssiegeBeendenDenKriegOhneSchuldtransfer() {
        val s = start(sieg(), sieg(a, b))
        val ende = SpielRegelwerk.wendeAn(s, SpielEreignis.BelagerungGewonnen(krieg.id)).getOrThrow()
        assertEquals(Friedensart.UNENTSCHIEDEN, ende.kriegsurkunden.single().art)
        assertTrue(ende.konflikte.isEmpty())
        assertEquals(s.anleihen, ende.anleihen)
    }
}
