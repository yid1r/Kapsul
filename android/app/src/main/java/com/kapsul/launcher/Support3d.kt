package com.kapsul.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import android.view.TextureView
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt

/** Prépare l'image posée sur l'étiquette d'un modèle. */
object LabelArt {
    private const val SIZE = 512

    /** Le disque seul : les quatre coins de l'image sont vides. Un UMD dans sa coque a des coins pleins en bas. */
    fun isBareDisc(b: Bitmap): Boolean {
        if (!b.hasAlpha() || abs(b.width - b.height) > b.width * .06f) return false
        val dx = (b.width * .08f).toInt(); val dy = (b.height * .08f).toInt()
        return listOf(dx to dy, b.width - 1 - dx to dy, dx to b.height - 1 - dy, b.width - 1 - dx to b.height - 1 - dy)
            .all { (x, y) -> b.getPixel(x, y) ushr 24 < 40 }
    }

    /**
     * Partie de l'image à poser. Une photo du support entier a les proportions du modèle : on y découpe l'étiquette.
     * Toute autre image (jaquette, étiquette seule) est recadrée au centre pour remplir la zone.
     */
    fun source(m: Model3d, w: Int, h: Int, wholeSupport: Boolean): Rect {
        val a = m.label
        if (wholeSupport && abs(ln(w.toFloat() / h / m.aspect)) < .16f)
            return Rect((a.left * w).roundToInt(), (a.top * h).roundToInt(), (a.right * w).roundToInt(), (a.bottom * h).roundToInt())
        val r = w.toFloat() / h / m.labelAspect
        return if (r > 1) { val n = (w / r).roundToInt(); Rect((w - n) / 2, 0, (w + n) / 2, h) } else { val n = (h * r).roundToInt(); Rect(0, (h - n) / 2, w, (h + n) / 2) }
    }

    /** [support] : l'image montre le support entier (sauf disque sorti de sa coque). Sans image, étiquette claire avec le titre. */
    fun make(m: Model3d, img: Bitmap?, support: Boolean, title: String): Bitmap {
        val out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(0xFFEAE6DC.toInt())
        if (img != null) {
            val whole = support && !(m.id == "umd" && isBareDisc(img))
            c.drawBitmap(img, source(m, img.width, img.height, whole), RectF(0f, 0f, SIZE.toFloat(), SIZE.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
            return out
        }
        // Le texte est écrit aux proportions de l'étiquette, puis étiré comme elle.
        val w = 400f * m.labelAspect; val h = 400f
        c.scale(SIZE / w, SIZE / h)
        val disc = m.texture != null
        val room = (w * if (disc) .58f else .86f).toInt()
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF24262C.toInt(); typeface = Typeface.create("sans-serif", Typeface.BOLD) }
        val tall = h * if (disc) .22f else .84f
        var size = if (disc) 44f else 76f
        var t: StaticLayout
        do {
            p.textSize = size
            t = StaticLayout.Builder.obtain(title, 0, title.length, p, room).setAlignment(Layout.Alignment.ALIGN_CENTER).build()
            size *= .9f
        } while (size > 14f && (t.height > tall || title.split(' ').any { p.measureText(it) > room }))
        c.translate((w - room) / 2, if (disc) h * .08f else (h - t.height) / 2)
        t.draw(c)
        return out
    }
}

/** Images fixes déjà dessinées (48 Mo au plus). */
private val stills = object : LruCache<String, ImageBitmap>(48 shl 20) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
}

/**
 * Le support du jeu en 3D, avec son image sur l'étiquette. Image fixe dans les listes ;
 * animé quand il est sélectionné ([live]).
 */
