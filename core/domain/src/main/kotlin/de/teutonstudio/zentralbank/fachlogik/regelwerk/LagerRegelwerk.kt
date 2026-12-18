package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.LagerAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.LagerAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.LagerOrtBestand
import de.teutonstudio.zentralbank.fachlogik.auswertung.karteMitHandelswegen
import de.teutonstudio.zentralbank.fachlogik.auswertung.summeRohstoffe
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*

internal object LagerRegelwerk {
    fun initialisiere(zustand: SpielZustand): SpielZustand {
        val lager = zustand.lagerwirtschaft ?: return zustand
        if (lager.hauptbestaende.size == zustand.spieler.size) return zustand
        val bestaende = zustand.spieler.associate { it.id to (lager.hauptbestaende[it.id] ?: it.rohstoffe) }
        return zustand.copy(lagerwirtschaft = lager.copy(hauptbestaende = bestaende))
    }

    fun spiegel(zustand: SpielZustand, spieler: SpielerId): SpielZustand {
        if (zustand.entwurf?.spieler == spieler) return zustand.entwurf.spiegel(zustand)
        val lager = zustand.lagerwirtschaft ?: return zustand
        val erreichbar = LagerAuswertung.lager(zustand, spieler).filter { it.angeschlossen }
        val summe = if (zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL)
            lager.hauptbestaende[spieler].orEmpty() else erreichbar.map(LagerOrtBestand::bestand).summeRohstoffe()
        return SpielerRegelwerk.aendereSpieler(zustand, spieler) { it.copy(rohstoffe = summe) }
    }

    fun netzAbgleichen(vorher: SpielZustand, nachher: SpielZustand): SpielZustand {
        if (vorher.karte === nachher.karte && vorher.konflikte === nachher.konflikte &&
            vorher.zugStatus?.prozug?.oelabholungen === nachher.zugStatus?.prozug?.oelabholungen) return nachher
        val lager = nachher.lagerwirtschaft ?: return nachher.entwurf?.spiegel(nachher) ?: nachher
        val belegungen = nachher.karte?.belegung?.felderNachPosition
        val vorhanden = lager.gebaeude.filter {
            val anlage = belegungen?.get(it.feld)
            anlage != null && anlage.anlage == FeldAnlage.Wirtschaftsregion(BauteilTyp.LAGER) && anlage.zustand != AnlagenZustand.ZERSTOERT
        }
        val ecken = nachher.karte?.belegung?.eckenNachPosition.orEmpty()
        val eroberteFeldanlagen = lager.eroberteFeldanlagen.filter { it.feld in belegungen.orEmpty() && it.standort in ecken }
        val aktualisiert = if (vorhanden.size == lager.gebaeude.size &&
            eroberteFeldanlagen.size == lager.eroberteFeldanlagen.size) nachher else
            nachher.copy(lagerwirtschaft = lager.copy(gebaeude = vorhanden, eroberteFeldanlagen = eroberteFeldanlagen))
        val mitProzug = prozugNetzAbgleichen(aktualisiert)
        return mitProzug.spieler.fold(mitProzug) { stand, spieler -> spiegel(stand, spieler.id) }
    }

    private fun prozugNetzAbgleichen(zustand: SpielZustand): SpielZustand {
        val zug = zustand.zugStatus?.takeIf { it.phase == ZugPhase.Prozug && it.prozug.begonnen } ?: return zustand
        val karte = zustand.karteMitHandelswegen() ?: return zustand
        val verbunden = KartenAuswertung.verwaltungswege(karte, zug.spieler, zustand.konflikte).keys
        val getrennt = zug.prozug.verwaltungsVerpflichtungen.mapNotNullTo(linkedSetOf()) { pflicht ->
            pflicht.id.ecke.takeUnless(verbunden::contains)
        }
        val uebertraege = zustand.zonenLager.filter { it.spieler == zug.spieler && it.standort in verbunden }
        if (getrennt == zug.prozug.abgetrennteStandorte && uebertraege.isEmpty()) return zustand
        val aktualisiert = zustand.copy(
            zonenLager = zustand.zonenLager - uebertraege.toSet(),
            zugStatus = zug.copy(prozug = zug.prozug.copy(
                abgetrennteStandorte = getrennt,
                uebertrageneZonenlager = zug.prozug.uebertrageneZonenlager + uebertraege,
            )),
        )
        return if (uebertraege.isEmpty()) aktualisiert
            else bucheReich(aktualisiert, zug.spieler, uebertraege.map { it.bestand }.summeRohstoffe(), 1)
    }

