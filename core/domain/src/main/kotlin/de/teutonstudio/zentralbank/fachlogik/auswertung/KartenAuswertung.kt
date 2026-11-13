package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.AnlagenZustand
import de.teutonstudio.zentralbank.fachlogik.modell.BauwerkZustand
import de.teutonstudio.zentralbank.fachlogik.modell.EckBelegung
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.FeldBelegung
import de.teutonstudio.zentralbank.fachlogik.modell.FeldAnlage
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.FrachtRichtung
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld
import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.modell.KantenBelegung
import de.teutonstudio.zentralbank.fachlogik.modell.Konflikt
import de.teutonstudio.zentralbank.fachlogik.modell.KriegsEinheitTyp
import de.teutonstudio.zentralbank.fachlogik.modell.Spielkarte
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.ProduktionsArt
import de.teutonstudio.zentralbank.fachlogik.modell.angrenzendeFelder
import de.teutonstudio.zentralbank.fachlogik.modell.ecken
import de.teutonstudio.zentralbank.fachlogik.modell.kanten
import de.teutonstudio.zentralbank.fachlogik.modell.kuerzesterWasserweg
import java.util.ArrayDeque

data class VerarbeitungsStandort(
    val feld: KartenFeld,
    val typ: BauteilTyp,
    val verwaltungsstandort: KartenEcke,
    val maximaleLaeufe: Int,
    val einsatzJeLauf: Map<Rohstoff, Int>,
    val ertragJeLauf: Map<Rohstoff, Int>,
)

data class VerwaltungsStandort(
    val ecke: KartenEcke,
    val typ: EckGebaeudeTyp,
    val bedarf: Map<Rohstoff, Int>,
)

sealed interface TransportAbschnitt {
    data class Handelslinie(val kante: KartenKante) : TransportAbschnitt

    data class Frachtschiff(
        val seewegId: String,
        val von: KartenEcke,
        val nach: KartenEcke,
        val wasserweg: List<KartenKante>,
    ) : TransportAbschnitt
}

data class TransportWeg(
    val spieler: SpielerId,
    val feld: KartenFeld,
    val start: KartenEcke,
    val hauptbahnhof: KartenEcke,
    val anschlussStaerke: Int,
    val abschnitte: List<TransportAbschnitt>,
)

/** Gemeinsame fachliche Kontrolle einer Handelslinie, unabhängig von ihrer Darstellung. */
data class HandelslinienKontrolle(
    val verbundeneSpieler: Set<SpielerId>,
    val gewalthaber: SpielerId?,
)

/** Anschluss und Zustand derselben Feldanlage aus einer gemeinsamen Auswertung. */
data class FeldAnlagenAuswertung(
    val anschlussStaerken: Map<SpielerId, Int>,
    val zustand: AnlagenZustand,
)

internal data class AnlagenErtrag(
    val abbau: Map<Rohstoff, Int>,
    val verarbeitung: Map<Rohstoff, Int>,
)

object KartenAuswertung {
    fun istHafenstandort(karte: Spielkarte, ecke: KartenEcke): Boolean {
        val nachbarn = angrenzendeFelder(ecke)
        val land = nachbarn.count { it in karte.landNachPosition }
        val wasser = nachbarn.size - land
        return land >= 2 && wasser >= 2
    }

    fun anschlussStaerke(
        karte: Spielkarte,
        feld: KartenFeld,
        konflikte: Set<Konflikt> = emptySet(),
    ): Map<SpielerId, Int> = karte.belegung.ecken
        .asSequence()
        .filter { belegung ->
            belegung.typ == EckGebaeudeTyp.HAUPTBAHNHOF &&
                belegung.zustand == BauwerkZustand.INTAKT
        }
        .mapNotNull { belegung -> belegung.besitzer }
        .distinct()
        .mapNotNull { spieler ->
            transportWeg(karte, feld, spieler, konflikte)
                ?.let { weg -> spieler to weg.anschlussStaerke }
        }
        .toMap()

