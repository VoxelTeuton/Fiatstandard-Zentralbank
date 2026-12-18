package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.Basispunkte
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.Geldpolitik
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.Rundenwerte
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import java.math.BigInteger
import kotlin.math.abs

object RundenAuswertung {
    /** Dieselbe Mittelung nach einzelnen Zügen und beim endgültigen Rundenabschluss. */
    internal fun handelspreise(zustand: SpielZustand): Map<Rohstoff, Geld> = buildMap {
        zustand.handelsumsaetze?.let { umsaetze ->
            for ((ware, umsatz) in umsaetze) {
                val preis = umsatz.stueckpreis
                if (preis > Geld.NULL) put(ware, preis)
            }
            return@buildMap
        }
        for ((ware, beobachtungen) in zustand.marktpreisBeobachtungen) {
            var summe = java.math.BigInteger.ZERO
            var anzahl = 0
            for (preis in beobachtungen) {
                if (preis <= Geld.NULL) continue
                summe += preis.centWert
                anzahl++
            }
            if (anzahl > 0) put(ware, Geld.cent(summe / anzahl.toBigInteger()))
        }
    }

    fun naechsteRundenwerte(zustand: SpielZustand, gleitendeInflation: Boolean = zustand.einzelzug): Rundenwerte {
        val gehandelt = handelspreise(zustand)
        val neuePreise = Rohstoff.entries.mapNotNull { rohstoff ->
            val preis = gehandelt[rohstoff] ?: zustand.marktpreise[rohstoff]
            preis?.takeIf { it > Geld.NULL }?.let { rohstoff to it }
        }.toMap()
        val rate = if (gleitendeInflation) inflationsrate(zustand, neuePreise)
            else warenkorbrate(zustand.inflationsWarenkorb, zustand.rundenStartMarktpreise, neuePreise)
        val leitzinsAenderung = if (zustand.rundenzähler <= 1 || rate == null) 0 else if (gleitendeInflation || zustand.mk3) {
            zinsaenderung(zustand.geldpolitik, rate)
        } else {
            val abweichung = rate.basispunkte().wert.toLong() - zustand.geldpolitik.inflationsziel.wert
            val faktor = when {
                abs(abweichung) < zustand.geldpolitik.normaleAbweichung.wert -> 0
                abs(abweichung) < zustand.geldpolitik.starkeAbweichung.wert ->
                    if (abweichung < 0) -1 else 1
                else -> if (abweichung < 0) -2 else 2
            }
            zustand.geldpolitik.leitzinsSchritt.wert * faktor
        }
        return Rundenwerte(
            runde = zustand.rundenzähler,
            marktpreise = neuePreise,
            leitzins = Basispunkte((zustand.leitzins.wert.toLong() + leitzinsAenderung).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()),
            preisinflation = rate?.basispunkte() ?: if (gleitendeInflation) null else Basispunkte.NULL,
        )
    }

    /** Ein gemeinsamer Nenner für alle vorhandenen Waren-Zug-Paare. Fehlende
     * Erstnotierungen kosten nur ihr eigenes Gewicht, nicht den ganzen Zug. */
    private class Inflationsmittel(val korb: Map<Rohstoff, Int>) {
        private var summe = Preisrate(BigInteger.ZERO, BigInteger.ONE)
        private var gewicht = BigInteger.ZERO

        fun einbeziehen(vorher: Map<Rohstoff, Geld>, nachher: Map<Rohstoff, Geld>, entfernen: Boolean = false) {
            for ((ware, menge) in korb) {
                if (menge <= 0) continue
                val rate = preisrate(vorher[ware], nachher[ware]) ?: continue
                val anteil = (if (entfernen) -menge else menge).toBigInteger()
                summe += Preisrate(rate.zaehler * anteil, rate.nenner)
                gewicht += anteil
            }
        }

        fun ergebnis() = if (gewicht.signum() == 0) null else Preisrate(summe.zaehler, summe.nenner * gewicht)
    }

    fun rundenrate(korb: Map<Rohstoff, Int>, vorher: Map<Rohstoff, Geld>, nachher: Map<Rohstoff, Geld>) =
        Inflationsmittel(korb).apply { einbeziehen(vorher, nachher) }.ergebnis()?.basispunkte()

    /** Position 0 ist der Rundenbeginn. Der letzte Zug erscheint genau einmal,
     * als Beginn der Folgerunde. Der älteste Preis bleibt als Vergleichsbasis. */
    class Zugfenster(private val korb: Map<Rohstoff, Int>, private val runden: Int) {
        private data class Stand(val runde: Int, val position: Int, val preise: Map<Rohstoff, Geld>)
        private val staende = ArrayDeque<Stand>()
        private var mittel = Inflationsmittel(korb)

        fun eintragen(runde: Int, position: Int, preise: Map<Rohstoff, Geld>) {
            if (staende.isNotEmpty() && runde - staende.last().runde > 1) {
                staende.clear()
                mittel = Inflationsmittel(korb)
            }
            staende.lastOrNull()?.let { mittel.einbeziehen(it.preise, preise) }
            staende.addLast(Stand(runde, position, preise))
            while (staende.size > 1) {
                val ende = staende[1]
                if (ende.runde > runde - runden ||
                    ende.runde == runde - runden && ende.position > position) break
                mittel.einbeziehen(staende.removeFirst().preise, ende.preise, entfernen = true)
            }
        }

