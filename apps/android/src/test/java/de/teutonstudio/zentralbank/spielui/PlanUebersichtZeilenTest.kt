package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.*
import org.junit.Assert.*
import org.junit.Test

class PlanUebersichtZeilenTest {
    private fun schritt(id: String) = PlanEintrag(id, SpielAktion.ZugBeenden)

    private val feld = KartenFeld(2, 4, DreieckHaelfte.OBEN)
    private val fisch = SpielAktion.VerarbeitungAusfuehren(1, feld, 2, Rohstoff.FISCH)
    private val fleisch = fisch.copy(laeufe = 1, zutat = Rohstoff.FLEISCH)

    @Test fun statusUndGruppierungErhaltenStandorteUndUrspruenglicheZugnummern() {
        val ort = KartenEcke(2, 4)
        val v = VerwaltungsVerpflichtung(VerwaltungsVerpflichtungId(1, ort),
            EckGebaeudeTyp.BAHNHOF, mapOf(Rohstoff.KOHLE to 1))
        val stand = PlanBestand(Geld.NULL, emptyMap())
        val bereich = Bereichsplan(null, setOf(ort), 0, emptyMap(), listOf(v), emptyList(),
            emptyMap(), mapOf("a" to stand, "b" to stand, "c" to stand), stand,
            laufgrenzen = listOf(Laufgrenze(feld, ort, BauteilTyp.METZGER, 0, 0)),
            zonen = mapOf("a" to ort, "b" to ort))
        val plan = PhasenPlan(SpielerId("Anna"), 1, ZugPhase.Zug, 0,
            listOf(PlanEintrag("a", fisch), PlanEintrag("b", fleisch, geplant = false), schritt("c")),
            unversorgt = setOf(ort))
        val verlauf = PlanVerlauf(stand, emptyMap(), bereiche = listOf(bereich))
        fun posten(p: PhasenPlan, status: PlanStatus, ordnung: PlanOrdnung) =
            planPosten(planZeilen(p, verlauf), bereich, p.unversorgt, status, PlanFilter.ALLE, ordnung, emptyList())
        fun List<PlanPosten>.nummern() = filterIsInstance<PlanPosten.Schritt>()
            .flatMap { it.gruppe.schritte }.map { it.nummer }.sorted()
        for (ordnung in PlanOrdnung.entries) {
            assertEquals(listOf(1, 2, 3), posten(plan, PlanStatus.ALLES, ordnung).nummern())
            assertEquals(listOf(3), posten(plan, PlanStatus.GEPLANT, ordnung).nummern())
            val aus = posten(plan, PlanStatus.UNGEPLANT, ordnung)
            assertEquals(listOf(1, 2), aus.nummern())
            if (ordnung != PlanOrdnung.FOLGE) assertEquals(v, aus.filterIsInstance<PlanPosten.Standort>().single().ort)
            assertEquals(listOf(2), posten(plan.copy(unversorgt = emptySet()), PlanStatus.UNGEPLANT, ordnung).nummern())
        }
        fun titel(ordnung: PlanOrdnung) = posten(plan, PlanStatus.UNGEPLANT, ordnung)
            .filterIsInstance<PlanPosten.Kopf>().map { it.titel }
        assertEquals(listOf(v.name()), titel(PlanOrdnung.ZONE))
        assertEquals(listOf("Instandhaltung", "Verarbeitung"), titel(PlanOrdnung.AKTIVITAET))
        assertEquals(listOf("Kohle", "Nahrung"), titel(PlanOrdnung.ROHSTOFFE))
    }

