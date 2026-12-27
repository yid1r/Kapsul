package com.kapsul.launcher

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
import androidx.compose.animation.core.snap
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val Bg = Color(0xFF0B0E12)
private val Panel = Color(0xFF131922)
private val Fg = Color(0xFFE8EDF3)
private val Mute = Color(0xFF8A97A8)

/** « Va vite et finit lentement ». */
private val EaseOut = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

/** Réglages visuels courants : couleur de sélection, forme des icônes, échelle, animations. */
class Look(val accent: Color, val shape: Shape, val k: Float, val smooth: Boolean)

private val LocalLook = staticCompositionLocalOf { Look(Color(0xFFFFC94A), RoundedCornerShape(22), 1f, true) }

private fun look(st: LauncherState) = Look(
    accent = Color(st.accentColor()),
    shape = when (st.shape) { "square" -> RoundedCornerShape(8); "round" -> CircleShape; else -> RoundedCornerShape(22) },
    k = when (st.size) { "s" -> .82f; "l" -> 1.2f; else -> 1f },
    smooth = st.smooth,
)

/** Mouvement des sélections : un ressort sans rebond, rapide au départ et qui ralentit à l'arrivée. */
private fun <T> motion(smooth: Boolean): AnimationSpec<T> = if (smooth) spring(dampingRatio = .92f, stiffness = 420f) else snap()

private fun <T> ease(smooth: Boolean, ms: Int = 420): AnimationSpec<T> = if (smooth) tween(ms, easing = EaseOut) else snap()

private fun Modifier.ring(on: Boolean, color: Color, shape: Shape, w: Dp = 3.dp) = if (on) border(w, color, shape) else this

private fun cardRatio(st: LauncherState) = when (st.cardShape) { "square" -> 1f; "tall" -> .75f; else -> 1.6f }

