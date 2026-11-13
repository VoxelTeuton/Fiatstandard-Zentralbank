package de.teutonstudio.zentralbank.fachlogik.modell

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val AKTUELLE_KARTEN_FORMAT_VERSION = 4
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

/** Wiederverwendbare, unbelegte Grundlage einer Spielkarte. */
@Serializable
data class KartenVorlage(
    val formatVersion: Int = AKTUELLE_KARTEN_FORMAT_VERSION,
    val id: String,
    val name: String,
    val hexagon: KartenHexagon = KartenHexagon(),
    @SerialName("landfelder")
    val gelaendefelder: List<GelaendeFeld> = emptyList(),
    val spezialfelder: List<Spezialfeld> = emptyList(),
    val vorkommen: List<RohstoffVorkommen> = emptyList(),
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
    )
}

/** Karte einer Partie: unveränderliches Hexagon mit veränderlicher Spielbelegung. */
@Serializable
data class Spielkarte(
    val formatVersion: Int = AKTUELLE_KARTEN_FORMAT_VERSION,
    val id: String,
    val name: String,
    val hexagon: KartenHexagon = KartenHexagon(),
    @SerialName("landfelder")
    val gelaendefelder: List<GelaendeFeld> = emptyList(),
    val spezialfelder: List<Spezialfeld> = emptyList(),
    val vorkommen: List<RohstoffVorkommen> = emptyList(),
    val belegung: KartenBelegung = KartenBelegung(),
) {

    @kotlinx.serialization.Transient
    private val grundlage = pruefeKartenGrundlage(
        formatVersion, id, name, hexagon, gelaendefelder, spezialfelder, vorkommen,
    )

    val landfelder: List<GelaendeFeld> get() = gelaendefelder
    val landNachPosition: Map<KartenFeld, GelaendeTyp> get() = grundlage.landNachPosition
    val vorkommenNachPosition: Map<KartenFeld, VorkommensArt> get() = grundlage.vorkommenNachPosition

    internal val landKantenFuerPruefung: Set<KartenKante>? get() = grundlage.landKanten

    internal val wasserwegGeometrie: WasserwegGeometrie by lazy(LazyThreadSafetyMode.PUBLICATION) {
        wasserwegGeometrieFuer(hexagon, gelaendefelder)
    }

    init {
        belegung.pruefeFuer(this)
        pruefeVorkommensBelegung()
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
    )

    private fun pruefeVorkommensBelegung() {
        if (formatVersion < 4) return
        belegung.felder.forEach { feldBelegung ->
            val wirtschaftsregion = feldBelegung.anlage as? FeldAnlage.Wirtschaftsregion
                ?: return@forEach
            val position = feldBelegung.position
            when (wirtschaftsregion.bauteil) {
                BauteilTyp.EISENMINE -> pruefeBergbauStandort(
                    position = position,
                    erwartet = VorkommensArt.EISENERZ,
                    bezeichnung = "Eisenmine",
                )
                BauteilTyp.KOHLEMINE -> pruefeBergbauStandort(
                    position = position,
                    erwartet = VorkommensArt.KOHLE,
                    bezeichnung = "Kohlemine",
                )
                BauteilTyp.LEHMINE -> pruefeBergbauStandort(
                    position = position,
                    erwartet = VorkommensArt.LEHM,
                    bezeichnung = "Lehmmine",
                )
                BauteilTyp.BOHRTURM -> require(vorkommenAn(position) == VorkommensArt.ROHOEL) {
                    "Ein Bohrturm braucht ein Rohölvorkommen: $position."
                }
                else -> Unit
            }
        }
    }

    private fun pruefeBergbauStandort(
        position: KartenFeld,
        erwartet: VorkommensArt,
        bezeichnung: String,
    ) {
        require(landNachPosition[position] == GelaendeTyp.GEBIRGE) {
            "Eine $bezeichnung darf nur im Gebirge gebaut werden: $position."
        }
        require(vorkommenAn(position) == erwartet) {
            "Eine $bezeichnung braucht ein passendes ${erwartet.anzeigeName}-Vorkommen: $position."
        }
    }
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

private class GepruefteKartenGrundlage(
    private val land: List<GelaendeFeld>,
    private val vorkommen: List<RohstoffVorkommen>,
) {
    val landNachPosition: Map<KartenFeld, GelaendeTyp> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        java.util.Collections.unmodifiableMap(land.associate { it.position to it.gelaende })
    }
    val vorkommenNachPosition: Map<KartenFeld, VorkommensArt> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        java.util.Collections.unmodifiableMap(vorkommen.associate { it.position to it.art })
    }
    val landKanten: Set<KartenKante>? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        // Extreme Feldkoordinaten können beim Erzeugen ihrer Ecken überlaufen.
        // Solche Grundlagen behalten die bisherige Prüfung nur der angefragten Kante.
        val sicher = Int.MAX_VALUE / 8
        if (land.any { it.position.zeile !in -sicher..sicher || it.position.spalte !in -sicher..sicher }) null
        else {
            val anzahl = mutableMapOf<KartenKante, Int>()
            land.forEach { feld -> feld.position.kanten().forEach { kante ->
                anzahl[kante] = anzahl.getOrDefault(kante, 0) + 1
            } }
            java.util.Collections.unmodifiableSet(anzahl.entries.filter { it.value == 2 }.mapTo(linkedSetOf()) { it.key })
        }
    }
}