    @Test fun bauplaeneBleibenGetrenntUndEinzelneZeilenBehaltenDieReihenfolge() {
        val eintraege = listOf(
            schritt("e").copy(bauplan = BauplanZeile("a", 0)),
            schritt("s1").copy(bauplan = BauplanZeile("a", 1, 1)),
            schritt("s2").copy(bauplan = BauplanZeile("a", 1, 2)),
            schritt("h").copy(bauplan = BauplanZeile("a", 2)),
            schritt("b").copy(bauplan = BauplanZeile("b", 1)),
            schritt("frei"),
        )
        val gruppen = planGruppen(eintraege.mapIndexed { i, e ->
            PlanZeile(i + 1, e, PlanBestand(Geld.NULL, mapOf(Rohstoff.BRETTER to -1)))
        })
        val zu = gruppen.mitBauplaenen(emptyList())
        assertEquals(listOf(1, 2, null), zu.map { it.bauplanNummer })
        assertEquals(-4, zu.first().aenderung!!.rohstoffe[Rohstoff.BRETTER])
        assertEquals("▸ Bauplan 1 · 2 Vorhaben · Zukauf", zu.first().bauplanTitel(false))
        val offen = (gruppen - gruppen[1]).mitBauplaenen(listOf("a"))
        assertEquals(listOf("e", "s2", "h", "frei"), offen.filter { it.bauplanNummer == null }.map { it.erster.eintrag.id })
        assertEquals("Strecke 1 · Abschnitt 2", offen[2].erster.eintrag.bauHinweis())
        val fehler = PlanKonflikt("s2", "Anschluss fehlt")
        for (sichtbar in listOf(emptyList(), listOf("a"))) {
            val zeilen = planUebersichtZeilen(eintraege, listOf(fehler), sichtbar)
            assertEquals(2, zeilen.filterIsInstance<PlanUebersichtZeile.Baukopf>().size)
            assertEquals(fehler, zeilen.filterIsInstance<PlanUebersichtZeile.Konflikt>().single().konflikt)
            assertEquals(zeilen.size, zeilen.distinctBy { it.schluessel }.size)
        }
    }

    @Test fun verarbeitungSummiertNurDieSchritteDesselbenGebaeudes() {
        val plan = PhasenPlan(SpielerId("Anna"), 1, ZugPhase.Zug, 0, listOf(
            PlanEintrag("a", fisch),
            PlanEintrag("b", fleisch.copy(feld = feld.copy(haelfte = DreieckHaelfte.UNTEN))),
            PlanEintrag("c", fleisch),
        ))
        fun stand(fisch: Int, fleisch: Int, nahrung: Int) = PlanBestand(Geld.NULL,
            mapOf(Rohstoff.FISCH to fisch, Rohstoff.FLEISCH to fleisch, Rohstoff.NAHRUNG to nahrung))
        val verlauf = PlanVerlauf(stand(2, 2, 0),
            mapOf("a" to stand(0, 2, 2), "b" to stand(0, 1, 3), "c" to stand(0, 0, 4)))
        val gruppen = planGruppen(planZeilen(plan, verlauf))
        assertEquals(listOf(1, 2), gruppen.map { it.erster.nummer })
        assertEquals(listOf(1, 3), gruppen.first().schritte.map { it.nummer })
        assertEquals(3L, gruppen.first().laeufe)
        assertEquals(stand(-2, -1, 3), gruppen.first().aenderung)
        assertEquals(1, gruppen.last().aenderung?.rohstoffe?.get(Rohstoff.NAHRUNG))
        assertEquals(stand(0, 0, 4), verlauf.ergebnis(plan))
        val luecke = verlauf.copy(nachSchritt = verlauf.nachSchritt - "c")
        assertNull(planGruppen(planZeilen(plan, luecke)).first().aenderung)
    }

    @Test fun ohneZwischenstaendeBleibenKonflikteUndEinzelschritteErreichbar() {
        val eintraege = listOf(PlanEintrag("a", fisch), schritt("b"), PlanEintrag("c", fleisch))
        val konflikt = PlanKonflikt("c", "Keine Läufe übrig")
        val zeilen = planUebersichtZeilen(eintraege, listOf(konflikt))
        assertEquals(listOf("a", "b"), zeilen.filterIsInstance<PlanUebersichtZeile.Schritt>().map { it.eintrag.id })
        assertEquals(konflikt, (zeilen[1] as PlanUebersichtZeile.Konflikt).konflikt)
        val gruppe = (zeilen[2] as PlanUebersichtZeile.Aktionen).gruppe
        assertSame(eintraege.last(), gruppe.schritt("c")?.eintrag)
        assertNull(gruppe.aenderung)
    }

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
