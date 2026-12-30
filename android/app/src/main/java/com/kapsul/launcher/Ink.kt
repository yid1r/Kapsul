package com.kapsul.launcher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Style de l'interface.
 * « Dessiné » ([ink] seul) : clair, aplats, ombres nettes et trait à l'encre irrégulier.
 * « BD » ([ink] et [punk]) : couleurs vives, bandeaux taillés de travers, titres en lettres découpées, éclats.
 * « Aero » ([aero]) : ciel, collines, bulles, verre et boutons laqués, dans l'esprit Frutiger Aero.
 * « Sombre » (aucun) : l'apparence d'origine.
 */
object Theme {
    var ink by mutableStateOf(true)
        private set
    var punk by mutableStateOf(false)
        private set

    var aero by mutableStateOf(false)
        private set
    /** « Clair » : l'apparence d'origine en clair, sans trait dessiné. */
    var clean by mutableStateOf(false)
        private set
    /** Fond clair et texte foncé. */
    val light get() = ink || aero || clean

    fun set(look: String) { aero = look == "aero"; clean = look == "clean"; punk = look == "punk"; ink = look != "dark" && !aero && !clean }
}

/** Encre du trait. */
internal val Ink get() = if (Theme.punk) Color(0xFF0D0B14) else if (Theme.aero) Color(0xFF0B3350) else if (Theme.clean) Color(0xFF1E2430) else Color(0xFF1D1B2E)
/** Texte posé sur une couleur vive (boutons). */
internal val OnAccent = Color(0xFF0B0E12)

internal val Bg get() = if (Theme.aero) Color(0xFFE4F5FE) else if (Theme.clean) Color(0xFFEEF1F5) else if (Theme.ink) Color(0xFFF6F7FA) else Color(0xFF0B0E12)
internal val Panel get() = if (Theme.aero) Color(0xB3FFFFFF) else if (Theme.ink || Theme.clean) Color.White else Color(0xFF131922)
internal val Mute get() = if (Theme.aero) Color(0xFF2F5B78) else if (Theme.clean) Color(0xFF5B6575) else if (Theme.punk) Color(0xFF34323F) else if (Theme.ink) Color(0xFF5A5C74) else Color(0xFF8A97A8)
/** Fond des fenêtres par-dessus l'écran, et voile derrière elles. */
internal val Sheet get() = if (Theme.aero) Color(0xF2F3FAFE) else if (Theme.ink || Theme.clean) Color.White else Color(0xFF121821)
internal val Scrim get() = if (Theme.aero) Color(0x800B3350) else if (Theme.clean) Color(0x80101418) else if (Theme.punk) Color(0xB30D0B14) else if (Theme.ink) Color(0x991D1B2E) else Color(0xCC05070A)
/** Contour ou case à fort contraste avec le fond. */
internal val Strong get() = if (Theme.light) Ink else Color.White

/** Surface discrète : blanc translucide en sombre, papier blanc en dessiné. [a] : opacité en sombre (0 à 255). */
internal fun paper(a: Int) = if (Theme.light) Panel else Color(1f, 1f, 1f, a / 255f)

/** Trait ou voile discret : blanc en sombre, encre en dessiné. */
internal fun tone(a: Int) = if (Theme.light) Ink.copy(alpha = a / 255f * .8f) else Color(1f, 1f, 1f, a / 255f)

/** Texte lisible sur la couleur [c]. */
internal fun textOn(c: Color) = if (c.luminance() > .28f) Ink else Color.White

private val SoftFont = FontFamily(Font(R.font.balsamiq_regular, FontWeight.Normal), Font(R.font.balsamiq_bold, FontWeight.Bold))
internal val HandFont get() = if (Theme.punk) PunkFont else if (Theme.aero) AeroFont else if (Theme.clean) FontFamily.Default else SoftFont
private val AeroFont = FontFamily(Font(R.font.istok_regular, FontWeight.Normal), Font(R.font.istok_bold, FontWeight.Bold))
private val PunkFont = FontFamily(Font(R.font.barlow_semibold, FontWeight.Normal), Font(R.font.barlow_heavy, FontWeight.Bold))
private val CUT_FONTS = listOf(FontFamily(Font(R.font.anton)), FontFamily(Font(R.font.alfa_slab)), FontFamily(Font(R.font.bungee)))

