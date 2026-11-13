package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.junit.Assert.*
import org.junit.Test

class HervorgehobeneSeewegRouteTest {
    private data class Eingabe(val marker: Int, val karte: Spielkarte, val id: String?)
    private data class Ausgabe(val marker: Int, val route: Set<KartenKante>)
    @Test fun grosseGeometrieUndTausendRoutenWerdenBeiUnveraendertenEndpunktenNichtErneutGesucht() = runBlocking {
        val grund = Spielkarte(id = "routen", name = "Routen", hexagon = KartenHexagon(radius = 32))
        val wasserKanten = grund.wasserKanten().toList()
        val ersteKante = wasserKanten.first()
        val zweiteKante = wasserKanten.last()
        val wasser = (angrenzendeFelder(ersteKante) + angrenzendeFelder(zweiteKante)).toSet()
        val land = grund.hexagon.felder().filterNot { it in wasser }.map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        assertTrue(land.size > 6000)
        var hashes = 0
        val gezaehltesLand = object : AbstractList<GelaendeFeld>() {
            override val size get() = land.size
            override fun get(index: Int) = land[index]
            override fun hashCode(): Int { hashes++; return super.hashCode() }
        }
        val rohRouten = List(1000) { SeewegBelegung("route-$it", ersteKante.anfang, ersteKante.ende,
            SpielerId("Anna"), FrachtRichtung.A_NACH_B) }
        var gelesen = 0
        val gezaehlteRouten = object : AbstractList<SeewegBelegung>() {
            override val size get() = rohRouten.size
            override fun get(index: Int): SeewegBelegung { gelesen++; return rohRouten[index] }
        }
        val karte = grund.copy(gelaendefelder = gezaehltesLand, belegung = KartenBelegung(seewege = gezaehlteRouten))
        gelesen = 0; hashes = 0
        val input = mutableStateOf(Eingabe(0, karte, "route-999"))
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(coroutineContext + clock)
        val runner = launch(clock) { recomposer.runRecomposeAndApplyChanges() }
        val frames = launch { while (isActive) {
            Snapshot.notifyObjectsInitialized(); Snapshot.sendApplyNotifications(); clock.sendFrame(System.nanoTime()); delay(1)
        } }
        val composition = Composition(LeererApplier(), recomposer)
        val ausgaben = Channel<Ausgabe>(Channel.UNLIMITED)
        suspend fun ausgabe(marker: Int): Set<KartenKante> = withTimeout(10000) {
            while (true) { val wert = ausgaben.receive(); if (wert.marker == marker) return@withTimeout wert.route }
            @Suppress("UNREACHABLE_CODE") error("Keine Ausgabe")
        }
        try {
            composition.setContent {
                val eingabe = input.value
                val route = rememberHervorgehobeneSeewegRoute(eingabe.karte, eingabe.id)
                SideEffect { ausgaben.trySend(Ausgabe(eingabe.marker, route)) }
            }
            val erste = ausgabe(0)
            assertEquals(setOf(ersteKante), erste)
            assertEquals(1000, gelesen)
            assertEquals(0, hashes)
            val kaltHashes = hashes
            repeat(60) { i -> input.value = input.value.copy(marker = i + 1); assertSame(erste, ausgabe(i + 1)) }
            assertEquals(1000, gelesen)
            assertEquals(kaltHashes, hashes)
            val metadaten = karte.copy(name = "Anderer Name")
            val vorMetadaten = gelesen to hashes
            input.value = Eingabe(61, metadaten, "route-999")
            assertSame(erste, ausgabe(61))
            assertEquals(vorMetadaten, gelesen to hashes)
            val andererBesitzer = karte.copy(belegung = KartenBelegung(seewege = rohRouten.map {
                if (it.id == "route-999") it.copy(besitzer = SpielerId("Bernd"), richtung = FrachtRichtung.B_NACH_A) else it
            }))
            val vorBesitzer = hashes
            input.value = Eingabe(62, andererBesitzer, "route-999")
            assertSame(erste, ausgabe(62))
            assertEquals(vorBesitzer, hashes)
            val andereEndpunkte = karte.copy(belegung = KartenBelegung(seewege = rohRouten.map {
                if (it.id == "route-999") it.copy(hafenA = zweiteKante.anfang, hafenB = zweiteKante.ende) else it
            }))
            val vorEndpunkten = hashes
            input.value = Eingabe(63, andereEndpunkte, "route-999")
            assertEquals(setOf(zweiteKante), ausgabe(63))
            assertEquals(vorEndpunkten, hashes)
            input.value = Eingabe(64, andereEndpunkte, "fehlt")
            assertTrue(ausgabe(64).isEmpty())
            input.value = Eingabe(65, andereEndpunkte, null)
            assertTrue(ausgabe(65).isEmpty())
            val vorNull = gelesen to hashes
            input.value = input.value.copy(marker = 66)
            assertTrue(ausgabe(66).isEmpty())
            assertEquals(vorNull, gelesen to hashes)
            val anderesLand = karte.copy(gelaendefelder = land.mapIndexed { i, feld -> if (i == 0) feld.copy(gelaende = GelaendeTyp.WALD) else feld })
            input.value = Eingabe(67, anderesLand, "route-999")
            assertEquals(setOf(ersteKante), ausgabe(67))
            assertEquals(setOf(ersteKante), erste)
        } finally {
            composition.dispose(); recomposer.close(); runner.cancelAndJoin(); frames.cancelAndJoin(); ausgaben.close()
        }
    }
    @Test fun tausendSchiffeBleibenBeiModellaufbautenVollstaendigOhneErneuteGelaendehashes() {
        val grund = Spielkarte(id = "schiffe", name = "Schiffe", hexagon = KartenHexagon(radius = 32))
        val kante = grund.wasserKanten().first()
        val wasser = angrenzendeFelder(kante).toSet()
        val land = grund.hexagon.felder().filterNot { it in wasser }.map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        var hashes = 0
        val gezaehlt = object : AbstractList<GelaendeFeld>() {
            override val size get() = land.size
            override fun get(index: Int) = land[index]
            override fun hashCode(): Int { hashes++; return super.hashCode() }
        }
        val schiffe = List(1000) { SeewegBelegung("s$it", kante.anfang, kante.ende, SpielerId("Anna"), FrachtRichtung.A_NACH_B) }
        val karte = grund.copy(gelaendefelder = gezaehlt, belegung = KartenBelegung(seewege = schiffe))
        hashes = 0
        repeat(5) { index ->
            val modell = karte.zu3DModell(spielerReihenfolge = listOf(SpielerId("Anna")),
                routenHervorhebung = if (index % 2 == 0) setOf(kante) else emptySet())
            assertEquals(land.size, modell.auflagen.size)
            assertEquals(schiffe.map { it.id }, modell.kantenObjekte.mapNotNull { it.objektId })
            assertTrue(modell.kantenObjekte.filter { it.objektId != null }.all { it.bewegungsRoute == listOf(kante) })
        }
        assertEquals(0, hashes)
    }

