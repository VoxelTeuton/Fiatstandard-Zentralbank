package de.teutonstudio.zentralbank.simulation

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.Zufallsquelle
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt

interface SpielAgent {
    val name: String

    fun waehleAktion(
        entscheidungspunkt: Entscheidungspunkt,
        zufall: Zufallsquelle,
    ): SpielAktion
}

class ZufallsAgent : SpielAgent {
    override val name: String = "zufall"

    override fun waehleAktion(
        entscheidungspunkt: Entscheidungspunkt,
        zufall: Zufallsquelle,
    ): SpielAktion {
        val aktionen = entscheidungspunkt.aktionsRaum.aktionen
        require(aktionen.isNotEmpty()) { "Es gibt keine auswählbare Aktion." }
        aktionen.firstOrNull { it is SpielAktion.ZahlungsunfaehigkeitFeststellen }?.let { return it }
        aktionen.firstOrNull { it is SpielAktion.ProzugAbschliessen }?.let { return it }
        aktionen.firstOrNull { it is SpielAktion.ZugBeenden }?.let { return it }
        // Erst den Aktionstyp, dann einen konkreten legalen Kandidaten ziehen. Dadurch wird eine
        // Phase nicht allein deshalb praktisch unendlich, weil ein Typ viele Kartenparameter hat.
        val gruppen = aktionen.groupBy { it::class.qualifiedName.orEmpty() }
            .toSortedMap().values.toList()
        val gruppe = gruppen[zufall.naechsteGanzzahl(gruppen.size)]
        return gruppe[zufall.naechsteGanzzahl(gruppe.size)]
    }
}

class SicherheitsAgent : SpielAgent {
    override val name: String = "sicherheit"

    override fun waehleAktion(
        entscheidungspunkt: Entscheidungspunkt,
        zufall: Zufallsquelle,
    ): SpielAktion {
        val aktionen = entscheidungspunkt.aktionsRaum.aktionen
        fun erste(predicate: (SpielAktion) -> Boolean) = aktionen.firstOrNull(predicate)
        if (entscheidungspunkt.beobachtung.zug?.phase == ZugPhase.Zug) {
            erste { it is SpielAktion.WaffenstillstandAnnehmen }?.let { return it }
            erste { it == SpielAktion.ZugBeenden }?.let { return it }
            erste { it is SpielAktion.ZahlungsunfaehigkeitFeststellen }?.let { return it }
            erste { it is SpielAktion.LagerAktion.UeberschussBehandeln }?.let { return it }
            val fehlt = entscheidungspunkt.beobachtung.eigeneWirtschaft.rohstoffe
                .filter { it.menge < 0 }.map { it.rohstoff }
            if (fehlt.isNotEmpty()) {
                erste { it is SpielAktion.MitAuslandHandeln && it.art == AussenhandelsArt.IMPORT &&
                    it.rohstoff in fehlt }?.let { return it }
                erste { it is SpielAktion.KriegKapitulieren }?.let { return it }
            }
        }
        if (entscheidungspunkt.beobachtung.zug?.phase == ZugPhase.Epizug) {
            return erste { it is SpielAktion.WaffenstillstandAnnehmen }
                ?: erste { it is SpielAktion.VerwaltungsruineReparieren }
                ?: erste { it is SpielAktion.ZugBeenden }
                ?: aktionen.first()
        }
        if (entscheidungspunkt.zahlungsfaehigkeitsPlan?.kapitulationNoetig == true) {
            erste { it is SpielAktion.KriegKapitulieren }?.let { return it }
        }
        val bestaende = entscheidungspunkt.beobachtung.eigeneWirtschaft.rohstoffe
            .associate { it.rohstoff to it.menge }
        val import = aktionen.filterIsInstance<SpielAktion.MitAuslandHandeln>()
            .filter { it.art == AussenhandelsArt.IMPORT }
            .minWithOrNull(compareBy({ bestaende.getOrDefault(it.rohstoff, 0) }, { it.rohstoff.name }))
        val export = aktionen.filterIsInstance<SpielAktion.MitAuslandHandeln>()
            .filter { it.art == AussenhandelsArt.EXPORT }
            .maxWithOrNull(compareBy({ bestaende.getOrDefault(it.rohstoff, 0) }, { it.rohstoff.name }))
        return erste { it is SpielAktion.ProzugBeginnen }
            ?: erste { it is SpielAktion.VerbindlichkeitBegleichen }
            ?: erste { it is SpielAktion.VerwaltungsstandortVersorgen }
            ?: erste { it is SpielAktion.VerarbeitungAusfuehren }
            ?: erste { it is SpielAktion.ProzugAbschliessen }
            ?: erste { it is SpielAktion.HandelsangebotAnnehmen }
            ?: import
            ?: export
            ?: erste { it is SpielAktion.AnleiheAufstocken }
            ?: erste { it is SpielAktion.AnleiheEmittieren }
            ?: erste { it is SpielAktion.KriegKapitulieren }
            ?: erste { it is SpielAktion.SchuldenstrichDurchfuehren }
            ?: erste { it is SpielAktion.ZahlungsunfaehigkeitFeststellen }
            ?: erste { it is SpielAktion.ZugBeenden }
            ?: aktionen.first()
    }
}

