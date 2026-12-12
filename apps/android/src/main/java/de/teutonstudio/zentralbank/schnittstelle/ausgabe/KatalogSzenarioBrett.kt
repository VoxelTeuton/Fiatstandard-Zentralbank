package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.spielbrett.*

private val brett = KartenHexagon(radius = 3)
private val reich = Color(0xFF117C90)
private val feind = Color(0xFFAF302D)
private val frei = Color(0xFF36EADC)
private val ebene = DreieckTyp("Ebene", Color(0xFF8DBB61), modellAsset = SpielbrettModellAsset.SPIEL_GELAENDE_EBENE)
private val land = brett.felder().map { DreieckAuflage(it.zu3DPosition(), ebene) }
private val kueste = brett.felder().filter { feld ->
    feld.ecken().all { it.x <= -2 } || feld.ecken().all { it.x >= 2 }
}.map { DreieckAuflage(it.zu3DPosition(), ebene) }
private val oelKueste = brett.felder().filter { feld -> feld.ecken().all { it.x <= -2 } }
    .map { DreieckAuflage(it.zu3DPosition(), ebene) }

@Composable
internal fun KatalogSzenarioBrett(
    szenario: KatalogSzenario,
    beispiel: KatalogTrennungsbeispiel,
    schritt: KatalogSzenarioSchritt,
    index: Int,
) {
    val modell = remember(szenario, beispiel, schritt, index) { katalogBrettModell(szenario, beispiel, schritt, index) }
    val beschreibung = "3D-Szene. ${schritt.titel}. ${schritt.erklaerung}"
    Spielbrett3D(
        modell,
        modifier = Modifier.fillMaxWidth().aspectRatio(1.48f).clip(RoundedCornerShape(8.dp))
            .testTag("katalog-3d-szene").clearAndSetSemantics { contentDescription = beschreibung },
        betrachtungsStatus = rememberBetrachtungsTransformationsStatus(
            BetrachtungsTransformation(zoom = 1.06f, neigungGrad = 53f),
        ),
        eingabeAktiv = false,
        eingebetteteVorschau = true,
    )
}

internal fun katalogBrettModell(
    szenario: KatalogSzenario,
    beispiel: KatalogTrennungsbeispiel,
    schritt: KatalogSzenarioSchritt,
    index: Int,
): Spielbrett3DModell = when {
    szenario == KatalogSzenario.BELAGERUNG -> schienenBrett(schritt, amBahnhof = true)
    beispiel == KatalogTrennungsbeispiel.SCHIENENBLOCKADE -> schienenBrett(schritt, amBahnhof = false)
    beispiel == KatalogTrennungsbeispiel.BOHRINSELGRUPPE -> bohrinselBrett(index)
    else -> hafenBrett(
        blockiert = schritt.blockiert.isNotEmpty(),
        verbunden = schritt.status != KatalogStandortStatus.OHNE_FRACHTER,
        zumHauptbahnhof = beispiel == KatalogTrennungsbeispiel.HAFENBLOCKADE || index != 2,
    )
}

private val bahnhof = KartenEcke(-4, 0)
private val hauptbahnhof = KartenEcke(4, 0)
private val schienen = mapOf(
    KatalogStrecke.DIREKT to strecke(bahnhof, KartenEcke(-2, 0), KartenEcke(0, 0), KartenEcke(2, 0), hauptbahnhof),
    KatalogStrecke.UMWEG to strecke(bahnhof, KartenEcke(-3, -2), KartenEcke(-1, -2), KartenEcke(1, -2),
        KartenEcke(3, -2), hauptbahnhof),
)

private fun schienenBrett(schritt: KatalogSzenarioSchritt, amBahnhof: Boolean): Spielbrett3DModell {
    val zustand = when (schritt.status) {
        KatalogStandortStatus.BELAGERT -> ObjektDarstellungsZustand.BELAGERT
        KatalogStandortStatus.RUINE -> ObjektDarstellungsZustand.ZERSTOERT
        else -> ObjektDarstellungsZustand.INTAKT
    }
    val sperren = schritt.blockiert.map { schienen.getValue(it).let { weg -> if (amBahnhof) weg.first() else weg[2] } }
    val produzenten = buildList {
        add(anlage(KartenFeld(0, -2, DreieckHaelfte.UNTEN), "Kohlemine", SpielbrettModellAsset.KOHLEMINE))
        if (!amBahnhof) {
            add(anlage(KartenFeld(0, -3, DreieckHaelfte.OBEN), "Kohlemine", SpielbrettModellAsset.KOHLEMINE))
            add(anlage(KartenFeld(-1, -2, DreieckHaelfte.UNTEN), "Viehhof", SpielbrettModellAsset.VIEHHOF))
        }
    }
    return Spielbrett3DModell(
        hexagon = brett, auflagen = land, zeigeWasserFlaeche = false,
        eckObjekte = listOf(
            standort(bahnhof, if (schritt.status == KatalogStandortStatus.RUINE) "Neutrale Ruine" else "Bahnhof",
                SpielObjektForm.BAHNHOF, zustand),
            standort(hauptbahnhof, "Hauptbahnhof", SpielObjektForm.HAUPTBAHNHOF),
        ),
        feldObjekte = produzenten,
        kantenObjekte = schienen.values.flatten().map { schiene(it, if (it in sperren) feind else frei) } +
            sperren.map { KantenObjektAuflage(it, objekt("Feindlicher Panzer", SpielObjektForm.PANZER, feind)) },
    )
}