        internal fun rate() = mittel.ergebnis()
        fun wert(): Basispunkte? = rate()?.basispunkte()
    }

    fun aktuellePreisinflation(zustand: SpielZustand): Basispunkte? {
        val letzter = zustand.preisHistorie.lastOrNull()
        if (!zustand.einzelzug || letzter?.zeitpunkt?.runde != zustand.rundenzähler ||
            letzter.zwischenpreise == null) return zustand.rundenwerte.lastOrNull()?.preisinflation
        return inflationsrate(zustand, null)?.basispunkte()
    }

    private fun inflationsrate(zustand: SpielZustand, neuePreise: Map<Rohstoff, Geld>?): Preisrate? {
        val runde = zustand.rundenzähler
        val bis = if (neuePreise == null) runde else runde - 1
        if (bis < 1) return null
        val n = zustand.geldpolitik.inflationsRunden
        val ab = maxOf(1, runde - n)
        val fenster = Zugfenster(zustand.inflationsWarenkorb, n)
        val zuege = zustand.preisHistorie.takeLastWhile { it.zeitpunkt.runde >= ab }
            .groupBy { it.zeitpunkt.runde }
        fun einlesen(nr: Int, basis: Map<Rohstoff, Geld>) {
            fenster.eintragen(nr, 0, basis)
            for (zug in zuege[nr].orEmpty()) {
                val zwischen = zug.zwischenpreise ?: continue
                fenster.eintragen(nr, zug.zeitpunkt.spielerSitz + 1, basis + zwischen)
            }
        }
        for (stand in zustand.rundenwerte.takeLastWhile { it.runde >= ab }) {
            if (stand.runde < bis) einlesen(stand.runde, stand.marktpreise)
        }
        einlesen(bis, zustand.rundenStartMarktpreise)
        if (neuePreise != null) fenster.eintragen(runde, 0, neuePreise)
        return fenster.rate()
    }

    private fun warenkorbrate(
        korb: Map<Rohstoff, Int>,
        vorher: Map<Rohstoff, Geld>,
        nachher: Map<Rohstoff, Geld>,
    ): Preisrate? {
        var alt = Geld.NULL
        var neu = Geld.NULL
        for ((ware, menge) in korb) {
            val a = vorher[ware] ?: continue
            val b = nachher[ware] ?: continue
            if (a <= Geld.NULL || b <= Geld.NULL) continue
            alt += a * menge
            neu += b * menge
        }
        return preisrate(alt, neu)
    }

    /** Exakte Basispunkte, auch wenn erst die letzte Nachkommastelle die Zinsschwelle entscheidet. */
    internal class Preisrate(val zaehler: BigInteger, val nenner: BigInteger) {
        operator fun plus(other: Preisrate): Preisrate {
            if (other.zaehler.signum() == 0) return this
            val z = zaehler * other.nenner + other.zaehler * nenner
            val n = nenner * other.nenner
            val teiler = z.gcd(n)
            return Preisrate(z / teiler, n / teiler)
        }

        fun basispunkte() = Basispunkte(
            (zaehler / nenner).coerceIn(Int.MIN_VALUE.toBigInteger(), Int.MAX_VALUE.toBigInteger()).toInt(),
        )
    }

    private fun preisrate(vorher: Geld?, nachher: Geld?): Preisrate? {
        if (vorher == null || vorher <= Geld.NULL || nachher == null || nachher <= Geld.NULL) return null
        return Preisrate((nachher.centWert - vorher.centWert) * 10_000.toBigInteger(), vorher.centWert)
    }

    /** Die Anzeige darf runden. Der Vergleich benutzt den ungekürzten Bruch, auch bei Deflation. */
    fun zinsaenderung(profil: Geldpolitik, vorher: Geld, nachher: Geld): Int =
        preisrate(vorher, nachher)?.let { zinsaenderung(profil, it) } ?: 0

    private fun zinsaenderung(profil: Geldpolitik, rate: Preisrate): Int {
        val basis = rate.nenner
        val differenz = rate.zaehler - profil.inflationsziel.wert.toBigInteger() * basis
        fun erreicht(wert: Int) = differenz.abs() >= wert.toBigInteger() * basis
        val schritt = when {
            profil.stufen.isNotEmpty() -> profil.stufen.lastOrNull { erreicht(it.abstand) }?.aenderung ?: 0
            erreicht(profil.starkeAbweichung.wert) -> Math.multiplyExact(profil.leitzinsSchritt.wert, 2)
            erreicht(profil.normaleAbweichung.wert) -> profil.leitzinsSchritt.wert
            else -> 0
        }
        return differenz.signum() * schritt
    }

    fun preisaenderung(vorher: Geld?, nachher: Geld?): Basispunkte =
        preisrate(vorher, nachher)?.basispunkte() ?: Basispunkte.NULL
}
