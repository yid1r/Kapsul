package com.kapsul.launcher

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.documentfile.provider.DocumentFile

object Repo {
    fun loadApps(ctx: Context): List<AppEntry> {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != ctx.packageName }
            .map { ri ->
                val ai = ri.activityInfo.applicationInfo
                @Suppress("DEPRECATION")
                val game = ai.category == ApplicationInfo.CATEGORY_GAME || (ai.flags and ApplicationInfo.FLAG_IS_GAME) != 0
                AppEntry(ri.loadLabel(pm).toString(), ri.activityInfo.packageName, ri.activityInfo.name, game)
            }
            .distinctBy { it.pkg + "/" + it.activity }
            .sortedBy { it.label.lowercase() }
    }

    fun loadIcon(ctx: Context, app: AppEntry) {
        try {
            val d = ctx.packageManager.getActivityIcon(ComponentName(app.pkg, app.activity))
            app.icon = d.toBitmap(144, 144).asImageBitmap()
        } catch (_: Exception) {
        }
    }

    fun launchApp(ctx: Context, app: AppEntry): Boolean = start(
        ctx,
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(app.pkg, app.activity))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
    )

    fun start(ctx: Context, intent: Intent): Boolean = try {
        ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_: Exception) {
        false
    }

    fun installed(ctx: Context, pkg: String): Boolean = try {
        ctx.packageManager.getPackageInfo(pkg, 0); true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    fun appLabel(ctx: Context, pkg: String): String = try {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (_: Exception) {
        pkg
    }

    fun retroArch(ctx: Context): String? = RETROARCH.firstOrNull { installed(ctx, it) }

    /** Émulateurs autonomes connus et installés pour cette plateforme. */
    fun standalone(ctx: Context, sys: GameSystem): List<String> = sys.emulators.filter { it !in RETROARCH && installed(ctx, it) }

    /**
     * Choix enregistré pour une plateforme : « ra:<cœur> » (RetroArch), « pkg:<paquet> » (une appli),
     * « ask » (Android demande à chaque fois), ou null (automatique : émulateur connu, puis RetroArch, puis choix).
     */
    fun resolve(ctx: Context, sys: GameSystem, choice: String?): String? = when {
        choice != null && choice != "auto" -> choice
        else -> standalone(ctx, sys).firstOrNull()?.let { "pkg:$it" }
            ?: sys.cores.firstOrNull()?.takeIf { retroArch(ctx) != null }?.let { "ra:${it.first}" }
    }

    fun emulatorLabel(ctx: Context, sys: GameSystem, choice: String?): String? {
        val r = resolve(ctx, sys, choice) ?: return null
        return when {
            r == "ask" -> "Choix à chaque lancement"
            r.startsWith("ra:") -> {
                val core = r.removePrefix("ra:")
                "RetroArch · " + (sys.cores.firstOrNull { it.first == core }?.second ?: core)
            }
            else -> appLabel(ctx, r.removePrefix("pkg:"))
        }
    }

    sealed interface Launch {
        data object Ok : Launch
        data class Failed(val message: String) : Launch
    }

    /**
     * RetroArch ne lit pas les adresses content:// : il lui faut le chemin du fichier.
     * On le déduit de l'identifiant du document (« primary:ROMs/gba/jeu.gba » ou « 1234-ABCD:… » pour une carte SD).
     */
    fun filePath(uri: Uri): String? {
        val id = try {
            DocumentsContract.getDocumentId(uri)
        } catch (_: Exception) {
            return null
        }
        if (uri.authority != "com.android.externalstorage.documents") return null
        val volume = id.substringBefore(':', "")
        val rel = id.substringAfter(':', "")
        if (volume.isEmpty()) return null
        val root = if (volume.equals("primary", true)) Environment.getExternalStorageDirectory().path else "/storage/$volume"
        return if (rel.isEmpty()) root else "$root/$rel"
    }

    private fun launchRetroArch(ctx: Context, pkg: String, core: String, rom: Rom): Launch {
        val path = filePath(rom.uri)
            ?: return Launch.Failed("RetroArch a besoin d'un dossier sur la mémoire interne ou la carte SD")
        val pm = ctx.packageManager
        val apk = try {
            pm.getApplicationInfo(pkg, 0).sourceDir
        } catch (_: Exception) {
            return Launch.Failed("RetroArch n'est pas installé")
        }
        val sdcard = Environment.getExternalStorageDirectory().path
        val external = "$sdcard/Android/data/$pkg/files"
        val intent = Intent(Intent.ACTION_MAIN)
            .setClassName(pkg, "com.retroarch.browser.retroactivity.RetroActivityFuture")
            .putExtra("ROM", path)
            .putExtra("LIBRETRO", "/data/data/$pkg/cores/${core}_libretro_android.so")
            .putExtra("CONFIGFILE", "$external/retroarch.cfg")
            .putExtra("IME", Settings.Secure.getString(ctx.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD))
            .putExtra("DATADIR", "/data/data/$pkg")
            .putExtra("APK", apk)
            .putExtra("SDCARD", sdcard)
            .putExtra("EXTERNAL", external)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        return try {
            ctx.startActivity(intent); Launch.Ok
        } catch (_: Exception) {
            Launch.Failed("RetroArch n'a pas pu être lancé")
        }
    }

    /** Ouvre la ROM avec l'émulateur choisi pour la plateforme ; à défaut, Android propose les applis capables de l'ouvrir. */
    fun launchRom(ctx: Context, sys: GameSystem, rom: Rom, choice: String?): Launch {
        val r = resolve(ctx, sys, choice)
        if (r != null && r.startsWith("ra:")) {
            val ra = retroArch(ctx) ?: return Launch.Failed("RetroArch n'est pas installé")
            return launchRetroArch(ctx, ra, r.removePrefix("ra:"), rom)
        }
        val base = Intent(Intent.ACTION_VIEW)
            .setDataAndType(rom.uri, "application/octet-stream")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        if (r != null && r.startsWith("pkg:")) {
            try {
                ctx.startActivity(Intent(base).setPackage(r.removePrefix("pkg:"))); return Launch.Ok
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        return try {
            ctx.startActivity(Intent.createChooser(base, "Ouvrir ${rom.title} avec").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); Launch.Ok
        } catch (_: Exception) {
            Launch.Failed("Aucun émulateur installé ne peut ouvrir ce jeu")
        }
    }

    private val IMAGE_EXT = setOf("png", "jpg", "jpeg", "webp")

    fun scanRoms(ctx: Context, tree: Uri, exts: Set<String>): List<Rom> {
        val root = DocumentFile.fromTreeUri(ctx, tree) ?: return emptyList()
        val found = mutableListOf<Pair<String, DocumentFile>>()
        val images = HashMap<String, Uri>()
        fun walk(dir: DocumentFile, depth: Int) {
            for (f in dir.listFiles()) {
                if (f.isDirectory) {
                    if (depth < 2) walk(f, depth + 1)
                    continue
                }
                val n = f.name ?: continue
                val ext = n.substringAfterLast('.', "").lowercase()
                when (ext) {
                    in exts -> found += n to f
                    in IMAGE_EXT -> images.putIfAbsent(n.substringBeforeLast('.').lowercase(), f.uri)
                }
            }
        }
        return try {
            walk(root, 0)
            found.map { (n, f) -> Rom(cleanTitle(n), n, f.uri, images[n.substringBeforeLast('.').lowercase()]) }
                .sortedBy { it.title.lowercase() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Chemin lisible d'un dossier choisi (« ROMs/gba »), pour l'afficher. */
    fun folderLabel(uri: Uri): String = try {
        DocumentsContract.getTreeDocumentId(uri).substringAfter(':').ifEmpty { "racine" }
    } catch (_: Exception) {
        uri.lastPathSegment ?: "?"
    }

    /** « Sonic Rush (Europe) [b].nds » devient « Sonic Rush ». */
    fun cleanTitle(name: String): String = name.substringBeforeLast('.')
        .replace(Regex("\\s*[(\\[][^)\\]]*[)\\]]"), "")
        .replace('_', ' ')
        .trim()
        .ifEmpty { name }
}

fun Repo.fileName(ctx: android.content.Context, uri: android.net.Uri): String = try {
    ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    } ?: uri.lastPathSegment ?: "Fichier"
} catch (_: Exception) {
    uri.lastPathSegment ?: "Fichier"
}
