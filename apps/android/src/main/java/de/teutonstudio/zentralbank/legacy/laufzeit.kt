/* LEGACY-ÜBERGANGSMODELLE: Keine neue Fachlogik hinzufügen; siehe docs/legacy-migration.md. */
package de.teutonstudio.zentralbank.datenbank

import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheUnterschriften
import java.util.EnumMap
import de.teutonstudio.zentralbank.fachlogik.modell.Spielkarte
import kotlin.collections.associateWith
import kotlin.collections.count
import kotlin.collections.forEach
import kotlin.collections.get
import kotlin.collections.orEmpty
import kotlin.collections.plus
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sign



private fun Spieler.baueCache(idx:Int,cache:List<Map<out Bauteil,Int>>): Map<Bauteil,Int> {
    if (idx == 0) return Bauteil.entries.associateWith { (gebaut.first()[it]?:0) + (kontrolle.first()[it]?:0) }
    val vorherigerStand = cache.getOrNull(idx-1) ?: emptyMap()
    val aktuellerBau = gebaut.getOrNull(idx) ?: emptyMap()
    val aktuelleKontrolle = kontrolle.getOrNull(idx) ?: emptyMap()
    return Bauteil.entries.associateWith {
        (vorherigerStand[it]?:0) + (aktuellerBau[it]?:0) + (aktuelleKontrolle.getOrDefault(it,0))
    }
}
private fun Handelsregister.baueCache(idx:Int,cache:List<EnumMap<Rohstoffe,Zahlungsmittel>>): EnumMap<Rohstoffe,Zahlungsmittel> {
    if (idx == 0) return Rohstoffe.associateWith { Zahlungsmittel() }
    val vorherigeMarktpreise = cache.getOrNull(idx-1) ?: emptyMap()
    // Ein Handel wird in seiner Runde bezahlt, bestimmt den Marktpreis aber erst
    // in der Folgerunde. So kann eine laufende Runde nachträglich erfasst werden,
    // ohne deren bereits geltende Preise rückwirkend zu verändern.
    val relevante = erhalteMarktpreisRelevante().getOrNull(idx - 1) ?: emptySet()
    val sortiert = relevante.groupBy { it.rohstoff }
    return Rohstoffe.associateWith {
        val menge = sortiert[it]
        if (menge == null || menge.count() == 0) vorherigeMarktpreise[it]!! else menge.summeGeld { h -> h.einzelpreis() } / menge.count()
    }
}

private fun Handelsregister.baueAussenhandelsbilanz(
    idx: Int,
    cache: List<EnumMap<Rohstoffe, Zahlungsmittel>>,
): EnumMap<Rohstoffe, Zahlungsmittel> {
    val vorherigeBilanz = cache.getOrNull(idx - 1).orEmpty()
    val neu = Rohstoffe.associateWith { rohstoff ->
        vorherigeBilanz[rohstoff] ?: Zahlungsmittel()
    }

    erhalteMarktpreisRelevante().getOrNull(idx).orEmpty().forEach { handel ->
        val differenz = when {
            handel.besitzer != Ausland && handel.erwerber == Ausland -> handel.betrag
            handel.besitzer == Ausland && handel.erwerber != Ausland -> -handel.betrag
            else -> Zahlungsmittel()
        }
        neu[handel.rohstoff] = neu.getValue(handel.rohstoff) + differenz
    }

    return neu
}

private fun Handelsregister.baueAussenhandelsmengenbilanz(
    idx: Int,
    cache: List<EnumMap<Rohstoffe, Int>>,
): EnumMap<Rohstoffe, Int> {
    val vorherigeBilanz = cache.getOrNull(idx - 1).orEmpty()
    val neu = Rohstoffe.associateWith { rohstoff ->
        vorherigeBilanz[rohstoff] ?: 0
    }

    erhalteMarktpreisRelevante().getOrNull(idx).orEmpty().forEach { handel ->
        val differenz = when {
            handel.besitzer != Ausland && handel.erwerber == Ausland -> handel.anzahl
            handel.besitzer == Ausland && handel.erwerber != Ausland -> -handel.anzahl
            else -> 0
        }
        neu[handel.rohstoff] = neu.getValue(handel.rohstoff) + differenz
    }

    return neu
}

private fun Handelsregister.baueLiquidität(idx:Int,liquidität:List<Map<JuristischePerson, Zahlungsmittel>>): Map<JuristischePerson, Zahlungsmittel> {
    val vorherigeLiquidität = liquidität.getOrNull(idx - 1) ?: emptyMap()
    val neu = bekannteSpieler().associateWith { spieler -> vorherigeLiquidität[spieler] ?: Zahlungsmittel() }.toMutableMap()
    jeHandelZurRunde(idx,{ neu.handelt(it) })
    // Zinsen und Rückkauf am Ende der Runde buchen
    erhalteRelevanteAnleihen(idx).forEachTriple { (emittiert,anleihe,handelsZuordnung) ->
        val besitzer = handelsZuordnung.gläubiger(idx)!!
        val fälligkeitsrunde = anleihe.faelligkeitsrunde(emittiert)

        if (anleihe.istStartguthaben()) {
            if (idx == emittiert) neu.zins(anleihe, besitzer)
        } else if (idx in (emittiert + 1) until fälligkeitsrunde) {
            neu.zins(anleihe, besitzer)
        } else if (idx == fälligkeitsrunde) {
            neu.tilgt(anleihe, besitzer)
        }
    }
    return neu
}

private data class Schuldenstand(
    val kapital: Map<JuristischePerson, Zahlungsmittel>,
    val zinsen: Map<JuristischePerson, Zahlungsmittel>,
)

private data class SchuldenProjektionsAenderung(
    val schuldiger: JuristischePerson,
    val kapital: Zahlungsmittel,
    val zinsAchsenabschnitt: Zahlungsmittel,
    val zinsJeRunde: Zahlungsmittel,
)

private fun Anleihe.istStartguthaben(): Boolean =
    sondervermögen == Zahlungsmittel() && unvermögen < Zahlungsmittel()

