package de.teutonstudio.zentralbank.fachlogik.auswertung

import kotlinx.serialization.Serializable
import de.teutonstudio.zentralbank.fachlogik.modell.rezept
import de.teutonstudio.zentralbank.fachlogik.modell.AnlagenZustand
import de.teutonstudio.zentralbank.fachlogik.modell.BauwerkZustand
import de.teutonstudio.zentralbank.fachlogik.modell.EckBelegung
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.DreieckHaelfte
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
    val zutat: Rohstoff? = null,
) {
    internal fun jeRezept() = typ.rezepte.map { rezept ->
        copy(einsatzJeLauf = rezept.verbrauch, ertragJeLauf = rezept.ertrag, zutat = rezept.zutat)
    }
}

data class VerwaltungsStandort(
    val ecke: KartenEcke,
    val typ: EckGebaeudeTyp,
    val bedarf: Map<Rohstoff, Int>,
)

@Serializable
sealed interface TransportAbschnitt {
    @Serializable
    data class Handelslinie(val kante: KartenKante) : TransportAbschnitt

    @Serializable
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
    /** Reihenfolge der Endpunkte von der kanonischen Anfangs- zur Endseite der Kante. */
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
    fun istHafenstandort(karte: Spielkarte, ecke: KartenEcke): Boolean =
        istHafenstandort(ecke, karte.landNachPosition::containsKey)

    // angrenzendeFelder liefert Positionsreihenfolge. Ab dem Dreieck rechts
    // unten ergibt diese Reihenfolge einen geschlossenen Umlauf um die Ecke.
    private val imUhrzeigersinn = intArrayOf(5, 3, 4, 0, 2, 1)

