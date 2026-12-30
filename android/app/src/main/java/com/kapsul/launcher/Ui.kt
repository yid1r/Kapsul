package com.kapsul.launcher

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** Couleur du texte choisie dans les paramètres. */
internal val Fg: Color
    @Composable @ReadOnlyComposable get() = LocalLook.current.text

/** « Va vite et finit lentement ». */
internal val EaseOut = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

/** Réglages visuels courants : couleurs, forme des icônes, échelle. */
internal class Look(val accent: Color, val text: Color, val shape: Shape, val k: Float) {
    /** Fond de la ligne sélectionnée : aplat de la couleur principale en style dessiné. */
    fun row(a: Int) = if (Theme.light) accent else Color(1f, 1f, 1f, a / 255f)
    /** Texte de la ligne sélectionnée, puis valeur mise en avant sur cette ligne. */
    val onRow get() = if (Theme.light) textOn(accent) else Color.White
    val value get() = if (Theme.light) textOn(accent) else accent
}

internal val LocalLook = staticCompositionLocalOf { Look(Color(0xFFFFC94A), Color(0xFFF2F5F8), RoundedCornerShape(22), 1f) }

internal fun look(st: LauncherState) = Look(
    // Couleur principale trop proche du fond (blanc sur un style clair, noir sur le sombre) : contour noir ou blanc.
    accent = Color(st.accentColor()).let { c -> if (Theme.light && c.luminance() > .72f) Ink else if (!Theme.light && c.luminance() < .03f) Color.White else c },
    text = Color(st.textColorValue()).let { if (Theme.light && it.luminance() > .22f) Ink else it },
    shape = when (st.shape) { "square" -> RoundedCornerShape(8); "round" -> CircleShape; else -> if (Theme.punk) CutShape(3) else RoundedCornerShape(22) },
    k = when (st.size) { "s" -> .82f; "l" -> 1.2f; else -> 1f },
)

/** Mouvement des sélections : un ressort sans rebond, rapide au départ et qui ralentit à l'arrivée. */
internal fun <T> motion(): AnimationSpec<T> = spring(dampingRatio = .92f, stiffness = 420f)

internal fun <T> ease(ms: Int = 420): AnimationSpec<T> = tween(ms, easing = EaseOut)

internal fun Modifier.ring(on: Boolean, color: Color, shape: Shape, w: Dp = 3.dp) = if (!on) this else if (Theme.ink && !Theme.punk) border(w + 2.dp, Ink, shape) else if (Theme.ink) border(w + 1.5.dp, color, shape).border(w + 3.5.dp, Ink, shape) else if (Theme.aero) border(1.5.dp, Color.White, shape).border(w + 3.dp, color, shape) else border(w, color, shape)

// ===================================================================================
// Cadre de sélection qui glisse d'un élément à l'autre
// ===================================================================================
/**
 * Cadre animé. La position est lue au moment du dessin : quand la liste défile (doigt), le cadre reste
 * collé à l'élément sans aucun retard. Quand la sélection change ([index]), il glisse de l'ancien
 * élément au nouveau (rapide puis lent) en changeant de taille.
 */
@Composable
internal fun BoxScope.SlideFrame(target: () -> Rect?, index: Any?, shape: Shape, color: Color, fill: Color = Color.Transparent, width: Dp = 3.dp, clip: Boolean = false) {
    // p va de 1 (ancienne place) à 0 (nouvelle place). L'écart est mesuré au premier dessin après le changement,
    // avant que le cadre ne soit dessiné à sa nouvelle place (sinon il sauterait sans glisser).
    val p = remember { Animatable(0f) }
    val memo = remember { FrameMemo() }
    val get by rememberUpdatedState(target)
    val scope = rememberCoroutineScope()
    SideEffect {
        if (index != memo.index) {
            val first = memo.index == null && memo.shown == null
            memo.index = index
            if (!first && memo.shown != null) {
                memo.from = memo.shown
                scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { p.snapTo(1f); p.animateTo(0f, motion()) }
            }
        }
    }
    Box(
        Modifier.matchParentSize().then(if (clip) Modifier.clipToBounds() else Modifier).drawBehind {
            val t = get()
            if (t == null) { memo.shown = null; return@drawBehind }
            memo.from?.let { f -> memo.d = floatArrayOf(f.left - t.left, f.top - t.top, f.right - t.right, f.bottom - t.bottom); memo.from = null }
            val k = p.value; val d = memo.d
            val r = Rect(t.left + d[0] * k, t.top + d[1] * k, t.right + d[2] * k, t.bottom + d[3] * k)
            memo.shown = r
            val sw = width.toPx()
            if (Theme.aero) { translate(r.left, r.top) { glossFrame(shape, r.size, color, fill, sw, layoutDirection) }; return@drawBehind }
            if (fill.alpha > 0f && !(Theme.ink && sw > 0f)) translate(r.left, r.top) { drawOutline(shape.createOutline(r.size, layoutDirection, this), fill) }
            if (Theme.ink && sw > 0f) {
                val row = fill.alpha == 1f
                if (row && !Theme.punk) {
                    // Ligne du style « Dessiné » : aplat de couleur cerné d'encre.
                    translate(r.left, r.top) {
                        val o = shape.createOutline(Size(r.width, r.height), layoutDirection, this)
                        translate(2.5.dp.toPx(), 3.5.dp.toPx()) { drawOutline(o, Ink) }
                        drawOutline(o, fill); drawOutline(o, Ink, style = Stroke(2.5.dp.toPx()))
                    }
                    return@drawBehind
                }
                // Ligne (BD) : bandeau de couleur à liseré blanc. Case : bande de couleur tout autour, entre deux traits.
                val line = 2.5.dp.toPx(); val band = if (fill.alpha == 1f) 2.dp.toPx() else 5.dp.toPx()
                val g = if (row) 0f else band / 2 + if (Theme.punk) 2.dp.toPx() else 0f
                translate(r.left - g, r.top - g) {
                    val o = shape.createOutline(Size(r.width + 2 * g, r.height + 2 * g), layoutDirection, this)
                    if (fill.alpha == 1f) {
                        val edge = Stroke(2 * (band + line))
                        translate(5.dp.toPx(), 5.dp.toPx()) { drawOutline(o, Ink); drawOutline(o, Ink, style = edge) }
                        drawOutline(o, Ink, style = edge); drawOutline(o, Color.White, style = Stroke(2 * band)); drawOutline(o, fill)
                    } else {
                        if (fill.alpha > 0f) drawOutline(o, fill)
                        drawOutline(o, Ink, style = Stroke(band + 2 * line)); drawOutline(o, color, style = Stroke(band))
                    }
                }
                return@drawBehind
            }
            if (sw > 0f) translate(r.left + sw / 2, r.top + sw / 2) {
                drawOutline(shape.createOutline(Size(r.width - sw, r.height - sw), layoutDirection, this), color, style = Stroke(sw))
            }
        },
    )
}

private class FrameMemo { var shown: Rect? = null; var index: Any? = null; var from: Rect? = null; var d = FloatArray(4) }

/** Cadre posé sur l'élément [index] d'une grille ; [inner] calcule la zone à entourer dans la case. */
@Composable
internal fun BoxScope.GridFrame(state: LazyGridState, index: Int, shape: Shape, color: Color, fill: Color = Color.Transparent, inner: (Rect) -> Rect = { it }) {
    SlideFrame({
        val info = state.layoutInfo
        info.visibleItemsInfo.firstOrNull { it.index == index }?.let {
            val top = (it.offset.y - info.viewportStartOffset).toFloat()
            inner(Rect(it.offset.x.toFloat(), top, (it.offset.x + it.size.width).toFloat(), top + it.size.height))
        }
    }, index, shape, color, fill)
}

@Composable
internal fun BoxScope.ListFrame(state: LazyListState, index: Int, shape: Shape, color: Color, fill: Color = Color.Transparent, width: Dp = 2.dp) {
    SlideFrame({
        val info = state.layoutInfo
        info.visibleItemsInfo.firstOrNull { it.index == index }?.let {
            val top = (it.offset - info.viewportStartOffset).toFloat()
            Rect(0f, top, info.viewportSize.width.toFloat(), top + it.size)
        }
    }, index, shape, color, fill, width, clip = true)
}

/** Zone de l'image d'une tuile (case avec 6 dp de marge, libellé dessous), agrandie comme la tuile sélectionnée. */
/** Marge autour d'une tuile : plus grande en BD, où liseré, trait et ombre débordent (sinon les tuiles se chevauchent). */
internal val tilePad get() = if (Theme.punk) 12.dp else 6.dp

internal fun tileArea(px: Float, span: Int = 1, scale: Float = 1.05f): (Rect) -> Rect = { c ->
    val w = c.width - 2 * px
    val hgt = w / span
    val gw = w * (scale - 1f) / 2; val gh = hgt * (scale - 1f) / 2
    Rect(c.left + px - gw, c.top + px - gh, c.left + px + w + gw, c.top + px + hgt + gh)
}

// ===================================================================================
// Glisser au doigt
// ===================================================================================
/**
 * Transforme un glissé du doigt en pas de navigation, avec de l'élan : un geste rapide fait défiler
 * plusieurs éléments d'un coup. [invert] : le contenu suit le doigt ; sinon l'élément suit le doigt (déplacement).
 */