private class KartenGrundlageSchluessel(
    val hexagon: KartenHexagon,
    val land: List<GelaendeFeld>,
    val spezial: List<Spezialfeld>,
    val vorkommen: List<RohstoffVorkommen>,
) {
    private val hash = 31 * (31 * (31 * hexagon.hashCode() + inhaltsHash(land)) + inhaltsHash(spezial)) + inhaltsHash(vorkommen)
    override fun hashCode(): Int = hash
    override fun equals(other: Any?): Boolean = this === other || other is KartenGrundlageSchluessel &&
        hash == other.hash && hexagon == other.hexagon &&
        gleicherInhalt(land, other.land) && gleicherInhalt(spezial, other.spezial) && gleicherInhalt(vorkommen, other.vorkommen)

    // Nur eingefrorene Listen als Cache-Schlüssel speichern. Spätere Änderungen
    // an Eingabelisten dürfen keinen bereits geprüften Cacheeintrag verändern.
    fun eingefroren() = KartenGrundlageSchluessel(hexagon, land.toList(), spezial.toList(), vorkommen.toList())

    private fun inhaltsHash(liste: List<*>): Int = liste.fold(1) { hash, wert -> 31 * hash + (wert?.hashCode() ?: 0) }
    private fun gleicherInhalt(a: List<*>, b: List<*>): Boolean {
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
    require(formatVersion >= 4 || vorkommen.isEmpty()) {
        "Rohstoffvorkommen benötigen Kartenformatversion 4 oder neuer."
    }
    require(id.isNotBlank()) { "Karten-ID darf nicht leer sein." }
    require(name.isNotBlank()) { "Kartenname darf nicht leer sein." }

    val schluessel = KartenGrundlageSchluessel(hexagon, gelaendefelder, spezialfelder, vorkommen)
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
        require(eintrag.position in landPositionen) {
            "Ein Rohstoffvorkommen darf nur auf Land liegen: ${eintrag.position}."
        }
        require(eintrag.position !in vonSpezialfeldernBelegt) {
            "Auf einem Spezialfeld darf kein Rohstoffvorkommen liegen: ${eintrag.position}."
        }
        if (eintrag.art in setOf(VorkommensArt.EISENERZ, VorkommensArt.KOHLE, VorkommensArt.LEHM)) {
            require(landNachPosition[eintrag.position] == GelaendeTyp.GEBIRGE) {
                "${eintrag.art.anzeigeName} darf nur im Gebirge vorkommen: ${eintrag.position}."
            }
        }
    }

    val eingefroren = schluessel.eingefroren()
    val grundlage = GepruefteKartenGrundlage(eingefroren.land, eingefroren.vorkommen)
    return synchronized(gepruefteGrundlagen) {
        gepruefteGrundlagen[eingefroren] ?: grundlage.also { gepruefteGrundlagen[eingefroren] = it }
    }
}