    /** Land und Wasser bilden jeweils einen zusammenhängenden Abschnitt mit 2 bis 4 Feldern. */
    fun istHafenstandort(ecke: KartenEcke, istLand: (KartenFeld) -> Boolean): Boolean {
        val felder = angrenzendeFelder(ecke)
        if (felder.size != 6) return false
        val ring = BooleanArray(6) { istLand(felder[imUhrzeigersinn[it]]) }
        if (ring.count { it } !in 2..4) return false
        // Genau zwei Übergänge schließen auch getrennte Inseln und einzelne Buchten aus.
        return ring.indices.count { ring[it] != ring[(it + 1) % ring.size] } == 2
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
        hauptbahnhoefe.keys.forEach { spieler ->
            anschlussStaerkenFuerSpieler(karte, spieler, konflikte).forEach { (feld, faktor) ->
                staerken[feld]?.put(spieler, faktor)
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

    /** Anschlussstärken auch freier Bauflächen, mit einem Transportgraphen je Kartenstand.
     * Die Suche läuft wegen gerichteter Seewege rückwärts vom Hauptbahnhof aus. */
    fun anschlussStaerkenFuerSpieler(
        karte: Spielkarte,
        spieler: SpielerId,
        konflikte: Set<Konflikt> = emptySet(),
        historischeGleisnutzung: Boolean = false,
    ): Map<KartenFeld, Int> = buildMap {
        fuerJedenAnschluss(karte, spieler, konflikte, historischeGleisnutzung = historischeGleisnutzung) { feld, _, faktor ->
            put(feld, maxOf(get(feld) ?: 0, faktor))
        }
    }

    /** Alle erreichbaren Einzugsgebiete, auch überlappende. Ein reiner Gleisanschluss hat keinen Gebäudetyp. */
    internal fun fuerJedenAnschluss(
        karte: Spielkarte,
        spieler: SpielerId,
        konflikte: Set<Konflikt>,
        belagertenHauptbahnhofAlsNetzknotenNutzen: Boolean = false,
        historischeGleisnutzung: Boolean = false,
        anschluss: (KartenFeld, EckBelegung?, Int) -> Unit,
    ) {
        val hauptbahnhof = karte.belegung.ecken.firstOrNull {
            it.besitzer == spieler && it.typ == EckGebaeudeTyp.HAUPTBAHNHOF &&
                (it.zustand == BauwerkZustand.INTAKT ||
                    belagertenHauptbahnhofAlsNetzknotenNutzen && it.zustand == BauwerkZustand.BELAGERT)
        }?.position ?: return
        val blockierteGleise = blockierteKanten(karte, spieler, konflikte, KriegsEinheitTyp.PANZER)
        val blockierteHaefen = blockierteHaefen(karte, spieler, konflikte)
        val gleise = karte.belegung.kanten.asSequence()
            .filter { it.zustand == BauwerkZustand.INTAKT && it.position !in blockierteGleise }
            .mapTo(mutableSetOf(), KantenBelegung::position)
        val graph = transportGraph(karte, spieler, gleise, blockierteHaefen)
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
                einzugsEntfernungen(karte, gebaeude.position, karte.radiusFuer(gebaeude.typ)).forEach { (feld, ring) ->
                    anschluss(feld, gebaeude, karte.faktor(gebaeude.typ, ring))
                }
            }
        if (karte.gitterringe) gleise.filter { it.anfang in verbunden }.forEach { gleis ->
            angrenzendeFelder(gleis).forEach { feld ->
                if (feld in karte.landNachPosition && (historischeGleisnutzung ||
                    karte.gleisanschlussErlaubt(feld, gleis, spieler))) anschluss(feld, null, 1)
            }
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
            val ergebnis = auswertung.getValue(feld.position)
            if (ergebnis.zustand != AnlagenZustand.AKTIV) return@forEach
            val staerke = ergebnis.anschlussStaerken[spieler] ?: return@forEach
            feld.anlage.abbauErtragJeLauf(karte).forEach { (rohstoff, menge) ->
                abbau[rohstoff] = abbau.getOrDefault(rohstoff, 0) + menge * staerke
            }
            val typ = (feld.anlage as? FeldAnlage.Wirtschaftsregion)?.bauteil ?: return@forEach
            val rezept = karte.rezept(typ)
            if (rezept.produktionsArt == ProduktionsArt.VERARBEITUNG) {
                rezept.ertrag.forEach { (rohstoff, menge) ->
                    verarbeitung[rohstoff] = verarbeitung.getOrDefault(rohstoff, 0) + menge * typ.maximaleLaeufe(staerke)
                }
            }
        }
        return AnlagenErtrag(abbau, verarbeitung)
    }

    internal fun FeldAnlage.abbauErtragJeLauf(karte: Spielkarte): Map<Rohstoff, Int> = when (this) {
        is FeldAnlage.Abbaueinheit -> mapOf(rohstoff to 1)
        is FeldAnlage.Wirtschaftsregion -> karte.rezept(bauteil).takeIf { it.produktionsArt == ProduktionsArt.ABBAU }?.ertrag.orEmpty()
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
        if (belegung.zustand == AnlagenZustand.ZERSTOERT) return@mapNotNull null
        val weg = transportWeg(karte, belegung.position, spieler, konflikte)
            ?: return@mapNotNull null
        belegung.anlage.abbauErtragJeLauf(karte)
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
        if (belegung.zustand == AnlagenZustand.ZERSTOERT) return@mapNotNull null
        val wirtschaft = belegung.anlage as? FeldAnlage.Wirtschaftsregion
            ?: return@mapNotNull null
        val typ = wirtschaft.bauteil
        val rezept = karte.rezept(typ)
        if (rezept.produktionsArt != ProduktionsArt.VERARBEITUNG) return@mapNotNull null
        val weg = transportWeg(karte, belegung.position, spieler, konflikte)
            ?: return@mapNotNull null
        VerarbeitungsStandort(
            feld = belegung.position,
            typ = typ,
            verwaltungsstandort = verantwortlicherVerwaltungsstandort(karte, weg),
            maximaleLaeufe = typ.maximaleLaeufe(weg.anschlussStaerke),
            einsatzJeLauf = rezept.verbrauch,
            ertragJeLauf = rezept.ertrag,
        )
    }.sortedWith(
        compareBy<VerarbeitungsStandort> { it.feld.zeile }
            .thenBy { it.feld.spalte }
            .thenBy { it.feld.haelfte },
    )

    fun verwaltungsStandorte(
        karte: Spielkarte,
        spieler: SpielerId,
        erhoehterHafenbedarf: Boolean? = null,
    ): List<VerwaltungsStandort> = karte.belegung.ecken
        .asSequence()
        .filter { belegung ->
            belegung.besitzer == spieler &&
                belegung.zustand == BauwerkZustand.INTAKT
        }
        .map { belegung ->
            VerwaltungsStandort(belegung.position, belegung.typ, belegung.typ.versorgungsbedarf(erhoehterHafenbedarf))
        }
        .sortedBy { it.ecke }
        .toList()

    fun kannAussenhandelBetreiben(
        karte: Spielkarte,
        spieler: SpielerId,
        konflikte: Set<Konflikt> = emptySet(),
    ): Boolean = aussenhandelsHafenpunkte(karte, spieler, konflikte) > 0

    /** Liegeplätze auf Binnenmeeren bleiben für Frachter verfügbar, zählen aber nicht zum Außenhandel. */
    internal fun handelspunkte(karte: Spielkarte, ort: EckBelegung): Int =
        if (ort.typ.frachterLiegeplaetze > 0 && ort.zustand == BauwerkZustand.INTAKT &&
            (karte.historischeWasserwege || karte.gewaesser.hatMeereszugang(ort.position))) ort.typ.frachterLiegeplaetze else 0

    /** Ein Seehafen zählt einfach, ein Großseehafen doppelt. Nur der freie Weg zum Hauptbahnhof zählt. */
    fun aussenhandelsHafenpunkte(
        karte: Spielkarte,
        spieler: SpielerId,
        konflikte: Set<Konflikt> = emptySet(),
    ): Int {
        // Für alle Häfen dasselbe gerichtete Netz einschließlich Blockaden verwenden.
        val verbunden by lazy { verwaltungswege(karte, spieler, konflikte).keys }
        return karte.belegung.ecken.asSequence()
            .filter { it.besitzer == spieler && it.typ.frachterLiegeplaetze > 0 && it.position in verbunden }
            .sumOf { handelspunkte(karte, it) }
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

    /** Reines Einzugsgebiet; ein Ertrag setzt zusätzlich einen Betrieb voraus. */
    fun felderImEinzugsgebiet(karte: Spielkarte, ecke: KartenEcke, radius: Int): Set<KartenFeld> =
        einzugsEntfernungen(karte, ecke, radius).keys

    internal fun einzugsEntfernungen(
        karte: Spielkarte,
        ecke: KartenEcke,
        radius: Int,
    ): Map<KartenFeld, Int> = einzugsEntfernungen(karte.landNachPosition.keys, karte.gitterringe, ecke, radius)

    /** Lokale Reichweite eines einzelnen Standorts vor Versorgung und Netzprüfung. */
    fun einzugsFaktoren(
        land: Set<KartenFeld>, gitterringe: Boolean, ecke: KartenEcke, typ: EckGebaeudeTyp,
    ): Map<KartenFeld, Int> = einzugsEntfernungen(land, gitterringe, ecke, typ.radius(gitterringe))
        .mapValues { (_, ring) -> typ.faktor(gitterringe, ring) }

    private fun einzugsEntfernungen(
        land: Set<KartenFeld>, gitterringe: Boolean, ecke: KartenEcke, radius: Int,
    ): Map<KartenFeld, Int> {
        if (gitterringe) {
            val mitte = ecke.y / 2
            val spalte = (ecke.x - mitte) / 2
            return buildMap {
                for (y in mitte - radius until mitte + radius) for (x in spalte - radius until spalte + radius) {
                    for (seite in DreieckHaelfte.entries) {
                        val feld = KartenFeld(y, x, seite)
                        if (feld in land) {
                            val ring = ecke.ring(feld)
                            if (ring <= radius) put(feld, ring)
                        }
                    }
                }
            }
        }
        var rand = angrenzendeFelder(ecke).filter { it in land }
        val erreicht = rand.associateWithTo(mutableMapOf()) { 1 }
        for (entfernung in 2..radius) {
            val naechsterRand = mutableListOf<KartenFeld>()
            for (feld in rand) for (nachbar in kantenNachbarn(feld)) {
                if (nachbar in land && erreicht.putIfAbsent(nachbar, entfernung) == null) {
                    naechsterRand.add(nachbar)
                }
            }
            rand = naechsterRand
        }
        return erreicht
    }

    /** Die bestehende gerichtete Netzsuche mit einem Ausgangspunkt pro Verwaltungsstandort. */
    internal fun verwaltungswege(
        karte: Spielkarte,
        spieler: SpielerId,
        konflikte: Set<Konflikt>,
    ): Map<KartenEcke, List<TransportAbschnitt>> {
        val eigene = karte.belegung.ecken.filter { it.besitzer == spieler && it.zustand == BauwerkZustand.INTAKT }
        val hauptbahnhof = eigene.firstOrNull { it.typ == EckGebaeudeTyp.HAUPTBAHNHOF }?.position
            ?: return emptyMap()
        val blockierte = blockierteKanten(karte, spieler, konflikte, KriegsEinheitTyp.PANZER)
        val haefen = blockierteHaefen(karte, spieler, konflikte)
        val gleise = karte.belegung.kanten.filter { it.zustand == BauwerkZustand.INTAKT && it.position !in blockierte }
            .mapTo(mutableSetOf(), KantenBelegung::position)
        val graph = transportGraph(karte, spieler, gleise, haefen)
        return eigene.filter { it.position !in haefen }.mapNotNull { gebaeude ->
            findeTransportWeg(graph, listOf(TransportAnschluss(gebaeude.position, 1, emptyList())), hauptbahnhof)
        }.toMap()
    }

    internal fun lagerTransportweg(
        karte: Spielkarte,
        spieler: SpielerId,
        konflikte: Set<Konflikt>,
        von: KartenEcke,
        nach: KartenEcke,
    ): List<TransportAbschnitt>? {
        val ziele = karte.belegung.eckenNachPosition
        if (listOf(von, nach).any { ziele[it]?.besitzer != spieler || ziele[it]?.zustand != BauwerkZustand.INTAKT }) {
            return null
        }
        val gesperrt = blockierteKanten(karte, spieler, konflikte, KriegsEinheitTyp.PANZER)
        val gleise = karte.belegung.kanten.filter { it.zustand == BauwerkZustand.INTAKT &&
            it.position !in gesperrt }
            .mapTo(hashSetOf(), KantenBelegung::position)
        val graph = transportGraph(karte, spieler, gleise, blockierteHaefen(karte, spieler, konflikte))
        data class Schritt(val ecken: List<KartenEcke>, val gewicht: Long, val weg: List<TransportAbschnitt>) {
            val ecke: KartenEcke get() = ecken.last()
        }
        val reihenfolge = compareBy<Schritt>({ it.gewicht }, { it.weg.size }).thenComparator { a, b ->
            a.ecken.indices.firstNotNullOfOrNull { index ->
                a.ecken[index].compareTo(b.ecken[index]).takeUnless { it == 0 }
            } ?: 0
        }
        val offen = java.util.PriorityQueue(reihenfolge)
        offen.add(Schritt(listOf(von), 0, emptyList()))
        val besucht = hashSetOf<KartenEcke>()
        while (offen.isNotEmpty()) {
            val aktuell = offen.remove()
            if (!besucht.add(aktuell.ecke)) continue
            if (aktuell.ecke == nach) return aktuell.weg
            for (kante in graph[aktuell.ecke].orEmpty()) {
                if (kante.ziel in besucht) continue
                val gewicht = if (kante.abschnitt is TransportAbschnitt.Handelslinie) 1L else 10L
                offen.add(Schritt(aktuell.ecken + kante.ziel, aktuell.gewicht + gewicht, aktuell.weg + kante.abschnitt))
            }
        }
        return null
    }

    /** Dieselbe Reihenfolge wie kanten() und angrenzendeFelder(), ohne die
     * Zwischenkanten und die Rücksuche des bereits erreichten Feldes. */
    private fun kantenNachbarn(feld: KartenFeld): List<KartenFeld> {
        val sicher = Int.MAX_VALUE / 8
        if (feld.zeile !in -sicher..sicher || feld.spalte !in -sicher..sicher) {
            // Das bestehende geprüfte Überlaufverhalten bei extremen Koordinaten
            // bleibt über die ursprüngliche Topologie erhalten.
            return feld.kanten().flatMap { angrenzendeFelder(it) }
        }
        val z = feld.zeile
        val s = feld.spalte
        return when (feld.haelfte) {
            DreieckHaelfte.UNTEN -> listOf(KartenFeld(z - 1, s, DreieckHaelfte.OBEN),
                KartenFeld(z, s, DreieckHaelfte.OBEN), KartenFeld(z, s - 1, DreieckHaelfte.OBEN))
            DreieckHaelfte.OBEN -> listOf(KartenFeld(z, s + 1, DreieckHaelfte.UNTEN),
                KartenFeld(z + 1, s, DreieckHaelfte.UNTEN), KartenFeld(z, s, DreieckHaelfte.UNTEN))
        }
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
            .mapNotNull { gebaeude ->
                val ring = if (karte.gitterringe) gebaeude.position.ring(feld)
                    else einzugsEntfernungen(karte, gebaeude.position, gebaeude.typ.einzugsRadius)[feld] ?: return@mapNotNull null
                val faktor = karte.faktor(gebaeude.typ, ring)
                if (faktor > 0) TransportAnschluss(gebaeude.position, faktor, emptyList()) else null
            }
            .toMutableList()
        if (karte.gitterringe) feld.kanten().filter {
            it in befahrbareGleise && karte.gleisanschlussErlaubt(feld, it, spieler)
        }.forEach { kante ->
            anschluesse += TransportAnschluss(kante.anfang, 1, emptyList())
            anschluesse += TransportAnschluss(kante.ende, 1, emptyList())
        }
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

    /** Ein gemeinsamer Schienenindex für alle geprüften Kanten einer Wegsuche. */
    internal fun gewalthaberSuche(karte: Spielkarte): (KartenKante) -> SpielerId? {
        val suche by lazy { RoutenEndpunktSuche(karte) }
        return { kante ->
            val endpunkte = suche.endpunkte(kante)
            endpunkte.anfang?.takeIf { it == endpunkte.ende }
        }
    }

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

    internal fun verkehrsnetz(karte: Spielkarte, spieler: SpielerId, konflikte: Set<Konflikt>): Map<KartenEcke, List<KartenEcke>> {
        val gesperrt = blockierteKanten(karte, spieler, konflikte, KriegsEinheitTyp.PANZER)
        val gleise = karte.belegung.kanten.filter { it.zustand == BauwerkZustand.INTAKT && it.position !in gesperrt }
            .mapTo(hashSetOf()) { it.position }
        return transportGraph(karte, spieler, gleise, blockierteHaefen(karte, spieler, konflikte))
            .mapValues { (_, schritte) -> schritte.map { it.ziel } }
    }

    private fun transportGraph(
        karte: Spielkarte,
        spieler: SpielerId,
        befahrbareGleise: Set<KartenKante>,
        blockierteHaefen: Set<KartenEcke>,
    ): Map<KartenEcke, List<TransportSchritt>> {
        val graph = mutableMapOf<KartenEcke, MutableList<TransportSchritt>>()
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
        for (fahrt in frachtfahrten(karte, spieler, blockierteHaefen)) {
            graph.getOrPut(fahrt.von) { mutableListOf() }.add(TransportSchritt(fahrt.nach, fahrt))
        }
        return graph.mapValues { (_, schritte) ->
            schritte.sortedWith(
                compareBy<TransportSchritt> { schritt -> schritt.ziel }
                    .thenBy { schritt -> schritt.abschnitt.sortierSchluessel() },
            )
        }
    }

    /** Handel und Panzertransport benutzen dieselben Hafenpaare, Fahrtrichtungen und Wasserwege. */
    internal fun frachtfahrten(
        karte: Spielkarte,
        spieler: SpielerId,
        blockierteHaefen: Set<KartenEcke>,
    ): List<TransportAbschnitt.Frachtschiff> = buildList {
        if (karte.belegung.seewege.isEmpty()) return@buildList
        val eigeneIntakteHaefen = karte.belegung.ecken.asSequence()
            .filter {
                it.besitzer == spieler && it.zustand == BauwerkZustand.INTAKT &&
                    it.typ in setOf(EckGebaeudeTyp.HAFEN, EckGebaeudeTyp.GROSSHAFEN)
            }
            .mapTo(mutableSetOf()) { it.position }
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
                val weg = karte.kuerzesterWasserweg(seeweg.hafenA, seeweg.hafenB) ?: return@forEach
                if (seeweg.richtung != FrachtRichtung.B_NACH_A) {
                    add(TransportAbschnitt.Frachtschiff(seeweg.id, seeweg.hafenA, seeweg.hafenB, weg))
                }
                if (seeweg.richtung != FrachtRichtung.A_NACH_B) {
                    add(TransportAbschnitt.Frachtschiff(seeweg.id, seeweg.hafenB, seeweg.hafenA, weg.asReversed()))
                }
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

    internal fun blockierteHaefen(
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