@Composable
internal fun Modifier.swipeTo(st: LauncherState, enabled: Boolean, stepX: Dp, stepY: Dp, invert: Boolean, fling: Boolean = invert): Modifier {
    if (!enabled) return this
    val s by rememberUpdatedState(st)
    val scope = rememberCoroutineScope()
    // Pendant un déplacement, toucher un endroit vide l'annule (les éléments, eux, consomment le toucher).
    return pointerInput(Unit) { detectTapGestures { if (s.moving != null) s.cancelMove() } }.pointerInput(stepX, stepY, invert, fling) {
        val sx = stepX.toPx(); val sy = stepY.toPx()
        var ax = 0f; var ay = 0f; var axis = 0
        val tracker = VelocityTracker()
        fun emit(a: Act) = s.input(a)
        detectDragGestures(
            onDragStart = { ax = 0f; ay = 0f; axis = 0; tracker.resetTracking() },
            onDragEnd = {
                if (fling && axis != 0) {
                    val v = tracker.calculateVelocity()
                    val horizontal = axis == 1
                    val speed = if (horizontal) v.x else v.y
                    val step = if (horizontal) sx else sy
                    val act = if (horizontal) (if ((speed > 0) != invert) Act.RIGHT else Act.LEFT) else (if ((speed > 0) != invert) Act.DOWN else Act.UP)
                    val extra = if (step > 0f) (abs(speed) * .12f / step).toInt().coerceAtMost(30) else 0
                    if (extra > 0) scope.launch {
                        for (k in 0 until extra) { emit(act); delay((24 + k * 6).toLong().coerceAtMost(90)) }
                    }
                }
            },
        ) { change, d ->
            change.consume()
            tracker.addPosition(change.uptimeMillis, change.position)
            ax += d.x; ay += d.y
            if (axis == 0 && abs(ax) + abs(ay) > 18f) axis = if ((abs(ax) >= abs(ay) && sx > 0f) || sy <= 0f) 1 else 2
            if (axis == 1 && sx > 0f) while (abs(ax) >= sx) {
                emit(if ((ax > 0) != invert) Act.RIGHT else Act.LEFT); ax -= if (ax > 0) sx else -sx
            }
            if (axis == 2 && sy > 0f) while (abs(ay) >= sy) {
                emit(if ((ay > 0) != invert) Act.DOWN else Act.UP); ay -= if (ay > 0) sy else -sy
            }
        }
    }
}

/**
 * Rangée qui défile librement au doigt (avec élan, puis s'arrête sur un élément centré) et glisse
 * jusqu'à la sélection quand on navigue à la manette. [item] reçoit l'écart au centre (0 = centré, 1 = voisin).
 */
@Composable
internal fun SnapRow(
    count: Int,
    sel: Int,
    onSel: (Int) -> Unit,
    itemW: Dp,
    gap: Dp,
    scrollEnabled: Boolean,
    key: (Int) -> Any,
    item: @Composable (i: Int, distance: () -> Float) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val side = ((maxWidth - itemW) / 2).coerceAtLeast(0.dp)
        val row = rememberLazyListState(sel.coerceAtLeast(0))
        val fling = rememberSnapFlingBehavior(row)
        val select by rememberUpdatedState(onSel)
        val current by rememberUpdatedState(sel)
        fun centered(): Int? {
            val info = row.layoutInfo
            val c = (info.viewportStartOffset + info.viewportEndOffset) / 2
            return info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - c) }?.index
        }
        LaunchedEffect(sel, count) {
            if (row.isScrollInProgress || count == 0) return@LaunchedEffect
            if (row.layoutInfo.visibleItemsInfo.none { it.index == sel }) row.scrollToItem(sel)
            val info = row.layoutInfo
            val it = info.visibleItemsInfo.firstOrNull { it.index == sel } ?: return@LaunchedEffect
            val d = it.offset + it.size / 2 - (info.viewportStartOffset + info.viewportEndOffset) / 2
            if (abs(d) > 1) row.animateScrollBy(d.toFloat(), tween(480, easing = EaseOut))
        }
        LaunchedEffect(row) {
            snapshotFlow { row.isScrollInProgress }.collect { moving ->
                if (!moving) centered()?.let { if (it != current) select(it) }
            }
        }
        val stepPx = with(LocalDensity.current) { (itemW + gap).toPx() }
        LazyRow(
            state = row, flingBehavior = fling, userScrollEnabled = scrollEnabled,
            contentPadding = PaddingValues(horizontal = side), horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(count, key = key) { i ->
                item(i) {
                    val info = row.layoutInfo
                    val it = info.visibleItemsInfo.firstOrNull { it.index == i }
                    if (it == null) 1f else (abs(it.offset + it.size / 2 - (info.viewportStartOffset + info.viewportEndOffset) / 2f) / stepPx).coerceIn(0f, 1f)
                }
            }
        }
    }
}

// ===================================================================================
// Écran principal
// ===================================================================================
@Composable
fun KapsulApp(st: LauncherState) {
    val d = LocalDensity.current
    val type = if (Theme.light) LocalTextStyle.current.copy(fontFamily = HandFont) else LocalTextStyle.current
    CompositionLocalProvider(LocalLook provides look(st), LocalTextStyle provides type, LocalDensity provides Density(d.density, d.fontScale * st.textScale())) {
        BoxWithConstraints(
            Modifier.fillMaxSize().background(Bg).pointerInput(Unit) {
                // Toucher ailleurs que la barre de recherche ferme le clavier.
                awaitEachGesture {
                    val d = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (st.searchFocused && searchBounds?.contains(d.position) != true) st.blurRequest++
                }
            },
        ) {
            val portrait = maxHeight > maxWidth
            val ratio = maxWidth / maxHeight
            SideEffect { st.portrait = portrait; st.screenRatio = ratio }
            SystemBars()
            Backdrop(st)
            if (!st.settingsOpen && st.picker == null) Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                TopBar(st)
                Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                    when (st.section) {
                        Section.HOME -> HomeScreen(st)
                        Section.EMU -> if (st.open == null) EmuHome(st) else GamesScreen(st)
                        Section.APPS -> AppsScreen(st)
                    }
                }
                if (st.hints || st.moving != null) Hints(st) else Spacer(Modifier.height(16.dp))
            }
            if (st.settingsOpen) SettingsScreen(st)
            st.picker?.let { PickerOverlay(st, it) }
            st.menu?.let { MenuOverlay(st, it) }
            st.colorPick?.let { ColorPicker(st, it) }
            st.crop?.let { CropOverlay(st, it) }
            st.remapStep?.let { RemapOverlay(st, it) }
            st.text?.let { TextOverlay(st, it) }
            st.inserting?.let { InsertOverlay(st, it) }
            ToastView(st, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** Barres d'Android et fond de la fenêtre assortis au style. */
@Composable
private fun SystemBars() {
    val window = (LocalContext.current as? android.app.Activity)?.window ?: return
    val ink = Theme.light
    val c = Bg.toArgb()
    LaunchedEffect(ink) {
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(c))
        @Suppress("DEPRECATION") run { window.statusBarColor = c; window.navigationBarColor = c }
        @Suppress("DEPRECATION") run {
            val v = window.decorView
            val light = android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            v.systemUiVisibility = if (ink) v.systemUiVisibility or light else v.systemUiVisibility and light.inv()
        }
    }
}

@Composable
private fun ToastView(st: LauncherState, modifier: Modifier) {
    val msg = st.toast ?: return
    LaunchedEffect(msg) { delay(2600); st.toast = null }
    Text(
        msg, color = if (Theme.punk) Color.White else Fg, fontSize = 15.sp, textAlign = TextAlign.Center,
        modifier = modifier
            .padding(bottom = 72.dp, start = 24.dp, end = 24.dp)
            .inked(soft(14.dp))
            .background(if (Theme.punk) Ink else if (Theme.light) Color.White else Color(0xEE0D1117), soft(14.dp))
            .border(1.dp, if (Theme.light) Color.Transparent else Color(0xFF233041), soft(14.dp))
            .padding(horizontal = 18.dp, vertical = 10.dp),
    )
}

// ---------- Fonds ----------
/** Fond propre au jeu ou à la console sélectionnée (s'il y en a un), sinon le fond choisi dans les paramètres. */
@Composable
internal fun Backdrop(st: LauncherState) {
    val tint by animateColorAsState(Color(st.tint()), tween(500), label = "tint")
    val g = st.selectedGame()
    val shelf = if (st.section == Section.EMU) (st.open ?: st.currentShelf()) else (st.homeItems().getOrNull(st.homeSel) as? HomeItem.ShelfItem)?.shelf
    val keys = listOfNotNull(g?.let { "bg:" + it.key }, shelf?.let { "bg:shelf:" + it.id })
    keys.forEach { k -> LaunchedEffect(k, st.covers.version) { st.covers.requestCustom(k) } }
    val own = keys.firstOrNull { st.covers.images[it] != null }
    LaunchedEffect(st.bg, st.covers.version) { if (st.bg == "image") st.covers.requestCustom("bg:global") }
    Crossfade(own ?: st.bg, animationSpec = tween(450), label = "bg") { k ->
        Box(Modifier.fillMaxSize()) {
            val img = if (k.startsWith("bg:")) st.covers.images[k] else if (k == "image") st.covers.images["bg:global"] else null
            when {
                img != null -> {
                    Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(if (Theme.light) listOf(Color(0x99FFFFFF), Color(0xCCFFFFFF)) else listOf(Color(0x66000000), Color(0xBB000000)))))
                }
                k == "video" && st.bgVideo != null -> {
                    VideoBackdrop(st.bgVideo!!, Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(if (Theme.light) Color(0xA6FFFFFF) else Color(0x77000000)))
                }
                else -> Pattern(if (k == "image" || k == "video") "tint" else k, tint)
            }
        }
    }
}

private fun bgPhase() = (System.currentTimeMillis() % 14_000L) / 14_000f

