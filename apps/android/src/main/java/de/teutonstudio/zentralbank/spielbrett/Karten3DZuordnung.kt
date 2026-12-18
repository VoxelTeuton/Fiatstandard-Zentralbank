package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.schnittstelle.anzeigeText

import androidx.compose.ui.graphics.Color
import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.KartenBeobachtung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.AnlagenZustand
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.rezeptFuer
import de.teutonstudio.zentralbank.fachlogik.modell.BauwerkZustand
import de.teutonstudio.zentralbank.fachlogik.modell.DreieckHaelfte
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.FeldAnlage
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.GelaendeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld
import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.fachlogik.modell.KartenVorlage
import de.teutonstudio.zentralbank.fachlogik.modell.Konflikt
import de.teutonstudio.zentralbank.fachlogik.modell.KontoId
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerFarbe
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.Spielkarte
import de.teutonstudio.zentralbank.fachlogik.modell.KriegsEinheitTyp
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.VorkommensArt
import de.teutonstudio.zentralbank.fachlogik.modell.angrenzendeFelder
import de.teutonstudio.zentralbank.fachlogik.modell.ecken
import de.teutonstudio.zentralbank.fachlogik.modell.kanten
import de.teutonstudio.zentralbank.fachlogik.modell.kuerzesterWasserweg

internal val GelaendeDarstellung = mapOf(
    GelaendeTyp.EBENE to DreieckTyp("Ebene", Color(0xFF8DBB61), rauheit = 0.92f),
    GelaendeTyp.WALD to DreieckTyp("Wald", Color(0xFF2E7D32), rauheit = 0.98f),
    GelaendeTyp.GEBIRGE to DreieckTyp(
        "Gebirge",
        Color(0xFF757575),
        metallisch = 0.12f,
        rauheit = 0.78f,
        relief = DreieckRelief.GEBIRGE,
    ),
    GelaendeTyp.WUESTE to DreieckTyp("Wüste", Color(0xFFD8B56A), rauheit = 0.96f),
    GelaendeTyp.SUMPF to DreieckTyp("Sumpf", Color(0xFF607D3B), rauheit = 0.72f),
).mapValues { (typ, darstellung) -> darstellung.copy(modellAsset = SpielbrettModellAsset.fuerGelaende(typ)) }

internal val VorkommensDarstellung = mapOf(
    VorkommensArt.WASSEROEL to Color(0xFF376B87),
    VorkommensArt.ROHOEL to Color(0xFF151515),
    VorkommensArt.EISENERZ to Color(0xFF78C7FA),
    VorkommensArt.KOHLE to Color(0xFF4C4C4C),
    VorkommensArt.LEHM to Color(0xFFEC7628),
)

private val SpielerPalette = listOf(
    Color(0xFFA85D00),
    Color(0xFF827000),
    Color(0xFF367A3D),
    Color(0xFF007B83),
    Color(0xFF3F6FAF),
    Color(0xFF7659AD),
    Color(0xFFA94F85),
)

private val NeutralFarbe = Color(0xFF37474F)
private val ZerstoertFarbe = Color(0xFF616161)
private val AuswahlFarbe = Color(0xFFFFD600)

/** Auf ein Grundmodell ohne Auswahl anwenden; alle übrigen Objekte bleiben erhalten. */
internal fun Spielbrett3DModell.mitKartenAuswahl(ort: KartenOrt?): Spielbrett3DModell = when (ort) {
    null -> this
    is KartenOrt.Ecke -> copy(eckObjekte = eckObjekte + EckObjektAuflage(ort.position,
        SpielObjektTyp("Ausgewählte Ecke", AuswahlFarbe, SpielObjektForm.MARKIERUNG, ObjektDarstellungsZustand.AUSGEWAEHLT)))
    is KartenOrt.Kante -> copy(kantenObjekte = kantenObjekte + KantenObjektAuflage(ort.position,
        SpielObjektTyp("Ausgewählte Kante", AuswahlFarbe, SpielObjektForm.MARKIERUNG, ObjektDarstellungsZustand.AUSGEWAEHLT)))
    is KartenOrt.Feld -> copy(feldObjekte = feldObjekte + FeldObjektAuflage(ort.position.zu3DPosition(),
        SpielObjektTyp("Ausgewähltes Feld", AuswahlFarbe, SpielObjektForm.MARKIERUNG, ObjektDarstellungsZustand.AUSGEWAEHLT)))
}
private val TeichFarbe = Color(0xFF1565A8)
private val RoutenFarbe = Color(0xFF00E5FF)

private fun List<KantenObjektAuflage>.mitSeewegMarkierung(route: Set<KartenKante>): List<KantenObjektAuflage> {
    if (route.isEmpty()) return this
    // Auch bei mehreren Frachtern auf derselben Strecke nur ein Band zeichnen.
    val index = indexOfFirst { it.typ.form == SpielObjektForm.FRACHTSCHIFF &&
        it.bewegungsRoute.size == route.size && it.bewegungsRoute.all(route::contains) }
    if (index >= 0) return toMutableList().apply {
        this[index] = this[index].copy(seewegMarkierung = SeewegMarkierung(RoutenFarbe))
    }
    // Eine Verbindung ohne sichtbaren Frachter bleibt als Kantenauswahl erhalten.
    return this + route.map { kante ->
        KantenObjektAuflage(kante, SpielObjektTyp("Frachtschiffroute", RoutenFarbe,
            SpielObjektForm.MARKIERUNG, ObjektDarstellungsZustand.AUSGEWAEHLT))
    }
}

internal fun SpielZustand.bankZinsenJeAnleihe(): Map<SpielerId, List<Geld>> = bankAnleihen.asSequence()
    .mapNotNull(anleihen::get)
    .sortedBy { it.id.wert }
    .groupBy({ it.emittent }) { anleihe ->
        AnleihenAuswertung.zinszahlungInRunde(rundenzähler, anleihe.emissionsRunde, anleihe.faelligkeitsRunde,
            AnleihenAuswertung.zinszahlung(anleihe))
    }

