package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class KartenSpielModellVorbereitungTest {
    private val anna = SpielerId("anna")
    private val bert = SpielerId("bert")
    private fun karte(radius: Int = 3): Spielkarte {
        val hex = KartenHexagon(radius = radius)
        return Spielkarte(id = "lokales-modell", name = "Lokales Modell", hexagon = hex,
            gelaendefelder = hex.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) })
    }
    private fun quelle(k: Spielkarte, ort: KartenOrt? = null, route: Set<KartenKante> = emptySet()) =
        KartenModellQuelle(k, listOf(anna, bert), ort, route, emptySet())

    @Test fun bankstufeFolgtLaufzeitAufLokalerUndWlanKarte() {
        val basis = karte()
        val feld = basis.hexagon.felder().first()
        val karte = basis.copy(belegung = KartenBelegung(felder = listOf(FeldBelegung(feld, FeldAnlage.Geschaeftsbank))))
        val id = AnleiheId("bank")
        val anleihe = Anleihe(id, anna, Geld.mark(10), 200, 3, emissionsRunde = 1)
        val start = SpielZustand(
            spieler = listOf(Spieler(anna, "Anna"), Spieler(bert, "Bert")),
            karte = karte, anleihen = mapOf(id to anleihe), bankAnleihen = listOf(id),
            bankUndOffshoreRegelnAktiv = true, anleiheBankstandorte = mapOf(id to feld), rundenzähler = 1,
        )
        val zustaende = (1..5).map { start.copy(rundenzähler = it) } +
            start.copy(anleihen = emptyMap(), bankAnleihen = emptyList(), anleiheBankstandorte = emptyMap())
        val erwartet = listOf(3, 3, 2, 1, 1, 0)
        zustaende.zip(erwartet).forEach { (zustand, stufe) ->
            val lokal = karte.zu3DModell(festeBankBestaende = zustand.bankBestaendeNachStandort())
                .feldObjekte.single().typ
            val beobachtung = BeobachtungsAuswertung.fuerSpieler(zustand, bert)
            val remote = requireNotNull(beobachtung.karte)
                .zu3DModell(festeBankBestaende = beobachtung.bankBestaendeNachStandort()).feldObjekte.single().typ
            assertEquals(stufe, lokal.bankStufe)
            assertEquals(lokal.bankStufe, remote.bankStufe)
            assertEquals(lokal.modellAsset, remote.modellAsset)
        }
    }

    @Test fun anleihebestandAktualisiertDieGeschaeftsbankenOhneKartenaenderung() = runBlocking {
        val basis = karte()
        val zentrum = basis.hexagon.zentrum
        val felder = basis.hexagon.felder().filter { zentrum in it.ecken() }.take(3)
        val karte = basis.copy(belegung = KartenBelegung(
            ecken = listOf(EckBelegung(zentrum, EckGebaeudeTyp.HAUPTBAHNHOF, anna)),
            felder = felder.mapIndexed { index, feld ->
                FeldBelegung(feld, FeldAnlage.Geschaeftsbank,
                    if (index == 2) AnlagenZustand.ZERSTOERT else AnlagenZustand.AKTIV)
            }.reversed(),
        ))
        val anleihen = List(6) { Anleihe(AnleiheId("a-$it"), anna, Geld.mark(100), 500, 2) }.toMutableList()
        anleihen[0] = anleihen[0].copy(zinsbetrag = Geld.cent(751))
        anleihen[2] = anleihen[2].copy(emissionsRunde = 1, faelligkeitsRunde = 4)
        anleihen[3] = anleihen[3].copy(faelligkeitsRunde = 1)
        anleihen[4] = anleihen[4].copy(nennwert = Geld.mark(50))
        val zustand = SpielZustand(
            spieler = listOf(Spieler(anna, "Anna"), Spieler(bert, "Bert", anleihen = listOf(anleihen.last().id))),
            karte = karte,
            anleihen = anleihen.associateBy(Anleihe::id),
            bankAnleihen = anleihen.dropLast(1).map(Anleihe::id).reversed(),
            rundenzähler = 1,
        )
        val ohneBestand = bereiteKartenSpielModellVor(quelle(karte), null)
        val quelleMitBestand = KartenModellQuelle(karte, listOf(anna, bert), null, emptySet(), emptySet(),
            zustand.bankZinsenJeAnleihe())
        val mitBestand = bereiteKartenSpielModellVor(quelleMitBestand, ohneBestand)
        val lokal = requireNotNull(mitBestand.modell)
        assertTrue(mitBestand.neuBerechnet)
        assertSame(ohneBestand.modell?.auflagen, lokal.auflagen)
        assertEquals(listOf(1, 3, 4), lokal.feldObjekte.map { it.typ.bankStufe }.sorted())
        assertEquals(listOf(GeschaeftsbankBestand.LEER, GeschaeftsbankBestand(2, Geld.mark(5)),
            GeschaeftsbankBestand(3, Geld.cent(1001))), lokal.feldObjekte.map { it.typ.bankBestand }.sortedBy { it.anleihen })
        assertEquals(setOf(
            SpielbrettModellAsset.GESCHAEFTSBANK,
            SpielbrettModellAsset.GESCHAEFTSBANK_ZWEI_ANLEIHEN,
            SpielbrettModellAsset.GESCHAEFTSBANK_VIELE_ANLEIHEN,
        ), lokal.feldObjekte.map { it.typ.modellAsset }.toSet())
        val beobachtung = BeobachtungsAuswertung.fuerSpieler(zustand, bert)
        val remote = requireNotNull(beobachtung.karte)
            .zu3DModell(bankZinsenJeAnleihe = beobachtung.bankZinsenJeAnleihe())
        assertEquals(lokal.feldObjekte.associate { it.position to it.typ.modellAsset },
            remote.feldObjekte.associate { it.position to it.typ.modellAsset })
        assertEquals(lokal.feldObjekte.associate { it.position to it.typ.bankBestand },
            remote.feldObjekte.associate { it.position to it.typ.bankBestand })
        val folgequelle = KartenModellQuelle(karte, listOf(anna, bert), null, emptySet(), emptySet(),
            zustand.copy(rundenzähler = 2).bankZinsenJeAnleihe())
        val folge = bereiteKartenSpielModellVor(folgequelle, mitBestand)
        assertTrue(folge.neuBerechnet)
        assertEquals(Geld.cent(1501), folge.modell!!.feldObjekte.single { it.typ.bankBestand.anleihen == 3 }.typ.bankBestand.rundenzinsen)
        val nachRueckkauf = bereiteKartenSpielModellVor(quelle(karte), mitBestand)
        assertEquals(ohneBestand.modell, nachRueckkauf.modell)
    }

    @Test fun grosseKarteMitZwanzigtausendTruppenWirdNurAufDemWorkerZugeordnet() = runBlocking {
        val basis = karte(32)
        val kanten = basis.gelaendefelder.flatMap { it.position.kanten() }.distinct()
        val truppen = List(20000) { KriegsEinheitBelegung("e-$it", KriegsEinheitTyp.PANZER,
            if (it % 2 == 0) anna else bert, ort = KartenOrt.Kante(kanten[it % 1000])) }
        val roh = basis.copy(belegung = KartenBelegung(kriegseinheiten = truppen))
        val lesen = AtomicInteger()
        val threads = ConcurrentHashMap.newKeySet<String>()
        val verfolgt = roh.copy(gelaendefelder = object : AbstractList<GelaendeFeld>() {
            override val size get() = roh.gelaendefelder.size
            override fun get(index: Int): GelaendeFeld {
                lesen.incrementAndGet(); threads += Thread.currentThread().name
                return roh.gelaendefelder[index]
            }
        })
        lesen.set(0); threads.clear()
        val aufrufer = Thread.currentThread().name
        val q = quelle(verfolgt)
        val ergebnis = bereiteKartenSpielModellVor(q, null)
        assertTrue(ergebnis.istAktuell(q))
        assertTrue(ergebnis.neuBerechnet)
        assertTrue(lesen.get() >= 6144)
        assertFalse(aufrufer in threads)
        val vorSchluesseln = lesen.get()
        repeat(1000) {
            val neu = quelle(verfolgt)
            assertEquals(q, neu); assertEquals(q.hashCode(), neu.hashCode())
            assertTrue(ergebnis.istAktuell(neu))
        }
        assertEquals(vorSchluesseln, lesen.get())
        assertEquals(roh.zu3DModell(spielerReihenfolge = listOf(anna, bert)), ergebnis.modell)
        assertEquals(20000, ergebnis.modell!!.kantenObjekte.sumOf { it.objektIds.size })
        println("LOKALES_MODELL felder=6144 truppen=20000 worker_lesezugriffe=$vorSchluesseln ui_schluessel_lesezugriffe=0")
    }

    @Test fun truppenbewegungBehaeltGelaendeListenUndVerlegtDerenVergleicheAufDenWorker() = runBlocking {
        val basis = karte(32)
        val kanten = basis.gelaendefelder.flatMap { it.position.kanten() }.distinct()
        val truppen = List(20000) { KriegsEinheitBelegung("e-$it", KriegsEinheitTyp.PANZER,
            if (it % 2 == 0) anna else bert, ort = KartenOrt.Kante(kanten[it % 1000])) }
        val start = basis.copy(belegung = KartenBelegung(kriegseinheiten = truppen))
        val initial = bereiteKartenSpielModellVor(quelle(start), null)
        val erstesModell = requireNotNull(initial.modell)
        val lesen = AtomicInteger()
        val threads = ConcurrentHashMap.newKeySet<String>()
        val verfolgt = object : AbstractList<DreieckAuflage>() {
            override val size get() = erstesModell.auflagen.size
            override fun get(index: Int): DreieckAuflage {
                lesen.incrementAndGet(); threads += Thread.currentThread().name
                return erstesModell.auflagen[index]
            }
        }
        val altesModell = erstesModell.copy(auflagen = verfolgt)
        val alt = VorbereitetesKartenModell(initial.quelle, altesModell)
        lesen.set(0); threads.clear()
        val bewegt = start.copy(belegung = start.belegung.copy(kriegseinheiten = truppen.dropLast(1) +
            truppen.last().copy(ort = KartenOrt.Kante(kanten[1001]))))
        val aufrufer = Thread.currentThread().name
        val frisch = bereiteKartenSpielModellVor(quelle(bewegt), alt)
        val modell = requireNotNull(frisch.modell)
        assertTrue(frisch.istAktuell(frisch.quelle))
        assertTrue(altesModell.auflagen === modell.auflagen)
        assertTrue(altesModell.eckObjekte === modell.eckObjekte)
        assertTrue(altesModell.feldObjekte === modell.feldObjekte)
        assertFalse(altesModell.kantenObjekte === modell.kantenObjekte)
        assertTrue(lesen.get() >= 6144)
        assertFalse(aufrufer in threads)
        val vorRenderer = lesen.get()
        val referenz = bewegt.zu3DModell(spielerReihenfolge = listOf(anna, bert))
        repeat(1000) { assertEquals(altesModell.auflagen, referenz.auflagen) }
        val vorherRendererLesen = lesen.get() - vorRenderer
        assertEquals(6144000, vorherRendererLesen)
        val vorNeuenSchluesseln = lesen.get()
        repeat(1000) {
            assertEquals(altesModell.auflagen, modell.auflagen)
            assertEquals(altesModell.eckObjekte, modell.eckObjekte)
            assertEquals(altesModell.feldObjekte, modell.feldObjekte)
        }
        assertEquals(vorNeuenSchluesseln, lesen.get())
        assertEquals(referenz, modell)
        assertEquals(20000, modell.kantenObjekte.sumOf { it.objektIds.size })
        assertEquals(1, modell.kantenObjekte.count { it.position == kanten[1001] && "e-19999" in it.objektIds })
        println("LOKALE_MODELLTEILE felder=6144 truppen=20000 worker_lesezugriffe=$vorRenderer renderer_schluessel=3000 vorher_feldzugriffe=$vorherRendererLesen nachher_feldzugriffe=0")
    }

    @Test fun farbenAuswahlRoutenUndGleicheSnapshotsBehaltenDieVollstaendigeZuordnung() = runBlocking {
        val k = karte()
        val kanten = k.gelaendefelder.flatMap { it.position.kanten() }.distinct()
        val mitTruppe = k.copy(belegung = KartenBelegung(kriegseinheiten = listOf(
            KriegsEinheitBelegung("e", KriegsEinheitTyp.PANZER, anna, ort = KartenOrt.Kante(kanten.first())))))
        val initial = bereiteKartenSpielModellVor(quelle(mitTruppe), null)
        val neuerMarker = quelle(mitTruppe, KartenOrt.Kante(kanten.first()), kanten.take(2).toSet())
        assertFalse(initial.istAktuell(neuerMarker))
        assertTrue(initial.eingabenAktuell(neuerMarker))
        assertFalse(initial.eingabenAktuell(quelle(mitTruppe.copy(name = "Andere Quelle"))))
        assertFalse(VorbereitetesKartenModell(initial.quelle, initial.modell, fehler = "Testfehler").eingabenAktuell(initial.quelle))
        val gleich = bereiteKartenSpielModellVor(quelle(mitTruppe.copy()), initial)
        assertFalse(gleich.neuBerechnet)
        assertTrue(initial.modell === gleich.modell)
        for (ort in listOf(null, KartenOrt.Feld(k.gelaendefelder.first().position),
            KartenOrt.Ecke(kanten.first().anfang), KartenOrt.Kante(kanten.first()))) {
            for (spieler in listOf(listOf(anna, bert), listOf(bert, anna))) {
                val route = kanten.take(2).toSet()
                val q = KartenModellQuelle(mitTruppe, spieler, ort, route, emptySet())
                val neu = bereiteKartenSpielModellVor(q, initial)
                assertEquals(mitTruppe.zu3DModell(spielerReihenfolge = spieler, hervorhebung = ort,
                    routenHervorhebung = route), neu.modell)
                assertTrue(neu.istAktuell(q))
                for (raster in listOf(false, true)) {
                    val direkt = mitTruppe.zu3DModell(zeigeBearbeitungsRaster = raster,
                        spielerReihenfolge = spieler, hervorhebung = ort, routenHervorhebung = route)
                    val geteilt = mitTruppe.zu3DModell(zeigeBearbeitungsRaster = raster,
                        spielerReihenfolge = spieler, hervorhebung = ort, routenHervorhebung = route,
                        vorherigesModell = initial.modell)
                    assertEquals(direkt, geteilt)
                }
            }
        }
        val metadaten = bereiteKartenSpielModellVor(quelle(mitTruppe.copy(name = "Neuer Titel")), initial)
        assertTrue(metadaten.neuBerechnet)
        assertTrue(initial.modell === metadaten.modell)
    }

    private data class Ausgabe(val marker: Int, val quelle: KartenModellQuelle, val ergebnis: VorbereitetesKartenModell?)
    private class LeererApplier : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
    }

    @Test fun echteCompositionBleibtBeiBlockierterAlterAufbereitungAktivUndVerwirftSpaetesErgebnis() = runBlocking {
        val roh = karte()
        val begonnen = CountDownLatch(1)
        val weiter = CountDownLatch(1)
        val scharf = AtomicBoolean(false)
        val erstes = AtomicBoolean(true)
        val langsam = roh.copy(name = "Verzögert", gelaendefelder = object : AbstractList<GelaendeFeld>() {
            override val size get() = roh.gelaendefelder.size
            override fun get(index: Int): GelaendeFeld {
                if (scharf.get() && erstes.compareAndSet(true, false)) {
                    begonnen.countDown(); check(weiter.await(30, TimeUnit.SECONDS))
                }
                return roh.gelaendefelder[index]
            }
        })
        val ersteQuelle = quelle(roh)
        val alt = quelle(langsam)
        val neu = quelle(roh.copy(name = "Frisch", gelaendefelder = roh.gelaendefelder.map { it.copy(gelaende = GelaendeTyp.WALD) }))
        val input = mutableStateOf(ersteQuelle, referentialEqualityPolicy())
        var marker by mutableIntStateOf(0)
        val clock = BroadcastFrameClock()
        val recomposer = Recomposer(coroutineContext + clock)
        val runner = launch(clock) { recomposer.runRecomposeAndApplyChanges() }
        val frames = launch { while (isActive) {
            Snapshot.notifyObjectsInitialized(); Snapshot.sendApplyNotifications(); clock.sendFrame(System.nanoTime()); delay(1)
        } }
        val composition = Composition(LeererApplier(), recomposer)
        val ausgaben = Channel<Ausgabe>(Channel.UNLIMITED)
        var zuletzt: Ausgabe? = null
        suspend fun ausgabe(q: KartenModellQuelle, tick: Int, bereit: Boolean): Ausgabe = withTimeout(10000) {
            while (true) {
                val a = ausgaben.receive()
                if (a.quelle === q && a.marker == tick && (a.ergebnis?.istAktuell(q) == true) == bereit) return@withTimeout a
            }
            @Suppress("UNREACHABLE_CODE") error("Keine Ausgabe")
        }
        try {
            composition.setContent {
                val q = input.value
                val ergebnis = rememberKartenSpielModell(q).value
                val tick = marker
                SideEffect { Ausgabe(tick, q, ergebnis).also { zuletzt = it; ausgaben.trySend(it) } }
            }
            val initial = ausgabe(ersteQuelle, 0, true)
            scharf.set(true)
            input.value = alt
            assertTrue(withContext(Dispatchers.IO) { begonnen.await(10, TimeUnit.SECONDS) })
            marker = 1
            val waehrenddessen = ausgabe(alt, 1, false)
            assertTrue(initial.ergebnis!!.modell === waehrenddessen.ergebnis!!.modell)
            assertFalse(waehrenddessen.ergebnis.eingabenAktuell(alt))
            val alteJobs = requireNotNull(recomposer.effectCoroutineContext[Job]).children.toList()
            assertTrue(alteJobs.isNotEmpty())
            assertTrue(alteJobs.any { !it.isCompleted })
            input.value = neu
            val frisch = ausgabe(neu, 1, true)
            assertEquals(1L, weiter.count)
            assertEquals(neu.karte.zu3DModell(spielerReihenfolge = neu.spieler), frisch.ergebnis!!.modell)
            weiter.countDown()
            withTimeout(10000) { alteJobs.forEach { it.join() } }
            assertTrue(alteJobs.all { it.isCompleted && it.isCancelled })
            marker = 2
            val nachFreigabe = ausgabe(neu, 2, true)
            assertTrue(frisch.ergebnis === nachFreigabe.ergebnis)
            assertTrue(zuletzt!!.quelle === neu)
        } finally {
            weiter.countDown(); composition.dispose(); recomposer.close()
            runner.cancelAndJoin(); frames.cancelAndJoin(); ausgaben.close()
        }
    }
}