@Composable
private fun Pattern(bg: String, tint: Color) {
    val accent = LocalLook.current.accent
    val pattern = bg == "squares" || bg == "dots"
    // Phase tirée de l'horloge : l'animation continue au même point quand on ouvre ou ferme un écran.
    val phase = if (pattern) produceState(bgPhase()) { while (true) withFrameMillis { value = bgPhase() } } else null
    Canvas(Modifier.fillMaxSize()) {
        if (Theme.aero) sky(tint, dusk = bg == "night", bubbles = !pattern)
        else if (Theme.ink) {
            if (Theme.punk) comic(if (bg == "night") Color(0xFF6C7BD0) else tint, accent, rays = !pattern)
            else calm(if (bg == "night") Color(0xFF7F93CC) else tint, dots = !pattern)
        } else if (Theme.clean) {
            drawRect(Brush.verticalGradient(listOf(mix(if (bg == "night") Color(0xFF7F93CC) else tint, Color.White, .78f), Bg)))
        } else if (bg == "night") {
            drawRect(Brush.radialGradient(listOf(Color(0xFF1A2433), Color(0xFF0A0E14), Color(0xFF06080B)), center = Offset(size.width * .8f, 0f), radius = size.width))
        }
        if (pattern) {
            val step = 48.dp.toPx()
            val shift = (phase?.value ?: 0f) * step
            if (bg == "squares") {
                var x = -shift
                while (x < size.width) { drawLine(tone(0x20), Offset(x, 0f), Offset(x, size.height), 1.5f); x += step }
                var y = 0f
                while (y < size.height) { drawLine(tone(0x20), Offset(0f, y), Offset(size.width, y), 1.5f); y += step }
            } else {
                var y = step / 2
                while (y < size.height) {
                    var x = step / 2 - shift
                    while (x < size.width + step) { drawCircle(tone(0x26), 3.dp.toPx(), Offset(x, y)); x += step }
                    y += step
                }
            }
        }
        if (bg != "night" && !Theme.light) {
            drawRect(Brush.radialGradient(listOf(tint.copy(alpha = if (pattern) .22f else .32f), Color.Transparent), center = Offset(size.width / 2, -size.height * .15f), radius = size.width * .65f))
        }
    }
}

// ---------- Barre du haut et indications ----------
@Composable
private fun TopBar(st: LauncherState) {
    val lk = LocalLook.current
    Row(TopBarModifier(st), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            if (Theme.punk && !st.portrait) CutTitle("Kapsul", 17, lk.accent) else if (!st.portrait) Text("KAPSUL", color = Fg, fontWeight = FontWeight.Black, fontSize = 16.sp, letterSpacing = 1.sp)
        }
        Tabs(st)
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            if (st.secondDisplay != null && st.screen2 != "off" && !st.portrait) {
                KIcon("dual", Mute, 18.dp)
                Spacer(Modifier.width(12.dp))
            }
            CornerButton("gear", st.settingsOpen) { st.openSettings() }
        }
    }
}

/** Barre du haut : même hauteur et mêmes marges partout (le bouton de droite ne bouge jamais). */
@Composable
internal fun TopBarModifier(st: LauncherState) = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = if (st.portrait) 12.dp else 24.dp, vertical = 4.dp)

