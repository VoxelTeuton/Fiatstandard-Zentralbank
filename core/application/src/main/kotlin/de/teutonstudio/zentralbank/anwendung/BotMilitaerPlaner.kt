package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.SpielEngine
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import java.util.PriorityQueue

/** Tatsächlich bezahlbare, Engine-geprüfte Wege statt Luftlinienabständen. */
internal object BotMilitaerPlaner {
    private val engine = StandardSpielEngine(false)
    data class ZielWeg(val kosten: Int, val ersteKante: KartenKante?)
    fun zielKosten(s: SpielZustand, id: SpielerId, gegner: Set<SpielerId>): Int? = zielWeg(s, id, gegner)?.kosten
    fun zielWeg(s: SpielZustand, id: SpielerId, gegner: Set<SpielerId>, einheiten: Set<String>? = null): ZielWeg? =
        Suche(s, id, gegner).zielWeg(einheiten)

    /** Nur für denselben unveränderten Zustand, Spieler und dieselben Gegner wiederverwenden. */
    class Suche(
        private val s: SpielZustand,
        private val id: SpielerId,
        gegner: Set<SpielerId>,
        private val pruefEngine: SpielEngine = engine,
    ) {
        private val ziele = s.karte?.belegung?.ecken.orEmpty()
            .filter { it.besitzer in gegner && it.zustand != BauwerkZustand.ZERSTOERT }.map { it.position }.toSet()
        private val eigene by lazy(LazyThreadSafetyMode.NONE) {
            s.karte?.belegung?.kriegseinheiten.orEmpty().filter { it.besitzer == id }
        }
        private val einzelWege = mutableMapOf<String, ZielWeg?>()

        fun zielWeg(einheiten: Set<String>? = null): ZielWeg? {
            if (ziele.isEmpty()) return null
            var best: ZielWeg? = null
            // Quellenreihenfolge bei gleich teuren Wegen wie bisher beibehalten.
            for (einheit in eigene) {
                if (einheiten != null && einheit.id !in einheiten) continue
                val weg = if (einzelWege.containsKey(einheit.id)) einzelWege[einheit.id]
                    else sucheEinzelnenWeg(einheit).also { einzelWege[einheit.id] = it }
                if (weg != null && (best == null || weg.kosten < best.kosten)) best = weg
            }
            return best
        }

        private fun sucheEinzelnenWeg(einheit: KriegsEinheitBelegung): ZielWeg? {
            data class Schritt(val stand: SpielZustand, val kosten: Int, val tiefe: Int, val position: KartenKante, val erste: KartenKante? = null)
            val kraftstoff = einheit.typ.bewegungsRohstoff
            val anfang = s.spieler.single { it.id == id }.rohstoffe.getOrDefault(kraftstoff, 0)
            val offen = PriorityQueue<Schritt>(compareBy<Schritt> { it.kosten }.thenBy { it.position.anfang }.thenBy { it.position.ende })
            offen.add(Schritt(s, 0, 0, einheit.position))
            val besucht = mutableMapOf(einheit.position to 0)
            var geprueft = 0
            while (offen.isNotEmpty() && geprueft++ < 96) {
                val schritt = offen.remove()
                if (schritt.kosten > besucht.getValue(schritt.position)) continue
                if (schritt.position.anfang in ziele || schritt.position.ende in ziele) {
                    return ZielWeg(schritt.kosten, schritt.erste)
                }
                if (schritt.tiefe >= 6 || schritt.kosten >= anfang) continue
                val nachbarn = listOf(schritt.position.anfang, schritt.position.ende).flatMap { e ->
                    benachbarteEcken(e).map { KartenKante.zwischen(e, it) }
                }.distinct().filter { it != schritt.position }
                for (kante in nachbarn) {
                    val neu = pruefEngine.anwenden(schritt.stand, SpielAktion.KriegsEinheitBewegen(id, einheit.id, kante))
                        .getOrNull()?.zustand ?: continue
                    val kosten = anfang - neu.spieler.single { it.id == id }.rohstoffe.getOrDefault(kraftstoff, 0)
                    if (kosten >= besucht.getOrDefault(kante, Int.MAX_VALUE)) continue
                    besucht[kante] = kosten; offen.add(Schritt(neu, kosten, schritt.tiefe + 1, kante, schritt.erste ?: kante))
                }
            }
            return null
        }
    }
}
