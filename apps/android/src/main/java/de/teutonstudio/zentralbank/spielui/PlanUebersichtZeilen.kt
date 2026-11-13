package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.planung.PlanEintrag
import de.teutonstudio.zentralbank.fachlogik.planung.PlanKonflikt

internal sealed interface PlanUebersichtZeile {
    val schluessel: String

    data class Schritt(val nummer: Int, val eintrag: PlanEintrag) : PlanUebersichtZeile {
        override val schluessel = "eintrag:${eintrag.id.length}:${eintrag.id}:kopf"
    }
    data class Aktionen(val eintrag: PlanEintrag) : PlanUebersichtZeile {
        override val schluessel = "eintrag:${eintrag.id.length}:${eintrag.id}:aktionen"
    }
    data class Konflikt(override val schluessel: String, val konflikt: PlanKonflikt) : PlanUebersichtZeile
}

internal fun planUebersichtZeilen(eintraege: List<PlanEintrag>, konflikte: List<PlanKonflikt>): List<PlanUebersichtZeile> {
    val ids = eintraege.mapTo(hashSetOf()) { it.id }
    val zugeordnet = konflikte.groupBy { it.eintragId }
    return buildList {
        // Auch eine inzwischen entfernte Eintrags-ID darf ihre Fehlermeldung nicht verschlucken.
        konflikte.filter { it.eintragId.isEmpty() || it.eintragId !in ids }.forEachIndexed { index, konflikt ->
            add(PlanUebersichtZeile.Konflikt("global:$index", konflikt))
        }
        eintraege.forEachIndexed { index, eintrag ->
            add(PlanUebersichtZeile.Schritt(index + 1, eintrag))
            (if (eintrag.id.isEmpty()) emptyList() else zugeordnet[eintrag.id].orEmpty()).forEachIndexed { konfliktIndex, konflikt ->
                add(PlanUebersichtZeile.Konflikt("eintrag:${eintrag.id.length}:${eintrag.id}:konflikt:$konfliktIndex", konflikt))
            }
            add(PlanUebersichtZeile.Aktionen(eintrag))
        }
    }
}
