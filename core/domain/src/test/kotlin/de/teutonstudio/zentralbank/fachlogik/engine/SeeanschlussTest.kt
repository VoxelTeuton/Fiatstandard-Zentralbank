package de.teutonstudio.zentralbank.fachlogik.engine

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.*
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe.bau
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe.start
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe.bruno
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe.ost
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class SeeanschlussTest {
    private val engine = StandardSpielEngine(false)
    @Test fun kostenBindungUndFreigabe() {
        val start = start(4, false)
        val leer = engine.anwenden(start, bau)
        assertTrue(leer.exceptionOrNull()?.message.orEmpty().contains("Frachter"))
        val mit = engine.anwenden(start, SpielAktion.FrachtschiffBauen(bruno, ost)).getOrThrow().zustand
        assertTrue(bau in engine.erlaubteAktionenVomTyp(mit, bruno, SpielAktion.EckGebaeudeBauen::class))
        val fertig = engine.anwenden(mit, bau).getOrThrow().zustand
        assertEquals(1, fertig.karte!!.belegung.seewege.size)
        assertEquals(mapOf(Rohstoff.BRETTER to 1, Rohstoff.ZIEGEL to 2), fertig.spieler.first().rohstoffe)
        assertTrue(FlottenAuswertung.freieFrachter(fertig, bruno).isEmpty())
        assertTrue(engine.pruefe(fertig, bau.copy(ecke = KartenEcke(8, 0))).isFailure)
        val trennung = engine.anwenden(fertig, SpielAktion.SeewegEntfernen(bruno, "frachter-1"))
        assertTrue(trennung.exceptionOrNull()?.message.orEmpty().contains("Reich teilen"))
    }

    @Test fun keineUmgehungVonBaugrundRichtungUndProfil() {
        val s = start(2)
        assertTrue(engine.pruefe(s, bau.copy(typ = EckGebaeudeTyp.BAHNHOF)).isFailure)
        assertTrue(engine.pruefe(s, bau.copy(typ = EckGebaeudeTyp.GROSSHAFEN)).isFailure)
        assertTrue(engine.pruefe(s, bau.copy(ecke = KartenEcke(-6, -4))).isFailure)
        assertTrue(engine.pruefe(s, bau.copy(seeanschluss = null)).isFailure)
        assertTrue(engine.pruefe(s, bau.copy(seeanschluss = bau.seeanschluss!!.copy(richtung = FrachtRichtung.B_NACH_A))).isSuccess)
        assertTrue(engine.pruefe(s.copy(regelprofilId = Regelprofil.MK2_ID, karte = s.karte!!.copy(gitterringe = false)), bau).isFailure)
        assertTrue(engine.pruefe(s.copy(karte = s.karte!!.copy(belegung = s.karte!!.belegung.copy(kanten = emptyList()))), bau).isSuccess)
    }

    @Test fun neueZuegeUndGespeicherteZuegeVerwendenDenJeweiligenHafenbedarf() {
        val basis = start(2)
        val karte = requireNotNull(basis.karte)
        val stand = basis.copy(zugStatus = ZugStatus(34, bruno, ZugPhase.Zug),
            karte = karte.copy(belegung = karte.belegung.copy(ecken = karte.belegung.ecken +
                EckBelegung(bau.ecke, EckGebaeudeTyp.GROSSHAFEN, bruno))))
        fun bedarf(beginn: SpielEreignis.ProzugBegonnen) =
            SpielRegelwerk.wendeAn(stand, beginn).getOrThrow().zugStatus!!.prozug.verwaltungsVerpflichtungen
                .mapNotNull { pflicht -> pflicht.bedarf[Rohstoff.SCHWEROEL]?.let { pflicht.id.ecke to it } }.toMap()
        assertEquals(mapOf(ost to 1, bau.ecke to 2), bedarf(SpielEreignis.ProzugBegonnen(34)))
        assertEquals(mapOf(ost to 2, bau.ecke to 5), bedarf(SpielEreignis.ProzugBegonnen(34, true, true)))
        val alt = Json.decodeFromString<SpielEreignis.ProzugBegonnen>("""{"zugId":34,"holzkette":true}""")
        assertEquals(mapOf(ost to 1, bau.ecke to 2), bedarf(alt))
    }

    @Test fun alleVierRingeUndFaktoren() {
        val hex = KartenHexagon(radius = 5)
        val karte = Spielkarte(id = "ring", name = "Ring", hexagon = hex, gitterringe = true,
            gelaendefelder = hex.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) },
            belegung = KartenBelegung(ecken = listOf(EckBelegung(ost, EckGebaeudeTyp.HAUPTBAHNHOF, bruno))))
        val werte = KartenAuswertung.anschlussStaerkenFuerSpieler(karte, bruno)
        val ringe = werte.entries.groupBy { ost.ring(it.key) }.toSortedMap()
        assertEquals(listOf(6,18,30,42), ringe.values.map { it.size })
        assertEquals(listOf(3,2,2,1), ringe.values.map { gruppe -> gruppe.map { it.value }.distinct().single() })
        assertEquals(24, KartenAuswertung.felderImEinzugsgebiet(karte, ost, 2).size)
        assertEquals(54, KartenAuswertung.felderImEinzugsgebiet(karte, ost, 3).size)
    }
}
