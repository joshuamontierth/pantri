package app.pantri.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pantri.R
import app.pantri.data.LocalView
import kotlin.math.roundToInt

/*
 * The design system, shared with the website (app/static/css/app.css): a market awning over each tab, a
 * colour for every store, and beet and squash on plum-tinted neutrals. Tone does the work of outlines.
 */

private val Light = lightColorScheme(
    primary = Color(0xFF93204F), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF8DDE8), onPrimaryContainer = Color(0xFF5E0F31), inversePrimary = Color(0xFFFF9FC1),
    secondary = Color(0xFF6A5964), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFEFE6EB), onSecondaryContainer = Color(0xFF281B25),
    tertiary = Color(0xFF855300), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF4B740), onTertiaryContainer = Color(0xFF281B25),
    background = Color(0xFFFBF7F9), onBackground = Color(0xFF281B25),
    surface = Color(0xFFFBF7F9), onSurface = Color(0xFF281B25),
    surfaceVariant = Color(0xFFEFE6EB), onSurfaceVariant = Color(0xFF6A5964), surfaceTint = Color(0xFF93204F),
    surfaceBright = Color(0xFFFFFFFF), surfaceDim = Color(0xFFE2D7DD),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFDFBFC),
    surfaceContainer = Color(0xFFF3ECF0), surfaceContainerHigh = Color(0xFFEFE6EB), surfaceContainerHighest = Color(0xFFE4D8DF),
    outline = Color(0xFF8C7B86), outlineVariant = Color(0xFFDFD3DA),
    error = Color(0xFFB3261E), onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFBE3DF), onErrorContainer = Color(0xFF8C1D16),
    inverseSurface = Color(0xFF35262F), inverseOnSurface = Color(0xFFF9EFF4), scrim = Color(0xFF170E15),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFF9FC1), onPrimary = Color(0xFF55092B),
    primaryContainer = Color(0xFF55203A), onPrimaryContainer = Color(0xFFFFD9E5), inversePrimary = Color(0xFF93204F),
    secondary = Color(0xFFBBA9B4), onSecondary = Color(0xFF35262F),
    secondaryContainer = Color(0xFF382B34), onSecondaryContainer = Color(0xFFF3E9EF),
    tertiary = Color(0xFFEFBE62), onTertiary = Color(0xFF402800),
    tertiaryContainer = Color(0xFFEDB03A), onTertiaryContainer = Color(0xFF281B25),
    background = Color(0xFF1B1319), onBackground = Color(0xFFF3E9EF),
    surface = Color(0xFF1B1319), onSurface = Color(0xFFF3E9EF),
    surfaceVariant = Color(0xFF2F242B), onSurfaceVariant = Color(0xFFBBA9B4), surfaceTint = Color(0xFFFF9FC1),
    surfaceBright = Color(0xFF45363F), surfaceDim = Color(0xFF1B1319),
    surfaceContainerLowest = Color(0xFF140D12), surfaceContainerLow = Color(0xFF231A20),
    surfaceContainer = Color(0xFF261C23), surfaceContainerHigh = Color(0xFF2F242B), surfaceContainerHighest = Color(0xFF3E313A),
    outline = Color(0xFF8E7C87), outlineVariant = Color(0xFF3E313A),
    error = Color(0xFFFFB0A8), onError = Color(0xFF5C100A),
    errorContainer = Color(0xFF4A211D), onErrorContainer = Color(0xFFFFDAD6),
    inverseSurface = Color(0xFFEDE1E8), inverseOnSurface = Color(0xFF2A1F27), scrim = Color(0xFF000000),
)

/** A store's colour: its awning ([bar], under white), and [ink] for marks and text on the page. */
@Immutable
data class Tint(val bar: Color, val ink: Color)

private val Produce = listOf( // kale, tomato, blueberry, grape, carrot, sea
    0xFF1F6650 to 0xFF86D3B4, 0xFFBF3A20 to 0xFFFF9E87, 0xFF3A4A9F to 0xFFAEBBFF,
    0xFF6D3C9E to 0xFFD5B0FF, 0xFFA9500C to 0xFFFFB47A, 0xFF176A80 to 0xFF86CFE4,
)
private val ProduceBarsAtNight = listOf(0xFF1A4F3F, 0xFF8A2C1A, 0xFF303C7C, 0xFF54307A, 0xFF7E3E0C, 0xFF165263)

/** Each store keeps its colour however the tabs are ordered: they go by when it was added. "Other" is peppercorn. */
@Composable
fun storeTint(view: LocalView, id: Long?): Tint {
    val dark = isSystemInDarkTheme()
    val at = if (id == null) -1 else view.stores.count { it.id < id }.takeIf { view.hasStore(id) } ?: -1
    if (at < 0) return if (dark) Tint(Color(0xFF463A42), Color(0xFFCDBBC6)) else Tint(Color(0xFF5C4D57), Color(0xFF5C4D57))
    val (light, night) = Produce[at % Produce.size]
    return if (dark) Tint(Color(ProduceBarsAtNight[at % Produce.size]), Color(night)) else Tint(Color(light), Color(light))
}

