package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.runtime.*
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal class KartenModellQuelle(
    val karte: Spielkarte,
    val spieler: List<SpielerId>,
    val hervorhebung: KartenOrt?,
    val route: Set<KartenKante>,
    val konflikte: Set<Konflikt>,
    val bankZinsenJeAnleihe: Map<SpielerId, List<Geld>> = emptyMap(),
    val festeBankBestaende: Map<KartenFeld, GeschaeftsbankBestand>? = null,
    val spielerFarben: Map<SpielerId, SpielerFarbe> = emptyMap(),
) {
    override fun equals(other: Any?): Boolean = other is KartenModellQuelle &&
        karte === other.karte && spieler == other.spieler && spielerFarben == other.spielerFarben && hervorhebung == other.hervorhebung &&
        route === other.route && konflikte === other.konflikte &&
        bankZinsenJeAnleihe == other.bankZinsenJeAnleihe && festeBankBestaende == other.festeBankBestaende
    override fun hashCode(): Int {
        var hash = System.identityHashCode(karte)
        hash = hash * 31 + spieler.hashCode()
        hash = hash * 31 + spielerFarben.hashCode()
        hash = hash * 31 + (hervorhebung?.hashCode() ?: 0)
        hash = hash * 31 + System.identityHashCode(route)
        hash = hash * 31 + System.identityHashCode(konflikte)
        hash = hash * 31 + bankZinsenJeAnleihe.hashCode()
        return hash * 31 + festeBankBestaende.hashCode()
    }

    fun gleicherInhalt(other: KartenModellQuelle): Boolean = spieler == other.spieler && spielerFarben == other.spielerFarben &&
        hervorhebung == other.hervorhebung && route == other.route && konflikte == other.konflikte &&
        bankZinsenJeAnleihe == other.bankZinsenJeAnleihe && festeBankBestaende == other.festeBankBestaende && karte == other.karte
}

internal class VorbereitetesKartenModell(
    val quelle: KartenModellQuelle,
    val modell: Spielbrett3DModell?,
    val neuBerechnet: Boolean = false,
    val fehler: String? = null,
) {
    fun istAktuell(aktuell: KartenModellQuelle): Boolean = fehler == null && modell != null && quelle == aktuell
    // Marker und hervorgehobene Routen ändern keine zugrunde liegenden Ziele.
    // Weitere Klicks auf dieselbe Karte müssen während dieser Aufbereitung möglich bleiben.
    fun eingabenAktuell(aktuell: KartenModellQuelle): Boolean = fehler == null && modell != null &&
        quelle.karte === aktuell.karte && quelle.spieler == aktuell.spieler && quelle.konflikte === aktuell.konflikte
}

internal suspend fun bereiteKartenSpielModellVor(
    quelle: KartenModellQuelle,
    vorher: VorbereitetesKartenModell?,
): VorbereitetesKartenModell = withContext(Dispatchers.Default) {
    ensureActive()
    val gleich = vorher?.takeIf { it.fehler == null && it.modell != null && quelle.gleicherInhalt(it.quelle) }
    val modell = gleich?.modell ?: quelle.karte.zu3DModell(spielerReihenfolge = quelle.spieler,
        hervorhebung = quelle.hervorhebung, routenHervorhebung = quelle.route, konflikte = quelle.konflikte,
        vorherigesModell = vorher?.modell, bankZinsenJeAnleihe = quelle.bankZinsenJeAnleihe,
        festeBankBestaende = quelle.festeBankBestaende, spielerFarben = quelle.spielerFarben)
    ensureActive()
    VorbereitetesKartenModell(quelle, modell, neuBerechnet = gleich == null)
}

@Composable
internal fun rememberKartenSpielModell(quelle: KartenModellQuelle): State<VorbereitetesKartenModell?> {
    val ergebnis = remember { mutableStateOf<VorbereitetesKartenModell?>(null, referentialEqualityPolicy()) }
    LaunchedEffect(quelle) {
        val vorher = ergebnis.value
        ergebnis.value = try { bereiteKartenSpielModellVor(quelle, vorher) }
        catch (abbruch: CancellationException) { throw abbruch }
        catch (fehler: Exception) {
            VorbereitetesKartenModell(quelle, vorher?.modell, fehler = "Das Spielbrett konnte nicht vorbereitet werden.")
        }
    }
    return ergebnis
}