private fun Handelsregister.baueSchuldenstand(
    idx: Int,
    gläubigerFilter: JuristischePerson? = null,
): Schuldenstand {
    val kapital = bekannteSpieler().associateWith { Zahlungsmittel() }.toMutableMap()
    val zinsen = bekannteSpieler().associateWith { Zahlungsmittel() }.toMutableMap()

    erhalteRelevanteAnleihen(idx).forEachTriple { (emittiert, anleihe, handelsverlauf) ->
        if (anleihe.istStartguthaben()) return@forEachTriple
        if (
            gläubigerFilter != null &&
            handelsverlauf.gläubiger(idx) != gläubigerFilter
        ) {
            return@forEachTriple
        }

        val fälligkeitsrunde = anleihe.faelligkeitsrunde(emittiert)
        if (idx in emittiert until fälligkeitsrunde) {
            val schuldiger = anleihe.schuldiger
            kapital[schuldiger] = kapital.getValue(schuldiger) + anleihe.sondervermögen

            val verbleibendeZinsrunden = (fälligkeitsrunde - idx - 1).coerceAtLeast(0)
            zinsen[schuldiger] = zinsen.getValue(schuldiger) +
                    anleihe.unvermögen * verbleibendeZinsrunden
        }
    }
    return Schuldenstand(kapital = kapital, zinsen = zinsen)
}
private fun Kriegsregister.baueCache(idx: Int ,cache: List<Map<String, KonfliktStatus>>): Map<String, KonfliktStatus> {
    val status = cache.getOrNull(idx - 1).orEmpty().mapValues { (spieler, alterStatus) ->
        VeraenderbarerKonfliktStatus(
            krieg = alterStatus.krieg.toMutableSet(),
            waffenstillstand = alterStatus.waffenstillstand.toMutableSet(),
            frieden = alterStatus.frieden.toMutableSet()
        )
    }.toMutableMap()

    fun statusVon(spieler: String): VeraenderbarerKonfliktStatus {
        return status.getOrPut(spieler) { VeraenderbarerKonfliktStatus() }
    }

    fun setzeBeziehung(
        spielerA: String,
        spielerB: String,
        vertragsart: Vertragsart
    ) {
        if (spielerA == spielerB) return

        val statusA = statusVon(spielerA)
        val statusB = statusVon(spielerB)

        when (vertragsart) {
            Vertragsart.KRIEGSERKLÄRUNG -> {
                statusA.krieg.add(spielerB)
                statusA.waffenstillstand.remove(spielerB)
                statusA.frieden.remove(spielerB)

                statusB.krieg.add(spielerA)
                statusB.waffenstillstand.remove(spielerA)
                statusB.frieden.remove(spielerA)
            }

            Vertragsart.WAFFENSTILLSTAND -> {
                statusA.krieg.remove(spielerB)
                statusA.waffenstillstand.add(spielerB)
                statusA.frieden.remove(spielerB)

                statusB.krieg.remove(spielerA)
                statusB.waffenstillstand.add(spielerA)
                statusB.frieden.remove(spielerA)
            }

            Vertragsart.FRIEDENSERKLÄRUNG -> {
                statusA.krieg.remove(spielerB)
                statusA.waffenstillstand.remove(spielerB)
                statusA.frieden.add(spielerB)

                statusB.krieg.remove(spielerA)
                statusB.waffenstillstand.remove(spielerA)
                statusB.frieden.add(spielerA)
            }
        }
    }

    jeKonfliktZurRunde(idx) { vertrag ->
        val anbieter = vertrag.vertragsanbieter
        val annehmer = vertrag.vertragsannehmer

        // Alle Beteiligten als "bekannte Spieler" registrieren
        (anbieter + annehmer).forEach { statusVon(it) }

        // Beziehungen nur zwischen den beiden Vertragsseiten setzen
        for (a in anbieter) {
            for (b in annehmer) {
                setzeBeziehung(a, b, vertrag.vertragsart)
            }
        }
    }

    return status.mapValues { (spieler, wert) -> wert.zuKonfliktStatus() }
}

const val prozentpunkt = 100

data class SpielZeitpunkt(
    val runde: Int,
    val aktiverSpielerIndex: Int,
    val spielerAnzahl: Int,
) {
    init {
        require(runde >= 0) { "Die Runde darf nicht negativ sein." }
        require(spielerAnzahl > 0) { "Ein Spiel benötigt mindestens einen Spieler." }
        require(aktiverSpielerIndex in 0 until spielerAnzahl) {
            "Der aktive Spieler muss Teil der Spielerreihenfolge sein."
        }
    }

    val prognoseAbX: Double
        get() = xNachZug(runde, aktiverSpielerIndex)

    fun xNachZug(spielerIndex: Int): Double {
        return xNachZug(runde, spielerIndex)
    }

    fun xNachZug(runde: Int, spielerIndex: Int): Double {
        require(runde >= 0) { "Die Runde darf nicht negativ sein." }
        require(spielerIndex in 0 until spielerAnzahl) {
            "Der Spieler muss Teil der Spielerreihenfolge sein."
        }
        if (runde == 0) return 0.0
        // Vico unterstützt X-Werte mit höchstens vier Nachkommastellen. Bruchteile
        // einer Runde (insbesondere Siebtel) würden diese Grenze überschreiten.
        // Deshalb bildet die Diagrammachse jede Runde auf `spielerAnzahl` ganzzahlige
        // Schritte ab; die Achsenbeschriftung rechnet diese Schritte wieder in Runden um.
        return ((runde - 1) * spielerAnzahl + spielerIndex + 1).toDouble()
    }
}

enum class AnleiheStatus {
    GEZAHLT,
    FAELLIG,
    OFFEN,
}

