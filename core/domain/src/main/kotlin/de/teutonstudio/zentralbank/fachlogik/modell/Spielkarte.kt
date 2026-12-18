package de.teutonstudio.zentralbank.fachlogik.modell

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val AKTUELLE_KARTEN_FORMAT_VERSION = 5
// Der Serialisierungsstandard bleibt 4 für ältere Spielstände ohne Versionsfeld.
const val KARTEN_FORMAT_VERSION_MIT_VORKOMMEN = 4
const val AELTESTE_UNTERSTUETZTE_KARTEN_FORMAT_VERSION = 3

/**
 * Hexagonaler Kartenausschnitt eines unbegrenzten Dreiecksgitters.
 *
 * Der Radius ist die Seitenlänge des Hexagons in Dreieckskanten. Ein Hexagon mit Radius 1
 * enthält sechs Dreiecke, eines mit Radius n genau 6 * n² Dreiecke. [zentrum] ist immer eine
 * echte Ecke des Dreiecksgitters.
 */
@Serializable
data class KartenHexagon(
    val zentrum: KartenEcke = KartenEcke(0, 0),
    val radius: Int = 1,
) {
    init {
        require(radius > 0) { "Der Kartenradius muss mindestens 1 betragen." }
        require(zentrum.y % 2 == 0) { "Das Hexagonzentrum muss eine Ecke des Dreiecksgitters sein." }
    }

    val anzahlFelder: Long get() = 6L * radius * radius

    fun mitMindestradiusFuer(positionen: Iterable<KartenFeld>): KartenHexagon = copy(
        radius = positionen.fold(1) { bisher, position ->
            maxOf(bisher, benoetigterRadius(position))
        },
    )
}

@Serializable
enum class KartenHimmelsmodus { FEST, NORDPOL, SUEDPOL }

@Serializable
data class KartenAusrichtung(
    val modus: KartenHimmelsmodus = KartenHimmelsmodus.FEST,
    val polFeld: KartenFeld? = null,
) {
    companion object {
        fun fuerKarte(id: String, name: String = ""): KartenAusrichtung =
            if (id.startsWith("vorlage-globus-") || name.startsWith("Globus – ")) KartenAusrichtung(KartenHimmelsmodus.NORDPOL)
            else KartenAusrichtung()
    }
}

/** Wiederverwendbare, unbelegte Grundlage einer Spielkarte. */
@Serializable
data class KartenVorlage(
    val formatVersion: Int = KARTEN_FORMAT_VERSION_MIT_VORKOMMEN,
    val id: String,
    val name: String,
    val hexagon: KartenHexagon = KartenHexagon(),
    @SerialName("landfelder")
    val gelaendefelder: List<GelaendeFeld> = emptyList(),
    val spezialfelder: List<Spezialfeld> = emptyList(),
    val vorkommen: List<RohstoffVorkommen> = emptyList(),
    val ausrichtung: KartenAusrichtung = KartenAusrichtung.fuerKarte(id, name),
) {

    @kotlinx.serialization.Transient
    private val grundlage = pruefeKartenGrundlage(
        formatVersion, id, name, hexagon, gelaendefelder, spezialfelder, vorkommen,
    )

    val landfelder: List<GelaendeFeld> get() = gelaendefelder
    val landNachPosition: Map<KartenFeld, GelaendeTyp> get() = grundlage.landNachPosition
    val vorkommenNachPosition: Map<KartenFeld, VorkommensArt> get() = grundlage.vorkommenNachPosition

    fun vorkommenAn(position: KartenFeld): VorkommensArt? = vorkommenNachPosition[position]

    fun alsSpielkarte(spielId: String = id): Spielkarte = Spielkarte(
        formatVersion = formatVersion,
        id = spielId,
        name = name,
        hexagon = hexagon,
        gelaendefelder = gelaendefelder,
        spezialfelder = spezialfelder,
        vorkommen = vorkommen,
        ausrichtung = ausrichtung,
    )
}

