package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.runtime.Immutable

/** Stabile Eingabe der nativen Objektkomposition; Infotexte bleiben im Originalmodell. */
@Immutable
internal data class SpielbrettObjektDarstellung(
    val ecken: List<EckObjektAuflage>,
    val kanten: List<KantenObjektAuflage>,
    val felder: List<FeldObjektAuflage>,
)

internal fun Spielbrett3DModell.objektDarstellung(): SpielbrettObjektDarstellung {
    fun SpielObjektTyp.ohneInfos() = if (infos.isEmpty()) this else copy(infos = emptyList())
    return SpielbrettObjektDarstellung(
        ecken = eckObjekte.map { it.copy(typ = it.typ.ohneInfos()) },
        kanten = kantenObjekte.map { it.copy(typ = it.typ.ohneInfos()) },
        felder = feldObjekte.map { it.copy(typ = it.typ.ohneInfos()) },
    )
}
