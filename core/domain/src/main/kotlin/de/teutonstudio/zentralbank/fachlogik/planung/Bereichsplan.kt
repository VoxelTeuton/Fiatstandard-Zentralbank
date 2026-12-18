package de.teutonstudio.zentralbank.fachlogik.planung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.*
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.regelwerk.LagerRegelwerk
import kotlinx.serialization.Serializable

@Serializable
data class Zugposten(val ort: KartenEcke?, val ereignis: SpielEreignis)

@Serializable
data class Bereichsplan(
    val ort: KartenEcke?,
    val standorte: Set<KartenEcke>,
    val hafenpunkte: Int,
    val anfang: Map<Rohstoff, Int>,
    val pflichten: List<VerwaltungsVerpflichtung>,
    val zahlungen: List<FaelligeVerbindlichkeit>,
    val ertraege: Map<Rohstoff, Int>,
    val schritte: Map<String, PlanBestand>,
    val ende: PlanBestand,
    val abbau: List<ZonenAbbauertrag> = emptyList(),
    val eigenproduktion: List<ProduktionsBuchung> = emptyList(),
    val laufgrenzen: List<Laufgrenze> = emptyList(),
    /** Standort zum Zeitpunkt des Schritts, auch bei späteren Änderungen am Netz. */
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val zonen: Map<String, KartenEcke> = emptyMap(),
) {
    val name get() = ort?.let { "Bereich (${it.x}, ${it.y})" } ?: "Hauptbereich"
}

@Serializable
data class Laufgrenze(
    val feld: KartenFeld, val ort: KartenEcke, val typ: BauteilTyp, val maximum: Int, val benutzt: Int,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val automatik: Boolean = false,
)

/** Eine Komponente pro erreichbarer Standortgruppe. Die Hauptkomponente hat den Schlüssel null. */
internal class Verkehrsnetz(stand: SpielZustand, spieler: SpielerId) {
    private val karte = stand.karteMitHandelswegen()
    private val graph = karte?.let { KartenAuswertung.verkehrsnetz(it, spieler, stand.konflikte) }.orEmpty()
    private val eigene = karte?.belegung?.ecken.orEmpty().filter {
        it.besitzer == spieler && it.zustand != BauwerkZustand.ZERSTOERT
    }.sortedBy { it.position }
    private val haupt = eigene.firstOrNull { it.typ == EckGebaeudeTyp.HAUPTBAHNHOF }?.position
    private val blockiert = karte?.let { KartenAuswertung.blockierteHaefen(it, spieler, stand.konflikte) }.orEmpty()
    private val unversorgt = stand.entwurf?.takeIf { it.spieler == spieler && !it.historischeHafenpunkte }
        ?.unversorgt.orEmpty()
    private val komponenten = gruppen()
    val bereiche = linkedMapOf<KartenEcke?, Set<KartenEcke>>(null to emptySet()).apply {
        putAll(eigene.map { it.position }.groupBy { ort(it) }.mapValues { it.value.toSet() })
    }

    private fun gruppen(ohne: KartenKante? = null): Map<KartenEcke, KartenEcke> {
        val result = mutableMapOf<KartenEcke, KartenEcke>()
        for (start in listOfNotNull(haupt) + eigene.map { it.position }) {
            if (start in result) continue
            val offen = ArrayDeque<KartenEcke>()
            offen.add(start)
            result[start] = start
            while (offen.isNotEmpty()) {
                val von = offen.removeFirst()
                for (nach in graph[von].orEmpty()) {
                    if (ohne != null && KartenKante.zwischen(von, nach) == ohne) continue
                    if (result.putIfAbsent(nach, start) == null) offen.add(nach)
                }
            }
        }
        return result
    }

    fun ort(ecke: KartenEcke?) = komponenten[ecke]?.takeUnless { it == haupt }
    fun kennt(ecke: KartenEcke) = ecke in komponenten
    // Nur der Außenhandel setzt zusätzlich die Instandhaltung des Seehafens voraus.
    fun punkte(ort: KartenEcke?, nurVersorgte: Boolean = true): Int {
        val grundlage = karte ?: return 0
        return eigene.sumOf {
            if (it.position !in blockiert && (!nurVersorgte || it.position !in unversorgt) &&
                this.ort(it.position) == ort) KartenAuswertung.handelspunkte(grundlage, it)
            else 0
        }
    }

    fun trennt(nach: Verkehrsnetz): Boolean = bereiche.values.any { gruppe ->
        gruppe.filter(nach::kennt).map(nach::ort).distinct().size > 1
    }