open class Spiel(
    private val runden: MutableList<Runde>,
    private val spieler: List<Spieler>, // Zu beginn des Spiels definiert
    warenkorb: Map<Rohstoffe, Int> = Rohstoffe.entries.associateWith { 1 }, // Bei Spielgründung definiert
    internal val inflationsziel: Triple<Float,Float,Float>, // Zielwert, ein schritt, zwei schritte
    private val handel: Handelsregister, // Handelsdaten während des Spiels
    private val konflikt: Kriegsregister,
    val karte: Spielkarte? = null,
    val startRohstoffe: Map<String, Map<Rohstoffe, Int>> = emptyMap(),
    val inflationsRunden: Int = 5,
) {
    /** Unveränderliche Ansicht für die historischen Fachdiagramme. */
    val rundenListe: List<Runde>
        get() = runden.toList()
    init {
        require(startRohstoffe.keys.all { name -> spieler.any { it.name == name } }) {
            "Startrohstoffe dürfen nur Spielern des Spiels zugeordnet werden."
        }
        require(startRohstoffe.values.all { mengen -> mengen.values.all { it >= 0 } }) {
            "Startrohstoffmengen dürfen nicht negativ sein."
        }
    }

    private var aktiverSpielerName: String? = spieler.firstOrNull()?.name

    public val preisinflationswarenkorb: Map<Rohstoffe, Int> =
        warenkorb.filterValues { menge -> menge > 0 }.toMap()
    public var warenkorb: Map<Rohstoffe, Int> = preisinflationswarenkorb
        private set

    constructor(
        leitzinssatz: Float,
        spieler: Map<Spieler,Zahlungsmittel>,
        warenkorb: Map<Rohstoffe, Int>,
        inflationsziel: Float,
        normaleAbweichung: Float,
        starkeAbweichung: Float,
        karte: Spielkarte? = null,
        startRohstoffe: Map<String, Map<Rohstoffe, Int>> = emptyMap(),
        inflationsRunden: Int = 5,
    ): this(
        mutableListOf(Runde(0,leitzinssatz)),
        spieler.keys.toList(), warenkorb, (inflationsziel to normaleAbweichung to starkeAbweichung).toTriple(),
        Handelsregister(spieler.map { (spieler,guthaben) ->
            Anleihenhandel(spieler, Geschäftsbank,Anleihe(spieler, Zahlungsmittel(),-guthaben,1),Zahlungsmittel())
        }.toSet()), Kriegsregister(), karte, startRohstoffe, inflationsRunden,
    )

/*    constructor(daten:SpielDaten): this(
        TODO()
    )*/

    public val spielerStringListe = spieler.map { it.name }
    public val spielerListe = spieler.map { it }
    public val aktuellerSpielerIndex: Int
        get() = spieler.indexOfFirst { eintrag -> eintrag.name == aktiverSpielerName }
            .takeIf { index -> index >= 0 }
            ?: 0
    public val aktuellerZeitpunkt: SpielZeitpunkt
        get() = SpielZeitpunkt(
            runde = (aktuelleRunde - 1).coerceAtLeast(0),
            aktiverSpielerIndex = aktuellerSpielerIndex,
            spielerAnzahl = spieler.size.coerceAtLeast(1),
        )

    fun aktualisiereAktivenSpieler(spielerName: String?) {
        aktiverSpielerName = spielerName
            ?.takeIf { name -> spieler.any { eintrag -> eintrag.name == name } }
            ?: spieler.firstOrNull()?.name
    }

    fun spielerIndex(spielerName: String): Int =
        spieler.indexOfFirst { eintrag -> eintrag.name == spielerName }
            .takeIf { index -> index >= 0 }
            ?: spieler.size

    fun erhalteAnleiheStatus(
        anleihe: AnleiheAnzeige,
        runde: Int = (aktuelleRunde - 1).coerceAtLeast(0),
    ): AnleiheStatus = erhalteZuggebundenenStatus(
        ereignisRunde = anleihe.faelligkeit,
        spielerName = anleihe.schuldiger.name,
        betrachteteRunde = runde,
    )

    fun erhalteZuggebundenenStatus(
        ereignisRunde: Int,
        spielerName: String,
        betrachteteRunde: Int = (aktuelleRunde - 1).coerceAtLeast(0),
    ): AnleiheStatus {
        if (ereignisRunde < betrachteteRunde) return AnleiheStatus.GEZAHLT
        if (ereignisRunde > betrachteteRunde) return AnleiheStatus.OFFEN

        val laufendeRunde = (aktuelleRunde - 1).coerceAtLeast(0)
        if (betrachteteRunde != laufendeRunde) return AnleiheStatus.FAELLIG

        return when (spielerIndex(spielerName).compareTo(aktuellerSpielerIndex)) {
            -1 -> AnleiheStatus.GEZAHLT
            0 -> AnleiheStatus.FAELLIG
            else -> AnleiheStatus.OFFEN
        }
    }
    public val spielerMarktwert: List<Map<Spieler, Zahlungsmittel>> get() = List(aktuelleRunde) { idx ->
        val bewertungspreise = erhalteBauwerkBewertungspreiseZurRunde(idx)
        spielerListe.associateWith { spieler ->
            spieler.erhalteBauSaldoZurRunde(idx).zuKosten() * bewertungspreise
        }
    }

    private fun projizierteSchuldenstaende(
        gläubigerFilter: JuristischePerson? = null,
    ): List<Schuldenstand> {
        val bestehendeAnleihen = anleihen
        val letzteRunde = maxOf(
            aktuelleRunde - 1,
            bestehendeAnleihen.maxOfOrNull { anleihe -> anleihe.faelligkeit }
                ?: aktuelleRunde - 1,
        )
        if (aktuelleRunde > letzteRunde) return emptyList()

        val aenderungen = mutableMapOf<Int, MutableList<SchuldenProjektionsAenderung>>()
        for (anleihe in bestehendeAnleihen) {
            if (gläubigerFilter != null && anleihe.aktuellerBesitzer != gläubigerFilter) continue
            val ersteRunde = maxOf(aktuelleRunde, anleihe.emittiert)
            val faelligkeit = anleihe.faelligkeit
            if (ersteRunde >= faelligkeit) continue
            // Restzinsen(r) = Kupon * (Fälligkeit - 1) - Kupon * r.
            // Zwischen Start und Fälligkeit verändern sich daher nur die Summen
            // der Kupons; jede Anleihe wird genau an diesen beiden Terminen erfasst.
            val abschnitt = anleihe.unvermoegen * (faelligkeit - 1)
            aenderungen.getOrPut(ersteRunde) { ArrayList() } += SchuldenProjektionsAenderung(
                anleihe.schuldiger, anleihe.sondervermoegen, abschnitt, anleihe.unvermoegen)
            aenderungen.getOrPut(faelligkeit) { ArrayList() } += SchuldenProjektionsAenderung(
                anleihe.schuldiger, -anleihe.sondervermoegen, -abschnitt, -anleihe.unvermoegen)
        }
        val kapital = spielerListe.associate { (it as JuristischePerson) to Zahlungsmittel() }.toMutableMap()
        val abschnitte = kapital.toMutableMap()
        val kupons = kapital.toMutableMap()
        return (aktuelleRunde..letzteRunde).map { runde ->
            aenderungen[runde].orEmpty().forEach { aenderung ->
                val schuldiger = aenderung.schuldiger
                kapital[schuldiger] = kapital.getOrDefault(schuldiger, Zahlungsmittel()) + aenderung.kapital
                abschnitte[schuldiger] = abschnitte.getOrDefault(schuldiger, Zahlungsmittel()) + aenderung.zinsAchsenabschnitt
                kupons[schuldiger] = kupons.getOrDefault(schuldiger, Zahlungsmittel()) + aenderung.zinsJeRunde
            }
            Schuldenstand(kapital = kapital.toMap(), zinsen = kapital.keys.associateWith { schuldiger ->
                abschnitte.getValue(schuldiger) - kupons.getValue(schuldiger) * runde
            })
        }
    }

    public val spielerSaldo: List<Map<Spieler, Zahlungsmittel>> get() = List(aktuelleRunde) { idx -> spielerListe.associateWith { handel.erhalteSpielerSaldoZurRunde(idx,it) } }
    public val spielerSchulden: List<Map<Spieler, Zahlungsmittel>> get() = List(aktuelleRunde) { idx -> spielerListe.associateWith { handel.erhalteSpielerSchuldenZurRunde(idx,it) } }
    public val spielerZinsschulden: List<Map<Spieler, Zahlungsmittel>> get() = List(aktuelleRunde) { idx -> spielerListe.associateWith { handel.erhalteSpielerZinsschuldenZurRunde(idx,it) } }
    public val spielerKombinierteSchulden: List<Map<Spieler, Zahlungsmittel>> get() = List(aktuelleRunde) { idx -> spielerListe.associateWith { handel.erhalteSpielerKombinierteSchuldenZurRunde(idx,it) } }
    public val letzteSchuldenProjektionsrunde: Int get() = maxOf(
        aktuelleRunde - 1,
        anleihen.maxOfOrNull { anleihe -> anleihe.faelligkeit } ?: aktuelleRunde - 1,
    )
    public val schuldenProjektionsrunden: List<Int> get() =
        (0..letzteSchuldenProjektionsrunde).toList()
    public val spielerSchuldenMitProjektion: List<Map<Spieler, Zahlungsmittel>> get() =
        spielerSchulden + projizierteSchuldenstaende().map { schuldenstand ->
            spielerListe.associateWith { spieler ->
                schuldenstand.kapital.getOrDefault(spieler, Zahlungsmittel())
            }
        }
    public val spielerZinsschuldenMitProjektion: List<Map<Spieler, Zahlungsmittel>> get() =
        spielerZinsschulden + projizierteSchuldenstaende().map { schuldenstand ->
            spielerListe.associateWith { spieler ->
                schuldenstand.zinsen.getOrDefault(spieler, Zahlungsmittel())
            }
        }
    public val spielerKombinierteSchuldenMitProjektion: List<Map<Spieler, Zahlungsmittel>> get() =
        spielerKombinierteSchulden + projizierteSchuldenstaende().map { schuldenstand ->
            spielerListe.associateWith { spieler ->
                schuldenstand.kapital.getOrDefault(spieler, Zahlungsmittel()) +
                    schuldenstand.zinsen.getOrDefault(spieler, Zahlungsmittel())
            }
        }
    public val spielerKombinierteBankschuldenMitProjektion: List<Map<Spieler, Zahlungsmittel>>
        get() = (
            List(aktuelleRunde) { runde ->
                handel.baueSchuldenstand(runde, Geschäftsbank)
            } + projizierteSchuldenstaende(Geschäftsbank)
        ).map { schuldenstand ->
            spielerListe.associateWith { spieler ->
                schuldenstand.kapital.getOrDefault(spieler, Zahlungsmittel()) +
                    schuldenstand.zinsen.getOrDefault(spieler, Zahlungsmittel())
            }
        }
    public val spielerBarvermögen: List<Zahlungsmittel> get() =
        spielerSaldo.map { runde -> runde.values.summeGeld { it } }
    public val globalesBarvermögen: List<Zahlungsmittel> get() {
        val barvermögenOhneAusland = spielerBarvermögen
        return List(aktuelleRunde) { runde ->
            barvermögenOhneAusland[runde] +
                handel.erhalteSaldoZurRunde(runde).getOrDefault(Ausland, Zahlungsmittel())
        }
    }
    public val globaleSchulden: List<Zahlungsmittel> get() = spielerSchulden.map { runde -> runde.values.summeGeld { it } }
    public val globaleZinsschulden: List<Zahlungsmittel> get() = spielerZinsschulden.map { runde -> runde.values.summeGeld { it } }
    public val globaleKombinierteSchulden: List<Zahlungsmittel> get() = spielerKombinierteSchulden.map { runde -> runde.values.summeGeld { it } }
    public val globaleKombinierteSchuldenMitProjektion: List<Zahlungsmittel> get() =
        spielerKombinierteSchuldenMitProjektion.map { runde ->
            runde.values.summeGeld { schulden -> schulden }
        }
    private fun bankZinsgewinneBis(letzteRunde: Int): List<Zahlungsmittel> {
        val kuponAenderungen = mutableMapOf<Int, Zahlungsmittel>()
        for (anleihe in anleihen) {
            val handel = anleihe.handelsverlauf.entries.sortedBy { it.key }
            handel.forEachIndexed { index, buchung ->
                if (buchung.value.erwerber != Geschäftsbank) return@forEachIndexed
                val ersteZinsrunde = maxOf(anleihe.emittiert + 1, buchung.key)
                val letzteZinsrunde = minOf(anleihe.faelligkeit - 1, letzteRunde,
                    handel.getOrNull(index + 1)?.key?.minus(1) ?: letzteRunde)
                if (ersteZinsrunde > letzteZinsrunde) return@forEachIndexed
                kuponAenderungen[ersteZinsrunde] = kuponAenderungen.getOrDefault(ersteZinsrunde, Zahlungsmittel()) + anleihe.unvermoegen
                kuponAenderungen[letzteZinsrunde + 1] = kuponAenderungen.getOrDefault(letzteZinsrunde + 1, Zahlungsmittel()) - anleihe.unvermoegen
            }
        }
        var kupon = Zahlungsmittel()
        var konto = Zahlungsmittel()
        return List(letzteRunde + 1) { runde ->
            kupon += kuponAenderungen.getOrDefault(runde, Zahlungsmittel())
            konto += kupon
            konto
        }
    }

    public val bankZinsgewinne: List<Zahlungsmittel> get() =
        bankZinsgewinneBis(aktuelleRunde - 1)
    public val bankZinsgewinneMitProjektion: List<Zahlungsmittel> get() =
        bankZinsgewinneBis(letzteSchuldenProjektionsrunde)
    public val aussenhandelsbilanzNachRohstoff: List<EnumMap<Rohstoffe, Zahlungsmittel>> get() =
        List(aktuelleRunde) { runde -> handel.erhalteAussenhandelsbilanzZurRunde(runde) }
    public val aussenhandelsbilanzGesamt: List<Zahlungsmittel> get() =
        aussenhandelsbilanzNachRohstoff.map { runde -> runde.values.summeGeld { it } }
    public val aussenhandelsbilanzStueckNachRohstoff: List<EnumMap<Rohstoffe, Int>> get() =
        List(aktuelleRunde) { runde -> handel.erhalteAussenhandelsmengenbilanzZurRunde(runde) }
    public val aussenhandelsbilanzStueckGesamt: List<Int> get() =
        aussenhandelsbilanzStueckNachRohstoff.map { runde -> runde.values.sum() }
    public val aktuellerLeitzinssatz: Float get() = runden.last().leitzinssatz
    public val nächsterZinssatz: Float get() =
        aktuellerLeitzinssatz +
            (erhalteNaechstePreisinflation()?.let(::erhalteZinssatzSchritte) ?: 0f)
    public val emittierteAnleihen: List<Set<Anleihe>> get() {
        val emissionen = handel.erhalteEmittierteAnleihen()
        return List(aktuelleRunde) { emissionen[it].filter { a -> a.sondervermögen != Zahlungsmittel() }.toSet() }
    }
    public val anleihen: Set<AnleiheAnzeige> get() = handel.erhalteAnleihenAnzeigen(aktuelleRunde)
    public val aktuelleMarktpreise: EnumMap<Rohstoffe, Zahlungsmittel> get() = handel.erhalteMarktpreisZurRunde(aktuelleRunde-1)
    public val marktpreise: List<EnumMap<Rohstoffe, Zahlungsmittel>> get() = List(aktuelleRunde) { handel.erhalteMarktpreisZurRunde(it) }
    public val bauwerkMarktpreise: List<Map<Bauteil, Zahlungsmittel>> get() = List(aktuelleRunde) { runde ->
        val bewertungspreise = erhalteBauwerkBewertungspreiseZurRunde(runde)
        Bauteil.entries.associateWith { bauteil -> bauteil.zuPreis(bewertungspreise) }
    }
    public val aktuelleBauwerkBewertungspreise: EnumMap<Rohstoffe, Zahlungsmittel> get() =
        erhalteBauwerkBewertungspreiseZurRunde(aktuelleRunde - 1)
    public val aktuelleRunde: Int get() = runden.size

    private fun erhalteBauwerkBewertungspreiseZurRunde(
        runde: Int,
    ): EnumMap<Rohstoffe, Zahlungsmittel> = if (runde > 0) {
        handel.erhalteMarktpreisZurRunde(runde - 1)
    } else {
        Rohstoffe.associateWith { Zahlungsmittel() }
    }

    fun aktualisiereWarenkorb(neuerWarenkorb: Map<Rohstoffe, Int>) {
        require(neuerWarenkorb.values.all { menge -> menge >= 0 }) {
            "Warenkorbmengen dürfen nicht negativ sein."
        }
        val normalisiert = neuerWarenkorb.filterValues { menge -> menge > 0 }.toMap()
        if (warenkorb == normalisiert) return
        warenkorb = normalisiert
    }

    fun fuegeHandelZurAktuellenRundeHinzu(neuerHandel: Handel) {
        val bestehendeAnleihe = (neuerHandel as? Anleihenhandel)?.let { handel ->
            anleihen.firstOrNull { anzeige -> anzeige.anleihe === handel.anleihe }
        }
        require(neuerHandel.besitzer != neuerHandel.erwerber) {
            "Verkäufer und Erwerber müssen verschieden sein."
        }
        require(neuerHandel.erhalteBetrag() > Zahlungsmittel()) {
            "Der Handelspreis muss größer als 0 sein."
        }
        when (neuerHandel) {
            is RohstoffHandel -> {
                require(
                    neuerHandel.besitzer != Geschäftsbank &&
                        neuerHandel.erwerber != Geschäftsbank
                ) {
                    "Die Geschäftsbank kann keine Rohstoffe kaufen oder verkaufen."
                }
                require(neuerHandel.anzahl > 0) {
                    "Die gehandelte Menge muss größer als 0 sein."
                }
            }
            is Anleihenhandel -> {
                require(neuerHandel.besitzer != Ausland && neuerHandel.erwerber != Ausland) {
                    "Das Ausland kann keine Anleihen kaufen oder verkaufen."
                }
                require(neuerHandel.anleihe.schuldiger in spielerListe) {
                    "Nur ein Spieler kann eine Anleihe emittieren."
                }
                require(neuerHandel.anleihe.sondervermögen > Zahlungsmittel()) {
                    "Der Nennwert muss größer als 0 sein."
                }
                require(neuerHandel.anleihe.unvermögen >= Zahlungsmittel()) {
                    "Der Zins darf nicht negativ sein."
                }
                require(neuerHandel.anleihe.laufzeit > 0) {
                    "Die Laufzeit muss größer als 0 sein."
                }
                if (bestehendeAnleihe == null) {
                    require(neuerHandel.besitzer == neuerHandel.anleihe.schuldiger) {
                        "Eine neue Anleihe muss vom aktiven Emittenten ausgegeben werden."
                    }
                } else {
                    require(erhalteAnleiheStatus(bestehendeAnleihe) == AnleiheStatus.OFFEN) {
                        "Eine fällige Anleihe kann nicht mehr gehandelt werden."
                    }
                    require(neuerHandel.besitzer == bestehendeAnleihe.aktuellerBesitzer) {
                        "Nur der aktuelle Besitzer kann diese Anleihe verkaufen."
                    }
                    require((aktuelleRunde - 1) !in bestehendeAnleihe.handelsverlauf) {
                        "Diese Anleihe wurde in der laufenden Runde bereits gehandelt."
                    }
                }
            }
        }

        handel.fuegeHandelZurAktuellenRundeHinzu(neuerHandel)
    }

    fun erhalteHandelsverlauf(person: JuristischePerson): List<SpielerHandelseintrag> =
        handel.erhalteHandelsverlauf(person)

    fun erhalteRohstoffHandelsstueckDifferenz(
        person: JuristischePerson,
    ): List<Map<Rohstoffe, Int>> = erhalteRohstoffHandelsdifferenz(
        person = person,
        wert = RohstoffHandel::anzahl,
    )

    fun erhalteRohstoffHandelsmarkDifferenz(
        person: JuristischePerson,
    ): List<Map<Rohstoffe, Int>> = erhalteRohstoffHandelsdifferenz(
        person = person,
        wert = { handel -> handel.betrag.toIntOderNull() ?: 0 },
    )

    private fun erhalteRohstoffHandelsdifferenz(
        person: JuristischePerson,
        wert: (RohstoffHandel) -> Int,
    ): List<Map<Rohstoffe, Int>> {
        val handelNachRunde = erhalteHandelsverlauf(person)
            .mapNotNull { eintrag ->
                (eintrag.handel as? RohstoffHandel)?.let { handel -> eintrag.runde to handel }
            }
            .groupBy({ (runde, _) -> runde }, { (_, handel) -> handel })
        val kumuliert = Rohstoffe.entries.associateWith { 0 }.toMutableMap()

        return List(aktuelleRunde) { runde ->
            handelNachRunde[runde].orEmpty().forEach { handel ->
                val differenz = when (person) {
                    handel.besitzer -> wert(handel)
                    handel.erwerber -> -wert(handel)
                    else -> 0
                }
                kumuliert[handel.rohstoff] = kumuliert.getValue(handel.rohstoff) + differenz
            }
            kumuliert.toMap()
        }
    }

    fun erhalteSpielerAblauf(spieler: Spieler): List<SpielerAblaufEintrag> {
        val anleihenNachObjekt = anleihen.associateBy { anzeige -> anzeige.anleihe }
        val handelsZeilen = erhalteHandelsverlauf(spieler).mapNotNull { eintrag ->
            val handel = eintrag.handel
            val partner = if (handel.besitzer.name == spieler.name) {
                handel.erwerber
            } else {
                handel.besitzer
            }
            when (handel) {
                is RohstoffHandel -> SpielerAblaufEintrag(
                    runde = eintrag.runde,
                    art = SpielerAblaufArt.ROHSTOFFHANDEL,
                    spieler = spieler.name,
                    geschaeftspartner = partner.name,
                    anzahl = handel.anzahl,
                    rohstoffOderVorgang = handel.rohstoff.str,
                    preis = eintrag.saldo,
                    zugPosition = spielerIndex(
                        (handel.besitzer as? Spieler)?.name
                            ?: (handel.erwerber as? Spieler)?.name.orEmpty()
                    ),
                )
                is Anleihenhandel -> {
                    val anzeige = anleihenNachObjekt[handel.anleihe]
                    val istEmission = eintrag.istEinnahme && eintrag.runde == anzeige?.emittiert
                    SpielerAblaufEintrag(
                        runde = eintrag.runde,
                        art = when {
                            istEmission -> SpielerAblaufArt.ANLEIHE_EMITTIERT
                            eintrag.istEinnahme -> SpielerAblaufArt.ANLEIHE_VERKAUFT
                            else -> SpielerAblaufArt.ANLEIHE_ERWORBEN
                        },
                        spieler = spieler.name,
                        geschaeftspartner = partner.name,
                        anzahl = 1,
                        rohstoffOderVorgang = when {
                            istEmission -> "Anleihe emittiert"
                            eintrag.istEinnahme -> "Anleihe verkauft"
                            else -> "Anleihe erworben"
                        },
                        preis = eintrag.saldo,
                        zugPosition = spielerIndex(
                            if (handel.erwerber == handel.anleihe.schuldiger) {
                                handel.erwerber.name
                            } else {
                                handel.besitzer.name
                            }
                        ),
                        anleihenAnzeigeZusatz = anzeige?.takeIf { istEmission }?.let { emission ->
                            "${emission.laufzeit} " +
                                if (emission.laufzeit == 1) {
                                    "Runde je ${emission.unvermoegen.zuMark()}"
                                } else {
                                    "Runden je ${emission.unvermoegen.zuMark()}"
                                }
                        },
                        erwarteteAnleihenRenditeProzent = if (istEmission) {
                            null
                        } else {
                            anzeige?.erwarteteRenditeProzent(
                                handelsrunde = eintrag.runde,
                                handelspreis = handel.preis,
                                istVerkauf = eintrag.istEinnahme,
                            )
                        },
                    )
                }
                else -> null
            }
        }
        val letzteZahlungsrunde = aktuellerZeitpunkt.runde
        val anleihenZahlungsZeilen = anleihen.flatMap { anleihe ->
            // Der Spielerablauf enthält nur bezahlte Vorgänge. Die laufende Runde
            // muss wegen der Spielerzugfolge weiterhin auf GEZAHLT geprüft werden.
            anleihe.erhalteAblauf(bisRunde = letzteZahlungsrunde)
                .mapNotNull { eintrag ->
                    if (
                        erhalteZuggebundenenStatus(
                            ereignisRunde = eintrag.runde,
                            spielerName = anleihe.schuldiger.name,
                        ) != AnleiheStatus.GEZAHLT
                    ) {
                        return@mapNotNull null
                    }
                    val istEmpfaenger = eintrag.an.name == spieler.name
                    val istZahler = eintrag.von.name == spieler.name
                    if (!istEmpfaenger && !istZahler) return@mapNotNull null

                    when (eintrag.art) {
                        AnleiheAblaufArt.ZINS -> SpielerAblaufEintrag(
                            runde = eintrag.runde,
                            art = SpielerAblaufArt.ZINSZAHLUNG,
                            spieler = spieler.name,
                            geschaeftspartner = if (istEmpfaenger) {
                                eintrag.von.name
                            } else {
                                eintrag.an.name
                            },
                            anzahl = null,
                            rohstoffOderVorgang = "Zinszahlung " +
                                "(${eintrag.runde - anleihe.emittiert} von ${anleihe.laufzeit})",
                            preis = if (istEmpfaenger) eintrag.betrag else -eintrag.betrag,
                            zugPosition = spielerIndex(eintrag.von.name),
                        )
                        AnleiheAblaufArt.RUECKKAUF -> SpielerAblaufEintrag(
                            runde = eintrag.runde,
                            art = if (istEmpfaenger) {
                                SpielerAblaufArt.RUECKKAUF_ERHALTEN
                            } else {
                                SpielerAblaufArt.ANLEIHE_AUSGELOEST
                            },
                            spieler = spieler.name,
                            geschaeftspartner = if (istEmpfaenger) {
                                eintrag.von.name
                            } else {
                                eintrag.an.name
                            },
                            anzahl = null,
                            rohstoffOderVorgang = if (istEmpfaenger) {
                                "Rückkauf erhalten"
                            } else {
                                "Anleihe ausgelöst (Rückkauf)"
                            },
                            preis = if (istEmpfaenger) eintrag.betrag else -eintrag.betrag,
                            zugPosition = spielerIndex(eintrag.von.name),
                        )
                        AnleiheAblaufArt.EMISSION,
                        AnleiheAblaufArt.HANDEL -> null
                    }
                }
        }
        return (handelsZeilen + anleihenZahlungsZeilen).sortedWith(
            compareBy<SpielerAblaufEintrag> { eintrag -> eintrag.runde }
                .thenBy { eintrag -> eintrag.zugPosition }
                .thenByDescending { eintrag -> eintrag.art.reihenfolge }
        )
    }

    private fun erhaltePreisWarenkorb(
        marktpreise: Map<Rohstoffe, Zahlungsmittel>,
    ): Zahlungsmittel = preisinflationswarenkorb.entries.summeGeld { (rohstoff, menge) ->
        marktpreise.getOrDefault(rohstoff, Zahlungsmittel()) * menge
    }

    private fun erhalteNaechstePreisinflation(): Float? {
        if (aktuelleRunde <= 1) return null
        val vorher = erhaltePreisWarenkorb(aktuelleMarktpreise)
        if (vorher == Zahlungsmittel()) return null
        val nachher = erhaltePreisWarenkorb(handel.erhalteNaechstenMarktpreis())
        return prozentpunkt * nachher.erhaltePreisinflation(vorher)
    }

    private fun erhalteZinssatzSchritte(preisinflation: Float): Float {
        val inflationsAbweichung = preisinflation - inflationsziel.first
        if (abs(inflationsAbweichung) < inflationsziel.second) return 0f
        if (abs(inflationsAbweichung) < inflationsziel.third) return sign(inflationsAbweichung)
        return sign(inflationsAbweichung) * 2
    }

    public fun leitzinssatz(runde: Int): Float? = runden.find { it.index == runde }?.leitzinssatz

    public fun neueRundenDatenDefinieren(
        spielerDaten: Map<Spieler,Pair<Map<Bauteil,Int>,Map<Wirtschaftsregionen,Int>>>,
        handelDaten: Set<Handel>,
        konfliktDaten: Set<Vertrag>,
        leitzinssatz: Float = nächsterZinssatz,
    ) {
        runden.add(Runde(runden.size, leitzinssatz))
        spieler.forEach {
            val daten = spielerDaten[it]?: (emptyMap<Bauteil,Int>() to emptyMap<Wirtschaftsregionen,Int>())
            it.neueRundenDatenDefinieren(daten.first,daten.second)
        }
        handel.neueRundenDatenDefinieren(handelDaten)
        konflikt.neueRundenDatenDefinieren(konfliktDaten)
    }

    fun beginneNaechsteRunde(leitzinssatz: Float = nächsterZinssatz) {
        neueRundenDatenDefinieren(
            spielerDaten = emptyMap(),
            handelDaten = emptySet(),
            konfliktDaten = emptySet(),
            leitzinssatz = leitzinssatz,
        )
    }

    fun zuSpeicherDaten(): Pair<SpielDaten,List<SpeicherDaten>> {
        val spielerDaten = spieler.map { it.zuSpeicherDaten() }
        val daten = SpielDaten(warenkorb,spieler,inflationsziel)
        val rundenDaten = runden.map { it.zuSpeicherDaten() }
        val bauDaten = spieler.flatMap { it.zuSpeicherBauDaten(rundenDaten,spielerDaten.find { d -> it.name == d.spielerName }!!) }
        val kontrollDaten = spieler.flatMap { it.zuSpeicherKontrollDaten(rundenDaten,spielerDaten.find { d -> it.name == d.spielerName }!!) }
        val handelsDaten = handel.zuSpeicherHandelDaten(rundenDaten)
        val anleiheDaten = handel.zuSpeicherAnleihenDaten(rundenDaten)
        val vertragsDaten = konflikt.zuSpeicherDaten(rundenDaten)
        val speicherListe = emptySequence<SpeicherDaten>().plus(rundenDaten).plus(spielerDaten).plus(bauDaten).plus(kontrollDaten).plus(handelsDaten).plus(anleiheDaten).plus(vertragsDaten).toList()
        return daten to speicherListe
    }
}

