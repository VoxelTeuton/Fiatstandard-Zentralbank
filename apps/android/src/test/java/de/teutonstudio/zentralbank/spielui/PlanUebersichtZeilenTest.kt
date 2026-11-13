package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.planung.PlanEintrag
import de.teutonstudio.zentralbank.fachlogik.planung.PlanKonflikt
import org.junit.Assert.*
import org.junit.Test

class PlanUebersichtZeilenTest {
    private fun schritt(id: String) = PlanEintrag(id, SpielAktion.ZugBeenden)

    @Test fun tausendSchritteUndZwanzigtausendKonflikteBleibenVollstaendigUndGeordnet() {
        val eintraege = List(1000) { schritt("p$it") }
        val konflikte = List(10000) { PlanKonflikt("", "Global $it") } + List(10000) { PlanKonflikt("p999", "Schritt $it") }
        val zeilen = planUebersichtZeilen(eintraege, konflikte)
        assertEquals(22000, zeilen.size)
        assertEquals(konflikte, zeilen.filterIsInstance<PlanUebersichtZeile.Konflikt>().map { it.konflikt })
        val schritte = zeilen.filterIsInstance<PlanUebersichtZeile.Schritt>()
        assertEquals(eintraege, schritte.map { it.eintrag })
        assertEquals((1..1000).toList(), schritte.map { it.nummer })
        assertEquals(eintraege, zeilen.filterIsInstance<PlanUebersichtZeile.Aktionen>().map { it.eintrag })
        assertSame(eintraege.last(), (zeilen.last() as PlanUebersichtZeile.Aktionen).eintrag)
        assertEquals(22000, zeilen.map { it.schluessel }.distinct().size)
    }

    @Test fun gruppierungUndSchluesselBleibenBeiUmordnungEindeutig() {
        val eintraege = listOf("global:0", "a", "a:konflikt:0", "", "eintrag:1:a:kopf").map(::schritt)
        val konflikte = listOf(PlanKonflikt("a", "gleich"), PlanKonflikt("", "global"),
            PlanKonflikt("a", "gleich"), PlanKonflikt("entfernt", "nicht mehr zugeordnet"))
        val vorher = planUebersichtZeilen(eintraege, konflikte)
        assertEquals(vorher.size, vorher.map { it.schluessel }.distinct().size)
        assertEquals(4, vorher.filterIsInstance<PlanUebersichtZeile.Konflikt>().size)
        assertEquals(listOf("global", "nicht mehr zugeordnet"), vorher.take(2).map { (it as PlanUebersichtZeile.Konflikt).konflikt.meldung })
        val nachher = planUebersichtZeilen(eintraege.asReversed(), konflikte)
        eintraege.forEach { eintrag ->
            val a = vorher.filterIsInstance<PlanUebersichtZeile.Schritt>().single { it.eintrag.id == eintrag.id }
            val b = nachher.filterIsInstance<PlanUebersichtZeile.Schritt>().single { it.eintrag.id == eintrag.id }
            assertEquals(a.schluessel, b.schluessel)
        }
    }

    @Test fun leerePlanungUndNichtMehrZugeordneteKonflikteBleibenSichtbar() {
        assertTrue(planUebersichtZeilen(emptyList(), emptyList()).isEmpty())
        val konflikt = PlanKonflikt("entfernt", "Aktion nicht mehr ausführbar")
        val zeilen = planUebersichtZeilen(emptyList(), listOf(konflikt))
        assertEquals(listOf(konflikt), zeilen.filterIsInstance<PlanUebersichtZeile.Konflikt>().map { it.konflikt })
        assertTrue(zeilen.none { it is PlanUebersichtZeile.Aktionen })
    }
}
