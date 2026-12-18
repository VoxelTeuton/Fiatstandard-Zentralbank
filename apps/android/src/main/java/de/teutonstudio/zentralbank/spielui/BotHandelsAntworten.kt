package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Immutable Spielstand-Listen werden über ihre Referenz unterschieden, damit
 * Compose für einen Auftrag nicht die gesamte Angebotshistorie vergleichen muss. */
internal class BotAntwortQuelle(
    val spieler: List<Spieler>,
    val ausgeschiedene: Set<SpielerId>,
    val angebote: List<HandelsAngebot>,
    val nurDirekt: Boolean = false,
) {
    override fun equals(other: Any?): Boolean = other is BotAntwortQuelle &&
        nurDirekt == other.nurDirekt && spieler === other.spieler && ausgeschiedene === other.ausgeschiedene && angebote === other.angebote
    override fun hashCode(): Int = (System.identityHashCode(spieler) * 31 +
        System.identityHashCode(ausgeschiedene)) * 31 + System.identityHashCode(angebote)
}

internal data class BotHandelsAntwort(val angebot: HandelsAngebot, val mensch: Spieler)

private data class AntwortBlock(val angebot: HandelsAngebot, val menschIndex: Int, val ende: Int)

/** Ein Block je Angebot; Sammelangebote teilen die kleine Empfängerliste.
 * Erst ein angeforderter Listenplatz erzeugt dessen konkrete Antwortzeile. */
private class BotAntwortIndex(
    private val bloecke: List<AntwortBlock>,
    private val menschen: List<Spieler>,
) : AbstractList<BotHandelsAntwort>() {
    override val size: Int = bloecke.lastOrNull()?.ende ?: 0
    override fun get(index: Int): BotHandelsAntwort {
        if (index < 0 || index >= size) throw IndexOutOfBoundsException("Index $index, Größe $size")
        var links = 0
        var rechts = bloecke.lastIndex
        while (links < rechts) {
            val mitte = (links + rechts).ushr(1)
            if (index < bloecke[mitte].ende) rechts = mitte else links = mitte + 1
        }
        val block = bloecke[links]
        val start = if (links == 0) 0 else bloecke[links - 1].ende
        return BotHandelsAntwort(block.angebot, menschen[if (block.menschIndex < 0) index - start else block.menschIndex])
    }
}

internal suspend fun botHandelsAntworten(quelle: BotAntwortQuelle): List<BotHandelsAntwort> =
    withContext(Dispatchers.Default) {
        ensureActive()
        val botIds = quelle.spieler.filter { it.steuerung == SpielerSteuerung.BOT }.map { it.id }.toSet()
        val menschen = quelle.spieler.filter { it.steuerung == SpielerSteuerung.MENSCH && it.id !in quelle.ausgeschiedene }
        if (botIds.isEmpty() || menschen.isEmpty()) return@withContext emptyList()
        val bloecke = ArrayList<AntwortBlock>()
        var ende = 0
        for (angebot in quelle.angebote) {
            ensureActive()
            if (angebot.status != HandelsAngebotStatus.OFFEN || angebot.anbieter !in botIds) continue
            if (quelle.nurDirekt && angebot.empfaenger == null) continue
            val menschIndex = if (angebot.empfaenger == null) -1 else menschen.indexOfFirst { it.id == angebot.empfaenger }
            if (angebot.empfaenger != null && menschIndex < 0) continue
            ende = Math.addExact(ende, if (menschIndex < 0) menschen.size else 1)
            bloecke.add(AntwortBlock(angebot, menschIndex, ende))
        }
        ensureActive()
        BotAntwortIndex(bloecke, menschen)
    }