/** Fond d'une carte : dégradé en sombre, deux aplats séparés par une limite nette en dessiné. */
internal fun cardFill(c: Color, dark: Float = .6f): Brush =
    if (Theme.aero) Brush.verticalGradient(0f to mix(c, Color.White, .42f), .5f to mix(c, Color.White, .08f), .501f to mix(c, Ink, .16f), 1f to mix(c, Color(0xFFBFF3FF), .38f))
    else if (Theme.clean) Brush.linearGradient(listOf(mix(c, Color.White, .18f), c))
    else if (Theme.ink) Brush.linearGradient(0f to mix(c, Color.White, .12f), .62f to mix(c, Color.White, .12f), .621f to mix(c, Ink, if (Theme.punk) .22f else .16f), 1f to mix(c, Ink, if (Theme.punk) .22f else .16f))
    else Brush.linearGradient(listOf(c, mix(c, Color(0xFF0B0E12), dark)))

/** Nombre stable entre 0 et 1, pour que chaque forme soit irrégulière mais toujours la même. */
private fun rnd(seed: Int, k: Int): Float { val x = sin(seed * 12.9898f + k * 78.233f) * 43758.547f; return x - kotlin.math.floor(x) }

/** Quadrilatère taillé au cutter : un bandeau penché s'il est long, un carton irrégulier s'il est carré. */
internal class CutShape(private val seed: Int = 0) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width; val h = size.height
        val lean = if (w > h * 2.2f) min(h * .32f, 16 * density.density) else min(w, h) * .06f
        val dy = min(h * .09f, 7 * density.density)
        fun r(k: Int) = .35f + .65f * rnd(seed, k)
        return Outline.Generic(Path().apply {
            moveTo(lean * r(1), dy * r(2)); lineTo(w - lean * .15f * r(3), 0f)
            lineTo(w - lean * r(4), h - dy * .5f * r(5)); lineTo(0f, h); close()
        })
    }
    override fun equals(other: Any?) = other is CutShape && other.seed == seed
    override fun hashCode() = seed
}

/** Coins arrondis, ou forme taillée en BD. */
internal fun soft(r: Dp, seed: Int = 0): Shape = if (Theme.punk) CutShape(seed) else RoundedCornerShape(r)
internal fun pill(seed: Int = 0): Shape = if (Theme.punk) CutShape(seed) else CircleShape

/**
 * Découpe façon autocollant : liseré blanc, trait noir anguleux et ombre pleine décalée.
 */
private fun Modifier.sticker(shape: Shape, w: Dp = 2.5.dp, shadow: Dp = 4.dp, band: Dp = if (w > 2.dp) 2.5.dp else 0.dp): Modifier = if (!Theme.ink) this else drawWithCache {
    val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
    val b = band.toPx(); val line = w.toPx(); val sh = shadow.toPx()
    onDrawBehind {
        val edge = Stroke(2 * (b + line))
        if (sh > 0) translate(sh, sh) { drawPath(path, Ink); drawPath(path, Ink, style = edge) }
        drawPath(path, Ink, style = edge)
        if (b > 0) drawPath(path, Color.White, style = Stroke(2 * b))
    }
}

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
 * Trait à l'encre, plus épais en bas à droite, avec une ombre pleine décalée.
 */
