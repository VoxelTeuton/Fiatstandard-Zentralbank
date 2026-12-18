package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.ZugAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.KontoId
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.VerbindlichkeitArt
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.fachlogik.modell.ZugStatus
import de.teutonstudio.zentralbank.fachlogik.modell.fortschreibenBis

internal object ZugRegelwerk {
    fun pruefeFreigabe(
        zustand: SpielZustand,
        ereignis: SpielEreignis,
    ) {
        if (ereignis is SpielEreignis.AlleinspielBegonnen ||
            ereignis == SpielEreignis.SeewegeAktualisiert ||
            ereignis == SpielEreignis.EinzelzugAktiviert || ereignis is SpielEreignis.WaffenstillstandsangebotAufgehoben ||
            ereignis == SpielEreignis.BankUndOffshoreRegelnAktiviert ||
            ereignis == SpielEreignis.DualzugRegelnAktiviert
        ) return
        if (zustand.ergebnis != null) {
            error("Die Partie ist bereits beendet; weitere Aktionen sind nicht zulässig.")
        }
        if (ereignis is SpielEreignis.PartieBeendet) return
        if (zustand.spielabschnitt == Spielabschnitt.REGULAER &&
            (ereignis is SpielEreignis.WaffenstillstandAbgelehnt || ereignis is SpielEreignis.WaffenstillstandZurueckgezogen)
        ) return
        if (ereignis is SpielEreignis.AngeboteAbgelaufen) return
        if (ereignis is SpielEreignis.SpielerAusgeschieden) {
            return
        }
        if (ereignis is SpielEreignis.BelagerungGewonnen) return
        if (ereignis is SpielEreignis.AllianzVerlassen) {
            pruefeFreigabe(zustand, SpielEreignis.KriegKapituliert(ereignis.krieg, ereignis.spieler))
            return
        }
        if (ereignis is SpielEreignis.KriegsurkundeBeantwortet) {
            require(zustand.spielabschnitt == Spielabschnitt.REGULAER)
            return
        }
        if (ereignis is SpielEreignis.BelagerungAktualisiert ||
            ereignis is SpielEreignis.KampfAufgeloest ||
            ereignis is SpielEreignis.FriedensvertragAbgeschlossen
        ) return
        if (ereignis is SpielEreignis.WarenkorbGeaendert) return
        // Angebote und Außenhandel sind echte Mehrspieler-Interaktionen. Sie
        // dürfen nicht vom gerade laufenden Zug eines anderen Spielers abhängen.
        // Die Eigentümerschaft der Aktion wird am Netzwerk-Rand geprüft; die
        // jeweiligen Handelsregelwerke validieren anschließend Bestand und Preis.
        if (zustand.spielabschnitt != Spielabschnitt.RUNDE_NULL && ereignis.istHandelsaktion()) return
        if (zustand.spielabschnitt != Spielabschnitt.RUNDE_NULL &&
            (ereignis is SpielEreignis.WaffenstillstandAngeboten ||
             ereignis is SpielEreignis.WaffenstillstandGeschlossen ||
             ereignis is SpielEreignis.FriedensvertragVorgeschlagen ||
             ereignis is SpielEreignis.FriedensvertragAngenommen)) {
            pruefeEpizug(requireNotNull(zustand.zugStatus))
            return
        }
        if (zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL) {
            require(ereignis.istRundeNullPlatzierung()) {
                "Prozug und Epizug beginnen erst nach Abschluss von Runde 0."
            }
            return
        }

        val zug = requireNotNull(zustand.zugStatus) { "Es ist kein Zug aktiv." }
        when (ereignis) {
            SpielEreignis.BankUndOffshoreRegelnAktiviert, SpielEreignis.DualzugRegelnAktiviert,
            SpielEreignis.SeewegeAktualisiert, SpielEreignis.EinzelzugAktiviert, is SpielEreignis.ZugplanGebucht -> Unit
            is SpielEreignis.SpielerStilGesetzt -> {
                require(ereignis.spieler == zug.spieler) {
                    "Nur der aktive Spieler darf seinen KI-Stil ändern."
                }
            }
            is SpielEreignis.BelagerungGewonnen, is SpielEreignis.AllianzVerlassen,
            is SpielEreignis.KriegsurkundeBeantwortet,
            is SpielEreignis.BelagerungAktualisiert,
            is SpielEreignis.FriedensvertragAbgeschlossen,
            is SpielEreignis.WaffenstillstandAbgelehnt,
            is SpielEreignis.WaffenstillstandZurueckgezogen,
            is SpielEreignis.WaffenstillstandsangebotAufgehoben,
            is SpielEreignis.KampfAufgeloest -> Unit
            is SpielEreignis.HandelsangebotErstellt -> {
                pruefeHandelsphase(zug)
                require(ereignis.angebot.anbieter == zug.spieler) {
                    "Nur der aktive Spieler darf ein Angebot erstellen."
                }
            }
            is SpielEreignis.HandelsangebotAngenommen -> {
                pruefeHandelsphase(zug)
                require(ereignis.angenommenVon == zug.spieler) {
                    "Nur der aktive Spieler darf ein Angebot annehmen."
                }
            }
            is SpielEreignis.HandelsangebotAbgelehnt -> {
                pruefeHandelsphase(zug)
                require(ereignis.abgelehntVon == zug.spieler) {
                    "Nur der aktive Spieler darf ein Angebot ablehnen."
                }
            }
            is SpielEreignis.HandelsangebotZurueckgezogen -> {
                pruefeHandelsphase(zug)
                require(ereignis.spieler == zug.spieler) {
                    "Nur der aktive Spieler darf sein Angebot zurückziehen."
                }
            }
            is SpielEreignis.AnleihenangebotErstellt -> {
                pruefeHandelsphase(zug)
                require(ereignis.angebot.anbieter == zug.spieler) {
                    "Nur der aktive Spieler darf ein Anleihenangebot erstellen."
                }
            }
            is SpielEreignis.AnleihenangebotAngenommen -> {
                pruefeHandelsphase(zug)
                require(ereignis.angenommenVon == zug.spieler) {
                    "Nur der aktive Spieler darf ein Anleihenangebot annehmen."
                }
            }
            is SpielEreignis.AnleihenangebotAbgelehnt -> {
                pruefeHandelsphase(zug)
                require(ereignis.abgelehntVon == zug.spieler) {
                    "Nur der aktive Spieler darf ein Anleihenangebot ablehnen."
                }
            }
            is SpielEreignis.AnleihenangebotZurueckgezogen -> {
                pruefeHandelsphase(zug)
                require(ereignis.spieler == zug.spieler) {
                    "Nur der aktive Spieler darf sein Anleihenangebot zurückziehen."
                }
            }
            is SpielEreignis.AngeboteAbgelaufen -> Unit
            is SpielEreignis.SpielerAusgeschieden,
            is SpielEreignis.PartieBeendet, is SpielEreignis.AlleinspielBegonnen -> Unit // vor dem when abschließend geprüft
            is SpielEreignis.LagerAktionAusgefuehrt -> Unit // Das Lagerregelwerk prüft Phase und Spieler.
            is SpielEreignis.ProzugBegonnen -> {
                require(zug.phase != ZugPhase.Epizug && !zug.prozug.begonnen) {
                    "Der Prozug wurde bereits begonnen oder ist nicht aktiv."
                }
            }
            is SpielEreignis.VerarbeitungAusgefuehrt -> {
                if (zug.phase == ZugPhase.Zug || zustand.dualzugRegelnAktiv && zug.phase == ZugPhase.Epizug) pruefeEpizug(zug)
                else pruefeBegonnenenProzug(zug)
            }
            is SpielEreignis.VerwaltungsstandortVersorgt,
            is SpielEreignis.VerbindlichkeitBeglichen,
            is SpielEreignis.ProzugErfolgreichAbgeschlossen -> pruefeBegonnenenProzug(zug)

            is SpielEreignis.RohstoffHandel -> {
                pruefeHandelsphase(zug)
                require(zug.spieler == ereignis.kaeufer || zug.spieler == ereignis.verkaeufer) {
                    "Der aktive Spieler muss am Handel beteiligt sein."
                }
            }
            is SpielEreignis.AuslandsHandel -> {
                pruefeHandelsphase(zug)
                require(ereignis.spieler == zug.spieler) { "Nur der aktive Spieler darf handeln." }
            }
            is SpielEreignis.AnleiheEmittiert -> {
                pruefeHandelsphase(zug)
                require(ereignis.anleihe.emittent == zug.spieler) {
                    "Nur der aktive Spieler darf eine Anleihe emittieren."
                }
            }
            is SpielEreignis.AnleiheFreiwilligZurueckgekauft -> {
                pruefeHandelsphase(zug)
                require(ereignis.emittent == zug.spieler) {
                    "Nur der aktive Spieler darf seine Anleihe zurückkaufen."
                }
                pruefeNichtFaellig(zug, ereignis.anleihe, zinsAbloesbar = ereignis.unterschriften != null)
            }
            is SpielEreignis.AnleiheAufgestockt -> {
                pruefeHandelsphase(zug)
                require(ereignis.neueAnleihe.emittent == zug.spieler) {
                    "Nur der aktive Spieler darf seine Anleihe aufstocken."
                }
                pruefeNichtFaellig(zug, ereignis.alteAnleihe,
                    zinsAbloesbar = ereignis.glaeubiger == KontoId.Bank && ereignis.unterschriften != null,
                    rueckkaufAbloesbar = zustand.bankUndOffshoreRegelnAktiv && ereignis.glaeubiger == KontoId.Bank)
            }
            is SpielEreignis.AnleiheGekauft -> {
                pruefeHandelsphase(zug)
                require(
                    ereignis.kaeufer == zug.spieler ||
                        ereignis.verkaeufer == KontoId.Spieler(zug.spieler),
                ) { "Der aktive Spieler muss am Anleihenhandel beteiligt sein." }
                pruefeNichtFaellig(zug, ereignis.anleihe, zinsAbloesbar = ereignis.unterschriften != null &&
                    zustand.anleihen[ereignis.anleihe]?.emittent == ereignis.kaeufer)
            }
            is SpielEreignis.AnleiheVerkauft -> {
                pruefeHandelsphase(zug)
                require(
                    ereignis.verkaeufer == zug.spieler ||
                        ereignis.kaeufer == KontoId.Spieler(zug.spieler),
                ) { "Der aktive Spieler muss am Anleihenhandel beteiligt sein." }
                pruefeNichtFaellig(zug, ereignis.anleihe, zinsAbloesbar = ereignis.unterschriften != null &&
                    (ereignis.kaeufer as? KontoId.Spieler)?.id == zustand.anleihen[ereignis.anleihe]?.emittent)
            }

            is SpielEreignis.Expansion,
            is SpielEreignis.EckGebaeudeGebaut,
            is SpielEreignis.EckGebaeudeAufgewertet,
            is SpielEreignis.SchieneGebaut,
            is SpielEreignis.NeutraleAnlageErrichtet,
            is SpielEreignis.KartenBelegungEntfernt,
            is SpielEreignis.KartenBauwerkZustandGeaendert,
            is SpielEreignis.FeldAnlagenZustandGeaendert,
            is SpielEreignis.FrachtschiffGebaut,
            is SpielEreignis.SeewegEingerichtet,
            is SpielEreignis.SeewegEntfernt,
            is SpielEreignis.SeewegRouteGeaendert,
            is SpielEreignis.OffshoreAusgefuehrt -> {
                val lagerbau = ereignis is SpielEreignis.NeutraleAnlageErrichtet &&
                    (ereignis.anlage as? de.teutonstudio.zentralbank.fachlogik.modell.FeldAnlage.Wirtschaftsregion)
                        ?.bauteil == de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp.LAGER
                val beutezug = zustand.lagerwirtschaft?.offeneBeute.orEmpty().any { it.spieler == zug.spieler }
                val zivilerBau = when (ereignis) {
                    is SpielEreignis.KartenBelegungEntfernt -> ereignis.ort is de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt.Kante
                    is SpielEreignis.Expansion,
                    is SpielEreignis.EckGebaeudeGebaut,
                    is SpielEreignis.EckGebaeudeAufgewertet,
                    is SpielEreignis.SchieneGebaut,
                    is SpielEreignis.NeutraleAnlageErrichtet,
                    is SpielEreignis.FrachtschiffGebaut,
                    is SpielEreignis.SeewegEingerichtet -> true
                    is SpielEreignis.OffshoreAusgefuehrt -> ereignis.aktion is SpielAktion.Offshore.BohrinselBauen
                    else -> false
                }
                if (zug.phase == ZugPhase.Prozug && (
                        zustand.dualzugRegelnAktiv && zivilerBau ||
                            lagerbau || beutezug && ereignis is SpielEreignis.SchieneGebaut
                    )) {
                    pruefeBegonnenenProzug(zug)
                } else pruefeEpizug(zug)
                require(ereignis.primaererSpieler() == zug.spieler) {
                    "Nur der aktive Spieler darf bauen oder die Karte ändern."
                }
            }
            is SpielEreignis.VerwaltungsruineRepariert,
            is SpielEreignis.VerwaltungsruineAbgerissen -> {
                if (zug.phase == ZugPhase.Prozug && ereignis is SpielEreignis.VerwaltungsruineRepariert &&
                    (zustand.dualzugRegelnAktiv || zustand.lagerwirtschaft?.offeneBeute.orEmpty().any {
                        it.spieler == zug.spieler && it.standort == ereignis.ecke
                    })) pruefeBegonnenenProzug(zug) else pruefeEpizug(zug)
                require(ereignis.primaererSpieler() == zug.spieler) {
                    "Nur der aktive Spieler darf eine Verwaltungsruine bearbeiten."
                }
            }
            is SpielEreignis.KriegsEinheitEingesetzt,
            is SpielEreignis.KriegsEinheitGebaut,
            is SpielEreignis.KriegsEinheitBewegt,
            is SpielEreignis.KriegsEinheitenBewegt,
            is SpielEreignis.KriegsEinheitEntfernt,
            is SpielEreignis.KriegErklaert,
            is SpielEreignis.KriegsAllianzBeigetreten,
            is SpielEreignis.WaffenstillstandAngeboten,
            is SpielEreignis.WaffenstillstandGeschlossen,
            is SpielEreignis.FriedensvertragVorgeschlagen,
            is SpielEreignis.FriedensvertragAngenommen -> {
                pruefeEpizug(zug)
                require(ereignis.primaererSpieler() == zug.spieler) {
                    "Nur der aktive Spieler darf eine Konfliktaktion ausführen."
                }
            }
            is SpielEreignis.KriegKapituliert -> {
                require(ereignis.spieler == zug.spieler) {
                    "Nur der aktive Spieler darf kapitulieren."
                }
                require(
                    zug.phase != ZugPhase.Prozug ||
                        (zug.phase == ZugPhase.Prozug &&
                            de.teutonstudio.zentralbank.fachlogik.auswertung
                                .ZahlungsfaehigkeitsAuswertung.plan(zustand, zug.spieler)
                                .kapitulationNoetig),
                ) {
                    "Im Prozug ist Kapitulation nur als Zahlungsunfähigkeitsrettung zulässig."
                }
            }
            SpielEreignis.ZugBeendet -> pruefeEpizug(zug)
            is SpielEreignis.RundenwerteAktualisiert -> {
                require(
                    zug.phase != ZugPhase.Epizug && !zug.prozug.begonnen &&
                        ereignis.runde == zustand.rundenzähler,
                ) { "Rundenwerte werden genau vor Beginn des neuen Prozuges aktualisiert." }
            }
            is SpielEreignis.PreisstandNachZugGespeichert -> Unit
            is SpielEreignis.RundeBegonnen -> {
                require(
                    zug.phase != ZugPhase.Epizug && !zug.prozug.begonnen &&
                    ereignis.runde == zustand.rundenzähler &&
                    (!zustand.dualzugRegelnAktiv || zustand.rundenwerte.none { it.runde == ereignis.runde }),
                ) { "Eine neue Runde wird genau vor dem ersten Prozug begonnen." }
            }
            is SpielEreignis.Schuldenstrich -> Unit
            is SpielEreignis.ZentralbankgeldGeschoepft -> Unit
            is SpielEreignis.RessourcenUebertragen -> {
                pruefeHandelsphase(zug)
                require(ereignis.von == zug.spieler) {
                    "Nur der aktive Spieler darf Ressourcen übertragen."
                }
            }
            is SpielEreignis.HauptbahnhofPlatziert ->
                error("Ein Hauptbahnhof kann nur in Runde 0 platziert werden.")
            is SpielEreignis.RohstoffEinnahme,
            is SpielEreignis.RohstoffAusgabe,
            is SpielEreignis.Transaktion,
            is SpielEreignis.AnleiheFaellig -> error(
                "Diese allgemeine Buchung ist im regulären Zug nicht zulässig; " +
                    "verwende ein konkretes Prozug- oder Handelsereignis.",
            )
            is SpielEreignis.WarenkorbGeaendert -> Unit
        }
    }