// ===================================================================================
// Cadre de sélection qui glisse d'un élément à l'autre
// ===================================================================================
@Composable
private fun SlideFrame(target: Rect?, shape: Shape, color: Color, fill: Color = Color.Transparent, width: Dp = 3.dp) {
    val smooth = LocalLook.current.smooth
    val x = remember { Animatable(0f) }
    val y = remember { Animatable(0f) }
    val w = remember { Animatable(0f) }
    val h = remember { Animatable(0f) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(target) {
        val t = target ?: return@LaunchedEffect
        if (!shown || !smooth) {
            x.snapTo(t.left); y.snapTo(t.top); w.snapTo(t.width); h.snapTo(t.height); shown = true
            return@LaunchedEffect
        }
        val spec = motion<Float>(true)
        launch { x.animateTo(t.left, spec) }
        launch { y.animateTo(t.top, spec) }
        launch { w.animateTo(t.width, spec) }
        launch { h.animateTo(t.height, spec) }
    }
    if (!shown || target == null) return
    val d = LocalDensity.current
    Box(
        Modifier.offset { IntOffset(x.value.roundToInt(), y.value.roundToInt()) }
            .size(with(d) { w.value.toDp() }, with(d) { h.value.toDp() })
            .background(fill, shape).border(width, color, shape),
    )
}

/** Cadre posé sur l'élément [index] d'une grille ; [inner] calcule la zone à entourer dans la case. */
@Composable
private fun GridFrame(state: LazyGridState, index: Int, shape: Shape, color: Color, fill: Color = Color.Transparent, inner: (Rect) -> Rect = { it }) {
    val info = state.layoutInfo
    val it = info.visibleItemsInfo.firstOrNull { it.index == index }
    val r = it?.let {
        val top = (it.offset.y - info.viewportStartOffset).toFloat()
        inner(Rect(it.offset.x.toFloat(), top, (it.offset.x + it.size.width).toFloat(), top + it.size.height))
    }
    SlideFrame(r, shape, color, fill)
}

@Composable
private fun ListFrame(state: LazyListState, index: Int, shape: Shape, color: Color, fill: Color = Color.Transparent, width: Dp = 2.dp) {
    val info = state.layoutInfo
    val it = info.visibleItemsInfo.firstOrNull { it.index == index }
    val r = it?.let {
        val top = (it.offset - info.viewportStartOffset).toFloat()
        Rect(0f, top, info.viewportSize.width.toFloat(), top + it.size)
    }
    SlideFrame(r, shape, color, fill, width)
}

/** Zone carrée d'une tuile (case avec 6 dp de marge et le libellé dessous), agrandie comme la tuile sélectionnée. */
private fun tileSquare(px: Float, scale: Float = 1.05f): (Rect) -> Rect = { c ->
    val side = c.width - 2 * px
    val grow = side * (scale - 1f) / 2
    Rect(c.left + px - grow, c.top + px - grow, c.left + px + side + grow, c.top + px + side + grow)
}

// ===================================================================================
// Glisser au doigt
// ===================================================================================
/**
 * Transforme un glissé du doigt en pas de navigation. [invert] : le contenu suit le doigt
 * (glisser vers la gauche montre l'élément suivant) ; sinon l'élément suit le doigt (déplacement).
 */
private fun Modifier.swipe(enabled: Boolean, stepX: Dp, stepY: Dp, invert: Boolean, onStep: (Act) -> Unit): Modifier =
    if (!enabled) this else this.pointerInput(stepX, stepY, invert) {
        val sx = stepX.toPx(); val sy = stepY.toPx()
        var ax = 0f; var ay = 0f; var axis = 0
        detectDragGestures(onDragStart = { ax = 0f; ay = 0f; axis = 0 }) { change, d ->
            change.consume()
            ax += d.x; ay += d.y
            if (axis == 0 && abs(ax) + abs(ay) > 18f) axis = if (abs(ax) >= abs(ay) || sy <= 0f) 1 else 2
            if (axis == 1 && sx > 0f) while (abs(ax) >= sx) {
                onStep(if ((ax > 0) != invert) Act.RIGHT else Act.LEFT); ax -= if (ax > 0) sx else -sx
            }
            if (axis == 2 && sy > 0f) while (abs(ay) >= sy) {
                onStep(if ((ay > 0) != invert) Act.DOWN else Act.UP); ay -= if (ay > 0) sy else -sy
            }
        }
    }

@Composable
private fun Modifier.swipeTo(st: LauncherState, enabled: Boolean, stepX: Dp, stepY: Dp, invert: Boolean): Modifier {
    val s by rememberUpdatedState(st)
    return swipe(enabled, stepX, stepY, invert) { s.input(it) }
}

// ===================================================================================
// Écran principal
// ===================================================================================
@Composable
fun KapsulApp(st: LauncherState) {
    CompositionLocalProvider(LocalLook provides look(st)) {
        val tint by animateColorAsState(Color(st.tint()), tween(500), label = "tint")
        Box(Modifier.fillMaxSize().background(Bg)) {
            Backdrop(st, tint)
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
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
            st.menu?.let { MenuOverlay(st, it) }
            st.colorPick?.let { ColorPicker(st, it) }
            st.text?.let { TextOverlay(st, it) }
            ToastView(st, Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun ToastView(st: LauncherState, modifier: Modifier) {
    val msg = st.toast ?: return
    LaunchedEffect(msg) { delay(2600); st.toast = null }
    Text(
        msg, color = Fg, fontSize = 15.sp,
        modifier = modifier
            .padding(bottom = 72.dp)
            .background(Color(0xEE0D1117), RoundedCornerShape(14.dp))
            .border(1.dp, Color(0xFF233041), RoundedCornerShape(14.dp))
            .padding(horizontal = 18.dp, vertical = 10.dp),
    )
}

// ---------- Fonds ----------
@Composable
private fun Backdrop(st: LauncherState, tint: Color) {
    if (st.bg == "image" && st.background != null) {
        Image(st.background!!, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x88000000), Color(0xCC000000)))))
        return
    }
    val pattern = st.bg == "squares" || st.bg == "dots"
    val phase = if (pattern && st.bgAnim) {
        rememberInfiniteTransition(label = "bg").animateFloat(0f, 1f, infiniteRepeatable(tween(14_000, easing = LinearEasing)), label = "p")
    } else null
    Canvas(Modifier.fillMaxSize()) {
        if (st.bg == "night") {
            drawRect(Brush.radialGradient(listOf(Color(0xFF1A2433), Color(0xFF0A0E14), Color(0xFF06080B)), center = Offset(size.width * .8f, 0f), radius = size.width))
        }
        if (pattern) {
            val step = 48.dp.toPx()
            val shift = (phase?.value ?: 0f) * step
            if (st.bg == "squares") {
                var x = -shift
                while (x < size.width) { drawLine(Color(0x14FFFFFF), Offset(x, 0f), Offset(x, size.height), 1.5f); x += step }
                var y = 0f
                while (y < size.height) { drawLine(Color(0x14FFFFFF), Offset(0f, y), Offset(size.width, y), 1.5f); y += step }
            } else {
                var y = step / 2
                while (y < size.height) {
                    var x = step / 2 - shift
                    while (x < size.width + step) { drawCircle(Color(0x26FFFFFF), 3.dp.toPx(), Offset(x, y)); x += step }
                    y += step
                }
            }
        }
        if (st.bg != "night") {
            drawRect(Brush.radialGradient(listOf(tint.copy(alpha = if (pattern) .22f else .32f), Color.Transparent), center = Offset(size.width / 2, -size.height * .15f), radius = size.width * .65f))
        }
    }
}

// ---------- Barre du haut et indications ----------
@Composable
private fun TopBar(st: LauncherState) {
    val lk = LocalLook.current
    val clock by produceState("") {
        val f = SimpleDateFormat("HH:mm", Locale.FRANCE)
        while (true) { value = f.format(Date()); delay(15_000) }
    }
    val (l, r) = shoulders(st)
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("KAPSUL", color = Fg, fontWeight = FontWeight.Black, fontSize = 16.sp, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
        Tabs(st, l, r)
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            if (st.secondDisplay != null && st.screen2 != "off") {
                Text("2 écrans", color = Mute, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(12.dp))
            }
            Text(clock, color = Fg, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(Modifier.width(14.dp))
            Text(
                "Paramètres", color = if (st.settingsOpen) Bg else Fg, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                modifier = Modifier.clip(CircleShape).background(if (st.settingsOpen) lk.accent else Color(0x22FFFFFF))
                    .clickable { st.settingsOpen = !st.settingsOpen; st.setInRows = false }.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

/** Onglets des sections, avec une pastille qui glisse et prend la largeur de l'onglet choisi. */
@Composable
private fun Tabs(st: LauncherState, l: String, r: String) {
    val lk = LocalLook.current
    val bounds = remember { mutableStateMapOf<Section, Rect>() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.background(Color(0x40000000), CircleShape).onGloballyPositioned { origin = it.positionInRoot() }) {
        bounds[st.section]?.let { b -> SlideFrame(b.translate(-origin.x, -origin.y), CircleShape, Color.Transparent, Fg, 0.dp) }
        Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (st.hints) Chip(l)
            Section.entries.forEach { s ->
                val on = s == st.section
                val c by animateColorAsState(if (on) Bg else Mute, ease(lk.smooth, 300), label = "tab")
                Text(
                    s.label, color = c, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp,
                    modifier = Modifier.clip(CircleShape)
                        .onGloballyPositioned { p -> val o = p.positionInRoot(); bounds[s] = Rect(o.x, o.y, o.x + p.size.width, o.y + p.size.height) }
                        .clickable { st.section = s; st.settingsOpen = false; st.moving = null }.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
            if (st.hints) Chip(r)
        }
    }
}

private fun shoulders(st: LauncherState) = when (st.buttons) { "ps" -> "L1" to "R1"; "nintendo" -> "L" to "R"; else -> "LB" to "RB" }

@Composable
private fun Chip(t: String) = Text(
    t, color = Color(0xFFCFD7E1), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
    modifier = Modifier.background(Color(0x22FFFFFF), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
)

/** Lettre et couleur d'un bouton selon la disposition et le style d'icônes. role : a, b, x, y. */
private fun glyph(st: LauncherState, role: Char): Pair<String, Color> {
    val pos = if (st.nintendoLayout) when (role) { 'a' -> "right"; 'b' -> "bottom"; 'x' -> "top"; else -> "left" }
    else when (role) { 'a' -> "bottom"; 'b' -> "right"; 'x' -> "left"; else -> "top" }
    return when (st.buttons) {
        "nintendo" -> (mapOf("bottom" to "B", "right" to "A", "left" to "Y", "top" to "X")[pos]!!) to Fg
        "ps" -> mapOf("bottom" to ("✕" to Color(0xFF8FB4FF)), "right" to ("○" to Color(0xFFFF7A7A)), "left" to ("□" to Color(0xFFFF9CE0)), "top" to ("△" to Color(0xFF4FDCAE)))[pos]!!
        else -> mapOf("bottom" to ("A" to Color(0xFF5DC04A)), "right" to ("B" to Color(0xFFE2453C)), "left" to ("X" to Color(0xFF3B82E0)), "top" to ("Y" to Color(0xFFF0B91E)))[pos]!!
    }
}

@Composable
private fun Glyph(st: LauncherState, role: Char) {
    val (ch, col) = glyph(st, role)
    Box(Modifier.size(24.dp).background(if (st.buttons == "ps") Color(0xFF1D2430) else col, CircleShape), contentAlignment = Alignment.Center) {
        Text(ch, color = if (st.buttons == "ps") col else Bg, fontWeight = FontWeight.Black, fontSize = 12.sp)
    }
}

@Composable
private fun Hints(st: LauncherState) {
    val list = when {
        st.text != null -> listOf('a' to "Valider", 'b' to "Annuler")
        st.colorPick != null -> listOf(' ' to "Croix : teinte et intensité", ' ' to "L / R : luminosité", 'a' to "Valider", 'b' to "Annuler")
        st.menu != null -> listOf('a' to "Choisir", 'b' to "Fermer")
        st.moving != null -> listOf(' ' to "Croix ou doigt : déplacer", 'a' to "Terminer")
        st.settingsOpen -> if (st.setInRows) listOf('a' to "Modifier", 'b' to "Retour") else listOf('a' to "Ouvrir", 'b' to "Fermer")
        st.section == Section.HOME -> listOf('a' to "Ouvrir", 'x' to "Retirer", 'a' to "maintenu : options")
        st.section == Section.APPS -> listOf('y' to "Rechercher", 'a' to "Ouvrir", 'x' to "Épingler", 'a' to "maintenu : options")
        st.open != null -> listOf('y' to if (st.gamesLayout == "list") "Jaquettes" else "Liste", 'x' to "Favori", 'a' to "Jouer", 'a' to "maintenu : options", 'b' to "Retour")
        st.menuMode == "xmb" -> listOf('y' to if (st.tab == "consoles") "Dossiers" else "Consoles", 'x' to "Favori", 'a' to "Jouer", 'a' to "maintenu : options")
        else -> listOf('y' to if (st.tab == "consoles") "Dossiers" else "Consoles", 'a' to "Ouvrir", 'a' to "maintenu : options")
    }
    Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
        list.forEach { (role, label) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (role != ' ') { Glyph(st, role); Spacer(Modifier.width(8.dp)) }
                Text(label, color = Color(0xFFCFD7E1), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ---------- Jaquettes ----------
private fun hue(s: String) = (abs(s.hashCode()) % 360).toFloat()

/** Jaquette d'un jeu : image trouvée ou téléchargée, icône pour un jeu Android, sinon boîte générée. */
@Composable
fun Cover(st: LauncherState, g: Game, modifier: Modifier = Modifier, selected: Boolean = false) {
    val lk = LocalLook.current
    val img = st.covers.images[g.key]
    LaunchedEffect(g.key, st.covers.version) { st.covers.request(g) }
    val shape = RoundedCornerShape(8.dp)
    Box(modifier.aspectRatio(3f / 4f).clip(shape).background(Color(0xFF151A22)).ring(selected, lk.accent, shape), contentAlignment = Alignment.Center) {
        when {
            img != null -> Image(img, g.title, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            g.app?.icon != null -> Image(g.app.icon!!, g.title, Modifier.fillMaxSize(.62f))
            else -> {
                val h = hue(g.title)
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color.hsv(h, .55f, .42f), Color.hsv((h + 50) % 360, .6f, .14f)))))
                Text(
                    g.sys.short.uppercase(), color = Color.White, fontSize = 9.sp, overflow = TextOverflow.Clip, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                    modifier = Modifier.align(Alignment.TopStart).fillMaxWidth().background(Color(g.sys.color)).padding(horizontal = 6.dp, vertical = 2.dp),
                )
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    if (maxWidth >= 64.dp) Text(
                        g.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black, lineHeight = 15.sp, maxLines = 4, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                    )
                }
            }
        }
    }
}

/** Image personnelle d'une console ou d'un dossier, si l'utilisateur en a choisi une. */
@Composable
private fun shelfImage(st: LauncherState, s: Shelf) = st.covers.images["shelf:${s.id}"].also {
    LaunchedEffect(s.id, st.covers.version) { st.covers.requestCustom("shelf:${s.id}") }
}

// ---------- Tuiles ----------
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Tile(label: String, selected: Boolean, onClick: () -> Unit, onLong: () -> Unit, content: @Composable () -> Unit) {
    val lk = LocalLook.current
    val s by animateFloatAsState(if (selected) 1.05f else 1f, ease(lk.smooth, 300), label = "s")
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(6.dp)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).scale(s).clip(lk.shape).background(Panel)
                .combinedClickable(onClick = onClick, onLongClick = onLong),
            contentAlignment = Alignment.Center,
        ) { content() }
        Spacer(Modifier.height(6.dp))
        Text(label, color = if (selected) Fg else Mute, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

@Composable
private fun AppIcon(app: AppEntry) {
    val icon = app.icon
    if (icon != null) Image(icon, app.label, Modifier.fillMaxSize(.7f))
    else Text(app.label.take(2), color = Color.White, fontWeight = FontWeight.Black, fontSize = 22.sp)
}

private suspend fun LazyGridState.ensureVisible(i: Int) {
    val info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.index == i }
    if (item == null || item.offset.y < 0 || item.offset.y + item.size.height > info.viewportEndOffset) animateScrollToItem(i)
}

private suspend fun LazyListState.ensureVisible(i: Int) {
    val info = layoutInfo
    val full = info.visibleItemsInfo.filter { it.offset >= info.viewportStartOffset && it.offset + it.size <= info.viewportEndOffset }
    if (full.any { it.index == i }) return
    if (full.isEmpty() || i < full.first().index) animateScrollToItem(i) else animateScrollToItem((i - full.size + 1).coerceAtLeast(0))
}

private fun frameColor(st: LauncherState, lk: Look, moving: Boolean) = if (moving && st.moving != null) Color.White else lk.accent
private fun frameFill(st: LauncherState, lk: Look, moving: Boolean) = if (moving && st.moving != null) lk.accent.copy(alpha = .28f) else Color.Transparent

// ---------- Accueil ----------
@Composable
private fun HomeScreen(st: LauncherState) {
    val lk = LocalLook.current
    val items = st.homeItems()
    val grid = rememberLazyGridState()
    val mv = st.moving?.kind == "home"
    LaunchedEffect(st.homeSel) { grid.ensureVisible(st.homeSel) }
    if (items.isEmpty()) {
        Text(
            "L'accueil est vide. Maintenez ${glyph(st, 'a').first} (ou le doigt) sur un jeu ou une appli pour l'ajouter ici.",
            color = Mute, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 80.dp, vertical = 60.dp),
        )
        return
    }
    Box(Modifier.fillMaxSize().padding(horizontal = 40.dp).swipeTo(st, mv, 90.dp, 90.dp, invert = false)) {
        val px = with(LocalDensity.current) { 6.dp.toPx() }
        LazyVerticalGrid(GridCells.Fixed(st.cols(HOME_COLS)), state = grid, userScrollEnabled = !mv, contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp)) {
            itemsIndexed(items, key = { _, it -> it.key }) { i, it ->
                Tile(it.label, i == st.homeSel, onClick = { st.touch(i) }, onLong = { st.longTouch(i) }) {
                    when (it) {
                        is HomeItem.App -> AppIcon(it.app)
                        is HomeItem.GameItem -> Cover(st, it.game, Modifier.fillMaxHeight())
                        is HomeItem.Action -> Text(it.label, color = Color(0xFFCFD7E1), fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(8.dp))
                    }
                }
            }
        }
        GridFrame(grid, st.homeSel, lk.shape, frameColor(st, lk, mv), frameFill(st, lk, mv), tileSquare(px))
    }
}

// ---------- Émulateurs : étagères ----------
@Composable
private fun EmuHome(st: LauncherState) {
    val lk = LocalLook.current
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 40.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("consoles" to "Consoles", "dossiers" to "Dossiers").forEach { (id, label) ->
                val on = st.tab == id
                val bgc by animateColorAsState(if (on) Color(0x22FFFFFF) else Color.Transparent, ease(lk.smooth, 300), label = "t")
                Text(
                    label, color = if (on) Fg else Mute, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.clip(CircleShape).background(bgc)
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

private fun shelfSubtitle(st: LauncherState, s: Shelf): String = when (s) {
    is Shelf.Sys -> {
        val emu = if (s.sys.id == ANDROID_ID) "Applis natives" else st.emuLabels[s.sys.id] ?: "Émulateur à choisir"
        val folder = if (s.sys.id == ANDROID_ID) "" else st.folder(s.sys.id)?.let { " · " + Repo.folderLabel(it) } ?: " · aucun dossier"
        "${s.sys.maker} · $emu$folder"
    }
    is Shelf.Folder -> if (s.id == FAV_ID) "Vos jeux préférés, toutes consoles" else "Dossier personnel"
    Shelf.Recent -> "Les derniers jeux lancés"
    Shelf.NewFolder -> "Regroupez des jeux de plusieurs consoles"
}

private fun countLabel(st: LauncherState, s: Shelf): String? = when {
    s is Shelf.Sys && st.scanning[s.id] == true -> "Analyse…"
    s == Shelf.NewFolder -> null
    else -> st.count(s)?.let { "$it jeux" } ?: "À configurer"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShelfCard(st: LauncherState, s: Shelf, ring: Boolean, modifier: Modifier, onClick: () -> Unit, onLong: () -> Unit) {
    val lk = LocalLook.current
    val shape = RoundedCornerShape(26.dp * lk.k)
    val c = Color(s.color)
    val img = shelfImage(st, s)
    val bgMod = when (st.cardStyle) {
        "sober" -> Modifier.background(Color(0xFF121820))
        "outline" -> Modifier.background(Color(0x55000000)).border(3.dp, c.copy(alpha = .85f), shape)
        else -> Modifier.background(Brush.linearGradient(listOf(c, mix(c, Bg, .65f))))
    }
    Box(modifier.clip(shape).then(bgMod).ring(ring, frameColor(st, lk, true), shape, 4.dp).combinedClickable(onClick = onClick, onLongClick = onLong)) {
        if (img != null) {
            Image(img, s.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000)))))
        } else {
            val titleColor = if (st.cardStyle == "outline") mix(c, Color.White, .35f) else Color.White
            Text(
                if (s == Shelf.NewFolder) "+" else s.short, color = titleColor, fontWeight = FontWeight.Black, fontSize = 32.sp * lk.k, maxLines = 2,
                textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.Center).padding(horizontal = 16.dp),
            )
            if (st.cardStyle == "sober") Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp).width(70.dp).height(5.dp).background(c, CircleShape))
        }
        val tag = when (s) { is Shelf.Sys -> s.sys.maker.uppercase(); is Shelf.Folder -> "DOSSIER"; Shelf.Recent -> "HISTORIQUE"; Shelf.NewFolder -> "CRÉER" }
        Text(tag, color = Color(0xB0FFFFFF), fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 2.sp, modifier = Modifier.align(Alignment.BottomStart).padding(16.dp))
        countLabel(st, s)?.let {
            Text(it, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopEnd).padding(14.dp).background(Color(0x88000000), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp))
        }
        if (s !is Shelf.Sys && img == null) {
            val g = st.gamesOf(s).take(3)
            Row(Modifier.align(Alignment.BottomEnd).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                g.forEach { Cover(st, it, Modifier.width(38.dp * lk.k)) }
            }
        }
    }
}

