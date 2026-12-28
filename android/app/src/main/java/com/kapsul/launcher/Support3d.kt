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
import androidx.compose.foundation.Image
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
import kotlinx.coroutines.withContext
import kotlin.math.abs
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
    val cacheKey = "$id|$mode|${g.key}|${art?.let { System.identityHashCode(it) }}"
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
