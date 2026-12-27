package com.kapsul.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
const val VERSION = "0.3.0"

/** Ce que l'activité sait faire pour l'état : ouvrir les sélecteurs de fichiers d'Android. */
interface Pickers {
    fun folder(sysId: String)
    fun image(target: String)
    fun audio()
}

/** Réglages : une ligne d'une catégorie des Paramètres. */
sealed class SRow(val label: String) {
    class Choice(label: String, val get: () -> String, val set: (String) -> Unit, val opts: List<Pair<String, String>>) : SRow(label)
    class Toggle(label: String, val get: () -> Boolean, val set: (Boolean) -> Unit) : SRow(label)
    class Level(label: String, val get: () -> Int, val set: (Int) -> Unit) : SRow(label)
    class Action(label: String, val value: () -> String? = { null }, val run: () -> Unit) : SRow(label)
    /** Nuancier : des carrés de couleur, plus un carré « personnalisée » qui ouvre la roue. */
    class Colors(label: String, val get: () -> String, val set: (String) -> Unit, val opts: List<Pair<String, Long>>, val custom: () -> Unit) : SRow(label)
}

class SCat(val name: String, val rows: List<SRow>)

/** Couleurs de sélection proposées. */
val ACCENTS = listOf(
    "yellow" to 0xFFFFC94AL, "orange" to 0xFFFF8A3DL, "red" to 0xFFFF5A5AL, "pink" to 0xFFFF6FB1L, "purple" to 0xFFB58CFFL,
    "blue" to 0xFF5AB0FFL, "cyan" to 0xFF4FE0E0L, "green" to 0xFF4FE08AL, "white" to 0xFFF2F5F8L,
)

fun hexColor(v: Long) = "#%06X".format(v and 0xFFFFFF)
fun parseColor(s: String): Long? = if (s.startsWith("#") && s.length == 7) s.substring(1).toLongOrNull(16)?.let { 0xFF000000L or it } else null