    fun bucheReich(zustand: SpielZustand, spieler: SpielerId, mengen: Map<Rohstoff, Int>, faktor: Int): SpielZustand {
        val lager = requireNotNull(zustand.lagerwirtschaft)
        val haupt = lager.hauptbestaende.getValue(spieler)
        val erreichbar = LagerAuswertung.lager(zustand, spieler).filter { it.angeschlossen }
        require(zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL || erreichbar.any { it.ort is KartenOrt.Ecke }) {
            "Der Hauptbahnhof ist nicht erreichbar."
        }
        if (faktor > 0) {
            val gesammelt = zustand.copy(lagerwirtschaft = lager.copy(
                hauptbestaende = lager.hauptbestaende + (spieler to aendere(haupt, mengen, 1)),
            ))
            if (zustand.zugStatus?.let { it.spieler == spieler && it.phase != ZugPhase.Epizug } == true) {
                return spiegel(gesammelt, spieler)
            }
            return reichEinlagern(gesammelt, spieler)
        }
        val hauptAbgabe = mengen.mapValues { (art, menge) -> minOf(menge, haupt.getOrDefault(art, 0)) }
        val erstHaupt = zustand.copy(lagerwirtschaft = lager.copy(
            hauptbestaende = lager.hauptbestaende + (spieler to aendere(haupt, hauptAbgabe, -1)),
        ))
        return spiegel(entnehme(erstHaupt, erreichbar.filter { it.ort is KartenOrt.Feld },
            aendere(mengen, hauptAbgabe, -1)), spieler)
    }

    fun bucheLokal(
        zustand: SpielZustand, spieler: SpielerId, standort: KartenEcke, mengen: Map<Rohstoff, Int>, faktor: Int,
    ): SpielZustand {
        val gepuffert = puffer(zustand, spieler, standort)
        if (faktor > 0) return setzePuffer(zustand, spieler, standort, aendere(gepuffert, mengen, 1))
        val vomPuffer = mengen.mapValues { (art, menge) -> minOf(menge, gepuffert.getOrDefault(art, 0)) }
        val rest = aendere(mengen, vomPuffer, -1)
        val lager = LagerAuswertung.lager(zustand, spieler).filter { it.standort == standort && !it.angeschlossen }
        return entnehme(setzePuffer(zustand, spieler, standort, aendere(gepuffert, vomPuffer, -1)), lager, rest)
    }

    fun abschliessen(zustand: SpielZustand, spieler: SpielerId): SpielZustand {
        if (zustand.lagerwirtschaft == null) return zustand
        var stand = reichEinlagern(zustand, spieler)
        for (puffer in stand.zonenLager.filter { it.spieler == spieler }) {
            stand = lokalEinlagern(stand, spieler, puffer.standort, puffer.bestand)
            stand = setzePuffer(stand, spieler, puffer.standort, emptyMap())
        }
        return beuteEinlagern(stand, spieler)
    }

    internal fun beuteEinlagern(zustand: SpielZustand, spieler: SpielerId): SpielZustand {
        var stand = zustand
        val lager = requireNotNull(stand.lagerwirtschaft)
        val beute = lager.offeneBeute.filter { it.spieler == spieler }
        if (beute.isEmpty()) return stand
        val verluste = mutableListOf<Belagerungsbeute>()
        for (posten in beute) {
            val erreichbar = LagerAuswertung.lager(stand, spieler).filter { it.angeschlossen }
            val (bestaende, rest) = fuelle(stand, erreichbar, posten.mengen)
            stand = bestaende
            if (rest.isNotEmpty()) verluste += posten.copy(mengen = rest)
        }
        val erledigt = requireNotNull(stand.lagerwirtschaft)
        return spiegel(stand.copy(lagerwirtschaft = erledigt.copy(
            offeneBeute = erledigt.offeneBeute - beute.toSet(),
            beuteVerluste = erledigt.beuteVerluste + verluste,
        )), spieler)
    }

