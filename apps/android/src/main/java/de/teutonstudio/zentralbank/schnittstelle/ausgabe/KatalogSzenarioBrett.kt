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
    val kamera = rememberBetrachtungsTransformationsStatus(BetrachtungsTransformation(zoom = 1.06f, neigungGrad = 53f))
    Spielbrett3D(
        modell,
        modifier = Modifier.fillMaxWidth().aspectRatio(1.48f).clip(RoundedCornerShape(8.dp))
            .testTag("katalog-3d-szene").drehbareKatalogSzene(kamera, beschreibung),
        betrachtungsStatus = kamera,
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
            add(anlage(KartenFeld(-1, -3, DreieckHaelfte.OBEN), "Fischer", SpielbrettModellAsset.ANGLER))
            add(anlage(KartenFeld(-1, -2, DreieckHaelfte.OBEN), "Metzger", SpielbrettModellAsset.METZGER))
        }
    }
    return Spielbrett3DModell(
        hexagon = brett, zeigeWasserFlaeche = !amBahnhof,
        auflagen = if (amBahnhof) land else land - DreieckAuflage(KartenFeld(0, -3, DreieckHaelfte.UNTEN).zu3DPosition(), ebene),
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
                add(seeRoute("hafen", route, frachtStart, blockiert))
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
            if (index >= 1) add(seeRoute("gruppe-1", abholungA, KartenEcke(2, 0)))
            if (index >= 2) add(seeRoute("gruppe-2", abholungB, KartenEcke(3, -2)))
        },
    )
}

private fun seeRoute(
    id: String,
    route: List<KartenKante>,
    start: KartenEcke,
    blockiert: Boolean = false,
): KantenObjektAuflage = KantenObjektAuflage(
    route.first(), objekt("Frachter $id", SpielObjektForm.FRACHTSCHIFF, reich).copy(
        zustand = if (blockiert) ObjektDarstellungsZustand.VERLASSEN else ObjektDarstellungsZustand.INTAKT,
    ),
    objektId = id, bewegungsRoute = route, routenStart = start,
    seewegMarkierung = SeewegMarkierung(if (blockiert) feind else frei),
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

internal val kuestenGleis = Color(0xFFFFB528)
internal val landGleis = Color(0xFF0D7F68)
internal val unzulaessig = Color(0xFFFF1018)
internal val hafenRoute = Color(0xFF06D49C)
internal val inselRoute = Color(0xFFFFBB36)

/** Ein durchgehender Gleiszug vom Bahnhof über die Bucht zur Küste. */
internal fun katalogSchienen(): Spielbrett3DModell {
    val hex = KartenHexagon(radius = 4)
    val boden = hex.felder().filter { feld ->
        val ecken = feld.ecken()
        val bucht = ecken.all { it.x in -1..1 } && ecken.all { it.y <= 0 } ||
            ecken.all { it.y <= -4 } && ecken.any { it.x in -1..1 }
        ecken.all { it.y <= 2 } && !bucht
    }
    val karte = Spielkarte(id = "gleis", name = "Schienen", hexagon = hex,
        gelaendefelder = boden.map { GelaendeFeld(it, GelaendeTyp.EBENE) })
    val start = KartenEcke(-6, 0)
    val pfad = strecke(start, KartenEcke(-4, 0), KartenEcke(-3, -2), KartenEcke(-1, -2),
        KartenEcke(1, -2), KartenEcke(3, -2), KartenEcke(4, 0), KartenEcke(3, 2),
        KartenEcke(1, 2), KartenEcke(-1, 2), KartenEcke(-3, 2), KartenEcke(-4, 4))
    val gebaut = mutableListOf<KartenKante>()
    val gleise = pfad.map { kante ->
        val erlaubt = karte.istSchienenkante(kante) && karte.kuestenfolgeErlaubt(kante, gebaut)
        if (erlaubt) gebaut.add(kante)
        val farbe = when {
            !erlaubt -> unzulaessig
            karte.istKuestenkante(kante) -> kuestenGleis
            else -> landGleis
        }
        schiene(kante, farbe).copy(einfarbigesGleis = !erlaubt)
    }
    return Spielbrett3DModell(hex, boden.map { DreieckAuflage(it.zu3DPosition(), ebene) },
        eckObjekte = listOf(standort(start, "Bahnhof", SpielObjektForm.BAHNHOF)), kantenObjekte = gleise)
}

/** Beide Frachter benutzen unterschiedliche Zufahrten desselben Großhafens. */
internal fun katalogHandelsschiffe(): Spielbrett3DModell {
    val gross = linkerHafen
    val klein = KartenEcke(3, -2)
    val insel = KartenFeld(1, 0, DreieckHaelfte.UNTEN)
    val boden = brett.felder().filter { feld ->
        feld.ecken().all { it.x <= gross.x } || feld.ecken().all { it.x >= klein.x }
    }
    val karte = Spielkarte(id = "fracht", name = "Handelsschiffe", hexagon = brett,
        gelaendefelder = boden.map { GelaendeFeld(it, GelaendeTyp.EBENE) })
    val zumHafen = requireNotNull(karte.kuerzesterWasserweg(gross, klein))
    val zurInsel = insel.ecken().sorted().mapNotNull { karte.kuerzesterWasserweg(gross, it) }.minBy { it.size }
    return Spielbrett3DModell(brett, boden.map { DreieckAuflage(it.zu3DPosition(), ebene) },
        eckObjekte = listOf(standort(gross, "Großhafen", SpielObjektForm.GROSSHAFEN),
            standort(klein, "Hafen", SpielObjektForm.HAFEN)),
        feldObjekte = listOf(anlage(insel, "Bohrinsel", SpielbrettModellAsset.BOHRINSEL)),
        kantenObjekte = listOf(
            KantenObjektAuflage(zumHafen.first(), objekt("Hafenroute", SpielObjektForm.FRACHTSCHIFF, reich),
                objektId = "Hafen", bewegungsRoute = zumHafen, routenStart = gross,
                seewegMarkierung = SeewegMarkierung(hafenRoute)),
            KantenObjektAuflage(zurInsel.first(), objekt("Ölabholung", SpielObjektForm.FRACHTSCHIFF, reich),
                objektId = "Bohrinsel", bewegungsRoute = zurInsel, routenStart = gross,
                seewegMarkierung = SeewegMarkierung(inselRoute, insel.zu3DPosition())),
        ))
}
