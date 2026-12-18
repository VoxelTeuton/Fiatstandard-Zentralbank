package de.teutonstudio.zentralbank.fachlogik.modell

import kotlinx.serialization.Serializable

/** Die Unterschrift des Schuldners gehört dauerhaft zum Papier. Jeder Besitzerwechsel hat eigene Zeichnungen. */
@Serializable
data class AnleiheZeichnung(val emittent: String, val vertrag: AnleiheUnterschriften) {
    init { require(Unterschrift.gueltig(emittent)) { "Die Unterschrift des Emittenten fehlt." } }
}

@Serializable
data class AnleiheUnterschriften(val verkaeufer: String, val kaeufer: String) {
    init {
        require(Unterschrift.gueltig(verkaeufer) && Unterschrift.gueltig(kaeufer)) {
            "Verkäufer und Käufer müssen den Anleihenvertrag unterschreiben."
        }
    }

    companion object {
        const val BANK = "Geschäftsbank"
    }
}

@Serializable
data class AnleiheVertrag(
    val anleihe: Anleihe,
    val verkaeufer: KontoId,
    val kaeufer: KontoId,
    val preis: Geld,
    val runde: Int,
    val unterschriften: AnleiheUnterschriften,
    val abgeloest: AnleiheId? = null,
) {
    init {
        require(verkaeufer != KontoId.Bank || unterschriften.verkaeufer == AnleiheUnterschriften.BANK)
        require(kaeufer != KontoId.Bank || unterschriften.kaeufer == AnleiheUnterschriften.BANK)
    }
}
