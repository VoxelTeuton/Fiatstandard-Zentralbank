package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheUnterschriften
import de.teutonstudio.zentralbank.fachlogik.modell.Unterschrift
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.AnleihenAngebot
import de.teutonstudio.zentralbank.fachlogik.modell.Handelsbeleg
import de.teutonstudio.zentralbank.fachlogik.modell.frei
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.HandelsAngebot
import de.teutonstudio.zentralbank.fachlogik.planung.Verkehrsnetz
import de.teutonstudio.zentralbank.fachlogik.planung.ZugRechnung
import de.teutonstudio.zentralbank.fachlogik.planung.plusMengen
import de.teutonstudio.zentralbank.fachlogik.modell.HandelsAngebotStatus
import de.teutonstudio.zentralbank.fachlogik.modell.KontoId
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId

internal object AngebotsRegelwerk {
    fun handelsangebotErstellen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.HandelsangebotErstellt,
    ): SpielZustand {
        val angebot = ereignis.angebot
        pruefeNeuesAngebot(zustand, angebot.anbieter, angebot.empfaenger)
        pruefeHandelsbereich(zustand, angebot)
        require(angebot.id.wert == zustand.naechsteAngebotsNummer) {
            "Die Handelsangebot-ID wurde nicht vom Spielkern vergeben."
        }
        require(angebot.angeboteneRohstoffe.values.all { it > 0 }) {
            "Angebotene Rohstoffmengen müssen positiv sein."
        }
        require(angebot.geforderteRohstoffe.values.all { it > 0 }) {
            "Geforderte Rohstoffmengen müssen positiv sein."
        }
        require(angebot.angebotenerGeldbetrag >= Geld.NULL && angebot.geforderterGeldbetrag >= Geld.NULL) {
            "Geldbeträge eines Angebots dürfen nicht negativ sein."
        }
        require(
            angebot.angeboteneRohstoffe.isNotEmpty() || angebot.angebotenerGeldbetrag > Geld.NULL,
        ) { "Ein Handelsangebot muss eine Leistung anbieten." }
        require(
            angebot.geforderteRohstoffe.isNotEmpty() || angebot.geforderterGeldbetrag > Geld.NULL,
        ) { "Ein Handelsangebot muss eine Gegenleistung fordern." }
        require(angebot.kuerzel.length <= 2048)
        angebot.mindestabnahme?.let { minimum ->
            val menge = angebot.angeboteneRohstoffe.values.singleOrNull()
            require(zustand.mk3 && menge != null && minimum in 1..menge &&
                angebot.geforderteRohstoffe.isEmpty() && angebot.angebotenerGeldbetrag.istNull() &&
                angebot.geforderterGeldbetrag.centWert.mod(menge.toBigInteger()).signum() == 0) {
                "Teilverkauf braucht eine Ware, eine gültige Mindestmenge und einen centgenauen Stückpreis."
            }
        }
        val basis = angebot.gegenangebotZu?.let { id ->
            val alt = zustand.handelsAngebote.single { it.id == id }
            require(zustand.mk3 && alt.empfaenger == angebot.anbieter && alt.anbieter == angebot.empfaenger) {
                "Ein Gegenangebot gehört zu denselben beiden Parteien."
            }
            pruefeAntwort(alt, angebot.anbieter)
            zustand.handelsstatusAendern(alt, HandelsAngebotStatus.ABGELEHNT)
        } ?: zustand
        return basis.copy(
            handelsAngebote = (basis.handelsAngebote + angebot).sortedBy { it.id.wert },
            naechsteAngebotsNummer = zustand.naechsteAngebotsNummer + 1L,
        )
    }

    fun handelsangebotAnnehmen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.HandelsangebotAngenommen,
    ): SpielZustand {
        val original = zustand.handelsAngebote.firstOrNull { it.id == ereignis.angebot }
            ?: error("Das Handelsangebot existiert nicht.")
        pruefeAntwort(original, ereignis.angenommenVon)
        require(ereignis.kuerzel.length <= 2048)
        var rest = original.copy(status = HandelsAngebotStatus.ANGENOMMEN)
        val angebot = ereignis.teilmenge?.let { menge ->
            val minimum = requireNotNull(original.mindestabnahme) { "Nur Komplettverkauf erlaubt." }
            val (ware, vorrat) = original.angeboteneRohstoffe.entries.single()
            require(zustand.mk3 && menge in minimum..vorrat) { "Diese Teilmenge ist nicht mehr verfügbar." }
            val preis = original.geforderterGeldbetrag.geteiltDurch(vorrat)
            if (vorrat > menge) rest = original.copy(
                angeboteneRohstoffe = mapOf(ware to vorrat - menge),
                geforderterGeldbetrag = preis * (vorrat - menge),
                status = if (vorrat - menge < minimum) HandelsAngebotStatus.ABGELAUFEN else HandelsAngebotStatus.OFFEN,
            )
            original.copy(angeboteneRohstoffe = mapOf(ware to menge), geforderterGeldbetrag = preis * menge)
        } ?: original
        if (zustand.mk3 && zustand.entwurf?.spieler != ereignis.angenommenVon) {
            val frei = zustand.frei(ereignis.angenommenVon)
            require((angebot.geforderterGeldbetrag.istNull() || frei.geld >= angebot.geforderterGeldbetrag) && angebot.geforderteRohstoffe.all {
                (art, menge) -> frei.rohstoffe.getOrDefault(art, 0) >= menge
            }) { "Die Gegenleistung ist nicht gedeckt." }
        }
        pruefeHandelsbereich(zustand, angebot)
        val ort = angebot.bereich
        var danach = zustand
        if (ort != null && zustand.entwurf?.spieler != angebot.anbieter) {
            // Der Anbieter ist außerhalb seines Zugs. Seine Warenbewegungen
            // werden zusammen am vereinbarten Ort verrechnet.
            val id = angebot.anbieter
            val bestand = zustand.spieler.single { it.id == id }.rohstoffe
            val delta = angebot.geforderteRohstoffe.plusMengen(angebot.angeboteneRohstoffe, -1)
            val abrechnung = ZugRechnung(id, bestand, bewegungen = mapOf(ort to delta))
            danach = abrechnung.verteilen(zustand).copy(entwurf = zustand.entwurf)
            if (angebot.angeboteneRohstoffe.isNotEmpty()) danach = RohstoffRegelwerk.rohstoffeBuchen(
                danach, ereignis.angenommenVon, angebot.angeboteneRohstoffe, 1)
            if (angebot.geforderteRohstoffe.isNotEmpty()) danach = RohstoffRegelwerk.rohstoffeBuchen(
                danach, ereignis.angenommenVon, angebot.geforderteRohstoffe, -1)
        } else {
            danach = rohstoffeUebertragen(danach, angebot.anbieter, ereignis.angenommenVon, angebot.angeboteneRohstoffe)
            danach = rohstoffeUebertragen(danach, ereignis.angenommenVon, angebot.anbieter, angebot.geforderteRohstoffe)
        }
        if (angebot.angebotenerGeldbetrag > Geld.NULL) {
            danach = FinanzRegelwerk.geldUebertragen(
                danach,
                KontoId.Spieler(angebot.anbieter),
                KontoId.Spieler(ereignis.angenommenVon),
                angebot.angebotenerGeldbetrag,
            )
        }
        if (angebot.geforderterGeldbetrag > Geld.NULL) {
            danach = FinanzRegelwerk.geldUebertragen(
                danach,
                KontoId.Spieler(ereignis.angenommenVon),
                KontoId.Spieler(angebot.anbieter),
                angebot.geforderterGeldbetrag,
            )
        }
        val reinerVerkauf = angebot.angeboteneRohstoffe.size == 1 && angebot.geforderteRohstoffe.isEmpty() &&
            angebot.angebotenerGeldbetrag == Geld.NULL && angebot.geforderterGeldbetrag > Geld.NULL
        val reinerKauf = angebot.geforderteRohstoffe.size == 1 && angebot.angeboteneRohstoffe.isEmpty() &&
            angebot.geforderterGeldbetrag == Geld.NULL && angebot.angebotenerGeldbetrag > Geld.NULL
        if (reinerVerkauf || reinerKauf) {
            val (r, q) = (if (reinerVerkauf) angebot.angeboteneRohstoffe else angebot.geforderteRohstoffe).entries.single()
            val preis = if (reinerVerkauf) angebot.geforderterGeldbetrag else angebot.angebotenerGeldbetrag
            danach = HandelsRegelwerk.run { danach.marktpreisBeobachten(r, preis, q) }
        }
        if (!zustand.mk3) return danach.handelsstatusAendern(angebot, HandelsAngebotStatus.ANGENOMMEN)
        val zug = requireNotNull(zustand.zugStatus)
        val nummer = "H-${zustand.rundenzähler}-${angebot.id.wert.toString().padStart(2, '0')}"
        val urkunde = if (original.mindestabnahme == null) nummer else {
            val vergeben = zustand.handelsbelege.filter { it.leistung.id == angebot.id }.mapTo(hashSetOf()) { it.nummer }
            var teil = vergeben.size + 1
            while ("$nummer-$teil" in vergeben || "$nummer-$teil" in zustand.aufgehobeneTeilverkaeufe) teil++
            "$nummer-$teil"
        }
        val beleg = Handelsbeleg(urkunde,
            zustand.rundenzähler, zug.zugId, zug.phase, angebot.copy(status = HandelsAngebotStatus.ANGENOMMEN),
            ereignis.angenommenVon, ereignis.kuerzel)
        return danach.copy(
            handelsAngebote = danach.handelsAngebote.map { if (it.id == angebot.id) rest else it },
            handelsbelege = danach.handelsbelege + beleg,
        )
    }

    fun handelsangebotAblehnen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.HandelsangebotAbgelehnt,
    ): SpielZustand {
        val angebot = zustand.handelsAngebote.firstOrNull { it.id == ereignis.angebot }
            ?: error("Das Handelsangebot existiert nicht.")
        pruefeAntwort(angebot, ereignis.abgelehntVon)
        return zustand.handelsstatusAendern(angebot, HandelsAngebotStatus.ABGELEHNT)
    }

    fun handelsangebotZurueckziehen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.HandelsangebotZurueckgezogen,
    ): SpielZustand {
        val angebot = zustand.handelsAngebote.firstOrNull { it.id == ereignis.angebot }
            ?: error("Das Handelsangebot existiert nicht.")
        require(angebot.status == HandelsAngebotStatus.OFFEN) { "Das Angebot ist nicht mehr offen." }
        require(angebot.anbieter == ereignis.spieler) { "Nur der Anbieter darf zurückziehen." }
        return zustand.handelsstatusAendern(angebot, HandelsAngebotStatus.ZURUECKGEZOGEN)
    }

    fun anleihenangebotErstellen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.AnleihenangebotErstellt,
    ): SpielZustand {
        val angebot = ereignis.angebot
        require(Unterschrift.gueltig(angebot.verkaeuferZeichen) ||
            angebot.verkaeuferZeichen.isEmpty() && zustand.anleihen[angebot.anleihe]?.emittentenZeichen.isNullOrEmpty()) {
            "Die Unterschrift des Verkäufers fehlt."
        }

        pruefeNeuesAngebot(zustand, angebot.anbieter, angebot.empfaenger)
        require(angebot.id.wert == zustand.naechsteAngebotsNummer) {
            "Die Anleihenangebot-ID wurde nicht vom Spielkern vergeben."
        }
        require(angebot.preis > Geld.NULL) { "Der Anleihepreis muss positiv sein." }
        require(angebot.anleihe in zustand.spieler.getValue(angebot.anbieter).anleihen) {
            "Der Anbieter besitzt die angebotene Anleihe nicht."
        }
        return zustand.copy(
            anleihenAngebote = (zustand.anleihenAngebote + angebot).sortedBy { it.id.wert },
            naechsteAngebotsNummer = zustand.naechsteAngebotsNummer + 1L,
        )
    }

    fun anleihenangebotAnnehmen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.AnleihenangebotAngenommen,
    ): SpielZustand {
        val angebot = zustand.anleihenAngebote.firstOrNull { it.id == ereignis.angebot }
            ?: error("Das Anleihenangebot existiert nicht.")
        pruefeAntwort(angebot, ereignis.angenommenVon)
        val danach = AnleihenRegelwerk.anleiheVerkaufen(
            zustand,
            SpielEreignis.AnleiheVerkauft(
                anleihe = angebot.anleihe,
                verkaeufer = angebot.anbieter,
                kaeufer = KontoId.Spieler(ereignis.angenommenVon),
                preis = angebot.preis,
                unterschriften = if (angebot.verkaeuferZeichen.isEmpty() && ereignis.kaeuferZeichen.isEmpty()) null
                    else AnleiheUnterschriften(angebot.verkaeuferZeichen, ereignis.kaeuferZeichen),
            ),
        )
        return danach.anleihenstatusAendern(angebot, HandelsAngebotStatus.ANGENOMMEN)
    }

    fun anleihenangebotAblehnen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.AnleihenangebotAbgelehnt,
    ): SpielZustand {
        val angebot = zustand.anleihenAngebote.firstOrNull { it.id == ereignis.angebot }
            ?: error("Das Anleihenangebot existiert nicht.")
        pruefeAntwort(angebot, ereignis.abgelehntVon)
        return zustand.anleihenstatusAendern(angebot, HandelsAngebotStatus.ABGELEHNT)
    }

    fun anleihenangebotZurueckziehen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.AnleihenangebotZurueckgezogen,
    ): SpielZustand {
        val angebot = zustand.anleihenAngebote.firstOrNull { it.id == ereignis.angebot }
            ?: error("Das Anleihenangebot existiert nicht.")
        require(angebot.status == HandelsAngebotStatus.OFFEN) { "Das Angebot ist nicht mehr offen." }
        require(angebot.anbieter == ereignis.spieler) { "Nur der Anbieter darf zurückziehen." }
        return zustand.anleihenstatusAendern(angebot, HandelsAngebotStatus.ZURUECKGEZOGEN)
    }

    fun angeboteAblaufen(
        zustand: SpielZustand,
        ereignis: SpielEreignis.AngeboteAbgelaufen,
    ): SpielZustand = zustand.copy(
        handelsAngebote = zustand.handelsAngebote.map { angebot ->
            if (angebot.id in ereignis.handelsangebote && angebot.status == HandelsAngebotStatus.OFFEN) {
                angebot.copy(status = HandelsAngebotStatus.ABGELAUFEN)
            } else angebot
        },
        anleihenAngebote = zustand.anleihenAngebote.map { angebot ->
            if (angebot.id in ereignis.anleihenangebote && angebot.status == HandelsAngebotStatus.OFFEN) {
                angebot.copy(status = HandelsAngebotStatus.ABGELAUFEN)
            } else angebot
        },
    )

    private fun pruefeNeuesAngebot(
        zustand: SpielZustand,
        anbieter: SpielerId,
        empfaenger: SpielerId?,
    ) {
        require(anbieter in zustand.spieler.map { it.id }) { "Unbekannter Anbieter." }
        require(empfaenger == null || empfaenger in zustand.spieler.map { it.id }) {
            "Unbekannter Empfänger."
        }
        require(empfaenger != anbieter) { "Ein Angebot kann nicht an den Anbieter selbst gehen." }
    }

    private fun pruefeAntwort(angebot: HandelsAngebot, spieler: SpielerId) {
        require(angebot.status == HandelsAngebotStatus.OFFEN) { "Das Angebot ist nicht mehr offen." }
        require(spieler != angebot.anbieter) { "Der Anbieter kann sein eigenes Angebot nicht annehmen." }
        require(angebot.empfaenger == null || angebot.empfaenger == spieler) {
            "Das Angebot richtet sich an einen anderen Spieler."
        }
    }

    private fun pruefeAntwort(angebot: AnleihenAngebot, spieler: SpielerId) {
        require(angebot.status == HandelsAngebotStatus.OFFEN) { "Das Angebot ist nicht mehr offen." }
        require(spieler != angebot.anbieter) { "Der Anbieter kann sein eigenes Angebot nicht annehmen." }
        require(angebot.empfaenger == null || angebot.empfaenger == spieler) {
            "Das Angebot richtet sich an einen anderen Spieler."
        }
    }

    private fun pruefeHandelsbereich(zustand: SpielZustand, angebot: HandelsAngebot) {
        val ort = angebot.bereich ?: return
        val netz = Verkehrsnetz(zustand, angebot.anbieter)
        val gruppe = netz.ort(ort)
        require(zustand.einzelzug && netz.kennt(ort) && (gruppe == null || netz.punkte(gruppe, nurVersorgte = false) > 0)) {
            "Zum Handel benötigt dieser Bereich einen freien Hafen mit Zugang zum offenen Meer."
        }
    }

    private fun rohstoffeUebertragen(
        zustand: SpielZustand,
        von: SpielerId,
        an: SpielerId,
        mengen: Map<de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff, Int>,
    ): SpielZustand {
        if (mengen.isEmpty()) return zustand
        val nachAbgabe = RohstoffRegelwerk.rohstoffeBuchen(zustand, von, mengen, -1)
        return RohstoffRegelwerk.rohstoffeBuchen(nachAbgabe, an, mengen, 1)
    }

    private fun SpielZustand.handelsstatusAendern(
        angebot: HandelsAngebot,
        status: HandelsAngebotStatus,
    ): SpielZustand = copy(
        handelsAngebote = handelsAngebote.map { kandidat ->
            if (kandidat.id == angebot.id) kandidat.copy(status = status) else kandidat
        },
    )

    private fun SpielZustand.anleihenstatusAendern(
        angebot: AnleihenAngebot,
        status: HandelsAngebotStatus,
    ): SpielZustand = copy(
        anleihenAngebote = anleihenAngebote.map { kandidat ->
            if (kandidat.id == angebot.id) kandidat.copy(status = status) else kandidat
        },
    )

    private fun List<de.teutonstudio.zentralbank.fachlogik.modell.Spieler>.getValue(
        id: SpielerId,
    ) = firstOrNull { it.id == id } ?: error("Unbekannter Spieler: ${id.wert}.")
}
