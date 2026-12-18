package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.auswertung.MarktAuswertung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.InflationswertBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.kategorien.unverarbeiteteRohstoffe
import de.teutonstudio.zentralbank.schnittstelle.kategorien.verarbeiteteRohstoffe
import de.teutonstudio.zentralbank.fachlogik.auswertung.RundenAuswertung

internal sealed interface Waehrungsreihe {
    val id: String
    val titel: String
}

internal object Leitzinsreihe : Waehrungsreihe {
    override val id = "leitzins"
    override val titel = "Leitzins"
}

internal data class Inflationsreihe(
    override val id: String,
    override val titel: String,
    val mengen: Map<Rohstoff, Int>,
    val teilwerte: Boolean = false,
) : Waehrungsreihe

internal fun inflationskoerbe(fest: Map<Rohstoff, Int>): List<Inflationsreihe> = buildList {
    add(Inflationsreihe("fest", "Preisinflation", fest))
    fun gruppe(id: String, name: String, waren: List<Rohstoff>) {
        add(Inflationsreihe(id, "$name · je 1 Einheit", waren.associateWith { 1 }, teilwerte = true))
        add(Inflationsreihe("$id-teil", "$name · Teilwarenkorb",
            fest.filter { (ware, n) -> ware in waren && n > 0 }, teilwerte = true))
    }
    gruppe("erzeuger", "Erzeugerpreisinflation", unverarbeiteteRohstoffe)
    gruppe("verbraucher", "Verbraucherpreisinflation", verarbeiteteRohstoffe)
    add(Inflationsreihe("rundenrate", "Warenkorb · Rundenänderung", fest, teilwerte = true))
}

internal fun gebaeudekosten(): Map<String, Map<Rohstoff, Int>> = buildMap {
    for (typ in BauteilTyp.entries) {
        if (typ.art == BauteilArt.HANDELSLINIE) continue
        val kosten = MarktAuswertung.bewertungsKosten(typ)
        if (kosten.isNotEmpty()) put(typ.name, kosten)
    }
    put("BOHRINSEL", BauteilTyp.BOHRTURM.kosten)
}

internal sealed interface Prozentwert {
    val rate: Basispunkte
    fun text(): String
}

internal data class Leitzinswert(override val rate: Basispunkte) : Prozentwert {
    override fun text() = rate.zuProzentString()
}

internal data class Inflationswert(override val rate: Basispunkte, val erfasst: Int, val gesamt: Int) : Prozentwert {
    override fun text(): String {
        val vorzeichen = if (rate.wert > 0) "+" else ""
        val abdeckung = if (erfasst < gesamt) " · Teilwert · $erfasst/$gesamt Waren" else ""
        return vorzeichen + rate.zuProzentString() + abdeckung
    }
}

/** Die Schnittmenge je Rundenpaar gilt auf beiden Seiten mit denselben Mengen. */
internal fun Inflationsreihe.vergleichen(vorher: Rundenwerte, jetzt: Rundenwerte): Inflationswert? {
    if (jetzt.runde - vorher.runde != 1) return null
    return vergleichen(vorher.marktpreise, jetzt.marktpreise)
}

private fun Inflationsreihe.vergleichen(
    vorher: Map<Rohstoff, Geld>,
    jetzt: Map<Rohstoff, Geld>,
): Inflationswert? {
    if (mengen.isEmpty()) return null
    val rohstoff = mengen.size == 1 && id == mengen.keys.single().name
    var alt = Geld.NULL
    var neu = Geld.NULL
    var erfasst = 0
    for ((ware, menge) in mengen) {
        val a = vorher[ware]
        val b = jetzt[ware]
        if (a == null || b == null || a <= Geld.NULL || b <= Geld.NULL) {
            if (!teilwerte && !rohstoff) return null
            continue
        }
        alt += a * menge
        neu += b * menge
        erfasst++
    }
    if (id == "rundenrate") return RundenAuswertung.rundenrate(mengen, vorher, jetzt)?.let {
        Inflationswert(it, erfasst, mengen.size)
    }
    return Inflationswert(RundenAuswertung.preisaenderung(alt, neu),
        if (rohstoff) 1 else erfasst, mengen.size)
}

/** Gesamtänderung über die bezeichneten Runden, unabhängig von der Anzahl der Spielerzüge. */
internal fun rohstoffinflation(
    werte: Map<Int, Rundenwerte>, runde: Int, ware: Rohstoff, abstand: Int,
): Basispunkte? {
    val preis = werte[runde]?.marktpreise?.get(ware) ?: return Basispunkte.NULL
    if (preis <= Geld.NULL) return Basispunkte.NULL
    val vorher = werte[runde - abstand] ?: return null
    return RundenAuswertung.preisaenderung(vorher.marktpreise[ware], preis)
}