private val linkerHafen = KartenEcke(-2, 0)
private val rechterHafen = KartenEcke(2, 0)
private val linkesReich = KartenEcke(-4, 0)
private val wasserweg = strecke(linkerHafen, KartenEcke(0, 0), rechterHafen)
private val hafenzufahrt = KartenKante.zwischen(rechterHafen, KartenEcke(1, 2))

private fun hafenBrett(blockiert: Boolean, verbunden: Boolean, zumHauptbahnhof: Boolean): Spielbrett3DModell {
    val frachtStart = if (zumHauptbahnhof) rechterHafen else linkerHafen
    val route = if (zumHauptbahnhof) wasserweg.asReversed() else wasserweg
    return Spielbrett3DModell(
        hexagon = brett, auflagen = kueste,
        eckObjekte = listOf(
            standort(linkesReich, "Hauptbahnhof", SpielObjektForm.HAUPTBAHNHOF),
            standort(linkerHafen, "Linker Hafen", SpielObjektForm.HAFEN),
            standort(rechterHafen, "Rechter Hafen", SpielObjektForm.HAFEN),
        ),
        feldObjekte = listOf(anlage(KartenFeld(0, 1, DreieckHaelfte.OBEN), "Örtliches Lager", SpielbrettModellAsset.LAGER)),
        kantenObjekte = buildList {
            add(schiene(KartenKante.zwischen(linkesReich, linkerHafen), frei))
            if (verbunden) {
                addAll(seeRoute("hafen", route, frachtStart, blockiert))
                if (blockiert) add(KantenObjektAuflage(hafenzufahrt,
                    objekt("Feindliches Kriegsschiff", SpielObjektForm.KRIEGSSCHIFF, feind)))
            }
        },
    )
}

private val inselA = KartenFeld(0, 0, DreieckHaelfte.UNTEN)
private val inselB = KartenFeld(0, 0, DreieckHaelfte.OBEN)
private val inselC = KartenFeld(-1, 1, DreieckHaelfte.OBEN)

private fun bohrinselBrett(index: Int): Spielbrett3DModell {
    val hafen = linkerHafen
    val haupt = linkesReich
    val abholungA = strecke(KartenEcke(2, 0), KartenEcke(1, 2), KartenEcke(-1, 2), hafen)
    val abholungB = strecke(KartenEcke(3, -2), KartenEcke(1, -2), KartenEcke(-1, -2), hafen)
    return Spielbrett3DModell(
        hexagon = brett, auflagen = oelKueste,
        eckObjekte = listOf(
            standort(haupt, "Hauptbahnhof", SpielObjektForm.HAUPTBAHNHOF),
            standort(hafen, "Großhafen", SpielObjektForm.GROSSHAFEN),
        ),
        feldObjekte = (if (index < 2) listOf(inselA, inselB) else listOf(inselA, inselB, inselC))
            .map { anlage(it, "Bohrinsel", SpielbrettModellAsset.BOHRINSEL) },
        kantenObjekte = buildList {
            add(schiene(KartenKante.zwischen(haupt, hafen), frei))
            if (index >= 1) addAll(seeRoute("gruppe-1", abholungA, KartenEcke(2, 0)))
            if (index >= 2) addAll(seeRoute("gruppe-2", abholungB, KartenEcke(3, -2)))
        },
    )
}

private fun seeRoute(
    id: String,
    route: List<KartenKante>,
    start: KartenEcke,
    blockiert: Boolean = false,
): List<KantenObjektAuflage> = route.map {
    KantenObjektAuflage(it, SpielObjektTyp("Seeweg $id", if (blockiert) feind else frei,
        SpielObjektForm.MARKIERUNG, modellAsset = null))
} + KantenObjektAuflage(
    route.first(), objekt("Frachter $id", SpielObjektForm.FRACHTSCHIFF, reich),
    objektId = id, bewegungsRoute = if (blockiert) emptyList() else route, routenStart = start,
)

private fun strecke(vararg ecken: KartenEcke): List<KartenKante> =
    ecken.asList().zipWithNext(KartenKante::zwischen)

private fun schiene(kante: KartenKante, farbe: Color) =
    KantenObjektAuflage(kante, objekt("Schiene", SpielObjektForm.SCHIENE, farbe))

private fun standort(
    ecke: KartenEcke,
    name: String,
    form: SpielObjektForm,
    zustand: ObjektDarstellungsZustand = ObjektDarstellungsZustand.INTAKT,
): EckObjektAuflage {
    val typ = when (zustand) {
        ObjektDarstellungsZustand.ZERSTOERT ->
            SpielObjektTyp(name, Color(0xFF70685D), form, zustand, modellAsset = null)
        ObjektDarstellungsZustand.BELAGERT -> objekt(name, form, Color(0xFFC76928))
            .copy(zustand = zustand, istVerwaltungsstandort = true)
        else -> objekt(name, form, reich).copy(zustand = zustand, istVerwaltungsstandort = true)
    }
    return EckObjektAuflage(ecke, typ)
}

private fun anlage(feld: KartenFeld, name: String, asset: SpielbrettModellAsset) =
    FeldObjektAuflage(feld.zu3DPosition(), objekt(name, SpielObjektForm.ABBAUEINHEIT, reich).copy(modellAsset = asset))

private fun objekt(name: String, form: SpielObjektForm, farbe: Color) =
    SpielObjektTyp(name, farbe, form, spieler = setOf(if (farbe == feind) "Gegner" else "Reich"))