    /**
     * Ermittelt die Anschlussstärken aller belegten Felder gemeinsam. Für die
     * Stärke genügt die Erreichbarkeit; die vollständige, stabil ausgewählte
     * Transportwegfolge liefert weiterhin [transportWeg].
     */
    fun feldAnlagenAuswertung(
        karte: Spielkarte,
        konflikte: Set<Konflikt> = emptySet(),
    ): Map<KartenFeld, FeldAnlagenAuswertung> {
        if (karte.belegung.felder.isEmpty()) return emptyMap()
        val staerken = karte.belegung.felder.associate { it.position to mutableMapOf<SpielerId, Int>() }
        val hauptbahnhoefe = karte.belegung.ecken.asSequence()
            .filter { it.typ == EckGebaeudeTyp.HAUPTBAHNHOF && it.zustand == BauwerkZustand.INTAKT }
            .mapNotNull { gebaeude -> gebaeude.besitzer?.let { it to gebaeude.position } }
            .toMap()
        hauptbahnhoefe.forEach { (spieler, hauptbahnhof) ->
            val blockierteGleise = blockierteKanten(karte, spieler, konflikte, KriegsEinheitTyp.PANZER)
            val blockierteHaefen = blockierteHaefen(karte, spieler, konflikte)
            val gleise = karte.belegung.kanten.asSequence()
                .filter { it.zustand == BauwerkZustand.INTAKT && it.position !in blockierteGleise }
                .mapTo(mutableSetOf(), KantenBelegung::position)
            val graph = transportGraph(karte, spieler, gleise, blockierteHaefen)
            // Schiffe sind gerichtet. Rückwärts vom Hauptbahnhof aus werden
            // genau die Startpunkte erreicht, die ihn vorwärts beliefern können.
            val rueckwaerts = mutableMapOf<KartenEcke, MutableList<KartenEcke>>()
            graph.forEach { (von, schritte) -> schritte.forEach { schritt ->
                rueckwaerts.getOrPut(schritt.ziel) { mutableListOf() }.add(von)
            } }
            val verbunden = mutableSetOf(hauptbahnhof)
            val offen = ArrayDeque<KartenEcke>()
            offen.add(hauptbahnhof)
            while (offen.isNotEmpty()) {
                rueckwaerts[offen.removeFirst()].orEmpty().forEach { vorher ->
                    if (verbunden.add(vorher)) offen.add(vorher)
                }
            }
            karte.belegung.ecken.asSequence()
                .filter { it.besitzer == spieler && it.zustand == BauwerkZustand.INTAKT &&
                    it.position !in blockierteHaefen && it.position in verbunden }
                .forEach { gebaeude ->
                    felderImEinzugsgebiet(karte, gebaeude.position, gebaeude.einzugsRadius()).forEach { feld ->
                        staerken[feld]?.let { feldStaerken ->
                            feldStaerken[spieler] = maxOf(feldStaerken[spieler] ?: 0, gebaeude.produktionsFaktor())
                        }
                    }
                }
        }
        return karte.belegung.felder.associate { anlage ->
            val anschluss = staerken.getValue(anlage.position).toMap()
            anlage.position to FeldAnlagenAuswertung(anschluss, when {
                anlage.zustand == AnlagenZustand.ZERSTOERT -> AnlagenZustand.ZERSTOERT
                anschluss.isEmpty() -> AnlagenZustand.VERLASSEN
                else -> AnlagenZustand.AKTIV
            })
        }
    }

    /** Nur Summen, ohne die für Versorgung/Ausführung benötigte Standortzuordnung. */
    internal fun anlagenErtrag(
        karte: Spielkarte,
        spieler: SpielerId,
        auswertung: Map<KartenFeld, FeldAnlagenAuswertung>,
    ): AnlagenErtrag {
        val abbau = mutableMapOf<Rohstoff, Int>()
        val verarbeitung = mutableMapOf<Rohstoff, Int>()
        karte.belegung.felder.forEach { feld ->
            val staerke = auswertung.getValue(feld.position).anschlussStaerken[spieler] ?: return@forEach
            feld.anlage.abbauErtragJeLauf().forEach { (rohstoff, menge) ->
                abbau[rohstoff] = abbau.getOrDefault(rohstoff, 0) + menge * staerke
            }
            val wirtschaft = feld.anlage as? FeldAnlage.Wirtschaftsregion
            if (wirtschaft?.bauteil?.produktionsArt == ProduktionsArt.VERARBEITUNG) {
                wirtschaft.bauteil.ertrag.forEach { (rohstoff, menge) ->
                    verarbeitung[rohstoff] = verarbeitung.getOrDefault(rohstoff, 0) + menge * staerke
                }
            }
        }
        return AnlagenErtrag(abbau, verarbeitung)
    }