internal fun SpielBeobachtung.bankZinsenJeAnleihe(): Map<SpielerId, List<Geld>> = buildMap {
    spieler.forEach { emittent ->
        val zinsen = emittent.offeneEigeneAnleihen.asSequence()
            .filter { it.glaeubiger == KontoId.Bank }
            .sortedBy { it.id.wert }
            .map { anleihe ->
                AnleihenAuswertung.zinszahlungInRunde(runde, anleihe.emissionsRunde, anleihe.faelligkeitsRunde,
                    anleihe.zinsbetrag ?: AnleihenAuswertung.zinszahlung(anleihe.nennwert, anleihe.zinsBasispunkte))
            }.toList()
        if (zinsen.isNotEmpty()) put(emittent.id, zinsen)
    }
}

internal fun SpielZustand.bankBestaendeNachStandort(): Map<KartenFeld, GeschaeftsbankBestand> = buildMap {
    anleiheBankstandorte.forEach { (id, standort) ->
        val anleihe = anleihen.getValue(id)
        bucheAnleihe(standort, rundenzähler, anleihe.emissionsRunde, anleihe.faelligkeitsRunde,
            AnleihenAuswertung.zinszahlung(anleihe))
    }
}

internal fun SpielBeobachtung.bankBestaendeNachStandort(): Map<KartenFeld, GeschaeftsbankBestand> = buildMap {
    spieler.forEach { emittent ->
        emittent.offeneEigeneAnleihen.forEach anleihen@{ anleihe ->
            val standort = anleihe.bankstandort ?: return@anleihen
            if (anleihe.glaeubiger == KontoId.Bank) {
                bucheAnleihe(standort, runde, anleihe.emissionsRunde, anleihe.faelligkeitsRunde,
                    anleihe.zinsbetrag ?: AnleihenAuswertung.zinszahlung(anleihe.nennwert, anleihe.zinsBasispunkte))
            }
        }
    }
}

private fun MutableMap<KartenFeld, GeschaeftsbankBestand>.bucheAnleihe(
    standort: KartenFeld, runde: Int, emission: Int, faelligkeit: Int, zins: Geld,
) {
    val bisher = get(standort) ?: GeschaeftsbankBestand.LEER
    put(standort, GeschaeftsbankBestand(
        anleihen = bisher.anleihen + 1,
        rundenzinsen = bisher.rundenzinsen + AnleihenAuswertung.zinszahlungInRunde(runde, emission, faelligkeit, zins),
        modellstufe = maxOf(bisher.modellstufe, AnleihenAuswertung.bankModellstufe(runde, emission, faelligkeit)),
    ))
}

/** Verteilt die Bestände aus dem gemeinsamen Bankkonto für die Kartendarstellung. */
private fun geschaeftsbankBestaende(
    zinsenJeEmittent: Map<SpielerId, List<Geld>>,
    banken: Map<KartenFeld, Collection<SpielerId>>,
): Map<KartenFeld, GeschaeftsbankBestand> {
    val filialen = banken.entries.sortedWith(compareBy({ it.key.zeile }, { it.key.spalte }, { it.key.haelfte }))
    return buildMap {
        zinsenJeEmittent.forEach { (spieler, zinsen) ->
            val standorte = filialen.filter { spieler in it.value }
            if (standorte.isEmpty()) return@forEach
            zinsen.forEachIndexed { index, betrag ->
                val feld = standorte[index % standorte.size].key
                val bestand = get(feld) ?: GeschaeftsbankBestand.LEER
                put(feld, GeschaeftsbankBestand(bestand.anleihen + 1, bestand.rundenzinsen + betrag))
            }
        }
    }
}

private fun SpielObjektTyp.mitBankBestand(bestand: GeschaeftsbankBestand, festZugeordnet: Boolean): SpielObjektTyp {
    if (form != SpielObjektForm.GESCHAEFTSBANK) return this
    val modellstufe = if (festZugeordnet) bestand.modellstufe else bestand.anleihen.coerceIn(0, 3)
    val stufe = if (festZugeordnet) modellstufe else modellstufe + 1
    val asset = when (modellstufe) {
        1 -> SpielbrettModellAsset.GESCHAEFTSBANK_EINE_ANLEIHE
        2 -> SpielbrettModellAsset.GESCHAEFTSBANK_ZWEI_ANLEIHEN
        3 -> SpielbrettModellAsset.GESCHAEFTSBANK_VIELE_ANLEIHEN
        else -> SpielbrettModellAsset.GESCHAEFTSBANK
    }
    return copy(
        modellAsset = asset,
        bankStufe = stufe,
        bankBestand = bestand,
        infos = infos + listOf(
            SpielObjektInfoEintrag("Stufe", stufe.toString()),
            SpielObjektInfoEintrag("Gehaltene Anleihen", bestand.anleihen.toString()),
        ),
    )
}

private data class TruppenStapelSchluessel(
    val position: KartenKante,
    val typ: KriegsEinheitTyp,
    val besitzer: SpielerId,
)

fun KartenVorlage.zu3DModell(
    zeigeBearbeitungsRaster: Boolean = false,
): Spielbrett3DModell = alsSpielkarte().zu3DModell(
    zeigeBearbeitungsRaster = zeigeBearbeitungsRaster,
)

/**
 * Reine Präsentationszuordnung der autoritativen Kartenbeobachtung.
 *
 * Diese Funktion darf keine Erreichbarkeits-, Kontroll- oder Wasserwegregeln
 * nachbilden: alle dafür benötigten Werte stehen in [KartenBeobachtung].
 */