/** Tout l'état du launcher, piloté par [input] (manette, clavier) ou par le toucher (écran 1 ou 2). */
class LauncherState(
    private val ctx: Context,
    private val scope: CoroutineScope,
    private val pickers: Pickers,
) {
    private val prefs = ctx.getSharedPreferences("kapsul", Context.MODE_PRIVATE)
    private fun str(key: String, def: String) = prefs.getString(key, def) ?: def
    private fun lines(key: String) = str(key, "").split('\n').filter { it.isNotEmpty() }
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
    var recent by mutableStateOf(lines("recent"))
    var folders by mutableStateOf(loadFolders())
    var background by mutableStateOf<ImageBitmap?>(null)
    var secondDisplay by mutableStateOf<String?>(null)

    /** Accueil : liste ordonnée de clés (« @resume », « @wifi »…, « paquet/activité », « console|uri »). */
    var home by mutableStateOf(loadHome())

    /** Applis marquées à la main comme jeux (ou retirées des jeux). */
    var gameTags by mutableStateOf(lines("tag_game").toSet())
    var notGameTags by mutableStateOf(lines("tag_notgame").toSet())

    /** Ordre personnalisé des jeux, par étagère. */
    private val orders = mutableStateMapOf<String, List<String>>()

    // ---------- Plateformes ----------
    var customSystems by mutableStateOf(loadCustomSystems())
    val allSystems get() = BASE_SYSTEMS + EXTRA_SYSTEMS + customSystems
    fun sys(id: String) = allSystems.firstOrNull { it.id == id }
    var systemIds by mutableStateOf(lines("systems").ifEmpty { BASE_SYSTEMS.map { it.id } })
    val systems: List<GameSystem> get() = systemIds.mapNotNull(::sys)
    private var emuVersion by mutableIntStateOf(0)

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
    var setCat by mutableIntStateOf(0)
    var setInRows by mutableStateOf(false)
    var setSel by mutableIntStateOf(0)
    var menu by mutableStateOf<Menu?>(null)
    var menuSel by mutableIntStateOf(0)
    var text by mutableStateOf<TextDialog?>(null)
    var textFocused by mutableStateOf(false)
    var textSubmit by mutableIntStateOf(0)
    var toast by mutableStateOf<String?>(null)
    var moving by mutableStateOf<Moving?>(null)
    var colorPick by mutableStateOf<ColorPick?>(null)
    var pickH by mutableFloatStateOf(0f)
    var pickS by mutableFloatStateOf(1f)
    var pickV by mutableFloatStateOf(1f)

    // ---------- Réglages ----------
    var menuMode by mutableStateOf(str("menu_mode", "carousel"))
    var cardShape by mutableStateOf(str("card_shape", "wide"))
    var size by mutableStateOf(str("size", "m"))
    var shape by mutableStateOf(str("shape", "rounded"))
    var gamesLayout by mutableStateOf(str("games_layout", "list"))
    var hints by mutableStateOf(prefs.getBoolean("hints", true))
    var smooth by mutableStateOf(prefs.getBoolean("smooth", true))
    var cardStyle by mutableStateOf(str("card_style", "color"))
    var accent by mutableStateOf(str("accent", "yellow"))
    var bg by mutableStateOf(str("bg", "tint"))
    var bgAnim by mutableStateOf(prefs.getBoolean("bg_anim", true))
    var download by mutableStateOf(prefs.getBoolean("download", true))
    var sfxLevel by mutableIntStateOf(prefs.getInt("sfx", 5))
    var musicUri by mutableStateOf(prefs.getString("music", null)?.let(Uri::parse))
    var musicLevel by mutableIntStateOf(prefs.getInt("music_level", 4))
    var buttons by mutableStateOf(str("buttons", "xbox"))
    /** Disposition de la manette : « xbox » (A en bas) ou « nintendo » (A à droite, X en haut). */
    var layout by mutableStateOf(prefs.getString("layout", null) ?: if (str("confirm", "bottom") == "right" || prefs.getBoolean("confirm_right", false)) "nintendo" else "xbox")
    var screen2 by mutableStateOf(str("screen2", "details"))
    var screen2Method by mutableStateOf(str("screen2_method", "auto"))
    val nintendoLayout get() = layout == "nintendo"

    fun accentColor(): Long = parseColor(accent) ?: ACCENTS.firstOrNull { it.first == accent }?.second ?: ACCENTS[0].second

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
        systems.forEach { s -> folder(s.id)?.let { scan(s, it) } }
        if (bg == "image") covers.loadBackground(null) { background = it }
        music.set(musicUri, musicLevel)
    }

    private var loadedAt = 0L

    /** Recharge la liste des applis au retour sur Kapsul (appli installée ou désinstallée entre-temps). */
    fun refreshIfStale() {
        val now = System.currentTimeMillis()
        if (now - loadedAt > 30_000 && apps.isNotEmpty()) load()
    }

    private fun refreshLabels() = systems.toList().forEach { emuLabels[it.id] = Repo.emulatorLabel(ctx, it, emuChoice(it)) }

    // ---------- Émulateur et dossier de chaque plateforme ----------
    fun emuChoice(s: GameSystem): String? {
        emuVersion
        return prefs.getString("emu_${s.id}", null) ?: prefs.getString("core_${s.id}", null)?.let { "ra:$it" }
    }

    private fun setEmu(s: GameSystem, choice: String) {
        put("emu_${s.id}", choice)
        emuVersion++
        emuLabels[s.id] = Repo.emulatorLabel(ctx, s, choice)
        toast = "${s.short} : ${emuLabels[s.id] ?: "émulateur enregistré"}"
    }

    /** Étape 1 à l'ouverture d'une plateforme : choisir l'émulateur parmi ceux installés. */
    fun emulatorMenu(s: GameSystem, then: (() -> Unit)? = null) {
        val ra = Repo.retroArch(ctx)
        val items = buildList {
            Repo.standalone(ctx, s).forEach { p -> add(MenuItem(Repo.appLabel(ctx, p)) { setEmu(s, "pkg:$p"); then?.invoke() }) }
            if (ra != null) s.cores.forEach { (id, name) -> add(MenuItem("RetroArch · $name") { setEmu(s, "ra:$id"); then?.invoke() }) }
            add(MenuItem("Autre appli…") {
                showMenu("Appli pour ${s.short}", apps.map { a -> MenuItem(a.label) { setEmu(s, "pkg:${a.pkg}"); then?.invoke() } })
            })
            add(MenuItem("Demander à chaque lancement") { setEmu(s, "ask"); then?.invoke() })
        }
        val none = Repo.standalone(ctx, s).isEmpty() && (ra == null || s.cores.isEmpty())
        showMenu("Émulateur pour ${s.name}", items)
        if (none) toast = if (s.cores.isNotEmpty()) "Aucun émulateur trouvé : installez RetroArch ou une autre appli" else "Aucun émulateur connu trouvé pour ${s.short}"
    }

    private fun askFolder(s: GameSystem) {
        toast = "Choisissez le dossier des jeux ${s.short}"
        pickers.folder(s.id)
    }

    fun folder(id: String): Uri? = prefs.getString("folder_$id", null)?.let(Uri::parse)

    fun setFolder(id: String, uri: Uri) {
        put("folder_$id", uri.toString())
        sys(id)?.let { scan(it, uri) }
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
        systems.forEach { s -> folder(s.id)?.let { scan(s, it) } }
        toast = "Analyse des dossiers de jeux…"
    }

    private fun saveSystems(ids: List<String>) {
        systemIds = ids
        put("systems", ids.joinToString("\n"))
    }

    private fun addSystem(s: GameSystem) {
        if (s.id !in systemIds) saveSystems(systemIds + s.id)
        section = Section.EMU; tab = "consoles"; open = null; settingsOpen = false
        shelfSel = systemIds.indexOf(s.id)
        emuLabels[s.id] = Repo.emulatorLabel(ctx, s, emuChoice(s))
        toast = "${s.name} ajoutée"
    }

    private fun addSystemMenu() {
        val hidden = (BASE_SYSTEMS + EXTRA_SYSTEMS + customSystems).filter { it.id !in systemIds }
        showMenu("Ajouter une plateforme", hidden.map { s -> MenuItem("${s.name}  ·  ${s.maker}") { addSystem(s) } } +
            MenuItem("Plateforme personnalisée…") { customSystemDialog() })
    }

    private fun customSystemDialog() {
        text = TextDialog("Nom de la plateforme", "") { name ->
            val n = name.trim()
            if (n.isEmpty()) return@TextDialog
            text = TextDialog("Extensions des jeux, séparées par des virgules (ex. : rom, bin, zip)", "") { ext ->
                val exts = ext.split(',', ' ', ';').map { it.trim().trimStart('.').lowercase() }.filter { it.isNotEmpty() }.toSet()
                if (exts.isEmpty()) { toast = "Il faut au moins une extension"; return@TextDialog }
                val s = GameSystem("c" + System.currentTimeMillis(), n, n, "Personnalisée", FOLDER_COLORS[customSystems.size % FOLDER_COLORS.size], exts)
                customSystems = customSystems + s
                saveCustomSystems()
                addSystem(s)
            }
        }
    }

    private fun loadCustomSystems(): List<GameSystem> = try {
        val a = JSONArray(str("custom_systems", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val e = o.getJSONArray("ext")
            GameSystem(o.getString("id"), o.getString("name"), o.getString("name"), "Personnalisée", o.getLong("color"), (0 until e.length()).map { e.getString(it) }.toSet())
        }
    } catch (_: Exception) {
        emptyList()
    }

    private fun saveCustomSystems() {
        val a = JSONArray()
        customSystems.forEach { s -> a.put(JSONObject().put("id", s.id).put("name", s.name).put("color", s.color).put("ext", JSONArray(s.extensions.toList()))) }
        put("custom_systems", a.toString())
    }

    // ---------- Jeux ----------
    fun isAndroidGame(a: AppEntry): Boolean {
        val k = a.pkg + "/" + a.activity
        return (a.isGame || k in gameTags) && k !in notGameTags
    }

    private val gameCache = HashMap<String, Pair<List<Any?>, List<Game>>>()

    private fun appGame(a: AppEntry) = Game("$ANDROID_ID|${a.pkg}/${a.activity}", BASE_SYSTEMS[0], a.label, a.pkg, null, a)

    fun gamesOf(s: GameSystem): List<Game> {
        val src: List<Any?> = if (s.id == ANDROID_ID) listOf(apps, gameTags, notGameTags) else listOf(roms[s.id])
        gameCache[s.id]?.let { (k, v) -> if (k.size == src.size && k.indices.all { k[it] === src[it] }) return v }
        val list = if (s.id == ANDROID_ID) apps.filter(::isAndroidGame).map(::appGame)
        else roms[s.id].orEmpty().map { Game("${s.id}|${it.uri}", s, it.title, it.fileName, it, null) }
        gameCache[s.id] = src to list
        return list
    }

    fun gameByKey(key: String): Game? {
        val sysId = key.substringBefore('|')
        if (sysId == ANDROID_ID) {
            val k = key.substringAfter('|')
            return apps.firstOrNull { it.pkg + "/" + it.activity == k }?.let(::appGame)
        }
        val s = sys(sysId) ?: return null
        return gamesOf(s).firstOrNull { it.key == key }
    }

    private fun orderOf(id: String): List<String> = orders.getOrPut(id) { lines("order_$id") }

    private fun ordered(id: String, list: List<Game>): List<Game> {
        val o = orderOf(id)
        if (o.isEmpty()) return list
        val pos = HashMap<String, Int>().apply { o.forEachIndexed { i, k -> put(k, i) } }
        return list.withIndex().sortedBy { (i, g) -> pos[g.key] ?: (o.size + i) }.map { it.value }
    }

    fun gamesOf(shelf: Shelf): List<Game> = when (shelf) {
        is Shelf.Sys -> ordered(shelf.id, gamesOf(shelf.sys))
        is Shelf.Folder -> folders.firstOrNull { it.id == shelf.id }?.keys.orEmpty().mapNotNull(::gameByKey)
        Shelf.Recent -> recent.mapNotNull(::gameByKey)
        Shelf.NewFolder -> emptyList()
    }

    fun count(shelf: Shelf): Int? = when (shelf) {
        is Shelf.Sys -> if (shelf.sys.id != ANDROID_ID && folder(shelf.sys.id) == null) null else gamesOf(shelf).size
        Shelf.NewFolder -> null
        else -> gamesOf(shelf).size
    }

    fun shelves(): List<Shelf> = if (tab == "consoles") systems.map { Shelf.Sys(it) }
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

    private fun folderMenuFor(key: String, title: String) = MenuItem("Ajouter à un dossier…") {
        showMenu("Ajouter « $title » à", folders.filter { it.id != FAV_ID }.map { f ->
            MenuItem((if (key in f.keys) "✓ " else "") + f.name) { toggleIn(f.id, key) }
        } + MenuItem("Nouveau dossier…") { newFolder(key) })
    }

    // ---------- Accueil ----------
    private fun loadHome(): List<String> {
        prefs.getString("home", null)?.let { s -> return s.split('\n').filter { it.isNotEmpty() } }
        // Première version : « Reprendre » puis les éléments épinglés ; les raccourcis système ne sont plus ajoutés d'office.
        return listOf("@resume") + lines("pinned")
    }

    private fun saveHome(list: List<String>) {
        home = list
        put("home", list.joinToString("\n"))
    }

    val pinned: List<String> get() = home

    fun homeItems(): List<HomeItem> = home.mapNotNull { key ->
        when {
            key == "@resume" -> recent.firstOrNull()?.let(::gameByKey)?.let { HomeItem.GameItem(it, key, resume = true) }
            key.startsWith("@") -> HOME_ACTIONS.firstOrNull { it.first == key }?.let { HomeItem.Action(it.second, it.third, key) }
            '|' in key -> gameByKey(key)?.let { HomeItem.GameItem(it, key) }
            else -> apps.firstOrNull { it.pkg + "/" + it.activity == key }?.let { HomeItem.App(it, key) }
        }
    }

    fun togglePin(key: String, label: String) {
        val inside = key in home
        saveHome(if (inside) home - key else home + key)
        toast = if (inside) "$label retiré de l'accueil" else "$label ajouté à l'accueil"
    }

    private fun addShortcutMenu() {
        val missing = buildList {
            if ("@resume" !in home) add(MenuItem("Reprendre le dernier jeu") { togglePin("@resume", "« Reprendre »") })
            HOME_ACTIONS.filter { it.first !in home }.forEach { (k, l, _) -> add(MenuItem(l) { togglePin(k, l) }) }
        }
        if (missing.isEmpty()) toast = "Tous les raccourcis sont déjà à l'accueil" else showMenu("Ajouter à l'accueil", missing)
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

    // ---------- Applis marquées comme jeux ----------
    private fun toggleGameTag(a: AppEntry) {
        val k = a.pkg + "/" + a.activity
        if (isAndroidGame(a)) {
            gameTags = gameTags - k; if (a.isGame) notGameTags = notGameTags + k
            toast = "${a.label} retirée des jeux Android"
        } else {
            notGameTags = notGameTags - k; if (!a.isGame) gameTags = gameTags + k
            toast = "${a.label} ajoutée aux jeux Android"
        }
        put("tag_game", gameTags.joinToString("\n")); put("tag_notgame", notGameTags.joinToString("\n"))
    }

    // ---------- Lancement ----------
    private fun launchApp(app: AppEntry) {
        if (!Repo.launchApp(ctx, app)) toast = "Impossible d'ouvrir ${app.label}"
    }

    fun launch(g: Game) {
        recent = (listOf(g.key) + recent.filter { it != g.key }).take(30)
        put("recent", recent.joinToString("\n"))
        if (g.app != null) return launchApp(g.app)
        val r = Repo.launchRom(ctx, g.sys, g.rom!!, emuChoice(g.sys))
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
            s is Shelf.Sys && s.sys.id != ANDROID_ID && folder(s.sys.id) == null ->
                if (emuChoice(s.sys) == null) emulatorMenu(s.sys) { askFolder(s.sys) } else askFolder(s.sys)
            else -> { open = s; game = 0 }
        }
    }

    fun goHome() {
        settingsOpen = false; menu = null; text = null; open = null; moving = null; colorPick = null
        section = Section.HOME; homeSel = 0; blurRequest++
    }

    // ---------- Déplacement (manette ou doigt) ----------
    private fun startMove(m: Moving) {
        moving = m
        toast = "Déplacez avec la croix ou le doigt, puis validez"
    }

    /** Liste concernée, position courante, colonnes et façon d'écrire le nouvel ordre. */
    private class MoveCtx(val size: Int, val index: Int, val cols: Int, val vertical: Boolean, val apply: (Int, Int) -> Unit)

    private fun <T> List<T>.moved(from: Int, to: Int): List<T> = toMutableList().apply { add(to, removeAt(from)) }

    private fun moveCtx(m: Moving): MoveCtx? = when (m.kind) {
        "systems" -> MoveCtx(systemIds.size, shelfSel, if (menuMode == "grid") cols(4) else 1, false) { f, t ->
            saveSystems(systemIds.moved(f, t)); shelfSel = t
        }
        "folders" -> MoveCtx(folders.size, shelfSel - 1, if (menuMode == "grid") cols(4) else 1, false) { f, t ->
            saveFolders(folders.moved(f, t)); shelfSel = t + 1
        }
        "home" -> MoveCtx(home.size, home.indexOf(homeItems().getOrNull(homeSel)?.key), cols(HOME_COLS), false) { f, t ->
            saveHome(home.moved(f, t)); homeSel = homeItems().indexOfFirst { it.key == home[t] }.coerceAtLeast(0)
        }
        "games" -> {
            val shelf = (open ?: currentShelf()).takeIf { it.id == m.shelfId }
            val list = shelf?.let(::gamesOf).orEmpty()
            val xmb = open == null
            val idx = if (xmb) xmbSel[m.shelfId] ?: 0 else game
            MoveCtx(list.size, idx, if (!xmb && gamesLayout == "covers") cols(6) else 1, true) { f, t ->
                val keys = list.map { it.key }.moved(f, t)
                when (shelf) {
                    is Shelf.Folder -> editFolder(shelf.id) { it.copy(keys = keys) }
                    else -> { orders[m.shelfId!!] = keys; put("order_${m.shelfId}", keys.joinToString("\n")) }
                }
                if (xmb) xmbSel[m.shelfId!!] = t else game = t
            }
        }
        else -> null
    }

    private fun moveInput(a: Act) {
        val m = moving ?: return
        when (a) {
            Act.A, Act.B, Act.START, Act.LONG -> { moving = null; toast = "Ordre enregistré"; return }
            else -> {}
        }
        val c = moveCtx(m) ?: run { moving = null; return }
        if (c.index !in 0 until c.size) { moving = null; return }
        val t = if (c.cols == 1) when (a) {
            Act.LEFT -> if (c.vertical) c.index else c.index - 1
            Act.RIGHT -> if (c.vertical) c.index else c.index + 1
            Act.UP -> if (c.vertical) c.index - 1 else c.index
            Act.DOWN -> if (c.vertical) c.index + 1 else c.index
            else -> c.index
        } else move(c.index, a, c.cols, c.size)
        if (t != c.index && t in 0 until c.size) c.apply(c.index, t)
    }

    /** Au toucher pendant un déplacement : l'élément va à l'endroit touché. */
    private fun moveTo(i: Int) {
        val m = moving ?: return
        val c = moveCtx(m) ?: return
        val target = if (m.kind == "folders") i - 1 else if (m.kind == "home") home.indexOf(homeItems().getOrNull(i)?.key) else i
        if (c.index in 0 until c.size && target in 0 until c.size && target != c.index) c.apply(c.index, target)
        else if (target == c.index) { moving = null; toast = "Ordre enregistré" }
    }

    // ---------- Menus (appui long) ----------
    private fun showMenu(title: String, items: List<MenuItem>) {
        if (items.isEmpty()) return
        menu = Menu(title, items); menuSel = 0
    }

    private fun gameMenu(g: Game, extra: List<MenuItem> = emptyList()) {
        val inFolder = (open as? Shelf.Folder)?.folder?.takeIf { it.id != FAV_ID }
        val shelf = open ?: (if (section == Section.EMU && menuMode == "xmb") currentShelf() else null)
        showMenu(g.title, buildList {
            addAll(extra)
            add(MenuItem(if (isFav(g.key)) "Retirer des favoris" else "Ajouter aux favoris") { toggleIn(FAV_ID, g.key) })
            add(folderMenuFor(g.key, g.title))
            if (inFolder != null) add(MenuItem("Retirer de « ${inFolder.name} »") { toggleIn(inFolder.id, g.key) })
            if (section != Section.HOME) add(MenuItem(if (g.key in home) "Retirer de l'accueil" else "Ajouter à l'accueil") { togglePin(g.key, g.title) })
            if (section == Section.EMU && shelf != null && shelf != Shelf.Recent) add(MenuItem("Déplacer") { startMove(Moving("games", shelf.id)) })
            if (g.rom != null) {
                add(MenuItem("Changer la jaquette…") { pickers.image("cover:" + g.key) })
                if (covers.hasCustom(g.key)) add(MenuItem("Remettre la jaquette d'origine") { covers.removeCustom(g.key) })
            }
            g.app?.let { a -> add(MenuItem("Ne plus considérer comme un jeu") { toggleGameTag(a) }) }
        })
    }

    private fun appMenu(a: AppEntry, extra: List<MenuItem> = emptyList()) {
        val k = a.pkg + "/" + a.activity
        showMenu(a.label, buildList {
            addAll(extra)
            if (section != Section.HOME) add(MenuItem(if (k in home) "Retirer de l'accueil" else "Ajouter à l'accueil") { togglePin(k, a.label) })
            add(MenuItem(if (isAndroidGame(a)) "Ne plus considérer comme un jeu" else "Marquer comme jeu (section Android)") { toggleGameTag(a) })
            add(folderMenuFor("$ANDROID_ID|$k", a.label))
            add(MenuItem("Infos de l'appli") {
                Repo.start(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}")))
            })
        })
    }

    private fun homeMenu(it: HomeItem) {
        val common = listOf(
            MenuItem("Déplacer") { startMove(Moving("home")) },
            MenuItem("Retirer de l'accueil") { togglePin(it.key, if (it is HomeItem.GameItem && it.resume) "« Reprendre »" else it.label) },
        )
        when (it) {
            is HomeItem.GameItem -> if (it.resume) showMenu("Reprendre · ${it.game.title}", common) else gameMenu(it.game, common)
            is HomeItem.App -> appMenu(it.app, common)
            is HomeItem.Action -> showMenu(it.label, common)
        }
    }

    private fun shelfMenu(s: Shelf) {
        when (s) {
            is Shelf.Sys -> showMenu(s.name, buildList {
                if (s.sys.id != ANDROID_ID) {
                    add(MenuItem("Changer d'émulateur (${emuLabels[s.id] ?: "aucun"})") { emulatorMenu(s.sys) })
                    add(MenuItem(if (folder(s.sys.id) == null) "Choisir le dossier des jeux" else "Changer le dossier des jeux") { pickers.folder(s.sys.id) })
                    folder(s.id)?.let { u -> add(MenuItem("Rescanner « ${Repo.folderLabel(u)} »") { scan(s.sys, u) }) }
                }
                add(MenuItem("Changer l'image…") { pickers.image("cover:shelf:${s.id}") })
                if (covers.hasCustom("shelf:${s.id}")) add(MenuItem("Remettre l'image d'origine") { covers.removeCustom("shelf:${s.id}") })
                add(MenuItem("Déplacer") { startMove(Moving("systems")) })
                if (systemIds.size > 1) add(MenuItem("Masquer la plateforme") {
                    saveSystems(systemIds - s.id); shelfSel = shelfSel.coerceAtMost(systemIds.lastIndex)
                    toast = "${s.name} masquée (Paramètres › Plateformes pour la remettre)"
                })
            })
            is Shelf.Folder -> showMenu(s.name, buildList {
                add(MenuItem("Renommer") { text = TextDialog("Renommer « ${s.name} »", s.name) { n -> if (n.isNotBlank()) editFolder(s.id) { it.copy(name = n.trim()) } } })
                add(MenuItem("Changer la couleur…") { openColorPick("Couleur de « ${s.name} »", s.color) { c -> editFolder(s.id) { it.copy(color = c) } } })
                add(MenuItem("Changer l'image…") { pickers.image("cover:shelf:${s.id}") })
                if (covers.hasCustom("shelf:${s.id}")) add(MenuItem("Remettre l'image d'origine") { covers.removeCustom("shelf:${s.id}") })
                add(MenuItem("Déplacer") { startMove(Moving("folders")) })
                if (s.id != FAV_ID) add(MenuItem("Supprimer le dossier") {
                    saveFolders(folders.filter { it.id != s.id }); shelfSel = (shelfSel - 1).coerceAtLeast(0); open = null
                    toast = "Dossier supprimé (les jeux restent sur la console)"
                })
            })
            Shelf.Recent -> showMenu(s.name, listOf(MenuItem("Effacer l'historique") { recent = emptyList(); put("recent", "") }))
            Shelf.NewFolder -> newFolder(null)
        }
    }

    // ---------- Roue des couleurs ----------
    fun openColorPick(title: String, initial: Long, ok: (Long) -> Unit) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(initial.toInt(), hsv)
        pickH = hsv[0]; pickS = hsv[1]; pickV = hsv[2].coerceAtLeast(.25f)
        colorPick = ColorPick(title, initial, ok)
    }

    fun pickedColor(): Long = android.graphics.Color.HSVToColor(floatArrayOf(pickH, pickS, pickV)).toLong() and 0xFFFFFFFFL

    private fun colorInput(a: Act) {
        val p = colorPick ?: return
        when (a) {
            Act.LEFT -> pickH = (pickH + 350f) % 360f
            Act.RIGHT -> pickH = (pickH + 10f) % 360f
            Act.UP -> pickS = (pickS + .1f).coerceAtMost(1f)
            Act.DOWN -> pickS = (pickS - .1f).coerceAtLeast(0f)
            Act.L -> pickV = (pickV - .1f).coerceAtLeast(.2f)
            Act.R -> pickV = (pickV + .1f).coerceAtMost(1f)
            Act.A, Act.LONG -> { colorPick = null; p.ok(pickedColor()) }
            Act.B, Act.START -> colorPick = null
            else -> {}
        }
    }

    // ---------- Paramètres ----------
    private fun choice(label: String, key: String, get: () -> String, set: (String) -> Unit, opts: List<Pair<String, String>>, after: () -> Unit = {}) =
        SRow.Choice(label, get, { set(it); put(key, it); after() }, opts)

    private fun toggle(label: String, key: String, get: () -> Boolean, set: (Boolean) -> Unit, after: () -> Unit = {}) =
        SRow.Toggle(label, get, { set(it); put(key, it); after() })

    val settingsCats: List<SCat> = listOf(
        SCat("Affichage", listOf(
            choice("Menu des émulateurs", "menu_mode", { menuMode }, { menuMode = it; open = null }, listOf("carousel" to "Carrousel", "xmb" to "PSP (XMB)", "grid" to "Grille")),
            choice("Forme des consoles", "card_shape", { cardShape }, { cardShape = it }, listOf("wide" to "Rectangle", "square" to "Carré", "tall" to "Portrait")),
            choice("Style des consoles", "card_style", { cardStyle }, { cardStyle = it }, listOf("color" to "Couleur", "sober" to "Sobre", "outline" to "Contour")),
            choice("Taille des éléments", "size", { this@LauncherState.size }, { this@LauncherState.size = it }, listOf("s" to "Petite", "m" to "Moyenne", "l" to "Grande")),
            choice("Forme des icônes", "shape", { shape }, { shape = it }, listOf("rounded" to "Arrondie", "square" to "Carrée", "round" to "Ronde")),
            choice("Affichage des jeux", "games_layout", { gamesLayout }, { gamesLayout = it }, listOf("list" to "Liste", "covers" to "Jaquettes")),
            toggle("Indications des boutons", "hints", { hints }, { hints = it }),
            toggle("Animations fluides", "smooth", { smooth }, { smooth = it }),
        )),
        SCat("Thème", listOf(
            SRow.Colors("Couleur de sélection", { accent }, { accent = it; put("accent", it) }, ACCENTS) {
                openColorPick("Couleur de sélection", accentColor()) { c -> accent = hexColor(c); put("accent", accent) }
            },
            choice("Fond d'écran", "bg", { bg }, { bg = it }, listOf("tint" to "Teinte de la console", "night" to "Nuit", "squares" to "Motif carrés", "dots" to "Motif points", "image" to "Image")) {
                if (bg == "image" && background == null) covers.loadBackground(null) { b -> background = b; if (b == null) pickers.image("background") }
            },
            toggle("Fond animé", "bg_anim", { bgAnim }, { bgAnim = it }),
            SRow.Action("Choisir une image de fond…") { pickers.image("background") },
        )),
        SCat("Accueil", listOf(
            SRow.Toggle("Afficher « Reprendre »", { "@resume" in home }, { togglePin("@resume", "« Reprendre »") }),
            SRow.Action("Ajouter un raccourci système…") { addShortcutMenu() },
            SRow.Action("Astuce", { "maintenir sur un élément pour le déplacer ou le retirer" }) { },
        )),
        SCat("Plateformes", listOf(
            SRow.Action("Ajouter une plateforme…", { "${systemIds.size} affichées" }) { addSystemMenu() },
            SRow.Action("Rescanner les jeux et les applis") { rescan() },
            SRow.Action("Astuce", { "maintenir sur une plateforme pour l'émulateur, l'image, l'ordre" }) { },
        )),
        SCat("Jaquettes", listOf(
            toggle("Télécharger les jaquettes", "download", { download }, { download = it; covers.download = it }),
            SRow.Action("Réessayer les jaquettes manquantes") { covers.retryMissing(); toast = "Nouvelle recherche des jaquettes" },
        )),
        SCat("Sons", listOf(
            SRow.Level("Effets sonores", { sfxLevel }, { sfxLevel = it; put("sfx", it) }),
            SRow.Action("Musique de fond", { musicUri?.let { Repo.fileName(ctx, it) } ?: "Aucune" }) { pickers.audio() },
            SRow.Level("Volume de la musique", { musicLevel }, { musicLevel = it; put("music_level", it); music.set(musicUri, it) }),
            SRow.Action("Retirer la musique") { setMusic(null) },
        )),
        SCat("Manette", listOf(
            choice("Disposition des boutons", "layout", { layout }, { layout = it }, listOf("nintendo" to "Nintendo (A à droite)", "xbox" to "Xbox (A en bas)")),
            choice("Icônes des boutons", "buttons", { buttons }, { buttons = it }, listOf("xbox" to "Xbox", "nintendo" to "Nintendo", "ps" to "PlayStation")),
        )),
        SCat("Double écran", listOf(
            choice("Second écran", "screen2", { screen2 }, { screen2 = it }, listOf("details" to "Fiche détaillée", "nav" to "Navigation tactile", "off" to "Désactivé")) { dual?.refresh() },
            choice("Méthode d'affichage", "screen2_method", { screen2Method }, { screen2Method = it }, listOf("auto" to "Automatique", "window" to "Fenêtre", "activity" to "Activité")) { dual?.stop(); dual?.start() },
            SRow.Action("Écran détecté", { secondDisplay ?: "Aucun" }) { dual?.refresh() },
        )),
        SCat("Système", listOf(
            SRow.Action("Définir Kapsul comme launcher") { Repo.start(ctx, Intent(Settings.ACTION_HOME_SETTINGS)) },
            SRow.Action("Réglages Android") { Repo.start(ctx, Intent(Settings.ACTION_SETTINGS)) },
            SRow.Action("Version", { VERSION }) { },
        )),
    )

    val settingsRows: List<SRow> get() = settingsCats[setCat].rows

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

    /** Index du carré sélectionné dans un nuancier ; le dernier (opts.size) est « personnalisée ». */
    fun colorIndex(r: SRow.Colors) = r.opts.indexOfFirst { it.first == r.get() }.let { if (it < 0) r.opts.size else it }

    fun changeRow(r: SRow, d: Int, activate: Boolean) {
        when (r) {
            is SRow.Choice -> {
                val i = r.opts.indexOfFirst { it.first == r.get() }.coerceAtLeast(0)
                r.set(r.opts[(i + d + r.opts.size) % r.opts.size].first)
            }
            is SRow.Toggle -> r.set(!r.get())
            is SRow.Level -> r.set(if (activate) (if (r.get() >= 10) 0 else r.get() + 1) else (r.get() + d).coerceIn(0, 10))
            is SRow.Action -> if (activate) r.run()
            is SRow.Colors -> {
                val i = colorIndex(r)
                if (activate) { if (i == r.opts.size) r.custom() }
                else {
                    val n = (i + d).coerceIn(0, r.opts.size)
                    if (n < r.opts.size) r.set(r.opts[n].first) else r.custom()
                }
            }
        }
    }

    private fun settingsInput(a: Act) {
        if (!setInRows) {
            when (a) {
                Act.UP -> { setCat = (setCat - 1).coerceAtLeast(0); setSel = 0 }
                Act.DOWN -> { setCat = (setCat + 1).coerceAtMost(settingsCats.lastIndex); setSel = 0 }
                Act.RIGHT, Act.A -> { setInRows = true; setSel = 0 }
                Act.B, Act.START -> settingsOpen = false
                else -> {}
            }
            return
        }
        val rows = settingsRows
        val r = rows.getOrNull(setSel) ?: return
        val adjustable = r is SRow.Choice || r is SRow.Level || r is SRow.Colors
        when (a) {
            Act.UP -> setSel = (setSel - 1).coerceAtLeast(0)
            Act.DOWN -> setSel = (setSel + 1).coerceAtMost(rows.lastIndex)
            Act.LEFT -> if (adjustable) changeRow(r, -1, false) else setInRows = false
            Act.RIGHT -> if (adjustable) changeRow(r, 1, false)
            Act.A, Act.LONG -> changeRow(r, 1, true)
            Act.B -> setInRows = false
            Act.START -> settingsOpen = false
            else -> {}
        }
    }

    // ---------- Entrées ----------
    /** Taille des éléments → nombre de colonnes des grilles. */
    fun cols(base: Int) = when (size) { "s" -> base + 1; "l" -> base - 1; else -> base }

    private fun signature() = listOf(section, tab, shelfSel, open?.id, game, homeSel, appSel, setSel, setCat, setInRows, menuSel, menu, settingsOpen, xmbSel.toMap(), home, systemIds).hashCode()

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
        if (colorPick != null) return colorInput(a)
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
        if (moving != null) return moveInput(a)
        if (settingsOpen) return settingsInput(a)
        when (a) {
            Act.START -> { settingsOpen = true; setInRows = false; return }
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
            Act.LONG -> it?.let(::homeMenu)
            Act.X -> it?.let { i -> togglePin(i.key, i.label) }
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
            Act.LONG -> app?.let { appMenu(it) }
            Act.X -> app?.let { togglePin(it.pkg + "/" + it.activity, it.label) }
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
                Act.LONG -> games.getOrNull(cur)?.let { gameMenu(it) } ?: shelfMenu(s)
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

    /** Menu d'une plateforme ou d'un dossier en mode PSP (appui long sur son icône). */
    fun shelfMenuAt(i: Int) {
        shelfSel = i
        shelfMenu(currentShelf())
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
            Act.LONG -> g?.let { gameMenu(it) } ?: shelfMenu(s)
            Act.LEFT, Act.RIGHT -> if (cl > 1) game = move(game, a, cl, list.size)
            else -> game = move(game, a, cl, list.size)
        }
    }

    // ---------- Toucher (écran 1 ou 2) ----------
    /** Toucher l'élément i de la liste affichée : le sélectionner, ou l'ouvrir s'il l'est déjà. */
    fun touch(i: Int) {
        when {
            menu != null -> { if (menuSel == i) input(Act.A) else menuSel = i }
            moving != null -> moveTo(i)
            settingsOpen -> {
                if (!setInRows) { setCat = i; setSel = 0 }
                else { if (setSel == i) input(Act.A) else setSel = i }
            }
            section == Section.HOME -> { if (homeSel == i) input(Act.A) else homeSel = i }
            section == Section.APPS -> { if (appSel == i) input(Act.A) else appSel = i }
            open != null -> { if (game == i) input(Act.A) else game = i }
            menuMode == "xmb" -> { val s = currentShelf(); if ((xmbSel[s.id] ?: 0) == i) input(Act.A) else xmbSel[s.id] = i }
            else -> { if (shelfSel == i) input(Act.A) else shelfSel = i }
        }
    }

    /** Appui long au doigt sur l'élément i : le sélectionner puis ouvrir son menu. */
    fun longTouch(i: Int) {
        if (moving != null || menu != null) return
        when {
            section == Section.HOME -> homeSel = i
            section == Section.APPS -> appSel = i
            open != null -> game = i
            menuMode == "xmb" -> { val s = currentShelf(); xmbSel[s.id] = i }
            else -> shelfSel = i
        }
        input(Act.LONG)
    }

    fun submitText(value: String) {
        val t = text ?: return
        text = null
        t.ok(value)
    }
}