    private fun FeldAnlage.abbauErtragJeLauf(): Map<Rohstoff, Int> = when (this) {
        is FeldAnlage.Abbaueinheit -> mapOf(rohstoff to 1)
        is FeldAnlage.Wirtschaftsregion -> if (bauteil.produktionsArt == ProduktionsArt.ABBAU) bauteil.ertrag else emptyMap()
        FeldAnlage.Geschaeftsbank -> emptyMap()
    }

    fun effektiverZustand(
        karte: Spielkarte,
        belegung: FeldBelegung,
        konflikte: Set<Konflikt> = emptySet(),
    ): AnlagenZustand = when {
        belegung.zustand == AnlagenZustand.ZERSTOERT -> AnlagenZustand.ZERSTOERT
        anschlussStaerke(karte, belegung.position, konflikte).isEmpty() ->
            AnlagenZustand.VERLASSEN
        else -> AnlagenZustand.AKTIV
    }

    fun ertrag(
        karte: Spielkarte,
        feld: KartenFeld,
        konflikte: Set<Konflikt> = emptySet(),
    ): Map<SpielerId, Int> {
        val belegung = karte.belegung.felderNachPosition[feld] ?: return emptyMap()
        val istGeschaeftsbank = belegung.anlage == FeldAnlage.Geschaeftsbank ||
            (belegung.anlage as? FeldAnlage.Wirtschaftsregion)?.bauteil ==
            BauteilTyp.GESCHAEFTSBANK
        if (istGeschaeftsbank) return emptyMap()
        return if (effektiverZustand(karte, belegung, konflikte) == AnlagenZustand.AKTIV) {
            anschlussStaerke(karte, feld, konflikte)
        } else {
            emptyMap()
        }
    }

    fun abbauErtrag(
        karte: Spielkarte,
        spieler: SpielerId,
        konflikte: Set<Konflikt> = emptySet(),
    ): Map<Rohstoff, Int> = abbauErtragsQuellen(karte, spieler, konflikte)
        .flatMap { quelle -> quelle.ertrag.entries }
        .groupBy(Map.Entry<Rohstoff, Int>::key, Map.Entry<Rohstoff, Int>::value)
        .mapValues { (_, mengen) -> mengen.sum() }

    /**
     * Ordnet jeden automatischen Abbauertrag genau dem Verwaltungsstandort zu, dessen
     * Anschlussstärke verwendet wird. Ein einfacher Schienenanschluss wird vom Hauptbahnhof
     * verwaltet. Diese Zuordnung erlaubt, Ertrag erst nach der Standortversorgung freizugeben.
     */
    fun abbauErtragNachVerwaltungsstandort(
        karte: Spielkarte,
        spieler: SpielerId,
        konflikte: Set<Konflikt> = emptySet(),
    ): Map<KartenEcke, Map<Rohstoff, Int>> = abbauErtragsQuellen(karte, spieler, konflikte)
        .groupBy(AbbauErtragsQuelle::verwaltungsstandort)
        .mapValues { (_, quellen) ->
            quellen
                .flatMap { quelle -> quelle.ertrag.entries }
                .groupBy(Map.Entry<Rohstoff, Int>::key, Map.Entry<Rohstoff, Int>::value)
                .mapValues { (_, mengen) -> mengen.sum() }
        }

    private fun abbauErtragsQuellen(
        karte: Spielkarte,
        spieler: SpielerId,
        konflikte: Set<Konflikt>,
    ): List<AbbauErtragsQuelle> = karte.belegung.felder.mapNotNull { belegung ->
        val weg = transportWeg(karte, belegung.position, spieler, konflikte)
            ?: return@mapNotNull null
        belegung.anlage.abbauErtragJeLauf()
            .mapValues { (_, ertrag) -> ertrag * weg.anschlussStaerke }
            .takeIf(Map<Rohstoff, Int>::isNotEmpty)
            ?.let { ertrag ->
                AbbauErtragsQuelle(
                    verwaltungsstandort = verantwortlicherVerwaltungsstandort(karte, weg),
                    ertrag = ertrag,
                )
            }
    }

