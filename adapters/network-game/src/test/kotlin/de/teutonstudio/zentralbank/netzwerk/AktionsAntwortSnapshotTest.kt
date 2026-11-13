package de.teutonstudio.zentralbank.netzwerk

import de.teutonstudio.zentralbank.adapter.json.ArbeitsspeicherSpielAblage
import de.teutonstudio.zentralbank.anwendung.*
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.protokoll.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AktionsAntwortSnapshotTest {
    @Test fun revisionUndAktionenStammenAusEinemLadevorgangAuchBeiZeitgleicherAenderung() = runBlocking {
        val spieler = List(7) { Spieler(SpielerId("p$it"), "Spieler $it") }
        val vorher = GespeichertesSpiel(7, SpielZustand(spieler = spieler, rundenzähler = 1,
            zugStatus = ZugStatus(1, spieler[0].id, ZugPhase.Epizug,
                ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true))),
            ereignisse = List(50000) { SpielEreignis.WarenkorbGeaendert(mapOf(Rohstoff.HOLZ to (it % 10 + 1))) })
        val nachher = vorher.copy(startzustand = vorher.startzustand.copy(aktiverSpieler = spieler[1].id,
            zugStatus = ZugStatus(2, spieler[1].id, ZugPhase.Epizug,
                ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true))), planungsRevision = 1)
        val basis = ArbeitsspeicherSpielAblage()
        basis.spielSpeichern(vorher)
        var ladeAnzahl = 0
        var wechseln = false
        val ablage = object : SpielAblage by basis {
            override suspend fun spielLaden(id: Long): GespeichertesSpiel? {
                ladeAnzahl++
                val gelesen = basis.spielLaden(id)
                if (wechseln) { wechseln = false; basis.spielSpeichern(nachher) }
                return gelesen
            }
        }
        val dienst = SpielNetzwerkDienst(ablage)
        val sitzung = dienst.beitreten(7, SpielBeitretenAnfrageDto(spielerName = spieler[0].name))
        val alteAktionen = vorher.sitzung().erlaubteAktionen(spieler[0].id).map { it.zuDto() }
        val neueAktionen = nachher.sitzung().erlaubteAktionen(spieler[0].id).map { it.zuDto() }
        assertNotEquals(alteAktionen, neueAktionen)
        ladeAnzahl = 0
        wechseln = true
        val antwort = dienst.erlaubteAktionen(7, sitzung.sessionToken)
        assertEquals(1, ladeAnzahl)
        assertEquals(vorher.revision, antwort.revision)
        assertEquals(alteAktionen, antwort.aktionen)
        ladeAnzahl = 0
        val neu = dienst.erlaubteAktionen(7, sitzung.sessionToken)
        assertEquals(1, ladeAnzahl)
        assertEquals(nachher.revision, neu.revision)
        assertEquals(neueAktionen, neu.aktionen)
    }
}
