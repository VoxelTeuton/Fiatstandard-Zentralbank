package de.teutonstudio.zentralbank.fachlogik.modell

import java.math.BigInteger
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.jsonPrimitive

/** Exakter Centbetrag mit verlustfreier Dezimalstring-Serialisierung. */
@Serializable(with = GeldDezimalstringSerializer::class)
data class Geld(
    val centWert: BigInteger,
) : Comparable<Geld> {
    /** Geprüfte Kompatibilitätsansicht für Adapter, die noch einen Long benötigen. */
    val cent: Long
        get() = centWert.longValueExact()

    val dezimalCent: String
        get() = centWert.toString()

    override fun compareTo(other: Geld): Int = centWert.compareTo(other.centWert)

    operator fun plus(other: Geld): Geld = Geld(centWert + other.centWert)

    operator fun minus(other: Geld): Geld = Geld(centWert - other.centWert)

    operator fun unaryMinus(): Geld = Geld(-centWert)

    operator fun times(faktor: Long): Geld = Geld(centWert * faktor.toBigInteger())

    operator fun times(faktor: Int): Geld = this * faktor.toLong()

    fun geteiltDurch(divisor: Int): Geld {
        require(divisor > 0) { "Geld kann nur durch eine positive Zahl geteilt werden." }
        return Geld(centWert / divisor.toBigInteger())
    }

    fun istNegativ(): Boolean = centWert.signum() < 0

    fun istNull(): Boolean = centWert.signum() == 0

    fun zuMarkString(): String {
        val vorzeichen = if (istNegativ()) "-" else ""
        val absolut = centWert.abs()
        val mark = absolut / CENT_PRO_MARK.toBigInteger()
        val centRest = absolut % CENT_PRO_MARK.toBigInteger()
        return "$vorzeichen$mark,${centRest.toString().padStart(2, '0')} ℳ"
    }

    companion object {
        const val CENT_PRO_MARK: Long = 100L

        val NULL: Geld = Geld(BigInteger.ZERO)

        fun cent(cent: Long): Geld = Geld(cent.toBigInteger())

        fun cent(cent: BigInteger): Geld = Geld(cent)

        fun cent(dezimal: String): Geld = Geld(dezimal.toBigInteger())

        fun mark(mark: Long): Geld = Geld(mark.toBigInteger() * CENT_PRO_MARK.toBigInteger())
    }
}

object GeldDezimalstringSerializer : KSerializer<Geld> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("GeldCentDezimalstring", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: Geld) {
        encoder.encodeString(value.dezimalCent)
    }

    override fun deserialize(decoder: Decoder): Geld = if (decoder is JsonDecoder) {
        // Numerische Werte werden nur noch gelesen, damit ein alter Spielstand anschließend
        // anhand seiner Engine-Version verständlich als inkompatibel gemeldet werden kann.
        Geld.cent(decoder.decodeJsonElement().jsonPrimitive.content)
    } else {
        Geld.cent(decoder.decodeString())
    }
}

operator fun Long.times(geld: Geld): Geld = geld * this

operator fun Int.times(geld: Geld): Geld = geld * this
