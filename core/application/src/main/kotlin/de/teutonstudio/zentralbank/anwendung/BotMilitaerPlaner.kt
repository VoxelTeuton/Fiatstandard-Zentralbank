package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import java.util.PriorityQueue

/** Tatsächlich bezahlbare, Engine-geprüfte Wege statt Luftlinienabständen. */
internal object BotMilitaerPlaner {
    private val engine = StandardSpielEngine(false)
    data class ZielWeg(val kosten: Int, val ersteKante: KartenKante?)
    fun zielKosten(s: SpielZustand, id: SpielerId, gegner: Set<SpielerId>): Int? = zielWeg(s, id, gegner)?.kosten
    fun zielWeg(s: SpielZustand, id: SpielerId, gegner: Set<SpielerId>, einheiten: Set<String>? = null): ZielWeg? {
        val k = s.karte ?: return null
        val ziele = k.belegung.ecken.filter { it.besitzer in gegner && it.zustand != BauwerkZustand.ZERSTOERT }.map { it.position }.toSet()
        if (ziele.isEmpty()) return null
        data class Schritt(val stand: SpielZustand, val kosten: Int, val tiefe: Int, val position: KartenKante, val erste: KartenKante? = null)
        var best: ZielWeg? = null
        for (einheit in k.belegung.kriegseinheiten.filter { it.besitzer == id && (einheiten == null || it.id in einheiten) }) {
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
                    if (best == null || schritt.kosten < best.kosten) best = ZielWeg(schritt.kosten, schritt.erste)
                    break
                }
                if (schritt.tiefe >= 6 || schritt.kosten >= anfang) continue
                val nachbarn = listOf(schritt.position.anfang, schritt.position.ende).flatMap { e ->
                    benachbarteEcken(e).map { KartenKante.zwischen(e, it) }
                }.distinct().filter { it != schritt.position }
                for (kante in nachbarn) {
                    val neu = engine.anwenden(schritt.stand, SpielAktion.KriegsEinheitBewegen(id, einheit.id, kante))
                        .getOrNull()?.zustand ?: continue
                    val kosten = anfang - neu.spieler.single { it.id == id }.rohstoffe.getOrDefault(kraftstoff, 0)
                    if (kosten >= besucht.getOrDefault(kante, Int.MAX_VALUE)) continue
                    besucht[kante] = kosten; offen.add(Schritt(neu, kosten, schritt.tiefe + 1, kante, schritt.erste ?: kante))
                }
            }
        }
        return best
    }
}
