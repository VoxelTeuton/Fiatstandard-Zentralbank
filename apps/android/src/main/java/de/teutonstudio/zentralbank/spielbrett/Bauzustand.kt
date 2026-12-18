package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.runtime.*
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.FlottenAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk
import kotlinx.coroutines.*

internal data class GeplanterBauauftrag(
    val werkzeug: SpielKartenWerkzeug,
    override val kosten: Map<Rohstoff, Int>,
    val ziel: KartenOrt,
    override val ereignis: SpielEreignis,
    val bruecke: Boolean = false,
    val erloes: Geld = Geld.NULL,
) : BauplanAuftrag {
    val titel: String get() = when (val e = ereignis) {
        is SpielEreignis.EckGebaeudeGebaut -> if (e.seeanschluss != null) "Hafen über See" else e.typ.anzeigeName()
        is SpielEreignis.EckGebaeudeAufgewertet -> e.zu.anzeigeName()
        is SpielEreignis.SeewegEingerichtet -> "Seeweg"
        is SpielEreignis.SeewegEntfernt -> "Seeweg aufheben · ${e.id}"
        is SpielEreignis.OffshoreAusgefuehrt -> when (val aktion = e.aktion) {
            is SpielAktion.Offshore.OelauftragSetzen -> "Ölauftrag · Hafen (${aktion.hafen.x}, ${aktion.hafen.y})"
            is SpielAktion.Offshore.OelauftragEntfernen -> "Ölauftrag aufheben"
            else -> "Bohrinsel"
        }
        is SpielEreignis.KartenBelegungEntfernt -> "Schiene abreißen · 60 % · +${erloes.zuMarkString()}"
        is SpielEreignis.SchieneGebaut -> if (bruecke) "Eisenbahnbrücke" else "Schiene"
        else -> werkzeug.beschriftung
    }
}

/** Ein einzelner Bauauftrag oder die Schienen einer durchgehend geplanten Strecke. */
internal class Bauvorhaben(val auftraege: List<GeplanterBauauftrag>) {
    val einzelauftrag = auftraege.singleOrNull()
    val titel get() = einzelauftrag?.titel ?: "Strecke · ${auftraege.size} Schienen"
    val kosten get() = einzelauftrag?.kosten ?: summiereRohstoffKosten(auftraege.map { it.kosten })

    fun streckenLage(): String {
        // Die Kartenkanten sind nach Koordinaten sortiert, unabhängig von der Baurichtung.
        val enden = auftraege.flatMap {
            val kante = (it.ziel as KartenOrt.Kante).position
            listOf(kante.anfang, kante.ende)
        }.groupingBy { it }.eachCount().filterValues { it == 1 }.keys
        return if (enden.size == 2) enden.joinToString(" – ") { "(${it.x}, ${it.y})" }
        else "Erste ${auftraege.first().ziel.anzeigeText()}"
    }
}

internal class Bauentwurf(val vorhaben: List<Bauvorhaben> = emptyList()) {
    // BauplanQuelle benötigt für denselben Entwurf immer dieselbe Listenreferenz.
    val auftraege = vorhaben.flatMap { it.auftraege }

    fun ohne(index: Int) = Bauentwurf(vorhaben.filterIndexed { i, _ -> i != index })
}

internal data class Bauoption(
    val werkzeug: SpielKartenWerkzeug,
    // Die Zuweisung eines Frachters benötigt noch einen zweiten Ort.
    val auftrag: GeplanterBauauftrag? = null,
) {
    val titel get() = auftrag?.titel ?: "Frachter einsetzen"
}

internal data class Bauauswahl(val optionen: List<Bauoption>, val hinweis: String? = null, val info: String? = null)

