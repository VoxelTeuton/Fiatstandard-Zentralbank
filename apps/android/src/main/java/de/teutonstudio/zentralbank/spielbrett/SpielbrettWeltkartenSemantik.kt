package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import kotlin.math.roundToInt

/** Barrierefreier Inhalt und Aktionen der vom 3D-Renderer gezeichneten Karten. */
@Composable
internal fun WeltkartenSemantik(
    inhalte: Map<KartenOrt, WeltkartenInhalt>,
    projektionen: State<Map<KartenOrt, Rect>>,
    beiKarte: (KartenOrt) -> Boolean,
    modifier: Modifier = Modifier,
    klickbareOrte: Set<KartenOrt> = emptySet(),
) {
    val karten = remember(inhalte) { inhalte.entries.toList() }
    val ansichtKonfiguration = LocalViewConfiguration.current
    val semantikKonfiguration = remember(ansichtKonfiguration) {
        object : ViewConfiguration by ansichtKonfiguration {
            // Die 3D-Fläche definiert die Ausdehnung des Fokusrahmens.
            override val minimumTouchTargetSize = DpSize.Zero
        }
    }
    Layout(
        modifier = modifier,
        content = {
            CompositionLocalProvider(LocalViewConfiguration provides semantikKonfiguration) {
                for ((ort, inhalt) in karten) {
                    key(ort) {
                        WeltkarteSemantikKnoten(inhalt, beiKarte = { beiKarte(ort) }.takeIf { ort in klickbareOrte })
                    }
                }
            }
        },
    ) { elemente, grenzen ->
        val breite = if (grenzen.hasBoundedWidth) grenzen.maxWidth else grenzen.minWidth
        val hoehe = if (grenzen.hasBoundedHeight) grenzen.maxHeight else grenzen.minHeight
        val viewport = Rect(0f, 0f, breite.toFloat(), hoehe.toFloat())
        val rahmen = projektionen.value
        val platziert = buildList {
            for ((index, karte) in karten.withIndex()) {
                val rechteck = rahmen[karte.key] ?: continue
                if (!rechteck.isFinite || !viewport.overlaps(rechteck)) continue
                val sichtbar = viewport.intersect(rechteck)
                val links = sichtbar.left.roundToInt()
                val oben = sichtbar.top.roundToInt()
                val elementBreite = sichtbar.right.roundToInt() - links
                val elementHoehe = sichtbar.bottom.roundToInt() - oben
                if (elementBreite <= 0 || elementHoehe <= 0) continue
                val element = elemente[index].measure(Constraints.fixed(elementBreite, elementHoehe))
                add(element to IntOffset(links, oben))
            }
        }
        layout(breite, hoehe) {
            for ((element, versatz) in platziert) element.place(versatz.x, versatz.y)
        }
    }
}

@Composable
private fun WeltkarteSemantikKnoten(inhalt: WeltkartenInhalt, beiKarte: (() -> Boolean)?) {
    val wirtschaft = inhalt.wirtschaft
    val bank = inhalt.bank ?: wirtschaft?.bankBestand
    val titel = wirtschaft?.titel ?: if (bank != null) "Geschäftsbank" else "Baukosten"
    val beschriftung = remember(inhalt) {
        if (bank == null) {
            titel
        } else {
            val anleihen = if (bank.anleihen == 1) "1 Anleihe" else "${bank.anleihen} Anleihen"
            "$titel\n$anleihen\nRundenzinsen: ${bank.rundenzinsen.zuMarkString()}"
        }
    }
    val beschreibung = remember(inhalt) {
        if (bank != null) beschriftung else buildList {
            add(titel)
            wirtschaft?.status?.let(::add)
            wirtschaft?.bezugszeit?.let(::add)
            wirtschaft?.plus?.mengenBeschreibung("Ertrag · ")?.let(::add)
            wirtschaft?.minus?.mengenBeschreibung("Verbrauch · ")?.let(::add)
            inhalt.kosten.mengenBeschreibung("Rohstoffkosten: ", faktor = " × ")?.let(::add)
        }.joinToString("\n")
    }

    Box(
        Modifier.testTag(if (bank == null) "weltkarte" else "bank-anleihen")
            .semantics {
                text = AnnotatedString(beschriftung)
                contentDescription = beschreibung
                if (beiKarte != null) {
                    role = Role.Button
                    val aktion = if (bank == null) "Gebäude auswählen" else "Anleihenregister öffnen"
                    onClick(label = aktion, action = beiKarte)
                }
            },
    )
}

private fun Map<Rohstoff, Int>.mengenBeschreibung(prefix: String, faktor: String = " "): String? =
    entries.filter { it.value > 0 }.takeIf { it.isNotEmpty() }?.joinToString(prefix = prefix) {
        "${it.value}$faktor${it.key.kartenName()}"
    }
