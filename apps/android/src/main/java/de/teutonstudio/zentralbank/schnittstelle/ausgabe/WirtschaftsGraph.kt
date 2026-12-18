package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilArt
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff

internal data class WirtschaftsModell(val inhalt: KatalogZiel, val ziel: KatalogZiel) {
    val id get() = inhalt.eintrag.id
    val titel = if (id == "ANLEIHE") "Anleihen" else inhalt.eintrag.kurzTitel
}

internal data class WirtschaftsKnoten(val id: String, val mitte: Offset, val modelle: List<WirtschaftsModell>,
    val warenkorb: Boolean = false,
) {
    val gruppe = KatalogKnotenGruppe(modelle.map { it.inhalt })
    val istGebaeude = modelle.all { it.inhalt.bereich != KatalogBereich.ROHSTOFFE && it.inhalt.eintrag.verlinkbar }
    val rahmen = if (warenkorb) Rect(mitte - Offset(99f, 37f), Size(198f, 74f))
        else Rect(mitte - Offset(60f, 37f), Size(120f, 74f))
}

internal enum class WirtschaftsFluss { ERTRAG, EINSATZ, VERSORGUNG }

internal data class WirtschaftsPfeil(
    val von: WirtschaftsKnoten,
    val nach: WirtschaftsKnoten,
    val art: WirtschaftsFluss,
    val menge: Int?, // Bei der Bank gibt es kein festes Mengenverhältnis.
)

/** Die Mengen gelten pro Lauf einer Quelle. Jedes Ziel erhält genau eine Beschriftung. */
internal class Sammelpfeil(val wege: List<WirtschaftsPfeil>) {
    val quellen = wege.map { it.von }.toSet()
    val ziele = wege.groupBy { it.nach }.mapValues { (_, eingang) ->
        check(eingang.map { it.von }.toSet() == quellen)
        eingang.map { requireNotNull(it.menge) }.distinct().single()
    }

    val mitteY = (ziele.keys.minOf { it.mitte.y } + ziele.keys.maxOf { it.mitte.y }) / 2f
    // Nur die beiden übereinanderstehenden Raffinerien teilen einen senkrechten Ausgang.
    val verbindung = if (ziele.size == 1) null else {
        val oben = quellen.minBy { it.mitte.y }.rahmen.bottomCenter
        val unten = quellen.maxBy { it.mitte.y }.rahmen.topCenter
        check(oben.x == unten.x && mitteY in oben.y..unten.y)
        oben to unten
    }
    // Am Ziel bleiben 42 Einheiten für Mengenangabe und Pfeilspitze frei.
    val geradeAbX = ziele.keys.minOf { it.rahmen.left } - 2f - 42f
    val abzweigX = if (verbindung == null) geradeAbX else quellen.maxOf { it.rahmen.right } + 22f
}

/**
 * Die Planpositionen halten die Kreuzungen zwischen den Wirtschaftszweigen frei.
 * Die Verbindungen folgen den Rohstoffgruppen und der Anleiheausgabe im Katalog.
 */