    fun verarbeitungsStandorte(
        karte: Spielkarte,
        spieler: SpielerId,
        konflikte: Set<Konflikt> = emptySet(),
    ): List<VerarbeitungsStandort> = karte.belegung.felder.mapNotNull { belegung ->
        val wirtschaft = belegung.anlage as? FeldAnlage.Wirtschaftsregion
            ?: return@mapNotNull null
        val typ = wirtschaft.bauteil
        if (typ.produktionsArt != ProduktionsArt.VERARBEITUNG) return@mapNotNull null
        val weg = transportWeg(karte, belegung.position, spieler, konflikte)
            ?: return@mapNotNull null
        VerarbeitungsStandort(
            feld = belegung.position,
            typ = typ,
            verwaltungsstandort = verantwortlicherVerwaltungsstandort(karte, weg),
            maximaleLaeufe = weg.anschlussStaerke,
            einsatzJeLauf = typ.verbrauch,
            ertragJeLauf = typ.ertrag,
        )
    }.sortedWith(
        compareBy<VerarbeitungsStandort> { it.feld.zeile }
            .thenBy { it.feld.spalte }
            .thenBy { it.feld.haelfte },
    )

    fun verwaltungsStandorte(
        karte: Spielkarte,
        spieler: SpielerId,
    ): List<VerwaltungsStandort> = karte.belegung.ecken
        .asSequence()
        .filter { belegung ->
            belegung.besitzer == spieler &&
                belegung.zustand == BauwerkZustand.INTAKT
        }
        .map { belegung ->
            val bauteil = when (belegung.typ) {
                EckGebaeudeTyp.HAUPTBAHNHOF -> BauteilTyp.HAUPTBAHNHOF
                EckGebaeudeTyp.BAHNHOF -> BauteilTyp.BAHNHOF
                EckGebaeudeTyp.GROSSBAHNHOF -> BauteilTyp.GROSSBAHNHOF
                EckGebaeudeTyp.HAFEN -> BauteilTyp.HAFEN
                EckGebaeudeTyp.GROSSHAFEN -> BauteilTyp.GROSSHAFEN
            }
            VerwaltungsStandort(belegung.position, belegung.typ, bauteil.verbrauch)
        }
        .sortedBy { it.ecke }
        .toList()

    fun kannAussenhandelBetreiben(
        karte: Spielkarte,
        spieler: SpielerId,
        konflikte: Set<Konflikt> = emptySet(),
    ): Boolean = aussenhandelsHafenpunkte(karte, spieler, konflikte) > 0

    /** Ein Hafen zählt einfach, ein Großhafen doppelt. Nur der freie Weg zum Hauptbahnhof zählt. */
    fun aussenhandelsHafenpunkte(
        karte: Spielkarte,
        spieler: SpielerId,
        konflikte: Set<Konflikt> = emptySet(),
    ): Int {
        val blockierteHaefen = blockierteHaefen(karte, spieler, konflikte)
        return karte.belegung.ecken
            .filter { belegung ->
                belegung.besitzer == spieler &&
                    belegung.zustand == BauwerkZustand.INTAKT &&
                    belegung.position !in blockierteHaefen &&
                    belegung.typ in setOf(EckGebaeudeTyp.HAFEN, EckGebaeudeTyp.GROSSHAFEN)
            }
            .filter { hafen -> gebaeudeMitHauptbahnhofVerbunden(karte, hafen.position, spieler, konflikte) }
            .sumOf { hafen ->
                if (hafen.typ == EckGebaeudeTyp.GROSSHAFEN) 2 else 1
            }
    }

    /** Alle Spieler, die die Anlage mit einem intakten Verwaltungsstandort erschließen. */
    fun angeschlosseneSpieler(
        karte: Spielkarte,
        feld: KartenFeld,
        konflikte: Set<Konflikt> = emptySet(),
    ): Set<SpielerId> = karte.belegung.ecken
        .asSequence()
        .mapNotNull(EckBelegung::besitzer)
        .distinct()
        .filter { spieler -> transportWeg(karte, feld, spieler, konflikte) != null }
        .toSet()

    private fun gebaeudeMitHauptbahnhofVerbunden(
        karte: Spielkarte,
        start: KartenEcke,
        spieler: SpielerId,
        konflikte: Set<Konflikt>,
    ): Boolean {
        val hauptbahnhof = karte.belegung.ecken.firstOrNull { belegung ->
            belegung.typ == EckGebaeudeTyp.HAUPTBAHNHOF && belegung.besitzer == spieler &&
                belegung.zustand == BauwerkZustand.INTAKT
        }?.position ?: return false
        if (start == hauptbahnhof) return true
        val blockierteHaefen = blockierteHaefen(karte, spieler, konflikte)
        if (start in blockierteHaefen) return false
        val befahrbareGleise = karte.belegung.kanten.asSequence()
            .filter { it.zustand == BauwerkZustand.INTAKT }
            .filter { it.position !in blockierteKanten(karte, spieler, konflikte, KriegsEinheitTyp.PANZER) }
            .mapTo(mutableSetOf(), KantenBelegung::position)
        val graph = transportGraph(karte, spieler, befahrbareGleise, blockierteHaefen)
        return findeTransportWeg(
            graph,
            listOf(TransportAnschluss(start, 1, emptyList())),
            hauptbahnhof,
        ) != null
    }