class WirtschaftsAgent : SpielAgent {
    override val name: String = "wirtschaft"

    override fun waehleAktion(
        entscheidungspunkt: Entscheidungspunkt,
        zufall: Zufallsquelle,
    ): SpielAktion {
        val bewertet = entscheidungspunkt.aktionsRaum.aktionen.map { aktion ->
            aktion to prioritaet(aktion, entscheidungspunkt)
        }
        return bewertet.maxWithOrNull(
            compareBy<Pair<SpielAktion, Int>> { it.second }
                .thenByDescending { it.first::class.simpleName.orEmpty() },
        )?.first ?: error("Es gibt keine auswählbare Aktion.")
    }

    private fun prioritaet(aktion: SpielAktion, punkt: Entscheidungspunkt): Int = when (aktion) {
        SpielAktion.ZugBeenden -> 950
        is SpielAktion.VerbindlichkeitBegleichen -> 1_000
        is SpielAktion.VerwaltungsstandortVersorgen -> 950
        is SpielAktion.VerarbeitungAusfuehren -> 900
        is SpielAktion.ProzugAbschliessen -> 850
        is SpielAktion.ZahlungsunfaehigkeitFeststellen -> 840
        is SpielAktion.MitAuslandHandeln -> if (punkt.beobachtung.zug?.phase == ZugPhase.Prozug) 750 else 50
        is SpielAktion.AnleiheAufstocken -> if (punkt.beobachtung.zug?.phase == ZugPhase.Prozug) 740 else 40
        is SpielAktion.AnleiheEmittieren -> if (punkt.beobachtung.zug?.phase == ZugPhase.Prozug) 730 else 30
        is SpielAktion.SchuldenstrichDurchfuehren -> 720
        is SpielAktion.KriegKapitulieren -> 710
        is SpielAktion.HandelsangebotAnnehmen -> 700
        is SpielAktion.AnlageErrichten -> 600
        is SpielAktion.EckGebaeudeBauen -> 550
        is SpielAktion.EckGebaeudeAufwerten -> 525
        is SpielAktion.SchieneBauen -> 500
        is SpielAktion.HandelsangebotErstellen ->
            if (punkt.beobachtung.angebote.isEmpty()) 350 else 50
        else -> 0
    }

    private fun prozugIstNichtMehrErfuellbar(punkt: Entscheidungspunkt): Boolean {
        if (punkt.beobachtung.zug?.phase != ZugPhase.Prozug) return false
        return punkt.aktionsRaum.aktionen.none { aktion ->
            aktion is SpielAktion.VerbindlichkeitBegleichen ||
                aktion is SpielAktion.VerwaltungsstandortVersorgen ||
                aktion is SpielAktion.VerarbeitungAusfuehren ||
                aktion is SpielAktion.ProzugAbschliessen
        }
    }
}

class AggressiverHeuristikAgent : SpielAgent {
    override val name: String = "aggressiv"
    private val sicherheit = SicherheitsAgent()

