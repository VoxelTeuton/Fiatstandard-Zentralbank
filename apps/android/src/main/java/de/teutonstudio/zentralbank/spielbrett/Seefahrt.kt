package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.FlottenAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk

internal fun SpielZustand.frachterZielHinweis() = when {
    mk3 && zonenwirtschaftAktiv -> "Eigenen Hafen, freie Küstenecke oder eigene Bohrinsel wählen"
    mk3 -> "Eigenen Hafen oder freie Küstenecke wählen"
    else -> "Zweiten eigenen Hafen wählen"
}

internal fun SpielZustand.hafenInfo(hafen: EckBelegung, frei: List<Frachter>): String {
    val anzahl = frei.count { it.heimathafen == hafen.position }
    val platz = FlottenAuswertung.freieLiegeplaetze(this, hafen)
    val belegung = when {
        platz > 0 && hafen.typ == EckGebaeudeTyp.HAFEN -> "Liegeplatz frei"
        platz > 0 -> "$platz von 2 Liegeplätzen frei"
        hafen.typ == EckGebaeudeTyp.HAFEN -> "Liegeplatz belegt · Großhafen hat zwei Plätze"
        else -> "Beide Liegeplätze belegt"
    }
    return "$anzahl Frachter frei · $belegung"
}

private fun frachtoption(ziel: KartenOrt, ereignis: SpielEreignis) = Bauoption(
    SpielKartenWerkzeug.FRACHTSCHIFF,
    GeplanterBauauftrag(SpielKartenWerkzeug.FRACHTSCHIFF, emptyMap(), ziel, ereignis),
)

internal fun SpielZustand.seewegeAufheben(hafen: EckBelegung): List<Bauoption> {
    val ich = requireNotNull(aktiverSpieler)
    return karte?.belegung?.seewege.orEmpty().mapNotNull { weg ->
        if (weg.besitzer != ich || hafen.position != weg.hafenA && hafen.position != weg.hafenB) return@mapNotNull null
        val ereignis = SpielEreignis.SeewegEntfernt(ich, weg.id)
        // Auch beim Lösen eines Frachters muss das Reich zusammenhängend bleiben.
        if (SpielRegelwerk.wendeAn(this, ereignis).isFailure) return@mapNotNull null
        frachtoption(KartenOrt.Ecke(hafen.position), ereignis)
    }
}

/** Von der Insel aus gibt es je Heimathafen eine Wahl, vom Hafen aus nur dessen eigenen Frachter. */
internal fun oelauftraege(
    stand: SpielZustand, insel: Bohrinsel, von: KartenOrt.Ecke?, pruefeAbbruch: () -> Unit,
): Bauauswahl {
    val ich = requireNotNull(stand.aktiverSpieler)
    fun hinweis(text: String) = Bauauswahl(emptyList(), text)
    if (insel.besitzer != ich) return hinweis("Für einen Ölauftrag brauchst du eine eigene Bohrinsel.")
    val gruppe = if (stand.bankUndOffshoreRegelnAktiv) stand.bohrinseln.bohrinselgruppen().getValue(insel.feld)
        else listOf(insel.feld)
    val bisher = stand.oelauftraege.filter { it.insel in gruppe }
    val auftrag = bisher.singleOrNull() ?: bisher.firstOrNull { it.insel == insel.feld }
    if (von != null && bisher.isNotEmpty())
        return hinweis("Diese Bohrinselgruppe hat bereits einen Ölauftrag. Hebe ihn zuerst an der Insel auf.")
    val aktionen = if (auftrag != null) {
        listOf(SpielAktion.Offshore.OelauftragEntfernen(ich, insel.feld))
    } else {
        FlottenAuswertung.freieFrachter(stand, ich).filter { von == null || it.heimathafen == von.position }
            .distinctBy { it.heimathafen }
            .map { SpielAktion.Offshore.OelauftragSetzen(ich, insel.feld, it.heimathafen, it.id) }
    }
    if (aktionen.isEmpty()) return hinweis("Das Feld ist bereits bebaut. Für die Abholung brauchst du einen freien Frachter am Hafen.")
    var fehler: String? = null
    val optionen = aktionen.mapNotNull { aktion ->
        pruefeAbbruch()
        val ereignis = SpielEreignis.OffshoreAusgefuehrt(aktion)
        val probe = SpielRegelwerk.wendeAn(stand, ereignis)
        if (probe.isSuccess) frachtoption(KartenOrt.Feld(insel.feld), ereignis)
        else {
            if (fehler == null) fehler = probe.exceptionOrNull()?.message
            null
        }
    }
    if (optionen.isEmpty()) return hinweis(fehler ?: "Keine Ölabholung möglich.")
    val info = auftrag?.let { "${it.schiff} · Hafen (${it.hafen.x}, ${it.hafen.y})" }
        ?: "Rohöl ab dem nächsten Zug abholen"
    return Bauauswahl(optionen, info = info)
}

internal data class Seeauswahl(
    val haefen: List<EckBelegung>,
    val frei: List<Frachter>,
    val inseln: List<Bohrinsel>,
    val auftragJeFeld: Map<KartenFeld, Oelauftrag>,
    val bauplaetze: List<KartenFeld>,
    val hatWasseroel: Boolean,
)

internal fun seeauswahl(stand: SpielZustand): Seeauswahl {
    val ich = requireNotNull(stand.aktiverSpieler)
    val karte = requireNotNull(stand.karte)
    val haefen = karte.belegung.ecken.filter {
        it.besitzer == ich && it.typ.frachterLiegeplaetze > 0 && it.zustand == BauwerkZustand.INTAKT
    }
    val oel = karte.vorkommen.filter { it.art == VorkommensArt.WASSEROEL }.map { it.position }
    val belegt = stand.bohrinseln.mapTo(hashSetOf()) { it.feld }
    val gruppen = if (stand.bankUndOffshoreRegelnAktiv) stand.bohrinseln.bohrinselgruppen() else emptyMap()
    val auftraege = buildMap {
        for (auftrag in stand.oelauftraege) {
            if (auftrag.spieler != ich) continue
            for (feld in gruppen[auftrag.insel] ?: listOf(auftrag.insel)) put(feld, auftrag)
        }
    }
    return Seeauswahl(haefen, FlottenAuswertung.freieFrachter(stand, ich),
        stand.bohrinseln.filter { it.besitzer == ich }, auftraege, oel.filterNot { it in belegt }, oel.isNotEmpty())
}