    fun lokalEinlagern(zustand: SpielZustand, spieler: SpielerId, standort: KartenEcke, mengen: Map<Rohstoff, Int>): SpielZustand {
        val lokaleLager = LagerAuswertung.lager(zustand, spieler).filter {
            it.standort == standort && !it.angeschlossen
        }
        val (stand, rest) = fuelle(zustand, lokaleLager, mengen)
        require(rest.isEmpty()) { "Für die Rohstoffe fehlt örtlicher Lagerplatz." }
        return stand
    }

    private fun reichEinlagern(zustand: SpielZustand, spieler: SpielerId): SpielZustand {
        val lager = requireNotNull(zustand.lagerwirtschaft)
        val haupt = lager.hauptbestaende.getValue(spieler)
        val physisch = LagerAuswertung.lager(zustand, spieler)
        if (physisch.any { it.ort is KartenOrt.Ecke && !it.angeschlossen }) return spiegel(zustand, spieler)
        val erreichbar = physisch.filter { it.angeschlossen }
        val zentralkapazitaet = erreichbar.firstOrNull { it.ort is KartenOrt.Ecke }?.kapazitaet ?: 0
        val (zentral, rest) = teile(haupt, zentralkapazitaet)
        val zentralGebucht = zustand.copy(lagerwirtschaft = lager.copy(
            hauptbestaende = lager.hauptbestaende + (spieler to zentral),
        ))
        val (gebucht, uebrig) = fuelle(zentralGebucht, erreichbar.filter { it.ort is KartenOrt.Feld }, rest)
        require(uebrig.isEmpty()) { "Der Überschuss muss eingelagert, exportiert oder entsorgt werden." }
        return spiegel(gebucht, spieler)
    }

    fun ausfuehren(zustand: SpielZustand, aktion: LagerAktion): SpielZustand {
        require(zustand.lagerwirtschaft != null) { "Diese Partie verwendet keine Lagerwirtschaft." }
        val zug = requireNotNull(zustand.zugStatus)
        require(zug.spieler == aktion.spieler && zustand.aktiverSpieler == aktion.spieler)
        return when (aktion) {
            is LagerAktion.Verlagern -> {
                require(zug.phase != ZugPhase.Prozug) { "Eine Verlagerung ist erst nach der Gründung möglich." }
                val bericht = LagerAuswertung.verlagerung(zustand, aktion.spieler, aktion.von,
                    aktion.nach, aktion.mengen).getOrThrow()
                require(aktion.erwarteteGebuehr == null || aktion.erwarteteGebuehr == bericht.gebuehr) {
                    "Die Verlagerungsgebühr hat sich geändert. Prüfe den neuen Bericht."
                }
                val bezahlt = if (bericht.gebuehr.istNull()) zustand else FinanzRegelwerk.geldUebertragen(
                    zustand, KontoId.Spieler(aktion.spieler), KontoId.Bank, bericht.gebuehr,
                )
                val lager = LagerAuswertung.lager(bezahlt, aktion.spieler).associateBy { it.ort }
                val quelle = lager.getValue(aktion.von)
                val ziel = lager.getValue(aktion.nach)
                val entnommen = setzeBestand(bezahlt, aktion.spieler, quelle.ort, aendere(quelle.bestand, aktion.mengen, -1))
                spiegel(setzeBestand(entnommen, aktion.spieler, ziel.ort, aendere(ziel.bestand, aktion.mengen, 1)), aktion.spieler)
            }
            is LagerAktion.UeberschussBehandeln -> {
                require(zug.phase != ZugPhase.Epizug && zug.prozug.begonnen)
                ueberschussBehandeln(zustand, aktion)
            }
            is LagerAktion.Pluendern -> {
                require(zug.phase != ZugPhase.Prozug)
                pluendern(zustand, aktion)
            }
        }
    }

