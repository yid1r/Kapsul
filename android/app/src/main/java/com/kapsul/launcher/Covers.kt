package com.kapsul.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Jaquettes, par ordre de priorité : image choisie par l'utilisateur, image à côté de la ROM,
 * puis jaquette téléchargée depuis libretro-thumbnails (nom de fichier No-Intro), puis celle du jeu reconnu
 * par son titre dans [MediaDb]. L'image du support (cartouche, CD, UMD) est rangée à part, sous « media:<jeu> ».
 */
class Covers(private val ctx: Context, private val scope: CoroutineScope) {
    val images = mutableStateMapOf<String, ImageBitmap>()
    var version by mutableIntStateOf(0)
    var download = true
    val db = MediaDb(ctx)
    /** Titre corrigé par l'utilisateur pour un jeu mal reconnu. */
    var titleFix: (String) -> String? = { null }
    private val pending = HashSet<String>()
    private val net = Semaphore(3)
    private val customDir = File(ctx.filesDir, "covers").apply { mkdirs() }
    private val thumbDir = File(ctx.filesDir, "thumbs").apply { mkdirs() }

    private fun hash(key: String) = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
    private fun custom(key: String) = File(customDir, hash(key))
    private fun thumb(key: String) = File(thumbDir, hash(key) + ".png")
    private fun miss(key: String) = File(thumbDir, hash(key) + ".miss")

    fun hasCustom(key: String) = custom(key).exists()

    fun request(g: Game) {
        if (g.app != null || g.key in images || !pending.add(g.key)) return
        scope.launch(Dispatchers.IO) {
            val bmp = try { load(g) } catch (_: Exception) { null }
            withContext(Dispatchers.Main) {
                if (bmp != null) images[g.key] = bmp.asImageBitmap() else failed.add(g.key)
            }
        }
    }

    /** Image du support lui-même (la vraie cartouche, le vrai disque). Rien si l'utilisateur a choisi sa propre jaquette. */
    fun requestMedia(g: Game) {
        val key = mediaKey(g.key)
        if (g.rom == null || key in images || !pending.add(key)) return
        scope.launch(Dispatchers.IO) {
            val bmp = try { loadMedia(g, key) } catch (_: Exception) { null }
            withContext(Dispatchers.Main) { if (bmp != null) images[key] = bmp.asImageBitmap() else failed.add(key) }
        }
    }

    private suspend fun loadMedia(g: Game, key: String): Bitmap? {
        custom(key).takeIf { it.exists() }?.let { f -> return decode(MEDIA_PX) { f.inputStream() } }
        if (hasCustom(g.key)) return null
        val t = thumb(key)
        val bmp = when {
            t.exists() -> decode(MEDIA_PX) { t.inputStream() }
            !download || !db.ready || miss(key).exists() -> null
            else -> net.withPermit { fetchKnown(g, MediaDb.SUPPORT_TYPES.getValue(mediaOf(g.sys.id)), key, MEDIA_PX) }
        }
        return bmp?.let(::trim)
    }

    /** Image du jeu reconnu par son titre, ou null (et on s'en souvient, sauf si c'est le réseau qui a échoué). */
    private fun fetchKnown(g: Game, types: List<String>, key: String, max: Int): Bitmap? {
        val file = g.rom!!.fileName
        val url = db.find(g.sys.id, file, titleFix(g.key))?.let { db.imageUrl(it, types, Titles.regions(file)) }
        if (url == null) { miss(key).createNewFile(); return null }
        return fetch(URL(url), key, max)
    }