    fun geschuetzt(plan: PhasenPlan, vorher: Verkehrsnetz): Set<String> {
        val vereint = bereiche.values.filter { orte -> orte.filter(vorher::kennt).map(vorher::ort).distinct().size > 1 }
        if (vereint.isEmpty()) return emptySet()
        val schutz = linkedSetOf<String>()
        val schiffe = mutableSetOf<String>()
        for (eintrag in plan.eintraege) {
            if (!eintrag.geplant) continue
            val a = eintrag.aktion
            val kante = when (a) {
                is SpielAktion.SchieneBauen -> a.kante
                is SpielAktion.SeewegEinrichten -> KartenKante.zwischen(a.hafenA, a.hafenB)
                is SpielAktion.EckGebaeudeBauen -> a.seeanschluss?.let { KartenKante.zwischen(a.ecke, it.gegenhafen) }
                else -> null
            } ?: continue
            if (graph[kante.anfang].orEmpty().count { it == kante.ende } != 1) continue
            val ohne = gruppen(kante)
            if (vereint.any { gruppe -> gruppe.filter(vorher::kennt).map { ohne[it] }.distinct().size > 1 }) {
                schutz += eintrag.id
                if (a is SpielAktion.SeewegEinrichten) a.frachter?.let(schiffe::add)
                if (a is SpielAktion.EckGebaeudeBauen) a.seeanschluss?.frachter?.let(schiffe::add)
            }
        }
        val bauten = plan.eintraege.filter { it.geplant && it.aktion is SpielAktion.FrachtschiffBauen }
        val neu = karte?.let { stand -> stand.belegung.seewege.filter { it.id in schiffe } }.orEmpty()
        if (neu.isNotEmpty()) bauten.filter { eintrag -> neu.any { route ->
            (eintrag.aktion as SpielAktion.FrachtschiffBauen).hafen in listOf(route.hafenA, route.hafenB)
        } }.mapTo(schutz) { it.id }
        return schutz
    }
}

internal fun Map<Rohstoff, Int>.plusMengen(andere: Map<Rohstoff, Int>, faktor: Int = 1): Map<Rohstoff, Int> =
    toMutableMap().also { neu ->
        for ((art, menge) in andere) {
            val wert = Math.addExact(neu[art] ?: 0, Math.multiplyExact(faktor, menge))
            if (wert == 0) neu.remove(art) else neu[art] = wert
        }
    }

