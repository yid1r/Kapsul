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
 * puis jaquette téléchargée depuis libretro-thumbnails (nom de fichier No-Intro).
 */
class Covers(private val ctx: Context, private val scope: CoroutineScope) {
    val images = mutableStateMapOf<String, ImageBitmap>()
    var version by mutableIntStateOf(0)
    var download = true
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
        if (!download || g.sys.thumbs.isEmpty() || g.rom == null || miss(g.key).exists()) return null
        return net.withPermit { fetch(g, t) }
    }

    private fun fetch(g: Game, out: File): Bitmap? {
        val name = g.rom!!.fileName.substringBeforeLast('.').replace(Regex("[&*/:`<>?\\\\|\"]"), "_")
        val url = URL("https://raw.githubusercontent.com/libretro-thumbnails/${g.sys.thumbs}/master/Named_Boxarts/${Uri.encode(name)}.png")
        val c = url.openConnection() as HttpURLConnection
        return try {
            c.connectTimeout = 8000; c.readTimeout = 15000
            when (c.responseCode) {
                200 -> {
                    val tmp = File(out.path + ".part")
                    c.inputStream.use { i -> tmp.outputStream().use { i.copyTo(it) } }
                    tmp.renameTo(out)
                    decode { out.inputStream() }
                }
                404 -> { miss(g.key).createNewFile(); null }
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
    private fun maxFor(key: String) = if (key.startsWith("bg:")) 1600 else if (key.startsWith("logo:")) 600 else 360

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
        images.remove(key); pending.remove(key); failed.remove(key); version++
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
}