/** Ein Auftrag wird nur auf der Probe mit den fehlenden Materialien ermöglicht. */
private fun bauauftrag(stand: SpielZustand, ort: KartenOrt, typ: SpielKartenWerkzeug,
    von: KartenOrt.Ecke?): GeplanterBauauftrag {
    val e = if (typ == SpielKartenWerkzeug.BOHRTURM && ort is KartenOrt.Feld &&
        stand.karte?.vorkommenAn(ort.position) == VorkommensArt.WASSEROEL) {
        SpielEreignis.OffshoreAusgefuehrt(SpielAktion.Offshore.BohrinselBauen(requireNotNull(stand.aktiverSpieler), ort.position))
    } else typ.erstelleEreignis(stand, ort, von, null, null, emptyList())
    val kosten = when (e) {
        is SpielEreignis.KartenBelegungEntfernt -> emptyMap()
        is SpielEreignis.EckGebaeudeAufgewertet -> BauteilTyp.valueOf(e.zu.name).kosten
        is SpielEreignis.EckGebaeudeGebaut -> BauteilTyp.valueOf(e.typ.name).kosten
        is SpielEreignis.SeewegEingerichtet -> if (stand.mk3) emptyMap() else BauteilTyp.FRACHTSCHIFF.kosten
        is SpielEreignis.FrachtschiffGebaut -> BauteilTyp.FRACHTSCHIFF.kosten
        else -> requireNotNull(typ.startBauteil).kosten
    }
    val probe = stand.mitZusaetzlichenRohstoffen(fehlendeBauRohstoffe(stand, kosten))
    SpielRegelwerk.wendeAn(probe, e).getOrThrow()
    val bruecke = e is SpielEreignis.SchieneGebaut &&
        e.kante.traegtBruecke(requireNotNull(stand.karte).landNachPosition.keys)
    val erloes = if (e is SpielEreignis.KartenBelegungEntfernt &&
        stand.karte?.belegung?.kantenNachPosition?.get((ort as KartenOrt.Kante).position)?.zustand == BauwerkZustand.INTAKT)
        de.teutonstudio.zentralbank.fachlogik.auswertung.MarktAuswertung.schienenerstattung(stand) else Geld.NULL
    return GeplanterBauauftrag(typ, kosten, ort, e, bruecke, erloes)
}

