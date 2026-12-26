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
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

const val HOME_COLS = 6
const val APP_COLS = 8

/** Ce que l'activité sait faire pour l'état : ouvrir les sélecteurs de fichiers d'Android. */
interface Pickers {
    fun folder(sysId: String)
    fun image(target: String)
    fun audio()
}

/** Réglages : une ligne de la page Paramètres. */
sealed class SRow(val label: String) {
    class Header(label: String) : SRow(label)
    class Choice(label: String, val get: () -> String, val set: (String) -> Unit, val opts: List<Pair<String, String>>) : SRow(label)
    class Toggle(label: String, val get: () -> Boolean, val set: (Boolean) -> Unit) : SRow(label)
    class Level(label: String, val get: () -> Int, val set: (Int) -> Unit) : SRow(label)
    class Action(label: String, val value: () -> String? = { null }, val run: () -> Unit) : SRow(label)
}

/** Tout l'état du launcher, piloté par [input] (manette, clavier) ou par le toucher (écran 1 ou 2). */
class LauncherState(
    private val ctx: Context,
    private val scope: CoroutineScope,
    private val pickers: Pickers,
) {
    private val prefs = ctx.getSharedPreferences("kapsul", Context.MODE_PRIVATE)
    private fun str(key: String, def: String) = prefs.getString(key, def) ?: def
    private fun put(key: String, v: Any) = prefs.edit().apply {
        when (v) {
            is String -> putString(key, v)
            is Boolean -> putBoolean(key, v)
            is Int -> putInt(key, v)
        }
    }.apply()

    val covers = Covers(ctx, scope)
    val sfx = Sfx()
    val music = Music(ctx)
    var dual: SecondScreen? = null

    // ---------- Données ----------
    var apps by mutableStateOf<List<AppEntry>>(emptyList())
    val roms = mutableStateMapOf<String, List<Rom>>()
    val scanning = mutableStateMapOf<String, Boolean>()
    val emuLabels = mutableStateMapOf<String, String?>()
    var pinned by mutableStateOf(str("pinned", "").split('\n').filter { it.isNotEmpty() })
    var recent by mutableStateOf(str("recent", "").split('\n').filter { it.isNotEmpty() })
    var folders by mutableStateOf(loadFolders())
    var background by mutableStateOf<ImageBitmap?>(null)
    var secondDisplay by mutableStateOf<String?>(null)

    // ---------- Navigation ----------
    var section by mutableStateOf(Section.EMU)
    var tab by mutableStateOf("consoles") // ou "dossiers"
    var shelfSel by mutableIntStateOf(0)
    var open by mutableStateOf<Shelf?>(null)
    var game by mutableIntStateOf(0)
    val xmbSel = mutableStateMapOf<String, Int>()
    var homeSel by mutableIntStateOf(0)
    var appSel by mutableIntStateOf(0)
    var query by mutableStateOf("")
    var searchFocused by mutableStateOf(false)
    var searchRequest by mutableIntStateOf(0)
    var blurRequest by mutableIntStateOf(0)
    var settingsOpen by mutableStateOf(false)
    var setSel by mutableIntStateOf(1)
    var menu by mutableStateOf<Menu?>(null)
    var menuSel by mutableIntStateOf(0)
    var text by mutableStateOf<TextDialog?>(null)
    var textFocused by mutableStateOf(false)
    var textSubmit by mutableIntStateOf(0)
    var toast by mutableStateOf<String?>(null)

    // ---------- Réglages ----------
    var menuMode by mutableStateOf(str("menu_mode", "carousel"))
    var size by mutableStateOf(str("size", "m"))
    var shape by mutableStateOf(str("shape", "rounded"))
    var gamesLayout by mutableStateOf(str("games_layout", "list"))
    var hints by mutableStateOf(prefs.getBoolean("hints", true))
    var cardStyle by mutableStateOf(str("card_style", "color"))
    var accent by mutableStateOf(str("accent", "yellow"))
    var bg by mutableStateOf(str("bg", "tint"))
    var bgAnim by mutableStateOf(prefs.getBoolean("bg_anim", true))
    var download by mutableStateOf(prefs.getBoolean("download", true))
    var sfxLevel by mutableIntStateOf(prefs.getInt("sfx", 5))
    var musicUri by mutableStateOf(prefs.getString("music", null)?.let(Uri::parse))
    var musicLevel by mutableIntStateOf(prefs.getInt("music_level", 4))
    var buttons by mutableStateOf(str("buttons", "xbox"))
    var confirm by mutableStateOf(str("confirm", if (prefs.getBoolean("confirm_right", false)) "right" else "bottom"))
    var screen2 by mutableStateOf(str("screen2", "details"))
    var screen2Method by mutableStateOf(str("screen2_method", "auto"))
    var coreVersion by mutableIntStateOf(0)
    val confirmRight get() = confirm == "right"

    fun load() {
        loadedAt = System.currentTimeMillis()
        covers.download = download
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
        sfx.init()
        load()
        SYSTEMS.forEach { s -> folder(s.id)?.let { scan(s, it) } }
        if (bg == "image") covers.loadBackground(null) { background = it }
        music.set(musicUri, musicLevel)
    }

    private var loadedAt = 0L

    /** Recharge la liste des applis au retour sur Kapsul (appli installée ou désinstallée entre-temps). */
    fun refreshIfStale() {
        val now = System.currentTimeMillis()
        if (now - loadedAt > 30_000 && apps.isNotEmpty()) load()
    }

    private fun refreshLabels() = SYSTEMS.forEach { emuLabels[it.id] = Repo.emulatorLabel(ctx, it, core(it)) }

    fun core(s: GameSystem): String? {
        if (s.cores.isEmpty()) return null
        val saved = prefs.getString("core_${s.id}", null)
        return s.cores.firstOrNull { it.first == saved }?.first ?: s.cores.first().first
    }

    fun folder(id: String): Uri? = prefs.getString("folder_$id", null)?.let(Uri::parse)

    fun setFolder(id: String, uri: Uri) {
        put("folder_$id", uri.toString())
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
        load()
        SYSTEMS.forEach { s -> folder(s.id)?.let { scan(s, it) } }
        toast = "Analyse des dossiers de jeux…"
    }

    // ---------- Jeux ----------
    val androidGames get() = apps.filter { it.isGame }

    private val gameCache = HashMap<String, Pair<Any?, List<Game>>>()

    fun gamesOf(s: GameSystem): List<Game> {
        val src: Any? = if (s.id == ANDROID_ID) apps else roms[s.id]
        gameCache[s.id]?.let { (k, v) -> if (k === src) return v }
        val list = if (s.id == ANDROID_ID) androidGames.map { Game("$ANDROID_ID|${it.pkg}/${it.activity}", s, it.label, it.pkg, null, it) }
        else roms[s.id].orEmpty().map { Game("${s.id}|${it.uri}", s, it.title, it.fileName, it, null) }
        gameCache[s.id] = src to list
        return list
    }

    fun gameByKey(key: String): Game? {
        val sysId = key.substringBefore('|')
        val s = SYSTEMS.firstOrNull { it.id == sysId } ?: return null
        return gamesOf(s).firstOrNull { it.key == key }
    }

    fun gamesOf(shelf: Shelf): List<Game> = when (shelf) {
        is Shelf.Sys -> gamesOf(shelf.sys)
        is Shelf.Folder -> folders.firstOrNull { it.id == shelf.id }?.keys.orEmpty().mapNotNull(::gameByKey)
        Shelf.Recent -> recent.mapNotNull(::gameByKey)
        Shelf.NewFolder -> emptyList()
    }

    fun count(shelf: Shelf): Int? = when (shelf) {
        is Shelf.Sys -> if (shelf.sys.id != ANDROID_ID && folder(shelf.sys.id) == null) null else gamesOf(shelf).size
        Shelf.NewFolder -> null
        else -> gamesOf(shelf).size
    }

    fun shelves(): List<Shelf> = if (tab == "consoles") SYSTEMS.map { Shelf.Sys(it) }
    else listOf<Shelf>(Shelf.Recent) + folders.map { Shelf.Folder(it) } + Shelf.NewFolder

    fun currentShelf(): Shelf = shelves().let { it[shelfSel.coerceIn(0, it.lastIndex)] }

    /** Jeu sélectionné, quel que soit l'écran (liste, mode PSP, accueil). */
    fun selectedGame(): Game? = when {
        section == Section.HOME -> (homeItems().getOrNull(homeSel) as? HomeItem.GameItem)?.game
        section != Section.EMU -> null
        open != null -> gamesOf(open!!).getOrNull(game)
        menuMode == "xmb" -> currentShelf().let { gamesOf(it).getOrNull(xmbSel[it.id] ?: 0) }
        else -> null
    }

    fun isFav(key: String) = folders.firstOrNull { it.id == FAV_ID }?.keys?.contains(key) == true

    // ---------- Dossiers ----------
    private fun loadFolders(): List<GameFolder> {
        val list = try {
            val a = JSONArray(str("folders", "[]"))
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                val k = o.getJSONArray("keys")
                GameFolder(o.getString("id"), o.getString("name"), o.getLong("color"), (0 until k.length()).map { k.getString(it) })
            }
        } catch (_: Exception) {
            emptyList()
        }
        return if (list.any { it.id == FAV_ID }) list else listOf(GameFolder(FAV_ID, "Favoris", 0xFFE3A913, emptyList())) + list
    }

    private fun saveFolders(list: List<GameFolder>) {
        folders = list
        val a = JSONArray()
        list.forEach { f -> a.put(JSONObject().put("id", f.id).put("name", f.name).put("color", f.color).put("keys", JSONArray(f.keys))) }
        put("folders", a.toString())
    }

    private fun editFolder(id: String, f: (GameFolder) -> GameFolder) = saveFolders(folders.map { if (it.id == id) f(it) else it })

    fun toggleIn(folderId: String, key: String) {
        val f = folders.firstOrNull { it.id == folderId } ?: return
        val inside = key in f.keys
        editFolder(folderId) { it.copy(keys = if (inside) it.keys - key else it.keys + key) }
        toast = if (inside) "Retiré de « ${f.name} »" else "Ajouté à « ${f.name} »"
    }

    private fun newFolder(withKey: String?) {
        text = TextDialog("Nom du nouveau dossier", "") { name ->
            val n = name.trim().ifEmpty { "Nouveau dossier" }
            val id = "f" + System.currentTimeMillis()
            saveFolders(folders + GameFolder(id, n, FOLDER_COLORS[folders.size % FOLDER_COLORS.size], listOfNotNull(withKey)))
            toast = "Dossier « $n » créé"
        }
    }

    // ---------- Accueil ----------
    fun homeItems(): List<HomeItem> {
        val resume = recent.firstOrNull()?.let(::gameByKey)?.let { listOf(HomeItem.GameItem(it, resume = true)) }.orEmpty()
        val pins = pinned.mapNotNull { key ->
            if ('|' in key) gameByKey(key)?.let { HomeItem.GameItem(it) }
            else apps.firstOrNull { it.pkg + "/" + it.activity == key }?.let { HomeItem.App(it) }
        }
        return resume + pins + listOf(
            HomeItem.Action("Réglages Android", Settings.ACTION_SETTINGS),
            HomeItem.Action("Wi‑Fi", Settings.ACTION_WIFI_SETTINGS),
            HomeItem.Action("Bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS),
            HomeItem.Action("Launcher par défaut", Settings.ACTION_HOME_SETTINGS),
        )
    }

    fun togglePin(key: String, label: String) {
        pinned = if (key in pinned) pinned - key else pinned + key
        put("pinned", pinned.joinToString("\n"))
        toast = if (key in pinned) "$label ajouté à l'accueil" else "$label retiré de l'accueil"
    }

    fun filteredApps(): List<AppEntry> {
        val q = norm(query.trim())
        return if (q.isEmpty()) apps else apps.filter { norm(it.label).contains(q) }
    }

    private fun norm(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()

    fun tint(): Long = when (section) {
        Section.EMU -> selectedGame()?.sys?.color ?: (open ?: currentShelf()).color
        Section.APPS -> 0xFF2E5C9A
        Section.HOME -> selectedGame()?.sys?.color ?: 0xFF5B6B80
    }

    // ---------- Lancement ----------
    private fun launchApp(app: AppEntry) {
        if (!Repo.launchApp(ctx, app)) toast = "Impossible d'ouvrir ${app.label}"
    }

    fun launch(g: Game) {
        recent = (listOf(g.key) + recent.filter { it != g.key }).take(30)
        put("recent", recent.joinToString("\n"))
        if (g.app != null) return launchApp(g.app)
        val r = Repo.launchRom(ctx, g.sys, g.rom!!, core(g.sys))
        if (r is Repo.Launch.Failed) toast = r.message
    }

    fun openHomeItem(item: HomeItem) {
        when (item) {
            is HomeItem.App -> launchApp(item.app)
            is HomeItem.GameItem -> launch(item.game)
            is HomeItem.Action -> if (!Repo.start(ctx, Intent(item.action))) toast = "Réglage indisponible sur cet appareil"
        }
    }

    private fun activateShelf(s: Shelf) {
        when {
            s == Shelf.NewFolder -> newFolder(null)
            s is Shelf.Sys && s.sys.id != ANDROID_ID && folder(s.sys.id) == null -> {
                toast = "Choisissez le dossier des jeux ${s.sys.short}"
                pickers.folder(s.sys.id)
            }
            else -> { open = s; game = 0 }
        }
    }

    fun goHome() {
        settingsOpen = false; menu = null; text = null; open = null
        section = Section.HOME; homeSel = 0; blurRequest++
    }

    // ---------- Menus (appui long) ----------
    private fun showMenu(title: String, items: List<MenuItem>) {
        if (items.isEmpty()) return
        menu = Menu(title, items); menuSel = 0
    }

    private fun gameMenu(g: Game) {
        val inFolder = (open as? Shelf.Folder)?.folder?.takeIf { it.id != FAV_ID }
        showMenu(g.title, buildList {
            add(MenuItem(if (isFav(g.key)) "Retirer des favoris" else "Ajouter aux favoris") { toggleIn(FAV_ID, g.key) })
            add(MenuItem("Ajouter à un dossier…") {
                showMenu("Ajouter « ${g.title} » à", folders.filter { it.id != FAV_ID }.map { f ->
                    MenuItem((if (g.key in f.keys) "✓ " else "") + f.name) { toggleIn(f.id, g.key) }
                } + MenuItem("Nouveau dossier…") { newFolder(g.key) })
            })
            if (inFolder != null) add(MenuItem("Retirer de « ${inFolder.name} »") { toggleIn(inFolder.id, g.key) })
            add(MenuItem(if (g.key in pinned) "Retirer de l'accueil" else "Épingler à l'accueil") { togglePin(g.key, g.title) })
            if (g.rom != null) {
                add(MenuItem("Changer la jaquette…") { pickers.image("cover:" + g.key) })
                if (covers.hasCustom(g.key)) add(MenuItem("Remettre la jaquette d'origine") { covers.removeCustom(g.key) })
                add(MenuItem("Changer le dossier des jeux ${g.sys.short}") { pickers.folder(g.sys.id) })
            }
        })
    }

    private fun shelfMenu(s: Shelf) {
        when (s) {
            is Shelf.Sys -> if (s.sys.id != ANDROID_ID) showMenu(s.name, listOfNotNull(
                MenuItem(if (folder(s.sys.id) == null) "Choisir le dossier des jeux" else "Changer le dossier des jeux") { pickers.folder(s.sys.id) },
                folder(s.id)?.let { u -> MenuItem("Rescanner « ${Repo.folderLabel(u)} »") { scan(s.sys, u) } },
            ))
            is Shelf.Folder -> showMenu(s.name, buildList {
                add(MenuItem("Renommer") { text = TextDialog("Renommer « ${s.name} »", s.name) { n -> if (n.isNotBlank()) editFolder(s.id) { it.copy(name = n.trim()) } } })
                add(MenuItem("Changer la couleur") { editFolder(s.id) { it.copy(color = FOLDER_COLORS[(FOLDER_COLORS.indexOf(it.color) + 1) % FOLDER_COLORS.size]) } })
                if (s.id != FAV_ID) add(MenuItem("Supprimer le dossier") {
                    saveFolders(folders.filter { it.id != s.id }); shelfSel = (shelfSel - 1).coerceAtLeast(0); open = null
                    toast = "Dossier supprimé (les jeux restent sur la console)"
                })
            })
            Shelf.Recent -> showMenu(s.name, listOf(MenuItem("Effacer l'historique") { recent = emptyList(); put("recent", "") }))
            Shelf.NewFolder -> newFolder(null)
        }
    }

    // ---------- Paramètres ----------
    private fun choice(label: String, key: String, get: () -> String, set: (String) -> Unit, opts: List<Pair<String, String>>, after: () -> Unit = {}) =
        SRow.Choice(label, get, { set(it); put(key, it); after() }, opts)

    private fun toggle(label: String, key: String, get: () -> Boolean, set: (Boolean) -> Unit, after: () -> Unit = {}) =
        SRow.Toggle(label, get, { set(it); put(key, it); after() })

    val settingsRows: List<SRow> = buildList {
        add(SRow.Header("Affichage"))
        add(choice("Menu des émulateurs", "menu_mode", { menuMode }, { menuMode = it; open = null }, listOf("carousel" to "Carrousel", "xmb" to "PSP (XMB)", "grid" to "Grille")))
        add(choice("Taille des éléments", "size", { this@LauncherState.size }, { this@LauncherState.size = it }, listOf("s" to "Petite", "m" to "Moyenne", "l" to "Grande")))
        add(choice("Forme des icônes", "shape", { shape }, { shape = it }, listOf("rounded" to "Arrondie", "square" to "Carrée", "round" to "Ronde")))
        add(choice("Affichage des jeux", "games_layout", { gamesLayout }, { gamesLayout = it }, listOf("list" to "Liste", "covers" to "Jaquettes")))
        add(toggle("Indications des boutons", "hints", { hints }, { hints = it }))
        add(SRow.Header("Thème"))
        add(choice("Style des consoles", "card_style", { cardStyle }, { cardStyle = it }, listOf("color" to "Couleur", "sober" to "Sobre", "outline" to "Contour")))
        add(choice("Couleur de sélection", "accent", { accent }, { accent = it }, listOf("yellow" to "Jaune", "blue" to "Bleu", "pink" to "Rose", "green" to "Vert", "white" to "Blanc")))
        add(choice("Fond d'écran", "bg", { bg }, { bg = it }, listOf("tint" to "Teinte de la console", "night" to "Nuit", "squares" to "Motif carrés", "dots" to "Motif points", "image" to "Image")) {
            if (bg == "image" && background == null) covers.loadBackground(null) { b -> background = b; if (b == null) pickers.image("background") }
        })
        add(toggle("Fond animé", "bg_anim", { bgAnim }, { bgAnim = it }))
        add(SRow.Action("Choisir une image de fond…") { pickers.image("background") })
        add(SRow.Header("Jaquettes"))
        add(toggle("Télécharger les jaquettes", "download", { download }, { download = it; covers.download = it }))
        add(SRow.Action("Réessayer les jaquettes manquantes") { covers.retryMissing(); toast = "Nouvelle recherche des jaquettes" })
        add(SRow.Header("Sons"))
        add(SRow.Level("Effets sonores", { sfxLevel }, { sfxLevel = it; put("sfx", it) }))
        add(SRow.Action("Musique de fond", { musicUri?.let { Repo.fileName(ctx, it) } ?: "Aucune" }) { pickers.audio() })
        add(SRow.Level("Volume de la musique", { musicLevel }, { musicLevel = it; put("music_level", it); music.set(musicUri, it) }))
        add(SRow.Action("Retirer la musique") { setMusic(null) })
        add(SRow.Header("Manette"))
        add(choice("Style des boutons", "buttons", { buttons }, { buttons = it }, listOf("xbox" to "Xbox", "nintendo" to "Nintendo", "ps" to "PlayStation")))
        add(choice("Valider avec", "confirm", { confirm }, { confirm = it }, listOf("bottom" to "Bouton du bas", "right" to "Bouton de droite")))
        add(SRow.Header("Double écran"))
        add(choice("Second écran", "screen2", { screen2 }, { screen2 = it }, listOf("details" to "Fiche détaillée", "nav" to "Navigation tactile", "off" to "Désactivé")) { dual?.refresh() })
        add(choice("Méthode d'affichage", "screen2_method", { screen2Method }, { screen2Method = it }, listOf("auto" to "Automatique", "window" to "Fenêtre", "activity" to "Activité")) { dual?.stop(); dual?.start() })
        add(SRow.Action("Écran détecté", { secondDisplay ?: "Aucun" }) { dual?.refresh() })
        add(SRow.Header("Émulateurs"))
        SYSTEMS.filter { it.cores.isNotEmpty() }.forEach { s ->
            add(SRow.Choice("Cœur RetroArch ${s.short}", { coreVersion; core(s)!! }, {
                put("core_${s.id}", it); coreVersion++; scope.launch(Dispatchers.IO) { refreshLabels() }
            }, s.cores))
        }
        add(SRow.Action("Rescanner les jeux et les applis") { rescan() })
        add(SRow.Header("Système"))
        add(SRow.Action("Définir Kapsul comme launcher") { Repo.start(ctx, Intent(Settings.ACTION_HOME_SETTINGS)) })
        add(SRow.Action("Réglages Android") { Repo.start(ctx, Intent(Settings.ACTION_SETTINGS)) })
        add(SRow.Action("Version", { "0.2.0" }) { })
    }

    fun setMusic(uri: Uri?) {
        musicUri = uri
        if (uri == null) prefs.edit().remove("music").apply() else put("music", uri.toString())
        music.set(uri, musicLevel)
        music.resume()
    }

    fun setBackground(uri: Uri) {
        bg = "image"; put("bg", "image")
        covers.loadBackground(uri) { background = it }
    }

    fun changeRow(r: SRow, d: Int, activate: Boolean) {
        when (r) {
            is SRow.Header -> {}
            is SRow.Choice -> {
                val i = r.opts.indexOfFirst { it.first == r.get() }.coerceAtLeast(0)
                r.set(r.opts[(i + d + r.opts.size) % r.opts.size].first)
            }
            is SRow.Toggle -> r.set(!r.get())
            is SRow.Level -> r.set(if (activate) (if (r.get() >= 10) 0 else r.get() + 1) else (r.get() + d).coerceIn(0, 10))
            is SRow.Action -> if (activate) r.run()
        }
    }

    private fun moveSetting(d: Int) {
        var i = setSel
        do { i += d } while (i in settingsRows.indices && settingsRows[i] is SRow.Header)
        if (i in settingsRows.indices) setSel = i
    }

    // ---------- Entrées ----------
    /** Taille des éléments → nombre de colonnes des grilles. */
    fun cols(base: Int) = when (size) { "s" -> base + 1; "l" -> base - 1; else -> base }

    private fun signature() = listOf(section, tab, shelfSel, open?.id, game, homeSel, appSel, setSel, menuSel, menu, settingsOpen, xmbSel.toMap()).hashCode()

    fun input(a: Act) {
        val before = signature()
        route(a)
        val changed = signature() != before
        when (a) {
            Act.A, Act.LONG -> sfx.play("confirm", sfxLevel)
            Act.B -> if (changed) sfx.play("back", sfxLevel)
            else -> if (changed) sfx.play("move", sfxLevel)
        }
    }

    private fun route(a: Act) {
        if (text != null) { if (a == Act.B) text = null; return }
        menu?.let { m ->
            when (a) {
                Act.UP -> menuSel = (menuSel - 1).coerceAtLeast(0)
                Act.DOWN -> menuSel = (menuSel + 1).coerceAtMost(m.items.lastIndex)
                Act.A, Act.LONG -> { menu = null; m.items.getOrNull(menuSel)?.run?.invoke() }
                Act.B -> menu = null
                else -> {}
            }
            return
        }
        if (settingsOpen) {
            when (a) {
                Act.UP -> moveSetting(-1)
                Act.DOWN -> moveSetting(1)
                Act.LEFT -> changeRow(settingsRows[setSel], -1, false)
                Act.RIGHT -> changeRow(settingsRows[setSel], 1, false)
                Act.A, Act.LONG -> changeRow(settingsRows[setSel], 1, true)
                Act.B, Act.START -> settingsOpen = false
                else -> {}
            }
            return
        }
        when (a) {
            Act.START -> { settingsOpen = true; return }
            Act.L, Act.R -> {
                val all = Section.entries
                section = all[(section.ordinal + (if (a == Act.L) -1 else 1) + all.size) % all.size]
                blurRequest++; return
            }
            else -> {}
        }
        when (section) {
            Section.HOME -> homeInput(a)
            Section.APPS -> appsInput(a)
            Section.EMU -> if (open != null) gamesInput(a) else shelfInput(a)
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

    private fun homeInput(a: Act) {
        val items = homeItems()
        val it = items.getOrNull(homeSel)
        when (a) {
            Act.A -> it?.let(::openHomeItem)
            Act.LONG -> when (it) {
                is HomeItem.GameItem -> gameMenu(it.game)
                is HomeItem.App -> showMenu(it.label, listOf(MenuItem("Retirer de l'accueil") { togglePin(it.app.pkg + "/" + it.app.activity, it.label) }))
                else -> {}
            }
            Act.X -> when (it) {
                is HomeItem.GameItem -> if (!it.resume) togglePin(it.game.key, it.game.title)
                is HomeItem.App -> togglePin(it.app.pkg + "/" + it.app.activity, it.label)
                else -> {}
            }
            else -> homeSel = move(homeSel, a, cols(HOME_COLS), items.size)
        }
        homeSel = homeSel.coerceIn(0, (homeItems().size - 1).coerceAtLeast(0))
    }

    private fun appsInput(a: Act) {
        val list = filteredApps()
        val app = list.getOrNull(appSel)
        when (a) {
            Act.Y -> searchRequest++
            Act.A -> app?.let(::launchApp)
            Act.LONG, Act.X -> app?.let { togglePin(it.pkg + "/" + it.activity, it.label) }
            Act.B -> if (query.isNotEmpty()) { query = ""; appSel = 0 }
            else -> appSel = move(appSel, a, APP_COLS, list.size)
        }
    }

    private fun shelfInput(a: Act) {
        val list = shelves()
        val s = currentShelf()
        if (a == Act.Y) { tab = if (tab == "consoles") "dossiers" else "consoles"; shelfSel = 0; return }
        if (menuMode == "xmb") {
            val games = gamesOf(s)
            val cur = (xmbSel[s.id] ?: 0).coerceAtMost((games.size - 1).coerceAtLeast(0))
            when (a) {
                Act.LEFT -> shelfSel = (shelfSel - 1).coerceAtLeast(0)
                Act.RIGHT -> shelfSel = (shelfSel + 1).coerceAtMost(list.lastIndex)
                Act.UP -> xmbSel[s.id] = (cur - 1).coerceAtLeast(0)
                Act.DOWN -> xmbSel[s.id] = (cur + 1).coerceAtMost((games.size - 1).coerceAtLeast(0))
                Act.A -> games.getOrNull(cur)?.let(::launch) ?: activateShelf(s)
                Act.X -> games.getOrNull(cur)?.let { toggleIn(FAV_ID, it.key) }
                Act.LONG -> games.getOrNull(cur)?.let(::gameMenu) ?: shelfMenu(s)
                else -> {}
            }
            return
        }
        val cl = if (menuMode == "grid") cols(4) else 1
        when (a) {
            Act.A -> activateShelf(s)
            Act.LONG -> shelfMenu(s)
            Act.UP, Act.DOWN -> if (menuMode == "grid") shelfSel = move(shelfSel, a, cl, list.size)
            else -> shelfSel = move(shelfSel, a, cl, list.size)
        }
    }

    private fun gamesInput(a: Act) {
        val s = open ?: return
        val list = gamesOf(s)
        val g = list.getOrNull(game)
        val cl = if (gamesLayout == "covers") cols(6) else 1
        when (a) {
            Act.A -> g?.let(::launch)
            Act.B -> open = null
            Act.X -> g?.let { toggleIn(FAV_ID, it.key) }
            Act.Y -> { gamesLayout = if (gamesLayout == "list") "covers" else "list"; put("games_layout", gamesLayout) }
            Act.LONG -> g?.let(::gameMenu) ?: shelfMenu(s)
            Act.LEFT, Act.RIGHT -> if (cl > 1) game = move(game, a, cl, list.size)
            else -> game = move(game, a, cl, list.size)
        }
    }

    // ---------- Toucher (écran 1 ou 2) ----------
    /** Index sélectionné et taille de la liste affichée, pour la navigation tactile de l'écran 2. */
    fun touch(i: Int) {
        when {
            menu != null -> { if (menuSel == i) input(Act.A) else menuSel = i }
            settingsOpen -> { if (setSel == i) input(Act.A) else if (settingsRows[i] !is SRow.Header) setSel = i }
            section == Section.HOME -> { if (homeSel == i) input(Act.A) else homeSel = i }
            section == Section.APPS -> { if (appSel == i) input(Act.A) else appSel = i }
            open != null -> { if (game == i) input(Act.A) else game = i }
            menuMode == "xmb" -> { val s = currentShelf(); if ((xmbSel[s.id] ?: 0) == i) input(Act.A) else xmbSel[s.id] = i }
            else -> { if (shelfSel == i) input(Act.A) else shelfSel = i }
        }
    }

    fun submitText(value: String) {
        val t = text ?: return
        text = null
        t.ok(value)
    }
}