/** Pantri's own awning, over the tabs that aren't about one store. */
val beet: Color
    @Composable get() = if (isSystemInDarkTheme()) Color(0xFF741B40) else Color(0xFF93204F)

private val LocalBar = staticCompositionLocalOf<Color?> { null }

/** The solid colour behind white text: filled buttons, like the awnings, stay deep in the dark theme too. */
val barColor: Color
    @Composable get() = LocalBar.current ?: beet

/** What's inside uses the store's colour where it would use beet. */
@Composable
fun Tinted(tint: Tint, content: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = c.copy(
            primary = tint.ink, onPrimary = if (dark) c.surface else Color.White,
            primaryContainer = lerp(c.surface, tint.ink, if (dark) 0.26f else 0.16f), onPrimaryContainer = c.onSurface,
        ),
        typography = MaterialTheme.typography, shapes = MaterialTheme.shapes,
    ) { CompositionLocalProvider(LocalBar provides tint.bar, content = content) }
}

/** On an awning everything is white. */
@Composable
fun OnAwning(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = MaterialTheme.colorScheme.copy(onSurface = Color.White, onSurfaceVariant = Color.White, primary = Color.White),
    typography = MaterialTheme.typography, shapes = MaterialTheme.shapes, content = content,
)

/** The awning: a block of colour in faint stripes with a scalloped edge hanging over what's below. */
fun Modifier.awning(color: Color) = drawBehind {
    val n = (size.width / 28.dp.toPx()).roundToInt().coerceAtLeast(1) or 1 // odd, so both ends match
    val w = size.width / n
    val drop = AwningDrop.toPx()
    drawRect(color, size = Size(size.width, size.height + 0.5f))
    for (i in 0 until n) {
        val at = Offset(i * w, size.height - drop)
        drawArc(color, 0f, 180f, true, at, Size(w, drop * 2))
        if (i % 2 == 0) {
            drawRect(Color.White.copy(alpha = 0.07f), Offset(i * w, 0f), Size(w, size.height))
            drawArc(Color.White.copy(alpha = 0.07f), 0f, 180f, true, at, Size(w, drop * 2))
        }
    }
}

val AwningDrop = 10.dp

@Immutable
data class MoreColors(val success: Color, val warn: Color)

private val LocalMoreColors = staticCompositionLocalOf { MoreColors(Color.Unspecified, Color.Unspecified) }

val colors: ColorScheme
    @Composable get() = MaterialTheme.colorScheme

val type: Typography
    @Composable get() = MaterialTheme.typography

/** The two meanings Material has no role for. */
val more: MoreColors
    @Composable get() = LocalMoreColors.current

@OptIn(ExperimentalTextApi::class)
private fun grotesk(weight: Int) = Font(
    R.font.schibsted_grotesk,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Grotesk = FontFamily(grotesk(400), grotesk(500), grotesk(600), grotesk(700))

@OptIn(ExperimentalTextApi::class)
private fun gabarito(weight: Int) = Font(
    R.font.gabarito,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

/** Names and headings, like the lettering on a tin. */
val Gabarito = FontFamily(gabarito(600), gabarito(700), gabarito(800))

private fun head(size: Int, line: Int, weight: Int) =
    TextStyle(fontFamily = Gabarito, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight), letterSpacing = (-0.2).sp)

private fun text(size: Int, line: Int, weight: Int) =
    TextStyle(fontFamily = Grotesk, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight), letterSpacing = 0.sp)

/** Every text in the app is one of these. */
private val Scale = Typography(
    displayLarge = head(48, 52, 800), displayMedium = head(42, 46, 800), displaySmall = head(36, 40, 800),
    headlineLarge = head(32, 38, 800), // on an awning
    headlineMedium = head(30, 34, 800), // a recipe's name
    headlineSmall = head(24, 30, 700), // sheets
    titleLarge = head(22, 28, 700), // the bar on inner screens
    titleMedium = head(20, 26, 700), // section headings
    titleSmall = text(17, 22, 500), // the name in a row
    bodyLarge = text(17, 27, 400), // directions, typed text
    bodyMedium = text(15, 21, 400), // details under a name
    bodySmall = text(13, 18, 400),
    labelLarge = text(15, 20, 600), // buttons, chips, amounts
    labelMedium = text(13, 18, 600), // field labels, counts
    labelSmall = text(12, 16, 600), // navigation, badges
)

/** Spacing: 4, 8, 12, 16, 24, 32; [Gutter] at the sides of every screen. */
object Space {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

val Gutter = 20.dp

/** Corners: small marks 8, controls 14, sheets and dialogs 28. */
private val Corners = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp), extraLarge = RoundedCornerShape(28.dp),
)
val ControlShape = RoundedCornerShape(14.dp)
val MarkShape = RoundedCornerShape(8.dp)

@Composable
fun PantriTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val extra = if (dark) MoreColors(success = Color(0xFF86D3B4), warn = Color(0xFFEFBE62))
    else MoreColors(success = Color(0xFF1F6650), warn = Color(0xFF855300))
    CompositionLocalProvider(LocalMoreColors provides extra) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Scale, shapes = Corners, content = content)
    }
}