    @Test fun tausendUnterschiedlicheSchiffswegeBleibenInAllenModellaufbautenErhalten() {
        val grund = Spielkarte(id = "verschiedene-schiffe", name = "Verschiedene Schiffe", hexagon = KartenHexagon(radius = 32))
        val kanten = grund.wasserKanten().take(1000)
        assertEquals(1000, kanten.size)
        val schiffe = kanten.mapIndexed { index, kante ->
            SeewegBelegung("s$index", kante.anfang, kante.ende, SpielerId("Anna"),
                if (index % 2 == 0) FrachtRichtung.A_NACH_B else FrachtRichtung.B_NACH_A)
        }
        // Synthetische Belegung ohne aktive Hafenobjekte, wie beim bestehenden
        // Modelllasttest; die Kapazität eines legalen Spielstands wird hier nicht geprüft.
        val karte = grund.copy(belegung = KartenBelegung(seewege = schiffe))
        val dauer = kotlin.system.measureNanoTime {
            repeat(3) { index ->
                val modell = karte.zu3DModell(spielerReihenfolge = listOf(SpielerId("Anna")),
                    routenHervorhebung = if (index % 2 == 0) setOf(kanten.last()) else emptySet())
                val objekte = modell.kantenObjekte.filter { it.objektId != null }
                assertEquals(schiffe.map { it.id }, objekte.map { it.objektId })
                objekte.forEachIndexed { schiff, objekt ->
                    assertEquals(listOf(kanten[schiff]), objekt.bewegungsRoute)
                }
            }
        }
        println("WASSERWEG_MODELL radius=32 verschiedene_schiffe=1000 modellaufbauten=3 dauer_ms=${dauer / 1e6}")
        val anna = SpielerId("Anna")
        val zustand = SpielZustand(spieler = listOf(Spieler(anna, "Anna")), karte = karte)
        val beobachtung = requireNotNull(de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
            .fuerSpieler(zustand, anna).karte)
        val wlanModell = beobachtung.zu3DModell(spielerReihenfolge = listOf(anna), routenHervorhebung = setOf(kanten.last()))
        val beobachteteSchiffe = beobachtung.seewege.associateBy { it.id }
        val wlanSchiffe = wlanModell.kantenObjekte.filter { it.objektId != null }
        assertEquals(beobachtung.seewege.map { it.id }, wlanSchiffe.map { it.objektId })
        assertEquals(1000, wlanSchiffe.size)
        wlanSchiffe.forEach { objekt ->
            val schiff = beobachteteSchiffe.getValue(requireNotNull(objekt.objektId))
            val route = if (schiff.richtung == FrachtRichtung.A_NACH_B) schiff.route else schiff.route.asReversed()
            assertEquals(route, objekt.bewegungsRoute)
            assertEquals(if (schiff.richtung == FrachtRichtung.A_NACH_B) schiff.hafenA else schiff.hafenB, objekt.routenStart)
            // Die synthetische Belegung besitzt keine Hafenobjekte. Ihre inaktiven
            // Schiffe müssen in der WLAN-Darstellung trotzdem vollständig bleiben.
            assertFalse(schiff.aktiv)
            assertEquals(ObjektDarstellungsZustand.VERLASSEN, objekt.typ.zustand)
        }
    }

    private class LeererApplier : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
    }
}