/** Karte einer Partie: unveränderliches Hexagon mit veränderlicher Spielbelegung. */
@Serializable
data class Spielkarte(
    val formatVersion: Int = KARTEN_FORMAT_VERSION_MIT_VORKOMMEN,
    val id: String,
    val name: String,
    val hexagon: KartenHexagon = KartenHexagon(),
    @SerialName("landfelder")
    val gelaendefelder: List<GelaendeFeld> = emptyList(),
    val spezialfelder: List<Spezialfeld> = emptyList(),
    val vorkommen: List<RohstoffVorkommen> = emptyList(),
    val belegung: KartenBelegung = KartenBelegung(),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val gitterringe: Boolean = false,
    // Karten aus bestehenden Partien enthalten diesen Schalter noch nicht.
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val nahrungskette: Boolean = false,
    val ausrichtung: KartenAusrichtung = KartenAusrichtung.fuerKarte(id, name),
    /** Nur zum Nachspielen bereits gebuchter Züge vor SeewegeAktualisiert. */
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val historischeWasserwege: Boolean = false,
) {

    @kotlinx.serialization.Transient
    private val grundlage = pruefeKartenGrundlage(
        formatVersion, id, name, hexagon, gelaendefelder, spezialfelder, vorkommen,
    )

    val landfelder: List<GelaendeFeld> get() = gelaendefelder
    val landNachPosition: Map<KartenFeld, GelaendeTyp> get() = grundlage.landNachPosition
    val vorkommenNachPosition: Map<KartenFeld, VorkommensArt> get() = grundlage.vorkommenNachPosition

    val gewaesser: Kartengewaesser get() = grundlage.gewaesser

    internal val schienenKantenFuerPruefung: Set<KartenKante>? get() = grundlage.schienenKanten?.kanten

    /** Geländeprüfung unabhängig von Eigentum, Belegung und verfügbaren Baustoffen. */
    fun istSchienenkante(kante: KartenKante): Boolean {
        schienenKantenFuerPruefung?.let { return kante in it }
        val nachbarn = angrenzendeFelder(kante)
        return nachbarn.size == 2 && nachbarn.all(hexagon::enthaelt) && (nachbarn.any { it in landNachPosition } ||
            kante.istBrueckenkante(hexagon::enthaelt, landNachPosition::containsKey))
    }

    fun istKuestenkante(kante: KartenKante): Boolean {
        grundlage.schienenKanten?.let { return kante in it.kueste }
        val nachbarn = angrenzendeFelder(kante)
        return nachbarn.size == 2 && nachbarn.all(hexagon::enthaelt) && nachbarn.count { it in landNachPosition } == 1
    }

    /** Die neue Kante kann am Ende oder in der Mitte einer Dreierfolge liegen, auch bei umgekehrter Baurichtung. */
    fun kuestenfolgeErlaubt(kante: KartenKante, geplant: List<KartenKante> = emptyList()): Boolean {
        if (!istKuestenkante(kante)) return true
        fun laenge(ort: KartenEcke, vorher: KartenEcke, rest: Int): Int {
            var maximum = 0
            for (ziel in benachbarteEcken(ort)) {
                if (ziel == vorher) continue
                val weitere = KartenKante.zwischen(ort, ziel)
                if (weitere !in belegung.kantenNachPosition && weitere !in geplant || !istKuestenkante(weitere)) continue
                if (rest == 1 || laenge(ziel, ort, 1) == 1) return rest
                maximum = 1
            }
            return maximum
        }
        val links = laenge(kante.anfang, kante.ende, 2)
        return links < 2 && links + laenge(kante.ende, kante.anfang, 2 - links) < 2
    }

    fun moeglicheSchienenkanten(): Set<KartenKante> {
        val kanten = schienenKantenFuerPruefung ?: schienenKanten(hexagon, landNachPosition.keys).kanten
        return if (spezialfelder.isEmpty()) kanten else kanten - spezialfelder.flatMap { it.gesperrteKanten() }.toSet()
    }

    /** Beim Laden entstehen wieder gewöhnliche Listen. Für viele Bauproben
     * dieselben unveränderlichen Geländedaten wie bei der Kartenprüfung nutzen.
     * Belegung und Regelprofil bleiben unverändert. */
    fun fuerPlanung(): Spielkarte {
        val daten = grundlage.daten
        if (gelaendefelder === daten.land && spezialfelder === daten.spezial && vorkommen === daten.vorkommen) return this
        // Auch nach einer nachträglichen Änderung von Eingabelisten nur deren
        // aktuellen Inhalt übernehmen und durch den Kartenkonstruktor prüfen.
        return copy(
            gelaendefelder = if (gelaendefelder == daten.land) daten.land else Kartendaten(gelaendefelder),
            spezialfelder = if (spezialfelder == daten.spezial) daten.spezial else Kartendaten(spezialfelder),
            vorkommen = if (vorkommen == daten.vorkommen) daten.vorkommen else Kartendaten(vorkommen),
        )
    }

    internal val wasserwegGeometrie: WasserwegGeometrie by lazy(LazyThreadSafetyMode.PUBLICATION) {
        wasserwegGeometrieFuer(hexagon, gelaendefelder)
    }

    init {
        belegung.pruefeFuer(this)
    }


    fun vorkommenAn(position: KartenFeld): VorkommensArt? = vorkommenNachPosition[position]

    fun alsVorlage(vorlagenId: String = id): KartenVorlage = KartenVorlage(
        formatVersion = formatVersion,
        id = vorlagenId,
        name = name,
        hexagon = hexagon,
        gelaendefelder = gelaendefelder,
        spezialfelder = spezialfelder,
        vorkommen = vorkommen,
        ausrichtung = ausrichtung,
    )

    fun istFischerstandort(position: KartenFeld): Boolean = position in landNachPosition &&
        (istTeichfeld(position) || gitterringe && position.kanten().any { kante ->
            angrenzendeFelder(kante).any { it !in landNachPosition && enthaeltFeld(it) }
        })

    fun pruefeFeldAnlage(position: KartenFeld, anlage: FeldAnlage) {
        val gelaende = requireNotNull(landNachPosition[position]) {
            "Eine Feldanlage darf nur auf Gelände stehen: $position."
        }
        val typ = (anlage as? FeldAnlage.Wirtschaftsregion)?.bauteil
        val teich = istTeichfeld(position)
        require(typ?.benoetigtNahrungskette != true || nahrungskette) { "Diese Partie verwendet noch die direkte Nahrungsproduktion." }
        require(if (typ == BauteilTyp.ANGLER) istFischerstandort(position) else !teich) {
            if (teich) "Auf einem Teichfeld darf nur ein Fischer stehen: $position."
            else if (gitterringe) "Ein Fischer braucht einen Teich oder eine Küste: $position."
            else "Ein Fischer darf nur auf einem Teichfeld stehen: $position."
        }
        when (typ) {
            BauteilTyp.FOERSTER -> require(gelaende == GelaendeTyp.WALD) {
                "Ein Förster darf nur auf einem Waldgebiet gebaut werden: $position."
            }
            BauteilTyp.ACKERBAU -> require(gelaende == GelaendeTyp.EBENE) {
                "Ackerbau ist nur auf einer Ebene möglich: $position."
            }
            BauteilTyp.VIEHHOF -> require(gelaende == GelaendeTyp.EBENE) {
                "Ein Viehhof darf nur auf einer Ebene gebaut werden: $position."
            }
            else -> Unit
        }
        typ?.benoetigtesVorkommen?.let { art ->
            require(hatVorkommenFuerAbbau(position, art)) {
                "${art.anzeigeName}-Abbau braucht ein passendes Vorkommen: $position."
            }
        }
    }

    /** Karten vor Format 4 speichern keine Lagerstätten. */
    fun hatVorkommenFuerAbbau(position: KartenFeld, art: VorkommensArt): Boolean =
        formatVersion < KARTEN_FORMAT_VERSION_MIT_VORKOMMEN || vorkommenAn(position) == art
}