fun KartenBeobachtung.zu3DModell(
    zeigeBearbeitungsRaster: Boolean = false,
    spielerReihenfolge: List<SpielerId> = emptyList(),
    hervorhebung: KartenOrt? = null,
    routenHervorhebung: Set<KartenKante> = emptySet(),
    vorherigesModell: Spielbrett3DModell? = null,
    bankZinsenJeAnleihe: Map<SpielerId, List<Geld>> = emptyMap(),
    festeBankBestaende: Map<KartenFeld, GeschaeftsbankBestand>? = null,
    spielerFarben: Map<SpielerId, SpielerFarbe> = emptyMap(),
): Spielbrett3DModell {
    val farben = spielerReihenfolge.mapIndexed { index, spieler ->
        spieler to SpielerPalette.getOrElse(spielerFarben[spieler]?.ordinal ?: index) { Color(0xFF707070) }
    }.toMap()
    fun spielerFarbe(spieler: SpielerId?): Color = farben[spieler]
        ?: spieler?.let { SpielerPalette[Math.floorMod(it.wert.hashCode(), SpielerPalette.size)] }
        ?: NeutralFarbe
    fun zustand(zustand: BauwerkZustand) = zustand.zuDarstellungsZustand()
    fun zustand(zustand: AnlagenZustand) = when (zustand) {
        AnlagenZustand.AKTIV -> ObjektDarstellungsZustand.INTAKT
        AnlagenZustand.VERLASSEN -> ObjektDarstellungsZustand.VERLASSEN
        AnlagenZustand.ZERSTOERT -> ObjektDarstellungsZustand.ZERSTOERT
    }
    val bankBestaende = festeBankBestaende ?: if (bankZinsenJeAnleihe.isEmpty()) emptyMap() else geschaeftsbankBestaende(
        bankZinsenJeAnleihe,
        feldAnlagen.filter { AnleihenAuswertung.istGeschaeftsbank(it.anlage) && it.zustand == AnlagenZustand.AKTIV }
            .associate { it.position to it.kontrolliertVon },
    )

    val land by lazy(LazyThreadSafetyMode.NONE) { gelaendefelder.mapTo(hashSetOf()) { it.position } }
    return Spielbrett3DModell(
        hexagon = hexagon,
        weitereFrachtpfade = seewege.filter { !it.frachtschiffVorhanden && it.route.isNotEmpty() }.map {
            Frachtpfad(it.id, it.hafenA, it.hafenB, it.route, spielerFarbe(it.besitzer), it.besitzer, blockiert = true)
        },
        wirtschaftsringe = eckBauwerke.filter { it.zustand == BauwerkZustand.INTAKT }.flatMap {
            val besitzer = it.besitzer ?: return@flatMap emptyList()
            wirtschaftsringe(it.position, besitzer, spielerFarbe(besitzer),
                KartenAuswertung.einzugsFaktoren(land, gitterringe, it.position, it.typ))
        }.gleicheListeBehalten(vorherigesModell?.wirtschaftsringe),
        himmelsausrichtung = ausrichtung,
        zeigeBearbeitungsRaster = zeigeBearbeitungsRaster,
        zeigeWasserFlaeche = !zeigeBearbeitungsRaster,
        unbegrenztesBearbeitungsRaster = zeigeBearbeitungsRaster,
        auflagen = felder.mapNotNull { feld -> feld.gelaende?.let { gelaende ->
            DreieckAuflage(feld.position.zu3DPosition(), GelaendeDarstellung.getValue(gelaende))
        } }.gleicheListeBehalten(vorherigesModell?.auflagen),
        eckObjekte = (spezialfelder.map { spezialfeld ->
            EckObjektAuflage(
                spezialfeld.mittelpunkt,
                SpielObjektTyp("Teich", TeichFarbe, SpielObjektForm.TEICH),
            )
        } + eckBauwerke.map { eintrag ->
            val objektZustand = zustand(eintrag.zustand)
            val name = eintrag.typ.anzeigeName()
            EckObjektAuflage(
                eintrag.position,
                SpielObjektTyp(
                    name = name,
                    farbe = when (objektZustand) {
                        ObjektDarstellungsZustand.ZERSTOERT -> ZerstoertFarbe
                        ObjektDarstellungsZustand.BELAGERT -> spielerFarbe(eintrag.besitzer).alsBelagert()
                        else -> spielerFarbe(eintrag.besitzer)
                    },
                    form = eintrag.typ.zuForm(),
                    zustand = objektZustand,
                    istVerwaltungsstandort = objektZustand != ObjektDarstellungsZustand.ZERSTOERT,
                    infos = bauwerkInfos(
                        spieler = eintrag.besitzer?.wert ?: "neutral",
                        gebaeude = name,
                        bauteil = eintrag.typ.zuBauteilTyp(),
                        weitere = if (eintrag.typ.frachterLiegeplaetze > 0 && !gewaesser.hatMeereszugang(eintrag.position))
                            listOf(SpielObjektInfoEintrag("Hafen", BINNENHAFEN_WARNUNG)) else emptyList(),
                        gebautInRunde = null,
                        zustand = objektZustand,
                    ),
                    spieler = setOfNotNull(eintrag.besitzer?.wert),
                ),
            )
        } + (hervorhebung as? KartenOrt.Ecke)?.let { markierung ->
            EckObjektAuflage(markierung.position, SpielObjektTyp(
                "Ausgewählte Ecke", AuswahlFarbe, SpielObjektForm.MARKIERUNG,
                ObjektDarstellungsZustand.AUSGEWAEHLT,
            ))
        }.let(::listOfNotNull)).gleicheListeBehalten(vorherigesModell?.eckObjekte),
        kantenObjekte = (handelslinien.map { eintrag ->
            val name = if (eintrag.position.traegtBruecke(land)) "Eisenbahnbrücke" else "Handelslinie"
            val objektZustand = zustand(eintrag.zustand)
            KantenObjektAuflage(
                eintrag.position,
                SpielObjektTyp(
                    name = name,
                    farbe = if (objektZustand == ObjektDarstellungsZustand.ZERSTOERT) ZerstoertFarbe
                    else spielerFarbe(eintrag.erbautVon),
                    form = SpielObjektForm.SCHIENE,
                    zustand = objektZustand,
                    infos = bauwerkInfos(
                        spieler = eintrag.erbautVon?.wert ?: "neutral",
                        gebaeude = name,
                        bauteil = BauteilTyp.EISENBAHNLINIE,
                        gebautInRunde = null,
                        zustand = objektZustand,
                    ),
                    spieler = setOfNotNull(eintrag.erbautVon?.wert),
                ),
            )
        } + seewege.filter { it.frachtschiffVorhanden }.mapNotNull { seeweg ->
            val route = seeweg.route.takeIf(List<KartenKante>::isNotEmpty) ?: return@mapNotNull null
            val gerichteteRoute = if (seeweg.richtung != de.teutonstudio.zentralbank.fachlogik.modell.FrachtRichtung.B_NACH_A) route else route.asReversed()
            KantenObjektAuflage(
                position = gerichteteRoute.first(),
                typ = SpielObjektTyp(
                    name = "Frachtschiff ${seeweg.id}",
                    farbe = if (seeweg.aktiv) spielerFarbe(seeweg.besitzer) else ZerstoertFarbe,
                    form = SpielObjektForm.FRACHTSCHIFF,
                    zustand = if (seeweg.aktiv) ObjektDarstellungsZustand.INTAKT else ObjektDarstellungsZustand.VERLASSEN,
                    infos = listOf(
                        SpielObjektInfoEintrag("Spieler", seeweg.besitzer.wert),
                        SpielObjektInfoEintrag("Route", "${route.size} Kanten"),
                        SpielObjektInfoEintrag("Betrieb", if (seeweg.aktiv) "aktiv" else "blockiert"),
                    ),
                    spieler = setOf(seeweg.besitzer.wert),
                ),
                objektId = seeweg.id,
                bewegungsRoute = gerichteteRoute,
                routenStart = if (seeweg.richtung != de.teutonstudio.zentralbank.fachlogik.modell.FrachtRichtung.B_NACH_A) seeweg.hafenA else seeweg.hafenB,
            )
        } + kriegseinheiten.mapNotNull { einheit ->
            (einheit.ort as? KartenOrt.Kante)?.let { kante -> kante.position to einheit }
        }.groupBy { (kante, einheit) -> TruppenStapelSchluessel(kante, einheit.typ, einheit.besitzer) }
            .map { (schluessel, stapel) ->
                val ids = stapel.map { it.second.id }.sorted()
                KantenObjektAuflage(
                    schluessel.position,
                    SpielObjektTyp(
                        name = if (ids.size == 1) "${schluessel.typ.anzeigeName()} ${ids.single()}" else "${ids.size} × ${schluessel.typ.anzeigeName()}",
                        farbe = spielerFarbe(schluessel.besitzer),
                        form = if (schluessel.typ == KriegsEinheitTyp.PANZER) SpielObjektForm.PANZER else SpielObjektForm.KRIEGSSCHIFF,
                        infos = listOf(
                            SpielObjektInfoEintrag("Spieler", schluessel.besitzer.wert),
                            SpielObjektInfoEintrag("Truppen", ids.size.toString()),
                        ),
                        spieler = setOf(schluessel.besitzer.wert),
                    ),
                    objektIds = ids,
                )
            } + (hervorhebung as? KartenOrt.Kante)?.let { markierung ->
                KantenObjektAuflage(markierung.position, SpielObjektTyp(
                    "Ausgewählte Kante", AuswahlFarbe, SpielObjektForm.MARKIERUNG,
                    ObjektDarstellungsZustand.AUSGEWAEHLT,
                ))
            }.let(::listOfNotNull)).mitSeewegMarkierung(routenHervorhebung)
            .gleicheListeBehalten(vorherigesModell?.kantenObjekte),
        feldObjekte = (vorkommen.map { eintrag ->
            FeldObjektAuflage(
                eintrag.position.zu3DPosition(),
                SpielObjektTyp(
                    name = "${eintrag.art.anzeigeName}-Vorkommen",
                    farbe = VorkommensDarstellung.getValue(eintrag.art),
                    form = SpielObjektForm.MARKIERUNG,
                    modellAsset = SpielbrettModellAsset.fuerVorkommen(eintrag.art),
                ),
            )
        } + feldAnlagen.map { eintrag ->
            val objektZustand = zustand(eintrag.zustand)
            val name = when (val anlage = eintrag.anlage) {
                FeldAnlage.Geschaeftsbank -> "Geschäftsbank"
                is FeldAnlage.Abbaueinheit -> "Abbaueinheit ${anlage.rohstoff.kartenName()}"
                is FeldAnlage.Wirtschaftsregion -> anlage.bauteil.anzeigeText.replaceFirstChar(Char::uppercase)
            }
            val bauteil = when (val anlage = eintrag.anlage) {
                FeldAnlage.Geschaeftsbank -> BauteilTyp.GESCHAEFTSBANK
                is FeldAnlage.Wirtschaftsregion -> anlage.bauteil
                is FeldAnlage.Abbaueinheit -> null
            }
            FeldObjektAuflage(
                eintrag.position.zu3DPosition(),
                SpielObjektTyp(
                    name = name,
                    modellAsset = bauteil?.let(SpielbrettModellAsset::fuerBauteil) ?: SpielbrettModellAsset.ABBAUEINHEIT,
                    farbe = if (objektZustand == ObjektDarstellungsZustand.ZERSTOERT) ZerstoertFarbe
                    else spielerFarbe(eintrag.kontrolliertVon.firstOrNull()),
                    form = if (bauteil == BauteilTyp.GESCHAEFTSBANK) SpielObjektForm.GESCHAEFTSBANK else SpielObjektForm.ABBAUEINHEIT,
                    zustand = objektZustand,
                    infos = bauwerkInfos(
                        spieler = eintrag.kontrolliertVon.map(SpielerId::wert).toSet().anzeigeTextOderNeutral(),
                        gebaeude = name,
                        bauteil = bauteil,
                        ertrag = bauteil?.rezeptFuer(nahrungskette)?.ertrag.orEmpty(),
                        verbrauch = bauteil?.rezeptFuer(nahrungskette)?.verbrauch,
                        gebautInRunde = null,
                        zustand = objektZustand,
                    ),
                    spieler = eintrag.kontrolliertVon.mapTo(mutableSetOf(), SpielerId::wert),
                ).mitBankBestand(bankBestaende[eintrag.position] ?: GeschaeftsbankBestand.LEER, festeBankBestaende != null),
            )
        } + (hervorhebung as? KartenOrt.Feld)?.let { markierung ->
            FeldObjektAuflage(markierung.position.zu3DPosition(), SpielObjektTyp(
                "Ausgewähltes Feld", AuswahlFarbe, SpielObjektForm.MARKIERUNG,
                ObjektDarstellungsZustand.AUSGEWAEHLT,
            ))
        }.let(::listOfNotNull)).gleicheListeBehalten(vorherigesModell?.feldObjekte),
    ).let { modell -> vorherigesModell?.takeIf { modell == it } ?: modell }
}