data class Runde(
    val index: Int,
    val leitzinssatz: Float,
) {
    fun zuSpeicherDaten(): RundeDaten = RundeDaten(index,leitzinssatz)
}

sealed interface JuristischePerson{
    val name: String
}

// ASCII im JVM-Klassennamen: Gradle muss die .class-Datei auch unter LC_ALL=C lesen können.
data object Geschaeftsbank: JuristischePerson {
    override val name: String = "Geschäftsbank"
    override fun toString(): String = name
}

// Bestehende Kotlin-Aufrufstellen und die sichtbare Bezeichnung bleiben kompatibel.
typealias Geschäftsbank = Geschaeftsbank

data object Ausland: JuristischePerson {
    override val name: String = "Ausland"
}

class Spieler(
    override val name: String,
    public val gebaut: MutableList<Map<out Bauteil,Int>>, // index=runde, zuordnung=was gebaut/was zerstört
    public val kontrolle: MutableList<Map<Wirtschaftsregionen,Int>>, // index=runde, zuordnung kontrollverlust/kontrollgewinn
    val passwortHash: String = "",
    val botProfil: de.teutonstudio.zentralbank.fachlogik.modell.BotProfil? = null,
): JuristischePerson {
    constructor(name: String, runde0gebaut: Map<out Bauteil,Int>, runde0kontrolle: Map<Wirtschaftsregionen,Int>, passwortHash: String = ""): this(
        name,mutableListOf(runde0gebaut),mutableListOf(runde0kontrolle),passwortHash
    )
    constructor(name: String, runde0gebaut: Map<out Bauteil,Int>, passwortHash: String = "", botProfil: de.teutonstudio.zentralbank.fachlogik.modell.BotProfil? = null): this(
        name,mutableListOf(runde0gebaut),mutableListOf(emptyMap<Wirtschaftsregionen,Int>()),passwortHash,botProfil
    )

    private val cache: MutableList<Map<out Bauteil,Int>> = mutableListOf()
    init { List(max(gebaut.size, kontrolle.size)) { cache.add(baueCache(it,cache)) } }

    public fun erhalteBauteilSaldoZurRunde(runde:Int=cache.lastIndex, bauteil: Bauteil): Int = cache[runde][bauteil]!!
    public fun erhalteBauSaldoZurRunde(runde:Int=cache.lastIndex): Map<out Bauteil,Int> = cache[runde]

    public fun neueRundenDatenDefinieren(
        neuGebaut:Map<Bauteil,Int>,
        neuKontrolle:Map<Wirtschaftsregionen,Int>
    ) {
        gebaut.addLast(neuGebaut)
        kontrolle.addLast(neuKontrolle)
        cache.add(baueCache(cache.size,cache))
    }

    fun zuSpeicherDaten(): SpielerDaten = SpielerDaten(name)
    private fun <A,T> Iterable<Map<out A,Int>>.speicherMap(rundenDaten: List<RundeDaten>,transform: (RundeDaten,A,Int) -> T): List<T> {
        return this.flatMapIndexed { index, map -> map.map { (etwas,anzahl) -> transform(rundenDaten.find { it.index == index }!!,etwas,anzahl) } }
    }
    fun zuSpeicherBauDaten(rundenDaten: List<RundeDaten>,spielerDaten: SpielerDaten): List<BauteilDaten> {
        return gebaut.speicherMap(rundenDaten) { runde,bauteil,anzahl -> BauteilDaten(spielerDaten, runde, bauteil, anzahl) }
    }

    fun zuSpeicherKontrollDaten(rundenDaten: List<RundeDaten>,spielerDaten: SpielerDaten): List<KontrolleDaten> {
        return kontrolle.speicherMap(rundenDaten) {runde,region,anzahl -> KontrolleDaten(spielerDaten, runde, region, anzahl) }
    }
}