/** Nur im unverbindlichen Entwurf. Die Lager bleiben bis zur gemeinsamen Abrechnung physisch intakt. */
data class ZugRechnung(
    val spieler: SpielerId,
    val hauptbestand: Map<Rohstoff, Int>,
    /** Unveränderter Pflichtstand, solange noch keine freien Schritte geplant sind. */
    val pflichtBasis: SpielZustand? = null,
    val vorgemerkt: Geld = Geld.NULL,
    val historischeZinszahlung: Boolean = false,
    val historischeGleisnutzung: Boolean = false,
    val quelle: KartenEcke? = null,
    val bewegungen: Map<KartenEcke?, Map<Rohstoff, Int>> = emptyMap(),
    val unversorgt: Set<KartenEcke> = emptySet(),
    val historischeHafenpunkte: Boolean = false,
) {
    internal fun buchen(s: SpielZustand, mengen: Map<Rohstoff, Int>, faktor: Int): SpielZustand {
        val neu = copy(bewegungen = bewegungen + (quelle to bewegungen[quelle].orEmpty().plusMengen(mengen, faktor)))
        return neu.spiegel(s.copy(entwurf = neu))
    }

    internal fun hafenpunkte(s: SpielZustand) = Verkehrsnetz(s, spieler).let { it.punkte(it.ort(quelle)) }

    internal fun bestand(s: SpielZustand, netz: Verkehrsnetz, ort: KartenEcke?, mitPlan: Boolean = true): Map<Rohstoff, Int> {
        var summe = if (ort == null) s.lagerwirtschaft?.hauptbestaende?.get(spieler) ?: hauptbestand else emptyMap()
        for (lager in lager(s, netz, ort)) summe = summe.plusMengen(lager.bestand)
        for (lager in s.zonenLager) if (lager.spieler == spieler && netz.ort(lager.standort) == ort)
            summe = summe.plusMengen(lager.bestand)
        if (mitPlan) for ((ortsteil, delta) in bewegungen) if (netz.ort(ortsteil) == ort)
            summe = summe.plusMengen(delta)
        return summe
    }

    private fun lager(s: SpielZustand, netz: Verkehrsnetz, ort: KartenEcke?) =
        s.lagerwirtschaft?.gebaeude.orEmpty().filter { it.besitzer == spieler && netz.ort(it.standort) == ort &&
            s.karte?.belegung?.felderNachPosition?.get(it.feld)?.zustand != AnlagenZustand.ZERSTOERT }
            .sortedWith(compareBy({ it.standort }, { it.feld.zeile }, { it.feld.spalte }, { it.feld.haelfte }))

    internal fun spiegel(s: SpielZustand): SpielZustand {
        val netz = Verkehrsnetz(s, spieler)
        val rohstoffe = bestand(s, netz, netz.ort(quelle))
        return s.copy(spieler = s.spieler.map { if (it.id == spieler) it.copy(rohstoffe = rohstoffe) else it })
    }

    internal fun ueberschuesse(s: SpielZustand): List<LagerUeberschuss> {
        if (s.lagerwirtschaft == null) return emptyList()
        val netz = Verkehrsnetz(s, spieler)
        return netz.bereiche.keys.mapNotNull { ort ->
            val bestand = bestand(s, netz, ort)
            val platz = lager(s, netz, ort).size * LAGER_KAPAZITAET + if (ort == null) HAUPTLAGER_KAPAZITAET else 0
            val rest = bestand.values.sumOf { it.coerceAtLeast(0).toLong() } - platz
            if (rest > 0) LagerUeberschuss(ort, rest.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), bestand) else null
        }
    }

    internal fun lagerVorschau(s: SpielZustand): List<LagerOrtBestand> {
        val verteilt = verteilen(s, vorschau = true)
        return LagerAuswertung.lager(LagerRegelwerk.beuteEinlagern(verteilt, spieler), spieler)
    }

    internal fun verteilen(s: SpielZustand): SpielZustand = verteilen(s, vorschau = false)

    /** Vorhandene Bestände am Ort belassen. Nur die Nettodifferenz entnehmen oder einlagern. */
    private fun verteilen(s: SpielZustand, vorschau: Boolean): SpielZustand {
        val netz = Verkehrsnetz(s, spieler)
        var neu = s.copy(entwurf = null, zonenLager = s.zonenLager.filterNot { it.spieler == spieler })
        for (ort in netz.bereiche.keys) {
            val geplant = bestand(s, netz, ort)
            // Auch ein unfertiger Plan zeigt nur Waren, die tatsächlich Platz finden.
            val ziel = if (vorschau) geplant.filterValues { it > 0 } else geplant
            require(ziel.values.all { it >= 0 }) { "Ungedeckter Rohstoffbedarf." }
            if (s.lagerwirtschaft == null) {
                if (ort == null) neu = neu.copy(spieler = neu.spieler.map { if (it.id == spieler) it.copy(rohstoffe = ziel) else it })
                else if (ziel.isNotEmpty()) neu = neu.copy(zonenLager = neu.zonenLager + ZonenLager(spieler, ort, ziel))
                continue
            }
            val depots = lager(s, netz, ort)
            val orte = buildList<KartenOrt> {
                if (ort == null) add(KartenOrt.Ecke(s.karte?.belegung?.ecken?.firstOrNull {
                    it.besitzer == spieler && it.typ == EckGebaeudeTyp.HAUPTBAHNHOF
                }?.position ?: KartenEcke(0, 0)))
                depots.forEach { add(KartenOrt.Feld(it.feld)) }
            }
            val mengen = buildList {
                if (ort == null) add(s.lagerwirtschaft.hauptbestaende[spieler].orEmpty().toMutableMap())
                depots.forEach { add(it.bestand.toMutableMap()) }
            }
            for (art in Rohstoff.entries) {
                var weg = mengen.sumOf { it[art] ?: 0 } - (ziel[art] ?: 0)
                for (platz in mengen) {
                    if (weg <= 0) break
                    val n = minOf(weg, platz[art] ?: 0)
                    weg -= n
                    if (n > 0) platz[art] = platz.getValue(art) - n
                }
            }
            var rest = ziel
            for (platz in mengen) rest = rest.plusMengen(platz, -1)
            for ((i, platz) in mengen.withIndex()) {
                var frei = (if (orte[i] is KartenOrt.Ecke) HAUPTLAGER_KAPAZITAET else LAGER_KAPAZITAET) - platz.values.sum()
                for (art in Rohstoff.entries) {
                    val n = minOf(frei, rest[art] ?: 0)
                    if (n > 0) {
                        platz[art] = (platz[art] ?: 0) + n
                        rest = rest.plusMengen(mapOf(art to n), -1)
                        frei -= n
                    }
                }
                neu = LagerRegelwerk.setzeBestand(neu, spieler, orte[i], platz.filterValues { it > 0 })
            }
            if (!vorschau) require(rest.isEmpty()) { "Der Lagerplatz reicht nicht aus." }
        }
        return LagerRegelwerk.spiegel(neu, spieler)
    }
}

/** Die Netzänderung wird immer als Ganzes auf dem Host geprüft. */
@Serializable
data class Bereichsauftrag(
    val art: Art,
    val ort: KartenEcke? = null,
    val schritte: Set<String> = emptySet(),
    val ersatz: List<SpielAktion> = emptyList(),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val betrieb: AutomatikBetrieb? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val unterschrift: String? = null,
) {
    @Serializable
    enum class Art {
        WAEHLEN, AUFLOESEN, ERSETZEN, AUTOMATIK_AN, AUTOMATIK_AUS, EINPLANEN, AUSPLANEN,
        RUECKABWICKLUNG, GEGENZEICHNEN, ABBRECHEN
    }
}