@Composable
internal fun Support3d(st: LauncherState, g: Game, id: String, modifier: Modifier, live: Boolean) {
    val ctx = LocalContext.current.applicationContext
    LaunchedEffect(g.key, st.covers.version) { st.covers.requestMedia(g) }
    val mediaKey = Covers.mediaKey(g.key)
    val media = st.covers.images[mediaKey]
    val art = media ?: st.covers.images[g.key]
    val support = media != null && !st.covers.hasCustom(mediaKey)
    val mode = st.motion3d
    val cacheKey = "$id|$mode|${Theme.ink}|${g.key}|${art?.let { System.identityHashCode(it) }}"
    var still by remember(g.key, id) { mutableStateOf(stills.get(cacheKey)) }
    var moving by remember(g.key, id) { mutableStateOf<Stage3d.Live?>(null) }
    var shown by remember(g.key, id) { mutableStateOf(false) }

    suspend fun label(m: Model3d) = withContext(Dispatchers.Default) { LabelArt.make(m, art?.asAndroidBitmap(), support, g.title) }

    LaunchedEffect(cacheKey) {
        stills.get(cacheKey)?.let { still = it; return@LaunchedEffect }
        val m = withContext(Dispatchers.IO) { Stage3d.model(ctx, id) } ?: return@LaunchedEffect
        val k = 400f / max(m.aspect, 1f)
        Stage3d.snapshot(m, label(m), (k * m.aspect).roundToInt(), k.roundToInt(), mode)?.asImageBitmap()?.let { stills.put(cacheKey, it); still = it }
    }
    LaunchedEffect(cacheKey, live) {
        shown = false; moving = null
        if (!live || mode == "still") return@LaunchedEffect
        delay(220) // rien à animer pendant un défilement rapide
        val m = withContext(Dispatchers.IO) { Stage3d.model(ctx, id) } ?: return@LaunchedEffect
        moving = Stage3d.Live(m, label(m), mode)
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (!shown) still?.let { Image(it, g.title, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
        moving?.let { l ->
            key(l) { AndroidView({ LiveView(it, l) { shown = true } }, Modifier.fillMaxSize()) }
        }
    }
}

/**
 * Insertion du jeu choisi : le support se présente de face, entre dans la console, puis le jeu se lance.
 * Toucher l'écran ou valider une deuxième fois passe l'animation ; retour l'annule.
 */
@Composable
internal fun InsertOverlay(st: LauncherState, g: Game) {
    val ctx = LocalContext.current.applicationContext
    val haptic = LocalHapticFeedback.current
    val id = remember(g.key) { Models3d.of(g.sys, g.fileName) }
    var live by remember(g.key) { mutableStateOf<Stage3d.Live?>(null) }
    var shown by remember(g.key) { mutableStateOf(false) }
    var landed by remember(g.key) { mutableStateOf(false) }
    val veil = remember(g.key) { Animatable(0f) }
    val dark = remember(g.key) { Animatable(0f) }
    LaunchedEffect(g.key) {
        launch { veil.animateTo(1f, tween(220)) }
        val from = Stage3d.lastYaw
        val key = Covers.mediaKey(g.key)
        val media = st.covers.images[key]
        val art = (media ?: st.covers.images[g.key])?.asAndroidBitmap()
        val m = id?.let { withContext(Dispatchers.IO) { Stage3d.model(ctx, it) } }
        if (m != null) {
            val label = withContext(Dispatchers.Default) { LabelArt.make(m, art, media != null && !st.covers.hasCustom(key), g.title) }
            live = Stage3d.Live(m, label, "insert", from)
            // Si la surface 3D ne s'affiche pas, le jeu se lance quand même.
            if (withTimeoutOrNull(1500) { snapshotFlow { shown }.first { it } } != null) {
                delay((Insert3d.LANDED * 1000).toLong())
                landed = true
                st.insertClick()
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                delay(((Insert3d.end(m.id) - Insert3d.LANDED) * 1000).toLong() - 260)
                dark.animateTo(1f, tween(260))
            }
        }
        st.finishInsert(g)
    }
    val tint = Color(g.sys.color)
    val accent = LocalLook.current.accent
    val light by animateFloatAsState(if (landed) 1f else 0f, tween(180), label = "voyant")
    BoxWithConstraints(
        Modifier.fillMaxSize().alpha(veil.value).background(if (Theme.light) mix(Color(g.sys.color), Color.White, .80f) else Color(0xF20A0C11)).pointerInput(g.key) { detectTapGestures { st.finishInsert(g) } },
        contentAlignment = Alignment.Center,
    ) {
        val side = minOf(maxWidth, maxHeight)
        if (Theme.aero) Canvas(Modifier.fillMaxSize()) { sky(tint) }
        if (Theme.ink) Canvas(Modifier.fillMaxSize()) { if (Theme.punk) comic(tint, accent) else halftone(mix(tint, Color.White, .56f)) }
        Box(Modifier.size(side)) {
            live?.let { l ->
                Canvas(Modifier.fillMaxSize()) { console(l.model, tint, light) }
                if (!Stage3d.failed) key(l) { AndroidView({ LiveView(it, l) { shown = true } }, Modifier.fillMaxSize()) }
            }
        }
        // Bruitage quand le support est en place.
        if (Theme.punk) {
            val pop by animateFloatAsState(if (landed) 1f else 0f, spring(dampingRatio = .45f, stiffness = 900f), label = "clac")
            if (landed) Box(Modifier.align(Alignment.TopEnd).padding(top = side * .12f, end = 28.dp).graphicsLayer { scaleX = pop; scaleY = pop; rotationZ = -9f }.burst(true, accent, 34.dp)) {
                CutTitle(if (id?.let(Insert3d::isDisc) == true) "Vrrr !" else "Clac !", 44, accent)
            }
            Box(Modifier.align(Alignment.BottomCenter).padding(24.dp)) { CutTitle(g.title, 20, accent) }
        } else Text(g.title, color = Fg, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp))
        Box(Modifier.fillMaxSize().alpha(dark.value).background(Color.Black))
    }
}

/** La console, volontairement neutre : une façade avec une fente (cartouches, cartes, UMD) ou un lecteur (disques). */
private fun DrawScope.console(m: Model3d, tint: Color, light: Float) {
    val s = size.width
    val d = Camera3d.stageDistance(m.half)
    val half = Camera3d.onScreen(m.half[0], d) / 2 * s
    val cx = s / 2
    val disc = Insert3d.isDisc(m.id)
    val y = (1 - (if (disc) Insert3d.TRAY else Insert3d.SLOT)) / 2 * s
    val top = y - s * if (disc) .10f else .045f
    val w = half + s * .11f
    val h = s * if (disc) .235f else .19f
    val r = CornerRadius(s * .035f)
    val body = Offset(cx - w, top); val box = Size(2 * w, h)
    val pen = Stroke(s * .008f)
    if (Theme.aero) {
        // Façade laquée blanche, reflet net en haut.
        for (i in 4 downTo 1) drawRoundRect(Ink.copy(alpha = .06f), body + Offset(-s * .003f * i, s * .004f * i), Size(box.width + s * .006f * i, box.height + s * .004f * i), CornerRadius(s * (.035f + .003f * i)))
        drawRoundRect(tint.copy(alpha = .55f * light), body - Offset(s * .008f, s * .008f), Size(box.width + s * .016f, box.height + s * .016f), CornerRadius(s * .043f))
        drawRoundRect(Brush.verticalGradient(0f to Color.White, .5f to Color(0xFFEAF3F9), .51f to Color(0xFFCBDDE9), 1f to Color(0xFFF2F9FD), startY = top, endY = top + h), body, box, r)
        drawRoundRect(Color(0xFF9FBBCD), body, box, r, style = Stroke(s * .002f))
    } else if (Theme.ink) {
        drawRoundRect(Ink, body + Offset(s * .012f, s * .018f), box, r)
        drawRoundRect(Color(0xFFF1F2F7), body, box, r)
        clipRect(top = top + h * .72f) { drawRoundRect(Color(0xFFCDD0DE), body, box, r) }
        drawRoundRect(Ink, body, box, r, style = pen)
    } else {
        drawRoundRect(tint.copy(alpha = .10f + .25f * light), Offset(cx - w - s * .012f, top - s * .012f), Size(2 * w + s * .024f, h + s * .024f), CornerRadius(s * .045f))
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF3A3F4A), Color(0xFF1C1F26)), top, top + h), Offset(cx - w, top), Size(2 * w, h), r)
        drawRoundRect(Color(0x33FFFFFF), Offset(cx - w, top), Size(2 * w, h), r, style = Stroke(s * .002f))
    }
    if (disc) {
        val ry = half * cos(Math.toRadians(-Insert3d.FLAT.toDouble())).toFloat()
        drawOval(Color(0xFF0B0D11), Offset(cx - half * 1.07f, y - ry * 1.12f), Size(half * 2.14f, ry * 2.24f))
        drawOval(tint.copy(alpha = .25f + .6f * light), Offset(cx - half * 1.07f, y - ry * 1.12f), Size(half * 2.14f, ry * 2.24f), style = Stroke(s * .004f))
        if (Theme.ink) drawOval(Ink, Offset(cx - half * 1.07f, y - ry * 1.12f), Size(half * 2.14f, ry * 2.24f), style = pen)
    } else {
        val slit = s * .022f
        drawRoundRect(Color(0xFF050609), Offset(cx - half * 1.05f, y - slit * .6f), Size(half * 2.1f, slit), CornerRadius(slit / 2))
        drawRoundRect(Color(0x26FFFFFF), Offset(cx - half * 1.05f, y - slit * .6f), Size(half * 2.1f, slit), CornerRadius(slit / 2), style = Stroke(s * .002f))
    }
    // Voyant : s'allume quand le support est en place.
    val led = Offset(cx + w - s * .045f, top + h - s * .035f)
    drawCircle(tint.copy(alpha = .35f * light), s * .022f, led)
    drawCircle(lerp(if (Theme.light) Color.White else Color(0xFF4A505C), tint, light), s * .008f, led)
    if (Theme.ink) drawCircle(Ink, s * .009f, led, style = Stroke(s * .004f))
}

/** Surface transparente où tourne un support. S'arrête dès que l'écran n'est plus visible (jeu lancé, veille). */
private class LiveView(ctx: Context, private val live: Stage3d.Live, private val onShown: () -> Unit) : TextureView(ctx), TextureView.SurfaceTextureListener {
    init {
        isOpaque = false
        surfaceTextureListener = this
    }

    override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) { Stage3d.attach(live, s, w, h) }
    override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) { Stage3d.resize(live, w, h) }
    override fun onSurfaceTextureUpdated(s: SurfaceTexture) = onShown()
    override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean { Stage3d.detach(live, s); return false }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        Stage3d.pause(live, visibility != View.VISIBLE)
    }
}
