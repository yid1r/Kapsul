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
        data object NeedEmulator : Launch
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

    /**
     * Façon d'ouvrir un jeu dans les émulateurs connus (comme le font les autres frontends) :
     * activité à viser, et le jeu passé en donnée (adresse content://) et / ou en extra (adresse ou chemin du fichier).
     */
    private class Recipe(val activity: String? = null, val view: Boolean = true, val uriExtra: String? = null, val pathExtra: String? = null)

    private val RECIPES = mapOf(
        "com.dsemu.drastic" to Recipe(".DraSticActivity", view = false, pathExtra = "GAMEPATH"),
        "me.magnum.melonds" to Recipe(".ui.emulator.EmulatorActivity", view = false, uriExtra = "uri", pathExtra = "PATH"),
        "me.magnum.melonds.nightly" to Recipe("me.magnum.melonds.ui.emulator.EmulatorActivity", view = false, uriExtra = "uri", pathExtra = "PATH"),
        "org.ppsspp.ppsspp" to Recipe(".PpssppActivity"),
        "org.ppsspp.ppssppgold" to Recipe("org.ppsspp.ppsspp.PpssppActivity"),
        "org.dolphinemu.dolphinemu" to Recipe(".ui.main.MainActivity", uriExtra = "AutoStartFile"),
        "com.github.stenzek.duckstation" to Recipe(".EmulationActivity", uriExtra = "bootPath"),
        "xyz.aethersx2.android" to Recipe(".EmulationActivity", uriExtra = "bootPath"),
        "org.citra.citra_emu" to Recipe(".activities.EmulationActivity"),
        "org.azahar_emu.azahar" to Recipe("org.citra.citra_emu.activities.EmulationActivity"),
        "io.github.lime3ds.android" to Recipe(".activities.EmulationActivity"),
        "com.flycast.emulator" to Recipe(".MainActivity"),
        "org.mupen64plusae.v3.fzurita" to Recipe("paulscode.android.mupen64plusae.SplashActivity"),
        "org.uoyabause.uoyabause" to Recipe("org.uoyabause.android.Yabause", uriExtra = "org.uoyabause.android.FileNameEx"),
    )

    /** Façons de passer le jeu à l'émulateur, à essayer quand l'automatique ouvre l'émulateur sans le jeu. */
    val LAUNCH_MODES = listOf(
        "auto" to "Automatique (recommandé)",
        "uri" to "Envoyer le fichier (comme « Ouvrir avec »)",
        "file" to "Chemin du fichier (file://)",
        "extras" to "Chemin passé à l'émulateur (ROM, PATH, GAMEPATH…)",
        "ask" to "Choisir l'appli à chaque lancement",
    )

    private fun launchWith(ctx: Context, pkg: String, rom: Rom, mode: String): Launch {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        val path = filePath(rom.uri)
        val needPath = Launch.Failed("Ce mode a besoin d'un dossier de jeux sur la mémoire interne ou la carte SD")
        val tries: List<Intent> = when (mode) {
            "uri" -> listOf(
                Intent(Intent.ACTION_VIEW).setDataAndType(rom.uri, "application/octet-stream").setPackage(pkg).addFlags(flags),
                Intent(Intent.ACTION_VIEW).setDataAndType(rom.uri, "*/*").setPackage(pkg).addFlags(flags),
            )
            "file" -> {
                path ?: return needPath
                val u = Uri.fromFile(java.io.File(path))
                listOf(
                    Intent(Intent.ACTION_VIEW).setDataAndType(u, "application/octet-stream").setPackage(pkg).addFlags(flags),
                    Intent(Intent.ACTION_VIEW).setDataAndType(u, "*/*").setPackage(pkg).addFlags(flags),
                )
            }
            "extras" -> {
                path ?: return needPath
                val open = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return Launch.Failed("${appLabel(ctx, pkg)} n'a pas pu être ouvert")
                listOf(open.addFlags(flags).apply {
                    clipData = android.content.ClipData.newRawUri(rom.title, rom.uri)
                    for (k in listOf("ROM", "PATH", "GAMEPATH", "path", "rom", "bootPath", "AutoStartFile", "SelectedGame")) putExtra(k, path)
                    putExtra("uri", rom.uri.toString())
                })
            }
            else -> listOf(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(rom.uri, "application/octet-stream").addFlags(flags), "Ouvrir ${rom.title} avec"))
        }
        return if (tries.any { tryStart(ctx, it) }) Launch.Ok else Launch.Failed("${appLabel(ctx, pkg)} n'accepte pas ce mode : essayez-en un autre")
    }

    /** Réglages Android de l'émulateur (accès aux fichiers) : beaucoup d'émulateurs ne lisent un jeu qu'avec cet accès. */
    fun openFileAccess(ctx: Context, pkg: String): Boolean {
        val all = if (android.os.Build.VERSION.SDK_INT >= 30)
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$pkg")) else null
        return (all != null && start(ctx, all)) || start(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))
    }

    private fun tryStart(ctx: Context, i: Intent): Boolean = try {
        ctx.startActivity(i); true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    /** Ouvre la ROM dans l'appli [pkg] ; en dernier recours, ouvre l'appli seule (jamais une liste d'applis au hasard). */
    private fun launchInApp(ctx: Context, pkg: String, rom: Rom): Launch {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        val path = filePath(rom.uri)
        val r = RECIPES[pkg]
        fun base(view: Boolean) = Intent(if (view) Intent.ACTION_VIEW else Intent.ACTION_MAIN).addFlags(flags).apply {
            if (view) setDataAndType(rom.uri, "application/octet-stream")
            clipData = android.content.ClipData.newRawUri(rom.title, rom.uri)
            if (r?.uriExtra != null) putExtra(r.uriExtra, rom.uri.toString())
            if (r?.pathExtra != null && path != null) putExtra(r.pathExtra, path)
        }
        val tries = buildList {
            if (r?.activity != null && (r.pathExtra == null || path != null || r.uriExtra != null)) {
                val cls = if (r.activity.startsWith(".")) pkg + r.activity else r.activity
                add(base(r.view).setClassName(pkg, cls))
            }
            add(base(true).setPackage(pkg))
            add(Intent(Intent.ACTION_VIEW).setDataAndType(rom.uri, "*/*").addFlags(flags).setPackage(pkg))
        }
        if (tries.any { tryStart(ctx, it) }) return Launch.Ok
        val open = ctx.packageManager.getLaunchIntentForPackage(pkg)
        if (open != null && tryStart(ctx, open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)))
            return Launch.Failed("${appLabel(ctx, pkg)} ne sait pas ouvrir un jeu directement : choisissez-le dans l'émulateur")
        return Launch.Failed("${appLabel(ctx, pkg)} n'a pas pu être ouvert")
    }

    /** Ouvre la ROM avec l'émulateur choisi pour la plateforme. [Launch.NeedEmulator] : aucun émulateur trouvé, il faut en choisir un. */
    fun launchRom(ctx: Context, sys: GameSystem, rom: Rom, choice: String?, mode: String = "auto"): Launch {
        val r = resolve(ctx, sys, choice) ?: return Launch.NeedEmulator
        if (r.startsWith("ra:")) {
            val ra = retroArch(ctx) ?: return Launch.Failed("RetroArch n'est pas installé")
            return launchRetroArch(ctx, ra, r.removePrefix("ra:"), rom)
        }
        if (r.startsWith("pkg:")) {
            val pkg = r.removePrefix("pkg:")
            if (!installed(ctx, pkg)) return Launch.NeedEmulator
            return if (mode == "auto") launchInApp(ctx, pkg, rom) else launchWith(ctx, pkg, rom, mode)
        }
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(rom.uri, "application/octet-stream")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (tryStart(ctx, Intent.createChooser(view, "Ouvrir ${rom.title} avec").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))) Launch.Ok
        else Launch.Failed("Aucune appli ne peut ouvrir ce jeu")
    }

    private val IMAGE_EXT = setOf("png", "jpg", "jpeg", "webp")

    private val SKIP_EXT = setOf("txt", "nfo", "xml", "dat", "srm", "sav", "state", "cfg", "ini", "json", "db", "pdf", "md", "log", "mp3", "ogg", "wav", "mp4", "")

    /** Jeux du dossier, ou null si le dossier ne peut pas être lu (accès perdu, carte SD retirée). */
    fun scanRoms(ctx: Context, tree: Uri, exts: Set<String>): List<Rom>? {
        val root = runCatching { DocumentFile.fromTreeUri(ctx, tree) }.getOrNull()?.takeIf { runCatching { it.canRead() }.getOrDefault(false) } ?: return null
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
                when {
                    ext in IMAGE_EXT -> images.putIfAbsent(n.substringBeforeLast('.').lowercase(), f.uri)
                    ext in exts -> found += n to f
                    // Aucune extension donnée (plateforme personnalisée) : tous les fichiers sauf textes et sauvegardes.
                    exts.isEmpty() && !n.startsWith(".") && ext !in SKIP_EXT -> found += n to f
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