    override fun waehleAktion(
        entscheidungspunkt: Entscheidungspunkt,
        zufall: Zufallsquelle,
    ): SpielAktion {
        val aktionen = entscheidungspunkt.aktionsRaum.aktionen
        if (SpielAktion.ZugBeenden !in aktionen) return sicherheit.waehleAktion(entscheidungspunkt, zufall)
        val stand = entscheidungspunkt.zustand
        val engine = de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine(false)
        // Ein freiwilliger Schritt darf die bereits gedeckten Fixkosten nicht gefährden.
        return aktionen.sortedByDescending {
            when (it) {
                is SpielAktion.KriegsEinheitenBewegen -> 1_000
                is SpielAktion.KriegsEinheitBewegen -> 950
                is SpielAktion.KriegsEinheitBauen -> 900
                is SpielAktion.KriegErklaeren -> 850
                is SpielAktion.VerwaltungsruineReparieren -> 800
                SpielAktion.ZugBeenden -> 700
                else -> 200
            }
        }.first { aktion ->
            if (aktion == SpielAktion.ZugBeenden || stand == null || stand.entwurf == null) return@first true
            val nachher = engine.anwenden(stand, aktion).getOrNull()?.zustand ?: return@first false
            nachher.ergebnis != null || de.teutonstudio.zentralbank.fachlogik.auswertung.ZugAuswertung.kannZugBeenden(nachher)
        }
    }
}

class DefensiverHeuristikAgent : SpielAgent {
    override val name: String = "defensiv"
    private val sicherheit = SicherheitsAgent()

    override fun waehleAktion(
        entscheidungspunkt: Entscheidungspunkt,
        zufall: Zufallsquelle,
    ): SpielAktion {
        val defensiv = entscheidungspunkt.aktionsRaum.aktionen.firstOrNull {
            it is SpielAktion.WaffenstillstandAnnehmen ||
                it is SpielAktion.WaffenstillstandAnbieten ||
                it is SpielAktion.VerwaltungsruineReparieren
        }
        return defensiv ?: sicherheit.waehleAktion(entscheidungspunkt, zufall)
    }
}

/** Derselbe Strategiekern wie im lokalen Android-Spiel. */
class StrategieBotAgent(private val profil: de.teutonstudio.zentralbank.fachlogik.modell.BotProfil) : SpielAgent {
    override val name = "bot-${profil.name.lowercase()}"
    private val strategie = de.teutonstudio.zentralbank.anwendung.BotStrategie()
    private var phase = ""
    private val ausgefuehrt = mutableSetOf<String>()
    private var bauPlan: List<SpielAktion> = emptyList()
    override fun waehleAktion(entscheidungspunkt: Entscheidungspunkt, zufall: Zufallsquelle): SpielAktion {
        val basis = requireNotNull(entscheidungspunkt.zustand) { "Der gemeinsame Bot benötigt einen aktuellen Zustand." }
        val s = basis.copy(spieler = basis.spieler.map {
            if (it.id == entscheidungspunkt.spieler) it.copy(botProfil = profil) else it
        })
        val key = "${s.rundenzähler}:${s.aktiverSpieler}:${s.zugStatus?.zugId}:${s.zugStatus?.phase}"
        if (phase != key) { phase = key; ausgefuehrt.clear(); bauPlan = emptyList() }
        val aktionen = entscheidungspunkt.aktionsRaum.aktionen
        val entscheidung = if (s.spielabschnitt == de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt.RUNDE_NULL && bauPlan.firstOrNull() in aktionen)
            de.teutonstudio.zentralbank.anwendung.BotEntscheidung(bauPlan.first(), "Gesamtaufbau fortsetzen.", bauPlan.drop(1))
            else strategie.entscheiden(s, entscheidungspunkt.spieler, aktionen, ausgefuehrt)
            ?: error("Bot benötigt eine technische Pause: keine sichere Aktion.")
        bauPlan = entscheidung.folgePlan
        if (entscheidung.aktion !is SpielAktion.VerarbeitungAusfuehren && entscheidung.aktion !is SpielAktion.MitAuslandHandeln) ausgefuehrt +=
            de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung.aktionsSchluessel(entscheidung.aktion)
        return entscheidung.aktion
    }
}
