package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.runtime.*
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal class KartenAktionsQuelle(
    val zustand: SpielZustand,
    val werkzeug: SpielKartenWerkzeug,
    val ziel: KartenOrt,
    val seewegStart: KartenOrt.Ecke? = null,
    val seewegBearbeitungId: String? = null,
    val truppenStart: KartenOrt.Kante? = null,
    val truppenIds: List<String> = emptyList(),
) {
    override fun equals(other: Any?): Boolean = other is KartenAktionsQuelle &&
        zustand === other.zustand && werkzeug == other.werkzeug && ziel == other.ziel &&
        seewegStart == other.seewegStart &&
        seewegBearbeitungId == other.seewegBearbeitungId && truppenStart == other.truppenStart &&
        truppenIds === other.truppenIds
    override fun hashCode(): Int = System.identityHashCode(zustand) * 31 +
        listOf(werkzeug, ziel, seewegStart, seewegBearbeitungId, truppenStart).hashCode() * 31 +
        System.identityHashCode(truppenIds)
}

internal class GepruefteKartenAktion(
    val quelle: KartenAktionsQuelle,
    val lager: Result<SpielEreignis>,
    val bauteil: BauteilTyp?,
    val fehlende: Map<Rohstoff, Int>,
    val finanziert: Result<SpielEreignis>?,
    val hinweis: String,
    val ausbau: SpielZustand? = null,
)

private inline fun <T> aktionsPruefung(block: () -> T): Result<T> = runCatching(block).onFailure {
    if (it is CancellationException) throw it
}

internal suspend fun bereiteKartenAktionVor(quelle: KartenAktionsQuelle): GepruefteKartenAktion = withContext(Dispatchers.Default) {
    ensureActive()
    val zustand = quelle.zustand
    val entwurf = aktionsPruefung {
        quelle.werkzeug.erstelleEreignis(zustand, quelle.ziel,
            quelle.seewegStart, quelle.seewegBearbeitungId, quelle.truppenStart, quelle.truppenIds)
    }
    ensureActive()
    var ausbau: SpielZustand? = null
    val lager = aktionsPruefung {
        val ereignis = entwurf.getOrThrow()
        val folge = SpielRegelwerk.wendeAn(zustand, ereignis).getOrThrow()
        if (ereignis is SpielEreignis.EckGebaeudeAufgewertet) ausbau = folge
        ereignis
    }
    ensureActive()
    val bauteil = when (val ereignis = entwurf.getOrNull()) {
        is SpielEreignis.SeewegRouteGeaendert -> null
        is SpielEreignis.SeewegEingerichtet -> if (zustand.mk3) null else BauteilTyp.FRACHTSCHIFF
        is SpielEreignis.EckGebaeudeGebaut -> BauteilTyp.valueOf(ereignis.typ.name)
        is SpielEreignis.EckGebaeudeAufgewertet -> when (ereignis.zu) {
            EckGebaeudeTyp.GROSSBAHNHOF -> BauteilTyp.GROSSBAHNHOF
            EckGebaeudeTyp.GROSSHAFEN -> BauteilTyp.GROSSHAFEN
            else -> null
        }
        else -> quelle.werkzeug.startBauteil
    }?.takeIf { zustand.spielabschnitt == Spielabschnitt.REGULAER }
    val fehlende = bauteil?.let { fehlendeBauRohstoffe(zustand, it) }.orEmpty()
    val finanziert = bauteil?.let {
        aktionsPruefung {
            val ereignis = entwurf.getOrThrow()
            val folge = SpielRegelwerk.wendeAn(zustand.mitZusaetzlichenRohstoffen(fehlende), ereignis).getOrThrow()
            if (ereignis is SpielEreignis.EckGebaeudeAufgewertet && ausbau == null) ausbau = folge
            ereignis
        }
    }
    ensureActive()
    val hinweis = if (lager.isSuccess) when (val ereignis = lager.getOrThrow()) {
        is SpielEreignis.FrachtschiffGebaut -> "Ein Frachter wird für zwei Stahl am gewählten Hafen gebaut."
        is SpielEreignis.EckGebaeudeGebaut -> ereignis.seeanschluss?.let {
            "Hafen über See · ${it.frachter} zum Gegenhafen (${it.gegenhafen.x}, ${it.gegenhafen.y})"
        } ?: "Das Gebäude wird am gewählten Ort errichtet."
        is SpielEreignis.SeewegEingerichtet -> "Seeweg mit ${ereignis.id}"
        is SpielEreignis.KriegsEinheitGebaut -> "Die Truppe wird ohne zusätzliche Herstellungskosten gebaut."
        is SpielEreignis.KriegsEinheitBewegt -> treibstoffHinweis(zustand, ereignis.id, ereignis.weg.size)
        is SpielEreignis.KriegsEinheitenBewegt -> treibstoffHinweis(zustand, ereignis.ids.first(),
            ereignis.ids.size * ereignis.weg.size)
        is SpielEreignis.KriegsEinheitEntfernt -> "Die Truppe wird von der Karte entfernt."
        else -> if (zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL) {
            "Das Startbauwerk wird ohne zusätzliche Kosten platziert."
        } else {
            "Die Aktion ist regelkonform. Hinterlegte Baukosten und Bestand werden gemeinsam mit der Kartenbelegung geändert."
        }
    } else ""
    ensureActive()
    GepruefteKartenAktion(quelle, lager, bauteil, fehlende, finanziert, hinweis, ausbau)
}

private fun treibstoffHinweis(zustand: SpielZustand, id: String, menge: Int): String {
    val typ = zustand.karte?.belegung?.kriegseinheiten.orEmpty().first { it.id == id }.typ
    return "Treibstoff: $menge × " + typ.bewegungsRohstoff.name.lowercase().replace('_', ' ')
}

@Composable
internal fun rememberKartenAktionsPruefung(quelle: KartenAktionsQuelle): GepruefteKartenAktion? {
    val ergebnis = remember { mutableStateOf<GepruefteKartenAktion?>(null, referentialEqualityPolicy()) }
    LaunchedEffect(quelle) { ergebnis.value = bereiteKartenAktionVor(quelle) }
    return ergebnis.value?.takeIf { it.quelle == quelle }
}