    private fun ueberschussBehandeln(zustand: SpielZustand, aktion: LagerAktion.UeberschussBehandeln): SpielZustand {
        val (spieler, standort, export, entsorgen) = aktion
        val mengen = listOf(export, entsorgen).summeRohstoffe()
        require(mengen.isNotEmpty() && (export.values + entsorgen.values).all { it > 0 })
        val ueberschuss = LagerAuswertung.ueberschuesse(zustand, spieler).firstOrNull { it.standort == standort }
            ?: error("Dieser Bereich hat keinen Überschuss.")
        require(mengen.values.sumOf { it.toLong() } <= ueberschuss.menge) {
            "Du kannst höchstens den Lagerüberschuss abgeben."
        }
        require(mengen.all { (art, menge) -> ueberschuss.bestand.getOrDefault(art, 0) >= menge }) {
            "Der Überschussbereich hat nicht genug von diesem Rohstoff."
        }
        require(zustand.einzelzug || standort == null || export.isEmpty()) { "Eine abgetrennte Zone kann nicht exportieren." }
        require(standort != null || entsorgen.none { (art, menge) ->
            LagerAuswertung.moeglicherExport(zustand, spieler, art, menge) != null
        }) { "Exportfähige Überschüsse müssen verkauft werden." }
        var stand = zustand
        for ((art, menge) in export) {
            val preis = LagerAuswertung.moeglicherExport(stand, spieler, art, menge) ?: error("Export für ${art.name} ist nicht möglich.")
            stand = HandelsRegelwerk.mitAuslandHandeln(stand, SpielEreignis.AuslandsHandel(
                spieler, art, menge, preis, AussenhandelsArt.EXPORT, mengenpreis = true,
            ))
        }
        return when {
            entsorgen.isEmpty() -> stand
            stand.entwurf != null -> RohstoffRegelwerk.rohstoffeBuchen(stand, spieler, entsorgen, -1)
            standort == null -> bucheReich(stand, spieler, entsorgen, -1)
            else -> bucheLokal(stand, spieler, standort, entsorgen, -1)
        }
    }

    private fun pluendern(zustand: SpielZustand, aktion: LagerAktion.Pluendern): SpielZustand {
        val siege = zustand.belagerungen.firstOrNull { it.standort == aktion.standort }
            ?: error("Der Standort wird nicht belagert.")
        require(siege.fuehrenderBelagerer == aktion.spieler && siege.letztePluenderungsrunde != zustand.rundenzähler) {
            "Nur der führende Belagerer kann den Standort einmal pro Runde plündern."
        }
        val quelle = LagerAuswertung.lager(zustand, siege.verteidiger).firstOrNull {
            it.ort == aktion.lager && it.standort == aktion.standort
        } ?: error("Dieses Lager gehört nicht zum belagerten Standort.")
        require(aktion.mengen.isNotEmpty() && aktion.mengen.values.all { it > 0 })
        val bestand = aendere(quelle.bestand, aktion.mengen, -1)
        val entnommen = setzeBestand(zustand, siege.verteidiger, quelle.ort, bestand)
        val erreichbar = LagerAuswertung.lager(entnommen, aktion.spieler).filter { it.angeschlossen }
        val (gebucht, rest) = fuelle(entnommen, erreichbar, aktion.mengen)
        require(rest.isEmpty()) { "Die Beute passt nicht in die erreichbaren Lager." }
        return spiegel(gebucht.copy(belagerungen = gebucht.belagerungen.map {
            if (it.standort == siege.standort) it.copy(
                zusatzRunden = it.zusatzRunden + 1, letztePluenderungsrunde = zustand.rundenzähler,
            ) else it
        }), aktion.spieler)
    }