private fun Modifier.brush(shape: Shape, w: Dp, shadow: Dp): Modifier = drawWithCache {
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

/** Contour du style choisi, rien en sombre. À placer avant `clip`, pour qu'il puisse dépasser. [band] : liseré blanc (BD). */
internal fun Modifier.inked(shape: Shape, w: Dp = 2.5.dp, shadow: Dp = 4.dp, band: Dp = if (w > 2.dp) 2.5.dp else 0.dp): Modifier = when {
    Theme.punk -> sticker(shape, w, shadow, band)
    Theme.ink -> brush(shape, w, shadow)
    Theme.aero -> glass(shape, shadow)
    Theme.clean -> this.border(1.dp, Color(0x1F1E2430), shape)
    else -> this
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

/** Fond du style « Dessiné » : papier teinté par la console, un pli net et la trame de points. */
internal fun DrawScope.calm(tint: Color, dots: Boolean = true, fold: Boolean = true) {
    drawRect(mix(tint, Color.White, .80f))
    if (fold) drawPath(Path().apply {
        moveTo(0f, size.height * .78f); lineTo(size.width, size.height * .52f); lineTo(size.width, size.height); lineTo(0f, size.height); close()
    }, mix(tint, Color.White, .68f))
    if (dots) halftone(mix(tint, Color.White, if (fold) .52f else .56f))
}

/** Bandeau d'une ligne non sélectionnée (la ligne sélectionnée est dessinée par le cadre qui glisse). */
internal fun Modifier.slab(on: Boolean, i: Int, fill: Color = Ink): Modifier = if (!Theme.punk || on) this else drawBehind {
    val p = Path().apply { addOutline(CutShape(i).createOutline(size, layoutDirection, this@drawBehind)) }
    if (fill != Ink) translate(3.dp.toPx(), 3.dp.toPx()) { drawPath(p, Ink) }
    drawPath(p, fill)
    drawPath(p, if (fill == Ink) Color.White else Ink, style = Stroke(1.5.dp.toPx()))
}

/** Étoile à pointes inégales qui suit le contour d'un rectangle, dessinée derrière l'élément choisi. */
internal fun Modifier.burst(on: Boolean, color: Color, reach: Dp = 24.dp): Modifier = if (!on || !Theme.punk) this else drawBehind {
    val cx = size.width / 2; val cy = size.height / 2; val n = 22
    val p = Path()
    for (i in 0 until n * 2) {
        val a = (PI * i / n + .07 * rnd(i, 3)).toFloat()
        val c = cos(a); val s = sin(a)
        val edge = min(cx / max(abs(c), .001f), cy / max(abs(s), .001f))
        val r = edge + if (i % 2 == 0) reach.toPx() * (.55f + .45f * rnd(i, 7)) else 1.dp.toPx()
        if (i == 0) p.moveTo(cx + c * r, cy + s * r) else p.lineTo(cx + c * r, cy + s * r)
    }
    p.close()
    translate(3.dp.toPx(), 4.dp.toPx()) { drawPath(p, Ink) }
    drawPath(p, Ink, style = Stroke(5.dp.toPx())); drawPath(p, color)
}

/** Couleur vive et assez claire pour porter du texte noir. Un gris devient turquoise : le style n'a pas de fond terne. */
internal fun vivid(tint: Color): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.RGBToHSV((tint.red * 255).toInt(), (tint.green * 255).toInt(), (tint.blue * 255).toInt(), hsv)
    val c = if (hsv[1] < .22f) Color(0xFF1FC7B6) else Color.hsv(hsv[0], max(hsv[1], .78f), max(hsv[2], .95f))
    var t = .06f; var r = mix(c, Color.White, t); while (r.luminance() < .34f && t < .8f) { t += .06f; r = mix(c, Color.White, t) }; return r
}

private fun DrawScope.star(c: Offset, r: Float, points: Int, inner: Float, turn: Float, color: Color, line: Float = 0f) {
    val p = Path()
    for (i in 0 until points * 2) {
        val a = (PI * i / points + turn).toFloat(); val k = r * if (i % 2 == 0) .82f + .18f * rnd(points, i) else inner
        if (i == 0) p.moveTo(c.x + cos(a) * k, c.y + sin(a) * k) else p.lineTo(c.x + cos(a) * k, c.y + sin(a) * k)
    }
    p.close()
    if (line > 0) drawPath(p, Ink, style = Stroke(line * 2))
    drawPath(p, color)
}

/** Fond du style dessiné : rayons, éclat dans un coin, trame de points et éclair, tout en aplats. */
internal fun DrawScope.comic(tint: Color, accent: Color, rays: Boolean = true) {
    val base = vivid(tint)
    drawRect(base)
    val f = Offset(size.width * .86f, size.height * .16f); val far = size.width + size.height
    if (rays) for (i in 0 until 16) {
        val a = i * PI.toFloat() / 8 + .1f
        drawPath(Path().apply {
            moveTo(f.x, f.y); lineTo(f.x + cos(a) * far, f.y + sin(a) * far); lineTo(f.x + cos(a + .17f) * far, f.y + sin(a + .17f) * far); close()
        }, mix(base, Color.White, .16f))
    }
    val u = min(size.width, size.height)
    star(f, u * .62f, 13, .66f, .2f, mix(base, Ink, .14f))
    star(f, u * .46f, 13, .66f, .32f, mix(base, Color.White, .42f))
    star(f, u * .31f, 13, .66f, .1f, mix(base, Ink, .14f))
    // Trame : points de plus en plus gros vers le bas à gauche.
    val step = 14.dp.toPx(); val reach = size.width * .6f
    var row = 0; var y = size.height
    while (y > size.height * .25f) {
        var x = if (row % 2 == 0) 0f else step / 2
        while (x < reach) {
            val dy = (size.height - y) * 1.5f
            val d = kotlin.math.sqrt(x * x + dy * dy) / reach
            if (d >= 1f) break
            drawCircle(mix(base, Ink, .13f), step * .52f * (1 - d), Offset(x, y)); x += step
        }
        y -= step * .87f; row++
    }
    // (L'éclair du bas est retiré : les éléments clairs se confondaient avec lui.)
}

/** Espace entre les lettres découpées (dp, à la taille normale). */
private const val LETTER_GAP = 3.5f

/**
 * Titre en lettres découpées : polices, tailles et inclinaisons mélangées, certaines lettres en négatif, sur un
 * bandeau noir. Rétrécit si la place manque.
 */
@Composable
internal fun CutTitle(text: String, size: Int, accent: Color, modifier: Modifier = Modifier) {
    val tm = rememberTextMeasurer(64)
    val density = LocalDensity.current
    val t = text.uppercase()
    BoxWithConstraints(modifier) {
        val limit = with(density) { maxWidth.toPx() }
        val (letters, k) = remember(t, size, limit, density) {
            fun build(k: Float) = t.mapIndexed { i, c ->
                val seed = c.code + i * 7
                tm.measure(c.toString(), TextStyle(fontFamily = CUT_FONTS[seed % 3], fontSize = (size * k * (.92f + .2f * rnd(seed, 1))).sp))
            }
            fun width(l: List<androidx.compose.ui.text.TextLayoutResult>, k: Float) = l.sumOf { it.size.width }.toFloat() + with(density) { (28 * k + LETTER_GAP * k * l.size).dp.toPx() }
            var k = 1f
            var l = build(k)
            val w = width(l, k)
            if (w > limit && limit > 0) { k = limit / w * .98f; l = build(k) }
            l to k
        }
        val padX = 14.dp * k
        val high = with(density) { (size * 1.55f * k).sp.toDp() }
        val gap = (LETTER_GAP * k).dp
        val wide = with(density) { letters.sumOf { it.size.width }.toDp() } + gap * letters.size + padX * 2
        Canvas(Modifier.size(wide, high).semantics { contentDescription = text }) {
            val w = this.size.width; val h = this.size.height
            val strip = Path().apply { moveTo(w * .015f, h * .20f); lineTo(w, h * .06f); lineTo(w * .985f, h * .86f); lineTo(0f, h * .97f); close() }
            translate(3.dp.toPx(), 4.dp.toPx()) { drawPath(strip, accent) }
            drawPath(strip, Color.White, style = Stroke(4.dp.toPx() * k)); drawPath(strip, Ink)
            var x = padX.toPx()
            letters.forEachIndexed { i, l ->
                val seed = t[i].code + i * 7
                val lw = l.size.width.toFloat(); val lh = l.size.height.toFloat()
                val cy = h * (.545f - .07f * (x / w)) + (rnd(seed, 2) - .5f) * h * .07f
                val kind = if (t[i] == ' ' || t.length < 3) 0f else rnd(seed, 4)
                rotate((rnd(seed, 3) - .5f) * 11f, Offset(x + lw / 2, cy)) {
                    val boxed = kind > .70f
                    val fill = if (kind > .88f) accent else Color.White
                    if (boxed) drawRect(fill, Offset(x - 1.dp.toPx(), cy - h * .36f), Size(lw + 2.dp.toPx(), h * .72f))
                    drawText(l, if (boxed) textOn(fill) else Color.White, Offset(x, cy - lh / 2))
                }
                x += lw + gap.toPx()
            }
        }
    }
}

// ---------- Aero ----------

/** Ombre douce dessous, puis reflet blanc sur la moitié haute, lueur en bas et liseré clair par-dessus le contenu. */
private fun Modifier.glass(shape: Shape, shadow: Dp): Modifier = drawWithCache {
    val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
    val w = size.width; val h = size.height
    // Les grands panneaux n'ont qu'une bande de reflet en haut, pour garder le texte lisible.
    val band = min(h * .5f, 62.dp.toPx())
    val panel = shadow >= 7.dp
    val strong = if (panel) .10f else if (shadow >= 5.dp) .50f else .34f
    val shine = Path().apply { moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, band * .82f); quadraticTo(w / 2, band * 1.16f, 0f, band * .82f); close() }
    val top = Brush.verticalGradient(listOf(Color.White.copy(alpha = if (panel) strong else strong + .25f), Color.White.copy(alpha = strong * .35f)), 0f, band)
    val glow = Brush.radialGradient(listOf(Color.White.copy(alpha = .38f), Color.Transparent), Offset(w / 2, h * 1.05f), max(w * .55f, 1f))
    val sh = max(shadow.toPx(), 2.dp.toPx())
    onDrawWithContent {
        translate(0f, sh * .6f) { for (i in 1..4) drawPath(path, Ink.copy(alpha = .07f), style = Stroke(sh * .5f * i)) }
        drawContent()
        clipPath(path) {
            if (h < 150.dp.toPx() || shadow < 7.dp) drawRect(glow, Offset(0f, h * .5f), Size(w, h * .5f))
            drawPath(shine, top)
            drawPath(path, Color.White.copy(alpha = .9f), style = Stroke(3.dp.toPx()))
        }
        drawPath(path, Ink.copy(alpha = .30f), style = Stroke(1.dp.toPx()))
    }
}