/** Nur vollständige Wertgleichheit erlaubt die Wiederverwendung. Die
 * asynchrone Spielbrett-Aufbereitung führt diese Vergleiche auf dem Worker aus. */
private fun <T> List<T>.gleicheListeBehalten(vorher: List<T>?): List<T> =
    if (vorher != null && this == vorher) vorher else this

fun Spielkarte.zu3DModell(
    zeigeBearbeitungsRaster: Boolean = false,
    spielerReihenfolge: List<SpielerId> = emptyList(),
    hervorhebung: KartenOrt? = null,
    routenHervorhebung: Set<KartenKante> = emptySet(),
    konflikte: Set<Konflikt> = emptySet(),
    vorherigesModell: Spielbrett3DModell? = null,
    bankZinsenJeAnleihe: Map<SpielerId, List<Geld>> = emptyMap(),
    festeBankBestaende: Map<KartenFeld, GeschaeftsbankBestand>? = null,
    spielerFarben: Map<SpielerId, SpielerFarbe> = emptyMap(),
): Spielbrett3DModell {
    val farben = spielerReihenfolge.mapIndexed { index, spieler ->
        spieler to SpielerPalette.getOrElse(spielerFarben[spieler]?.ordinal ?: index) { Color(0xFF707070) }
    }.toMap()
    fun spielerFarbe(spieler: SpielerId?): Color = farben[spieler]
        ?: spieler?.let { SpielerPalette[Math.floorMod(it.wert.hashCode(), SpielerPalette.size)] }
        ?: NeutralFarbe

    val handelslinienKontrolle = KartenAuswertung.handelslinienKontrolle(this)
    val feldAnlagenAuswertung = KartenAuswertung.feldAnlagenAuswertung(this, konflikte)
    val bankBestaende = festeBankBestaende ?: if (bankZinsenJeAnleihe.isEmpty()) emptyMap() else geschaeftsbankBestaende(
        bankZinsenJeAnleihe,
        belegung.felder.asSequence().filter { AnleihenAuswertung.istGeschaeftsbank(it.anlage) }
            .map { it.position to feldAnlagenAuswertung.getValue(it.position) }
            .filter { (_, bank) -> bank.zustand == AnlagenZustand.AKTIV }
            .associate { (position, bank) -> position to bank.anschlussStaerken.keys },
    )

    return Spielbrett3DModell(
        hexagon = hexagon,
        wirtschaftsringe = belegung.ecken.filter { it.zustand == BauwerkZustand.INTAKT }.flatMap {
            val besitzer = it.besitzer ?: return@flatMap emptyList()
            wirtschaftsringe(it.position, besitzer, spielerFarbe(besitzer),
                KartenAuswertung.einzugsFaktoren(landNachPosition.keys, gitterringe, it.position, it.typ))
        }.gleicheListeBehalten(vorherigesModell?.wirtschaftsringe),
        himmelsausrichtung = ausrichtung,
        zeigeBearbeitungsRaster = zeigeBearbeitungsRaster,
        zeigeWasserFlaeche = !zeigeBearbeitungsRaster,
        unbegrenztesBearbeitungsRaster = zeigeBearbeitungsRaster,
        auflagen = gelaendefelder.map { landfeld ->
            DreieckAuflage(
                position = landfeld.position.zu3DPosition(),
                typ = GelaendeDarstellung.getValue(landfeld.gelaende),
                ebene = AuflagenEbene.LAND,
            )
        }.gleicheListeBehalten(vorherigesModell?.auflagen),
        eckObjekte = (spezialfelder.map { spezialfeld ->
            EckObjektAuflage(
                position = spezialfeld.mittelpunkt,
                typ = SpielObjektTyp(
                    name = "Teich",
                    farbe = TeichFarbe,
                    form = SpielObjektForm.TEICH,
                ),
            )
        } + belegung.ecken.map { eintrag ->
            val zustand = eintrag.zustand.zuDarstellungsZustand()
            val name = eintrag.typ.anzeigeName()
            EckObjektAuflage(
                position = eintrag.position,
                typ = SpielObjektTyp(
                    name = name,
                    farbe = when (zustand) {
                        ObjektDarstellungsZustand.ZERSTOERT -> ZerstoertFarbe
                        ObjektDarstellungsZustand.BELAGERT ->
                            spielerFarbe(eintrag.besitzer).alsBelagert()
                        else -> spielerFarbe(eintrag.besitzer)
                    },
                    form = eintrag.typ.zuForm(),
                    zustand = zustand,
                    istVerwaltungsstandort = zustand != ObjektDarstellungsZustand.ZERSTOERT,
                    infos = bauwerkInfos(
                        spieler = eintrag.besitzer?.wert ?: "neutral",
                        gebaeude = name,
                        bauteil = eintrag.typ.zuBauteilTyp(),
                        weitere = if (eintrag.typ.frachterLiegeplaetze > 0 && !gewaesser.hatMeereszugang(eintrag.position))
                            listOf(SpielObjektInfoEintrag("Hafen", BINNENHAFEN_WARNUNG)) else emptyList(),
                        gebautInRunde = eintrag.gebautInRunde,
                        zustand = zustand,
                    ),
                    spieler = setOfNotNull(eintrag.besitzer?.wert),
                ),
            )
        } + (hervorhebung as? KartenOrt.Ecke)?.let { markierung ->
            EckObjektAuflage(
                markierung.position,
                SpielObjektTyp(
                    "Ausgewählte Ecke",
                    AuswahlFarbe,
                    SpielObjektForm.MARKIERUNG,
                    ObjektDarstellungsZustand.AUSGEWAEHLT,
                ),
            )
        }.let(::listOfNotNull)).gleicheListeBehalten(vorherigesModell?.eckObjekte),
        kantenObjekte = (belegung.kanten.map { eintrag ->
            val name = if (eintrag.position.traegtBruecke(landNachPosition.keys)) "Eisenbahnbrücke" else "Handelslinie"
            val zustand = eintrag.zustand.zuDarstellungsZustand()
            val kontrolle = handelslinienKontrolle.getValue(eintrag.position)
            val gewalthaber = kontrolle.gewalthaber
            val verbundeneSpielerIds = kontrolle.verbundeneSpieler
            val kontrollierenderSpieler = gewalthaber
                ?: eintrag.erbautVon
                ?: spielerReihenfolge.firstOrNull { spieler -> spieler in verbundeneSpielerIds }
                ?: verbundeneSpielerIds.minByOrNull(SpielerId::wert)
            val verbundeneSpieler = verbundeneSpielerIds.mapTo(mutableSetOf(), SpielerId::wert)
            KantenObjektAuflage(
                position = eintrag.position,
                typ = SpielObjektTyp(
                    name = name,
                    farbe = if (zustand == ObjektDarstellungsZustand.ZERSTOERT) {
                        ZerstoertFarbe
                    } else {
                        kontrollierenderSpieler?.let(::spielerFarbe) ?: NeutralFarbe
                    },
                    form = SpielObjektForm.SCHIENE,
                    zustand = zustand,
                    infos = bauwerkInfos(
                        spieler = kontrollierenderSpieler?.wert ?: "neutral",
                        gebaeude = name,
                        bauteil = BauteilTyp.EISENBAHNLINIE,
                        gebautInRunde = eintrag.gebautInRunde,
                        zustand = zustand,
                        weitere = listOf(
                            SpielObjektInfoEintrag(
                                "Verbunden",
                                verbundeneSpieler.anzeigeTextOderNeutral(),
                            ),
                        ),
                        gebautVon = eintrag.erbautVon?.wert ?: "unbekannt",
                    ),
                    spieler = verbundeneSpieler,
                ),
            )
        } + belegung.seewege.mapNotNull { seeweg ->
            val route = kuerzesterWasserweg(seeweg.hafenA, seeweg.hafenB)
                ?: return@mapNotNull null
            val gerichteteRoute = when (seeweg.richtung) {
                de.teutonstudio.zentralbank.fachlogik.modell.FrachtRichtung.A_NACH_B, de.teutonstudio.zentralbank.fachlogik.modell.FrachtRichtung.BEIDE -> route
                de.teutonstudio.zentralbank.fachlogik.modell.FrachtRichtung.B_NACH_A ->
                    route.asReversed()
            }
            KantenObjektAuflage(
                position = gerichteteRoute.first(),
                typ = SpielObjektTyp(
                    name = "Frachtschiff ${seeweg.id}",
                    farbe = spielerFarbe(seeweg.besitzer),
                    form = SpielObjektForm.FRACHTSCHIFF,
                    infos = listOf(
                        SpielObjektInfoEintrag("Spieler", seeweg.besitzer.wert),
                        SpielObjektInfoEintrag("Route", "${route.size} Kanten"),
                        SpielObjektInfoEintrag("Betrieb", "pendelt zwischen seinen Häfen"),
                    ),
                    spieler = setOf(seeweg.besitzer.wert),
                ),
                objektId = seeweg.id,
                bewegungsRoute = gerichteteRoute,
                routenStart = when (seeweg.richtung) {
                    de.teutonstudio.zentralbank.fachlogik.modell.FrachtRichtung.A_NACH_B, de.teutonstudio.zentralbank.fachlogik.modell.FrachtRichtung.BEIDE ->
                        seeweg.hafenA
                    de.teutonstudio.zentralbank.fachlogik.modell.FrachtRichtung.B_NACH_A ->
                        seeweg.hafenB
                },
            )
        } + belegung.kriegseinheiten
            .groupBy { einheit ->
                TruppenStapelSchluessel(einheit.position, einheit.typ, einheit.besitzer)
            }
            .entries
            .sortedWith(
                compareBy<Map.Entry<TruppenStapelSchluessel, *>> { eintrag ->
                    eintrag.key.position.anfang
                }
                    .thenBy { eintrag -> eintrag.key.position.ende }
                    .thenBy { eintrag -> eintrag.key.besitzer.wert }
                    .thenBy { eintrag -> eintrag.key.typ.ordinal },
            )
            .map { (schluessel, einheiten) ->
                val ids = einheiten.map { einheit -> einheit.id }.sorted()
                KantenObjektAuflage(
                    position = schluessel.position,
                    typ = SpielObjektTyp(
                        name = if (ids.size == 1) {
                            "${schluessel.typ.anzeigeName()} ${ids.single()}"
                        } else {
                            "${ids.size} × ${schluessel.typ.anzeigeName()}"
                        },
                        farbe = spielerFarbe(schluessel.besitzer),
                        form = when (schluessel.typ) {
                            KriegsEinheitTyp.PANZER -> SpielObjektForm.PANZER
                            KriegsEinheitTyp.KRIEGSSCHIFF -> SpielObjektForm.KRIEGSSCHIFF
                        },
                        infos = listOf(
                            SpielObjektInfoEintrag("Spieler", schluessel.besitzer.wert),
                            SpielObjektInfoEintrag("Truppen", ids.size.toString()),
                        ),
                        spieler = setOf(schluessel.besitzer.wert),
                    ),
                    objektIds = ids,
                )
            } + (hervorhebung as? KartenOrt.Kante)?.let { markierung ->
            KantenObjektAuflage(
                markierung.position,
                SpielObjektTyp(
                    "Ausgewählte Kante",
                    AuswahlFarbe,
                    SpielObjektForm.MARKIERUNG,
                    ObjektDarstellungsZustand.AUSGEWAEHLT,
                ),
            )
        }.let(::listOfNotNull)).mitSeewegMarkierung(routenHervorhebung)
            .gleicheListeBehalten(vorherigesModell?.kantenObjekte),
        feldObjekte = (vorkommen.map { eintrag ->
            FeldObjektAuflage(
                position = eintrag.position.zu3DPosition(),
                typ = SpielObjektTyp(
                    name = "${eintrag.art.anzeigeName}-Vorkommen",
                    modellAsset = SpielbrettModellAsset.fuerVorkommen(eintrag.art),
                    farbe = VorkommensDarstellung.getValue(eintrag.art),
                    form = SpielObjektForm.MARKIERUNG,
                ),
            )
        } + belegung.felder.map { eintrag ->
            val auswertung = feldAnlagenAuswertung.getValue(eintrag.position)
            val effektiv = auswertung.zustand
            val anschlussStaerken = auswertung.anschlussStaerken
            val kontrollierenderSpieler = anschlussStaerken.entries
                .sortedWith(
                    compareByDescending<Map.Entry<SpielerId, Int>> { (_, staerke) -> staerke }
                        .thenBy { (spieler, _) ->
                            spielerReihenfolge.indexOf(spieler).takeIf { it >= 0 } ?: Int.MAX_VALUE
                        }
                        .thenBy { (spieler, _) -> spieler.wert },
                )
                .firstOrNull()
                ?.key
            val angeschlosseneSpieler = anschlussStaerken
                .keys
                .mapTo(mutableSetOf(), SpielerId::wert)
            val zustand = when (effektiv) {
                AnlagenZustand.AKTIV -> ObjektDarstellungsZustand.INTAKT
                AnlagenZustand.VERLASSEN -> ObjektDarstellungsZustand.VERLASSEN
                AnlagenZustand.ZERSTOERT -> ObjektDarstellungsZustand.ZERSTOERT
            }
            val name = when (val anlage = eintrag.anlage) {
                FeldAnlage.Geschaeftsbank -> "Geschäftsbank"
                is FeldAnlage.Abbaueinheit -> "Abbaueinheit ${anlage.rohstoff.kartenName()}"
                is FeldAnlage.Wirtschaftsregion ->
                    anlage.bauteil.anzeigeText.replaceFirstChar(Char::uppercase)
            }
            val bauteil = when (val anlage = eintrag.anlage) {
                FeldAnlage.Geschaeftsbank -> BauteilTyp.GESCHAEFTSBANK
                is FeldAnlage.Abbaueinheit -> null
                is FeldAnlage.Wirtschaftsregion -> anlage.bauteil
            }
            val abbauErtrag = (eintrag.anlage as? FeldAnlage.Abbaueinheit)
                ?.let { anlage -> mapOf(anlage.rohstoff to 1) }
                .orEmpty()
            FeldObjektAuflage(
                position = eintrag.position.zu3DPosition(),
                typ = SpielObjektTyp(
                    name = name,
                    modellAsset = bauteil?.let(SpielbrettModellAsset::fuerBauteil) ?: SpielbrettModellAsset.ABBAUEINHEIT,
                    farbe = when (effektiv) {
                        AnlagenZustand.AKTIV,
                        AnlagenZustand.VERLASSEN ->
                            kontrollierenderSpieler?.let(::spielerFarbe) ?: NeutralFarbe
                        AnlagenZustand.ZERSTOERT -> ZerstoertFarbe
                    },
                    form = if (bauteil == BauteilTyp.GESCHAEFTSBANK) SpielObjektForm.GESCHAEFTSBANK else SpielObjektForm.ABBAUEINHEIT,
                    zustand = zustand,
                    infos = bauwerkInfos(
                        spieler = angeschlosseneSpieler.anzeigeTextOderNeutral(),
                        gebaeude = name,
                        bauteil = bauteil,
                        ertrag = bauteil?.rezeptFuer(nahrungskette)?.ertrag ?: abbauErtrag,
                        verbrauch = bauteil?.rezeptFuer(nahrungskette)?.verbrauch,
                        gebautInRunde = eintrag.gebautInRunde,
                        zustand = zustand,
                    ),
                    spieler = angeschlosseneSpieler,
                ).mitBankBestand(bankBestaende[eintrag.position] ?: GeschaeftsbankBestand.LEER, festeBankBestaende != null),
            )
        } + (hervorhebung as? KartenOrt.Feld)?.let { markierung ->
            FeldObjektAuflage(
                markierung.position.zu3DPosition(),
                SpielObjektTyp(
                    "Ausgewähltes Feld",
                    AuswahlFarbe,
                    SpielObjektForm.MARKIERUNG,
                    ObjektDarstellungsZustand.AUSGEWAEHLT,
                ),
            )
        }.let(::listOfNotNull)).gleicheListeBehalten(vorherigesModell?.feldObjekte),
    ).let { modell -> vorherigesModell?.takeIf { modell == it } ?: modell }
}

