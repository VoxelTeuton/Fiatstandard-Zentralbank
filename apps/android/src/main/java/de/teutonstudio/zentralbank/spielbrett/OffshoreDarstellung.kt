package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.graphics.Color
import de.teutonstudio.zentralbank.fachlogik.beobachtung.HandelswegZustand
import de.teutonstudio.zentralbank.fachlogik.beobachtung.WirtschaftsBeobachtung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.WirtschaftsHandelsweg
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.Bohrinsel
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.ecken

data class Frachtpfad(
    val id: String?,
    val start: KartenEcke,
    val ziel: KartenEcke,
    val kanten: List<KartenKante>,
    val farbe: Color,
    val besitzer: SpielerId?,
    val blockiert: Boolean,
    val insel: DreieckPosition? = null,
) {
    fun amHafen(hafen: KartenEcke?): Boolean = start == hafen || insel == null && ziel == hafen
}

internal fun KantenObjektAuflage.frachtpfad(): Frachtpfad? {
    if (typ.form != SpielObjektForm.FRACHTSCHIFF || bewegungsRoute.isEmpty()) return null
    val start = routenStart ?: return null
    return Frachtpfad(objektId, start, bewegungsRoute.routenEnde(start), bewegungsRoute, typ.farbe,
        typ.spieler.singleOrNull()?.let(::SpielerId), typ.zustand == ObjektDarstellungsZustand.VERLASSEN,
        seewegMarkierung?.insel)
}

private val Oelfarbe = Color(0xFFFFC45B)

private fun WirtschaftsHandelsweg.oelpfad(): Frachtpfad? {
    val insel = (von as? KartenOrt.Feld)?.position ?: return null
    val hafen = (nach as? KartenOrt.Ecke)?.position ?: return null
    // Berührt der Hafen das Inselfeld, reicht das kurze Stück bis zur Plattform.
    if (kanten.isEmpty() && hafen !in insel.ecken()) return null
    val weg = kanten.asReversed()
    return Frachtpfad(id, hafen, weg.routenEnde(hafen), weg, Oelfarbe, null,
        zustand == HandelswegZustand.BLOCKIERT || zustand == HandelswegZustand.UNTERBROCHEN, insel.zu3DPosition())
}

internal fun Spielbrett3DModell.mitOffshore(
    wirtschaft: WirtschaftsBeobachtung?, bohrinseln: List<Bohrinsel> = wirtschaft?.bohrinseln.orEmpty(),
): Spielbrett3DModell {
    if (bohrinseln.isEmpty()) return this
    val unterwegs = wirtschaft?.handelswege.orEmpty().filter {
        it.von is KartenOrt.Ecke && it.zustand == HandelswegZustand.OELABHOLUNG
    }.mapTo(hashSetOf()) { it.id }
    val oelpfade = wirtschaft?.handelswege.orEmpty().mapNotNull { it.oelpfad() }
    val ruhend = kantenObjekte.filter { it.objektId in unterwegs }.mapNotNull { it.frachtpfad()?.copy(blockiert = true) }
    val fahrt = wirtschaft?.handelswege.orEmpty().filter {
        it.von is KartenOrt.Feld && it.zustand == HandelswegZustand.OELABHOLUNG && it.kanten.isNotEmpty()
    }.map { route ->
        val start = route.seewegStart()
        val insel = (route.von as KartenOrt.Feld).position
        val besitzer = bohrinseln.firstOrNull { it.feld == insel }?.besitzer
        KantenObjektAuflage(
            position = route.kanten.first(),
            typ = SpielObjektTyp("Ölfrachter", Color(0xFFE1A448), SpielObjektForm.FRACHTSCHIFF,
                spieler = setOfNotNull(besitzer?.wert),
                infos = listOf(SpielObjektInfoEintrag("Fahrt", "Bohrinsel → Hafen"))),
            objektId = route.id,
            bewegungsRoute = route.kanten,
            routenStart = start,
        )
    }
    val inseln = bohrinseln.map { insel ->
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
        weitereFrachtpfade = weitereFrachtpfade + ruhend + oelpfade,
        kantenObjekte = kantenObjekte.filterNot { it.objektId in unterwegs } + fahrt,
    )
}

/** Auch bei nur einer Kante beginnt die Ölabholung auf der Inselseite. */
internal fun WirtschaftsHandelsweg.seewegStart(): KartenEcke {
    (von as? KartenOrt.Ecke)?.let { return it.position }
    val erste = kanten.first()
    val zweite = kanten.getOrNull(1)
    val ziel = (nach as? KartenOrt.Ecke)?.position
    val zumHafen = if (zweite == null) erste.anfang == ziel
        else erste.anfang == zweite.anfang || erste.anfang == zweite.ende
    return if (zumHafen) erste.ende else erste.anfang
}