    /** Reines Einzugsgebiet; ein Ertrag setzt zusätzlich den tatsächlichen Transportweg voraus. */
    fun felderImEinzugsgebiet(
        karte: Spielkarte,
        ecke: KartenEcke,
        radius: Int,
    ): Set<KartenFeld> {
        var erreicht = angrenzendeFelder(ecke).filterTo(mutableSetOf()) { it in karte.landNachPosition }
        var rand = erreicht.toSet()
        repeat((radius - 1).coerceAtLeast(0)) {
            val naechsterRand = rand.asSequence()
                .flatMap { feld -> feld.kanten().asSequence() }
                .flatMap { kante -> angrenzendeFelder(kante).asSequence() }
                .filter { it in karte.landNachPosition && it !in erreicht }
                .toSet()
            erreicht.addAll(naechsterRand)
            rand = naechsterRand
        }
        return erreicht
    }

    fun kontrolliertGeschaeftsbank(
        karte: Spielkarte,
        feld: KartenFeld,
        spieler: SpielerId,
        konflikte: Set<Konflikt> = emptySet(),
    ): Boolean {
        val belegung = karte.belegung.felderNachPosition[feld] ?: return false
        val istBank = belegung.anlage == FeldAnlage.Geschaeftsbank ||
            (belegung.anlage as? FeldAnlage.Wirtschaftsregion)?.bauteil == BauteilTyp.GESCHAEFTSBANK
        return istBank &&
            effektiverZustand(karte, belegung, konflikte) == AnlagenZustand.AKTIV &&
            spieler in anschlussStaerke(karte, feld, konflikte)
    }

    fun transportWeg(
        karte: Spielkarte,
        feld: KartenFeld,
        spieler: SpielerId,
        konflikte: Set<Konflikt> = emptySet(),
    ): TransportWeg? {
        if (feld !in karte.landNachPosition) return null
        val hauptbahnhof = karte.belegung.ecken.firstOrNull { belegung ->
            belegung.typ == EckGebaeudeTyp.HAUPTBAHNHOF &&
                belegung.besitzer == spieler &&
                belegung.zustand == BauwerkZustand.INTAKT
        }?.position ?: return null
        val blockierteGleise = blockierteKanten(
            karte = karte,
            spieler = spieler,
            konflikte = konflikte,
            typ = KriegsEinheitTyp.PANZER,
        )
        val blockierteHaefen = blockierteHaefen(karte, spieler, konflikte)
        val befahrbareGleise = karte.belegung.kanten
            .asSequence()
            .filter { gleis ->
                gleis.zustand == BauwerkZustand.INTAKT &&
                    gleis.position !in blockierteGleise
            }
            .mapTo(mutableSetOf(), KantenBelegung::position)
        val graph = transportGraph(
            karte = karte,
            spieler = spieler,
            befahrbareGleise = befahrbareGleise,
            blockierteHaefen = blockierteHaefen,
        )
        val anschluesse = karte.belegung.ecken.asSequence()
            .filter { gebaeude ->
                gebaeude.besitzer == spieler && gebaeude.zustand == BauwerkZustand.INTAKT &&
                    gebaeude.position !in blockierteHaefen
            }
            .filter { gebaeude ->
                feld in felderImEinzugsgebiet(karte, gebaeude.position, gebaeude.einzugsRadius())
            }
            .map { gebaeude ->
                TransportAnschluss(gebaeude.position, gebaeude.produktionsFaktor(), emptyList())
            }
            .toList()
        anschluesse.map(TransportAnschluss::staerke)
            .distinct()
            .sortedDescending()
            .forEach { staerke ->
                findeTransportWeg(
                    graph = graph,
                    anschluesse = anschluesse.filter { anschluss ->
                        anschluss.staerke == staerke
                    },
                    hauptbahnhof = hauptbahnhof,
                )?.let { (start, abschnitte) ->
                    return TransportWeg(
                        spieler = spieler,
                        feld = feld,
                        start = start,
                        hauptbahnhof = hauptbahnhof,
                        anschlussStaerke = staerke,
                        abschnitte = abschnitte,
                    )
                }
            }
        return null
    }