internal object WirtschaftsGraph {
    // Zwischen Verarbeitung und Erzeugnissen verzweigt sich der gemeinsame Raffinerieausgang.
    private const val verarbeitungX = 412f
    private const val erzeugnisX = 650f
    private const val metzgerX = erzeugnisX + 187f
    private const val nahrungX = metzgerX + 171f
    const val standortX = nahrungX + 300f
    val groesse = Size(standortX + 70f, 822f)
    private val plaetze = mapOf(
        "ACKERBAU" to Offset(70f, 64f),
        "GETREIDE" to Offset(241f, 64f),
        "WINDMUEHLE" to Offset(verarbeitungX, 64f),
        "MEHL" to Offset(erzeugnisX, 64f),
        "BAECKER" to Offset(metzgerX, 64f),
        "NAHRUNG" to Offset(nahrungX, 128.5f),

        "VIEHHOF" to Offset(70f, 193f),
        "FLEISCH" to Offset(241f, 150f),
        "WOLLE" to Offset(241f, 236f),
        "ANGLER" to Offset(verarbeitungX, 236f),
        "FISCH" to Offset(erzeugnisX, 236f),
        "METZGER" to Offset(metzgerX, 193f),

        "EISENMINE" to Offset(70f, 322f),
        "EISEN" to Offset(241f, 322f),
        "STAHLFABRIK" to Offset(verarbeitungX, 322f),
        "STAHL" to Offset(erzeugnisX, 322f),
        "KOHLEMINE" to Offset(70f, 408f),
        "KOHLE" to Offset(241f, 408f),

        "OELFOERDERUNG" to Offset(70f, 580f),
        "ROHOEL" to Offset(241f, 580f),
        "SYNTHETIK_RAFFINERIE" to Offset(verarbeitungX, 494f),
        "RAFFINERIE" to Offset(verarbeitungX, 580f),
        "SCHWEROEL" to Offset(erzeugnisX, 494f),
        "DIESEL" to Offset(erzeugnisX, 580f),

        "LEHMINE" to Offset(70f, 666f),
        "LEHM" to Offset(241f, 666f),
        "ZIEGELBRENNER" to Offset(verarbeitungX, 666f),
        "ZIEGEL" to Offset(erzeugnisX, 666f),

        "FOERSTER" to Offset(70f, 752f),
        "STAMM" to Offset(241f, 752f),
        "SCHREINER" to Offset(verarbeitungX, 752f),
        "BRETTER" to Offset(erzeugnisX, 752f),
        "ANLEIHE" to Offset(metzgerX, 752f),
        "GESCHAEFTSBANK" to Offset(nahrungX, 752f),
        "MARK" to Offset(standortX, 752f),

        "KRIEGSSCHIFF" to Offset(metzgerX, 494f),
        "PANZER" to Offset(metzgerX, 580f),
        "BAHNHOF" to Offset(standortX, 236f),
        "GROSSBAHNHOF" to Offset(standortX, 322f),
        "HAUPTBAHNHOF" to Offset(standortX, 408f),
        "HAFEN" to Offset(standortX, 494f),
        "GROSSHAFEN" to Offset(standortX, 580f),
        "LAGER" to Offset(nahrungX, 666f),
    )

    private val einheiten = KatalogBereich.WIRTSCHAFT.eintraege().map { KatalogZiel(KatalogBereich.WIRTSCHAFT, it) } +
        KatalogBereich.INFRASTRUKTUR.eintraege()
            .filter { BauteilTyp.valueOf(it.id).art == BauteilArt.VERWALTUNGSSTANDORT }
            .map { KatalogZiel(KatalogBereich.INFRASTRUKTUR, it) } +
        KatalogBereich.MILITAER.eintraege().filter { it.truppentyp != null }
            .map { KatalogZiel(KatalogBereich.MILITAER, it) }

    private val bank = einheiten.single { it.istGeschaeftsbank }
    private val ausgabe = bank.graph(KatalogGraphArt.WIRTSCHAFTSABLAUF, KatalogBankPhase.AUSGABE)
    private val anleihe = ausgabe.verbrauch.single()
    private val mark = ausgabe.ertrag.single()

    private fun knotenId(ziel: KatalogZiel) = when (val id = ziel.eintrag.id) {
        "BOHRINSEL", "BOHRTURM" -> "OELFOERDERUNG"
        else -> id
    }

    val knoten = (einheiten + rohstoffZiele.values + anleihe + mark).groupBy(::knotenId).mapValues { (id, ziele) ->
        // Anleihe und Mark haben keinen eigenen Artikel. Die Geschäftsbank erklärt beide.
        val modelle = ziele.map { WirtschaftsModell(it, if (it.eintrag.verlinkbar) it else bank) }
        WirtschaftsKnoten(id, plaetze.getValue(id), modelle)
    }

    val pfeile = buildList {
        val geschaeftsbank = knoten.getValue(bank.eintrag.id)
        add(WirtschaftsPfeil(knoten.getValue(anleihe.eintrag.id), geschaeftsbank, WirtschaftsFluss.EINSATZ, null))
        add(WirtschaftsPfeil(geschaeftsbank, knoten.getValue(mark.eintrag.id), WirtschaftsFluss.ERTRAG, null))
        for (ziel in einheiten) {
            val bauwerk = knoten.getValue(knotenId(ziel))
            for (gruppe in ziel.eintrag.rohstoffe) {
                val art = when (gruppe.art) {
                    KatalogRohstoffArt.BAU -> continue
                    KatalogRohstoffArt.FIX -> WirtschaftsFluss.VERSORGUNG
                    KatalogRohstoffArt.VARIABEL -> WirtschaftsFluss.EINSATZ
                    KatalogRohstoffArt.FIXER_ERTRAG, KatalogRohstoffArt.VARIABLER_ERTRAG -> WirtschaftsFluss.ERTRAG
                }
                for ((rohstoff, menge) in gruppe.mengen) {
                    val ware = knoten.getValue(rohstoff.name)
                    add(if (art == WirtschaftsFluss.ERTRAG) WirtschaftsPfeil(bauwerk, ware, art, menge)
                        else WirtschaftsPfeil(ware, bauwerk, art, menge))
                }
            }
        }
    }.distinct() // Beide Ölquellen liefern je ein Rohöl und teilen sich denselben Pfeil.