data class Handelsregister(
    private val einträge: MutableList<Set<Handel>> = mutableListOf(emptySet()) // index=runde handel in der Runde
) {
    constructor(runde0: Set<Handel>): this(
        mutableListOf(runde0)
    )

    private data class HandelsLesestand(
        val personen: Set<JuristischePerson>,
        val rohstoffhandel: List<Set<RohstoffHandel>>,
        val emissionen: List<Set<Anleihe>>,
        val anleihenVerlaeufe: Map<Anleihe, Map<Int, Anleihenhandel>>,
    )
    private var lesestand: HandelsLesestand? = null
    private data class AnleihenAnzeigeLesestand(val basis: HandelsLesestand, val runde: Int, val anzeigen: Set<AnleiheAnzeige>)
    private var anleihenAnzeigeLesestand: AnleihenAnzeigeLesestand? = null

    private fun handelsLesestand(): HandelsLesestand = lesestand ?: run {
        val personen = linkedSetOf<JuristischePerson>()
        val rohstoffe = mutableListOf<Set<RohstoffHandel>>()
        val emissionen = mutableListOf<Set<Anleihe>>()
        val verlaeufe = linkedMapOf<Anleihe, MutableMap<Int, Anleihenhandel>>()
        einträge.forEachIndexed { runde, handelsmenge ->
            val rundenRohstoffe = linkedSetOf<RohstoffHandel>()
            val rundenEmissionen = linkedSetOf<Anleihe>()
            handelsmenge.forEach { handel ->
                personen += handel.besitzer
                personen += handel.erwerber
                when (handel) {
                    is RohstoffHandel -> rundenRohstoffe += handel
                    is Anleihenhandel -> {
                        personen += handel.anleihe.schuldiger
                        if (handel.anleihe !in verlaeufe) rundenEmissionen += handel.anleihe
                        verlaeufe.getOrPut(handel.anleihe) { java.util.TreeMap() }[runde] = handel
                    }
                }
            }
            rohstoffe += rundenRohstoffe
            emissionen += rundenEmissionen
        }
        HandelsLesestand(personen, rohstoffe, emissionen, verlaeufe).also { lesestand = it }
    }

    private val cache: MutableList<EnumMap<Rohstoffe,Zahlungsmittel>> = mutableListOf()
    private val liquidität: MutableList<Map<JuristischePerson, Zahlungsmittel>> = mutableListOf()
    private val schulden: MutableList<Map<JuristischePerson, Zahlungsmittel>> = mutableListOf()
    private val zinsschulden: MutableList<Map<JuristischePerson, Zahlungsmittel>> = mutableListOf()
    private val aussenhandelsbilanz: MutableList<EnumMap<Rohstoffe, Zahlungsmittel>> = mutableListOf()
    private val aussenhandelsmengenbilanz: MutableList<EnumMap<Rohstoffe, Int>> = mutableListOf()
    init { berechneCachesNeu() }

    private fun berechneCachesNeu() {
        lesestand = null
        anleihenAnzeigeLesestand = null
        cache.clear()
        liquidität.clear()
        schulden.clear()
        zinsschulden.clear()
        aussenhandelsbilanz.clear()
        aussenhandelsmengenbilanz.clear()

        List(einträge.size) {
            cache.add(baueCache(it,cache))
            liquidität.add(baueLiquidität(it,liquidität))
            val schuldenstand = baueSchuldenstand(it)
            schulden.add(schuldenstand.kapital)
            zinsschulden.add(schuldenstand.zinsen)
            aussenhandelsbilanz.add(baueAussenhandelsbilanz(it, aussenhandelsbilanz))
            aussenhandelsmengenbilanz.add(
                baueAussenhandelsmengenbilanz(it, aussenhandelsmengenbilanz)
            )
        }
    }

    public fun bekannteSpieler(): Set<JuristischePerson> = handelsLesestand().personen

    public fun erhalteRelevanteAnleihen(runde: Int): Map<Pair<Int, Anleihe>, Map<Int, Anleihenhandel>> {
        val verlaeufe = erhalteAnleihenHandelsverlaeufe()
        return buildMap {
            erhalteEmittierteAnleihen().forEachIndexed { emittiert, anleihen ->
                anleihen.forEach { anleihe ->
                    if (runde in emittiert..anleihe.faelligkeitsrunde(emittiert)) {
                        put(emittiert to anleihe, verlaeufe[anleihe].orEmpty())
                    }
                }
            }
        }
    }

    public fun erhalteMarktpreisRelevante(): List<Set<RohstoffHandel>> = handelsLesestand().rohstoffhandel

    /** Gemeinsamer Lesestand, bis eine Handelsbuchung oder eine neue Runde hinzukommt. */
    fun erhalteAnleihenHandelsverlaeufe(): Map<Anleihe, Map<Int, Anleihenhandel>> =
        handelsLesestand().anleihenVerlaeufe

    public fun erhalteRelevanteAnleihenhandel(anleihe: Anleihe): Map<Int, Anleihenhandel> =
        erhalteAnleihenHandelsverlaeufe()[anleihe].orEmpty()

    public fun erhalteEmittierteAnleihen(): List<Set<Anleihe>> = handelsLesestand().emissionen

    fun erhalteAnleihenAnzeigen(runde: Int): Set<AnleiheAnzeige> {
        val basis = handelsLesestand()
        anleihenAnzeigeLesestand?.takeIf { it.basis === basis && it.runde == runde }?.let { return it.anzeigen }
        val nullBetrag = Zahlungsmittel()
        val anzeigen = List(runde) { index ->
            basis.emissionen[index].filter { it.sondervermögen != nullBetrag }
                .associateWith { basis.anleihenVerlaeufe[it].orEmpty() }
        }.zuDarstellung(runde)
        anleihenAnzeigeLesestand = AnleihenAnzeigeLesestand(basis, runde, anzeigen)
        return anzeigen
    }

    public fun erhalteRohstoffMarktpreisZurRunde(runde: Int,rohstoff: Rohstoffe): Zahlungsmittel = cache[runde][rohstoff]!!
    public fun erhalteMarktpreisZurRunde(runde: Int): EnumMap<Rohstoffe, Zahlungsmittel> = cache[runde]
    fun erhalteNaechstenMarktpreis(): EnumMap<Rohstoffe, Zahlungsmittel> =
        baueCache(cache.size, cache)
    public fun erhalteAussenhandelsbilanzZurRunde(
        runde: Int,
    ): EnumMap<Rohstoffe, Zahlungsmittel> = aussenhandelsbilanz[runde]
    public fun erhalteAussenhandelsmengenbilanzZurRunde(
        runde: Int,
    ): EnumMap<Rohstoffe, Int> = aussenhandelsmengenbilanz[runde]

    public fun erhalteSpielerSaldoZurRunde(runde: Int, spieler: Spieler): Zahlungsmittel = liquidität[runde][spieler] ?: Zahlungsmittel()
    public fun erhalteSaldoZurRunde(runde: Int): Map<JuristischePerson,Zahlungsmittel> = liquidität[runde]

    public fun erhalteSpielerSchuldenZurRunde(runde: Int, spieler: Spieler): Zahlungsmittel = schulden[runde][spieler] ?: Zahlungsmittel()
    public fun erhalteSchuldenZurRunde(runde: Int): Map<JuristischePerson,Zahlungsmittel> = schulden[runde]

    public fun erhalteSpielerZinsschuldenZurRunde(runde: Int, spieler: Spieler): Zahlungsmittel = zinsschulden[runde][spieler] ?: Zahlungsmittel()
    public fun erhalteZinsschuldenZurRunde(runde: Int): Map<JuristischePerson,Zahlungsmittel> = zinsschulden[runde]

    public fun erhalteSpielerKombinierteSchuldenZurRunde(runde: Int, spieler: Spieler): Zahlungsmittel =
        erhalteSpielerSchuldenZurRunde(runde, spieler) + erhalteSpielerZinsschuldenZurRunde(runde, spieler)

    public fun jeHandelZurRunde(runde:Int,jeHandel:(Handel) -> Unit) = einträge[runde].forEach { jeHandel(it) }

    fun erhalteHandelsverlauf(person: JuristischePerson): List<SpielerHandelseintrag> =
        einträge.flatMapIndexed { runde, handelsmenge ->
            handelsmenge.mapNotNull { handel ->
                if (handel.erhalteBetrag() == Zahlungsmittel()) return@mapNotNull null
                when (person) {
                    handel.besitzer -> SpielerHandelseintrag(
                        runde = runde,
                        handel = handel,
                        saldo = handel.erhalteBetrag(),
                    )
                    handel.erwerber -> SpielerHandelseintrag(
                        runde = runde,
                        handel = handel,
                        saldo = -handel.erhalteBetrag(),
                    )
                    else -> null
                }
            }
        }

    fun fuegeHandelZurAktuellenRundeHinzu(neuerHandel: Handel) {
        require(einträge.isNotEmpty()) { "Es ist keine Runde vorhanden." }
        einträge[einträge.lastIndex] = einträge.last() + neuerHandel
        berechneCachesNeu()
    }

    public fun neueRundenDatenDefinieren(neuGehandelt: Set<Handel>) {
        einträge.add(neuGehandelt)
        lesestand = null
        anleihenAnzeigeLesestand = null
        cache.add(baueCache(cache.size,cache))
        liquidität.add(baueLiquidität(liquidität.size,liquidität))
        val schuldenstand = baueSchuldenstand(schulden.size)
        schulden.add(schuldenstand.kapital)
        zinsschulden.add(schuldenstand.zinsen)
        aussenhandelsbilanz.add(
            baueAussenhandelsbilanz(aussenhandelsbilanz.size, aussenhandelsbilanz)
        )
        aussenhandelsmengenbilanz.add(
            baueAussenhandelsmengenbilanz(
                aussenhandelsmengenbilanz.size,
                aussenhandelsmengenbilanz,
            )
        )
    }

    private inline fun <reified R,T> Iterable<Set<Handel>>.speicherMap(rundenDaten: List<RundeDaten>,transform:(RundeDaten,R) -> T): List<T> {
        return this.flatMapIndexed { idx, handel -> handel.filterIsInstance<R>().map { h -> transform(rundenDaten.find { it.index == idx }!!, h) } }
    }
    public fun zuSpeicherHandelDaten(rundenDaten: List<RundeDaten>): List<HandelsDaten> {
        return einträge.speicherMap<RohstoffHandel,_>(rundenDaten) { rundeDaten, handel -> HandelsDaten(rundeDaten,handel) }
    }

    public fun zuSpeicherAnleihenDaten(rundenDaten: List<RundeDaten>): List<AnleiheDaten> {
        val liste = einträge.mapIndexed { index, handel -> handel.filterIsInstance<Anleihenhandel>().map { index to it } }.flatten()
        val gruppen = liste.groupBy { it.second.anleihe }.map { it.key to it.value.toMap() }.toMap()
        return gruppen.map { (anleihe,handelsListe) -> AnleiheDaten(rundenDaten.find { handelsListe.getLowest().key == it.index }!!,handelsListe) }
    }
}

