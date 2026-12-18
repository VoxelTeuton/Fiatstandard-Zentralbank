package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.auswertung.BewegungsUntergrund
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class KartenAktionsVorbereitungTest {
    private val anna = SpielerId("anna")
    private val bert = SpielerId("bert")
    private fun basis(radius: Int = 3, vorrat: Int = 0): SpielZustand {
        val hex = KartenHexagon(radius = radius)
        return SpielZustand(spieler = listOf(Spieler(anna, "Anna", rohstoffe = Rohstoff.entries.associateWith { vorrat }),
            Spieler(bert, "Bert")), rundenzähler = 1, aktiverSpieler = anna,
            zugStatus = ZugStatus(1, anna, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)),
            karte = Spielkarte(id = "bauplan-worker", name = "Bauplan", hexagon = hex,
                gelaendefelder = hex.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }))
    }

    private fun quelle(s: SpielZustand, werkzeug: SpielKartenWerkzeug = SpielKartenWerkzeug.GESCHAEFTSBANK): KartenAktionsQuelle {
        val feld = s.karte!!.gelaendefelder.first().position
        val ziel = when (werkzeug.ziel) {
            KartenZielModus.FELD -> KartenOrt.Feld(feld)
            KartenZielModus.ECKE -> KartenOrt.Ecke(feld.ecken().first())
            KartenZielModus.KANTE -> KartenOrt.Kante(feld.kanten().first())
        }
        return KartenAktionsQuelle(s, werkzeug, ziel)
    }
    private fun <T> gleich(a: Result<T>?, b: Result<T>?) {
        assertEquals(a?.getOrNull(), b?.getOrNull())
        assertEquals(a?.exceptionOrNull()?.javaClass, b?.exceptionOrNull()?.javaClass)
        assertEquals(a?.exceptionOrNull()?.message, b?.exceptionOrNull()?.message)
        assertEquals(a == null, b == null)
    }
    private fun referenz(q: KartenAktionsQuelle): Triple<Result<SpielEreignis>, BauteilTyp?, Result<SpielEreignis>?> {
        val s = q.zustand
        val entwurf = runCatching { q.werkzeug.erstelleEreignis(s, q.ziel, q.seewegStart,
            q.seewegBearbeitungId, q.truppenStart, q.truppenIds) }
        val lager = entwurf.mapCatching { SpielRegelwerk.wendeAn(s, it).getOrThrow(); it }
        val bauteil = when (val e = entwurf.getOrNull()) {
            is SpielEreignis.SeewegRouteGeaendert -> null
            is SpielEreignis.EckGebaeudeAufgewertet -> when (e.zu) {
                EckGebaeudeTyp.GROSSBAHNHOF -> BauteilTyp.GROSSBAHNHOF
                EckGebaeudeTyp.GROSSHAFEN -> BauteilTyp.GROSSHAFEN
                else -> null
            }
            else -> q.werkzeug.startBauteil
        }?.takeIf { s.spielabschnitt == Spielabschnitt.REGULAER }
        val fehlende = bauteil?.let { fehlendeBauRohstoffe(s, it) }.orEmpty()
        val finanziert = bauteil?.let { entwurf.mapCatching { e ->
            SpielRegelwerk.wendeAn(s.mitZusaetzlichenRohstoffen(fehlende), e).getOrThrow(); e
        } }
        return Triple(lager, bauteil, finanziert)
    }

    @Test fun alleWerkzeugeBehaltenEreignisseKostenUndFehlermeldungen() = runBlocking {
        var faelle = 0
        for (vorrat in listOf(0, 100)) for (rundeNull in listOf(false, true)) {
            val s = if (rundeNull) basis(vorrat = vorrat).copy(spielabschnitt = Spielabschnitt.RUNDE_NULL, rundenzähler = 0) else basis(vorrat = vorrat)
            val feld = s.karte!!.gelaendefelder.first().position
            val ecke = feld.ecken().first()
            val mitBahnhof = s.copy(karte = s.karte!!.copy(belegung = KartenBelegung(ecken = listOf(
                EckBelegung(ecke, EckGebaeudeTyp.BAHNHOF, anna)))))
            for (zustand in listOf(s, mitBahnhof)) for (w in SpielKartenWerkzeug.entries) {
                val q = quelle(zustand, w)
                val ref = referenz(q)
                val neu = bereiteKartenAktionVor(q)
                gleich(ref.first, neu.lager); assertEquals(ref.second, neu.bauteil); gleich(ref.third, neu.finanziert)
                assertEquals(neu.bauteil?.let { fehlendeBauRohstoffe(zustand, it) }.orEmpty(), neu.fehlende)
                faelle++
            }
        }
        println("KARTEN_AKTION_REFERENZEN faelle=$faelle")
    }

    @Test fun grosseKartePrueftZwanzigtausendTruppenNurImWorker() = runBlocking {
        val roh = basis(32)
        val kanten = roh.karte!!.gelaendefelder.flatMap { it.position.kanten() }.distinct()
        val truppen = List(20000) { KriegsEinheitBelegung("e-$it", KriegsEinheitTyp.PANZER, anna,
            ort = KartenOrt.Kante(kanten[it % 1000])) }
        val lesen = AtomicInteger()
        val threads = ConcurrentHashMap.newKeySet<String>()
        val verfolgt = object : AbstractList<KriegsEinheitBelegung>() {
            override val size get() = truppen.size
            override fun get(index: Int): KriegsEinheitBelegung {
                lesen.incrementAndGet(); threads += Thread.currentThread().name; return truppen[index]
            }
        }
        val s = roh.copy(karte = roh.karte!!.copy(belegung = KartenBelegung(kriegseinheiten = verfolgt)))
        lesen.set(0); threads.clear()
        val q = quelle(s)
        val ui = Thread.currentThread().name
        val neu = bereiteKartenAktionVor(q)
        assertTrue(neu.lager.isFailure); assertTrue(neu.finanziert!!.isSuccess)
        assertTrue(threads.isNotEmpty()); assertFalse(ui in threads)
        val worker = lesen.get()
        repeat(1000) { assertEquals(q, quelle(s)); assertEquals(q.hashCode(), quelle(s).hashCode()) }
        assertEquals(worker, lesen.get())
        withContext(Dispatchers.Default) {
            val ref = referenz(q); gleich(ref.first, neu.lager); gleich(ref.third, neu.finanziert)
        }
        assertEquals(0, s.karte!!.belegung.felder.size)
        println("KARTEN_AKTION_VORBEREITUNG truppen=20000 worker_lesezugriffe=$worker ui_schluessel_lesezugriffe=0")
    }
    @Test fun freieZielwahlPrueftDenGanzenWegSamtGruppenkosten() = runBlocking {
        fun k(x: Int) = KartenKante.zwischen(KartenEcke(x, 0), KartenEcke(x + 2, 0))
        val roh = basis(5, 9)
        val ids = listOf("1", "2")
        val truppen = ids.map { KriegsEinheitBelegung(it, KriegsEinheitTyp.PANZER, anna, ort = KartenOrt.Kante(k(-6))) }
        val s = roh.copy(karte = roh.karte!!.copy(belegung = KartenBelegung(kriegseinheiten = truppen)))
        suspend fun pruefen(x: Int) = bereiteKartenAktionVor(KartenAktionsQuelle(s,
            SpielKartenWerkzeug.TRUPPE_BEWEGEN, KartenOrt.Kante(k(x)),
            truppenStart = KartenOrt.Kante(k(-6)), truppenIds = ids))
        val vorschau = pruefen(0)
        val kosten = requireNotNull(vorschau.bewegung)
        assertTrue(vorschau.hinweis.isEmpty())
        assertEquals(Rohstoff.DIESEL, kosten.typ.bewegungsRohstoff)
        assertEquals(listOf(k(-4), k(-2), k(0)), kosten.abschnitte.map { it.kante })
        assertEquals(listOf(3, 3, 3), kosten.abschnitte.map { it.menge })
        assertEquals(9, kosten.gesamt)
        assertEquals(9, kosten.verfuegbar)
        assertEquals(SpielEreignis.KriegsEinheitenBewegt(anna, ids, listOf(k(-4), k(-2), k(0))),
            vorschau.lager.getOrThrow())
        val zuWeit = pruefen(2)
        assertTrue(zuWeit.lager.isFailure)
        assertEquals(12, zuWeit.bewegung!!.gesamt)
        assertEquals(9, zuWeit.bewegung!!.verfuegbar)
    }

    @Test fun zehntausendGewaehlteSchiffeBehaltenBewegungsereignisUndTreibstoffhinweis() = runBlocking {
        val roh = basis(32, 20000)
        val wasser = roh.karte!!.copy(gelaendefelder = emptyList())
        val start = wasser.wasserKanten().first()
        val ziel = wasser.wasserKanten().first { sindBenachbarteKanten(start, it) }
        val truppen = List(20000) { KriegsEinheitBelegung("s-$it", KriegsEinheitTyp.KRIEGSSCHIFF, anna,
            ort = KartenOrt.Kante(start)) }
        val s = roh.copy(karte = wasser.copy(belegung = KartenBelegung(kriegseinheiten = truppen)))
        val auswahl = truppen.take(10000).map { it.id }.reversed()
        val lesen = AtomicInteger()
        val ids = object : AbstractList<String>() {
            override val size get() = auswahl.size
            override fun get(index: Int): String { lesen.incrementAndGet(); return auswahl[index] }
        }
        fun q() = KartenAktionsQuelle(s, SpielKartenWerkzeug.TRUPPE_BEWEGEN, KartenOrt.Kante(ziel),
            truppenStart = KartenOrt.Kante(start), truppenIds = ids)
        val quelle = q()
        val neu = bereiteKartenAktionVor(quelle)
        assertTrue(neu.lager.isSuccess)
        assertNull(neu.bauteil); assertNull(neu.finanziert)
        val kosten = requireNotNull(neu.bewegung)
        assertEquals(Rohstoff.SCHWEROEL, kosten.typ.bewegungsRohstoff)
        assertEquals(10000, kosten.anzahl)
        assertEquals(BewegungsUntergrund.SEE, kosten.abschnitte.single().untergrund)
        assertEquals(1, kosten.gesamt)
        assertTrue(neu.hinweis.isEmpty())
        assertEquals(SpielEreignis.KriegsEinheitenBewegt(anna, auswahl, listOf(ziel)), neu.lager.getOrThrow())
        val vorher = lesen.get()
        repeat(1000) { assertEquals(quelle, q()); assertEquals(quelle.hashCode(), q().hashCode()) }
        assertEquals(vorher, lesen.get())
        gleich(referenz(quelle).first, neu.lager)
        assertTrue(s.karte!!.belegung.kriegseinheiten.all { it.position == start })
    }

    private class LeererApplier : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
    }

    private data class Ausgabe(val quelle: KartenAktionsQuelle, val tick: Int, val ergebnis: GepruefteKartenAktion?)

    @Test fun echteCompositionBleibtFreiUndSperrtAltePruefungenSofort() = runBlocking {
        val s = basis(vorrat = 100)
        val initial = quelle(s)
        val begonnen = CountDownLatch(1)
        val weiter = CountDownLatch(1)
        val scharf = java.util.concurrent.atomic.AtomicBoolean(false)
        val blockiert = java.util.concurrent.atomic.AtomicBoolean(false)
        val truppe = KriegsEinheitBelegung("alt", KriegsEinheitTyp.PANZER, anna,
            ort = KartenOrt.Kante(s.karte!!.gelaendefelder.first().position.kanten().first()))
        val liste = object : AbstractList<KriegsEinheitBelegung>() {
            override val size = 1
            override fun get(index: Int): KriegsEinheitBelegung {
                if (scharf.get() && blockiert.compareAndSet(false, true)) {
                    begonnen.countDown(); check(weiter.await(30, TimeUnit.SECONDS))
                }
                return truppe
            }
        }
        val alt = quelle(s.copy(karte = s.karte!!.copy(belegung = KartenBelegung(kriegseinheiten = liste))))
        scharf.set(true)
        val neu = quelle(s.copy(aktiverSpieler = bert, zugStatus = s.zugStatus!!.copy(spieler = bert)))
        val input = mutableStateOf(initial, referentialEqualityPolicy())
        var tick by mutableIntStateOf(0)
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(coroutineContext + clock)
        val runner = launch(clock) { recomposer.runRecomposeAndApplyChanges() }
        val frames = launch { while (isActive) {
            Snapshot.notifyObjectsInitialized(); Snapshot.sendApplyNotifications(); clock.sendFrame(System.nanoTime()); delay(1)
        } }
        val composition = Composition(LeererApplier(), recomposer)
        val ausgaben = Channel<Ausgabe>(Channel.UNLIMITED)
        suspend fun ausgabe(q: KartenAktionsQuelle, marker: Int, bereit: Boolean): Ausgabe = withTimeout(10000) {
            while (true) {
                val a = ausgaben.receive()
                if (a.quelle === q && a.tick == marker && (a.ergebnis != null) == bereit) return@withTimeout a
            }
            @Suppress("UNREACHABLE_CODE") error("Keine Ausgabe")
        }
        try {
            composition.setContent {
                val q = input.value
                val ergebnis = rememberKartenAktionsPruefung(q)
                val marker = tick
                SideEffect { ausgaben.trySend(Ausgabe(q, marker, ergebnis)) }
            }
            assertTrue(ausgabe(initial, 0, true).ergebnis!!.lager.isSuccess)
            input.value = alt
            assertNull(ausgabe(alt, 0, false).ergebnis)
            assertTrue(withContext(Dispatchers.IO) { begonnen.await(10, TimeUnit.SECONDS) })
            tick = 1
            assertNull(ausgabe(alt, 1, false).ergebnis)
            val alteJobs = requireNotNull(recomposer.effectCoroutineContext[Job]).children.toList()
            assertTrue(alteJobs.any { !it.isCompleted })
            input.value = neu
            assertNull(ausgabe(neu, 1, false).ergebnis)
            val frisch = ausgabe(neu, 1, true).ergebnis!!
            assertTrue(frisch.lager.isFailure); assertTrue(frisch.finanziert!!.isSuccess)
            assertEquals(1L, weiter.count)
            weiter.countDown()
            withTimeout(10000) { alteJobs.forEach { it.join() } }
            assertTrue(alteJobs.all { it.isCompleted && it.isCancelled })
            tick = 2
            assertTrue(frisch === ausgabe(neu, 2, true).ergebnis)
            val andererOrt = KartenAktionsQuelle(neu.zustand, neu.werkzeug,
                KartenOrt.Feld(neu.zustand.karte!!.gelaendefelder[1].position))
            input.value = andererOrt
            assertNull(ausgabe(andererOrt, 2, false).ergebnis)
            assertEquals(andererOrt.ziel, (ausgabe(andererOrt, 2, true).ergebnis!!.finanziert!!.getOrThrow()
                as SpielEreignis.NeutraleAnlageErrichtet).let { KartenOrt.Feld(it.feld) })
        } finally {
            weiter.countDown(); composition.dispose(); recomposer.close()
            runner.cancelAndJoin(); frames.cancelAndJoin(); ausgaben.close()
        }
    }
}
