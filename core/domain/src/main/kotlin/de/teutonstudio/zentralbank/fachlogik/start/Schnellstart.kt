package de.teutonstudio.zentralbank.fachlogik.start

import de.teutonstudio.zentralbank.fachlogik.engine.SeedZufallsquelle
import de.teutonstudio.zentralbank.fachlogik.generierung.*
import de.teutonstudio.zentralbank.fachlogik.modell.*

/** Ein Seed bestimmt die komplette Einrichtung. Alle Plätze erhalten dieselbe Ausstattung. */
fun erstelleSchnellspiel(seed: Long): SpielZustand {
    val zufall = SeedZufallsquelle(seed)
    val anzahl = 3 + zufall.naechsteGanzzahl(5)
    val familien = KartenKatalog.familien
    val familie = familien.getOrNull(zufall.naechsteGanzzahl(familien.size + 1))
    val vorlage = if (familie != null) {
        val passend = familie.aufloesungen.filter { anzahl in it.empfohleneSpieler }.take(2)
        KartenRessourcen.vorlage(passend[zufall.naechsteGanzzahl(passend.size)].dateiname)
    } else {
        val profile = listOf(KartenGeneratorProfil.AUSGEWOGEN, KartenGeneratorProfil.KONTINENT,
            KartenGeneratorProfil.ROHSTOFFREICH)
        val ergebnis = KartenGenerator().generiere(seed, KartenGeneratorKonfiguration(
            radius = anzahl + 3,
            profil = profile[zufall.naechsteGanzzahl(profile.size)],
            vorkommensDichte = VorkommensDichte.REICH,
        ))
        check(ergebnis.qualitaet.spielbar) { "Es konnte keine spielbare Schnellstartkarte erzeugt werden." }
        ergebnis.vorlage.copy(name = "Generierte Welt")
    }
    val vorrat = 12 + zufall.naechsteGanzzahl(3) * 3
    val rohstoffe = mapOf(
        Rohstoff.NAHRUNG to vorrat, Rohstoff.KOHLE to vorrat,
        Rohstoff.BRETTER to 8, Rohstoff.ZIEGEL to 8, Rohstoff.STAHL to 4,
        Rohstoff.EISEN to 4, Rohstoff.LEHM to 4, Rohstoff.ROHOEL to 3,
        Rohstoff.SCHWEROEL to 3, Rohstoff.DIESEL to 3,
    )
    val guthaben = Geld.mark((100 + zufall.naechsteGanzzahl(3) * 50).toLong())
    val profilVersatz = zufall.naechsteGanzzahl(BotProfil.entries.size)
    val startBauteile = mapOf(BauteilTyp.HAUPTBAHNHOF to 1, BauteilTyp.EISENBAHNLINIE to 9)
    val spieler = (0 until anzahl).map { index ->
        val name = if (index == 0) "Spieler 1" else "Bot $index"
        Spieler(
            id = SpielerId(name), name = name,
            steuerung = if (index == 0) SpielerSteuerung.MENSCH else SpielerSteuerung.BOT,
            botProfil = BotProfil.entries[(index - 1 + profilVersatz).mod(BotProfil.entries.size)],
            farbe = SpielerFarbe.entries[index],
            rohstoffe = rohstoffe, geldkonto = guthaben, bauteile = startBauteile,
        )
    }
    return SpielZustand(
        dualzugRegelnAktiv = true,
        zonenwirtschaftAktiv = true,
        bankUndOffshoreRegelnAktiv = true,
        lagerwirtschaft = de.teutonstudio.zentralbank.fachlogik.modell.Lagerwirtschaft(),
        spieler = spieler,
        karte = vorlage.alsSpielkarte("schnellstart-$seed"),
        spielabschnitt = Spielabschnitt.RUNDE_NULL,
        rundeNullRestbestand = spieler.associate { it.id to startBauteile },
        rundeNullFreieWirtschaftseinheiten = spieler.associate { it.id to SpielVorlagen.FREIE_WIRTSCHAFTSEINHEITEN },
        warenkorb = Rohstoff.entries.associateWith { 1 },
        leitzins = Basispunkte.prozent(2),
    ).neuesRegelprofil()
}