internal fun bauauswahl(stand: SpielZustand, ort: KartenOrt, von: KartenOrt.Ecke? = null,
    vorauswahl: BauteilTyp? = null, pruefeAbbruch: () -> Unit = {}): Bauauswahl {
    fun hinweis(text: String) = Bauauswahl(emptyList(), text)
    val karte = requireNotNull(stand.karte)
    val spieler = requireNotNull(stand.aktiverSpieler)
    val gebaeude = (ort as? KartenOrt.Ecke)?.let { karte.belegung.eckenNachPosition[it.position] }
    if (stand.mk3 && stand.zonenwirtschaftAktiv && ort is KartenOrt.Feld &&
        karte.vorkommenAn(ort.position) == VorkommensArt.WASSEROEL) {
        val insel = stand.bohrinseln.firstOrNull { it.feld == ort.position }
        if (insel != null && (von != null || vorauswahl == null || vorauswahl == BauteilTyp.FRACHTSCHIFF))
            return oelauftraege(stand, insel, von, pruefeAbbruch)
        if (von != null) return hinweis("Baue zuerst eine Bohrinsel auf diesem Wasserölvorkommen.")
    }
    val hafen = gebaeude?.takeIf { it.typ.frachterLiegeplaetze > 0 && stand.mk3 && von == null }
    val frei = if (hafen == null) emptyList() else FlottenAuswertung.freieFrachter(stand, spieler)
    val kandidaten = when {
        von != null -> {
            if (ort !is KartenOrt.Ecke || ort == von) return hinweis(stand.frachterZielHinweis())
            listOf(SpielKartenWerkzeug.FRACHTSCHIFF)
        }
        ort is KartenOrt.Kante && ort.position in karte.belegung.kantenNachPosition ->
            listOf(SpielKartenWerkzeug.KANTE_ENTFERNEN)
        ort is KartenOrt.Kante -> listOf(SpielKartenWerkzeug.SCHIENE)
        gebaeude != null -> {
            if (gebaeude.besitzer != spieler) return hinweis("Dieser Standort gehört einem anderen Spieler.")
            if (gebaeude.zustand != BauwerkZustand.INTAKT) return hinweis("Der Standort ist nicht intakt.")
            buildList {
                if (gebaeude.typ == EckGebaeudeTyp.HAFEN || gebaeude.typ == EckGebaeudeTyp.GROSSHAFEN) {
                    if (!stand.mk3 || frei.any { it.heimathafen == gebaeude.position } &&
                        FlottenAuswertung.freieLiegeplaetze(stand, gebaeude) > 0)
                        add(SpielKartenWerkzeug.FRACHTSCHIFF)
                    if (stand.mk3) add(SpielKartenWerkzeug.FRACHTER_BAUEN)
                }
                if (gebaeude.typ == EckGebaeudeTyp.BAHNHOF || gebaeude.typ == EckGebaeudeTyp.HAFEN)
                    add(SpielKartenWerkzeug.AUFWERTEN)
            }
        }
        ort is KartenOrt.Ecke && stand.mk3 && vorauswahl == BauteilTyp.FRACHTSCHIFF ->
            listOf(SpielKartenWerkzeug.FRACHTSCHIFF)
        ort is KartenOrt.Ecke && stand.mk3 && KartenAuswertung.istHafenstandort(karte, ort.position) ->
            listOf(SpielKartenWerkzeug.HAFEN, SpielKartenWerkzeug.BAHNHOF)
        ort is KartenOrt.Ecke -> listOf(SpielKartenWerkzeug.BAHNHOF, SpielKartenWerkzeug.HAFEN)
        ort is KartenOrt.Feld && karte.vorkommenAn(ort.position) == VorkommensArt.WASSEROEL ->
            listOf(SpielKartenWerkzeug.BOHRTURM)
        ort is KartenOrt.Feld && stand.mk3 && stand.zonenwirtschaftAktiv && ort.position !in karte.landNachPosition ->
            return hinweis("Eine Bohrinsel braucht Wasseröl. Bauplätze findest du unter „Frachter & Öl“.")
        else -> planbareWerkzeugeAmOrt(ort)
    }
    var fehler: String? = null
    val optionen = kandidaten.mapNotNull { typ ->
        pruefeAbbruch()
        if (vorauswahl != null && when (vorauswahl) {
                BauteilTyp.FRACHTSCHIFF -> typ != SpielKartenWerkzeug.FRACHTER_BAUEN && typ != SpielKartenWerkzeug.FRACHTSCHIFF
                BauteilTyp.GROSSHAFEN -> typ != SpielKartenWerkzeug.AUFWERTEN || gebaeude?.typ != EckGebaeudeTyp.HAFEN
                BauteilTyp.GROSSBAHNHOF -> typ != SpielKartenWerkzeug.AUFWERTEN || gebaeude?.typ != EckGebaeudeTyp.BAHNHOF
                else -> typ.startBauteil != vorauswahl
            }) return@mapNotNull null
        if (typ == SpielKartenWerkzeug.FRACHTSCHIFF && von == null && gebaeude != null) return@mapNotNull Bauoption(typ)
        try {
            Bauoption(typ, bauauftrag(stand, ort, typ, von))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (fehler == null) fehler = e.message
            null
        }
    }
    if (hafen != null && (vorauswahl == null || vorauswahl == BauteilTyp.FRACHTSCHIFF)) {
        val info = stand.hafenInfo(hafen, frei)
        val alle = optionen + stand.seewegeAufheben(hafen)
        return if (alle.isEmpty()) hinweis(fehler ?: info) else Bauauswahl(alle, info = info)
    }
    return if (optionen.isNotEmpty()) Bauauswahl(optionen)
    else hinweis(fehler ?: "Hier ist kein passendes Bauvorhaben möglich.")
}

internal fun anschluesse(stand: SpielZustand, letzte: KartenKante, pruefeAbbruch: () -> Unit = {}): Set<KartenKante> =
    listOf(letzte.anfang, letzte.ende).flatMap { ecke ->
        angrenzendeFelder(ecke).flatMap { it.kanten() }.filter { it.anfang == ecke || it.ende == ecke }
    }.distinct().filterTo(linkedSetOf()) { kante ->
        pruefeAbbruch()
        kante != letzte && kante !in requireNotNull(stand.karte).belegung.kantenNachPosition && bauauswahl(stand, KartenOrt.Kante(kante)).optionen.isNotEmpty()
    }

/** Nur bis zum Ende der laufenden Phase. Keine SceneView-Objekte oder Activity-Referenzen halten. */
@Stable
class Bauzustand {
    internal var offen by mutableStateOf(false)
        private set
    internal var details by mutableStateOf(false)
    internal var entwurf by mutableStateOf(Bauentwurf())
        private set
    internal val auftraege get() = entwurf.auftraege
    internal var ort by mutableStateOf<KartenOrt?>(null)
        private set
    internal var von by mutableStateOf<KartenOrt.Ecke?>(null)
        private set
    internal var vorauswahl by mutableStateOf<BauteilTyp?>(null)
        private set
    internal var strecke by mutableStateOf(false)
        private set
    internal var fehler by mutableStateOf<String?>(null)
    internal val letzteKante get() = if (strecke) (auftraege.lastOrNull()?.ziel as? KartenOrt.Kante)?.position else null