abstract class Handel(
    open val besitzer: JuristischePerson,
    open val erwerber: JuristischePerson,
) {
    abstract fun erhalteBetrag(): Zahlungsmittel
}

data class SpielerHandelseintrag(
    val runde: Int,
    val handel: Handel,
    val saldo: Zahlungsmittel,
) {
    val istEinnahme: Boolean get() = saldo > Zahlungsmittel()
    val istAusgabe: Boolean get() = saldo < Zahlungsmittel()
}

enum class SpielerAblaufArt(internal val reihenfolge: Int) {
    ROHSTOFFHANDEL(2),
    ANLEIHE_ERWORBEN(1),
    ANLEIHE_VERKAUFT(1),
    ANLEIHE_EMITTIERT(1),
    ZINSZAHLUNG(3),
    RUECKKAUF_ERHALTEN(4),
    ANLEIHE_AUSGELOEST(4),
}

data class SpielerAblaufEintrag(
    val runde: Int,
    val art: SpielerAblaufArt,
    val spieler: String,
    val geschaeftspartner: String,
    val anzahl: Int?,
    val rohstoffOderVorgang: String,
    val preis: Zahlungsmittel,
    val zugPosition: Int,
    val anleihenAnzeigeZusatz: String? = null,
    val erwarteteAnleihenRenditeProzent: Float? = null,
)

