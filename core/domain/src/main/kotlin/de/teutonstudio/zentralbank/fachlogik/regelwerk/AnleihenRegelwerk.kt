package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.modell.Anleihe
import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheVertrag
import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheUnterschriften
import de.teutonstudio.zentralbank.fachlogik.modell.Unterschrift
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.MarktAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheId
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.HandelsAngebotStatus
import de.teutonstudio.zentralbank.fachlogik.modell.KontoId
import de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld
import de.teutonstudio.zentralbank.fachlogik.modell.VerbindlichkeitArt
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.frei

internal object AnleihenRegelwerk {
    /** Die laufende Zinsforderung erlischt mit dem Papier. Bereits gebuchte Zahlungen
     * und die Pflichten aller anderen Anleihen bleiben unverändert. */
    private fun SpielZustand.ohneOffenenZins(id: AnleiheId): SpielZustand {
        val zug = zugStatus ?: return this
        val rechnung = entwurf
        if (rechnung?.historischeZinszahlung == true) return this
        val prozug = zug.prozug
        val zins = prozug.verbindlichkeiten.firstOrNull {
            it.id.anleihe == id && it.id.art == VerbindlichkeitArt.UNVERMOEGEN &&
                it.id !in prozug.beglicheneVerbindlichkeiten
        } ?: return this
        val danach = copy(zugStatus = zug.copy(prozug = prozug.copy(
            verbindlichkeiten = prozug.verbindlichkeiten - zins,
        )))
        // Bei einer Prüfung auf dem fertigen Vorschaukonto wurde der Betrag schon abgezogen.
        if (rechnung == null || rechnung.vorgemerkt.istNull()) return danach
        return FinanzRegelwerk.kontoAendern(
            danach.copy(entwurf = rechnung.copy(vorgemerkt = rechnung.vorgemerkt - zins.betrag)),
            KontoId.Spieler(zins.schuldner), zins.betrag)
    }

    private fun SpielZustand.mitVertrag(
        papier: Anleihe, von: KontoId, an: KontoId, preis: Geld, zeichen: AnleiheUnterschriften?,
        emission: Boolean = false, abgeloest: AnleiheId? = null,
    ): SpielZustand {
        if (emission && (zeichen != null || papier.emittentenZeichen.isNotEmpty())) {
            require(Unterschrift.gueltig(papier.emittentenZeichen)) { "Die Anleihe ist nicht unterzeichnet." }
        }
        // Ungezeichnete Altbestände und alte Ereignisprotokolle bleiben lesbar.
        if (zeichen == null) {
            require(papier.emittentenZeichen.isEmpty()) { "Der Handelsvertrag ist nicht unterzeichnet." }
            return this
        }
        val vertrag = AnleiheVertrag(papier, von, an, preis, rundenzähler, zeichen, abgeloest)
        // Auch beim regulären Verkauf an den Emittenten erlischt die Forderung.
        // Der Vertrag enthält das vollständige Papier für das Archiv.
        val danach = if (an == KontoId.Spieler(papier.emittent)) {
            require(rundenzähler < papier.faelligkeitsRunde) {
                "Die Tilgung ist bereits fällig und wird mit den Fixkosten abgerechnet."
            }
            require(von != KontoId.Bank || preis == papier.nennwert) {
                "Die Geschäftsbank verkauft dem Emittenten die Anleihe zum Nennwert."
            }
            anleiheAusloesen(ohneOffenenZins(papier.id), papier.id)
        } else this
        return danach.copy(anleiheVertraege = anleiheVertraege + vertrag)
    }