    internal fun oeffnen(typ: BauteilTyp? = null) {
        auswahlBeenden()
        offen = true
        vorauswahl = typ
    }

    internal fun auswahlBeenden() {
        ort = null
        von = null
        vorauswahl = null
        strecke = false
        details = false
        fehler = null
    }

    internal fun minimieren() {
        auswahlBeenden()
        offen = false
    }

    internal fun verwerfen() {
        minimieren()
        entwurf = Bauentwurf()
    }

    internal fun tippen(ziel: KartenOrt, ringOffen: Boolean = false) {
        fehler = null
        ort = if (ringOffen && ort == ziel) null else ziel
    }

    internal fun waehlen(option: Bauoption, ziel: KartenOrt, basis: Bauentwurf) {
        if (!offen || details || ort != ziel || entwurf !== basis) return
        val auftrag = option.auftrag
        if (auftrag != null) {
            if (auftrag.ziel == ziel) hinzufuegen(auftrag)
        } else if (ziel is KartenOrt.Ecke && option.werkzeug == SpielKartenWerkzeug.FRACHTSCHIFF) {
            von = ziel
            ort = null
            vorauswahl = null
        }
    }

    internal fun hinzufuegen(auftrag: GeplanterBauauftrag) {
        val schiene = auftrag.werkzeug == SpielKartenWerkzeug.SCHIENE
        val bisher = entwurf.vorhaben
        entwurf = if (schiene && strecke) {
            Bauentwurf(bisher.dropLast(1) + Bauvorhaben(bisher.last().auftraege + auftrag))
        } else {
            Bauentwurf(bisher + Bauvorhaben(listOf(auftrag)))
        }
        auswahlBeenden()
        strecke = schiene
    }

    internal fun zurueck() {
        val bisher = entwurf.vorhaben
        val letztes = bisher.lastOrNull() ?: return
        val rest = letztes.auftraege.dropLast(1)
        val weiter = strecke && rest.isNotEmpty()
        entwurf = if (rest.isEmpty()) {
            Bauentwurf(bisher.dropLast(1))
        } else {
            Bauentwurf(bisher.dropLast(1) + Bauvorhaben(rest))
        }
        auswahlBeenden()
        strecke = weiter
    }

    internal fun entferne(gekuerzt: Bauentwurf) {
        entwurf = gekuerzt
        auswahlBeenden()
        details = true
    }
}

internal data class BauortPruefung(val auswahl: Bauauswahl, val fortsetzungen: Set<KartenKante>)

@Composable
internal fun pruefeBauort(stand: SpielZustand?, bau: Bauzustand): BauortPruefung? {
    val ziel = bau.ort
    val von = bau.von
    val typ = bau.vorauswahl
    val letzte = bau.letzteKante
    val basis = bau.entwurf
    if (stand == null || !bau.offen || ziel == null && letzte == null) return null
    // Der Schlüssel verwirft auch bereits veröffentlichte Ergebnisse einer früheren Auswahl.
    return key(de.teutonstudio.zentralbank.spielui.SpielUiReferenz(stand), ziel, von, typ, letzte, basis) {
        val pruefung by produceState<BauortPruefung?>(null) {
            val ergebnis = withContext(Dispatchers.Default) {
                val folge = letzte?.let { anschluesse(stand, it) { ensureActive() } }.orEmpty()
                val auswahl = when {
                    ziel == null -> Bauauswahl(emptyList())
                    letzte != null && (ziel !is KartenOrt.Kante || ziel.position !in folge) ->
                        Bauauswahl(emptyList(), "Eine markierte Anschlusskante wählen oder die Strecke beenden.")
                    else -> bauauswahl(stand, ziel, von, typ) { ensureActive() }
                }
                BauortPruefung(auswahl, folge)
            }
            val direkt = ergebnis.auswahl.optionen.singleOrNull()
            if (direkt != null && direkt.werkzeug != SpielKartenWerkzeug.KANTE_ENTFERNEN && ziel != null && (ziel is KartenOrt.Kante || von != null ||
                    typ != null && typ != BauteilTyp.FRACHTSCHIFF)) {
                bau.waehlen(direkt, ziel, basis)
            } else value = ergebnis
        }
        pruefung
    }
}