@Serializable
data class KartenFeld(
    val zeile: Int,
    val spalte: Int,
    val haelfte: DreieckHaelfte,
)

typealias KartenDreieck = KartenFeld

@Serializable
enum class DreieckHaelfte {
    OBEN,
    UNTEN,
}

@Serializable
data class GelaendeFeld(
    val position: KartenFeld,
    val gelaende: GelaendeTyp,
)

typealias Landfeld = GelaendeFeld

@Serializable
enum class GelaendeTyp {
    EBENE,
    WALD,
    GEBIRGE,
    WUESTE,
    SUMPF,
}

@Serializable
enum class VorkommensArt(val anzeigeName: String) {
    ROHOEL("Rohöl"),
    EISENERZ("Eisenerz"),
    KOHLE("Kohle"),
    LEHM("Lehm"),
    WASSEROEL("Wasseröl");

    fun erlaubtAuf(gelaende: GelaendeTyp, formatVersion: Int): Boolean =
        this != WASSEROEL && (formatVersion > KARTEN_FORMAT_VERSION_MIT_VORKOMMEN ||
            this == ROHOEL || gelaende == GelaendeTyp.GEBIRGE)
}

val BauteilTyp.benoetigtesVorkommen: VorkommensArt?
    get() = when (this) {
        BauteilTyp.BOHRTURM -> VorkommensArt.ROHOEL
        BauteilTyp.EISENMINE -> VorkommensArt.EISENERZ
        BauteilTyp.KOHLEMINE -> VorkommensArt.KOHLE
        BauteilTyp.LEHMINE -> VorkommensArt.LEHM
        else -> null
    }