    fun anleiheEmittieren(
        zustand: SpielZustand,
        ereignis: SpielEreignis.AnleiheEmittiert,
    ): SpielZustand {
        val anleihe = ereignis.anleihe
        pruefeNeueAnleihe(zustand, anleihe, ereignis.erwerber, brauchtNeuenBankplatz = true)
        require(anleihe.id !in zustand.anleihen) { "Die Anleihe-ID ist bereits vergeben." }
        require(anleihe.emissionsRunde == zustand.rundenzähler) {
            "Die Emissionsrunde muss der laufenden Runde entsprechen."
        }
        require(ereignis.erloes > Geld.NULL) { "Der Emissionserlös muss positiv sein." }
        require(ereignis.erwerber != KontoId.Spieler(anleihe.emittent)) {
            "Der Emittent kann seine neue Anleihe nicht selbst erwerben."
        }
        val mitAnleihe = zustand.copy(
            anleihen = zustand.anleihen + (anleihe.id to anleihe),
            naechsteAnleiheNummer = zustand.naechsteAnleiheNummer + 1L,
        )
        val mitErloes = when (ereignis.erwerber) {
            KontoId.Bank -> SpielerRegelwerk.aendereSpieler(mitAnleihe, anleihe.emittent) { spieler ->
                spieler.copy(geldkonto = spieler.geldkonto + ereignis.erloes)
            }
            KontoId.Ausland -> error("Das Ausland erwirbt keine Anleihen.")
            is KontoId.Spieler -> FinanzRegelwerk.geldUebertragen(
                mitAnleihe,
                ereignis.erwerber,
                KontoId.Spieler(anleihe.emittent),
                ereignis.erloes,
            )
        }
        return anleiheZuKontoHinzufuegen(mitErloes, anleihe.id, ereignis.erwerber,
            mitStandortbonus = ereignis.mitStandortbonus)
            .mitVertrag(anleihe, KontoId.Spieler(anleihe.emittent), ereignis.erwerber, ereignis.erloes,
                ereignis.unterschriften, emission = true)
    }

    fun anleiheAufstocken(
        zustand: SpielZustand,
        ereignis: SpielEreignis.AnleiheAufgestockt,
    ): SpielZustand {
        val alt = zustand.anleihen[ereignis.alteAnleihe]
            ?: error("Unbekannte alte Anleihe: ${ereignis.alteAnleihe.wert}")
        val neu = ereignis.neueAnleihe
        require(alt.emittentenZeichen.isBlank() || neu.emittentenZeichen.isNotBlank()) {
            "Das neue Papier muss vom Emittenten unterzeichnet werden."
        }
        require(neu.emittent == alt.emittent) {
            "Eine Aufstockung darf den Emittenten nicht wechseln."
        }
        require(ereignis.glaeubiger == KontoId.Bank || neu.nennwert > alt.nennwert) {
            "Bei einem Spielergläubiger muss der neue Nennwert höher sein."
        }
        require(ereignis.liquiditaetsDifferenz == neu.nennwert - alt.nennwert) {
            "Die Verrechnung muss der Differenz aus neuem Sondervermögen und Restschuld entsprechen."
        }
        val ohneZins = zustand.ohneOffenenZins(alt.id)
        val prozug = ohneZins.zugStatus?.prozug
        val abgeloest = if (zustand.bankUndOffshoreRegelnAktiv && ereignis.glaeubiger == KontoId.Bank) {
            prozug?.verbindlichkeiten?.firstOrNull {
                it.id.anleihe == alt.id && it.id.art == VerbindlichkeitArt.RUECKKAUF &&
                    it.empfaenger == KontoId.Bank && it.id !in prozug.beglicheneVerbindlichkeiten
            }
        } else null
        if (ereignis.liquiditaetsDifferenz.istNegativ()) {
            // Im fertigen Plan ist die Tilgung bereits reserviert, beim erneuten Durchlauf noch nicht.
            val tilgung = abgeloest?.betrag?.takeIf { (zustand.entwurf?.vorgemerkt ?: Geld.NULL) > Geld.NULL }
            require(ohneZins.frei(neu.emittent).geld + (tilgung ?: Geld.NULL) >= -ereignis.liquiditaetsDifferenz) {
                "Das freie Eigenkapital reicht für die Teiltilgung nicht aus."
            }
        }
        require(AnleihenAuswertung.besitzer(zustand, alt.id) == ereignis.glaeubiger) {
            "Der angegebene Gläubiger besitzt die alte Anleihe nicht."
        }
        require(ereignis.glaeubiger != KontoId.Spieler(alt.emittent)) {
            "Eine eigene Anleihe kann nicht aufgestockt werden."
        }
        pruefeNeueAnleihe(zustand, neu, ereignis.glaeubiger, brauchtNeuenBankplatz = false)
        val standort = zustand.anleiheBankstandorte[alt.id]
        val neuStandort = if (ereignis.glaeubiger == KontoId.Bank && zustand.bankUndOffshoreRegelnAktiv &&
            ereignis.mitStandortbonus) {
            AnleihenAuswertung.bankplatz(zustand, neu, standort)
        } else standort
        val ohneAlt = anleiheAusloesen(ohneZins, alt.id)
        val mitNeu = ohneAlt.copy(
            anleihen = ohneAlt.anleihen + (neu.id to neu),
            naechsteAnleiheNummer = ohneAlt.naechsteAnleiheNummer + 1L,
        )
        val mitBesitz = anleiheZuKontoHinzufuegen(
            mitNeu, neu.id, ereignis.glaeubiger,
            bankstandort = neuStandort, brauchtBankplatz = false,
        )
        val zug = mitBesitz.zugStatus
        val nachAbloesung = if (zug != null && abgeloest != null) {
            mitBesitz.copy(zugStatus = zug.copy(prozug = zug.prozug.copy(
                beglicheneVerbindlichkeiten = zug.prozug.beglicheneVerbindlichkeiten + abgeloest.id,
            )))
        } else mitBesitz
        return when (ereignis.glaeubiger) {
            KontoId.Bank -> if (ereignis.liquiditaetsDifferenz.istNegativ()) {
                FinanzRegelwerk.geldUebertragen(nachAbloesung, KontoId.Spieler(neu.emittent),
                    KontoId.Bank, -ereignis.liquiditaetsDifferenz)
            } else {
                FinanzRegelwerk.kontoAendern(nachAbloesung, KontoId.Spieler(neu.emittent), ereignis.liquiditaetsDifferenz)
            }
            is KontoId.Spieler -> FinanzRegelwerk.geldUebertragen(
                zustand = mitBesitz,
                von = ereignis.glaeubiger,
                an = KontoId.Spieler(neu.emittent),
                betrag = ereignis.liquiditaetsDifferenz,
            )
            KontoId.Ausland -> error("Das Ausland hält keine Anleihen.")
        }.mitVertrag(neu, KontoId.Spieler(neu.emittent), ereignis.glaeubiger, neu.nennwert,
            ereignis.unterschriften, emission = true, abgeloest = alt.id)
    }

