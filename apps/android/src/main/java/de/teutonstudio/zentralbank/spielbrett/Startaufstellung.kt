package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk

internal data class Startplatzierung(val ort: KartenOrt, val ereignis: SpielEreignis)

internal data class Startaufstellung(
    val zustand: SpielZustand,
    val platzierungen: List<Startplatzierung> = emptyList(),
) {
    fun platziere(werkzeug: SpielKartenWerkzeug, ort: KartenOrt): Result<Startaufstellung> = runCatching {
        val ereignis = werkzeug.erstelleEreignis(zustand, ort, null, null, null, emptyList())
        val danach = SpielRegelwerk.wendeAn(zustand, ereignis).getOrThrow()
        Startaufstellung(danach, platzierungen + Startplatzierung(ort, ereignis))
    }

    fun ohne(basis: SpielZustand, ort: KartenOrt): Startaufstellung =
        platzierungen.fold(Startaufstellung(basis)) { entwurf, platzierung ->
            if (platzierung.ort == ort) entwurf
            else SpielRegelwerk.wendeAn(entwurf.zustand, platzierung.ereignis).fold(
                onSuccess = { Startaufstellung(it, entwurf.platzierungen + platzierung) },
                onFailure = { entwurf },
            )
        }
}

internal fun SpielEreignis.alsStartbauAktion(): SpielAktion = when (this) {
    is SpielEreignis.HauptbahnhofPlatziert -> SpielAktion.HauptbahnhofPlatzieren(spieler, ecke)
    is SpielEreignis.EckGebaeudeGebaut -> SpielAktion.EckGebaeudeBauen(spieler, ecke, typ)
    is SpielEreignis.SchieneGebaut -> SpielAktion.SchieneBauen(spieler, kante)
    is SpielEreignis.NeutraleAnlageErrichtet -> SpielAktion.AnlageErrichten(errichter, feld, anlage)
    else -> error("Keine Startplatzierung.")
}