internal data class Inflationszeit(val runde: Int, val zug: PreisZeitpunkt? = null) {
    val x: Double = if (zug == null) runde.toDouble()
        else runde + (zug.spielerSitz + 1).toDouble() / zug.sitzeInDerRunde

    val beschriftung: String get() = if (zug == null) "Runde $runde" else "Runde $runde · nach Zug ${zug.zugId}"
}

internal data class Inflationsverlauf(
    val zeitpunkte: List<Inflationszeit>,
    val reihen: Map<String, List<Prozentwert?>>,
)

/** Der Rundenwert des festen Warenkorbs kommt immer aus dem Spiel, auch bei älteren Hosts. */
internal fun inflationsverlauf(
    auswahl: List<Waehrungsreihe>,
    rundenwerte: List<Rundenwerte>?,
    historie: List<InflationswertBeobachtung> = emptyList(),
    zugpreise: List<Zugpreisstand> = emptyList(),
    inflationsRunden: Int? = 5,
): Inflationsverlauf {
    val zeiten = mutableListOf<Inflationszeit>()
    val reihen = auswahl.associate { it.id to mutableListOf<Prozentwert?>() }
    fun eintragen(
        zeit: Inflationszeit, zins: Leitzinswert?, amtlich: Basispunkte?,
        vergleich: (Inflationsreihe) -> Inflationswert? = { null },
    ) {
        zeiten += zeit
        for (reihe in auswahl) {
            val wert = when (reihe) {
                Leitzinsreihe -> zins
                is Inflationsreihe -> if (reihe.id == "fest") {
                    amtlich?.let { Inflationswert(it, reihe.mengen.size, reihe.mengen.size) }
                } else vergleich(reihe)
            }
            reihen.getValue(reihe.id).add(wert)
        }
    }
    if (rundenwerte == null) {
        for (wert in historie) eintragen(Inflationszeit(wert.runde), null, wert.wert)
        return Inflationsverlauf(zeiten, reihen)
    }

    val fest = auswahl.filterIsInstance<Inflationsreihe>().find { it.id == "fest" }
    val fenster = if (fest != null && inflationsRunden != null)
        RundenAuswertung.Zugfenster(fest.mengen, inflationsRunden) else null
    val zuege = zugpreise.filter { it.zwischenpreise != null }.groupBy { it.zeitpunkt.runde }
    rundenwerte.forEachIndexed { index, basis ->
        val vorher = rundenwerte.getOrNull(index - 1)
        fenster?.eintragen(basis.runde, 0, basis.marktpreise)
        val zins = Leitzinswert(basis.leitzins)
        eintragen(Inflationszeit(basis.runde), zins, basis.preisinflation) { reihe ->
            vorher?.let { reihe.vergleichen(it, basis) }
        }
        // Jeder Zwischenstand vergleicht den bisherigen Handel mit demselben Rundenbeginn.
        // Der letzte Zug fällt mit dem nächsten amtlichen Rundenwert zusammen.
        for (stand in zuege[basis.runde].orEmpty()) {
            val zug = stand.zeitpunkt
            if (zug.spielerSitz + 1 == zug.sitzeInDerRunde) continue
            val preise = basis.marktpreise + requireNotNull(stand.zwischenpreise)
            fenster?.eintragen(basis.runde, zug.spielerSitz + 1, preise)
            val inflation = if (fenster == null) basis.preisinflation else fenster.wert()
            eintragen(Inflationszeit(basis.runde, zug), zins, inflation) { reihe ->
                reihe.vergleichen(basis.marktpreise, preise)
            }
        }
    }
    return Inflationsverlauf(zeiten, reihen)
}

/** Getrennte Linien verhindern, dass das Diagramm fehlende Werte überbrückt. */
internal fun Inflationsverlauf.abschnitte(id: String): List<IntRange> = buildList {
    val werte = reihen.getValue(id)
    var start = 0
    for (i in zeitpunkte.indices) {
        if (werte[i] == null) {
            start = i + 1
            continue
        }
        if (i == zeitpunkte.lastIndex || werte[i + 1] == null || zeitpunkte[i + 1].runde - zeitpunkte[i].runde > 1) {
            add(start..i)
            start = i + 1
        }
    }
}