    fun zugBeenden(zustand: SpielZustand): SpielZustand {
        val zug = requireNotNull(zustand.zugStatus) { "Es ist kein Zug aktiv." }
        pruefeEpizug(zug)
        val stand = if (zustand.entwurf != null) de.teutonstudio.zentralbank.fachlogik.planung.Einzelzug.abschliessen(zustand) else zustand
        require(!stand.einzelzug || stand.zugStatus?.prozug?.erfolgreichAbgeschlossen == true) { "Der Zugplan ist noch nicht abgerechnet." }
        return naechsterZug(stand, zug.spieler)
    }

    fun naechsterZug(
        zustand: SpielZustand,
        aktuellerSpieler: SpielerId,
    ): SpielZustand {
        val aktuellerIndex = zustand.spieler.indexOfFirst { it.id == aktuellerSpieler }
        require(aktuellerIndex >= 0) { "Aktiver Spieler ist unbekannt." }
        val naechsterSpieler = ZugAuswertung.naechsterSpieler(zustand, aktuellerSpieler)
            ?: error("Es ist kein spielfähiger Spieler mehr vorhanden.")
        val naechsterIndex = zustand.spieler.indexOf(naechsterSpieler)
        val neueRunde = if (naechsterIndex <= aktuellerIndex) {
            zustand.rundenzähler + 1
        } else {
            zustand.rundenzähler
        }
        val naechsteZugId = (zustand.zugStatus?.zugId ?: 0L) + 1L
        return zustand.copy(
            aktiverSpieler = naechsterSpieler.id,
            rundenzähler = neueRunde,
            zugHandel = emptyMap(),
            aussenhandelsHistorie = zustand.aussenhandelsHistorie.fortschreibenBis(neueRunde),
            zugStatus = ZugStatus(
                zugId = naechsteZugId,
                spieler = naechsterSpieler.id,
                phase = if (zustand.einzelzug) ZugPhase.Zug else ZugPhase.Prozug,
            ),
        )
    }

