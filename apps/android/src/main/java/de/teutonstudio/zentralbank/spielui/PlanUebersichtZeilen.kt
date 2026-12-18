package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.PlanBestand
import de.teutonstudio.zentralbank.fachlogik.planung.PlanEintrag
import de.teutonstudio.zentralbank.fachlogik.planung.PlanKonflikt

/** Nur die Anzeige wird gruppiert. Jeder Schritt behält seine Nummer und seine eigene Bestandsänderung. */
internal class PlanGruppe(val schritte: List<PlanZeile>, val bauplanNummer: Int? = null) {
    val erster = schritte.first()
    val feld = (erster.eintrag.aktion as? SpielAktion.VerarbeitungAusfuehren)?.feld
    val laeufe = schritte.sumOf { (it.eintrag.aktion as? SpielAktion.VerarbeitungAusfuehren)?.laeufe?.toLong() ?: 0L }
    val aenderung = if (schritte.size == 1) erster.aenderung else summe()

    fun schritt(id: String?) = if (id == null) null else schritte.firstOrNull { it.eintrag.id == id }

    private fun summe(): PlanBestand? {
        var geld = Geld.NULL
        val mengen = mutableMapOf<Rohstoff, Int>()
        for (schritt in schritte) {
            val delta = schritt.aenderung ?: return null
            geld += delta.geld
            for ((art, menge) in delta.rohstoffe) mengen[art] = mengen.getOrDefault(art, 0) + menge
        }
        return PlanBestand(geld, mengen.filterValues { it != 0 })
    }
}

/** Am ersten Vorkommen einordnen, auch wenn zwischendurch andere Gebäude an der Reihe sind. */
internal fun planGruppen(zeilen: List<PlanZeile>): List<PlanGruppe> {
    val gruppen = mutableListOf<List<PlanZeile>>()
    val jeFeld = mutableMapOf<Pair<KartenFeld, Boolean>, MutableList<PlanZeile>>()
    for (zeile in zeilen) {
        when (val aktion = zeile.eintrag.aktion) {
            is SpielAktion.VerarbeitungAusfuehren -> {
                val gruppe = jeFeld.getOrPut(aktion.feld to zeile.geplant) {
                    mutableListOf<PlanZeile>().also { gruppen.add(it) }
                }
                gruppe.add(zeile)
                continue
            }
            is SpielAktion.BelegungAbreissen -> (aktion.ort as? KartenOrt.Feld)?.let { ort ->
                jeFeld.remove(ort.position to true)
                jeFeld.remove(ort.position to false)
            }
            is SpielAktion.AnlageErrichten -> {
                jeFeld.remove(aktion.feld to true)
                jeFeld.remove(aktion.feld to false)
            }
            else -> Unit
        }
        gruppen.add(listOf(zeile))
    }
    return gruppen.map(::PlanGruppe)
}

/** Die ID kommt aus der Übernahme, unabhängig von benachbarten Plänen oder später gelöschten Zeilen. */
internal fun List<PlanGruppe>.mitBauplaenen(offen: List<String>): List<PlanGruppe> {
    val plaene = filter { it.erster.eintrag.bauplan != null }.groupBy { it.erster.eintrag.bauplan!!.id }
    if (plaene.isEmpty()) return this
    val nummern = plaene.keys.withIndex().associate { it.value to it.index + 1 }
    return buildList {
        for (gruppe in this@mitBauplaenen) {
            val id = gruppe.erster.eintrag.bauplan?.id
            if (id == null) add(gruppe) else {
                val teile = plaene.getValue(id)
                if (gruppe === teile.first()) add(PlanGruppe(teile.flatMap { it.schritte }, nummern.getValue(id)))
                if (id in offen) add(gruppe)
            }
        }
    }
}

internal fun PlanGruppe.bauplanTitel(offen: Boolean): String {
    val vorhaben = schritte.mapNotNull { it.eintrag.bauplan?.vorhaben }.toSet()
    val anzahl = vorhaben.count { it > 0 }
    val zukauf = if (0 in vorhaben) " · Zukauf" else ""
    return "${if (offen) "▾" else "▸"} Bauplan $bauplanNummer · $anzahl Vorhaben$zukauf"
}

internal fun PlanEintrag.bauHinweis(): String? = bauplan?.let {
    when {
        it.vorhaben == 0 -> "Zukauf"
        it.abschnitt != null -> "Strecke ${it.vorhaben} · Abschnitt ${it.abschnitt}"
        else -> "Vorhaben ${it.vorhaben}"
    }
}

internal fun List<String>.umschalten(id: String) = if (id in this) this - id else this + id

internal sealed interface PlanUebersichtZeile {
    val schluessel: String

    data class Baukopf(val gruppe: PlanGruppe) : PlanUebersichtZeile {
        val id = requireNotNull(gruppe.erster.eintrag.bauplan).id
        override val schluessel = "bauplan:$id"
    }
    data class Schritt(val gruppe: PlanGruppe) : PlanUebersichtZeile {
        val nummer = gruppe.erster.nummer
        val eintrag = gruppe.erster.eintrag
        override val schluessel = "eintrag:${eintrag.id.length}:${eintrag.id}:kopf"
    }
    data class Aktionen(val gruppe: PlanGruppe) : PlanUebersichtZeile {
        val eintrag = gruppe.erster.eintrag
        override val schluessel = "eintrag:${eintrag.id.length}:${eintrag.id}:aktionen"
    }
    data class Konflikt(override val schluessel: String, val konflikt: PlanKonflikt) : PlanUebersichtZeile
}

internal fun planUebersichtZeilen(
    eintraege: List<PlanEintrag>, konflikte: List<PlanKonflikt>, offeneBauplaene: List<String> = emptyList(),
): List<PlanUebersichtZeile> {
    val ids = eintraege.mapTo(hashSetOf()) { it.id }
    val zugeordnet = konflikte.groupBy { it.eintragId }
    return buildList {
        // Auch eine inzwischen entfernte Eintrags-ID darf ihre Fehlermeldung nicht verschlucken.
        konflikte.filter { it.eintragId.isEmpty() || it.eintragId !in ids }.forEachIndexed { index, konflikt ->
            add(PlanUebersichtZeile.Konflikt("global:$index", konflikt))
        }
        val schritte = eintraege.mapIndexed { index, eintrag -> PlanZeile(index + 1, eintrag, null) }
        for (gruppe in planGruppen(schritte).mitBauplaenen(offeneBauplaene)) {
            if (gruppe.bauplanNummer != null) {
                val kopf = PlanUebersichtZeile.Baukopf(gruppe)
                add(kopf)
                if (kopf.id in offeneBauplaene) continue
            } else add(PlanUebersichtZeile.Schritt(gruppe))
            for (schritt in gruppe.schritte) {
                val id = schritt.eintrag.id
                if (id.isEmpty()) continue
                zugeordnet[id]?.forEachIndexed { index, konflikt ->
                    add(PlanUebersichtZeile.Konflikt("eintrag:${id.length}:$id:konflikt:$index", konflikt))
                }
            }
            if (gruppe.bauplanNummer == null) add(PlanUebersichtZeile.Aktionen(gruppe))
        }
    }
}