/** Sélection : halo lumineux. Une ligne ou un onglet devient une gélule laquée, une case reçoit un cadre brillant. */
internal fun DrawScope.glossFrame(shape: Shape, size: Size, color: Color, fill: Color, stroke: Float, dir: LayoutDirection) {
    val o = shape.createOutline(size, dir, this)
    val solid = fill.alpha == 1f || stroke == 0f
    val c = if (solid) fill else color
    val u = 1.dp.toPx()
    for (i in 1..4) drawOutline(o, c.copy(alpha = .16f), style = Stroke((if (solid) 4 else 6) * u * i))
    if (solid) {
        drawOutline(o, Brush.verticalGradient(0f to mix(c, Color.White, .62f), .5f to mix(c, Color.White, .22f), .501f to c, 1f to mix(c, Color.White, .45f), startY = 0f, endY = size.height))
        drawOutline(o, mix(c, Ink, .35f), style = Stroke(1.2f * u))
    } else {
        if (fill.alpha > 0f) drawOutline(o, fill)
        drawOutline(o, mix(c, Ink, .25f), style = Stroke(6.5f * u)); drawOutline(o, mix(c, Color.White, .25f), style = Stroke(5 * u)); drawOutline(o, Color.White.copy(alpha = .85f), style = Stroke(1.4f * u))
    }
}