    // Die gleichen Verbrauchsdaten speisen Katalog, Warenkorbinhalt und Multiplikatoren.
    private val bedarf = pfeile.filter { it.art == WirtschaftsFluss.VERSORGUNG }.groupBy { it.nach }
    private fun korb(id: String, y: Float, muster: BauteilTyp): WirtschaftsKnoten {
        val waren = bedarf.getValue(knoten.getValue(muster.name)).map { it.von.modelle.single() }
            .sortedBy { listOf("NAHRUNG", "KOHLE", "SCHWEROEL").indexOf(it.id) }
        return WirtschaftsKnoten(id, Offset(1066f, y), waren, warenkorb = true)
    }
    val koerbe = listOf(
        korb("BAHNKORB", 322f, BauteilTyp.BAHNHOF),
        korb("HAFENKORB", 537f, BauteilTyp.HAFEN),
    )
    val alleKnoten = knoten + koerbe.associateBy { it.id }
    val versorgung = bedarf.map { (ziel, zutaten) ->
        val waren = zutaten.map { it.von.id }.toSet()
        val korb = koerbe.single { k -> k.modelle.map { it.id }.toSet() == waren }
        val anzahl = zutaten.map { requireNotNull(it.menge) }.distinct().single()
        WirtschaftsPfeil(korb, ziel, WirtschaftsFluss.VERSORGUNG, anzahl)
    }.groupBy { it.von }
    val metzgerEingang = Sammelpfeil(pfeile.filter { it.nach.id == BauteilTyp.METZGER.name })
    val raffinerieAusgang = Sammelpfeil(pfeile.filter {
        it.von.id == BauteilTyp.SYNTHETIK_RAFFINERIE.name || it.von.id == BauteilTyp.RAFFINERIE.name
    })
    val produktion = pfeile.filter {
        it.art != WirtschaftsFluss.VERSORGUNG && it !in metzgerEingang.wege && it !in raffinerieAusgang.wege
    }
    val nahrung = knoten.getValue(Rohstoff.NAHRUNG.name)
}

/** Maßstab und Mittelpunkt relativ zum Plan, unabhängig von Displaydichte und Fenstergröße. */
internal data class WirtschaftsAusschnitt(
    val zoom: Float = 1f,
    val mitte: Offset = WirtschaftsGraph.groesse.let { Offset(it.width / 2, it.height / 2) },
) {
    fun massstab(fenster: Size): Float = with(WirtschaftsGraph.groesse) {
        minOf(fenster.width / width, fenster.height / height) * zoom
    }

    fun planpunkt(fenster: Size, punkt: Offset): Offset =
        mitte + (punkt - Offset(fenster.width / 2, fenster.height / 2)) / massstab(fenster)

    fun bewegen(fenster: Size, anker: Offset, delta: Offset, faktor: Float): WirtschaftsAusschnitt {
        val neu = copy(zoom = (zoom * faktor).coerceIn(1f, 8f))
        val ziel = mitte + planpunkt(fenster, anker) - neu.planpunkt(fenster, anker + delta)
        val skala = neu.massstab(fenster)
        fun begrenzen(wert: Float, laenge: Float, sichtbar: Float): Float {
            val rand = minOf(laenge / 2, sichtbar / skala / 2)
            return wert.coerceIn(rand, laenge - rand)
        }
        return neu.copy(mitte = Offset(
            begrenzen(ziel.x, WirtschaftsGraph.groesse.width, fenster.width),
            begrenzen(ziel.y, WirtschaftsGraph.groesse.height, fenster.height),
        ))
    }
}