// Bereits gebaute Schienen liegen entweder vollständig an Land oder auf einer Brücke.
internal fun KartenKante.traegtBruecke(land: Set<KartenFeld>): Boolean =
    angrenzendeFelder(this).none { it in land }

internal fun KartenFeld.zu3DPosition(): DreieckPosition = DreieckPosition(
    zeile = zeile,
    spalte = spalte,
    ausrichtung = when (haelfte) {
        DreieckHaelfte.OBEN -> DreieckAusrichtung.OBEN
        DreieckHaelfte.UNTEN -> DreieckAusrichtung.UNTEN
    },
)

internal fun DreieckPosition.zuKartenFeld(): KartenFeld = KartenFeld(
    zeile = zeile,
    spalte = spalte,
    haelfte = when (ausrichtung) {
        DreieckAusrichtung.OBEN -> DreieckHaelfte.OBEN
        DreieckAusrichtung.UNTEN -> DreieckHaelfte.UNTEN
    },
)

internal fun DreieckPosition.zuKartenDreieck(): KartenFeld = zuKartenFeld()

internal fun DreieckTreffer.zuKartenOrt(modus: KartenZielModus): KartenOrt? {
    val feld = position.zuKartenFeld()
    return when (modus) {
        KartenZielModus.FELD -> KartenOrt.Feld(feld)
        KartenZielModus.ECKE -> if (abstandZurNaechstenEcke <= ECK_TREFFER_RADIUS) {
            KartenOrt.Ecke(feld.ecken()[naechsteEcke])
        } else {
            null
        }
        KartenZielModus.KANTE -> if (abstandZurNaechstenKante <= KANTEN_TREFFER_RADIUS) {
            KartenOrt.Kante(feld.kanten()[naechsteKante])
        } else {
            null
        }
    }
}