    fun mitHauptbahnhofVerbundeneSchienen(
        karte: Spielkarte,
        spieler: SpielerId,
    ): Set<KartenKante> = karte.belegung.kanten
        .asSequence()
        .filter { it.zustand == BauwerkZustand.INTAKT }
        .filter { spieler in verbundeneSpieler(karte, it.position) }
        .mapTo(mutableSetOf(), KantenBelegung::position)

    /**
     * Wertet alle Linien mit demselben Netz aus. Bereits gefundene Endpunkte
     * werden innerhalb dieses Aufrufs auch für andere Linien der Route genutzt.
     */
    fun handelslinienKontrolle(karte: Spielkarte): Map<KartenKante, HandelslinienKontrolle> {
        val suche = RoutenEndpunktSuche(karte)
        return karte.belegung.kanten.associate { linie ->
            val endpunkte = suche.endpunkte(linie.position)
            linie.position to HandelslinienKontrolle(
                verbundeneSpieler = setOfNotNull(endpunkte.anfang, endpunkte.ende),
                gewalthaber = endpunkte.anfang?.takeIf { it == endpunkte.ende },
            )
        }
    }

    /** Spieler an den beiden Bauwerk-Endpunkten der Route, auf der [kante] liegt. */
    fun verbundeneSpieler(
        karte: Spielkarte,
        kante: KartenKante,
    ): Set<SpielerId> = routenEndpunkte(karte, kante)
        .let { endpunkte -> setOfNotNull(endpunkte.anfang, endpunkte.ende) }

    /** Nur eine zwischen zwei Bauwerken desselben Spielers verlaufende Route wird kontrolliert. */
    fun gewalthaber(
        karte: Spielkarte,
        kante: KartenKante,
    ): SpielerId? = routenEndpunkte(karte, kante).let { endpunkte ->
        endpunkte.anfang?.takeIf { spieler -> spieler == endpunkte.ende }
    }

    /**
     * Beide Besitzer einer verbindenden Route dürfen sie abbauen. Bei einer offenen Route ist
     * ausschließlich der Besitzer des einzigen Bauwerk-Endpunkts abrissberechtigt.
     */
    fun abrissberechtigteSpieler(
        karte: Spielkarte,
        kante: KartenKante,
    ): Set<SpielerId> = verbundeneSpieler(karte, kante)

    private fun blockierteKanten(
        karte: Spielkarte,
        spieler: SpielerId,
        konflikte: Set<Konflikt>,
        typ: KriegsEinheitTyp,
    ): Set<KartenKante> = karte.belegung.kriegseinheiten
        .asSequence()
        .filter { einheit ->
            einheit.typ == typ &&
                einheit.besitzer != spieler &&
                konflikte.any { konflikt -> konflikt.betrifft(spieler, einheit.besitzer) }
        }
        .mapTo(mutableSetOf()) { einheit -> einheit.position }