    private fun pruefeHandelsphase(zug: ZugStatus) {
        if (zug.phase == ZugPhase.Prozug) pruefeBegonnenenProzug(zug)
    }

    private fun pruefeBegonnenenProzug(zug: ZugStatus) {
        require(zug.phase == ZugPhase.Prozug && zug.prozug.begonnen) {
            "Diese Aktion ist nur im begonnenen Prozug erlaubt."
        }
    }

    private fun pruefeEpizug(zug: ZugStatus) {
        require(zug.phase == ZugPhase.Zug || zug.phase == ZugPhase.Epizug && zug.prozug.erfolgreichAbgeschlossen) {
            "Diese Aktion ist erst im Epizug nach erfolgreichem Prozug erlaubt."
        }
    }

    private fun pruefeNichtFaellig(
        zug: ZugStatus,
        anleihe: de.teutonstudio.zentralbank.fachlogik.modell.AnleiheId,
        rueckkaufAbloesbar: Boolean = false,
        zinsAbloesbar: Boolean = false,
    ) {
        require(zug.prozug.verbindlichkeiten.none { verbindlichkeit ->
            verbindlichkeit.id.anleihe == anleihe &&
                verbindlichkeit.id !in zug.prozug.beglicheneVerbindlichkeiten &&
                !(zinsAbloesbar && verbindlichkeit.id.art == VerbindlichkeitArt.UNVERMOEGEN) &&
                !(rueckkaufAbloesbar && verbindlichkeit.empfaenger == KontoId.Bank &&
                    verbindlichkeit.id.art == VerbindlichkeitArt.RUECKKAUF)
        }) { "Eine im Prozug fällige Anleihe darf nicht mehr gehandelt werden." }
    }