private const val ECK_TREFFER_RADIUS = 0.70f
private const val KANTEN_TREFFER_RADIUS = 0.40f

enum class KartenZielModus {
    ECKE,
    KANTE,
    FELD,
}

internal fun EckGebaeudeTyp.anzeigeName(): String = when (this) {
    EckGebaeudeTyp.HAUPTBAHNHOF -> "Hauptbahnhof"
    EckGebaeudeTyp.BAHNHOF -> "Bahnhof"
    EckGebaeudeTyp.GROSSBAHNHOF -> "Großbahnhof"
    EckGebaeudeTyp.HAFEN -> "Hafen"
    EckGebaeudeTyp.GROSSHAFEN -> "Großhafen"
}

private fun KriegsEinheitTyp.anzeigeName(): String = when (this) {
    KriegsEinheitTyp.PANZER -> "Panzer"
    KriegsEinheitTyp.KRIEGSSCHIFF -> "Kriegsschiff"
}

private fun EckGebaeudeTyp.zuForm(): SpielObjektForm = when (this) {
    EckGebaeudeTyp.HAUPTBAHNHOF -> SpielObjektForm.HAUPTBAHNHOF
    EckGebaeudeTyp.BAHNHOF -> SpielObjektForm.BAHNHOF
    EckGebaeudeTyp.GROSSBAHNHOF -> SpielObjektForm.GROSSBAHNHOF
    EckGebaeudeTyp.HAFEN -> SpielObjektForm.HAFEN
    EckGebaeudeTyp.GROSSHAFEN -> SpielObjektForm.GROSSHAFEN
}