    private fun transportGraph(
        karte: Spielkarte,
        spieler: SpielerId,
        befahrbareGleise: Set<KartenKante>,
        blockierteHaefen: Set<KartenEcke>,
    ): Map<KartenEcke, List<TransportSchritt>> {
        val graph = mutableMapOf<KartenEcke, MutableList<TransportSchritt>>()
        val eigeneIntakteHaefen = karte.belegung.ecken.asSequence()
            .filter {
                it.besitzer == spieler && it.zustand == BauwerkZustand.INTAKT &&
                    it.typ in setOf(EckGebaeudeTyp.HAFEN, EckGebaeudeTyp.GROSSHAFEN)
            }
            .mapTo(mutableSetOf()) { it.position }
        fun verbinden(
            a: KartenEcke,
            b: KartenEcke,
            vonANachB: TransportAbschnitt,
            vonBNachA: TransportAbschnitt,
        ) {
            graph.getOrPut(a) { mutableListOf() }.add(TransportSchritt(b, vonANachB))
            graph.getOrPut(b) { mutableListOf() }.add(TransportSchritt(a, vonBNachA))
        }

        befahrbareGleise.sortedWith(kartenKantenVergleich).forEach { kante ->
            val abschnitt = TransportAbschnitt.Handelslinie(kante)
            verbinden(kante.anfang, kante.ende, abschnitt, abschnitt)
        }
        karte.belegung.seewege
            .asSequence()
            .filter { seeweg -> seeweg.besitzer == spieler }
            .filter { seeweg ->
                seeweg.hafenA in eigeneIntakteHaefen && seeweg.hafenB in eigeneIntakteHaefen
            }
            .filter { seeweg ->
                seeweg.hafenA !in blockierteHaefen && seeweg.hafenB !in blockierteHaefen
            }
            .sortedBy { seeweg -> seeweg.id }
            .forEach { seeweg ->
                val wasserweg = karte.kuerzesterWasserweg(seeweg.hafenA, seeweg.hafenB)
                    ?: return@forEach
                val (von, nach, gerichteterWasserweg) = when (seeweg.richtung) {
                    FrachtRichtung.A_NACH_B -> Triple(
                        seeweg.hafenA,
                        seeweg.hafenB,
                        wasserweg,
                    )
                    FrachtRichtung.B_NACH_A -> Triple(
                        seeweg.hafenB,
                        seeweg.hafenA,
                        wasserweg.asReversed(),
                    )
                }
                graph.getOrPut(von) { mutableListOf() }.add(
                    TransportSchritt(
                        ziel = nach,
                        abschnitt = TransportAbschnitt.Frachtschiff(
                            seewegId = seeweg.id,
                            von = von,
                            nach = nach,
                            wasserweg = gerichteterWasserweg,
                        ),
                    ),
                )
            }
        return graph.mapValues { (_, schritte) ->
            schritte.sortedWith(
                compareBy<TransportSchritt> { schritt -> schritt.ziel }
                    .thenBy { schritt -> schritt.abschnitt.sortierSchluessel() },
            )
        }
    }

    private fun findeTransportWeg(
        graph: Map<KartenEcke, List<TransportSchritt>>,
        anschluesse: List<TransportAnschluss>,
        hauptbahnhof: KartenEcke,
    ): Pair<KartenEcke, List<TransportAbschnitt>>? {
        val starts = anschluesse
            .sortedWith(
                compareBy<TransportAnschluss> { anschluss -> anschluss.ecke }
                    .thenBy { anschluss -> anschluss.vorlauf.joinToString { it.sortierSchluessel() } },
            )
            .distinctBy(TransportAnschluss::ecke)
        val startNachEcke = starts.associateBy(TransportAnschluss::ecke)
        startNachEcke[hauptbahnhof]?.let { start ->
            return start.ecke to start.vorlauf
        }
        val besucht = startNachEcke.keys.toMutableSet()
        val offen = ArrayDeque<KartenEcke>()
        starts.forEach { start -> offen.add(start.ecke) }
        val vorgaenger = mutableMapOf<KartenEcke, Pair<KartenEcke, TransportAbschnitt>>()
        while (offen.isNotEmpty()) {
            val aktuell = offen.removeFirst()
            graph[aktuell].orEmpty().forEach { schritt ->
                if (!besucht.add(schritt.ziel)) return@forEach
                vorgaenger[schritt.ziel] = aktuell to schritt.abschnitt
                if (schritt.ziel == hauptbahnhof) {
                    val rueckwaerts = mutableListOf<TransportAbschnitt>()
                    var ecke = hauptbahnhof
                    while (ecke !in startNachEcke) {
                        val (vorher, abschnitt) = vorgaenger.getValue(ecke)
                        rueckwaerts += abschnitt
                        ecke = vorher
                    }
                    val start = startNachEcke.getValue(ecke)
                    return start.ecke to (start.vorlauf + rueckwaerts.asReversed())
                }
                offen.add(schritt.ziel)
            }
        }
        return null
    }

    private fun EckBelegung.einzugsRadius(): Int = when (typ) {
        EckGebaeudeTyp.BAHNHOF, EckGebaeudeTyp.HAFEN -> 1
        EckGebaeudeTyp.GROSSBAHNHOF, EckGebaeudeTyp.GROSSHAFEN -> 2
        EckGebaeudeTyp.HAUPTBAHNHOF -> 3
    }

    private fun EckBelegung.produktionsFaktor(): Int = einzugsRadius()

    private fun verantwortlicherVerwaltungsstandort(
        karte: Spielkarte,
        weg: TransportWeg,
    ): KartenEcke {
        val startGebaeude = karte.belegung.eckenNachPosition[weg.start]
        return if (
            startGebaeude?.besitzer == weg.spieler &&
            startGebaeude.zustand == BauwerkZustand.INTAKT
        ) {
            startGebaeude.position
        } else {
            weg.hauptbahnhof
        }
    }