private fun AnleiheAnzeige.erwarteteRenditeProzent(
    handelsrunde: Int,
    handelspreis: Zahlungsmittel,
    istVerkauf: Boolean,
): Float? {
    if (handelspreis <= Zahlungsmittel()) return null

    val erwarteteZahlungen = erhalteAblauf()
        .filter { eintrag ->
            eintrag.runde >= handelsrunde &&
                (eintrag.art == AnleiheAblaufArt.ZINS ||
                    eintrag.art == AnleiheAblaufArt.RUECKKAUF)
        }
        .summeGeld { eintrag -> eintrag.betrag }
    if (erwarteteZahlungen <= Zahlungsmittel()) return null

    val verhältnis = if (istVerkauf) {
        handelspreis / erwarteteZahlungen
    } else {
        erwarteteZahlungen / handelspreis
    }
    return (verhältnis - 1f) * 100f
}

data class Anleihenhandel(
    override val besitzer: JuristischePerson,
    override val erwerber: JuristischePerson,
    val anleihe: Anleihe,
    val preis: Zahlungsmittel,
    val unterschriften: AnleiheUnterschriften? = null,
    val emittentenZeichen: String = "",
): Handel(besitzer, erwerber) {
    override fun erhalteBetrag(): Zahlungsmittel {
        return preis
    }
}

