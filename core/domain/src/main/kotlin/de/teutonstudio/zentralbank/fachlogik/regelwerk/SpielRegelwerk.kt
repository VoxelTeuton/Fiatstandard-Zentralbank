package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.auswertung.RundenAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.planung.Einzelzug
import de.teutonstudio.zentralbank.fachlogik.planung.Verkehrsnetz
import de.teutonstudio.zentralbank.fachlogik.modell.pruefeReservierungen

object SpielRegelwerk {
    fun wendeAn(
        ausgang: SpielZustand,
        ereignis: SpielEreignis,
    ): Result<SpielZustand> = runCatching {
        val zustand = LagerRegelwerk.initialisiere(ausgang)
        ZugRegelwerk.pruefeFreigabe(zustand, ereignis)
        val neu = when (ereignis) {
            is SpielEreignis.AlleinspielBegonnen -> PartieRegelwerk.alleinWeiterspielen(zustand, ereignis.gleitendeInflation)
            SpielEreignis.SeewegeAktualisiert -> zustand.aktualisiereFrachtrouten()
            SpielEreignis.EinzelzugAktiviert -> Einzelzug.aktivieren(zustand)
            is SpielEreignis.ZugplanGebucht -> Einzelzug.buchen(zustand, ereignis)
            is SpielEreignis.SpielerStilGesetzt -> {
                require(zustand.spieler.any { it.id == ereignis.spieler }) {
                    "Der Spieler für den KI-Stil existiert nicht."
                }
                zustand.copy(spieler = zustand.spieler.map { spieler ->
                    if (spieler.id == ereignis.spieler) spieler.copy(spielstil = ereignis.stil) else spieler
                })
            }
            is SpielEreignis.HandelsangebotErstellt ->
                AngebotsRegelwerk.handelsangebotErstellen(zustand, ereignis)
            is SpielEreignis.HandelsangebotAngenommen ->
                AngebotsRegelwerk.handelsangebotAnnehmen(zustand, ereignis)
            is SpielEreignis.HandelsangebotAbgelehnt ->
                AngebotsRegelwerk.handelsangebotAblehnen(zustand, ereignis)
            is SpielEreignis.HandelsangebotZurueckgezogen ->
                AngebotsRegelwerk.handelsangebotZurueckziehen(zustand, ereignis)
            is SpielEreignis.AnleihenangebotErstellt ->
                AngebotsRegelwerk.anleihenangebotErstellen(zustand, ereignis)
            is SpielEreignis.AnleihenangebotAngenommen ->
                AngebotsRegelwerk.anleihenangebotAnnehmen(zustand, ereignis)
            is SpielEreignis.AnleihenangebotAbgelehnt ->
                AngebotsRegelwerk.anleihenangebotAblehnen(zustand, ereignis)
            is SpielEreignis.AnleihenangebotZurueckgezogen ->
                AngebotsRegelwerk.anleihenangebotZurueckziehen(zustand, ereignis)
            is SpielEreignis.AngeboteAbgelaufen ->
                AngebotsRegelwerk.angeboteAblaufen(zustand, ereignis)
            is SpielEreignis.SpielerAusgeschieden ->
                PartieRegelwerk.spielerAusscheiden(zustand, ereignis)
            is SpielEreignis.PartieBeendet -> PartieRegelwerk.partieBeenden(zustand, ereignis)
            SpielEreignis.BankUndOffshoreRegelnAktiviert ->
                de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung.bankstandorteUebernehmen(zustand)
            SpielEreignis.DualzugRegelnAktiviert -> zustand.copy(dualzugRegelnAktiv = true)
            is SpielEreignis.ProzugBegonnen ->
                ProzugRegelwerk.beginnen(zustand, ereignis)
            is SpielEreignis.VerarbeitungAusgefuehrt ->
                ProzugRegelwerk.verarbeiten(zustand, ereignis)
            is SpielEreignis.VerwaltungsstandortVersorgt ->
                ProzugRegelwerk.verwaltungsstandortVersorgen(zustand, ereignis)
            is SpielEreignis.VerbindlichkeitBeglichen ->
                ProzugRegelwerk.verbindlichkeitBegleichen(zustand, ereignis)
            is SpielEreignis.ProzugErfolgreichAbgeschlossen ->
                ProzugRegelwerk.erfolgreichAbschliessen(zustand, ereignis)
            is SpielEreignis.WarenkorbGeaendert ->
                RohstoffRegelwerk.warenkorbAendern(zustand, ereignis)
            is SpielEreignis.RohstoffEinnahme ->
                RohstoffRegelwerk.rohstoffeEinnehmen(zustand, ereignis)
            is SpielEreignis.RohstoffAusgabe ->
                RohstoffRegelwerk.rohstoffeAusgeben(zustand, ereignis)
            is SpielEreignis.Transaktion ->
                FinanzRegelwerk.geldUebertragen(zustand, ereignis)
            is SpielEreignis.RohstoffHandel ->
                HandelsRegelwerk.rohstoffHandeln(zustand, ereignis)
            is SpielEreignis.AuslandsHandel ->
                HandelsRegelwerk.mitAuslandHandeln(zustand, ereignis)
            is SpielEreignis.AnleiheEmittiert ->
                AnleihenRegelwerk.anleiheEmittieren(zustand, ereignis)
            is SpielEreignis.AnleiheFreiwilligZurueckgekauft ->
                AnleihenRegelwerk.freiwilligZurueckkaufen(zustand, ereignis)
            is SpielEreignis.AnleiheAufgestockt ->
                AnleihenRegelwerk.anleiheAufstocken(zustand, ereignis)
            is SpielEreignis.AnleiheGekauft ->
                AnleihenRegelwerk.anleiheKaufen(zustand, ereignis)
            is SpielEreignis.AnleiheVerkauft ->
                AnleihenRegelwerk.anleiheVerkaufen(zustand, ereignis)
            is SpielEreignis.AnleiheFaellig ->
                AnleihenRegelwerk.anleiheFaelligStellen(zustand, ereignis)
            is SpielEreignis.Expansion ->
                ExpansionsRegelwerk.expandieren(zustand, ereignis)
            is SpielEreignis.HauptbahnhofPlatziert ->
                KartenRegelwerk.hauptbahnhofPlatzieren(zustand, ereignis)
            is SpielEreignis.EckGebaeudeGebaut ->
                KartenRegelwerk.eckGebaeudeBauen(zustand, ereignis)
            is SpielEreignis.EckGebaeudeAufgewertet ->
                KartenRegelwerk.eckGebaeudeAufwerten(zustand, ereignis)
            is SpielEreignis.SchieneGebaut ->
                KartenRegelwerk.schieneBauen(zustand, ereignis)
            is SpielEreignis.NeutraleAnlageErrichtet ->
                KartenRegelwerk.neutraleAnlageErrichten(zustand, ereignis)
            is SpielEreignis.KartenBelegungEntfernt ->
                KartenRegelwerk.belegungEntfernen(zustand, ereignis)
            is SpielEreignis.KartenBauwerkZustandGeaendert ->
                KartenRegelwerk.bauwerkZustandAendern(zustand, ereignis)
            is SpielEreignis.FeldAnlagenZustandGeaendert ->
                KartenRegelwerk.anlagenZustandAendern(zustand, ereignis)
            is SpielEreignis.LagerAktionAusgefuehrt -> LagerRegelwerk.ausfuehren(zustand, ereignis.aktion)
            is SpielEreignis.OffshoreAusgefuehrt -> OffshoreRegelwerk.ausfuehren(zustand, ereignis.aktion)
            is SpielEreignis.FrachtschiffGebaut -> KartenRegelwerk.frachtschiffBauen(zustand, ereignis)
            is SpielEreignis.SeewegEingerichtet ->
                KartenRegelwerk.seewegEinrichten(zustand, ereignis)
            is SpielEreignis.SeewegEntfernt ->
                KartenRegelwerk.seewegEntfernen(zustand, ereignis)
            is SpielEreignis.SeewegRouteGeaendert ->
                KartenRegelwerk.seewegRouteAendern(zustand, ereignis)
            is SpielEreignis.KriegsEinheitEingesetzt ->
                KartenRegelwerk.kriegsEinheitEinsetzen(zustand, ereignis)
            is SpielEreignis.KriegsEinheitGebaut ->
                KartenRegelwerk.kriegsEinheitBauen(zustand, ereignis)
            is SpielEreignis.KriegsEinheitBewegt ->
                KartenRegelwerk.kriegsEinheitBewegen(zustand, ereignis)
            is SpielEreignis.KriegsEinheitenBewegt ->
                KartenRegelwerk.kriegsEinheitenBewegen(zustand, ereignis)
            is SpielEreignis.KriegsEinheitEntfernt ->
                KartenRegelwerk.kriegsEinheitEntfernen(zustand, ereignis)
            is SpielEreignis.KampfAufgeloest ->
                KonfliktRegelwerk.kampfAufloesen(zustand, ereignis)
            is SpielEreignis.KriegErklaert ->
                KonfliktRegelwerk.kriegErklaeren(zustand, ereignis)
            is SpielEreignis.KriegsAllianzBeigetreten ->
                KonfliktRegelwerk.allianzBeitreten(zustand, ereignis)
            is SpielEreignis.WaffenstillstandAngeboten ->
                KonfliktRegelwerk.waffenstillstandAnbieten(zustand, ereignis)
            is SpielEreignis.WaffenstillstandGeschlossen ->
                KonfliktRegelwerk.waffenstillstandSchliessen(zustand, ereignis)
            is SpielEreignis.WaffenstillstandAbgelehnt ->
                KonfliktRegelwerk.waffenstillstandsangebotEntfernen(zustand, ereignis.krieg, ereignis.von, ereignis.an)
            is SpielEreignis.WaffenstillstandZurueckgezogen ->
                KonfliktRegelwerk.waffenstillstandsangebotEntfernen(zustand, ereignis.krieg, ereignis.von, ereignis.an)
            is SpielEreignis.WaffenstillstandsangebotAufgehoben ->
                KonfliktRegelwerk.waffenstillstandsangebotEntfernen(zustand, ereignis.krieg, ereignis.von, ereignis.an)
            is SpielEreignis.KriegKapituliert ->
                KonfliktRegelwerk.kapitulieren(zustand, ereignis)
            is SpielEreignis.FriedensvertragVorgeschlagen ->
                KonfliktRegelwerk.friedenVorschlagen(zustand, ereignis)
            is SpielEreignis.FriedensvertragAngenommen ->
                KonfliktRegelwerk.friedenAnnehmen(zustand, ereignis)
            is SpielEreignis.FriedensvertragAbgeschlossen ->
                KonfliktRegelwerk.friedenAbschliessen(zustand, ereignis)
            is SpielEreignis.Schuldenstrich ->
                InsolvenzRegelwerk.schuldenstrichBuchen(zustand, ereignis)
            is SpielEreignis.ZentralbankgeldGeschoepft ->
                InsolvenzRegelwerk.zentralbankgeldProtokollieren(zustand, ereignis)
            is SpielEreignis.VerwaltungsruineRepariert ->
                KartenRegelwerk.verwaltungsruineReparieren(zustand, ereignis)
            is SpielEreignis.VerwaltungsruineAbgerissen ->
                KartenRegelwerk.verwaltungsruineAbreissen(zustand, ereignis)
            is SpielEreignis.BelagerungGewonnen -> Friedensordnung.entscheiden(zustand, ereignis.krieg)
            is SpielEreignis.AllianzVerlassen -> Friedensordnung.austreten(zustand, ereignis.krieg, ereignis.spieler)
            is SpielEreignis.KriegsurkundeBeantwortet -> Friedensordnung.antwort(zustand, ereignis)
            is SpielEreignis.BelagerungAktualisiert ->
                BelagerungsRegelwerk.aktualisieren(zustand, ereignis)
            is SpielEreignis.RessourcenUebertragen ->
                HandelsRegelwerk.ressourcenUebertragen(zustand, ereignis)
            is SpielEreignis.RundenwerteAktualisiert -> zustand.copy(
                marktpreise = ereignis.marktpreise,
                rundenStartMarktpreise = ereignis.marktpreise,
                leitzins = ereignis.leitzins,
            )
            is SpielEreignis.PreisstandNachZugGespeichert -> {
                require(zustand.preisHistorie.none { it.zeitpunkt.zugId == ereignis.zeitpunkt.zugId }) {
                    "Für den Spielerzug ${ereignis.zeitpunkt.zugId} existiert bereits ein Preisstand."
                }
                zustand.copy(
                    preisHistorie = zustand.preisHistorie +
                        de.teutonstudio.zentralbank.fachlogik.modell.PreisSnapshot(
                            ereignis.zeitpunkt,
                            ereignis.marktpreise,
                            // Nach ZugBeendet ist beim letzten Spieler der Rundenzähler schon weiter.
                            zwischenpreise = if (ereignis.zeitpunkt.runde == zustand.rundenzähler)
                                RundenAuswertung.handelspreise(zustand) else null,
                        ),
                )
            }
            is SpielEreignis.RundeBegonnen -> {
                require(ereignis.runde == zustand.rundenzähler) {
                    "Die Rundenwerte gehören nicht zur laufenden Runde."
                }
                zustand.copy(
                    marktpreise = ereignis.marktpreise,
                    rundenStartMarktpreise = ereignis.marktpreise,
                    leitzins = ereignis.leitzins,
                    marktpreisBeobachtungen = emptyMap(),
                    handelsumsaetze = if (ereignis.mengengewichtet) emptyMap() else null,
                    rundenwerte = zustand.rundenwerte +
                        de.teutonstudio.zentralbank.fachlogik.modell.Rundenwerte(
                            runde = ereignis.runde,
                            marktpreise = ereignis.marktpreise,
                            leitzins = ereignis.leitzins,
                            preisinflation = ereignis.preisinflation,
                        ),
                )
            }
            SpielEreignis.ZugBeendet -> ZugRegelwerk.zugBeenden(zustand)
        }
        if (zustand.einzelzug && (ereignis is SpielEreignis.SeewegEntfernt ||
                ereignis is SpielEreignis.SeewegRouteGeaendert ||
                ereignis is SpielEreignis.KartenBelegungEntfernt &&
                    ereignis.grund == de.teutonstudio.zentralbank.fachlogik.ereignis.KartenAenderungsGrund.SPIELERAKTION)) {
            val spieler = requireNotNull(zustand.aktiverSpieler)
            require(!Verkehrsnetz(zustand, spieler).trennt(Verkehrsnetz(neu, spieler))) {
                "Der Rückbau würde dein Reich teilen. Richte zuerst eine Ersatzverbindung ein."
            }
        }
        val bereinigt = if (neu.letzteLandschlachten.isNotEmpty() &&
            (neu.konflikte !== zustand.konflikte || neu.rundenzähler != zustand.rundenzähler)
        ) neu.copy(letzteLandschlachten = neu.letzteLandschlachten.filter { schlacht ->
            val (a, b) = schlacht.paar
            schlacht.nachwirkung(neu.rundenzähler) > 0 && neu.konflikte.any {
                it.id == schlacht.krieg && it.betrifft(a, b) && !it.hatWaffenstillstand(a, b)
            }
        }) else neu
        val aktualisiert = Friedensordnung.abgleichen(bereinigt)
        LagerRegelwerk.netzAbgleichen(zustand, aktualisiert.bereinigeZonenwirtschaft()).also { it.pruefeReservierungen() }
    }

    private fun SpielZustand.bereinigeZonenwirtschaft(): SpielZustand {
        if (zonenLager.isEmpty() && bohrinseln.isEmpty() && oelauftraege.isEmpty()) return this
        val ecken = karte?.belegung?.eckenNachPosition.orEmpty()
        val lager = zonenLager.filter { ecken[it.standort]?.besitzer == it.spieler }
        val inseln = bohrinseln.filterNot { it.besitzer in ausgeschiedeneSpieler }
        val auftraege = oelauftraege.filterNot { it.spieler in ausgeschiedeneSpieler }
        return if (lager.size == zonenLager.size && inseln.size == bohrinseln.size &&
            auftraege.size == oelauftraege.size) this
        else copy(zonenLager = lager, bohrinseln = inseln, oelauftraege = auftraege)
    }
}