/** Bouton rond en haut à droite : engrenage sur l'écran principal, ← dans les paramètres. */
@Composable
internal fun CornerButton(icon: String, active: Boolean, onClick: () -> Unit) {
    val lk = LocalLook.current
    Box(
        Modifier.size(44.dp).padding(if (Theme.punk) 3.dp else 0.dp).inked(pill(5), if (Theme.punk) 2.5.dp else 2.dp, if (Theme.punk) 2.dp else 3.dp).clip(pill(5)).background(if (active) lk.accent else if (Theme.punk) Ink else paper(0x22)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { KIcon(icon, if (active) OnAccent else if (Theme.punk) Color.White else Fg, 26.dp) }
}

private val TAB_ICONS = mapOf(Section.HOME to "home", Section.EMU to "pad", Section.APPS to "apps")

/** Onglets des sections, avec une pastille qui glisse et prend la largeur de l'onglet choisi. */
@Composable
private fun Tabs(st: LauncherState) {
    val lk = LocalLook.current
    val bounds = remember { mutableStateMapOf<Section, Rect>() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val style = if (st.portrait && st.tabStyle == "both") "icons" else st.tabStyle
    Box(Modifier.inked(pill(2), if (Theme.punk) 2.5.dp else 2.dp, 3.dp).background(if (Theme.punk) Ink else if (Theme.light) Panel else Color(0x40000000), pill(2)).padding(horizontal = if (Theme.punk) 10.dp else 0.dp).onGloballyPositioned { origin = it.positionInRoot() }) {
        SlideFrame({ bounds[st.section]?.translate(-origin.x, -origin.y) }, st.section, pill(7), Color.Transparent, if (Theme.light) lk.accent else Fg, 0.dp)
        Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (st.hints) Shoulder(st, 'l')
            Section.entries.forEach { s ->
                val on = s == st.section
                val c by animateColorAsState(if (on) (if (Theme.light) textOn(lk.accent) else Bg) else if (Theme.punk) Color.White else Mute, ease(300), label = "tab")
                Row(
                    Modifier.clip(CircleShape)
                        .onGloballyPositioned { p -> val o = p.positionInRoot(); bounds[s] = Rect(o.x, o.y, o.x + p.size.width, o.y + p.size.height) }
                        .clickable { st.section = s; st.settingsOpen = false; st.moving = null }
                        .padding(horizontal = if (style == "icons") 14.dp else 16.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (style != "text") KIcon(TAB_ICONS[s]!!, c, 24.dp)
                    if (style == "both") Spacer(Modifier.width(8.dp))
                    if (style != "icons") Text(s.label, color = c, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                }
            }
            if (st.hints) Shoulder(st, 'r')
        }
    }
}

private fun shoulders(st: LauncherState): Pair<String, String> {
    val (l, r) = when (st.buttons) { "ps" -> "L1" to "R1"; "nintendo" -> "L" to "R"; else -> "LB" to "RB" }
    val kl = st.keyFor("l"); val kr = st.keyFor("r")
    return (if (kl == android.view.KeyEvent.KEYCODE_BUTTON_L1) l else keyName(kl)) to (if (kr == android.view.KeyEvent.KEYCODE_BUTTON_R1) r else keyName(kr))
}

/** Gâchette L ou R : icône personnalisée si l'utilisateur en a mis une. */
@Composable
private fun Shoulder(st: LauncherState, which: Char) {
    val key = "btn:$which"
    if (st.buttons == "custom") {
        LaunchedEffect(key, st.covers.version) { st.covers.requestCustom(key) }
        val img = st.covers.images[key]
        if (img != null) {
            Image(img, null, Modifier.size(28.dp).clip(RoundedCornerShape(6.dp)), contentScale = ContentScale.Crop)
            return
        }
    }
    val (l, r) = shoulders(st)
    Text(
        if (which == 'l') l else r, color = if (Theme.light) Ink else Color(0xFFCFD7E1), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.background(if (Theme.punk) Color.White else tone(0x22), RoundedCornerShape(if (Theme.punk) 3.dp else 6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** Lettre et couleur d'un bouton selon la disposition et le style d'icônes. role : a, b, x, y. */
internal fun glyph(st: LauncherState, role: Char): Pair<String, Color> {
    // Position physique de la touche qui joue ce rôle (Android nomme A, B, X, Y selon leur place sur une manette Xbox).
    val code = st.keyFor(role.toString())
    val pos = when (code) {
        android.view.KeyEvent.KEYCODE_BUTTON_A -> "bottom"
        android.view.KeyEvent.KEYCODE_BUTTON_B -> "right"
        android.view.KeyEvent.KEYCODE_BUTTON_X -> "left"
        android.view.KeyEvent.KEYCODE_BUTTON_Y -> "top"
        else -> return keyName(code) to Color(0xFFE8EDF3)
    }
    return when (st.buttons) {
        "nintendo" -> (mapOf("bottom" to "B", "right" to "A", "left" to "Y", "top" to "X")[pos]!!) to Color(0xFFE8EDF3)
        "ps" -> mapOf("bottom" to ("✕" to Color(0xFF8FB4FF)), "right" to ("○" to Color(0xFFFF7A7A)), "left" to ("□" to Color(0xFFFF9CE0)), "top" to ("△" to Color(0xFF4FDCAE)))[pos]!!
        else -> mapOf("bottom" to ("A" to Color(0xFF5DC04A)), "right" to ("B" to Color(0xFFE2453C)), "left" to ("X" to Color(0xFF3B82E0)), "top" to ("Y" to Color(0xFFF0B91E)))[pos]!!
    }
}

@Composable
internal fun Glyph(st: LauncherState, role: Char) {
    if (st.buttons == "custom") {
        val key = "btn:$role"
        LaunchedEffect(key, st.covers.version) { st.covers.requestCustom(key) }
        val img = st.covers.images[key]
        if (img != null) {
            Image(img, null, Modifier.size(26.dp).clip(CircleShape), contentScale = ContentScale.Crop)
            return
        }
    }
    val (ch, col) = glyph(st, role)
    Box(
        Modifier.heightIn(min = 24.dp).widthIn(min = 24.dp).then(if (Theme.punk) Modifier.inked(CircleShape, 0.dp, 0.dp, 1.5.dp) else Modifier.inked(CircleShape, 1.8.dp, 2.dp)).background(if (st.buttons == "ps") Color(0xFF1D2430) else col, CircleShape)
            .padding(horizontal = if (ch.length > 1) 6.dp else 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(ch, color = if (st.buttons == "ps") col else OnAccent, fontWeight = FontWeight.Black, fontSize = if (ch.length > 2) 9.sp else 12.sp, maxLines = 1)
    }
}

@Composable
internal fun Hints(st: LauncherState) {
    val list = when {
        st.crop != null -> listOf(' ' to "L / R : pivoter", 'x' to "Image entière", 'a' to "Valider", 'b' to "Annuler")
        st.text != null -> listOf('a' to "Valider", 'b' to "Annuler")
        st.colorPick != null -> listOf('x' to "/ Y : couleurs prédéfinies", ' ' to "Croix : teinte, L / R : luminosité", 'a' to "Valider", 'b' to "Annuler")
        st.menu != null -> listOf('a' to "Choisir", 'b' to "Fermer")
        st.picker != null -> listOf('y' to "Rechercher", 'a' to if (st.picker!!.multi) "Cocher" else "Choisir", 'b' to "Fermer")
        st.moving != null -> listOf(' ' to "Croix ou doigt : déplacer", 'a' to "Terminer", 'b' to "Annuler (ou toucher ailleurs)")
        st.settingsOpen -> if (st.setInRows) listOf('a' to "Modifier", 'b' to "Retour") else listOf('a' to "Ouvrir", 'b' to "Fermer")
        st.section == Section.HOME -> listOf('a' to "Ouvrir", 'x' to "Retirer", 'a' to "maintenu : options")
        st.section == Section.APPS -> listOf('y' to "Rechercher", 'a' to "Ouvrir", 'x' to "Épingler", 'a' to "maintenu : options")
        st.open != null -> listOf('y' to "Affichage", 'x' to "Favori", 'a' to "Jouer", 'a' to "maintenu : options", 'b' to "Retour")
        st.menuMode == "xmb" -> listOf('y' to if (st.tab == "consoles") "Dossiers" else "Consoles", 'x' to "Favori", 'a' to "Jouer", 'a' to "maintenu : options")
        else -> listOf('y' to if (st.tab == "consoles") "Dossiers" else "Consoles", 'a' to "Ouvrir", 'a' to "maintenu : options")
    }
    val shown = if (st.portrait) list.take(if (Theme.punk) 2 else 3) else list
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = if (st.portrait) 10.dp else 24.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(if (Theme.punk) 7.dp else if (st.portrait) 12.dp else 20.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically,
    ) {
        shown.forEachIndexed { n, (role, label) ->
            Row(if (Theme.punk) Modifier.slab(false, n + 11).padding(start = 12.dp, end = 14.dp, top = 4.dp, bottom = 4.dp) else Modifier, verticalAlignment = Alignment.CenterVertically) {
                if (role != ' ') { Glyph(st, role); Spacer(Modifier.width(8.dp)) }
                Text(label, color = if (Theme.punk) Color.White else Fg.copy(alpha = .85f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

// ---------- Jaquettes ----------
private fun hue(s: String) = (abs(s.hashCode()) % 360).toFloat()

/** Forme d'une jaquette selon le format choisi et la console (CD rond, cartouche, UMD…). */
internal fun coverShapeOf(st: LauncherState, sys: GameSystem? = null): Shape = when {
    st.coverRound(sys) -> CircleShape
    st.coverShape == "square" -> RoundedCornerShape(2.dp)
    st.coverShape == "rsquare" -> RoundedCornerShape(16)
    st.model3d(sys) != null -> soft(12.dp, 4)
    st.asSupport && mediaOf(sys?.id) == Media.UMD -> RoundedCornerShape(topStartPercent = 45, topEndPercent = 45, bottomStartPercent = 10, bottomEndPercent = 10)
    st.asSupport -> RoundedCornerShape(topStartPercent = 6, topEndPercent = 6, bottomStartPercent = 12, bottomEndPercent = 12)
    else -> RoundedCornerShape(6.dp)
}

/** Couleur de la coque d'une cartouche ou d'un UMD. */
private fun shellColor(sys: GameSystem): Color = when (sys.id) {
    "gba", "nds", "3ds", "gb", "gbc", "n64", "snes" -> Color(0xFF3A3D44)
    "md", "32x", "sms" -> Color(0xFF1A1B1F)
    "psp" -> Color(0xFF26282E)
    else -> Color(0xFF2E3138)
}

/** Jaquette d'un jeu : image trouvée ou téléchargée, icône pour un jeu Android, sinon boîte générée. */
@Composable
fun Cover(st: LauncherState, g: Game, modifier: Modifier = Modifier, selected: Boolean = false, live: Boolean = selected) {
    val lk = LocalLook.current
    val img = st.covers.images[g.key]
    LaunchedEffect(g.key, st.covers.version) { st.covers.request(g) }
    val shape = coverShapeOf(st, g.sys)
    val round = st.coverRound(g.sys)
    st.model3d(g.sys, g)?.let { return Support3d(st, g, it, modifier.aspectRatio(st.coverRatio(g)).then(if (Theme.punk) Modifier.burst(selected, lk.accent) else Modifier.ring(selected, lk.accent, shape)), live) }
    val media = if (st.asSupport) mediaOf(g.sys.id) else null
    val shell = media == Media.CART || media == Media.UMD
    if (media != null && g.rom != null) {
        LaunchedEffect(g.key, st.covers.version) { st.covers.requestMedia(g) }
        st.covers.images[Covers.mediaKey(g.key)]?.let { return SupportImage(it, g, media, modifier.aspectRatio(st.coverRatio(g)).ring(selected, lk.accent, shape), shape) }
    }
    val art: @Composable (Modifier) -> Unit = { m ->
        Box(m, contentAlignment = Alignment.Center) {
            when {
                img != null -> Image(img, g.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                g.app?.icon != null -> Image(g.app.icon!!, g.title, Modifier.fillMaxSize(.62f))
                else -> {
                    val h = hue(g.title)
                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(if (Theme.aero) listOf(Color.hsv(h, .22f, 1f), Color.hsv((h + 25) % 360, .58f, .92f)) else if (Theme.ink) listOf(Color.hsv(h, .38f, .96f), Color.hsv(h, .38f, .96f)) else listOf(Color.hsv(h, .55f, .42f), Color.hsv((h + 50) % 360, .6f, .14f)))))
                    if (Theme.ink) Canvas(Modifier.fillMaxSize()) {
                        drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(0f, size.height * .72f); lineTo(size.width, size.height * .42f); lineTo(size.width, size.height); lineTo(0f, size.height); close() }, Color.hsv(h, .52f, .84f))
                    }
                    if (!round && !shell) Text(
                        g.sys.short.uppercase(), color = Color.White, fontSize = 9.sp, overflow = TextOverflow.Clip, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                        modifier = Modifier.align(Alignment.TopStart).fillMaxWidth().background(Color(g.sys.color)).padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        if (maxWidth >= 56.dp) Text(
                            g.title, color = if (Theme.light && !Theme.clean) Ink else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black, lineHeight = 15.sp, maxLines = if (round) 2 else 4, overflow = TextOverflow.Ellipsis,
                            textAlign = if (round) TextAlign.Center else TextAlign.Start,
                            modifier = if (round) Modifier.align(Alignment.BottomCenter).padding(start = 18.dp, end = 18.dp, bottom = maxWidth * .14f)
                            else Modifier.align(Alignment.BottomStart).padding(6.dp),
                        )
                    }
                }
            }
        }
    }
    // Boîte : l'image entière, sans rognage (le cadre a déjà son format).
    Box(
        modifier.aspectRatio(st.coverRatio(g)).burst(selected, lk.accent, 18.dp).inked(shape, 2.2.dp, 3.dp, 2.dp).clip(shape).background(if (shell) shellColor(g.sys) else Color(0xFF151A22)).ring(selected, lk.accent, shape),
        contentAlignment = Alignment.Center,
    ) {
        when (media) {
            Media.CART -> {
                // Cartouche : stries en haut, étiquette avec l'image.
                Canvas(Modifier.fillMaxSize()) {
                    val n = 5; val w = size.width * .5f; val x0 = (size.width - w) / 2; val y = size.height * .05f
                    for (k in 0 until n) drawLine(Color(0x33FFFFFF), Offset(x0 + w * k / (n - 1), y), Offset(x0 + w * k / (n - 1), y + size.height * .05f), 2.dp.toPx())
                }
                art(Modifier.fillMaxSize().padding(start = 8.dp, end = 8.dp, top = 22.dp, bottom = 8.dp).clip(RoundedCornerShape(4.dp)))
            }
            Media.UMD -> {
                art(Modifier.fillMaxSize().padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 16.dp).clip(RoundedCornerShape(topStartPercent = 45, topEndPercent = 45, bottomStartPercent = 6, bottomEndPercent = 6)))
            }
            else -> art(Modifier.fillMaxSize())
        }
        if (round) Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            drawCircle(Color(0x55FFFFFF), r * .2f, center)
            drawCircle(if (Theme.light) Ink else Bg, r * .09f, center)
            drawCircle(Color(0x33FFFFFF), r - 1.dp.toPx(), center, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
        }
    }
}

/** Le support du jeu tel qu'il est : l'image montre déjà la cartouche, le disque ou l'UMD. */
@Composable
private fun SupportImage(img: ImageBitmap, g: Game, media: Media, modifier: Modifier, shape: Shape) {
    val bare = remember(img) { media == Media.UMD && LabelArt.isBareDisc(img.asAndroidBitmap()) }
    Box(modifier, contentAlignment = Alignment.Center) {
        when {
            // Image du disque sans sa coque : on dessine la coque de l'UMD autour.
            bare -> Box(Modifier.fillMaxSize().clip(shape).background(shellColor(g.sys)), contentAlignment = Alignment.Center) {
                Image(img, g.title, Modifier.fillMaxSize(.9f), contentScale = ContentScale.Fit)
            }
            media == Media.DISC -> Image(img, g.title, Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
            else -> Image(img, g.title, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
    }
}

/** Forme des cartes des consoles et des dossiers. */
internal fun cardShapeOf(st: LauncherState, k: Float = 1f): Shape = when (st.cardCorner) {
    "square" -> RoundedCornerShape(4.dp)
    "round" -> CircleShape
    else -> soft(26.dp * k, 6)
}

/** Logo (image du nom) d'une console ou d'un jeu, seulement si les noms sont affichés en logo. */
@Composable
internal fun logoImage(st: LauncherState, key: String) = if (st.nameStyle == "logo") customImage(st, key) else null

/** Image personnelle (carte, logo) d'une console, d'un dossier ou d'un jeu, si l'utilisateur en a choisi une. */
@Composable
internal fun customImage(st: LauncherState, key: String) = st.covers.images[key].also {
    LaunchedEffect(key, st.covers.version) { st.covers.requestCustom(key) }
}

// ---------- Tuiles ----------
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Tile(label: String, selected: Boolean, onClick: () -> Unit, onLong: () -> Unit, span: Int = 1, bg: Color = Panel, content: @Composable () -> Unit) {
    val lk = LocalLook.current
    val s by animateFloatAsState(if (selected) 1.05f else 1f, ease(300), label = "s")
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(tilePad)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(span.toFloat()).scale(s).inked(lk.shape, shadow = 3.dp).clip(lk.shape).background(bg)
                .combinedClickable(onClick = onClick, onLongClick = onLong),
            contentAlignment = Alignment.Center,
        ) { content() }
        Spacer(Modifier.height(if (Theme.light) 12.dp else 6.dp))
        Text(label, color = if (selected || Theme.punk) Fg else Mute, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun AppIcon(app: AppEntry) {
    val icon = app.icon
    if (icon != null) Image(icon, app.label, Modifier.fillMaxSize(.7f))
    else Text(app.label.take(2), color = Fg, fontWeight = FontWeight.Black, fontSize = 22.sp)
}

internal suspend fun LazyGridState.ensureVisible(i: Int) {
    val info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.index == i }
    if (item == null || item.offset.y < 0 || item.offset.y + item.size.height > info.viewportEndOffset) animateScrollToItem(i)
}

internal suspend fun LazyListState.ensureVisible(i: Int) {
    val info = layoutInfo
    val full = info.visibleItemsInfo.filter { it.offset >= info.viewportStartOffset && it.offset + it.size <= info.viewportEndOffset }
    if (full.any { it.index == i }) return
    if (full.isEmpty() || i < full.first().index) animateScrollToItem(i) else animateScrollToItem((i - full.size + 1).coerceAtLeast(0))
}

private fun frameColor(st: LauncherState, lk: Look, moving: Boolean) = if (moving && st.moving != null) Color.White else lk.accent
private fun frameFill(st: LauncherState, lk: Look, moving: Boolean) = if (moving && st.moving != null) lk.accent.copy(alpha = .28f) else Color.Transparent

@Composable
internal fun PlusTile(label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        KIcon("plus", Mute, 40.dp)
        if (label.isNotEmpty()) Text(label, color = Mute, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
    }
}

// ---------- Accueil ----------
@Composable
private fun HomeScreen(st: LauncherState) {
    val lk = LocalLook.current
    val items = st.homeItems()
    val grid = rememberLazyGridState()
    val mv = st.moving?.kind == "home"
    val cols = st.cols(HOME_COLS)
    LaunchedEffect(st.homeSel) { grid.ensureVisible(st.homeSel) }
    Box(Modifier.fillMaxSize().padding(horizontal = if (st.portrait) 12.dp else 40.dp).swipeTo(st, mv, 90.dp, 90.dp, invert = false)) {
        val px = with(LocalDensity.current) { tilePad.toPx() }
        LazyVerticalGrid(GridCells.Fixed(cols), state = grid, userScrollEnabled = !mv, contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp)) {
            itemsIndexed(items, key = { _, it -> it.key }, span = { _, it -> GridItemSpan(it.span.coerceAtMost(cols)) }) { i, it ->
                val sp = it.span.coerceAtMost(cols)
                Tile(
                    if (it is HomeItem.Picture || it == HomeItem.Add) "" else it.label, i == st.homeSel, onClick = { st.touch(i) }, onLong = { st.longTouch(i) }, span = sp,
                    bg = if (it == HomeItem.Add) paper(0x18) else Panel,
                ) {
                    when (it) {
                        is HomeItem.App -> AppIcon(it.app)
                        is HomeItem.GameItem -> Cover(st, it.game, Modifier.fillMaxHeight(), live = i == st.homeSel && !mv)
                        is HomeItem.Action -> Text(it.label, color = Fg.copy(alpha = .85f), fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(8.dp))
                        is HomeItem.ShelfItem -> MiniCard(st, it.shelf)
                        is HomeItem.Widget -> WidgetBox(st, it.id, Modifier.fillMaxSize())
                        is HomeItem.Picture -> PictureBox(File(st.covers.homeDir, it.file), Modifier.fillMaxSize())
                        HomeItem.Add -> PlusTile("Ajouter")
                    }
                }
            }
        }
        val sp = items.getOrNull(st.homeSel)?.span?.coerceAtMost(cols) ?: 1
        GridFrame(grid, st.homeSel, lk.shape, frameColor(st, lk, mv), frameFill(st, lk, mv), tileArea(px, sp))
    }
}

/** Petite carte de console ou de dossier (raccourci de l'accueil). */
@Composable
private fun MiniCard(st: LauncherState, s: Shelf) {
    val img = customImage(st, "shelf:${s.id}")
    val logo = logoImage(st, "logo:shelf:${s.id}")
    Box(Modifier.fillMaxSize().background(cardFill(Color(s.color))), contentAlignment = Alignment.Center) {
        when {
            img != null -> Image(img, s.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            logo != null -> Image(logo, s.name, Modifier.fillMaxSize(.7f), contentScale = ContentScale.Fit)
            else -> Text(s.short, color = if (Theme.light) textOn(Color(s.color)) else Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp, maxLines = 2, textAlign = TextAlign.Center, modifier = Modifier.padding(6.dp))
        }
    }
}

// ---------- Émulateurs : étagères ----------
@Composable
private fun EmuHome(st: LauncherState) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = if (st.portrait) 16.dp else 40.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("consoles" to "Consoles", "dossiers" to "Dossiers").forEach { (id, label) ->
                val on = st.tab == id
                val bgc by animateColorAsState(if (on) (if (Theme.punk) Ink else if (Theme.light) Panel else tone(0x22)) else Color.Transparent, ease(300), label = "t")
                Text(
                    label, color = if (on) (if (Theme.punk) Color.White else Fg) else Mute, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.then(if (on) (if (Theme.punk) Modifier.inked(pill(9), 2.2.dp, 0.dp, 1.5.dp) else Modifier.inked(CircleShape, 2.dp, 2.dp)) else Modifier).clip(pill(9)).background(bgc)
                        .clickable { if (!on) { st.moving = null; st.input(Act.Y) } }.padding(horizontal = 14.dp, vertical = 5.dp),
                )
            }
            if (st.hints) Glyph(st, 'y')
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (st.menuMode) {
                "xmb" -> Xmb(st)
                "grid" -> ShelfGrid(st)
                else -> Carousel(st)
            }
        }
    }
}

/** Ligne d'infos détaillées (seulement sur l'écran 2). */
internal fun shelfSubtitle(st: LauncherState, s: Shelf): String = when (s) {
    is Shelf.Sys -> {
        val emu = if (s.sys.id == ANDROID_ID) "Applis natives" else st.emuLabels[s.sys.id] ?: "Émulateur à choisir"
        val folder = if (s.sys.id == ANDROID_ID) "" else st.folder(s.sys.id)?.let { " · " + Repo.folderLabel(it) } ?: " · aucun dossier"
        "${s.sys.maker} · $emu$folder"
    }
    is Shelf.Folder -> if (s.id == FAV_ID) "Vos jeux préférés, toutes consoles" else "Dossier personnel"
    Shelf.Recent -> "Les derniers jeux lancés"
    Shelf.NewFolder -> "Regroupez des jeux de plusieurs consoles"
    Shelf.AddSystem -> "Ajouter une plateforme ou en créer une"
}

internal fun countLabel(st: LauncherState, s: Shelf): String? = when {
    s is Shelf.Sys && st.scanning[s.id] == true -> "Analyse…"
    s == Shelf.NewFolder || s == Shelf.AddSystem -> null
    else -> st.count(s)?.let { "$it jeux" } ?: "À configurer"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShelfCard(st: LauncherState, s: Shelf, ring: Boolean, modifier: Modifier, onClick: () -> Unit, onLong: () -> Unit) {
    val lk = LocalLook.current
    val shape = cardShapeOf(st, lk.k)
    val c = Color(s.color)
    val plus = s == Shelf.NewFolder || s == Shelf.AddSystem
    val img = if (plus) null else customImage(st, "shelf:${s.id}")
    val logo = if (plus) null else logoImage(st, "logo:shelf:${s.id}")
    val bgMod = when {
        plus -> Modifier.background(paper(0x22)).border(2.dp, if (Theme.light) Color.Transparent else tone(0x33), shape)
        st.cardStyle == "sober" -> Modifier.background(if (Theme.light) Panel else Color(0xFF121820))
        st.cardStyle == "outline" -> Modifier.background(if (Theme.light) mix(c, Color.White, .82f) else Color(0x55000000)).border(if (Theme.ink) 7.dp else 3.dp, c.copy(alpha = .85f), shape)
        else -> Modifier.background(cardFill(c, .65f))
    }
    Box(modifier.burst(ring, lk.accent, 28.dp).inked(shape, 3.dp, 6.dp, 3.dp).clip(shape).then(bgMod).ring(ring && (!Theme.punk || movingShelves(st)), frameColor(st, lk, true), shape, 4.dp).combinedClickable(onClick = onClick, onLongClick = onLong)) {
        when {
            plus -> Box(Modifier.align(Alignment.Center)) { PlusTile(if (s == Shelf.AddSystem) "Plateforme" else "Dossier") }
            img != null -> Image(img, s.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            logo != null -> Image(logo, s.name, Modifier.fillMaxSize(.62f).align(Alignment.Center), contentScale = ContentScale.Fit)
            else -> {
                val titleColor = if (Theme.light) (if (st.cardStyle == "color") textOn(c) else Ink) else if (st.cardStyle == "outline") mix(c, Color.White, .35f) else Color.White
                if (Theme.punk) CutTitle(s.short, (34 * lk.k).toInt(), if (st.cardStyle == "color") lk.accent else c, Modifier.align(Alignment.Center).padding(horizontal = 12.dp))
                else Text(
                    s.short, color = titleColor, fontWeight = FontWeight.Black, fontSize = 32.sp * lk.k, maxLines = 2,
                    textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.Center).padding(horizontal = 16.dp),
                )
                if (st.cardStyle == "sober") Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp).width(70.dp).height(5.dp).background(c, CircleShape))
            }
        }
        if (s !is Shelf.Sys && !plus && img == null) {
            val g = st.gamesOf(s).take(3)
            Row(Modifier.align(Alignment.BottomEnd).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                g.forEach { Cover(st, it, Modifier.width(38.dp * lk.k)) }
            }
        }
    }
}

internal fun mix(a: Color, b: Color, t: Float) = Color(a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, 1f)

private fun movingShelves(st: LauncherState) = st.moving?.kind == "systems" || st.moving?.kind == "folders"

@Composable
private fun Carousel(st: LauncherState) {
    val lk = LocalLook.current
    val shelves = st.shelves()
    val sel = st.shelfSel.coerceIn(0, shelves.lastIndex)
    val mv = movingShelves(st)
    BoxWithConstraints(Modifier.fillMaxSize().swipeTo(st, mv, 110.dp, 0.dp, invert = false)) {
        val ratio = st.cardRatio()
        val wk = if (st.portrait) .78f else .38f
        val cardW = min(min((maxWidth * wk * lk.k).value, (maxHeight * .62f * ratio).value), 560f).dp
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            key(st.tab) {
                SnapRow(shelves.size, sel, { st.shelfSel = it }, cardW, 22.dp, !mv, { shelves[it].id }) { i, dist ->
                    ShelfCard(
                        st, shelves[i], i == sel, Modifier.width(cardW).aspectRatio(ratio).graphicsLayer {
                            // La carte choisie est nette tout de suite : son contour se voit dès l'appui, pas à l'arrivée.
                            val d = if (i == sel) dist() * .35f else dist(); val k = 1f - .14f * d
                            scaleX = k; scaleY = k; alpha = if (i == sel) 1f else 1f - .55f * d
                        },
                        onClick = { st.touch(i) }, onLong = { st.longTouch(i) },
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            if (Theme.punk) Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) { CutTitle(shelves[sel].name, 24, lk.accent) }
            else Text(shelves[sel].name, color = Fg, fontWeight = FontWeight.Bold, fontSize = 26.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ShelfGrid(st: LauncherState) {
    val lk = LocalLook.current
    val shelves = st.shelves()
    val grid = rememberLazyGridState()
    val mv = movingShelves(st)
    LaunchedEffect(st.shelfSel) { grid.ensureVisible(st.shelfSel) }
    Box(Modifier.fillMaxSize().padding(horizontal = if (st.portrait) 12.dp else 36.dp).swipeTo(st, mv, 110.dp, 110.dp, invert = false)) {
        LazyVerticalGrid(
            GridCells.Fixed(st.cols(4)), state = grid, userScrollEnabled = !mv, modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            itemsIndexed(shelves, key = { _, s -> s.id }) { i, s ->
                ShelfCard(st, s, false, Modifier.fillMaxWidth().aspectRatio(st.cardRatio()), onClick = { st.touch(i) }, onLong = { st.longTouch(i) })
            }
        }
        GridFrame(grid, st.shelfSel, cardShapeOf(st, lk.k), frameColor(st, lk, mv), frameFill(st, lk, mv))
    }
}

/** Titre d'un jeu, ou son logo si l'utilisateur en a mis un. */
@Composable
private fun GameTitle(st: LauncherState, g: Game, size: Int, maxLogo: Dp, center: Boolean = false) {
    val logo = logoImage(st, "logo:${g.key}")
    if (logo != null) Image(logo, g.title, Modifier.heightIn(max = maxLogo).widthIn(max = maxLogo * 3), contentScale = ContentScale.Fit)
    else if (Theme.punk && g.title.length <= 26) CutTitle(g.title, size, LocalLook.current.accent)
    else Text(
        g.title, color = Fg, fontSize = size.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
        textAlign = if (center) TextAlign.Center else TextAlign.Start, lineHeight = (size + 4).sp,
    )
}

/** Mode PSP : consoles et dossiers en ligne, jeux en colonne sous l'icône choisie ; tout glisse. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Xmb(st: LauncherState) {
    val lk = LocalLook.current
    val shelves = st.shelves()
    val sel = st.shelfSel.coerceIn(0, shelves.lastIndex)
    val movingGames = st.moving?.kind == "games"
    // Mêmes formes que les cartes des consoles (réglage « Forme des consoles »).
    val xmbShape = when (st.cardCorner) { "square" -> RoundedCornerShape(4.dp); "round" -> CircleShape; else -> if (Theme.punk) CutShape(8) else RoundedCornerShape(22) }
    BoxWithConstraints(Modifier.fillMaxSize().swipeTo(st, true, 90.dp, 64.dp, invert = st.moving == null)) {
        val iconW = 78.dp * lk.k
        val gap = 30.dp
        val anchor = maxWidth * (if (st.portrait) .18f else .22f)
        val off by animateDpAsState(anchor - (iconW + gap) * sel - iconW / 2, ease(520), label = "x")
        Row(
            Modifier.offset(x = off, y = maxHeight * .05f).wrapContentWidth(Alignment.Start, unbounded = true),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            shelves.forEachIndexed { i, s ->
                val on = i == sel
                val sc by animateFloatAsState(if (on) 1.25f else 1f, ease(), label = "i")
                val al by animateFloatAsState(if (on) 1f else .45f, ease(), label = "a")
                val plus = s == Shelf.NewFolder || s == Shelf.AddSystem
                val img = if (plus) null else customImage(st, "shelf:${s.id}")
                val logo = if (plus) null else logoImage(st, "logo:shelf:${s.id}")
                Column(
                    Modifier.width(iconW).alpha(al).combinedClickable(
                        onClick = { if (st.moving != null) st.touch(i) else if (st.shelfSel == i && plus) st.input(Act.A) else st.shelfSel = i },
                        onLongClick = { st.shelfMenuAt(i) },
                    ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(iconW).scale(sc).inked(xmbShape, shadow = 3.dp).clip(xmbShape).background(cardFill(Color(s.color)))
                            .ring(on && movingShelves(st), Color.White, xmbShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            plus -> KIcon("plus", if (Theme.light) textOn(Color(s.color)) else Color.White, iconW * .5f)
                            img != null -> Image(img, s.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            logo != null -> Image(logo, s.name, Modifier.fillMaxSize(.75f), contentScale = ContentScale.Fit)
                            else -> Text(s.short.take(4), color = if (Theme.light) textOn(Color(s.color)) else Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp * lk.k, maxLines = 1)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    if (on) Text(s.short, color = Fg, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
        val s = shelves[sel]
        val games = st.gamesOf(s)
        val cur = (st.xmbSel[s.id] ?: 0).coerceIn(0, (games.size - 1).coerceAtLeast(0))
        Box(Modifier.offset(x = anchor - iconW / 2, y = maxHeight * .40f).width(maxWidth * .7f).height(maxHeight * .6f)) {
            if (games.isEmpty()) {
                Text(
                    when {
                        s == Shelf.NewFolder -> "${glyph(st, 'a').first} : créer un dossier"
                        s == Shelf.AddSystem -> "${glyph(st, 'a').first} : ajouter ou créer une plateforme"
                        s is Shelf.Sys && s.sys.id != ANDROID_ID && st.folder(s.id) == null -> "${glyph(st, 'a').first} : choisir l'émulateur puis le dossier des jeux ${s.short}"
                        st.scanning[s.id] == true -> "Recherche des jeux…"
                        s is Shelf.Folder -> "Dossier vide. Maintenez l'icône : « Ajouter des jeux ou des applis »."
                        else -> "Aucun jeu ici."
                    },
                    color = Mute, fontSize = 15.sp,
                )
            }
            val rowH = 62.dp * lk.k
            val selH = 112.dp * lk.k
            val from = (cur - 2).coerceAtLeast(0)
            val to = (cur + 6).coerceAtMost(games.lastIndex)
            for (i in from..to) key(s.id, games[i].key) {
                val g = games[i]
                val rel = i - cur
                val on = rel == 0
                val y = when { rel < 0 -> -rowH * (-rel) - 30.dp; on -> 0.dp; else -> selH + rowH * (rel - 1) }
                val ay by animateDpAsState(y, ease(), label = "y")
                val al by animateFloatAsState(if (rel < 0) 0f else if (on) 1f else .6f, ease(), label = "al")
                val cw by animateDpAsState((if (on) 74.dp else 44.dp) * lk.k, ease(), label = "w")
                Row(
                    Modifier.offset(y = ay).alpha(al).combinedClickable(onClick = { st.touch(i) }, onLongClick = { st.longTouch(i) }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(cw)) {
                        Cover(st, g, Modifier.fillMaxWidth(), selected = on && !movingGames)
                        if (on && movingGames) Box(Modifier.fillMaxWidth().aspectRatio(st.coverRatio(g)).border(3.dp, Color.White, coverShapeOf(st, g.sys)))
                    }
                    Spacer(Modifier.width(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (on) GameTitle(st, g, 19, 54.dp)
                        else Text(
                            g.title, color = if (Theme.punk) Color.White else Fg, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = if (Theme.punk) Modifier.slab(false, i).padding(horizontal = 14.dp, vertical = 5.dp) else Modifier,
                        )
                        if (st.isFav(g.key)) Text("  ★", color = if (Theme.light) Ink else lk.accent, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

// ---------- Émulateurs : jeux d'une console ou d'un dossier ----------
@Composable
private fun AddSlot(st: LauncherState, sys: GameSystem?) {
    Box(Modifier.fillMaxWidth().aspectRatio(st.coverRatio(null, sys)).inked(coverShapeOf(st, sys), 2.2.dp, 3.dp).clip(coverShapeOf(st, sys)).background(paper(0x18)), contentAlignment = Alignment.Center) { PlusTile("Ajouter") }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GamesScreen(st: LauncherState) {
    val lk = LocalLook.current
    val s = st.open ?: return
    val games = st.gamesOf(s)
    val slots = st.gameSlots(s)
    val sel = st.game.coerceIn(0, (slots - 1).coerceAtLeast(0))
    val solo = st.secondDisplay != null && st.screen2 == "details"
    val mv = st.moving?.kind == "games"
    val pad = if (st.portrait) 12.dp else 32.dp
    fun plusAt(i: Int) = i == games.size
    fun keyOf(i: Int): Any = if (plusAt(i)) "+" else games[i].key
    val shelfSys = (s as? Shelf.Sys)?.sys
    Column(Modifier.fillMaxSize().padding(horizontal = pad)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!Theme.punk) { Box(Modifier.size(12.dp).background(Color(s.color), CircleShape)); Spacer(Modifier.width(12.dp)) }
            if (Theme.punk) CutTitle(s.name, 21, Color(s.color), Modifier.padding(top = 5.dp)) else Text(s.name, color = Fg, fontWeight = FontWeight.Bold, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(12.dp))
        if (games.isEmpty()) {
            Text(
                when {
                    s is Shelf.Sys && st.scanning[s.id] == true -> "Recherche des jeux en cours…"
                    s is Shelf.Sys && s.sys.id == ANDROID_ID -> "Aucun jeu Android détecté. Touchez + pour choisir les applis à ranger ici."
                    s is Shelf.Sys -> "Aucun jeu trouvé dans ce dossier" + (if (s.sys.extensions.isEmpty()) "." else " (fichiers ${s.sys.extensions.joinToString(", ")}).") + " Touchez + pour chercher à nouveau ou changer de dossier."
                    else -> "Rien ici pour l'instant."
                },
                color = Mute, fontSize = 15.sp, modifier = Modifier.padding(bottom = 10.dp),
            )
            if (slots == 0) return
        }
        val plusLabel = when {
            s is Shelf.Folder -> "Ajouter des jeux ou des applis"
            s is Shelf.Sys && s.sys.id == ANDROID_ID -> "Ajouter des jeux Android"
            else -> "Chercher de nouveaux jeux"
        }
        when (st.gamesLayout) {
            "grid" -> {
                val grid = rememberLazyGridState()
                LaunchedEffect(sel) { grid.ensureVisible(sel) }
                Box(Modifier.fillMaxSize().swipeTo(st, mv, 90.dp, 110.dp, invert = false)) {
                    LazyVerticalGrid(
                        GridCells.Fixed(st.cols(6)), state = grid, userScrollEnabled = !mv,
                        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(bottom = 16.dp, top = 4.dp),
                    ) {
                        items(slots, key = ::keyOf) { i ->
                            val on = i == sel
                            Column(Modifier.combinedClickable(onClick = { st.touch(i) }, onLongClick = { st.longTouch(i) }), horizontalAlignment = Alignment.CenterHorizontally) {
                                if (plusAt(i)) AddSlot(st, shelfSys) else Cover(st, games[i], Modifier.fillMaxWidth(), live = on && !mv)
                                Text(
                                    if (plusAt(i)) "" else games[i].title, color = if (on) Fg else Mute, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                        }
                    }
                    val sg = games.getOrNull(sel)
                    GridFrame(grid, sel, coverShapeOf(st, sg?.sys ?: shelfSys), frameColor(st, lk, mv), frameFill(st, lk, mv)) { c ->
                        Rect(c.left, c.top, c.right, c.top + c.width / st.coverRatio(sg, sg?.sys ?: shelfSys))
                    }
                }
            }
            "carousel" -> BoxWithConstraints(Modifier.fillMaxSize().swipeTo(st, mv, 110.dp, 0.dp, invert = false)) {
                val coverW = min((maxWidth * (if (st.portrait) .55f else .24f) * lk.k).value, (maxHeight * .66f * st.coverRatio(null, shelfSys)).value).dp
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                    SnapRow(slots, sel, { st.game = it }, coverW, 26.dp, !mv, ::keyOf) { i, dist ->
                        Box(
                            Modifier.width(coverW).graphicsLayer { val d = dist(); val k = 1f - .18f * d; scaleX = k; scaleY = k; alpha = 1f - .5f * d }
                                .combinedClickable(onClick = { st.touch(i) }, onLongClick = { st.longTouch(i) }),
                        ) {
                            if (plusAt(i)) AddSlot(st, shelfSys) else Cover(st, games[i], Modifier.fillMaxWidth(), selected = i == sel && !mv)
                            if (i == sel && mv) games.getOrNull(i)?.let { g -> Box(Modifier.fillMaxWidth().aspectRatio(st.coverRatio(g)).border(3.dp, Color.White, coverShapeOf(st, g.sys))) }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                        if (plusAt(sel)) Text(plusLabel, color = Fg, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        else games.getOrNull(sel)?.let { GameTitle(st, it, 24, 70.dp, center = true) }
                    }
                }
            }
            else -> {
                val list = rememberLazyListState()
                LaunchedEffect(sel) { list.ensureVisible(sel) }
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Box(Modifier.weight(1f).fillMaxHeight().swipeTo(st, mv, 0.dp, 52.dp, invert = false)) {
                        ListFrame(list, sel, soft(12.dp, 1), frameColor(st, lk, mv), if (mv) frameFill(st, lk, true) else lk.row(0x22))
                        LazyColumn(state = list, userScrollEnabled = !mv, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(if (Theme.punk) 9.dp else 4.dp), contentPadding = PaddingValues(vertical = if (Theme.punk) 6.dp else 0.dp, horizontal = if (Theme.punk) 6.dp else 0.dp)) {
                            items(slots, key = ::keyOf) { i ->
                                val on = i == sel
                                Row(
                                    Modifier.fillMaxWidth().padding(end = if (Theme.punk) 8.dp else 0.dp).slab(on, i).clip(soft(12.dp))
                                        .combinedClickable(onClick = { st.touch(i) }, onLongClick = { st.longTouch(i) }).padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (plusAt(i)) {
                                        KIcon("plus", if (Theme.punk) (if (on) lk.onRow else Color.White) else Mute, 28.dp)
                                        Spacer(Modifier.width(12.dp))
                                        Text(plusLabel, color = if (Theme.punk) (if (on) lk.onRow else Color.White) else Mute, fontSize = 17.sp * lk.k, fontWeight = FontWeight.SemiBold)
                                    } else {
                                        val g = games[i]
                                        Cover(st, g, Modifier.width(30.dp))
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            g.title, color = if (on) lk.onRow else if (Theme.punk) Color.White else Fg.copy(alpha = .8f), fontSize = 17.sp * lk.k, fontWeight = FontWeight.SemiBold,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                                        )
                                        if (st.isFav(g.key)) Text("★", color = if (Theme.light && on) lk.onRow else if (Theme.light && !Theme.punk) Ink else lk.accent, fontSize = 14.sp, modifier = Modifier.padding(start = 8.dp))
                                    }
                                }
                            }
                        }
                    }
                    val g = games.getOrNull(sel)
                    if (!solo && st.gameSheet && !st.portrait && g != null) Box(Modifier.weight(1f)) { GameSheet(st, g, compact = true) }
                }
            }
        }
    }
}

/** Fiche d'un jeu (à côté de la liste, ou en grand sur l'écran 2). */
@Composable
internal fun GameSheet(st: LauncherState, g: Game, compact: Boolean) {
    val lk = LocalLook.current
    val inFolders = st.folders.filter { g.key in it.keys }.map { it.name }
    val emu = if (g.app != null) "Jeu Android" else st.emuLabels[g.sys.id] ?: "à choisir (maintenir sur la plateforme)"
    val info: @Composable () -> Unit = {
        Column {
            GameTitle(st, g, if (compact) 22 else 30, if (compact) 70.dp else 100.dp)
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOfNotNull(g.sys.short, if (st.isFav(g.key)) "★ Favori" else null).forEach {
                    Text(it, color = Fg.copy(alpha = .85f), fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.inked(pill(4), 1.8.dp, if (Theme.punk) 2.dp else 0.dp).background(paper(0x1F), pill(4)).padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
            if (!compact) {
                Text("Émulateur : $emu", color = Fg.copy(alpha = .8f), fontSize = 14.sp, modifier = Modifier.padding(top = 14.dp))
                Text(g.fileName, color = Mute, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (inFolders.isNotEmpty()) Text("Dans : " + inFolders.joinToString(", "), color = Mute, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                Row(Modifier.padding(top = 22.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SmallButton("Jouer", lk.accent, if (Theme.light) textOn(lk.accent) else OnAccent) { st.launch(g) }
                    SmallButton(if (st.isFav(g.key)) "Retirer des favoris" else "Favori", paper(0x22), Fg) { st.toggleIn(FAV_ID, g.key) }
                }
            }
        }
    }
    if (compact) {
        Column {
            Cover(st, g, Modifier.width(170.dp * lk.k), live = true)
            Spacer(Modifier.height(16.dp))
            info()
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Cover(st, g, Modifier.fillMaxHeight().widthIn(max = 260.dp), live = true)
            info()
        }
    }
}

@Composable
internal fun SmallButton(label: String, bg: Color, fg: Color, onClick: () -> Unit) = Text(
    label, color = fg, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
    modifier = Modifier.inked(pill(label.length), if (Theme.punk) 2.5.dp else 2.dp, 3.dp, 2.dp).clip(pill(label.length)).background(bg).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp),
)

// ---------- Applis ----------
@Composable
private fun AppsScreen(st: LauncherState) {
    val lk = LocalLook.current
    val list = st.filteredApps()
    val grid = rememberLazyGridState()
    LaunchedEffect(st.appSel) { if (list.isNotEmpty()) grid.ensureVisible(st.appSel.coerceAtMost(list.lastIndex)) }
    Column(Modifier.fillMaxSize().padding(horizontal = if (st.portrait) 12.dp else 40.dp)) {
        SearchField(st, st.query, { st.query = it; st.appSel = 0 }, "Rechercher une appli", st.searchRequest)
        Spacer(Modifier.height(10.dp))
        if (list.isEmpty()) {
            Text(if (st.apps.isEmpty()) "Chargement des applis…" else "Aucune appli ne correspond à « ${st.query} ».", color = Mute, fontSize = 15.sp)
            return
        }
        Box(Modifier.fillMaxSize().clipToBounds()) {
            val px = with(LocalDensity.current) { tilePad.toPx() }
            LazyVerticalGrid(GridCells.Fixed(st.cols(APP_COLS)), state = grid, contentPadding = PaddingValues(bottom = 16.dp)) {
                itemsIndexed(list, key = { _, a -> a.pkg + "/" + a.activity }) { i, a ->
                    Tile(a.label, i == st.appSel, onClick = { st.touch(i) }, onLong = { st.longTouch(i) }) {
                        AppIcon(a)
                        if (st.isAndroidGame(a)) Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) { KIcon("pad", Fg.copy(alpha = .7f), 16.dp) }
                    }
                }
            }
            if (!st.searchFocused) GridFrame(grid, st.appSel, lk.shape, lk.accent, inner = tileArea(px))
        }
    }
}

/** Zone de la barre de recherche affichée (pour fermer le clavier quand on touche ailleurs). */
internal var searchBounds: Rect? = null

/** Champ de recherche (applis, sélecteur) ; Y ou un toucher le sélectionne, la flèche du bas en sort. */
@Composable
internal fun SearchField(st: LauncherState, value: String, onChange: (String) -> Unit, hint: String, request: Int) {
    val lk = LocalLook.current
    val fr = remember { FocusRequester() }
    val fm = LocalFocusManager.current
    LaunchedEffect(request) { if (request > 0) try { fr.requestFocus() } catch (_: Exception) {} }
    LaunchedEffect(st.blurRequest) { fm.clearFocus() }
    DisposableEffect(Unit) { onDispose { st.searchFocused = false; searchBounds = null } }
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = value, onValueChange = onChange, singleLine = true,
        textStyle = LocalTextStyle.current.copy(color = Fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
        cursorBrush = SolidColor(lk.accent),
        modifier = Modifier.fillMaxWidth().onGloballyPositioned { searchBounds = it.boundsInRoot() }.focusRequester(fr).onFocusChanged { focused = it.isFocused; st.searchFocused = it.isFocused }
            .padding(if (Theme.punk) 4.dp else 0.dp).inked(pill(12), if (Theme.punk) 2.5.dp else 2.dp, 3.dp, 0.dp).background(paper(0x14), pill(12)).ring(focused, lk.accent, pill(12), 2.dp)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        decorationBox = { inner ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                KIcon("search", Mute, 20.dp)
                Spacer(Modifier.width(10.dp))
                Box {
                    if (value.isEmpty()) Text(hint, color = Mute, fontSize = 16.sp)
                    inner()
                }
            }
        },
    )
}

// ===================================================================================
// Second écran
// ===================================================================================
@Composable
fun SecondScreenUi(st: LauncherState) {
    val type = if (Theme.light) LocalTextStyle.current.copy(fontFamily = HandFont) else LocalTextStyle.current
    CompositionLocalProvider(LocalLook provides look(st), LocalTextStyle provides type) {
        val accent2 = LocalLook.current.accent
        val tint by animateColorAsState(Color(st.tint()), tween(500), label = "t2")
        Box(
            Modifier.fillMaxSize().background(Bg).drawBehind {
                if (Theme.punk) comic(tint, accent2) else if (Theme.aero) sky(tint) else if (Theme.ink) calm(tint, fold = false)
                else drawRect(Brush.radialGradient(listOf(tint.copy(alpha = .25f), Color.Transparent), center = Offset(size.width * .85f, 0f), radius = size.width * .8f))
            }.safeDrawingPadding().padding(24.dp),
        ) {
            if (st.screen2 == "nav") NavPanel(st) else DetailsPanel(st)
        }
    }
}

@Composable
private fun Label2(t: String) = Text(t.uppercase(), color = Mute, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)

@Composable
private fun DetailsPanel(st: LauncherState) {
    val lk2 = LocalLook.current
    val g = st.selectedGame()
    Column(Modifier.fillMaxSize()) {
        when {
            st.settingsOpen -> {
                val cat = st.settingsCats[st.setCat]
                Label2("Paramètres")
                Spacer(Modifier.height(12.dp))
                Text(cat.name, color = Fg, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                if (st.setInRows) Text(st.settingsRows.getOrNull(st.setSel)?.label ?: "", color = Mute, fontSize = 18.sp, modifier = Modifier.padding(top = 8.dp))
            }
            g != null -> {
                Label2(if (st.section == Section.HOME) "Raccourci · jeu" else "Fiche du jeu")
                Spacer(Modifier.height(14.dp))
                GameSheet(st, g, compact = false)
            }
            st.section == Section.EMU -> {
                val s = st.open ?: st.currentShelf()
                val games = st.gamesOf(s)
                Label2(if (s is Shelf.Sys) "Plateforme" else "Dossier")
                Spacer(Modifier.height(10.dp))
                if (Theme.punk) CutTitle(s.name, 36, lk2.accent) else Text(s.name, color = Fg, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                Text(shelfSubtitle(st, s), color = Mute, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                Text(countLabel(st, s) ?: "", color = Fg.copy(alpha = .8f), fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
                Spacer(Modifier.height(18.dp))
                val recentHere = st.recent.mapNotNull { k -> games.firstOrNull { it.key == k } }.take(6).ifEmpty { games.take(6) }
                if (recentHere.isNotEmpty()) {
                    Label2(if (st.recent.any { k -> games.any { it.key == k } }) "Joués récemment" else "Jeux")
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { recentHere.forEach { Cover(st, it, Modifier.width(92.dp).clickable { st.launch(it) }) } }
                }
            }
            st.section == Section.APPS -> {
                val a = st.filteredApps().getOrNull(st.appSel)
                Label2("Application")
                if (a != null) {
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(96.dp).inked(LocalLook.current.shape, shadow = 3.dp).clip(LocalLook.current.shape).background(Panel), contentAlignment = Alignment.Center) { AppIcon(a) }
                        Spacer(Modifier.width(20.dp))
                        Column {
                            Text(a.label, color = Fg, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                            Text(a.pkg, color = Mute, fontSize = 13.sp)
                            if (a.pkg + "/" + a.activity in st.home) Text("Épinglée à l'accueil", color = Fg.copy(alpha = .8f), fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                            if (st.isAndroidGame(a)) Text("Dans les jeux Android", color = Fg.copy(alpha = .8f), fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
            else -> {
                val item = st.homeItems().getOrNull(st.homeSel)
                Label2("Accueil")
                Spacer(Modifier.height(12.dp))
                Text(item?.label ?: "", color = Fg, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Écran 2 en mode tactile : la liste affichée en haut, en gros boutons, et les touches principales. */
@Composable
private fun NavPanel(st: LauncherState) {
    val lk = LocalLook.current
    val (title, items, sel) = navModel(st)
    val grid = rememberLazyGridState()
    LaunchedEffect(sel) { if (items.isNotEmpty()) grid.ensureVisible(sel.coerceIn(0, items.lastIndex)) }
    Column(Modifier.fillMaxSize()) {
        Label2(title)
        Spacer(Modifier.height(10.dp))
        Box(Modifier.weight(1f)) {
            LazyVerticalGrid(GridCells.Fixed(3), state = grid, modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(items) { i, (label, color) ->
                    Row(
                        Modifier.fillMaxWidth().height(58.dp).inked(soft(14.dp), 2.dp, 3.dp).clip(soft(14.dp)).background(paper(0x10))
                            .clickable { st.touch(i) }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (color != null) { Box(Modifier.size(12.dp).background(Color(color), CircleShape)); Spacer(Modifier.width(10.dp)) }
                        Text(label, color = Fg, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            GridFrame(grid, sel, soft(14.dp), lk.accent, tone(if (Theme.light) 0 else 0x1A))
        }
        Spacer(Modifier.height(12.dp))
        val (l, r) = shoulders(st)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("‹ $l" to Act.L, "Retour" to Act.B, "Options" to Act.LONG, "Paramètres" to Act.START, "$r ›" to Act.R).forEach { (label, act) ->
                Text(
                    label, color = Fg, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).inked(soft(14.dp), 2.dp, 3.dp).clip(soft(14.dp)).background(paper(0x1A)).clickable { st.input(act) }.padding(vertical = 14.dp),
                )
            }
        }
    }
}

/** Titre, éléments (libellé, couleur) et sélection de ce qui est affiché sur l'écran 1. */
private fun navModel(st: LauncherState): Triple<String, List<Pair<String, Long?>>, Int> = when {
    st.menu != null -> Triple(st.menu!!.title, st.menu!!.items.map { it.label to null }, st.menuSel)
    st.picker != null -> Triple(st.picker!!.title, st.pickItems().map { (if (it.checked()) "✓ " else "") + it.label to it.color }, st.pickSel)
    st.settingsOpen && !st.setInRows -> Triple("Paramètres", st.settingsCats.map { it.name to null }, st.setCat)
    st.settingsOpen -> Triple(st.settingsCats[st.setCat].name, st.settingsRows.map { it.label to null }, st.setSel)
    st.section == Section.HOME -> Triple("Accueil", st.homeItems().map { it.label.ifEmpty { "Image" } to (it as? HomeItem.GameItem)?.game?.sys?.color }, st.homeSel)
    st.section == Section.APPS -> Triple("Applis", st.filteredApps().map { it.label to null }, st.appSel)
    st.open != null -> Triple(st.open!!.name, st.gamesOf(st.open!!).map { it.title to it.sys.color } + (if (st.hasPlus(st.open!!)) listOf("+ Ajouter" to null) else emptyList()), st.game)
    st.menuMode == "xmb" -> st.currentShelf().let { s -> Triple(s.name, st.gamesOf(s).map { it.title to it.sys.color }, st.xmbSel[s.id] ?: 0) }
    else -> Triple(if (st.tab == "consoles") "Plateformes" else "Dossiers", st.shelves().map { it.name to it.color }, st.shelfSel)
}