private fun DrawScope.bubble(c: Offset, r: Float, tint: Color) {
    drawCircle(Brush.radialGradient(0f to Color.White.copy(alpha = .05f), .72f to tint.copy(alpha = .10f), .93f to tint.copy(alpha = .34f), 1f to Color.White.copy(alpha = .75f), center = c, radius = r), r, c)
    drawOval(Brush.verticalGradient(listOf(Color.White.copy(alpha = .85f), Color.White.copy(alpha = .08f)), c.y - r * .82f, c.y - r * .1f), Offset(c.x - r * .56f, c.y - r * .84f), Size(r * 1.12f, r * .72f))
    drawCircle(Color.White.copy(alpha = .55f), r * .09f, Offset(c.x + r * .45f, c.y + r * .48f))
}

/** Fond du style « Aero » : ciel lumineux, rubans d'aurore teintés par la console, collines et bulles. */
internal fun DrawScope.sky(tint: Color, dusk: Boolean = false, bubbles: Boolean = true) {
    val w = size.width; val h = size.height; val u = min(w, h)
    val hue = vivid(tint)
    val high = if (dusk) Color(0xFF9DB4F2) else Color(0xFF62C1F5); val low = if (dusk) Color(0xFFFDE6F3) else Color(0xFFEAFAFF)
    drawRect(Brush.verticalGradient(0f to mix(high, hue, .22f), .72f to low, 1f to low))
    // Soleil diffus et reflets d'objectif.
    val sun = Offset(w * .84f, h * .10f)
    drawRect(Brush.radialGradient(0f to Color.White, .12f to Color.White.copy(alpha = .75f), .45f to Color.White.copy(alpha = .22f), 1f to Color.Transparent, center = sun, radius = max(w, h) * .55f))
    // Nuages : amas de disques flous.
    for ((x, y, s) in listOf(Triple(.13f, .30f, 1f), Triple(.55f, .22f, .7f), Triple(.93f, .44f, .85f)))
        for ((dx, dy, r) in listOf(Triple(-.16f, .02f, .11f), Triple(0f, -.02f, .15f), Triple(.16f, .02f, .12f), Triple(.05f, .05f, .13f))) {
            val c = Offset(w * x + u * dx * s, h * y + u * dy * s); val rr = u * r * s
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .55f), Color.Transparent), c, rr), rr, c)
        }
    // Rubans.
    for (i in 0 until 3) {
        val y = h * (.50f + .07f * i); val a = h * (.20f - .04f * i)
        val p = Path().apply {
            moveTo(0f, y + a * .5f); cubicTo(w * .28f, y - a, w * .62f, y + a * 1.1f, w, y - a * .9f)
            lineTo(w, y - a * .9f + h * .10f); cubicTo(w * .64f, y + a * 1.35f, w * .30f, y - a * .35f, 0f, y + a * .5f + h * .05f); close()
        }
        drawPath(p, Brush.horizontalGradient(listOf(Color.White.copy(alpha = .08f), mix(hue, Color.White, .35f).copy(alpha = .42f), Color.White.copy(alpha = .50f))))
    }
    // Collines.
    val back = Path().apply { moveTo(0f, h * .86f); cubicTo(w * .22f, h * .74f, w * .46f, h * .78f, w * .66f, h * .87f); cubicTo(w * .80f, h * .92f, w * .92f, h * .84f, w, h * .79f); lineTo(w, h); lineTo(0f, h); close() }
    val near = Path().apply { moveTo(0f, h * .95f); cubicTo(w * .25f, h * .99f, w * .50f, h * .82f, w * .78f, h * .86f); cubicTo(w * .90f, h * .88f, w * .96f, h * .92f, w, h * .93f); lineTo(w, h); lineTo(0f, h); close() }
    drawPath(back, Brush.verticalGradient(listOf(Color(0xFFD3F28A), Color(0xFF8ED45A)), h * .76f, h))
    drawPath(near, Brush.verticalGradient(listOf(Color(0xFFBDEB6E), Color(0xFF7CC94C)), h * .84f, h))
    drawPath(near, Color.White.copy(alpha = .55f), style = Stroke(1.5.dp.toPx()))
    if (bubbles) for (i in 0 until 13) {
        val r = u * (.018f + .075f * rnd(i, 11) * rnd(i, 11))
        bubble(Offset(w * (.03f + .94f * rnd(i, 5)), h * (.12f + .74f * rnd(i, 8))), r, if (i % 3 == 0) hue else Color(0xFF3FB6F0))
    }
}
