package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.netzwerk.WlanMehrspielerZustand
import de.teutonstudio.zentralbank.protokoll.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class WlanSpielUiProjektionTest {
    @Test fun gleicheGrosseKartenBehaltenIhreReferenzDurchDenEchtenHintergrundAdapter() = runBlocking {
        val hex = KartenHexagon(radius = 32)
        val beobachtung = BeobachtungsAuswertung.fuerSpieler(SpielZustand(spieler = spieler,
            karte = Spielkarte(id = "karte-gross", name = "Groß", hexagon = hex,
                gelaendefelder = hex.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) })), spieler[0].id)
        val wlanBasis = basis().let { it.copy(beobachtung = it.beobachtung!!.copy(beobachtung = beobachtung)) }
        val lesen = java.util.concurrent.atomic.AtomicInteger()
        val threads = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
        val karte = requireNotNull(beobachtung.karte)
        val gleicheKarte = karte.copy(felder = object : AbstractList<de.teutonstudio.zentralbank.fachlogik.beobachtung.TopologieFeldBeobachtung>() {
            override val size get() = karte.felder.size
            override fun get(index: Int): de.teutonstudio.zentralbank.fachlogik.beobachtung.TopologieFeldBeobachtung {
                lesen.incrementAndGet(); threads += Thread.currentThread().name
                return karte.felder[index]
            }
        })
        val aufrufer = Thread.currentThread().name
        val job = SupervisorJob()
        try {
            val wlan = MutableStateFlow(wlanBasis)
            val adapter = WlanSpielUiSitzung(CoroutineScope(job + Dispatchers.Default), wlan)
            val alt = withTimeout(10000) { adapter.zustand.first { it.beobachtung?.karte != null } }
            wlan.value = wlanBasis.copy(beobachtung = wlanBasis.beobachtung!!.copy(revision = 101,
                beobachtung = beobachtung.copy(karte = gleicheKarte)),
                erlaubteAktionen = wlanBasis.erlaubteAktionen!!.copy(revision = 101))
            val neu = withTimeout(10000) { adapter.zustand.first { it.revision == 101L } }
            assertSame(alt.beobachtung!!.karte, neu.beobachtung!!.karte)
            assertEquals(SpielUiReferenz(alt.beobachtung.karte!!), SpielUiReferenz(neu.beobachtung.karte!!))
            assertTrue(lesen.get() >= 6144)
            assertFalse("Inhaltsvergleich auf dem Aufrufer: $threads", aufrufer in threads)
            val geaendert = gleicheKarte.copy(name = "Neue Kartenbezeichnung")
            wlan.value = wlan.value.copy(beobachtung = wlan.value.beobachtung!!.copy(revision = 102,
                beobachtung = beobachtung.copy(karte = geaendert)),
                erlaubteAktionen = wlan.value.erlaubteAktionen!!.copy(revision = 102))
            val aktuell = withTimeout(10000) { adapter.zustand.first { it.revision == 102L } }
            assertSame(geaendert, aktuell.beobachtung!!.karte)
            assertNotEquals(SpielUiReferenz(alt.beobachtung.karte!!), SpielUiReferenz(aktuell.beobachtung.karte!!))
        } finally { job.cancelAndJoin() }
    }

    @Test fun kompakteStapelWerdenWiederverwendetUndNurMitPassenderRevisionUndSitzungGezeigt() {
        val quelle = basis()
        val stapel = listOf(BewegungsStapelDto("Großer Stapel", List(10000) { "e-$it" }))
        val wlan = quelle.copy(erlaubteAktionen = quelle.erlaubteAktionen!!.copy(bewegungsStapel = stapel))
        val projektion = WlanSpielUiProjektion()
        val zuerst = projektion.darstellen(wlan)
        assertEquals(stapel.single().einheitenIds, zuerst.bewegungsStapel!!.single().einheitenIds)
        val neu = wlan.copy(erlaubteAktionen = Json.decodeFromString<ErlaubteAktionenDto>(Json.encodeToString(wlan.erlaubteAktionen!!)))
        assertSame(zuerst.bewegungsStapel, projektion.darstellen(neu).bewegungsStapel)
        assertNull(projektion.darstellen(wlan.copy(erlaubteAktionen = wlan.erlaubteAktionen!!.copy(revision = 101))).bewegungsStapel)
        assertNull(projektion.darstellen(wlan.copy(sitzung = null)).bewegungsStapel)
        assertEquals(zuerst.bewegungsStapel, projektion.darstellen(wlan).bewegungsStapel)
        assertNull(projektion.darstellen(quelle).bewegungsStapel)
    }

    private val spieler = List(7) { Spieler(SpielerId("p$it"), "Spieler $it") }
    private fun basis(aktionen: List<SpielAktion> = listOf(SpielAktion.ZugBeenden)): WlanMehrspielerZustand {
        val beobachtung = BeobachtungsAuswertung.fuerSpieler(SpielZustand(spieler = spieler), spieler[0].id)
        return WlanMehrspielerZustand(
            sitzung = SpielSitzungDto(spielId = "7", spielerId = "p0", sessionToken = "test", revision = 1),
            beobachtung = SpielBeobachtungAntwortDto(spielId = "7", spieler = "p0", revision = 100, beobachtung = beobachtung),
            erlaubteAktionen = ErlaubteAktionenDto(spielId = "7", spieler = "p0", revision = 100,
                aktionen = aktionen.map { it.zuDto() }),
        )
    }

    @Test fun grosseAktionslisteWirdBeiArbeitsbereichsUpdatesUndGleichenNetzwerkDtosWiederverwendet() {
        val aktionen = List(10000) { SpielAktion.AnleiheFreiwilligZurueckkaufen(spieler[0].id, AnleiheId("a$it"), Geld.mark(it + 1L)) } +
            KartenHexagon(radius = 32).felder().map { SpielAktion.AnlageErrichten(spieler[0].id, it, FeldAnlage.Geschaeftsbank) }
        val wlan = basis(aktionen)
        val projektion = WlanSpielUiProjektion()
        val zuerst = projektion.darstellen(wlan)
        assertEquals(aktionen, zuerst.erlaubteAktionen)
        repeat(100) { revision ->
            val neu = projektion.darstellen(wlan.copy(arbeitsbereich = ArbeitsbereichAntwortDto(
                spielId = "7", spieler = "p0", revision = revision.toLong())))
            assertSame(zuerst.erlaubteAktionen, neu.erlaubteAktionen)
        }
        val dto = Json.decodeFromString<ErlaubteAktionenDto>(Json.encodeToString(wlan.erlaubteAktionen!!))
        assertNotSame(wlan.erlaubteAktionen.aktionen, dto.aktionen)
        val gleicherInhalt = projektion.darstellen(wlan.copy(erlaubteAktionen = dto))
        assertSame(zuerst.erlaubteAktionen, gleicherInhalt.erlaubteAktionen)
        val geaendert = SpielAktion.AnleiheFreiwilligZurueckkaufen(spieler[0].id, AnleiheId("a0"), Geld.mark(98765))
        val neueDtos = dto.copy(aktionen = listOf(geaendert.zuDto()) + dto.aktionen.drop(1))
        val neuerInhalt = projektion.darstellen(wlan.copy(erlaubteAktionen = neueDtos))
        assertEquals(listOf(geaendert) + aktionen.drop(1), neuerInhalt.erlaubteAktionen)
        assertEquals(aktionen.first(), zuerst.erlaubteAktionen.first())
    }

    @Test fun gemischteRevisionenSpielerUndSpieleGebenKeineUnpassendenAktionenFrei() {
        val wlan = basis()
        val projektion = WlanSpielUiProjektion()
        val antwort = wlan.erlaubteAktionen!!
        listOf(antwort.copy(revision = 99), antwort.copy(revision = 101),
            antwort.copy(spieler = "p1"), antwort.copy(spielId = "8")).forEach { unpassend ->
            val ui = projektion.darstellen(wlan.copy(erlaubteAktionen = unpassend))
            assertTrue(ui.erlaubteAktionen.isEmpty())
            assertEquals(100L, ui.revision)
            assertSame(wlan.beobachtung!!.beobachtung, ui.beobachtung)
            assertEquals(listOf(SpielAktion.ZugBeenden), projektion.darstellen(wlan).erlaubteAktionen)
        }
        listOf(wlan.copy(sitzung = null), wlan.copy(sitzung = wlan.sitzung!!.copy(spielerId = "p1")),
            wlan.copy(sitzung = wlan.sitzung.copy(spielId = "8")),
            wlan.copy(beobachtung = wlan.beobachtung!!.copy(spieler = "p1")),
            wlan.copy(beobachtung = wlan.beobachtung.copy(beobachtung = wlan.beobachtung.beobachtung.copy(betrachtenderSpieler = spieler[1].id))))
            .forEach { unpassend ->
                val ui = projektion.darstellen(unpassend)
                assertNull(ui.beobachtung)
                assertTrue(ui.erlaubteAktionen.isEmpty())
            }
        val getrennt = projektion.darstellen(WlanMehrspielerZustand(meldung = "Getrennt"))
        assertEquals(0L, getrennt.revision)
        assertEquals(VerbindungsZustand.VERBINDEN, getrennt.verbindung)
        val fehler = projektion.darstellen(wlan.copy(fehler = "Fehler"))
        assertEquals(VerbindungsZustand.FEHLER, fehler.verbindung)
        assertEquals("Fehler", fehler.meldung)
    }

    @Test fun echterUiAdapterVerarbeitetDenZustandsflussUndAktionswechsel() = runBlocking {
        val job = SupervisorJob()
        val scope = CoroutineScope(job + Dispatchers.Default)
        try {
            val wlan = MutableStateFlow(basis(List(10000) {
                SpielAktion.AnleiheFreiwilligZurueckkaufen(spieler[0].id, AnleiheId("a$it"), Geld.mark(it + 1L))
            }))
            val adapter = WlanSpielUiSitzung(scope, wlan)
            val zuerst = withTimeout(10000) { adapter.zustand.first { it.erlaubteAktionen.size == 10000 } }
            repeat(20) { revision ->
                val marker = "Update $revision"
                wlan.value = wlan.value.copy(meldung = marker, arbeitsbereich = ArbeitsbereichAntwortDto(
                    spielId = "7", spieler = "p0", revision = revision.toLong()))
                val neu = withTimeout(10000) { adapter.zustand.first { it.meldung == marker } }
                assertSame(zuerst.erlaubteAktionen, neu.erlaubteAktionen)
            }
            wlan.value = wlan.value.copy(erlaubteAktionen = wlan.value.erlaubteAktionen!!.copy(revision = 101))
            val unpassend = withTimeout(10000) { adapter.zustand.first { it.erlaubteAktionen.isEmpty() } }
            assertEquals(100L, unpassend.revision)
            wlan.value = wlan.value.copy(beobachtung = wlan.value.beobachtung!!.copy(revision = 101))
            val passend = withTimeout(10000) { adapter.zustand.first { it.revision == 101L } }
            assertEquals(zuerst.erlaubteAktionen, passend.erlaubteAktionen)
        } finally { job.cancelAndJoin() }
    }
}
