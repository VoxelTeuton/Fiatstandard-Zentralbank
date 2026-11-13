package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import de.teutonstudio.zentralbank.fachlogik.modell.*

internal data class KartenDetailBerechtigungen(
    val aufwertbareEcken: Set<KartenEcke>,
    val aenderbareSeewege: Set<String>,
    val beweglicheTruppen: Set<String>,
)

@Composable
internal fun rememberKartenDetailBerechtigungen(
    belegung: KartenBelegung, spieler: SpielerId?, planungsmodus: Boolean,
    epizugAktiv: Boolean, truppenAusgewaehlt: Boolean,
): KartenDetailBerechtigungen {
    val aufwertungAktiv = spieler != null && (planungsmodus || epizugAktiv)
    val seewegAktiv = spieler != null && !planungsmodus && epizugAktiv
    val truppenAktiv = seewegAktiv && !truppenAusgewaehlt
    val ecken = remember(belegung.ecken, spieler, aufwertungAktiv) {
        if (!aufwertungAktiv) emptySet() else belegung.ecken.asSequence().filter {
            it.besitzer == spieler && it.zustand == BauwerkZustand.INTAKT &&
                (it.typ == EckGebaeudeTyp.BAHNHOF || it.typ == EckGebaeudeTyp.HAFEN)
        }.map { it.position }.toSet()
    }
    val seewege = remember(belegung.seewege, spieler, seewegAktiv) {
        if (!seewegAktiv) emptySet() else belegung.seewege.asSequence()
            .filter { it.besitzer == spieler }.map { it.id }.toSet()
    }
    val truppen = remember(belegung.kriegseinheiten, spieler, truppenAktiv) {
        if (!truppenAktiv) emptySet() else belegung.kriegseinheiten.asSequence()
            .filter { it.besitzer == spieler }.map { it.id }.toSet()
    }
    return remember(ecken, seewege, truppen) { KartenDetailBerechtigungen(ecken, seewege, truppen) }
}