@Serializable
data class RohstoffVorkommen(
    val position: KartenFeld,
    val art: VorkommensArt,
)

/** Ein aus den sechs Geländedreiecken um [mittelpunkt] gebildetes Sonderfeld. */
@Serializable
data class Spezialfeld(
    val typ: SpezialfeldTyp,
    val mittelpunkt: KartenEcke,
) {
    val positionen: List<KartenFeld> get() = angrenzendeFelder(mittelpunkt)
}

@Serializable
enum class SpezialfeldTyp {
    TEICH,
}

private class GepruefteKartenGrundlage(val daten: KartenGrundlageSchluessel) {
    private val land get() = daten.land
    private val vorkommen get() = daten.vorkommen
    val landNachPosition: Map<KartenFeld, GelaendeTyp> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        java.util.Collections.unmodifiableMap(land.associate { it.position to it.gelaende })
    }
    val vorkommenNachPosition: Map<KartenFeld, VorkommensArt> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        java.util.Collections.unmodifiableMap(vorkommen.associate { it.position to it.art })
    }
    val gewaesser by lazy { Kartengewaesser(daten.hexagon, landNachPosition.keys) }
    val schienenKanten: SchienenGeometrie? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        // Extreme Feldkoordinaten können beim Erzeugen ihrer Ecken überlaufen.
        // Solche Grundlagen behalten die bisherige Prüfung nur der angefragten Kante.
        val sicher = Int.MAX_VALUE / 8
        if (land.any { it.position.zeile !in -sicher..sicher || it.position.spalte !in -sicher..sicher }) null
        else schienenKanten(daten.hexagon, landNachPosition.keys)
    }
}

// Ein Bot prüft viele Belegungen desselben Geländes. Nur eigene, unveränderliche
// Kopien dürfen den vorberechneten Hash und die Identitätsabkürzung verwenden.
private class Kartendaten<T>(werte: List<T>) : AbstractList<T>(), RandomAccess {
    private val kopie = werte.toList()
    override val size get() = kopie.size
    override fun get(index: Int): T = kopie[index]
    private val inhaltswert = kopie.hashCode()
    override fun hashCode() = inhaltswert
}

internal fun Spielkarte.mitFestemGelaende() = fuerPlanung().copy(
    gitterringe = true,
    nahrungskette = true,
)

private class KartenGrundlageSchluessel(
    val formatVersion: Int,
    val hexagon: KartenHexagon,
    val land: List<GelaendeFeld>,
    val spezial: List<Spezialfeld>,
    val vorkommen: List<RohstoffVorkommen>,
) {
    private val hash = listOf(formatVersion, hexagon.hashCode(), inhaltsHash(land), inhaltsHash(spezial), inhaltsHash(vorkommen))
        .fold(1) { wert, teil -> 31 * wert + teil }
    override fun hashCode(): Int = hash
    override fun equals(other: Any?): Boolean = this === other || other is KartenGrundlageSchluessel &&
        hash == other.hash && formatVersion == other.formatVersion && hexagon == other.hexagon &&
        gleicherInhalt(land, other.land) && gleicherInhalt(spezial, other.spezial) && gleicherInhalt(vorkommen, other.vorkommen)

    // Nur eingefrorene Listen als Cache-Schlüssel speichern. Spätere Änderungen
    // an Eingabelisten dürfen keinen bereits geprüften Cacheeintrag verändern.
    fun eingefroren() = KartenGrundlageSchluessel(formatVersion, hexagon, einfrieren(land), einfrieren(spezial), einfrieren(vorkommen))

    private fun <T> einfrieren(liste: List<T>): List<T> = if (liste is Kartendaten<*>) liste else Kartendaten(liste)
    private fun inhaltsHash(liste: List<*>): Int = if (liste is Kartendaten<*>) liste.hashCode() else liste.fold(1) { hash, wert -> 31 * hash + (wert?.hashCode() ?: 0) }
    private fun gleicherInhalt(a: List<*>, b: List<*>): Boolean {
        if (a === b) return true
        if (a.size != b.size) return false
        val links = a.iterator()
        val rechts = b.iterator()
        while (links.hasNext()) if (links.next() != rechts.next()) return false
        return true
    }
}