    private fun fuelle(
        zustand: SpielZustand, lager: List<LagerOrtBestand>, mengen: Map<Rohstoff, Int>,
    ): Pair<SpielZustand, Map<Rohstoff, Int>> {
        var stand = zustand
        var rest = mengen
        for (platz in lager) {
            if (rest.isEmpty()) break
            val (passt, verbleibt) = teile(rest, platz.frei)
            val spieler = when (val ort = platz.ort) {
                is KartenOrt.Ecke -> requireNotNull(stand.karte?.belegung?.eckenNachPosition?.get(ort.position)?.besitzer)
                is KartenOrt.Feld -> requireNotNull(stand.lagerwirtschaft?.gebaeude?.first { it.feld == ort.position }?.besitzer)
                is KartenOrt.Kante -> error("Auf einer Kante gibt es kein Lager.")
            }
            stand = setzeBestand(stand, spieler, platz.ort, aendere(platz.bestand, passt, 1))
            rest = verbleibt
        }
        return stand to rest
    }

    private fun entnehme(zustand: SpielZustand, lager: List<LagerOrtBestand>, mengen: Map<Rohstoff, Int>): SpielZustand {
        var stand = zustand
        var rest = mengen
        for (platz in lager) {
            if (rest.isEmpty()) break
            val entnommen = rest.mapValues { (art, menge) -> minOf(menge, platz.bestand.getOrDefault(art, 0)) }
            val spieler = requireNotNull(stand.karte?.belegung?.eckenNachPosition?.get(platz.standort)?.besitzer)
            stand = setzeBestand(stand, spieler, platz.ort, aendere(platz.bestand, entnommen, -1))
            rest = aendere(rest, entnommen, -1)
        }
        require(rest.isEmpty()) { "Die verfügbaren Lager haben nicht genug Vorräte." }
        return stand
    }

    internal fun setzeBestand(zustand: SpielZustand, spieler: SpielerId, ort: KartenOrt, bestand: Map<Rohstoff, Int>): SpielZustand {
        val lager = requireNotNull(zustand.lagerwirtschaft)
        return zustand.copy(lagerwirtschaft = when (ort) {
            is KartenOrt.Ecke -> lager.copy(hauptbestaende = lager.hauptbestaende + (spieler to bestand))
            is KartenOrt.Feld -> lager.copy(gebaeude = lager.gebaeude.map {
                if (it.feld == ort.position) it.copy(bestand = bestand) else it
            })
            is KartenOrt.Kante -> error("Auf einer Kante gibt es kein Lager.")
        })
    }

    private fun puffer(zustand: SpielZustand, spieler: SpielerId, standort: KartenEcke) =
        zustand.zonenLager.firstOrNull { it.spieler == spieler && it.standort == standort }?.bestand.orEmpty()

    private fun setzePuffer(zustand: SpielZustand, spieler: SpielerId, standort: KartenEcke, bestand: Map<Rohstoff, Int>): SpielZustand {
        val andere = zustand.zonenLager.filterNot { it.spieler == spieler && it.standort == standort }
        return zustand.copy(zonenLager = if (bestand.isEmpty()) andere else andere + ZonenLager(spieler, standort, bestand))
    }

    private fun teile(bestand: Map<Rohstoff, Int>, frei: Int): Pair<Map<Rohstoff, Int>, Map<Rohstoff, Int>> {
        var platz = frei
        val passend = buildMap {
            for (art in Rohstoff.entries) {
                val menge = minOf(platz, bestand.getOrDefault(art, 0))
                if (menge > 0) put(art, menge)
                platz -= menge
            }
        }
        return passend to aendere(bestand, passend, -1)
    }

    private fun aendere(bestand: Map<Rohstoff, Int>, mengen: Map<Rohstoff, Int>, faktor: Int): Map<Rohstoff, Int> =
        bestand.toMutableMap().also { neu ->
            for ((art, menge) in mengen) {
                val wert = Math.addExact(neu.getOrDefault(art, 0), faktor * menge)
                require(wert >= 0) { "Im Lager fehlt ${art.name}." }
                if (wert == 0) neu.remove(art) else neu[art] = wert
            }
        }
}
