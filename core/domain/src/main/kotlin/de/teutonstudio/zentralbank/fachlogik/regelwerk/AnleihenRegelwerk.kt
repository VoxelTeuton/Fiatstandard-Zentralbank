package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.MarktAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheId
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.KontoId
import de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld
import de.teutonstudio.zentralbank.fachlogik.modell.VerbindlichkeitArt
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand

internal object AnleihenRegelwerk {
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
        return anleiheZuKontoHinzufuegen(mitErloes, anleihe.id, ereignis.erwerber)
    }

    fun anleiheAufstocken(
        zustand: SpielZustand,
        ereignis: SpielEreignis.AnleiheAufgestockt,
    ): SpielZustand {
        val alt = zustand.anleihen[ereignis.alteAnleihe]
            ?: error("Unbekannte alte Anleihe: ${ereignis.alteAnleihe.wert}")
        val neu = ereignis.neueAnleihe
        require(neu.emittent == alt.emittent) {
            "Eine Aufstockung darf den Emittenten nicht wechseln."
        }
        require(neu.nennwert > alt.nennwert) {
            "Der neue Nennwert muss höher als der bisherige Nennwert sein."
        }
        require(ereignis.liquiditaetsDifferenz == neu.nennwert - alt.nennwert) {
            "Bei der Aufstockung wird ausschließlich die Nennwertdifferenz ausgezahlt."
        }
        require(AnleihenAuswertung.besitzer(zustand, alt.id) == ereignis.glaeubiger) {
            "Der angegebene Gläubiger besitzt die alte Anleihe nicht."
        }
        require(ereignis.glaeubiger != KontoId.Spieler(alt.emittent)) {
            "Eine eigene Anleihe kann nicht aufgestockt werden."
        }
        pruefeNeueAnleihe(zustand, neu, ereignis.glaeubiger, brauchtNeuenBankplatz = false)
        val ohneAlt = anleiheAusloesen(zustand, alt.id)
        val mitNeu = ohneAlt.copy(
            anleihen = ohneAlt.anleihen + (neu.id to neu),
            naechsteAnleiheNummer = ohneAlt.naechsteAnleiheNummer + 1L,
        )
        val mitBesitz = anleiheZuKontoHinzufuegen(
            mitNeu, neu.id, ereignis.glaeubiger,
            bankstandort = zustand.anleiheBankstandorte[alt.id], brauchtBankplatz = false,
        )
        val zug = mitBesitz.zugStatus
        val abgeloest = if (zustand.bankUndOffshoreRegelnAktiv && ereignis.glaeubiger == KontoId.Bank) {
            zug?.prozug?.verbindlichkeiten.orEmpty().firstOrNull {
                it.id.anleihe == alt.id && it.id.art == VerbindlichkeitArt.RUECKKAUF && it.empfaenger == KontoId.Bank
            }
        } else null
        val nachAbloesung = if (zug != null && abgeloest != null) {
            mitBesitz.copy(zugStatus = zug.copy(prozug = zug.prozug.copy(
                beglicheneVerbindlichkeiten = zug.prozug.beglicheneVerbindlichkeiten + abgeloest.id,
            )))
        } else mitBesitz
        return when (ereignis.glaeubiger) {
            KontoId.Bank -> SpielerRegelwerk.aendereSpieler(nachAbloesung, neu.emittent) { spieler ->
                spieler.copy(geldkonto = spieler.geldkonto + ereignis.liquiditaetsDifferenz)
            }
            is KontoId.Spieler -> FinanzRegelwerk.geldUebertragen(
                zustand = mitBesitz,
                von = ereignis.glaeubiger,
                an = KontoId.Spieler(neu.emittent),
                betrag = ereignis.liquiditaetsDifferenz,
            )
            KontoId.Ausland -> error("Das Ausland hält keine Anleihen.")
        }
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
        )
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
        )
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
        )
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
    ): SpielZustand {
        require(von != an) { "Anleihe-Sender und Empfaenger muessen verschieden sein." }
        val ohneAbsender = anleiheVonKontoEntfernen(zustand, anleihe, von)
        return anleiheZuKontoHinzufuegen(ohneAbsender, anleihe, an)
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
    ): SpielZustand {
        require(AnleihenAuswertung.besitzer(zustand, anleihe) == null) {
            "Anleihe ${anleihe.wert} hat bereits einen Besitzer."
        }
        return when (konto) {
            KontoId.Bank -> {
                val standort = if (zustand.bankUndOffshoreRegelnAktiv && brauchtBankplatz) {
                    requireNotNull(AnleihenAuswertung.freieBankstandorte(zustand,
                        zustand.anleihen.getValue(anleihe).emittent).firstOrNull()) {
                        "Für diese Bankanleihe ist kein Geschäftsbankplatz frei."
                    }
                } else bankstandort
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
        return ohneBesitzer.copy(anleihen = ohneBesitzer.anleihen - anleihe)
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
            require(anleihe.zinsBasispunkte >= zustand.leitzins.wert) {
                "Der Anleihezins darf den Leitzins nicht unterschreiten."
            }
            if (brauchtNeuenBankplatz) {
                require(AnleihenAuswertung.freieGeschaeftsbankPlaetze(zustand, anleihe.emittent) > 0) {
                    "Für eine weitere Bankanleihe ist kein Geschäftsbankplatz frei."
                }
            }
            val grenze = MarktAuswertung.spielerMarktwert(zustand, anleihe.emittent).geteiltDurch(10)
            require(grenze > Geld.NULL && anleihe.nennwert <= grenze) {
                "Die Bankanleihe überschreitet die Einzelgrenze von Marktwert / 10 (${grenze.zuMarkString()})."
            }
        }
    }
}
