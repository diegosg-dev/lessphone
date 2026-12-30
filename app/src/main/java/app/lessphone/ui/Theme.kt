package app.lessphone.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.unit.em
import app.lessphone.R
import androidx.compose.ui.unit.sp
import app.lessphone.core.Prefs

/** The one look: white words on black, and a few greys that say what matters less. */
object Ink {
    val back = Color.Black
    val text = Color.White
    val dim = Color(0xFF8E8E93)
    /** The part of a name that stands for time already used. */
    val spent = Color(0xFF66666B)
    val line = Color(0xFF2A2A2C)
    /** Filled shapes that should stay behind the words. */
    val soft = Color(0xFF45454A)
    val panel = Color(0xFF111112)
    /** The card that stands in the way of an app: lit a little from above. */
    val card = Brush.verticalGradient(listOf(Color(0xFF1C1C1E), Color(0xFF121213)))
    /** What a bar runs along, clear of the card behind it. */
    val track = Color(0xFF2E2E31)
}

/** Margins shared by every screen. */
object Grid {
    val edge = 24.dp
    val ring = 188.dp
    /** From one app name on home to the next. */
    val row = 57.dp
    val listRow = 52.dp
    /** Every row in settings. */
    val line = 54.dp
}

/** App names, and three sizes for everything else that is not a big number. */
object Type {
    val app = 22.sp
    val title = 20.sp
    val body = 17.sp
    val note = 15.sp
}

private val selection = TextSelectionColors(Ink.text, Ink.text.copy(alpha = 0.3f))

@Composable
fun LessPhoneTheme(prefs: Prefs, content: @Composable () -> Unit) {
    val real = LocalHapticFeedback.current
    CompositionLocalProvider(
        LocalHapticFeedback provides if (prefs.haptics) real else NoHaptics,
        LocalTextSelectionColors provides selection,
        content = content,
    )
}

private object NoHaptics : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

@OptIn(ExperimentalTextApi::class)
private val figtree = FontFamily(
    listOf(FontWeight.Light, FontWeight.Normal, FontWeight.Medium).map {
        Font(R.font.figtree, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    },
)

/** One typeface everywhere. Large words sit a little closer together, as they would in print. */
fun textStyle(size: TextUnit, color: Color = Ink.text, weight: FontWeight = FontWeight.Normal) = TextStyle(
    color = color, fontSize = size, fontWeight = weight, fontFamily = figtree, letterSpacing = if (size.value >= 20f) (-0.01).em else 0.em,
)

/** The edge is a little soft, so that it never looks like a letter cut in two. */
private fun litTo(share: Float, color: Color): Brush = if (share <= 0f) SolidColor(Ink.spent) else Brush.horizontalGradient(
    (share - 0.03f).coerceAtLeast(0f) to color, (share + 0.03f).coerceAtMost(1f) to Ink.spent,
)

@Composable
fun Label(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 17.sp,
    color: Color = Ink.text,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = 1,
    lineHeight: TextUnit = TextUnit.Unspecified,
    weight: FontWeight = FontWeight.Normal,
    /** Medium digits, so the clock never shifts sideways. */
    tabular: Boolean = false,
    /** Fills the words only this far, from 0 to 1. The rest stays grey. */
    lit: Float? = null,
) {
    BasicText(
        text, modifier,
        style = textStyle(size, color, weight).let { if (lit == null || lit >= 1f) it else it.copy(brush = litTo(lit, color)) }.copy(
            textAlign = align, lineHeight = lineHeight, fontFeatureSettings = if (tabular) "tnum" else null,
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** One line that gets a little smaller instead of being cut off. */
@Composable
fun FitLabel(text: String, modifier: Modifier = Modifier, size: TextUnit, color: Color = Ink.text, weight: FontWeight = FontWeight.Normal) {
    BasicText(
        text, modifier, style = textStyle(size, color, weight).copy(textAlign = TextAlign.Center), maxLines = 1, softWrap = false,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = size, stepSize = 0.5.sp),
    )
}

/** Answers the finger at once, then eases back. */
@Composable
fun Modifier.pressFade(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val alpha by animateFloatAsState(if (pressed) 0.45f else 1f, tween(if (pressed) 40 else 220), label = "press")
    return graphicsLayer { this.alpha = alpha }
}

@Composable
fun Modifier.quietClick(enabled: Boolean = true, role: Role = Role.Button, label: String? = null, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    return pressFade(source).clickable(source, null, enabled, label, role, onClick)
}
