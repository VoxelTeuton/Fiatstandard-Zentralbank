package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.lang.management.ManagementFactory
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class BotHandelsAntwortenLastTest {
    private val spieler = List(7) { i -> Spieler(SpielerId("p$i"), "Spieler $i",
        steuerung = if (i == 0) SpielerSteuerung.BOT else SpielerSteuerung.MENSCH) }
    private fun angebot(n: Long, empfaenger: SpielerId? = null) = HandelsAngebot(HandelsAngebotId(n),
        spieler[0].id, empfaenger, erstelltInZug = 1, erstelltInRunde = 1)

    private fun referenz(q: BotAntwortQuelle): List<BotHandelsAntwort> {
        val bots = q.spieler.filter { it.steuerung == SpielerSteuerung.BOT }.map { it.id }.toSet()
        val menschen = q.spieler.filter { it.steuerung == SpielerSteuerung.MENSCH && it.id !in q.ausgeschiedene }
        return buildList {
            for (a in q.angebote) if (a.status == HandelsAngebotStatus.OFFEN && a.anbieter in bots) {
                for (m in menschen) if (a.empfaenger == null || a.empfaenger == m.id) add(BotHandelsAntwort(a, m))
            }
        }
    }

    @Test fun gezielteUndOffeneAngeboteBehaltenAlleEmpfaengerInQuellreihenfolge() = runBlocking {
        val angebote = HandelsAngebotStatus.entries.flatMapIndexed { index, status ->
            listOf(angebot(index * 4L + 1).copy(status = status),
                angebot(index * 4L + 2, spieler[3].id).copy(status = status),
                angebot(index * 4L + 3, spieler[0].id).copy(status = status),
                angebot(index * 4L + 4).copy(anbieter = spieler[2].id, status = status))
        } + List(257) { index ->
            val empfaenger = when (val ziel = (index / 5) % 9) {
                0 -> null
                8 -> SpielerId("unbekannt")
                else -> spieler[ziel - 1].id
            }
            angebot(index + 100L, empfaenger).copy(status = HandelsAngebotStatus.entries[index % 5],
                anbieter = if (index % 11 == 0) spieler[2].id else spieler[0].id)
        }
        for (aus in listOf(emptySet(), setOf(spieler[3].id), setOf(spieler[0].id), spieler.map { it.id }.toSet())) {
            for (personen in listOf(spieler, spieler.reversed(), spieler.map { it.copy(steuerung = SpielerSteuerung.MENSCH) })) {
                val q = BotAntwortQuelle(personen, aus, angebote)
                val neu = botHandelsAntworten(q)
                assertEquals(referenz(q), neu)
                assertThrows(IndexOutOfBoundsException::class.java) { neu[-1] }
                assertThrows(IndexOutOfBoundsException::class.java) { neu[neu.size] }
            }
        }
        val alt = BotAntwortQuelle(spieler, emptySet(), listOf(angebot(1)))
        val neu = BotAntwortQuelle(spieler.map { if (it.id == spieler[1].id) it.copy(name = "Neuer Name") else it },
            setOf(spieler[2].id), listOf(angebot(2, spieler[1].id)))
        assertEquals(6, botHandelsAntworten(alt).size)
        assertEquals(listOf(BotHandelsAntwort(neu.angebote.single(), neu.spieler[1])), botHandelsAntworten(neu))
    }

    @Test fun hunderttausendAngeboteWerdenAbseitsDesAufrufersNurEinmalGelesen() = runBlocking {
        val aufrufer = Thread.currentThread().name
        val threads = ConcurrentHashMap.newKeySet<String>()
        val gelesen = AtomicInteger()
        val roh = List(100000) { angebot(it + 1L) }
        val quelle = object : AbstractList<HandelsAngebot>() {
            override val size get() = roh.size
            override fun get(index: Int): HandelsAngebot {
                threads += Thread.currentThread().name
                gelesen.incrementAndGet()
                return roh[index]
            }
        }
        val q = BotAntwortQuelle(spieler, emptySet(), quelle)
        val antworten = botHandelsAntworten(q)
        assertEquals(100000, gelesen.get())
        assertFalse(aufrufer in threads)
        assertTrue(threads.isNotEmpty())
        assertEquals(600000, antworten.size)
        for (index in listOf(0, 1, 5, 6, 299999, 599998, 599999)) {
            assertSame(roh[index / 6], antworten[index].angebot)
            assertSame(spieler[index % 6 + 1], antworten[index].mensch)
        }
        assertEquals(100000, gelesen.get())
        withContext(Dispatchers.Default) {
            val mx = ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean
            fun bytes(): Long? = mx?.takeIf { it.isThreadAllocatedMemorySupported && it.isThreadAllocatedMemoryEnabled }
                ?.getThreadAllocatedBytes(Thread.currentThread().id)?.takeIf { it >= 0 }
            val m = BotAntwortQuelle(spieler, emptySet(), roh)
            val vorAlt = bytes()
            val alt = referenz(m)
            val altBytes = vorAlt?.let { bytes()?.minus(it) }
            val vorNeu = bytes()
            val neu = botHandelsAntworten(m)
            val neuBytes = vorNeu?.let { bytes()?.minus(it) }
            assertEquals(alt.size, neu.size)
            assertEquals(alt.last(), neu.last())
            if (altBytes != null && neuBytes != null) assertTrue("$altBytes / $neuBytes", neuBytes < altBytes * .75)
            println("BOT_ANTWORTEN angebote=100000 zeilen=${neu.size} vorher_bytes=$altBytes nachher_bytes=$neuBytes")
        }
    }

    @Test fun auftragsschluesselVergleichenKeineGrosseAngebotsliste() {
        val lesen = AtomicInteger()
        val angebote = object : AbstractList<HandelsAngebot>() {
            override val size = 100000
            override fun get(index: Int): HandelsAngebot { lesen.incrementAndGet(); return angebot(index + 1L) }
        }
        val aus = emptySet<SpielerId>()
        val a = BotAntwortQuelle(spieler, aus, angebote)
        val b = BotAntwortQuelle(spieler, aus, angebote)
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertNotEquals(a, BotAntwortQuelle(spieler, aus, listOf(angebot(1))))
        assertNotEquals(a, BotAntwortQuelle(spieler.toMutableList(), aus, angebote))
        assertEquals(0, lesen.get())
    }

    @Test fun blockierteAlteAufbereitungVerhindertNeuenAuftragNichtUndLaesstSichAbbrechen() = runBlocking {
        val begonnen = CountDownLatch(1)
        val weiter = CountDownLatch(1)
        val lesen = AtomicInteger()
        val alt = object : AbstractList<HandelsAngebot>() {
            override val size = 100000
            override fun get(index: Int): HandelsAngebot {
                lesen.incrementAndGet()
                begonnen.countDown()
                check(weiter.await(10, TimeUnit.SECONDS))
                return angebot(index + 1L)
            }
        }
        val job = async(Dispatchers.Default) { botHandelsAntworten(BotAntwortQuelle(spieler, emptySet(), alt)) }
        try {
            assertTrue(begonnen.await(5, TimeUnit.SECONDS))
            val neu = withTimeout(5000) { botHandelsAntworten(BotAntwortQuelle(spieler, emptySet(), listOf(angebot(100001)))) }
            assertEquals(100001L, neu.first().angebot.id.wert)
            assertTrue(job.isActive)
            job.cancel()
            weiter.countDown()
            job.join()
            assertTrue(job.isCancelled)
            assertEquals(1, lesen.get())
        } finally { weiter.countDown(); job.cancelAndJoin() }
    }
}
