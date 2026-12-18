package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.auswertung.ZugAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerSteuerung
import de.teutonstudio.zentralbank.fachlogik.modell.HandelsAngebotStatus
import de.teutonstudio.zentralbank.fachlogik.auswertung.RundenAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.fachlogik.modell.ZugStatus
import de.teutonstudio.zentralbank.fachlogik.modell.fortschreibenBis

internal object PartieRegelwerk {
    fun spielerAusscheiden(
        zustand: SpielZustand,
        ereignis: SpielEreignis.SpielerAusgeschieden,
    ): SpielZustand {
        require(zustand.ergebnis == null) { "Die Partie ist bereits beendet." }
        require(ereignis.spieler in zustand.spieler.map { it.id }) {
            "Unbekannter Spieler: ${ereignis.spieler.wert}."
        }
        require(ereignis.spieler !in zustand.ausgeschiedeneSpieler) {
            "Der Spieler ist bereits ausgeschieden."
        }
        val ausgeschieden = zustand.ausgeschiedeneSpieler + ereignis.spieler
        val warAktiv = zustand.aktiverSpieler == ereignis.spieler
        val naechster = if (warAktiv) {
            ZugAuswertung.naechsterSpieler(zustand.copy(ausgeschiedeneSpieler = ausgeschieden), ereignis.spieler)?.id
        } else {
            zustand.aktiverSpieler
        }
        val aktuellerIndex = zustand.spieler.indexOfFirst { it.id == ereignis.spieler }
        val naechsterIndex = naechster?.let { id -> zustand.spieler.indexOfFirst { it.id == id } }
        val neueRunde = if (warAktiv && naechsterIndex != null && naechsterIndex <= aktuellerIndex) {
            zustand.rundenzähler + 1
        } else {
            zustand.rundenzähler
        }
        val neueZugId = (zustand.zugStatus?.zugId ?: 0L) + if (warAktiv) 1L else 0L
        val neueKarte = zustand.karte?.let { karte ->
            karte.copy(
                belegung = karte.belegung.copy(
                    ecken = karte.belegung.ecken.filterNot { it.besitzer == ereignis.spieler },
                    kanten = karte.belegung.kanten.map { handelslinie ->
                        if (handelslinie.erbautVon == ereignis.spieler) {
                            handelslinie.copy(erbautVon = null)
                        } else {
                            handelslinie
                        }
                    },
                    kriegseinheiten = karte.belegung.kriegseinheiten.filterNot {
                        it.besitzer == ereignis.spieler
                    },
                ),
            )
        }
        val neueKonflikte = zustand.konflikte.mapNotNull { krieg ->
            if (ereignis.spieler !in krieg.teilnehmer) return@mapNotNull krieg
            val aggressoren = krieg.aggressoren - ereignis.spieler
            val verteidiger = krieg.verteidiger - ereignis.spieler
            if (aggressoren.isEmpty() || verteidiger.isEmpty()) null else krieg.copy(
                aggressoren = aggressoren,
                verteidiger = verteidiger,
                kapitulationen = krieg.kapitulationen + ereignis.spieler,
            )
        }.toSet()
        return zustand.copy(
            karte = neueKarte,
            konflikte = neueKonflikte,
            belagerungen = zustand.belagerungen.filterNot {
                it.verteidiger == ereignis.spieler || ereignis.spieler in it.beteiligteBelagerer
            },
            ausgeschiedeneSpieler = ausgeschieden,
            ausscheidensReihenfolge = zustand.ausscheidensReihenfolge + ereignis.spieler,
            aktiverSpieler = naechster,
            rundenzähler = neueRunde,
            aussenhandelsHistorie = zustand.aussenhandelsHistorie.fortschreibenBis(neueRunde),
            zugStatus = if (warAktiv) {
                naechster?.let { spieler -> ZugStatus(neueZugId, spieler, if (zustand.einzelzug) ZugPhase.Zug else ZugPhase.Prozug) }
            } else {
                zustand.zugStatus
            },
        )
    }

    fun alleinWeiterspielen(stand: SpielZustand, gleitendeInflation: Boolean): SpielZustand {
        val sieger = requireNotNull(stand.ergebnis?.gewinner) { "Die Partie hat keinen Sieger." }
        require(stand.spieler.singleOrNull { it.id !in stand.ausgeschiedeneSpieler }?.id == sieger)
        // Hat der Sieger in der Schlussrunde schon gespielt, beginnt seine nächste Runde.
        val sitz = stand.spieler.indexOfFirst { it.id == sieger }
        val gespielt = stand.preisHistorie.any {
            it.zeitpunkt.runde == stand.rundenzähler && it.zeitpunkt.spielerSitz == sitz
        }
        val runde = if (gespielt) Math.incrementExact(stand.rundenzähler) else stand.rundenzähler
        val zugId = Math.incrementExact(maxOf(
            stand.preisHistorie.maxOfOrNull { it.zeitpunkt.zugId } ?: 0L,
            stand.handelsbelege.maxOfOrNull { it.zug } ?: 0L,
            (stand.rundenzähler.toLong() + 1) * stand.spieler.size,
        ))
        fun status(alt: HandelsAngebotStatus) =
            if (alt == HandelsAngebotStatus.OFFEN) HandelsAngebotStatus.ABGELAUFEN else alt
        val neu = stand.copy(
            alleinspiel = true, ergebnis = null, aktiverSpieler = sieger, rundenzähler = runde,
            zugStatus = ZugStatus(zugId, sieger, if (stand.einzelzug) ZugPhase.Zug else ZugPhase.Prozug),
            spieler = stand.spieler.map { if (it.id == sieger) it.copy(steuerung = SpielerSteuerung.MENSCH) else it },
            zugHandel = emptyMap(), entwurf = null,
            handelsAngebote = stand.handelsAngebote.map { it.copy(status = status(it.status)) },
            anleihenAngebote = stand.anleihenAngebote.map { it.copy(status = status(it.status)) },
            aussenhandelsHistorie = stand.aussenhandelsHistorie.fortschreibenBis(runde),
        )
        // Ausscheiden kann den Rundenwechsel vor der Preisfeststellung unterbrechen.
        if (stand.rundenwerte.lastOrNull()?.runde == runde) return neu
        // Alte Solokopien haben diesen Wechsel ohne eigenes RundeBegonnen gespeichert.
        val werte = RundenAuswertung.naechsteRundenwerte(neu, gleitendeInflation)
        return SpielRegelwerk.wendeAn(neu, SpielEreignis.RundeBegonnen(
            runde, werte.marktpreise, werte.leitzins, werte.preisinflation,
        )).getOrThrow()
    }

    fun partieBeenden(
        zustand: SpielZustand,
        ereignis: SpielEreignis.PartieBeendet,
    ): SpielZustand {
        require(zustand.ergebnis == null) { "Die Partie ist bereits beendet." }
        require(ereignis.ergebnis.endRunde == zustand.rundenzähler) {
            "Das Partieergebnis gehört nicht zur laufenden Runde."
        }
        require(ereignis.ergebnis.ausgeschiedeneSpieler == zustand.ausgeschiedeneSpieler) {
            "Das Partieergebnis enthält einen abweichenden Ausscheidensstand."
        }
        return zustand.copy(
            ergebnis = ereignis.ergebnis,
            aktiverSpieler = null,
            zugStatus = null,
        )
    }

}