    /** Retire les marges transparentes, pour que tous les supports aient la même taille à l'écran. */
    private fun trim(b: Bitmap): Bitmap {
        if (!b.hasAlpha()) return b
        val w = b.width; val h = b.height
        val px = IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }
        var l = w; var t = h; var r = -1; var bt = -1
        for (y in 0 until h) for (x in 0 until w) if (px[y * w + x] ushr 24 > 24) {
            if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; bt = y
        }
        return if (r <= l || bt <= t || (r - l + 1 == w && bt - t + 1 == h)) b else Bitmap.createBitmap(b, l, t, r - l + 1, bt - t + 1)
    }

    /** Oublie ce qui a été trouvé pour un jeu (après une correction de son titre). */
    fun recheck(gameKey: String) {
        listOf(gameKey, mediaKey(gameKey)).forEach { thumb(it).delete(); miss(it).delete(); forget(it) }
    }

    /** Image personnelle seule (image d'une console, par exemple), sans recherche en ligne. */
    fun requestCustom(key: String) {
        if (key in images || !pending.add(key)) return
        scope.launch(Dispatchers.IO) {
            val bmp = try { custom(key).takeIf { it.exists() }?.let { f -> decode(maxFor(key)) { f.inputStream() } } } catch (_: Exception) { null }
            withContext(Dispatchers.Main) { if (bmp != null) images[key] = bmp.asImageBitmap() else failed.add(key) }
        }
    }

    /** Jeux sans jaquette : on ne réessaie pas à chaque affichage. */
    private val failed = HashSet<String>()

    private suspend fun load(g: Game): Bitmap? {
        custom(g.key).takeIf { it.exists() }?.let { f -> return decode { f.inputStream() } }
        g.rom?.cover?.let { u -> decode { ctx.contentResolver.openInputStream(u) }?.let { return it } }
        val t = thumb(g.key)
        if (t.exists()) return decode { t.inputStream() }
        if (!download || g.rom == null || miss(g.key).exists()) return null
        return net.withPermit {
            // Titre corrigé à la main : la fiche choisie passe avant le nom du fichier.
            if (g.sys.thumbs.isNotEmpty() && titleFix(g.key) == null) {
                val name = g.rom.fileName.substringBeforeLast('.').replace(Regex("[&*/:`<>?\\\\|\"]"), "_")
                fetch(URL("https://raw.githubusercontent.com/libretro-thumbnails/${g.sys.thumbs}/master/Named_Boxarts/${Uri.encode(name)}.png"), g.key, 360)?.let { return@withPermit it }
                if (!miss(g.key).exists()) return@withPermit null // réseau absent : on réessaiera
            }
            if (!db.ready) return@withPermit null
            miss(g.key).delete()
            fetchKnown(g, MediaDb.BOX_TYPES, g.key, 360)
        }
    }

    private fun fetch(url: URL, key: String, max: Int): Bitmap? {
        val out = thumb(key)
        val c = url.openConnection() as HttpURLConnection
        return try {
            c.connectTimeout = 8000; c.readTimeout = 15000
            when (c.responseCode) {
                200 -> {
                    val tmp = File(out.path + ".part")
                    c.inputStream.use { i -> tmp.outputStream().use { i.copyTo(it) } }
                    tmp.renameTo(out)
                    decode(max) { out.inputStream() }
                }
                404 -> { miss(key).createNewFile(); null }
                else -> null
            }
        } catch (_: Exception) {
            null
        } finally {
            c.disconnect()
        }
    }

    /**
     * Décode une image réduite à environ [max] pixels de large.
     * (Le premier passage ne lit que les dimensions : decodeStream y renvoie toujours null.)
     */
    fun decode(max: Int = 360, open: () -> InputStream?): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val stream = open() ?: return null
        stream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= max) sample *= 2
        return open()?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
    }

    /** Taille de décodage selon l'usage : fonds d'écran en grand, le reste en vignette. */
    private fun maxFor(key: String) = if (key.startsWith("bg:")) 1600 else if (key.startsWith("logo:")) 600 else if (key.startsWith("media:")) MEDIA_PX else 360

    fun setCustom(key: String, uri: Uri) {
        scope.launch(Dispatchers.IO) {
            try {
                ctx.contentResolver.openInputStream(uri)?.use { i -> custom(key).outputStream().use { i.copyTo(it) } }
            } catch (_: Exception) {
            }
            withContext(Dispatchers.Main) { forget(key) }
        }
    }

    /** Enregistre une image déjà recadrée. */
    fun saveBitmap(key: String, bmp: Bitmap) {
        scope.launch(Dispatchers.IO) {
            try {
                custom(key).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } catch (_: Exception) {
            }
            withContext(Dispatchers.Main) { forget(key) }
        }
    }

    /** Images et GIF de l'accueil : copiés tels quels (pour garder l'animation). */
    val homeDir = File(ctx.filesDir, "home").apply { mkdirs() }

    fun copyHomeImage(uri: Uri, onDone: (String?) -> Unit) {
        scope.launch(Dispatchers.IO) {
            val name = "img" + System.currentTimeMillis()
            val ok = try {
                ctx.contentResolver.openInputStream(uri)?.use { i -> File(homeDir, name).outputStream().use { i.copyTo(it) } } != null
            } catch (_: Exception) {
                false
            }
            withContext(Dispatchers.Main) { onDone(if (ok) name else null) }
        }
    }

    fun removeCustom(key: String) {
        custom(key).delete(); forget(key)
    }

    private fun forget(key: String) {
        // La jaquette personnelle décide aussi de l'image du support.
        for (k in listOf(key, mediaKey(key))) { images.remove(k); pending.remove(k); failed.remove(k) }
        version++
    }

    /** Réessaie de télécharger les jaquettes introuvables (après un renommage de fichiers, par exemple). */
    fun retryMissing() {
        thumbDir.listFiles { f -> f.name.endsWith(".miss") }?.forEach { it.delete() }
        pending.removeAll(failed); failed.clear(); version++
    }

    fun loadBackground(uri: Uri?, onDone: (ImageBitmap?) -> Unit) {
        val f = File(ctx.filesDir, "background")
        scope.launch(Dispatchers.IO) {
            try {
                if (uri != null) ctx.contentResolver.openInputStream(uri)?.use { i -> f.outputStream().use { i.copyTo(it) } }
            } catch (_: Exception) {
            }
            val bmp = if (f.exists()) {
                val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.path, b)
                var s = 1
                while (b.outWidth / (s * 2) >= 1600) s *= 2
                BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
            } else null
            withContext(Dispatchers.Main) { onDone(bmp?.asImageBitmap()) }
        }
    }

    companion object {
        private const val MEDIA_PX = 480
        fun mediaKey(gameKey: String) = "media:$gameKey"
    }
}
