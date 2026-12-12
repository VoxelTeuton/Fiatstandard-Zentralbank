package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.graphics.Color
import de.teutonstudio.zentralbank.fachlogik.beobachtung.HandelswegZustand
import de.teutonstudio.zentralbank.fachlogik.beobachtung.WirtschaftsBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt

internal fun Spielbrett3DModell.mitOffshore(wirtschaft: WirtschaftsBeobachtung?): Spielbrett3DModell {
    if (wirtschaft == null || wirtschaft.bohrinseln.isEmpty()) return this
    val unterwegs = wirtschaft.handelswege.filter {
        it.von is KartenOrt.Ecke && it.zustand == HandelswegZustand.OELABHOLUNG
    }.mapTo(hashSetOf()) { it.id }
    val fahrt = wirtschaft.handelswege.filter {
        it.von is KartenOrt.Feld && it.zustand == HandelswegZustand.OELABHOLUNG && it.kanten.isNotEmpty()
    }.map { route ->
        val start = if (route.kanten.size > 1 && route.kanten[1].hatEcke(route.kanten.first().anfang)) {
            route.kanten.first().ende
        } else route.kanten.first().anfang
        KantenObjektAuflage(
            position = route.kanten.first(),
            typ = SpielObjektTyp("Ölfrachter", Color(0xFFE1A448), SpielObjektForm.FRACHTSCHIFF,
                infos = listOf(SpielObjektInfoEintrag("Fahrt", "Bohrinsel → Hafen"))),
            objektId = route.id,
            bewegungsRoute = route.kanten,
            routenStart = start,
        )
    }
    val inseln = wirtschaft.bohrinseln.map { insel ->
        FeldObjektAuflage(insel.feld.zu3DPosition(), SpielObjektTyp(
            name = "Bohrinsel",
            farbe = Color(0xFFAC6F37),
            form = SpielObjektForm.ABBAUEINHEIT,
            modellAsset = SpielbrettModellAsset.BOHRINSEL,
            infos = listOf(
                SpielObjektInfoEintrag("Spieler", insel.besitzer.wert),
                SpielObjektInfoEintrag("Kosten", "", BauteilTyp.BOHRTURM.kosten),
            ),
            spieler = setOf(insel.besitzer.wert),
        ))
    }
    return copy(
        feldObjekte = feldObjekte + inseln,
        kantenObjekte = kantenObjekte.filterNot { it.objektId in unterwegs } + fahrt,
    )
}

private fun de.teutonstudio.zentralbank.fachlogik.modell.KartenKante.hatEcke(
    ecke: de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke,
): Boolean = anfang == ecke || ende == ecke