private fun EckGebaeudeTyp.zuBauteilTyp(): BauteilTyp = when (this) {
    EckGebaeudeTyp.HAUPTBAHNHOF -> BauteilTyp.HAUPTBAHNHOF
    EckGebaeudeTyp.BAHNHOF -> BauteilTyp.BAHNHOF
    EckGebaeudeTyp.GROSSBAHNHOF -> BauteilTyp.GROSSBAHNHOF
    EckGebaeudeTyp.HAFEN -> BauteilTyp.HAFEN
    EckGebaeudeTyp.GROSSHAFEN -> BauteilTyp.GROSSHAFEN
}

private fun bauwerkInfos(
    spieler: String,
    gebaeude: String,
    bauteil: BauteilTyp?,
    ertrag: Map<Rohstoff, Int> = bauteil?.ertrag.orEmpty(),
    gebautInRunde: Int?,
    zustand: ObjektDarstellungsZustand,
    weitere: List<SpielObjektInfoEintrag> = emptyList(),
    gebautVon: String? = null,
    verbrauch: Map<Rohstoff, Int>? = bauteil?.verbrauch,
): List<SpielObjektInfoEintrag> = listOf(
    SpielObjektInfoEintrag("Spieler", spieler),
    SpielObjektInfoEintrag("Gebäude", gebaeude),
    SpielObjektInfoEintrag("Kosten", bauteil?.kosten.alsRohstoffText(), bauteil?.kosten),
    SpielObjektInfoEintrag("Erträge", ertrag.alsRohstoffText()),
    SpielObjektInfoEintrag("Verbrauch", if (bauteil == BauteilTyp.METZGER)
        "1 Fleisch oder 1 Fisch je Lauf · 3 Läufe × Standortfaktor" else verbrauch.alsRohstoffText()),
    SpielObjektInfoEintrag(
        "Gebaut in Runde",
        (gebautInRunde?.toString() ?: "nicht erfasst") +
            gebautVon?.let { erbauer -> " von $erbauer" }.orEmpty(),
    ),
    SpielObjektInfoEintrag("Zustand", zustand.anzeigeName()),
) + weitere

