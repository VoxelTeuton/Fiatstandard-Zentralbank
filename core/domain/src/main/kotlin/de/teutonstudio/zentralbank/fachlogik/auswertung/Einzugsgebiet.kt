package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlin.math.abs

fun Spielkarte.radiusFuer(typ: EckGebaeudeTyp): Int = typ.radius(gitterringe)

internal fun EckGebaeudeTyp.radius(gitterringe: Boolean) = einzugsRadius + if (gitterringe) 1 else 0

/** Kartenkoordinaten x = 2q + r und y = 2r. Maßgeblich ist die entfernteste Ecke. */
fun KartenEcke.gitterAbstand(ziel: KartenEcke): Long {
    val r = (ziel.y.toLong() - y) / 2
    val q = (ziel.x.toLong() - x - r) / 2
    return maxOf(abs(q), abs(r), abs(q + r))
}

fun KartenEcke.ring(feld: KartenFeld): Int = feld.ecken().maxOf(::gitterAbstand).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

fun Spielkarte.faktor(typ: EckGebaeudeTyp, ring: Int): Int = typ.faktor(gitterringe, ring)

internal fun EckGebaeudeTyp.faktor(gitterringe: Boolean, ring: Int): Int = when {
    ring !in 1..radius(gitterringe) -> 0
    !gitterringe -> einzugsRadius
    this == EckGebaeudeTyp.HAUPTBAHNHOF -> when (ring) { 1 -> 3; 4 -> 1; else -> 2 }
    else -> radius(gitterringe) + 1 - ring
}

/** Ein Gleis erschließt freie Betriebe. Ein Betrieb im Standortbereich bleibt auch
 * während einer Belagerung und bis zum Wiederaufbau an diesen Bereich gebunden. */
internal fun Spielkarte.verarbeitungBrauchtStandort(feld: KartenFeld): Boolean {
    if (!gitterringe) return false
    val typ = (belegung.felderNachPosition[feld]?.anlage as? FeldAnlage.Wirtschaftsregion)?.bauteil ?: return false
    return rezept(typ).produktionsArt == ProduktionsArt.VERARBEITUNG &&
        belegung.ecken.any { it.position.ring(feld) <= radiusFuer(it.typ) }
}

internal fun Spielkarte.gleisanschlussErlaubt(feld: KartenFeld, gleis: KartenKante, spieler: SpielerId): Boolean {
    val anlage = belegung.felderNachPosition[feld]?.anlage ?: return true
    if (AnleihenAuswertung.istGeschaeftsbank(anlage)) {
        return belegung.kantenNachPosition[gleis]?.erbautVon == spieler
    }
    return !verarbeitungBrauchtStandort(feld)
}