    fun freiwilligZurueckkaufen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.AnleiheFreiwilligZurueckgekauft,
    ): SpielZustand {
        val anleihe = zustand.anleihen[ereignis.anleihe]
            ?: error("Unbekannte Anleihe: ${ereignis.anleihe.wert}")
        require(anleihe.emittent == ereignis.emittent) { "Nur der Emittent darf zurückkaufen." }
        val besitzer = AnleihenAuswertung.besitzer(zustand, ereignis.anleihe)
            ?: error("Die Anleihe besitzt keinen Gläubiger.")
        require(besitzer != KontoId.Spieler(ereignis.emittent)) {
            "Der Emittent besitzt die Anleihe bereits."
        }
        require(besitzer != KontoId.Ausland) { "Das Ausland hält keine Anleihen." }
        val nachZahlung = FinanzRegelwerk.geldUebertragen(
            zustand,
            KontoId.Spieler(ereignis.emittent),
            besitzer,
            ereignis.preis,
        )
        return anleiheVerschieben(
            nachZahlung,
            ereignis.anleihe,
            besitzer,
            KontoId.Spieler(ereignis.emittent),
        ).mitVertrag(anleihe, besitzer, KontoId.Spieler(ereignis.emittent), ereignis.preis, ereignis.unterschriften)
    }
    fun anleiheKaufen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.AnleiheGekauft,
    ): SpielZustand {
        require(ereignis.preis > Geld.NULL) { "Anleihepreis muss positiv sein." }
        require(ereignis.anleihe in zustand.anleihen.keys) {
            "Unbekannte Anleihe: ${ereignis.anleihe.wert}"
        }

        val nachZahlung = FinanzRegelwerk.geldUebertragen(
            zustand = zustand,
            von = KontoId.Spieler(ereignis.kaeufer),
            an = ereignis.verkaeufer,
            betrag = ereignis.preis,
        )
        return anleiheVerschieben(
            zustand = nachZahlung,
            anleihe = ereignis.anleihe,
            von = ereignis.verkaeufer,
            an = KontoId.Spieler(ereignis.kaeufer),
        ).mitVertrag(zustand.anleihen.getValue(ereignis.anleihe), ereignis.verkaeufer,
            KontoId.Spieler(ereignis.kaeufer), ereignis.preis, ereignis.unterschriften)
    }

    fun anleiheVerkaufen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.AnleiheVerkauft,
    ): SpielZustand {
        require(ereignis.preis > Geld.NULL) { "Anleihepreis muss positiv sein." }
        require(ereignis.anleihe in zustand.anleihen.keys) {
            "Unbekannte Anleihe: ${ereignis.anleihe.wert}"
        }

        if (zustand.mk3 && ereignis.kaeufer == KontoId.Bank) {
            val papier = zustand.anleihen.getValue(ereignis.anleihe)
            require(AnleihenAuswertung.bankAnkaufZulaessig(papier, zustand.leitzins.wert,
                MarktAuswertung.spielerMarktwert(zustand, papier.emittent))) {
                "Bankankauf erfordert einen Zins über dem Leitzins und einen Nennwert unter 10 % des Marktwerts."
            }
        }
        val nachZahlung = FinanzRegelwerk.geldUebertragen(
            zustand = zustand,
            von = ereignis.kaeufer,
            an = KontoId.Spieler(ereignis.verkaeufer),
            betrag = ereignis.preis,
        )
        return anleiheVerschieben(
            zustand = nachZahlung,
            anleihe = ereignis.anleihe,
            von = KontoId.Spieler(ereignis.verkaeufer),
            an = ereignis.kaeufer,
            mitStandortbonus = ereignis.mitStandortbonus,
        ).mitVertrag(zustand.anleihen.getValue(ereignis.anleihe), KontoId.Spieler(ereignis.verkaeufer),
            ereignis.kaeufer, ereignis.preis, ereignis.unterschriften)
    }

    fun anleiheFaelligStellen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.AnleiheFaellig,
    ): SpielZustand {
        val anleihe = zustand.anleihen[ereignis.anleihe]
            ?: error("Unbekannte Anleihe: ${ereignis.anleihe.wert}")
        val besitzer = AnleihenAuswertung.besitzer(zustand, ereignis.anleihe)
            ?: error("Anleihe ${ereignis.anleihe.wert} hat keinen Besitzer.")

        val nachZahlung = FinanzRegelwerk.geldUebertragen(
            zustand = zustand,
            von = KontoId.Spieler(anleihe.emittent),
            an = besitzer,
            betrag = anleihe.nennwert,
        )
        return anleiheAusloesen(nachZahlung, ereignis.anleihe)
    }

    private fun anleiheVerschieben(
        zustand: SpielZustand,
        anleihe: AnleiheId,
        von: KontoId,
        an: KontoId,
        mitStandortbonus: Boolean = false,
    ): SpielZustand {
        require(von != an) { "Anleihe-Sender und Empfaenger muessen verschieden sein." }
        val ohneAbsender = anleiheVonKontoEntfernen(zustand, anleihe, von)
        return anleiheZuKontoHinzufuegen(ohneAbsender, anleihe, an, mitStandortbonus = mitStandortbonus)
    }

    private fun anleiheVonKontoEntfernen(
        zustand: SpielZustand,
        anleihe: AnleiheId,
        konto: KontoId,
    ): SpielZustand = when (konto) {
        KontoId.Bank -> {
            require(anleihe in zustand.bankAnleihen) {
                "Bank besitzt Anleihe ${anleihe.wert} nicht."
            }
            zustand.copy(bankAnleihen = zustand.bankAnleihen - anleihe,
                anleiheBankstandorte = zustand.anleiheBankstandorte - anleihe)
        }
        KontoId.Ausland -> error("Das Ausland hält keine Anleihen.")
        is KontoId.Spieler -> SpielerRegelwerk.aendereSpieler(zustand, konto.id) { spieler ->
            require(anleihe in spieler.anleihen) {
                "${spieler.name} besitzt Anleihe ${anleihe.wert} nicht."
            }
            spieler.copy(anleihen = spieler.anleihen - anleihe)
        }
    }

    private fun anleiheZuKontoHinzufuegen(
        zustand: SpielZustand,
        anleihe: AnleiheId,
        konto: KontoId,
        bankstandort: KartenFeld? = null,
        brauchtBankplatz: Boolean = true,
        mitStandortbonus: Boolean = false,
    ): SpielZustand {
        require(AnleihenAuswertung.besitzer(zustand, anleihe) == null) {
            "Anleihe ${anleihe.wert} hat bereits einen Besitzer."
        }
        return when (konto) {
            KontoId.Bank -> {
                val standort = when {
                    !zustand.bankUndOffshoreRegelnAktiv || !brauchtBankplatz -> bankstandort
                    mitStandortbonus -> AnleihenAuswertung.bankplatz(zustand, zustand.anleihen.getValue(anleihe))
                    else -> requireNotNull(AnleihenAuswertung.freieBankstandorte(zustand,
                        zustand.anleihen.getValue(anleihe).emittent).firstOrNull()) {
                        "Für diese Bankanleihe ist kein Geschäftsbankplatz frei."
                    }
                }
                zustand.copy(
                    bankAnleihen = zustand.bankAnleihen + anleihe,
                    anleiheBankstandorte = if (standort == null) zustand.anleiheBankstandorte
                        else zustand.anleiheBankstandorte + (anleihe to standort),
                )
            }
            KontoId.Ausland -> error("Das Ausland hält keine Anleihen.")
            is KontoId.Spieler -> SpielerRegelwerk.aendereSpieler(zustand, konto.id) { spieler ->
                spieler.copy(anleihen = spieler.anleihen + anleihe)
            }
        }
    }

    fun anleiheEntfernen(
        zustand: SpielZustand,
        anleihe: AnleiheId,
    ): SpielZustand = zustand.copy(
        bankAnleihen = zustand.bankAnleihen - anleihe,
        anleiheBankstandorte = zustand.anleiheBankstandorte - anleihe,
        spieler = zustand.spieler.map { spieler ->
            spieler.copy(anleihen = spieler.anleihen - anleihe)
        },
    )

    fun anleiheAusloesen(
        zustand: SpielZustand,
        anleihe: AnleiheId,
    ): SpielZustand {
        val ohneBesitzer = anleiheEntfernen(zustand, anleihe)
        return ohneBesitzer.copy(
            anleihen = ohneBesitzer.anleihen - anleihe,
            anleihenAngebote = ohneBesitzer.anleihenAngebote.map {
                if (it.anleihe == anleihe && it.status == HandelsAngebotStatus.OFFEN)
                    it.copy(status = HandelsAngebotStatus.ABGELAUFEN) else it
            },
        )
    }

    private fun pruefeNeueAnleihe(
        zustand: SpielZustand,
        anleihe: de.teutonstudio.zentralbank.fachlogik.modell.Anleihe,
        erwerber: KontoId,
        brauchtNeuenBankplatz: Boolean,
    ) {
        require(anleihe.nennwert > Geld.NULL) { "Der Anleihennennwert muss positiv sein." }
        require(anleihe.zinsBasispunkte >= 0) { "Der Anleihezins darf nicht negativ sein." }
        require(anleihe.laufzeitRunden > 0) { "Die Anleihelaufzeit muss positiv sein." }
        require(anleihe.id !in zustand.anleihen) { "Die Anleihe-ID ist bereits vergeben." }
        if (erwerber == KontoId.Bank) {
            if (brauchtNeuenBankplatz && !zustand.bankUndOffshoreRegelnAktiv) {
                require(AnleihenAuswertung.freieGeschaeftsbankPlaetze(zustand, anleihe.emittent) > 0) {
                    "Für eine weitere Bankanleihe ist kein Geschäftsbankplatz frei."
                }
            }
            AnleihenAuswertung.pruefeBankgrenzen(MarktAuswertung.spielerMarktwert(zustand, anleihe.emittent),
                zustand.leitzins.wert, anleihe.nennwert, anleihe.zinsBasispunkte)
        }
    }
}
