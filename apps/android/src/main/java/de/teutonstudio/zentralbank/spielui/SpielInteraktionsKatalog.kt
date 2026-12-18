package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.FrachtRichtung
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId

/** Semantische, UI-neutrale Zuordnung der vom Server erlaubten Aktionen. */
sealed interface SpielInteraktionsBezug {
    data class KartenOrt(val ort: de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt) : SpielInteraktionsBezug
    data class Spieler(val spieler: SpielerId) : SpielInteraktionsBezug
    data class Angebot(val id: String) : SpielInteraktionsBezug
    data object Global : SpielInteraktionsBezug
    /** Absichtlich nicht direkt bedienbar, etwa eine interne Engine-Entscheidung. */
    data object KeineBenutzerInteraktion : SpielInteraktionsBezug
}

data class SpielInteraktion(
    val aktion: SpielAktion,
    val bezug: SpielInteraktionsBezug,
    val beschriftung: String,
)

object SpielInteraktionsKatalog {
    fun erstellen(aktionen: List<SpielAktion>): List<SpielInteraktion> =
        aktionen.map(::zuordnen)

    /**
     * Das erschöpfende `when` ist gewollt: ein neuer SpielAktion-Typ erzeugt
     * einen Compilerfehler, bis seine Benutzerinteraktion bewusst entschieden ist.
     */
    fun zuordnen(aktion: SpielAktion): SpielInteraktion = when (aktion) {
        is SpielAktion.LagerAktion.Verlagern -> ort(aktion, aktion.von, "Lagerbestand verlagern")
        is SpielAktion.LagerAktion.UeberschussBehandeln -> global(aktion, "Lagerüberschuss zuordnen")
        is SpielAktion.LagerAktion.Pluendern -> ort(aktion, aktion.lager, "Lager plündern")
        is SpielAktion.SpielerStilSetzen -> global(aktion, "Spielstil ändern")
        is SpielAktion.HauptbahnhofPlatzieren -> ort(aktion, KartenOrt.Ecke(aktion.ecke), "Hauptbahnhof platzieren")
        is SpielAktion.StartaufstellungBestaetigen -> global(aktion, "Aufstellung bestätigen")
        is SpielAktion.EckGebaeudeBauen -> ort(aktion, KartenOrt.Ecke(aktion.ecke), aktion.seeanschluss?.let {
            "Hafen über See · ${it.frachter} · Gegenhafen (${it.gegenhafen.x}, ${it.gegenhafen.y})"
        } ?: "${aktion.typ.name.lowercase().replace('_', ' ')} bauen")
        is SpielAktion.EckGebaeudeAufwerten -> ort(aktion, KartenOrt.Ecke(aktion.ecke), "Gebäude aufwerten")
        is SpielAktion.SchieneBauen -> ort(aktion, KartenOrt.Kante(aktion.kante), "Handelslinie bauen")
        is SpielAktion.AnlageErrichten -> ort(aktion, KartenOrt.Feld(aktion.feld), "Anlage errichten")
        is SpielAktion.BelegungAbreissen -> ort(aktion, aktion.ort, "Belegung entfernen")
        is SpielAktion.FrachtschiffBauen -> ort(aktion, KartenOrt.Ecke(aktion.hafen), "Frachtschiff bauen · 2 Stahl")
        is SpielAktion.SeewegEinrichten -> {
            val pfeil = when (aktion.richtung) {
                FrachtRichtung.BEIDE -> "↔"
                FrachtRichtung.A_NACH_B -> "→"
                FrachtRichtung.B_NACH_A -> "←"
            }
            val route = "(${aktion.hafenA.x}, ${aktion.hafenA.y}) $pfeil (${aktion.hafenB.x}, ${aktion.hafenB.y})"
            ort(aktion, KartenOrt.Ecke(aktion.hafenA), listOfNotNull("Seeweg einrichten", route, aktion.frachter).joinToString(" · "))
        }
        is SpielAktion.SeewegEntfernen -> SpielInteraktion(aktion, SpielInteraktionsBezug.Global, "Seeweg entfernen")
        is SpielAktion.Offshore -> ort(aktion, KartenOrt.Feld(aktion.feld), when (aktion) {
            is SpielAktion.Offshore.BohrinselBauen -> "Bohrinsel bauen"
            is SpielAktion.Offshore.OelauftragSetzen -> listOfNotNull("Ölauftrag einrichten",
                "Hafen (${aktion.hafen.x}, ${aktion.hafen.y})", aktion.vorhandenerFrachter).joinToString(" · ")
            is SpielAktion.Offshore.OelauftragEntfernen -> "Ölauftrag entfernen"
            is SpielAktion.Offshore.BohrinselUeberfallen -> "Bohrinsel überfallen"
        })
        is SpielAktion.KriegsEinheitBauen -> ort(aktion, KartenOrt.Kante(aktion.kante), "${aktion.typ.name.lowercase()} bauen")
        is SpielAktion.KriegsEinheitEinsetzen -> ort(aktion, aktion.ort, "Kriegseinheit einsetzen")
        is SpielAktion.KriegsEinheitBewegen -> ort(aktion, KartenOrt.Kante(aktion.naechsteKante), "Einheit bewegen")
        is SpielAktion.KriegsEinheitenBewegen -> ort(aktion, KartenOrt.Kante(aktion.naechsteKante), "Einheiten bewegen")
        is SpielAktion.VerwaltungsruineReparieren -> ort(aktion, KartenOrt.Ecke(aktion.ecke), "Verwaltungsruine reparieren")
        is SpielAktion.VerwaltungsruineAbreissen -> ort(aktion, KartenOrt.Ecke(aktion.ecke), "Verwaltungsruine abreißen")
        is SpielAktion.AnleiheEmittieren -> global(aktion, "Anleihe emittieren")
        is SpielAktion.AnleiheFreiwilligZurueckkaufen -> global(aktion, "Anleihe zurückkaufen")
        is SpielAktion.AnleiheAufstocken -> global(aktion, "Neuverschuldung")
        is SpielAktion.SchuldenstrichDurchfuehren -> global(aktion, "Schuldenstrich durchführen")
        is SpielAktion.HandelsangebotErstellen -> global(aktion,
            "${aktion.empfaenger?.wert ?: "Alle"} · " +
                if (aktion.geforderteRohstoffe.isNotEmpty()) "Kauf ${aktion.geforderteRohstoffe.warenText()} für ${aktion.angebotenerGeldbetrag.zuMarkString()}"
                else "Verkauf ${aktion.angeboteneRohstoffe.warenText()} für ${aktion.geforderterGeldbetrag.zuMarkString()}")
        is SpielAktion.HandelsangebotAnnehmen -> angebot(aktion, aktion.angebot.wert.toString(), "Handelsangebot annehmen")
        is SpielAktion.HandelsangebotAblehnen -> angebot(aktion, aktion.angebot.wert.toString(), "Handelsangebot ablehnen")
        is SpielAktion.HandelsangebotZurueckziehen -> angebot(aktion, aktion.angebot.wert.toString(), "Handelsangebot zurückziehen")
        is SpielAktion.AnleihenangebotErstellen -> global(aktion, "Anleihenangebot erstellen")
        is SpielAktion.AnleihenangebotAnnehmen -> angebot(aktion, aktion.angebot.wert.toString(), "Anleihenangebot annehmen")
        is SpielAktion.AnleihenangebotAblehnen -> angebot(aktion, aktion.angebot.wert.toString(), "Anleihenangebot ablehnen")
        is SpielAktion.AnleihenangebotZurueckziehen -> angebot(aktion, aktion.angebot.wert.toString(), "Anleihenangebot zurückziehen")
        is SpielAktion.ProzugBeginnen -> global(aktion, "Prozug beginnen")
        is SpielAktion.VerarbeitungAusfuehren -> ort(aktion, KartenOrt.Feld(aktion.feld),
            aktion.zutat?.let { "${it.name.lowercase().replaceFirstChar(Char::uppercase)} zu Nahrung" } ?: "Verarbeitung ausführen")
        is SpielAktion.VerwaltungsstandortVersorgen -> ort(aktion, KartenOrt.Ecke(aktion.ecke), "Verwaltungsstandort versorgen")
        is SpielAktion.VerbindlichkeitBegleichen -> global(aktion, "Verbindlichkeit begleichen")
        is SpielAktion.ProzugVarianteAnwenden -> global(aktion, "Prozug-Variante anwenden")
        is SpielAktion.ProzugAbschliessen -> global(aktion, "Prozug abschließen")
        is SpielAktion.ZahlungsunfaehigkeitFeststellen -> global(aktion, "Zahlungsunfähigkeit feststellen")
        SpielAktion.ZugBeenden -> global(aktion, "Zug beenden")
        is SpielAktion.WarenkorbAendern -> global(aktion, "Vergleichskorb ändern")
        is SpielAktion.RohstoffHandeln -> SpielInteraktion(aktion, SpielInteraktionsBezug.KeineBenutzerInteraktion, "Direkthandel")
        is SpielAktion.MitAuslandHandeln -> global(aktion, "Mit Ausland handeln")
        is SpielAktion.KriegErklaeren -> spieler(aktion, aktion.verteidiger, "Krieg erklären")
        is SpielAktion.KriegsAllianzBeitreten -> global(aktion, "Kriegsallianz beitreten")
        is SpielAktion.WaffenstillstandAnbieten -> spieler(aktion, aktion.gegner, "Waffenstillstand anbieten")
        is SpielAktion.WaffenstillstandAnnehmen -> spieler(aktion, aktion.von, "Waffenstillstand annehmen")
        is SpielAktion.WaffenstillstandAblehnen -> spieler(aktion, aktion.von, "Waffenstillstand ablehnen")
        is SpielAktion.WaffenstillstandZurueckziehen -> spieler(aktion, aktion.an, "Waffenstillstandsangebot zurückziehen")
        is SpielAktion.KriegKapitulieren -> global(aktion, "Kapitulation erklären")
        is SpielAktion.FriedensvertragVorschlagen -> global(aktion, "Friedensvertrag vorschlagen")
        is SpielAktion.KriegsurkundeBeantworten -> global(aktion, if (aktion.ablehnen) "Frieden ablehnen" else "Urkunde unterzeichnen")
        is SpielAktion.FriedensvertragAnnehmen -> global(aktion, "Friedensvertrag annehmen")
        is SpielAktion.UnabhaengigenFriedenSchliessen -> spieler(aktion, aktion.gegner, "Unabhängigen Frieden schließen")
        is SpielAktion.RessourcenUebertragen -> spieler(aktion, aktion.empfaenger, "Ressourcen übertragen")
    }

    private fun ort(aktion: SpielAktion, ort: KartenOrt, text: String) =
        SpielInteraktion(aktion, SpielInteraktionsBezug.KartenOrt(ort), text)
    private fun spieler(aktion: SpielAktion, spieler: SpielerId, text: String) =
        SpielInteraktion(aktion, SpielInteraktionsBezug.Spieler(spieler), text)
    private fun angebot(aktion: SpielAktion, id: String, text: String) =
        SpielInteraktion(aktion, SpielInteraktionsBezug.Angebot(id), text)
    private fun global(aktion: SpielAktion, text: String) =
        SpielInteraktion(aktion, SpielInteraktionsBezug.Global, text)
}