    private fun blockierteHaefen(
        karte: Spielkarte,
        spieler: SpielerId,
        konflikte: Set<Konflikt>,
    ): Set<KartenEcke> = karte.belegung.kriegseinheiten
        .asSequence()
        .filter { einheit ->
            einheit.typ == KriegsEinheitTyp.KRIEGSSCHIFF &&
                einheit.besitzer != spieler &&
                konflikte.any { konflikt -> konflikt.betrifft(spieler, einheit.besitzer) }
        }
        .flatMap { einheit -> sequenceOf(einheit.position.anfang, einheit.position.ende) }
        .filter { ecke ->
            karte.belegung.eckenNachPosition[ecke]?.typ in
                setOf(EckGebaeudeTyp.HAFEN, EckGebaeudeTyp.GROSSHAFEN)
        }
        .toSet()

    private fun TransportAbschnitt.sortierSchluessel(): String = when (this) {
        is TransportAbschnitt.Handelslinie ->
            "gleis:${kante.anfang.x}:${kante.anfang.y}:${kante.ende.x}:${kante.ende.y}"
        is TransportAbschnitt.Frachtschiff -> "seeweg:$seewegId:${von.x}:${von.y}:${nach.x}:${nach.y}"
    }

    private data class TransportAnschluss(
        val ecke: KartenEcke,
        val staerke: Int,
        val vorlauf: List<TransportAbschnitt>,
    )

    private data class AbbauErtragsQuelle(
        val verwaltungsstandort: KartenEcke,
        val ertrag: Map<Rohstoff, Int>,
    )

    private data class TransportSchritt(
        val ziel: KartenEcke,
        val abschnitt: TransportAbschnitt,
    )

    private val kartenKantenVergleich = compareBy<KartenKante> { kante -> kante.anfang }
        .thenBy { kante -> kante.ende }

    private fun routenEndpunkte(karte: Spielkarte, start: KartenKante): RoutenEndpunkte {
        if (start !in karte.belegung.kantenNachPosition) return RoutenEndpunkte(null, null)
        return RoutenEndpunktSuche(karte).endpunkte(start)
    }

    private data class RoutenRichtung(val kante: KartenKante, val ecke: KartenEcke)

    private class RoutenEndpunktSuche(private val karte: Spielkarte) {
        private val anEcke = buildMap<KartenEcke, MutableList<KartenKante>> {
            karte.belegung.kanten.forEach { schiene ->
                getOrPut(schiene.position.anfang) { mutableListOf() }.add(schiene.position)
                getOrPut(schiene.position.ende) { mutableListOf() }.add(schiene.position)
            }
        }
        // null ist ein ausgewertetes offenes Ende, ein Abzweig oder ein Ring.
        private val besitzerNachRichtung = mutableMapOf<RoutenRichtung, SpielerId?>()

        fun endpunkte(start: KartenKante) = RoutenEndpunkte(
            anfang = besitzer(start, start.anfang),
            ende = besitzer(start, start.ende),
        )

        private fun besitzer(start: KartenKante, ersteEcke: KartenEcke): SpielerId? {
            var richtung = RoutenRichtung(start, ersteEcke)
            val weg = mutableListOf<RoutenRichtung>()
            val besuchteKanten = mutableSetOf(start)
            val ergebnis: SpielerId?
            while (true) {
                if (besitzerNachRichtung.containsKey(richtung)) {
                    ergebnis = besitzerNachRichtung[richtung]
                    break
                }
                weg.add(richtung)
                val besitzer = karte.belegung.eckenNachPosition[richtung.ecke]
                    ?.takeIf { it.zustand != BauwerkZustand.ZERSTOERT }?.besitzer
                if (besitzer != null) {
                    ergebnis = besitzer
                    break
                }
                val fortsetzungen = anEcke[richtung.ecke].orEmpty()
                    .filterNot { it == richtung.kante }
                if (fortsetzungen.size != 1) {
                    ergebnis = null
                    break
                }
                val naechste = fortsetzungen.single()
                if (!besuchteKanten.add(naechste)) {
                    ergebnis = null
                    break
                }
                richtung = RoutenRichtung(naechste,
                    if (naechste.anfang == richtung.ecke) naechste.ende else naechste.anfang)
            }
            weg.forEach { besitzerNachRichtung[it] = ergebnis }
            return ergebnis
        }
    }

    private data class RoutenEndpunkte(
        val anfang: SpielerId?,
        val ende: SpielerId?,
    )
}