private fun mix(a: Color, b: Color, t: Float) = Color(a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, 1f)

private fun movingShelves(st: LauncherState) = st.moving?.kind == "systems" || st.moving?.kind == "folders"

@Composable
private fun Carousel(st: LauncherState) {
    val lk = LocalLook.current
    val shelves = st.shelves()
    val sel = st.shelfSel.coerceIn(0, shelves.lastIndex)
    val row = rememberLazyListState()
    LaunchedEffect(sel, st.tab, shelves.size) {
        val item = row.layoutInfo.visibleItemsInfo.firstOrNull { it.index == sel }
        when {
            !lk.smooth -> row.scrollToItem(sel)
            item != null -> row.animateScrollBy(item.offset.toFloat(), tween(480, easing = EaseOut))
            else -> row.animateScrollToItem(sel)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().swipeTo(st, true, 110.dp, 0.dp, invert = !movingShelves(st))) {
        val ratio = cardRatio(st)
        val cardW = min(min((maxWidth * .38f * lk.k).value, (maxHeight * .58f * ratio).value), 520f).dp
        val side = (maxWidth - cardW) / 2
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            LazyRow(state = row, userScrollEnabled = false, contentPadding = PaddingValues(horizontal = side), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                itemsIndexed(shelves, key = { _, s -> s.id }) { i, s ->
                    val on = i == sel
                    val sc by animateFloatAsState(if (on) 1f else .86f, ease(lk.smooth), label = "sc")
                    val al by animateFloatAsState(if (on) 1f else .45f, ease(lk.smooth), label = "al")
                    ShelfCard(st, s, on, Modifier.width(cardW).aspectRatio(ratio).scale(sc).alpha(al), onClick = { st.touch(i) }, onLong = { st.longTouch(i) })
                }
            }
            Spacer(Modifier.height(20.dp))
            val s = shelves[sel]
            Text(s.name, color = Fg, fontWeight = FontWeight.Bold, fontSize = 26.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            Text(shelfSubtitle(st, s), color = Mute, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(top = 4.dp), textAlign = TextAlign.Center)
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
    Box(Modifier.fillMaxSize().padding(horizontal = 36.dp).swipeTo(st, mv, 110.dp, 110.dp, invert = false)) {
        LazyVerticalGrid(
            GridCells.Fixed(st.cols(4)), state = grid, userScrollEnabled = !mv, modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            itemsIndexed(shelves, key = { _, s -> s.id }) { i, s ->
                ShelfCard(st, s, false, Modifier.fillMaxWidth().aspectRatio(cardRatio(st)), onClick = { st.touch(i) }, onLong = { st.longTouch(i) })
            }
        }
        GridFrame(grid, st.shelfSel, RoundedCornerShape(26.dp * lk.k), frameColor(st, lk, mv), frameFill(st, lk, mv))
    }
}

/** Mode PSP : consoles et dossiers en ligne, jeux en colonne sous l'icône choisie ; tout glisse. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Xmb(st: LauncherState) {
    val lk = LocalLook.current
    val shelves = st.shelves()
    val sel = st.shelfSel.coerceIn(0, shelves.lastIndex)
    val movingGames = st.moving?.kind == "games"
    BoxWithConstraints(Modifier.fillMaxSize().swipeTo(st, true, 90.dp, 64.dp, invert = st.moving == null)) {
        val iconW = 78.dp * lk.k
        val gap = 30.dp
        val anchor = maxWidth * .22f
        val off by animateDpAsState(anchor - (iconW + gap) * sel - iconW / 2, ease(lk.smooth, 520), label = "x")
        Row(
            Modifier.offset(x = off, y = maxHeight * .05f).wrapContentWidth(Alignment.Start, unbounded = true),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            shelves.forEachIndexed { i, s ->
                val on = i == sel
                val sc by animateFloatAsState(if (on) 1.25f else 1f, ease(lk.smooth), label = "i")
                val al by animateFloatAsState(if (on) 1f else .45f, ease(lk.smooth), label = "a")
                val img = shelfImage(st, s)
                Column(
                    Modifier.width(iconW).alpha(al).combinedClickable(onClick = { if (st.moving != null) st.touch(i) else st.shelfSel = i }, onLongClick = { st.shelfMenuAt(i) }),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(iconW).scale(sc).clip(lk.shape).background(Brush.linearGradient(listOf(Color(s.color), mix(Color(s.color), Bg, .6f))))
                            .ring(on && movingShelves(st), Color.White, lk.shape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (img != null) Image(img, s.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else Text(if (s == Shelf.NewFolder) "+" else s.short.take(4), color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp * lk.k, maxLines = 1)
                    }
                    Spacer(Modifier.height(14.dp))
                    if (on) Text(s.short, color = Fg, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
        val s = shelves[sel]
        val games = st.gamesOf(s)
        val cur = (st.xmbSel[s.id] ?: 0).coerceIn(0, (games.size - 1).coerceAtLeast(0))
        Box(Modifier.offset(x = anchor - iconW / 2, y = maxHeight * .40f).width(maxWidth * .62f).height(maxHeight * .6f)) {
            if (games.isEmpty()) {
                Text(
                    when {
                        s == Shelf.NewFolder -> "${glyph(st, 'a').first} : créer un dossier"
                        s is Shelf.Sys && s.sys.id != ANDROID_ID && st.folder(s.id) == null -> "${glyph(st, 'a').first} : choisir l'émulateur puis le dossier des jeux ${s.short}"
                        st.scanning[s.id] == true -> "Recherche des jeux…"
                        else -> "Aucun jeu ici. Maintenez sur un jeu pour l'ajouter à un dossier."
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
                val ay by animateDpAsState(y, ease(lk.smooth), label = "y")
                val al by animateFloatAsState(if (rel < 0) 0f else if (on) 1f else .6f, ease(lk.smooth), label = "al")
                val cw by animateDpAsState((if (on) 74.dp else 44.dp) * lk.k, ease(lk.smooth), label = "w")
                Row(
                    Modifier.offset(y = ay).alpha(al).combinedClickable(onClick = { st.touch(i) }, onLongClick = { st.longTouch(i) }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(cw)) {
                        Cover(st, g, Modifier.fillMaxWidth(), selected = on)
                        if (on && movingGames) Box(Modifier.matchParentSizeCompat().border(3.dp, Color.White, RoundedCornerShape(8.dp)))
                    }
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(g.title, color = Fg, fontSize = if (on) 19.sp else 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            (if (s !is Shelf.Sys) g.sys.short + " · " else "") + (if (st.isFav(g.key)) "★ Favori" else g.fileName),
                            color = Mute, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** Remplit la case de la jaquette (hauteur 4/3 de la largeur). */
private fun Modifier.matchParentSizeCompat() = this.fillMaxWidth().aspectRatio(3f / 4f)

// ---------- Émulateurs : liste des jeux ----------
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GamesScreen(st: LauncherState) {
    val lk = LocalLook.current
    val s = st.open ?: return
    val games = st.gamesOf(s)
    val sel = st.game.coerceIn(0, (games.size - 1).coerceAtLeast(0))
    val solo = st.secondDisplay != null && st.screen2 == "details"
    val mv = st.moving?.kind == "games"
    Column(Modifier.fillMaxSize().padding(horizontal = 32.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).background(Color(s.color), CircleShape))
            Spacer(Modifier.width(12.dp))
            Text(s.name, color = Fg, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            Spacer(Modifier.width(12.dp))
            Text("${games.size} jeux", color = Mute, fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            Text(shelfSubtitle(st, s), color = Mute, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 420.dp))
        }
        Spacer(Modifier.height(12.dp))
        if (games.isEmpty()) {
            Text(
                when {
                    s is Shelf.Sys && st.scanning[s.id] == true -> "Recherche des jeux en cours…"
                    s is Shelf.Sys && s.sys.id == ANDROID_ID -> "Aucun jeu Android détecté. Dans Applis, maintenez sur une appli puis « Marquer comme jeu »."
                    s is Shelf.Sys -> "Aucun jeu trouvé dans ce dossier. Extensions reconnues : ${s.sys.extensions.joinToString(", ")}. Maintenez pour choisir un autre dossier."
                    else -> "Ce dossier est vide. Maintenez sur un jeu, puis « Ajouter à un dossier »."
                },
                color = Mute, fontSize = 15.sp,
            )
            return
        }
        if (st.gamesLayout == "covers") {
            val grid = rememberLazyGridState()
            LaunchedEffect(sel) { grid.ensureVisible(sel) }
            Box(Modifier.fillMaxSize().swipeTo(st, mv, 90.dp, 110.dp, invert = false)) {
                LazyVerticalGrid(
                    GridCells.Fixed(st.cols(6)), state = grid, userScrollEnabled = !mv,
                    horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(bottom = 16.dp, top = 4.dp),
                ) {
                    itemsIndexed(games, key = { _, g -> g.key }) { i, g ->
                        val on = i == sel
                        Column(Modifier.combinedClickable(onClick = { st.touch(i) }, onLongClick = { st.longTouch(i) }), horizontalAlignment = Alignment.CenterHorizontally) {
                            Cover(st, g, Modifier.fillMaxWidth())
                            Text(g.title, color = if (on) Fg else Mute, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
                GridFrame(grid, sel, RoundedCornerShape(8.dp), frameColor(st, lk, mv), frameFill(st, lk, mv)) { c -> Rect(c.left, c.top, c.right, c.top + c.width * 4f / 3f) }
            }
            return
        }
        val list = rememberLazyListState()
        LaunchedEffect(sel) { list.ensureVisible(sel) }
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Box(Modifier.weight(1f).fillMaxHeight().swipeTo(st, mv, 0.dp, 52.dp, invert = false)) {
                ListFrame(list, sel, RoundedCornerShape(12.dp), frameColor(st, lk, mv), if (mv) frameFill(st, lk, true) else Color(0x22FFFFFF))
                LazyColumn(state = list, userScrollEnabled = !mv, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(games, key = { _, g -> g.key }) { i, g ->
                        val on = i == sel
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .combinedClickable(onClick = { st.touch(i) }, onLongClick = { st.longTouch(i) }).padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Cover(st, g, Modifier.width(30.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(g.title, color = if (on) Color.White else Color(0xFFC6CFDA), fontSize = 17.sp * lk.k, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            if (s !is Shelf.Sys) Text(g.sys.short, color = Mute, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
                            if (st.isFav(g.key)) Text("★", color = lk.accent, fontSize = 14.sp, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
            if (!solo) Box(Modifier.weight(1f)) { GameSheet(st, games[sel], compact = true) }
        }
    }
}

/** Fiche d'un jeu (à droite de la liste, ou en grand sur l'écran 2). */
@Composable
private fun GameSheet(st: LauncherState, g: Game, compact: Boolean) {
    val lk = LocalLook.current
    val inFolders = st.folders.filter { g.key in it.keys }.map { it.name }
    val emu = if (g.app != null) "Jeu Android" else st.emuLabels[g.sys.id] ?: "à choisir (maintenir sur la plateforme)"
    val recentPos = st.recent.indexOf(g.key)
    val info: @Composable () -> Unit = {
        Column {
            Text(g.title, color = Fg, fontWeight = FontWeight.Bold, fontSize = if (compact) 22.sp else 30.sp, lineHeight = if (compact) 26.sp else 34.sp)
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOfNotNull(g.sys.short, if (st.isFav(g.key)) "★ Favori" else null, if (recentPos == 0) "Dernier joué" else null).forEach {
                    Text(it, color = Color(0xFFD5DDE7), fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.background(Color(0x1FFFFFFF), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
            Text("Émulateur : $emu", color = Color(0xFFC3CCD7), fontSize = 14.sp, modifier = Modifier.padding(top = 14.dp))
            Text(g.fileName, color = Mute, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (inFolders.isNotEmpty()) Text("Dans : " + inFolders.joinToString(", "), color = Mute, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            if (!compact) {
                Row(Modifier.padding(top = 22.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SmallButton("Jouer", lk.accent, Bg) { st.launch(g) }
                    SmallButton(if (st.isFav(g.key)) "Retirer des favoris" else "Favori", Color(0x22FFFFFF), Fg) { st.toggleIn(FAV_ID, g.key) }
                }
            }
        }
    }
    if (compact) {
        Column {
            Cover(st, g, Modifier.width(170.dp * lk.k))
            Spacer(Modifier.height(16.dp))
            info()
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Cover(st, g, Modifier.fillMaxHeight().widthIn(max = 260.dp))
            info()
        }
    }
}

@Composable
private fun SmallButton(label: String, bg: Color, fg: Color, onClick: () -> Unit) = Text(
    label, color = fg, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
    modifier = Modifier.clip(CircleShape).background(bg).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp),
)

// ---------- Applis ----------
@Composable
private fun AppsScreen(st: LauncherState) {
    val lk = LocalLook.current
    val list = st.filteredApps()
    val grid = rememberLazyGridState()
    val fr = remember { FocusRequester() }
    val fm = LocalFocusManager.current
    LaunchedEffect(st.appSel) { if (list.isNotEmpty()) grid.ensureVisible(st.appSel.coerceAtMost(list.lastIndex)) }
    LaunchedEffect(st.searchRequest) { if (st.searchRequest > 0) try { fr.requestFocus() } catch (_: Exception) {} }
    LaunchedEffect(st.blurRequest) { fm.clearFocus() }
    DisposableEffect(Unit) { onDispose { st.searchFocused = false } }
    Column(Modifier.fillMaxSize().padding(horizontal = 40.dp)) {
        BasicTextField(
            value = st.query,
            onValueChange = { st.query = it; st.appSel = 0 },
            singleLine = true,
            textStyle = TextStyle(color = Fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
            cursorBrush = SolidColor(lk.accent),
            modifier = Modifier.fillMaxWidth().focusRequester(fr).onFocusChanged { st.searchFocused = it.isFocused }
                .background(Color(0x14FFFFFF), CircleShape).ring(st.searchFocused, lk.accent, CircleShape, 2.dp)
                .padding(horizontal = 18.dp, vertical = 10.dp),
            decorationBox = { inner ->
                if (st.query.isEmpty()) Text("Rechercher une appli", color = Mute, fontSize = 16.sp)
                inner()
            },
        )
        Spacer(Modifier.height(10.dp))
        if (list.isEmpty()) {
            Text(if (st.apps.isEmpty()) "Chargement des applis…" else "Aucune appli ne correspond à « ${st.query} ».", color = Mute, fontSize = 15.sp)
            return
        }
        Box(Modifier.fillMaxSize()) {
            val px = with(LocalDensity.current) { 6.dp.toPx() }
            LazyVerticalGrid(GridCells.Fixed(APP_COLS), state = grid, contentPadding = PaddingValues(bottom = 16.dp)) {
                itemsIndexed(list, key = { _, a -> a.pkg + "/" + a.activity }) { i, a ->
                    Tile(a.label, i == st.appSel, onClick = { st.touch(i) }, onLong = { st.longTouch(i) }) {
                        AppIcon(a)
                        if (st.isAndroidGame(a)) Text("🎮", fontSize = 12.sp, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp))
                    }
                }
            }
            if (!st.searchFocused) GridFrame(grid, st.appSel, lk.shape, lk.accent, inner = tileSquare(px))
        }
    }
}

// ---------- Paramètres (plein écran, par catégories) ----------
@Composable
private fun SettingsScreen(st: LauncherState) {
    val lk = LocalLook.current
    val cats = rememberLazyListState()
    val rows = rememberLazyListState()
    LaunchedEffect(st.setCat) { cats.ensureVisible(st.setCat) }
    LaunchedEffect(st.setSel, st.setCat) { rows.ensureVisible(st.setSel) }
    Box(Modifier.fillMaxSize().background(Bg).clickable(enabled = false) {}) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 36.dp, vertical = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Paramètres", color = Fg, fontWeight = FontWeight.Bold, fontSize = 26.sp, modifier = Modifier.weight(1f))
                SmallButton("Fermer", Color(0x22FFFFFF), Fg) { st.settingsOpen = false }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.weight(1f)) {
                Box(Modifier.width(250.dp).fillMaxHeight()) {
                    ListFrame(cats, st.setCat, RoundedCornerShape(14.dp), if (st.setInRows) Color.Transparent else lk.accent, Color(0x1FFFFFFF))
                    LazyColumn(state = cats, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        itemsIndexed(st.settingsCats) { i, c ->
                            val on = i == st.setCat
                            Text(
                                c.name, color = if (on) Color.White else Mute, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                    .clickable { st.setInRows = false; st.touch(i) }.padding(horizontal = 18.dp, vertical = 13.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.width(24.dp))
                Box(Modifier.width(1.dp).fillMaxHeight().background(Color(0x22FFFFFF)))
                Spacer(Modifier.width(24.dp))
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    if (st.setInRows) ListFrame(rows, st.setSel, RoundedCornerShape(14.dp), lk.accent, Color(0x1AFFFFFF))
                    LazyColumn(state = rows, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        itemsIndexed(st.settingsRows, key = { i, r -> "${st.setCat}/$i/${r.label}" }) { i, row -> SettingRow(st, row, i) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingRow(st: LauncherState, row: SRow, i: Int) {
    val lk = LocalLook.current
    val on = st.setInRows && i == st.setSel
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .clickable { st.setInRows = true; st.setSel = i; if (row !is SRow.Colors) st.changeRow(row, 1, true) }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(row.label, color = if (on) Color.White else Color(0xFFCFD7E1), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        when (row) {
            is SRow.Choice -> Text("‹ ${row.opts.firstOrNull { it.first == row.get() }?.second ?: row.get()} ›", color = if (on) lk.accent else Fg, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            is SRow.Toggle -> {
                val pos by animateFloatAsState(if (row.get()) 1f else 0f, ease(lk.smooth, 300), label = "tg")
                Box(Modifier.width(44.dp).height(24.dp).background(if (row.get()) lk.accent else Color(0xFF2A3442), CircleShape)) {
                    Box(Modifier.offset(x = 3.dp + 20.dp * pos, y = 3.dp).size(18.dp).background(if (row.get()) Bg else Mute, CircleShape))
                }
            }
            is SRow.Level -> Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(10) { k -> Box(Modifier.width(7.dp).height(18.dp).background(if (k < row.get()) lk.accent else Color(0xFF2A3442), RoundedCornerShape(2.dp))) }
            }
            is SRow.Action -> Text(row.value() ?: "›", color = if (on) lk.accent else Mute, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 380.dp))
            is SRow.Colors -> Swatches(st, row, i)
        }
    }
}

/** Nuancier : un carré par couleur proposée, plus la roue pour une couleur à soi. */
@Composable
private fun Swatches(st: LauncherState, row: SRow.Colors, rowIndex: Int) {
    val sel = st.colorIndex(row)
    val custom = parseColor(row.get())
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        row.opts.forEachIndexed { k, (id, c) ->
            Box(
                Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(Color(c)).ring(k == sel, Color.White, RoundedCornerShape(8.dp), 3.dp)
                    .clickable { st.setInRows = true; st.setSel = rowIndex; row.set(id) },
            )
        }
        Box(
            Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))
                .background(if (custom != null) SolidColor(Color(custom)) else Brush.sweepGradient(WHEEL))
                .ring(sel == row.opts.size, Color.White, RoundedCornerShape(8.dp), 3.dp)
                .clickable { st.setInRows = true; st.setSel = rowIndex; row.custom() },
            contentAlignment = Alignment.Center,
        ) { Text("+", color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp) }
    }
}

private val WHEEL = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)

/** Roue des couleurs : teinte autour, intensité vers le bord, luminosité en dessous. Doigt ou manette. */
@Composable
private fun ColorPicker(st: LauncherState, p: ColorPick) {
    val lk = LocalLook.current
    val picked = Color(st.pickedColor())
    Box(Modifier.fillMaxSize().background(Color(0xCC05070A)).clickable { st.colorPick = null }, contentAlignment = Alignment.Center) {
        Column(Modifier.background(Color(0xFF121821), RoundedCornerShape(22.dp)).clickable(enabled = false) {}.padding(24.dp)) {
            Text(p.title, color = Fg, fontWeight = FontWeight.Bold, fontSize = 19.sp)
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(
                    Modifier.size(240.dp).pointerInput(Unit) {
                        fun set(o: Offset) {
                            val c = Offset(size.width / 2f, size.height / 2f); val d = o - c
                            st.pickH = ((Math.toDegrees(atan2(d.y, d.x).toDouble()).toFloat() + 360f) % 360f)
                            st.pickS = (hypot(d.x, d.y) / (size.width / 2f)).coerceIn(0f, 1f)
                        }
                        awaitEachGesture {
                            val down = awaitFirstDown(); set(down.position); down.consume()
                            drag(down.id) { set(it.position); it.consume() }
                        }
                    },
                ) {
                    val r = size.minDimension / 2
                    drawCircle(Brush.sweepGradient(WHEEL), r)
                    drawCircle(Brush.radialGradient(listOf(Color.White, Color.White.copy(alpha = 0f)), radius = r), r)
                    drawCircle(Color.Black.copy(alpha = 1f - st.pickV), r)
                    val a = Math.toRadians(st.pickH.toDouble())
                    val m = Offset(center.x + (cos(a) * st.pickS * r).toFloat(), center.y + (sin(a) * st.pickS * r).toFloat())
                    drawCircle(Color.White, 11.dp.toPx(), m, style = Stroke(3.dp.toPx()))
                }
                Spacer(Modifier.width(28.dp))
                Column(Modifier.width(220.dp)) {
                    Box(Modifier.fillMaxWidth().height(70.dp).background(picked, RoundedCornerShape(14.dp)))
                    Text(hexColor(st.pickedColor()), color = Mute, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                    Spacer(Modifier.height(18.dp))
                    Text("Luminosité", color = Fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    BoxWithConstraints(
                        Modifier.fillMaxWidth().height(28.dp).clip(CircleShape)
                            .background(Brush.horizontalGradient(listOf(Color.Black, Color(android.graphics.Color.HSVToColor(floatArrayOf(st.pickH, st.pickS, 1f))))))
                            .pointerInput(Unit) {
                                fun set(o: Offset) { st.pickV = (o.x / size.width).coerceIn(.2f, 1f) }
                                awaitEachGesture {
                                    val down = awaitFirstDown(); set(down.position); down.consume()
                                    drag(down.id) { set(it.position); it.consume() }
                                }
                            },
                    ) {
                        Box(Modifier.offset(x = (maxWidth - 24.dp) * st.pickV + 2.dp, y = 2.dp).size(24.dp).border(3.dp, Color.White, CircleShape))
                    }
                    Spacer(Modifier.height(24.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SmallButton("Annuler", Color(0x22FFFFFF), Fg) { st.colorPick = null }
                        SmallButton("Valider", lk.accent, Bg) { st.colorPick = null; p.ok(st.pickedColor()) }
                    }
                }
            }
        }
    }
}

// ---------- Menus et saisie ----------
@Composable
private fun MenuOverlay(st: LauncherState, m: Menu) {
    val lk = LocalLook.current
    val list = rememberLazyListState()
    LaunchedEffect(m, st.menuSel) { list.ensureVisible(st.menuSel) }
    Box(Modifier.fillMaxSize().background(Color(0xCC05070A)).clickable { st.menu = null }, contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(460.dp).background(Color(0xFF121821), RoundedCornerShape(20.dp)).border(1.dp, Color(0xFF233041), RoundedCornerShape(20.dp))
                .clickable(enabled = false) {}.padding(20.dp),
        ) {
            Text(m.title, color = Fg, fontWeight = FontWeight.Bold, fontSize = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(10.dp))
            Box(Modifier.heightIn(max = 420.dp)) {
                ListFrame(list, st.menuSel, RoundedCornerShape(12.dp), lk.accent, Color(0x22FFFFFF))
                LazyColumn(state = list) {
                    itemsIndexed(m.items) { i, it ->
                        Text(
                            it.label, color = if (i == st.menuSel) Color.White else Color(0xFFD5DDE7), fontSize = 16.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { st.touch(i) }.padding(horizontal = 14.dp, vertical = 11.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TextOverlay(st: LauncherState, t: TextDialog) {
    val lk = LocalLook.current
    var value by remember(t) { mutableStateOf(t.initial) }
    val fr = remember { FocusRequester() }
    val start = remember(t) { st.textSubmit }
    LaunchedEffect(t) { try { fr.requestFocus() } catch (_: Exception) {} }
    LaunchedEffect(st.textSubmit) { if (st.textSubmit != start) st.submitText(value) }
    DisposableEffect(t) { onDispose { st.textFocused = false } }
    Box(Modifier.fillMaxSize().background(Color(0xCC05070A)), contentAlignment = Alignment.Center) {
        Column(Modifier.width(480.dp).background(Color(0xFF121821), RoundedCornerShape(20.dp)).padding(22.dp)) {
            Text(t.title, color = Fg, fontWeight = FontWeight.Bold, fontSize = 19.sp)
            Spacer(Modifier.height(14.dp))
            BasicTextField(
                value = value, onValueChange = { value = it.take(60) }, singleLine = true,
                textStyle = TextStyle(color = Fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold), cursorBrush = SolidColor(lk.accent),
                modifier = Modifier.fillMaxWidth().focusRequester(fr).onFocusChanged { st.textFocused = it.isFocused }
                    .background(Color(0xFF0B0F14), RoundedCornerShape(12.dp)).border(2.dp, lk.accent, RoundedCornerShape(12.dp)).padding(14.dp),
            )
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                SmallButton("Annuler", Color(0x22FFFFFF), Fg) { st.text = null }
                SmallButton("Valider", lk.accent, Bg) { st.submitText(value) }
            }
        }
    }
}

// ===================================================================================
// Second écran
// ===================================================================================
@Composable
fun SecondScreenUi(st: LauncherState) {
    CompositionLocalProvider(LocalLook provides look(st)) {
        val tint by animateColorAsState(Color(st.tint()), tween(500), label = "t2")
        Box(
            Modifier.fillMaxSize().background(Bg).drawBehind {
                drawRect(Brush.radialGradient(listOf(tint.copy(alpha = .25f), Color.Transparent), center = Offset(size.width * .85f, 0f), radius = size.width * .8f))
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
    val g = st.selectedGame()
    Column(Modifier.fillMaxSize()) {
        when {
            st.settingsOpen -> {
                Label2("Paramètres · ${st.settingsCats[st.setCat].name}")
                Spacer(Modifier.height(12.dp))
                Text(if (st.setInRows) st.settingsRows.getOrNull(st.setSel)?.label ?: "" else st.settingsCats[st.setCat].name, color = Fg, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text("Gauche / droite pour changer, ${glyph(st, 'b').first} pour revenir.", color = Mute, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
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
                Text(s.name, color = Fg, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                Text(shelfSubtitle(st, s), color = Mute, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                Text(countLabel(st, s) ?: "", color = Color(0xFFC3CCD7), fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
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
                        Box(Modifier.size(96.dp).clip(LocalLook.current.shape).background(Panel), contentAlignment = Alignment.Center) { AppIcon(a) }
                        Spacer(Modifier.width(20.dp))
                        Column {
                            Text(a.label, color = Fg, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                            Text(a.pkg, color = Mute, fontSize = 13.sp)
                            if (a.pkg + "/" + a.activity in st.home) Text("Épinglée à l'accueil", color = Color(0xFFC3CCD7), fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                            if (st.isAndroidGame(a)) Text("Dans les jeux Android", color = Color(0xFFC3CCD7), fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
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
                        Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x10FFFFFF))
                            .clickable { if (st.settingsOpen && !st.setInRows) { st.touch(i) } else st.touch(i) }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (color != null) { Box(Modifier.size(12.dp).background(Color(color), CircleShape)); Spacer(Modifier.width(10.dp)) }
                        Text(label, color = Fg, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            GridFrame(grid, sel, RoundedCornerShape(14.dp), lk.accent, Color(0x1AFFFFFF))
        }
        Spacer(Modifier.height(12.dp))
        val (l, r) = shoulders(st)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("‹ $l" to Act.L, "Retour" to Act.B, "Options" to Act.LONG, "Paramètres" to Act.START, "$r ›" to Act.R).forEach { (label, act) ->
                Text(
                    label, color = Fg, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Color(0x1AFFFFFF)).clickable { st.input(act) }.padding(vertical = 14.dp),
                )
            }
        }
    }
}

/** Titre, éléments (libellé, couleur) et sélection de ce qui est affiché sur l'écran 1. */
private fun navModel(st: LauncherState): Triple<String, List<Pair<String, Long?>>, Int> = when {
    st.menu != null -> Triple(st.menu!!.title, st.menu!!.items.map { it.label to null }, st.menuSel)
    st.settingsOpen && !st.setInRows -> Triple("Paramètres", st.settingsCats.map { it.name to null }, st.setCat)
    st.settingsOpen -> Triple(st.settingsCats[st.setCat].name, st.settingsRows.map { it.label to null }, st.setSel)
    st.section == Section.HOME -> Triple("Accueil", st.homeItems().map { it.label to (it as? HomeItem.GameItem)?.game?.sys?.color }, st.homeSel)
    st.section == Section.APPS -> Triple("Applis", st.filteredApps().map { it.label to null }, st.appSel)
    st.open != null -> Triple(st.open!!.name, st.gamesOf(st.open!!).map { it.title to it.sys.color }, st.game)
    st.menuMode == "xmb" -> st.currentShelf().let { s -> Triple(s.name, st.gamesOf(s).map { it.title to it.sys.color }, st.xmbSel[s.id] ?: 0) }
    else -> Triple(if (st.tab == "consoles") "Plateformes" else "Dossiers", st.shelves().map { it.name to it.color }, st.shelfSel)
}