    private fun SpielEreignis.istRundeNullPlatzierung(): Boolean =
        this is SpielEreignis.HauptbahnhofPlatziert ||
            this is SpielEreignis.EckGebaeudeGebaut ||
            this is SpielEreignis.SchieneGebaut ||
            this is SpielEreignis.NeutraleAnlageErrichtet

    private fun SpielEreignis.istHandelsaktion(): Boolean = when (this) {
        is SpielEreignis.HandelsangebotErstellt,
        is SpielEreignis.HandelsangebotAngenommen,
        is SpielEreignis.HandelsangebotAbgelehnt,
        is SpielEreignis.HandelsangebotZurueckgezogen,
        is SpielEreignis.AnleihenangebotErstellt,
        is SpielEreignis.AnleihenangebotAngenommen,
        is SpielEreignis.AnleihenangebotAbgelehnt,
        is SpielEreignis.AnleihenangebotZurueckgezogen,
        is SpielEreignis.RohstoffHandel,
        is SpielEreignis.AuslandsHandel -> true
        else -> false
    }

    private fun SpielEreignis.primaererSpieler(): SpielerId? = when (this) {
        is SpielEreignis.Expansion -> spieler
        is SpielEreignis.HauptbahnhofPlatziert -> spieler
        is SpielEreignis.EckGebaeudeGebaut -> spieler
        is SpielEreignis.EckGebaeudeAufgewertet -> spieler
        is SpielEreignis.SchieneGebaut -> spieler
        is SpielEreignis.NeutraleAnlageErrichtet -> errichter
        is SpielEreignis.KartenBelegungEntfernt -> spieler
        is SpielEreignis.KartenBauwerkZustandGeaendert -> spieler
        is SpielEreignis.FeldAnlagenZustandGeaendert -> spieler
        is SpielEreignis.OffshoreAusgefuehrt -> aktion.spieler
        is SpielEreignis.FrachtschiffGebaut -> spieler
        is SpielEreignis.SeewegEingerichtet -> spieler
        is SpielEreignis.SeewegEntfernt -> spieler
        is SpielEreignis.SeewegRouteGeaendert -> spieler
        is SpielEreignis.KriegsEinheitEingesetzt -> spieler
        is SpielEreignis.KriegsEinheitGebaut -> spieler
        is SpielEreignis.KriegsEinheitBewegt -> spieler
        is SpielEreignis.KriegsEinheitenBewegt -> spieler
        is SpielEreignis.KriegsEinheitEntfernt -> spieler
        is SpielEreignis.KriegErklaert -> aggressor
        is SpielEreignis.KriegsAllianzBeigetreten -> spieler
        is SpielEreignis.WaffenstillstandAngeboten -> von
        is SpielEreignis.WaffenstillstandGeschlossen -> angenommenVon
        is SpielEreignis.WaffenstillstandAbgelehnt -> an
        is SpielEreignis.WaffenstillstandZurueckgezogen -> von
        is SpielEreignis.WaffenstillstandsangebotAufgehoben -> null
        is SpielEreignis.KriegKapituliert -> spieler
        is SpielEreignis.FriedensvertragVorgeschlagen -> vertrag.angenommenVon.firstOrNull()
        is SpielEreignis.FriedensvertragAngenommen -> spieler
        is SpielEreignis.VerwaltungsruineRepariert -> spieler
        is SpielEreignis.VerwaltungsruineAbgerissen -> spieler
        is SpielEreignis.RessourcenUebertragen -> von
        is SpielEreignis.SpielerAusgeschieden -> spieler
        is SpielEreignis.HandelsangebotErstellt -> angebot.anbieter
        is SpielEreignis.HandelsangebotAngenommen -> angenommenVon
        is SpielEreignis.HandelsangebotAbgelehnt -> abgelehntVon
        is SpielEreignis.HandelsangebotZurueckgezogen -> spieler
        is SpielEreignis.AnleihenangebotErstellt -> angebot.anbieter
        is SpielEreignis.AnleihenangebotAngenommen -> angenommenVon
        is SpielEreignis.AnleihenangebotAbgelehnt -> abgelehntVon
        is SpielEreignis.AnleihenangebotZurueckgezogen -> spieler
        else -> null
    }
}
