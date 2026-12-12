package de.teutonstudio.zentralbank.daten.zuordnung

import de.teutonstudio.zentralbank.datenbank.*
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerSteuerung

/** Tabellenansicht des Schnellstarts; der vollständige Fachzustand bleibt autoritativ. */
internal fun SpielZustand.alsSchnellstartSpiel(): Spiel = Spiel(
    leitzinssatz = leitzins.wert / 100f,
    spieler = spieler.associate { fach ->
        Spieler(
            name = fach.name,
            runde0gebaut = fach.bauteile.mapKeys { (typ, _) ->
                Bauteil.entries.single { it.zuBauteilTyp() == typ }
            },
            botProfil = fach.botProfil.takeIf { fach.steuerung == SpielerSteuerung.BOT },
        ) to (fach.geldkonto.cent / 100).toInt().toZahlungsmittel()
    },
    warenkorb = warenkorb.mapKeys { it.key.zuRohstoffe() },
    inflationsziel = geldpolitik.inflationsziel.wert / 100f,
    normaleAbweichung = geldpolitik.normaleAbweichung.wert / 100f,
    starkeAbweichung = geldpolitik.starkeAbweichung.wert / 100f,
    karte = karte,
    startRohstoffe = spieler.associate { fach ->
        fach.name to fach.rohstoffe.mapKeys { it.key.zuRohstoffe() }
    },
)
