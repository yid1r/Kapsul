package com.kapsul.launcher

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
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

    fun emulatorLabel(ctx: Context, sys: GameSystem): String? {
        val pkg = sys.emulators.firstOrNull { installed(ctx, it) } ?: return null
        return try {
            val pm = ctx.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (_: Exception) {
            pkg
        }
    }

    /** Ouvre la ROM avec le premier émulateur installé, sinon laisse Android proposer les applis capables de l'ouvrir. */
    fun launchRom(ctx: Context, sys: GameSystem, rom: Rom): Boolean {
        val base = Intent(Intent.ACTION_VIEW)
            .setDataAndType(rom.uri, "application/octet-stream")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        for (pkg in sys.emulators) {
            if (!installed(ctx, pkg)) continue
            try {
                ctx.startActivity(Intent(base).setPackage(pkg)); return true
            } catch (_: ActivityNotFoundException) {
            }
        }
        return try {
            ctx.startActivity(Intent.createChooser(base, "Ouvrir ${rom.title} avec").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
        } catch (_: Exception) {
            false
        }
    }

    fun scanRoms(ctx: Context, tree: Uri, exts: Set<String>): List<Rom> {
        val root = DocumentFile.fromTreeUri(ctx, tree) ?: return emptyList()
        val out = mutableListOf<Rom>()
        fun walk(dir: DocumentFile, depth: Int) {
            for (f in dir.listFiles()) {
                if (f.isDirectory) {
                    if (depth < 2) walk(f, depth + 1)
                    continue
                }
                val n = f.name ?: continue
                if (n.substringAfterLast('.', "").lowercase() in exts) out += Rom(cleanTitle(n), n, f.uri)
            }
        }
        return try {
            walk(root, 0); out.sortedBy { it.title.lowercase() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** « Sonic Rush (Europe) [b].nds » devient « Sonic Rush ». */
    fun cleanTitle(name: String): String = name.substringBeforeLast('.')
        .replace(Regex("\\s*[(\\[][^)\\]]*[)\\]]"), "")
        .replace('_', ' ')
        .trim()
        .ifEmpty { name }
}