private fun Map<Rohstoff, Int>?.alsRohstoffText(): String = this
    ?.filterValues { menge -> menge != 0 }
    ?.entries
    ?.sortedBy { (rohstoff, _) -> rohstoff.ordinal }
    ?.joinToString { (rohstoff, menge) -> "$menge × ${rohstoff.kartenName()}" }
    .orEmpty()
    .ifBlank { "–" }

private fun Set<String>.anzeigeTextOderNeutral(): String =
    sorted().joinToString().ifBlank { "neutral" }

private fun BauwerkZustand.zuDarstellungsZustand(): ObjektDarstellungsZustand = when (this) {
    BauwerkZustand.INTAKT -> ObjektDarstellungsZustand.INTAKT
    BauwerkZustand.BELAGERT -> ObjektDarstellungsZustand.BELAGERT
    BauwerkZustand.ZERSTOERT -> ObjektDarstellungsZustand.ZERSTOERT
}

private fun ObjektDarstellungsZustand.anzeigeName(): String = when (this) {
    ObjektDarstellungsZustand.INTAKT -> "intakt"
    ObjektDarstellungsZustand.BELAGERT -> "belagert"
    ObjektDarstellungsZustand.ZERSTOERT -> "zerstört"
    ObjektDarstellungsZustand.VERLASSEN -> "verlassen"
    ObjektDarstellungsZustand.AUSGEWAEHLT -> "ausgewählt"
}

private fun Color.alsBelagert(): Color = Color(
    red = (red * 0.45f + 0.55f).coerceAtMost(1f),
    green = green * 0.38f,
    blue = blue * 0.38f,
    alpha = alpha,
)
