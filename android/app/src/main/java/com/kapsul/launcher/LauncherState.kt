package com.kapsul.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Normalizer

const val HOME_COLS = 6
const val APP_COLS = 8

/** Tout l'état du launcher, piloté par [input] (manette, clavier) ou par le toucher. */
class LauncherState(
    private val ctx: Context,
    private val scope: CoroutineScope,
    private val pickFolder: (String) -> Unit,
) {
    private val prefs = ctx.getSharedPreferences("kapsul", Context.MODE_PRIVATE)

    var section by mutableStateOf(Section.EMU)
    var apps by mutableStateOf<List<AppEntry>>(emptyList())
    var pinned by mutableStateOf(prefs.getString("pinned", "")!!.split('\n').filter { it.isNotEmpty() })
    val roms = mutableStateMapOf<String, List<Rom>>()
    val scanning = mutableStateMapOf<String, Boolean>()
    val emuLabels = mutableStateMapOf<String, String?>()

    var sys by mutableIntStateOf(0)
    var openSys by mutableStateOf<GameSystem?>(null)
    var game by mutableIntStateOf(0)
    var homeSel by mutableIntStateOf(0)
    var appSel by mutableIntStateOf(0)
    var query by mutableStateOf("")
    var searchFocused by mutableStateOf(false)
    var searchRequest by mutableIntStateOf(0)
    var blurRequest by mutableIntStateOf(0)

    var settingsOpen by mutableStateOf(false)
    var setSel by mutableIntStateOf(0)
    var buttons by mutableStateOf(prefs.getString("buttons", "xbox")!!)
    var confirmRight by mutableStateOf(prefs.getBoolean("confirm_right", false))
    var toast by mutableStateOf<String?>(null)

    fun load() {
        loadedAt = System.currentTimeMillis()
        scope.launch {
            val list = withContext(Dispatchers.IO) { Repo.loadApps(ctx) }
            apps = list
            withContext(Dispatchers.IO) {
                refreshLabels()
                list.forEach { Repo.loadIcon(ctx, it) }
            }
        }
    }

    fun loadAll() {
        load()
        SYSTEMS.forEach { s -> folder(s.id)?.let { scan(s, it) } }
    }

    private fun refreshLabels() = SYSTEMS.forEach { emuLabels[it.id] = Repo.emulatorLabel(ctx, it, core(it)) }

    /** Cœur RetroArch choisi pour une console, ou null si elle n'en utilise pas. */
    fun core(s: GameSystem): String? {
        if (s.cores.isEmpty()) return null
        val saved = prefs.getString("core_${s.id}", null)
        return s.cores.firstOrNull { it.first == saved }?.first ?: s.cores.first().first
    }

    private fun cycleCore(s: GameSystem, d: Int) {
        val i = s.cores.indexOfFirst { it.first == core(s) }
        val next = s.cores[(i + d + s.cores.size) % s.cores.size].first
        prefs.edit().putString("core_${s.id}", next).apply()
        coreVersion++
        scope.launch(Dispatchers.IO) { refreshLabels() }
    }

    var coreVersion by mutableIntStateOf(0)

    private var loadedAt = 0L

    /** Recharge la liste des applis au retour sur Kapsul (appli installée ou désinstallée entre-temps). */
    fun refreshIfStale() {
        val now = System.currentTimeMillis()
        if (now - loadedAt > 30_000) { loadedAt = now; if (apps.isNotEmpty()) load() }
    }

    // ---------- Données ----------
    fun folder(id: String): Uri? = prefs.getString("folder_$id", null)?.let(Uri::parse)

    fun setFolder(id: String, uri: Uri) {
        prefs.edit().putString("folder_$id", uri.toString()).apply()
        SYSTEMS.firstOrNull { it.id == id }?.let { scan(it, uri) }
    }

    private fun scan(s: GameSystem, uri: Uri) {
        scanning[s.id] = true
        scope.launch {
            roms[s.id] = withContext(Dispatchers.IO) { Repo.scanRoms(ctx, uri, s.extensions) }
            scanning[s.id] = false
        }
    }

    fun rescan() {
        loadAll()
        toast = "Analyse des dossiers de jeux…"
    }

    val androidGames get() = apps.filter { it.isGame }
    fun count(s: GameSystem) = if (s.id == ANDROID_ID) androidGames.size else roms[s.id]?.size

    fun homeItems(): List<HomeItem> {
        val pinnedApps = pinned.mapNotNull { key -> apps.firstOrNull { it.pkg + "/" + it.activity == key } }
        return pinnedApps.map { HomeItem.App(it) } + listOf(
            HomeItem.Action("Réglages Android", Settings.ACTION_SETTINGS),
            HomeItem.Action("Wi‑Fi", Settings.ACTION_WIFI_SETTINGS),
            HomeItem.Action("Bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS),
            HomeItem.Action("Launcher par défaut", Settings.ACTION_HOME_SETTINGS),
        )
    }

    fun filteredApps(): List<AppEntry> {
        val q = norm(query.trim())
        return if (q.isEmpty()) apps else apps.filter { norm(it.label).contains(q) }
    }

    private fun norm(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()

    fun togglePin(app: AppEntry) {
        val key = app.pkg + "/" + app.activity
        pinned = if (key in pinned) pinned - key else pinned + key
        prefs.edit().putString("pinned", pinned.joinToString("\n")).apply()
        toast = if (key in pinned) "${app.label} ajouté à l'accueil" else "${app.label} retiré de l'accueil"
    }

    fun tint(): Long = when (section) {
        Section.EMU -> (openSys ?: SYSTEMS[sys]).color
        Section.APPS -> 0xFF2E5C9A
        Section.HOME -> 0xFF5B6B80
    }

    // ---------- Actions ----------
    private fun launchApp(app: AppEntry) {
        if (!Repo.launchApp(ctx, app)) toast = "Impossible d'ouvrir ${app.label}"
    }

    private fun openSystem(s: GameSystem) {
        if (s.id != ANDROID_ID && folder(s.id) == null) {
            toast = "Choisissez le dossier des jeux ${s.short}"
            pickFolder(s.id); return
        }
        openSys = s; game = 0
    }

    fun launchGame(i: Int) {
        val s = openSys ?: return
        if (s.id == ANDROID_ID) {
            androidGames.getOrNull(i)?.let(::launchApp); return
        }
        val rom = roms[s.id]?.getOrNull(i) ?: return
        val r = Repo.launchRom(ctx, s, rom, core(s))
        if (r is Repo.Launch.Failed) toast = r.message
    }

    fun openHomeItem(item: HomeItem) {
        when (item) {
            is HomeItem.App -> launchApp(item.app)
            is HomeItem.Action -> if (!Repo.start(ctx, Intent(item.action))) toast = "Réglage indisponible sur cet appareil"
        }
    }

    fun goHome() {
        settingsOpen = false; openSys = null; section = Section.HOME; homeSel = 0
        blurRequest++
    }

    // ---------- Paramètres ----------
    data class Row(val label: String, val value: () -> String?, val change: (Int) -> Unit)

    val settingsRows = listOf(
        Row("Style des boutons", { mapOf("xbox" to "Xbox", "nintendo" to "Nintendo", "ps" to "PlayStation")[buttons] }) { d ->
            val o = listOf("xbox", "nintendo", "ps")
            buttons = o[(o.indexOf(buttons) + d + o.size) % o.size]
            prefs.edit().putString("buttons", buttons).apply()
        },
        Row("Valider avec", { if (confirmRight) "Bouton de droite" else "Bouton du bas" }) {
            confirmRight = !confirmRight
            prefs.edit().putBoolean("confirm_right", confirmRight).apply()
        },
        *SYSTEMS.filter { it.cores.isNotEmpty() }.map { s ->
            Row("Cœur RetroArch ${s.short}", { coreVersion; s.cores.first { it.first == core(s) }.second }) { d -> cycleCore(s, d) }
        }.toTypedArray(),
        Row("Rescanner les jeux et les applis", { null }) { rescan() },
        Row("Définir Kapsul comme launcher", { null }) { Repo.start(ctx, Intent(Settings.ACTION_HOME_SETTINGS)) },
        Row("Réglages Android", { null }) { Repo.start(ctx, Intent(Settings.ACTION_SETTINGS)) },
        Row("Version", { "0.1.1" }) { },
    )

    private fun settingsInput(a: Act) {
        when (a) {
            Act.UP -> setSel = (setSel - 1).coerceAtLeast(0)
            Act.DOWN -> setSel = (setSel + 1).coerceAtMost(settingsRows.lastIndex)
            Act.LEFT -> settingsRows[setSel].change(-1)
            Act.RIGHT, Act.A -> settingsRows[setSel].change(1)
            Act.B, Act.START -> settingsOpen = false
            else -> {}
        }
    }

    // ---------- Entrées ----------
    fun input(a: Act) {
        if (settingsOpen) return settingsInput(a)
        when (a) {
            Act.START -> { settingsOpen = true; return }
            Act.L -> return cycle(-1)
            Act.R -> return cycle(1)
            else -> {}
        }
        when (section) {
            Section.HOME -> {
                val items = homeItems()
                when (a) {
                    Act.LONG, Act.X -> (items.getOrNull(homeSel) as? HomeItem.App)?.let { togglePin(it.app); homeSel = homeSel.coerceAtMost(homeItems().lastIndex) }
                    Act.A -> items.getOrNull(homeSel)?.let(::openHomeItem)
                    else -> homeSel = move(homeSel, a, HOME_COLS, items.size)
                }
            }
            Section.APPS -> {
                val list = filteredApps()
                when (a) {
                    Act.Y -> searchRequest++
                    Act.A -> list.getOrNull(appSel)?.let(::launchApp)
                    Act.LONG, Act.X -> list.getOrNull(appSel)?.let(::togglePin)
                    Act.B -> if (query.isNotEmpty()) { query = ""; appSel = 0 }
                    else -> appSel = move(appSel, a, APP_COLS, list.size)
                }
            }
            Section.EMU -> {
                val open = openSys
                if (open == null) {
                    when (a) {
                        Act.LEFT -> sys = (sys - 1).coerceAtLeast(0)
                        Act.RIGHT -> sys = (sys + 1).coerceAtMost(SYSTEMS.lastIndex)
                        Act.A -> openSystem(SYSTEMS[sys])
                        Act.Y, Act.LONG -> if (SYSTEMS[sys].id != ANDROID_ID) pickFolder(SYSTEMS[sys].id)
                        else -> {}
                    }
                } else {
                    val n = if (open.id == ANDROID_ID) androidGames.size else roms[open.id]?.size ?: 0
                    when (a) {
                        Act.UP -> game = (game - 1).coerceAtLeast(0)
                        Act.DOWN -> game = (game + 1).coerceAtMost((n - 1).coerceAtLeast(0))
                        Act.A -> launchGame(game)
                        Act.B -> openSys = null
                        Act.Y -> if (open.id != ANDROID_ID) pickFolder(open.id)
                        else -> {}
                    }
                }
            }
        }
    }

    private fun move(i: Int, a: Act, cols: Int, n: Int): Int {
        if (n == 0) return 0
        val t = when (a) {
            Act.LEFT -> i - 1
            Act.RIGHT -> i + 1
            Act.UP -> i - cols
            Act.DOWN -> i + cols
            else -> i
        }
        return t.coerceIn(0, n - 1)
    }

    private fun cycle(d: Int) {
        val all = Section.entries
        section = all[(section.ordinal + d + all.size) % all.size]
        blurRequest++
    }
}
