package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.modell.Belagerung
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.Konflikt
import de.teutonstudio.zentralbank.fachlogik.modell.KriegsStatus
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import kotlin.math.atan2

// Lokaler Drehpunkt des Turms in panzer.glb, gemessen entlang der Fahrzeugachse.
internal const val TURM_X = -.06f
internal const val TURM_Y = .355f
internal const val FAHRZEUG_LAENGE = .65f

internal data class PanzerZiel(val turmdrehung: Float, val belagerung: KartenEcke?)

/** Nur beobachtete Truppen aktiver Gegenspieler. Die Drehung ist relativ zum Fahrgestell. */
internal fun SpielbrettGeometrie.panzerZiele(
    objekte: SpielbrettObjektDarstellung,
    kriege: Collection<Konflikt>,
    belagerungen: List<Belagerung>,
): Map<KantenObjektAuflage, PanzerZiel> {
    if (kriege.isEmpty()) return emptyMap()
    val gegner = mutableMapOf<String, MutableSet<String>>()
    for (krieg in kriege) {
        if (krieg.status == KriegsStatus.BEENDET) continue
        for (a in krieg.aggressoren) for (b in krieg.verteidiger) {
            if (krieg.hatWaffenstillstand(a, b)) continue
            gegner.getOrPut(a.wert) { mutableSetOf() }.add(b.wert)
            gegner.getOrPut(b.wert) { mutableSetOf() }.add(a.wert)
        }
    }
    if (gegner.isEmpty()) return emptyMap()

    data class Truppe(val objekt: KantenObjektAuflage, val spieler: String, val mitte: BrettPunkt, val achse: BrettPunkt)
    val truppen = objekte.kanten.mapNotNull { objekt ->
        if (objekt.typ.form != SpielObjektForm.PANZER && objekt.typ.form != SpielObjektForm.KRIEGSSCHIFF) return@mapNotNull null
        val id = objekt.typ.spieler.singleOrNull() ?: return@mapNotNull null
        if (id !in gegner) return@mapNotNull null
        val a = punkt(objekt.position.anfang) ?: return@mapNotNull null
        val b = punkt(objekt.position.ende) ?: return@mapNotNull null
        Truppe(objekt, id, (a + b) * .5f, (b - a).einheit())
    }.sortedWith(compareBy({ it.objekt.position.anfang }, { it.objekt.position.ende }))
    val belagert = belagerungen.associateBy { it.standort }
    val standorte = objekte.ecken.filter { it.typ.zustand == ObjektDarstellungsZustand.BELAGERT }
        .associate { it.position to it.typ.spieler.singleOrNull() }
    fun belagertVon(ecke: KartenEcke, id: String): Boolean {
        val lage = belagert[ecke] ?: return false
        return standorte[ecke] == lage.verteidiger.wert && lage.verteidiger.wert in gegner.getValue(id) &&
            SpielerId(id) in lage.beteiligteBelagerer
    }
    val versatz = TURM_X * SpielbrettModellAsset.PANZER.massstabFuerGrundflaeche(FAHRZEUG_LAENGE)
    return buildMap {
        for ((objekt, id, mitte, achse) in truppen) {
            if (objekt.typ.form != SpielObjektForm.PANZER) continue
            val feinde = gegner.getValue(id)
            val kante = objekt.position
            val belagerung = when {
                belagertVon(kante.anfang, id) -> kante.anfang
                belagertVon(kante.ende, id) -> kante.ende
                else -> null
            }
            var abstand = Float.POSITIVE_INFINITY
            var ziel = belagerung?.let(::punkt)
            if (belagerung == null) for (andere in truppen) {
                if (andere.spieler !in feinde || andere.objekt.position == objekt.position) continue
                val dx = andere.mitte.x - mitte.x
                val dz = andere.mitte.z - mitte.z
                val quadrat = dx * dx + dz * dz
                if (quadrat < abstand) {
                    abstand = quadrat
                    ziel = andere.mitte
                }
            }
            val richtung = (ziel ?: continue) - (mitte + achse * versatz)
            val vor = achse.x * richtung.x + achse.z * richtung.z
            val links = achse.z * richtung.x - achse.x * richtung.z
            put(objekt, PanzerZiel(Math.toDegrees(atan2(links, vor).toDouble()).toFloat(), belagerung))
        }
    }
}
