package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.auswertung.ErreichbarkeitsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.LagerAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.summeRohstoffe
import de.teutonstudio.zentralbank.fachlogik.auswertung.ZonenAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.BauwerkZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Belagerung
import de.teutonstudio.zentralbank.fachlogik.modell.Belagerungsbeute
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.EroberteFeldanlage
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand

internal object BelagerungsRegelwerk {
    fun aktualisieren(
        zustand: SpielZustand,
        ereignis: SpielEreignis.BelagerungAktualisiert,
    ): SpielZustand {
        val karte = requireNotNull(zustand.karte) { "Eine Belagerung benötigt eine Karte." }
        val standort = karte.belegung.eckenNachPosition[ereignis.standort]
            ?: return zustand.copy(
                belagerungen = zustand.belagerungen.filterNot { it.standort == ereignis.standort },
            )
        val verteidiger = standort.besitzer
            ?: return zustand.copy(belagerungen = zustand.belagerungen.filterNot { it.standort == standort.position })
        val beteiligte = ErreichbarkeitsAuswertung.blockierendePanzerNachSpieler(
            karte,
            standort.position,
            verteidiger,
            zustand.konflikte,
            nurBahnhofsverbindungen = ereignis.nurBahnhofsverbindungen,
        )
        val bisher = zustand.belagerungen.firstOrNull { it.standort == standort.position }
        if (beteiligte.isEmpty()) {
            return zustand.copy(
                karte = if (standort.zustand == BauwerkZustand.BELAGERT) karte.copy(
                    belegung = karte.belegung.copy(
                        ecken = karte.belegung.ecken.map {
                            if (it.position == standort.position) it.copy(zustand = BauwerkZustand.INTAKT)
                            else it
                        },
                    ),
                ) else karte,
                belagerungen = zustand.belagerungen.filterNot { it.standort == standort.position },
            )
        }
        val max = beteiligte.values.max()
        val gleichauf = beteiligte.filterValues { it == max }.keys
        val fuehrer = bisher?.fuehrenderBelagerer?.takeIf { it in gleichauf }
            ?: gleichauf.minBy { it.wert }
        // Der Rundenzähler ist bereits weitergeschaltet. Der erste Wechsel nach
        // Beginn schließt die angefangene Runde ab und zählt noch keinen Umlauf.
        val volleRunde = ereignis.rundeFortschreiben && bisher != null &&
            zustand.rundenzähler - bisher.begonnenInRunde >= 2
        val alterBestand = bisher?.gespeicherterErtrag.orEmpty()
        val gespeichert = if (volleRunde) {
            // Der theoretische Ertrag wird ohne Blockade und BELAGERT-Zustand berechnet.
            val theoretischeKarte = karte.copy(
                belegung = karte.belegung.copy(
                    ecken = karte.belegung.ecken.map {
                        if (it.position == standort.position) it.copy(zustand = BauwerkZustand.INTAKT)
                        else it
                    },
                ),
            )
            val ertrag = (if (zustand.zonenwirtschaftAktiv) {
                ZonenAuswertung.ermittle(zustand.copy(karte = theoretischeKarte, konflikte = emptySet()), verteidiger)
                    .firstOrNull { it.standort.position == standort.position }?.bruttoErtrag.orEmpty()
            } else KartenAuswertung.abbauErtragNachVerwaltungsstandort(
                theoretischeKarte, verteidiger, emptySet(),
            )[standort.position].orEmpty()).abbauFuerHolzkette(ereignis.holzkette)
            (alterBestand.keys + ertrag.keys).associateWith {
                alterBestand.getOrDefault(it, 0) + ertrag.getOrDefault(it, 0)
            }.filterValues { it > 0 }
        } else alterBestand
        val fortschritt = (bisher?.fortschrittRunden ?: 0) + if (volleRunde) 1 else 0
        val erforderlich = standort.typ.belagerungsRunden + (bisher?.zusatzRunden ?: 0)
        if (fortschritt < erforderlich) {
            val belagerung = Belagerung(
                standort = standort.position,
                verteidiger = verteidiger,
                beteiligteBelagerer = beteiligte,
                begonnenInRunde = bisher?.begonnenInRunde ?: zustand.rundenzähler,
                fortschrittRunden = fortschritt,
                fuehrenderBelagerer = fuehrer,
                fuehrungsBeginnRunde = if (bisher?.fuehrenderBelagerer == fuehrer) {
                    bisher.fuehrungsBeginnRunde
                } else zustand.rundenzähler,
                gespeicherterErtrag = gespeichert,
                zusatzRunden = bisher?.zusatzRunden ?: 0,
                letztePluenderungsrunde = bisher?.letztePluenderungsrunde,
            )
            return zustand.copy(
                karte = karte.copy(
                    belegung = karte.belegung.copy(
                        ecken = karte.belegung.ecken.map {
                            if (it.position == standort.position) it.copy(zustand = BauwerkZustand.BELAGERT)
                            else it
                        },
                    ),
                ),
                belagerungen = zustand.belagerungen.filterNot { it.standort == standort.position } +
                    belagerung,
            )
        }
        val hauptbahnhof = standort.typ == EckGebaeudeTyp.HAUPTBAHNHOF && ereignis.siegMelden
        val beute = if (hauptbahnhof || zustand.lagerwirtschaft == null) gespeichert else {
            val lager = LagerAuswertung.lager(zustand, verteidiger).filter { it.standort == standort.position }
            (listOf(gespeichert) + lager.map { it.bestand }).summeRohstoffe()
        }
        val siege = if (ereignis.siegMelden) {
            val krieg = zustand.konflikte.filter { it.betrifft(fuehrer, verteidiger) &&
                !it.hatWaffenstillstand(fuehrer, verteidiger) }.minBy { it.id.wert }
            zustand.offeneSiege + de.teutonstudio.zentralbank.fachlogik.modell.Belagerungssieg(
                krieg.id, standort.position, standort.typ, fuehrer, verteidiger, fortschritt, beute)
        } else zustand.offeneSiege
        if (hauptbahnhof) {
            val frei = zustand.copy(
                karte = karte.copy(belegung = karte.belegung.copy(ecken = karte.belegung.ecken.map {
                    if (it.position == standort.position) it.copy(zustand = BauwerkZustand.INTAKT) else it
                })),
                belagerungen = zustand.belagerungen.filterNot { it.standort == standort.position },
                offeneSiege = siege,
            )
            if (beute.isEmpty()) return frei
            val lager = frei.lagerwirtschaft ?: return RohstoffRegelwerk.rohstoffeBuchen(frei, fuehrer, beute, 1)
            val posten = Belagerungsbeute(fuehrer, standort.position, frei.rundenzähler, beute)
            return frei.copy(lagerwirtschaft = lager.copy(offeneBeute = lager.offeneBeute + posten))
        }
        val ruinenKarte = karte.copy(
            belegung = karte.belegung.copy(
                ecken = karte.belegung.ecken.map {
                    if (it.position == standort.position) it.copy(
                        zustand = BauwerkZustand.ZERSTOERT,
                        besitzer = null,
                    ) else it
                },
            ),
        )
        val mitRuine = zustand.copy(
            offeneSiege = siege,
            karte = ruinenKarte,
            belagerungen = zustand.belagerungen.filterNot { it.standort == standort.position },
            zonenLager = zustand.zonenLager.filterNot { it.spieler == verteidiger && it.standort == standort.position },
        )
        zustand.lagerwirtschaft?.let { lager ->
            val post = Belagerungsbeute(fuehrer, standort.position, zustand.rundenzähler, beute)
            val zonenFelder = ZonenAuswertung.ermittle(zustand, verteidiger)
                .firstOrNull { it.standort.position == standort.position }?.felder.orEmpty()
            val bekannteFelder = lager.eroberteFeldanlagen.mapTo(hashSetOf()) { it.feld }
            val lagerFelder = lager.gebaeude.mapTo(hashSetOf()) { it.feld }
            val neueLager = lager.copy(
                hauptbestaende = if (standort.typ == EckGebaeudeTyp.HAUPTBAHNHOF)
                    lager.hauptbestaende + (verteidiger to emptyMap()) else lager.hauptbestaende,
                gebaeude = lager.gebaeude.map {
                    if (it.standort == standort.position && it.besitzer == verteidiger)
                        it.copy(besitzer = null, bestand = emptyMap()) else it
                },
                offeneBeute = lager.offeneBeute + post,
                eroberteFeldanlagen = lager.eroberteFeldanlagen + zonenFelder.mapNotNull {
                    it.position.takeUnless { feld -> feld in bekannteFelder || feld in lagerFelder }
                        ?.let { feld -> EroberteFeldanlage(feld, standort.position) }
                },
            )
            return LagerRegelwerk.spiegel(mitRuine.copy(lagerwirtschaft = neueLager), verteidiger)
        }
        return if (gespeichert.isEmpty()) mitRuine else RohstoffRegelwerk.rohstoffeBuchen(
            mitRuine,
            fuehrer,
            gespeichert,
            1,
        )
    }
}