class Anleihe(
    val schuldiger: JuristischePerson,
    val sondervermögen: Zahlungsmittel,
    val unvermögen: Zahlungsmittel,
    val laufzeit: Int,
) {
    fun faelligkeitsrunde(emittiert: Int): Int = emittiert + laufzeit + 1

    fun erhalteZinssatz(): Int { // unvermögen/sondervermögen*100
        return (sondervermögen.erhalteZinssatz(unvermögen) * 100).toInt()
    }
}

data class RohstoffHandel(
    override val besitzer: JuristischePerson,
    override val erwerber: JuristischePerson,
    val betrag: Zahlungsmittel,
    val anzahl: Int,
    val rohstoff: Rohstoffe,
) : Handel(besitzer, erwerber) {
    override fun erhalteBetrag(): Zahlungsmittel {
        return betrag
    }

    fun einzelpreis(): Zahlungsmittel {
        return betrag / anzahl
    }
}

data class Kriegsregister(
    private val einträge: MutableList<Set<Vertrag>> = mutableListOf(emptySet()),
) {
    private val cache: MutableList<Map<String, KonfliktStatus>> = mutableListOf()
    init { List(einträge.size) { cache.add(baueCache(it,cache)) } }


    fun erhalteSpielerStatusZurRunde(runde: Int,spieler: String): KonfliktStatus = cache[runde][spieler]?: KonfliktStatus()
    fun erhalteStatusZurRunde(runde: Int): Map<String, KonfliktStatus> = cache[runde]

    public fun jeKonfliktZurRunde(runde:Int,jeKonflikt:(Vertrag) -> Unit) = einträge[runde].forEach { jeKonflikt(it) }

    public fun neueRundenDatenDefinieren(
        neuVerträge: Set<Vertrag>,
    ) {
        einträge.add(neuVerträge)
        cache.add(baueCache(cache.size,cache))
    }

    fun zuSpeicherDaten(rundenDaten: List<RundeDaten>): List<VertragsDaten> {
        return einträge.flatMapIndexed { index, vertragsListe ->
            val rundeDaten = rundenDaten.find { it.index == index }!!
            vertragsListe.flatMap { v -> v.vertragsannehmer.flatMap { annehmer ->
                v.vertragsanbieter.map { anbieter -> VertragsDaten(rundeDaten,annehmer,anbieter,v.vertragsart) }
            } }
        }
    }
}

data class KonfliktStatus(
    val krieg: Set<String> = emptySet(),
    val waffenstillstand: Set<String> = emptySet(),
    val frieden: Set<String> = emptySet()
)

private data class VeraenderbarerKonfliktStatus(
    val krieg: MutableSet<String> = mutableSetOf(),
    val waffenstillstand: MutableSet<String> = mutableSetOf(),
    val frieden: MutableSet<String> = mutableSetOf()
) {
    fun zuKonfliktStatus(): KonfliktStatus {
        return KonfliktStatus(
            krieg = krieg.toSet(),
            waffenstillstand = waffenstillstand.toSet(),
            frieden = frieden.toSet()
        )
    }
}

enum class Vertragsart(val str: String) {
    KRIEGSERKLÄRUNG("kriegserklärung"),
    WAFFENSTILLSTAND("waffenstillstand"),
    FRIEDENSERKLÄRUNG("friedenserklärung"),
}

data class Vertrag(
    val vertragsannehmer: List<String>,
    val vertragsanbieter: List<String>,
    val vertragsart: Vertragsart,
)
