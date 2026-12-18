package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.*

internal enum class PlanStatus(val titel: String) {
    ALLES("Alles"), GEPLANT("Geplant"), UNGEPLANT("Ungeplant");

    fun zeigt(geplant: Boolean) = this == ALLES || geplant == (this == GEPLANT)
}

internal enum class PlanOrdnung(val titel: String) {
    FOLGE("Zugfolge"), ZONE("Zone"), AKTIVITAET("Aktivität"), ROHSTOFFE("Rohstoffe")
}

internal sealed interface PlanPosten {
    val key: String
    data class Kopf(val titel: String) : PlanPosten { override val key = "kopf:$titel" }
    data class Standort(val ort: VerwaltungsVerpflichtung) : PlanPosten {
        override val key = "ort:${ort.id.ecke}"
    }
    data class Zahlung(val pflicht: FaelligeVerbindlichkeit) : PlanPosten {
        override val key = "zahlung:${pflicht.id}"
    }
    data class Schritt(val gruppe: PlanGruppe) : PlanPosten {
        override val key = if (gruppe.bauplanNummer != null) "bauplan:${gruppe.erster.eintrag.bauplan!!.id}"
            else "schritt:${gruppe.erster.eintrag.id}"
    }
}

private fun PlanEintrag.aktivitaet() = when (val a = aktion) {
    is SpielAktion.VerarbeitungAusfuehren -> "Verarbeitung"
    is SpielAktion.MitAuslandHandeln, is SpielAktion.HandelsangebotAnnehmen, is SpielAktion.RohstoffHandeln -> "Handel"
    is SpielAktion.LagerAktion -> "Lager"
    is SpielAktion.AnleiheEmittieren, is SpielAktion.AnleiheAufstocken, is SpielAktion.AnleiheFreiwilligZurueckkaufen,
    is SpielAktion.AnleihenangebotAnnehmen, null -> "Anleihen"
    else -> when {
        kategorie() == PlanFilter.MILITAER -> "Militär"
        a.baukosten().isNotEmpty() || bauplan != null || a is SpielAktion.BelegungAbreissen -> "Bauen"
        else -> "Weitere Aktionen"
    }
}

private fun Set<Rohstoff>.gruppenname() = map { it.titel() }.sorted().joinToString(" · ").ifBlank { "Ohne Rohstoffe" }

/** Auch ausgeschaltete Schritte bleiben in ihrer Warengruppe, obwohl ihre Buchung null ist. */
private fun PlanZeile.waren(betriebe: Map<KartenFeld, BauteilTyp>): Set<Rohstoff> = when (val a = eintrag.aktion) {
    is SpielAktion.MitAuslandHandeln -> setOf(a.rohstoff)
    is SpielAktion.RohstoffHandeln -> setOf(a.rohstoff)
    is SpielAktion.VerarbeitungAusfuehren -> betriebe[a.feld]?.ertrag?.keys ?: aenderung?.rohstoffe.orEmpty().keys
    is SpielAktion.KriegsEinheitBauen -> a.typ.bauKosten().keys
    is SpielAktion.LagerAktion.Verlagern -> a.mengen.keys
    is SpielAktion.LagerAktion.Pluendern -> a.mengen.keys
    is SpielAktion.LagerAktion.UeberschussBehandeln -> a.exportieren.keys + a.entsorgen.keys
    else -> a?.baukosten().orEmpty().ifEmpty { aenderung?.rohstoffe.orEmpty() }.keys
}

/** Nur die Anzeige sortieren. Jede Zeile hat genau eine Gruppe und behält ihre Zugnummer. */
internal fun planPosten(
    zeilen: List<PlanZeile>, bereich: Bereichsplan?, unversorgt: Set<KartenEcke>,
    status: PlanStatus, filter: PlanFilter, ordnung: PlanOrdnung, bauplaene: List<String>,
): List<PlanPosten> {
    val schritte = zeilen.filter {
        status.zeigt(it.geplant) && (filter == PlanFilter.ALLE || it.eintrag.kategorie() == filter)
    }
    if (ordnung == PlanOrdnung.FOLGE) return planGruppen(schritte).mitBauplaenen(bauplaene).map { PlanPosten.Schritt(it) }
    val zonen = bereich?.pflichten.orEmpty().associate { it.id.ecke to it.name() }
    val betriebe = bereich?.laufgrenzen.orEmpty().associate { it.feld to it.typ }
    val gruppen = linkedMapOf<String, MutableList<PlanPosten>>()
    fun einordnen(titel: String, posten: PlanPosten) { gruppen.getOrPut(titel) { mutableListOf() }.add(posten) }
    if (bereich != null && filter != PlanFilter.MILITAER) {
        for (v in bereich.pflichten) if (status.zeigt(v.id.ecke !in unversorgt)) {
            val titel = when (ordnung) {
                PlanOrdnung.ZONE -> v.name()
                PlanOrdnung.ROHSTOFFE -> (v.bedarf.keys + v.eigenversorgung.keys + v.auszahlbarerErtrag.keys).gruppenname()
                else -> "Instandhaltung"
            }
            einordnen(titel, PlanPosten.Standort(v))
        }
        if (status.zeigt(true)) for (zahlung in bereich.zahlungen) {
            einordnen(if (ordnung == PlanOrdnung.AKTIVITAET) "Anleihen" else "Reichskonto", PlanPosten.Zahlung(zahlung))
        }
    }
    for (gruppe in planGruppen(schritte)) {
        val zeile = gruppe.erster
        val titel = when (ordnung) {
            PlanOrdnung.ZONE -> zonen[zeile.zone] ?: bereich?.name ?: "Überregional"
            PlanOrdnung.ROHSTOFFE -> zeile.waren(betriebe).gruppenname()
            else -> zeile.eintrag.aktivitaet()
        }
        einordnen(titel, PlanPosten.Schritt(gruppe))
    }
    return gruppen.toSortedMap().flatMap { (titel, posten) -> listOf(PlanPosten.Kopf(titel)) + posten }
}

internal fun planAuftrag(geplant: Boolean, ort: KartenEcke? = null, schritte: Set<String> = emptySet()) =
    Bereichsauftrag(if (geplant) Bereichsauftrag.Art.EINPLANEN else Bereichsauftrag.Art.AUSPLANEN, ort, schritte)