private val gepruefteGrundlagen = object : LinkedHashMap<KartenGrundlageSchluessel, GepruefteKartenGrundlage>(8, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<KartenGrundlageSchluessel, GepruefteKartenGrundlage>?): Boolean = size > 8
}

private fun pruefeKartenGrundlage(
    formatVersion: Int,
    id: String,
    name: String,
    hexagon: KartenHexagon,
    gelaendefelder: List<GelaendeFeld>,
    spezialfelder: List<Spezialfeld>,
    vorkommen: List<RohstoffVorkommen>,
): GepruefteKartenGrundlage {
    require(formatVersion in AELTESTE_UNTERSTUETZTE_KARTEN_FORMAT_VERSION..AKTUELLE_KARTEN_FORMAT_VERSION) {
        "Nicht unterstützte Kartenformatversion: $formatVersion."
    }
    require(formatVersion >= KARTEN_FORMAT_VERSION_MIT_VORKOMMEN || vorkommen.isEmpty()) {
        "Rohstoffvorkommen benötigen Kartenformatversion 4 oder neuer."
    }
    require(id.isNotBlank()) { "Karten-ID darf nicht leer sein." }
    require(name.isNotBlank()) { "Kartenname darf nicht leer sein." }

    val schluessel = KartenGrundlageSchluessel(formatVersion, hexagon, gelaendefelder, spezialfelder, vorkommen)
    synchronized(gepruefteGrundlagen) { gepruefteGrundlagen[schluessel]?.let { return it } }

    val positionen = gelaendefelder.map(GelaendeFeld::position)
    require(positionen.size == positionen.toSet().size) {
        "Jedes Dreieck darf höchstens ein Geländefeld tragen."
    }
    positionen.forEach { position ->
        require(hexagon.enthaelt(position)) {
            "Dreieck liegt außerhalb des Kartenhexagons: $position."
        }
    }

    val landPositionen = positionen.toSet()
    val landNachPosition = gelaendefelder.associate { feld -> feld.position to feld.gelaende }
    val vonSpezialfeldernBelegt = mutableSetOf<KartenFeld>()
    spezialfelder.forEach { spezialfeld ->
        val spezialPositionen = spezialfeld.positionen
        require(spezialPositionen.size == 6) {
            "Ein Spezialfeld muss aus genau sechs Dreiecken bestehen."
        }
        spezialPositionen.forEach { position ->
            require(position in landPositionen) {
                "Ein Spezialfeld darf nur auf Gelände liegen: $position."
            }
            require(hexagon.enthaelt(position)) {
                "Spezialfeld-Dreieck liegt außerhalb des Kartenhexagons: $position."
            }
            require(vonSpezialfeldernBelegt.add(position)) {
                "Spezialfelder dürfen sich nicht überlagern: $position."
            }
        }
    }

    val vorkommensPositionen = vorkommen.map(RohstoffVorkommen::position)
    require(vorkommensPositionen.size == vorkommensPositionen.toSet().size) {
        "Jedes Feld darf höchstens ein Rohstoffvorkommen tragen."
    }
    vorkommen.forEach { eintrag ->
        if (eintrag.art == VorkommensArt.WASSEROEL) {
            require(hexagon.enthaelt(eintrag.position) && eintrag.position !in landPositionen) {
                "Wasseröl muss auf einem Wasserfeld innerhalb der Karte liegen."
            }
            return@forEach
        }
        val gelaende = requireNotNull(landNachPosition[eintrag.position]) {
            "Ein Rohstoffvorkommen darf nur auf Land liegen: ${eintrag.position}."
        }
        require(eintrag.position !in vonSpezialfeldernBelegt) {
            "Auf einem Spezialfeld darf kein Rohstoffvorkommen liegen: ${eintrag.position}."
        }
        require(eintrag.art.erlaubtAuf(gelaende, formatVersion)) {
            "${eintrag.art.anzeigeName} darf nur im Gebirge vorkommen: ${eintrag.position}."
        }
    }

    val eingefroren = schluessel.eingefroren()
    val grundlage = GepruefteKartenGrundlage(eingefroren)
    return synchronized(gepruefteGrundlagen) {
        gepruefteGrundlagen[eingefroren] ?: grundlage.also { gepruefteGrundlagen[eingefroren] = it }
    }
}
