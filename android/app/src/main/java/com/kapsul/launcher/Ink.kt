package com.kapsul.launcher

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Style de l'interface. « Dessiné » : clair, aplats de couleur, ombres nettes et trait à l'encre irrégulier.
 * « Sombre » : l'apparence d'origine.
 */
object Theme { var ink by mutableStateOf(true) }

/** Encre du trait. */
internal val Ink = Color(0xFF1D1B2E)
/** Texte posé sur une couleur vive (boutons). */
internal val OnAccent = Color(0xFF0B0E12)

internal val Bg get() = if (Theme.ink) Color(0xFFF6F7FA) else Color(0xFF0B0E12)
internal val Panel get() = if (Theme.ink) Color.White else Color(0xFF131922)
internal val Mute get() = if (Theme.ink) Color(0xFF5A5C74) else Color(0xFF8A97A8)
/** Fond des fenêtres par-dessus l'écran, et voile derrière elles. */
internal val Sheet get() = if (Theme.ink) Color.White else Color(0xFF121821)
internal val Scrim get() = if (Theme.ink) Color(0x991D1B2E) else Color(0xCC05070A)
/** Contour ou case à fort contraste avec le fond. */
internal val Strong get() = if (Theme.ink) Ink else Color.White

/** Surface discrète : blanc translucide en sombre, papier blanc en dessiné. [a] : opacité en sombre (0 à 255). */
internal fun paper(a: Int) = if (Theme.ink) Color.White else Color(1f, 1f, 1f, a / 255f)

/** Trait ou voile discret : blanc en sombre, encre en dessiné. */
internal fun tone(a: Int) = if (Theme.ink) Ink.copy(alpha = a / 255f * .8f) else Color(1f, 1f, 1f, a / 255f)

/** Texte lisible sur la couleur [c]. */
internal fun textOn(c: Color) = if (c.luminance() > .28f) Ink else Color.White

internal val HandFont = FontFamily(Font(R.font.balsamiq_regular, FontWeight.Normal), Font(R.font.balsamiq_bold, FontWeight.Bold))

/** Fond d'une carte : dégradé en sombre, deux aplats séparés par une limite nette en dessiné. */
internal fun cardFill(c: Color, dark: Float = .6f): Brush =
    if (Theme.ink) Brush.linearGradient(0f to mix(c, Color.White, .12f), .62f to mix(c, Color.White, .12f), .621f to mix(c, Ink, .16f), 1f to mix(c, Ink, .16f))
    else Brush.linearGradient(listOf(c, mix(c, Color(0xFF0B0E12), dark)))

private fun Shape.path(size: Size, scope: androidx.compose.ui.unit.Density, dir: androidx.compose.ui.unit.LayoutDirection) =
    Path().apply { addOutline(createOutline(size, dir, scope)) }

/** Contour redessiné à main levée : le tracé s'écarte doucement de la forme exacte, toujours de la même façon. */
private fun wobble(src: Path, amp: Float, step: Float, wave: Float, seed: Float): Path {
    val m = PathMeasure().apply { setPath(src, true) }
    val len = m.length
    if (len <= 0f) return src
    val n = (len / step).roundToInt().coerceIn(12, 900)
    // Un nombre entier d'ondulations, pour que le trait se referme sans cassure.
    val k = max(2, (len / wave).roundToInt())
    val out = Path()
    for (i in 0 until n) {
        val u = i / n.toFloat()
        val p = m.getPosition(u * len); val t = m.getTangent(u * len)
        val a = (2 * PI * u).toFloat()
        val d = amp * (.6f * sin(k * a + seed) + .4f * sin((2 * k + 1) * a + seed * 2.3f))
        val x = p.x - t.y * d; val y = p.y + t.x * d
        if (i == 0) out.moveTo(x, y) else out.lineTo(x, y)
    }
    out.close()
    return out
}

/**
 * Trait à l'encre, plus épais en bas à droite, avec une ombre pleine décalée. Ne fait rien dans le style sombre.
 * À placer avant `clip`, pour que l'ombre et le trait puissent dépasser.
 */
internal fun Modifier.inked(shape: Shape, w: Dp = 2.5.dp, shadow: Dp = 4.dp): Modifier = if (!Theme.ink) this else drawWithCache {
    val s = w.toPx(); val sh = shadow.toPx()
    val seed = size.width * .013f + size.height * .029f
    val step = 3.dp.toPx(); val wave = 90.dp.toPx(); val amp = .55.dp.toPx()
    val base = shape.path(Size(size.width + s * .9f, size.height + s * .9f), this, layoutDirection)
    val outer = wobble(base, amp, step, wave, seed).apply { translate(Offset(-s * .45f, -s * .45f)) }
    val iw = size.width - s * 1.15f; val ih = size.height - s * 1.15f
    val line = Path().apply {
        fillType = PathFillType.EvenOdd
        addPath(outer)
        if (iw > 0 && ih > 0) addPath(wobble(shape.path(Size(iw, ih), this@drawWithCache, layoutDirection), amp * .8f, step, wave * .7f, seed + 2f), Offset(s * .4f, s * .4f))
    }
    onDrawWithContent {
        if (sh > 0) translate(sh * .7f, sh) { drawPath(outer, Ink) }
        drawContent()
        drawPath(line, Ink)
    }
}

/** Trame de points de BD, dense dans le coin en haut à droite et qui s'efface vers le centre. */
internal fun DrawScope.halftone(color: Color) {
    val step = 13.dp.toPx(); val reach = size.width * .62f
    var row = 0
    var y = 0f
    while (y < size.height) {
        var x = size.width - if (row % 2 == 0) 0f else step / 2
        while (x > 0) {
            val dx = size.width - x
            val d = kotlin.math.sqrt(dx * dx + y * y * 1.9f) / reach
            if (d >= 1f) break
            drawCircle(color, step * .5f * (1 - d), Offset(x, y))
            x -= step
        }
        y += step * .87f; row++
    }
}
