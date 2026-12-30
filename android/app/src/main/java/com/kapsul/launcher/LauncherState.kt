package com.kapsul.launcher

import android.view.KeyEvent

import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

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
const val VERSION = "0.13.0"

/** Ce que l'activité sait faire pour l'état : ouvrir les sélecteurs de fichiers d'Android. */
interface Pickers {
    fun folder(sysId: String)
    fun image(target: String)
    fun audio()
    fun video()
    /** Autorise et configure un widget ; [done] reçoit son identifiant, ou null si l'utilisateur a refusé. */
    fun bindWidget(info: android.appwidget.AppWidgetProviderInfo, done: (Int?) -> Unit)
    fun deleteWidget(id: Int)
    fun widgetView(id: Int): android.view.View?
}

/** Réglages : une ligne d'une catégorie des Paramètres. */
sealed class SRow(val label: String) {
    class Choice(label: String, val get: () -> String, val set: (String) -> Unit, val opts: List<Pair<String, String>>) : SRow(label)
    class Toggle(label: String, val get: () -> Boolean, val set: (Boolean) -> Unit) : SRow(label)
    class Level(label: String, val get: () -> Int, val set: (Int) -> Unit) : SRow(label)
    class Action(label: String, val value: () -> String? = { null }, val run: () -> Unit) : SRow(label)
    /** Nuancier : des carrés de couleur, plus un carré « personnalisée » qui ouvre la roue. */
    class Colors(label: String, val get: () -> String, val set: (String) -> Unit, val opts: List<Pair<String, Long>>, val custom: () -> Unit) : SRow(label)
    /** Titre d'un groupe (non sélectionnable). */
    class Header(label: String) : SRow(label)
    /** Une option d'une liste à choix unique affichée de haut en bas. */
    class Opt(label: String, val selected: () -> Boolean, val choose: () -> Unit) : SRow(label)
    /** Texte d'information (non sélectionnable), affiché « Libellé : texte » sur plusieurs lignes si besoin. */
    class Note(label: String, val text: String) : SRow(label)
}

/** `icon` : nom de l'icône dessinée dans la grille des catégories. */
class SCat(val name: String, val icon: String, val rows: List<SRow>)

/** Actions qu'on peut attribuer à une touche, dans l'ordre de la reconfiguration. */
val REMAP_ROLES = listOf(
    "a" to "Valider (A)", "b" to "Retour (B)", "x" to "X (favori, retirer, épingler)", "y" to "Y (rechercher, changer d'affichage)",
    "l" to "Section précédente (L)", "r" to "Section suivante (R)", "start" to "Paramètres (Start)",
)
val ROLE_ACT = mapOf("a" to Act.A, "b" to Act.B, "x" to Act.X, "y" to Act.Y, "l" to Act.L, "r" to Act.R, "start" to Act.START)
val DPAD_KEYS = setOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER)

/** Nom court d'une touche (L2, R3, SELECT…) pour l'afficher à l'écran. */
fun keyName(code: Int): String = when (code) {
    KeyEvent.KEYCODE_BUTTON_A -> "A"; KeyEvent.KEYCODE_BUTTON_B -> "B"; KeyEvent.KEYCODE_BUTTON_X -> "X"; KeyEvent.KEYCODE_BUTTON_Y -> "Y"
    KeyEvent.KEYCODE_BUTTON_L1 -> "L1"; KeyEvent.KEYCODE_BUTTON_R1 -> "R1"; KeyEvent.KEYCODE_BUTTON_L2 -> "L2"; KeyEvent.KEYCODE_BUTTON_R2 -> "R2"
    KeyEvent.KEYCODE_BUTTON_THUMBL -> "L3"; KeyEvent.KEYCODE_BUTTON_THUMBR -> "R3"
    KeyEvent.KEYCODE_BUTTON_START -> "START"; KeyEvent.KEYCODE_BUTTON_SELECT -> "SELECT"; KeyEvent.KEYCODE_BUTTON_MODE -> "MODE"
    KeyEvent.KEYCODE_BUTTON_C -> "C"; KeyEvent.KEYCODE_BUTTON_Z -> "Z"; KeyEvent.KEYCODE_MENU -> "MENU"
    else -> KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_").removePrefix("BUTTON_").replace('_', ' ')
        .let { if (it.all(Char::isDigit)) "Touche $it" else it }
}

/** Couleurs proposées partout (couleur principale, texte, plateformes, dossiers), noir compris. */
val PALETTE = listOf(
    "yellow" to 0xFFFFC94AL, "orange" to 0xFFFF8A3DL, "red" to 0xFFFF5A5AL, "pink" to 0xFFFF6FB1L, "purple" to 0xFFB58CFFL,
    "blue" to 0xFF5AB0FFL, "cyan" to 0xFF4FE0E0L, "green" to 0xFF4FE08AL, "white" to 0xFFF2F5F8L, "cream" to 0xFFFFF1D6L,
    "grey" to 0xFF8A97A8L, "black" to 0xFF000000L,
)
val ACCENTS = PALETTE
val TEXT_COLORS = PALETTE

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
    /** Nom et couleur changés par l'utilisateur, par plateforme. */
    private var sysEdits by mutableStateOf(loadSysEdits())
    private var sysCacheKey: Pair<Any, Any>? = null
    private var sysCache: List<GameSystem> = emptyList()
    val allSystems: List<GameSystem>
        get() {
            val c = customSystems; val e = sysEdits
            val k = sysCacheKey
            if (k == null || k.first !== c || k.second !== e) {
                sysCache = (BASE_SYSTEMS + EXTRA_SYSTEMS + c).map { s ->
                    val ed = e[s.id] ?: return@map s
                    s.copy(name = ed.first ?: s.name, short = ed.first ?: s.short, color = ed.second ?: s.color)
                }
                sysCacheKey = c to e
            }
            return sysCache
        }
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
    var picker by mutableStateOf<Picker?>(null)
    var pickSel by mutableIntStateOf(0)
    var pickQuery by mutableStateOf("")
    var pickSearchRequest by mutableIntStateOf(0)
    var crop by mutableStateOf<CropJob?>(null)
    /** Joysticks gauche et droit (de -1 à 1), lus pendant le recadrage. */
    var stickL by mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)
    var stickR by mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)
    /** Paramètres cachés le temps de regarder le fond d'écran. */
    var previewBg by mutableStateOf(false)
    /** Écran en hauteur (téléphone tenu droit) : moins de colonnes, éléments plus grands. */
    var portrait by mutableStateOf(false)
    /** Largeur / hauteur de l'écran, pour recadrer les fonds. */
    var screenRatio by mutableFloatStateOf(16f / 9f)
    var pickH by mutableFloatStateOf(0f)
    var pickS by mutableFloatStateOf(1f)
    var pickV by mutableFloatStateOf(1f)

    // ---------- Réglages ----------
    var menuMode by mutableStateOf(str("menu_mode", "carousel"))
    var cardShape by mutableStateOf(str("card_shape", "wide"))
    var size by mutableStateOf(str("size", "m"))
    var shape by mutableStateOf(str("shape", "rounded"))
    var gamesLayout by mutableStateOf(str("games_layout", "list").let { if (it == "covers") "grid" else it })
    /** Jaquettes : box (boîte de la console), media (cartouche, CD, UMD), square, rsquare (carré arrondi), round. */
    var coverShape by mutableStateOf(str("cover_shape", "box").let { when (it) { "cd" -> "round"; "media" -> "3d"; else -> it } })
    /** Style de l'interface : ink (dessiné, clair), punk (BD), aero (Frutiger Aero) ou dark (sombre). */
    var look by mutableStateOf(str("look", "ink").also(Theme::set))
    /** Mouvement du support 3D sélectionné : spin (tour complet), swing (balancement), still (immobile). */
    var motion3d by mutableStateOf(str("motion_3d_v2", "spin").let { if (it == "swing") "spin" else it })
    /** Au lancement, le support entre dans la console. */
    var insert3d by mutableStateOf(str("insert_3d", "true") == "true")
    /** Jeu en cours d'insertion, lancé à la fin de l'animation. */
    var inserting by mutableStateOf<Game?>(null)
    /** Coins des cartes des consoles : square, rounded, round (rond, donc carré). */
    var cardCorner by mutableStateOf(str("card_corner", "rounded"))
    /** Noms des plateformes et des jeux : « text » ou « logo » (l'image du nom quand il y en a une). */
    var nameStyle by mutableStateOf(str("names", "text"))
    var gameSheet by mutableStateOf(prefs.getBoolean("game_sheet", true))
    var hints by mutableStateOf(prefs.getBoolean("hints", true))
    var tabStyle by mutableStateOf(str("tabs", "both"))
    var textSize by mutableStateOf(str("text_size", "m"))
    var textColor by mutableStateOf(str("text_color", "white"))
    var cardStyle by mutableStateOf(str("card_style", "color"))
    var accent by mutableStateOf(str("accent", "yellow"))
    var bg by mutableStateOf(str("bg", "tint"))
    var bgVideo by mutableStateOf(prefs.getString("bg_video", null)?.let(Uri::parse))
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

    // ---------- Touches de la manette (reconfigurables) ----------
    /** Touches choisies par l'utilisateur (rôle → code de touche) ; vide = disposition par défaut. */
    var keymap by mutableStateOf(loadKeymap())

    private fun loadKeymap(): Map<String, Int> = str("keymap", "").split(',').mapNotNull {
        val (k, v) = it.split('=').takeIf { p -> p.size == 2 } ?: return@mapNotNull null
        v.toIntOrNull()?.let { c -> k to c }
    }.toMap()

    private fun saveKeymap(m: Map<String, Int>) {
        keymap = m
        put("keymap", m.entries.joinToString(",") { "${it.key}=${it.value}" })
    }

    /** Code de la touche qui joue le rôle [role] (a, b, x, y, l, r, start). */
    fun keyFor(role: String): Int = keymap[role] ?: when (role) {
        "a" -> if (nintendoLayout) KeyEvent.KEYCODE_BUTTON_B else KeyEvent.KEYCODE_BUTTON_A
        "b" -> if (nintendoLayout) KeyEvent.KEYCODE_BUTTON_A else KeyEvent.KEYCODE_BUTTON_B
        "x" -> if (nintendoLayout) KeyEvent.KEYCODE_BUTTON_Y else KeyEvent.KEYCODE_BUTTON_X
        "y" -> if (nintendoLayout) KeyEvent.KEYCODE_BUTTON_X else KeyEvent.KEYCODE_BUTTON_Y
        "l" -> KeyEvent.KEYCODE_BUTTON_L1
        "r" -> KeyEvent.KEYCODE_BUTTON_R1
        else -> KeyEvent.KEYCODE_BUTTON_START
    }

    /** Action d'une touche de la manette, ou null si elle n'en a pas. */
    fun actForKey(code: Int): Act? {
        REMAP_ROLES.firstOrNull { keyFor(it.first) == code }?.let { return ROLE_ACT[it.first] }
        return when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> Act.UP
            KeyEvent.KEYCODE_DPAD_DOWN -> Act.DOWN
            KeyEvent.KEYCODE_DPAD_LEFT -> Act.LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> Act.RIGHT
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> Act.A
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> Act.B
            KeyEvent.KEYCODE_X -> Act.X
            KeyEvent.KEYCODE_Y -> Act.Y
            KeyEvent.KEYCODE_Q -> Act.L
            KeyEvent.KEYCODE_E -> Act.R
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_O -> Act.START
            else -> null
        }
    }

    /** Étape de la reconfiguration en cours (index dans REMAP_ROLES), null sinon. */
    var remapStep by mutableStateOf<Int?>(null)
    var remapDraft by mutableStateOf<Map<String, Int>>(emptyMap())

    fun startRemap() { remapDraft = emptyMap(); remapStep = 0 }

    /** Touche appuyée pendant la reconfiguration : elle prend le rôle demandé. */
    fun remapKey(code: Int) {
        val step = remapStep ?: return
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) { remapStep = null; toast = "Touches inchangées"; return }
        if (code in DPAD_KEYS) { toast = "La croix sert à naviguer : choisissez un bouton"; return }
        if (code in remapDraft.values) { toast = "Touche déjà utilisée pour une autre action"; return }
        remapDraft = remapDraft + (REMAP_ROLES[step].first to code)
        nextRemap()
    }

    /** Garde la touche actuelle pour cette action et passe à la suivante. */
    fun skipRemap() {
        val step = remapStep ?: return
        val role = REMAP_ROLES[step].first
        val cur = keyFor(role)
        if (cur in remapDraft.values) { toast = "La touche actuelle est déjà prise : appuyez sur une autre"; return }
        remapDraft = remapDraft + (role to cur)
        nextRemap()
    }

    private fun nextRemap() {
        val step = remapStep ?: return
        if (step + 1 < REMAP_ROLES.size) remapStep = step + 1
        else { remapStep = null; saveKeymap(remapDraft); toast = "Touches enregistrées" }
    }

    fun resetKeymap() { saveKeymap(emptyMap()); toast = "Touches par défaut" }

    fun accentColor(): Long = if (accent == "yellow" && Theme.aero && str("accent", "").isEmpty()) 0xFF2FB4F0 else parseColor(accent) ?: ACCENTS.firstOrNull { it.first == accent }?.second ?: ACCENTS[0].second
    fun textColorValue(): Long = parseColor(textColor) ?: TEXT_COLORS.firstOrNull { it.first == textColor }?.second ?: TEXT_COLORS[0].second
    fun textScale(): Float = when (textSize) { "s" -> 1f; "l" -> 1.32f; "xl" -> 1.5f; else -> 1.15f }

    private fun titleFix(key: String) = str("fix_$key", "").ifEmpty { null }

    /** Avancement du téléchargement de la base des supports (null : aucun en cours). */
    var dbProgress by mutableStateOf<String?>(null)

    fun updateMediaDb() {
        if (dbProgress != null) return
        dbProgress = "connexion…"
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    covers.db.update { n, total ->
                        val label = if (total > 0) "${n * 100 / total} % de ${total / 1_000_000} Mo" else "${n / 1_000_000} Mo"
                        scope.launch { if (dbProgress != null) dbProgress = label }
                    }
                }
            }
            dbProgress = null
            r.onSuccess { covers.retryMissing(); toast = "Base prête : $it jeux" }
                .onFailure { toast = "Échec du téléchargement de la base : ${it.message ?: "réseau indisponible"}" }
        }
    }

    fun load() {
        loadedAt = System.currentTimeMillis()
        covers.titleFix = ::titleFix
        runCatching { Models3d.loadNames(ctx.assets.open("supports/formats.json").use { it.readBytes().decodeToString() }) }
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
            add(MenuItem("Autre appli") {
                openPicker("Appli pour ${s.name}", apps.map { a -> PickItem(a.pkg + "/" + a.activity, a.label, app = a) { setEmu(s, "pkg:${a.pkg}"); then?.invoke() } })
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
        val s = sys(id) ?: return
        scan(s, uri)
        // Le dossier choisi : on ouvre directement la liste des jeux de la plateforme.
        menu = null; picker = null; settingsOpen = false
        section = Section.EMU; tab = "consoles"; shelfSel = systemIds.indexOf(id).coerceAtLeast(0)
        open = Shelf.Sys(s); game = 0
        toast = "Dossier des jeux ${s.short} : ${Repo.folderLabel(uri)}"
    }

    private val lastScan = HashMap<String, Long>()

    private fun scan(s: GameSystem, uri: Uri) {
        lastScan[s.id] = System.currentTimeMillis()
        if (roms[s.id] == null) scanning[s.id] = true
        scope.launch {
            val found = withContext(Dispatchers.IO) { runCatching { Repo.scanRoms(ctx, uri, s.extensions) }.getOrNull() }
            // Dossier illisible : on garde la liste connue plutôt que de tout effacer.
            if (found != null || roms[s.id] == null) roms[s.id] = found ?: emptyList()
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
        val hidden = allSystems.filter { it.id !in systemIds }
        showMenu("Ajouter une plateforme", listOf(MenuItem("Créer une plateforme") { customSystemDialog() }) +
            hidden.map { s -> MenuItem("${s.name}  ·  ${s.maker}") { addSystem(s) } })
    }

    private fun loadSysEdits(): Map<String, Pair<String?, Long?>> = try {
        val o = JSONObject(str("sys_edits", "{}"))
        o.keys().asSequence().associateWith { k ->
            val e = o.getJSONObject(k)
            (if (e.has("name")) e.getString("name") else null) to (if (e.has("color")) e.getLong("color") else null)
        }
    } catch (_: Exception) {
        emptyMap()
    }

    private fun editSystem(id: String, name: String? = null, color: Long? = null) {
        val old = sysEdits[id]
        sysEdits = sysEdits + (id to ((name ?: old?.first) to (color ?: old?.second)))
        val o = JSONObject()
        sysEdits.forEach { (k, v) -> o.put(k, JSONObject().apply { v.first?.let { put("name", it) }; v.second?.let { put("color", it) } }) }
        put("sys_edits", o.toString())
    }

    private fun parseExt(ext: String) = ext.split(',', ' ', ';').map { it.trim().trimStart('.').lowercase() }.filter { it.isNotEmpty() }.toSet()

    /** Plateforme à soi : le nom, puis l'émulateur, puis le dossier des jeux (sélecteur de fichiers). */
    private fun customSystemDialog() {
        text = TextDialog("Nom de la plateforme", "") { name ->
            val n = name.trim()
            if (n.isEmpty()) return@TextDialog
            // Pas d'extension imposée : tous les jeux du dossier sont pris (modifiable ensuite dans le menu).
            val s = GameSystem("c" + System.currentTimeMillis(), n, n, "Personnalisée", FOLDER_COLORS[customSystems.size % FOLDER_COLORS.size], emptySet())
            customSystems = customSystems + s
            saveCustomSystems()
            addSystem(s)
            emulatorMenu(s) { askFolder(s) }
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

    private fun appGame(a: AppEntry) = Game("$ANDROID_ID|${a.pkg}/${a.activity}", sys(ANDROID_ID) ?: BASE_SYSTEMS[0], a.label, a.pkg, null, a)

    fun gamesOf(s: GameSystem): List<Game> {
        val src: List<Any?> = if (s.id == ANDROID_ID) listOf(s, apps, gameTags, notGameTags) else listOf(s, roms[s.id])
        gameCache[s.id]?.let { (k, v) -> if (k.size == src.size && k[0] == src[0] && (1 until k.size).all { k[it] === src[it] }) return v }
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
        Shelf.NewFolder, Shelf.AddSystem -> emptyList()
    }

    /** Nombre de cases de la liste des jeux : les dossiers ont une case « + » à la fin. */
    /** Nombre de cases de la liste des jeux : une case « + » à la fin (sauf pour les récents). */
    fun gameSlots(s: Shelf) = gamesOf(s).size + if (hasPlus(s)) 1 else 0

    fun hasPlus(s: Shelf) = s is Shelf.Folder || s is Shelf.Sys

    /** Case « + » d'une liste de jeux : ajouter des applis ou des jeux à un dossier, retrouver les nouveaux jeux d'une plateforme. */
    fun addGamesMenu(s: Shelf) {
        when {
            s is Shelf.Folder -> addToFolderMenu(s.id)
            s is Shelf.Sys && s.sys.id == ANDROID_ID -> openPicker("Applis à ranger dans les jeux Android", apps.sortedBy { it.label.lowercase() }.map { a ->
                PickItem(a.pkg + "/" + a.activity, a.label, app = a, checked = { isAndroidGame(a) }) { toggleGameTag(a) }
            }, multi = true)
            s is Shelf.Sys -> showMenu("Ajouter des jeux ${s.sys.short}", listOf(
                MenuItem("Rechercher les nouveaux jeux du dossier") { folder(s.id)?.let { scan(s.sys, it); toast = "Recherche des nouveaux jeux ${s.sys.short}" } ?: askFolder(s.sys) },
                MenuItem("Choisir un autre dossier") { askFolder(s.sys) },
            ))
        }
    }

    fun count(shelf: Shelf): Int? = when (shelf) {
        is Shelf.Sys -> if (shelf.sys.id != ANDROID_ID && folder(shelf.sys.id) == null) null else gamesOf(shelf).size
        Shelf.NewFolder, Shelf.AddSystem -> null
        else -> gamesOf(shelf).size
    }

    fun shelves(): List<Shelf> = if (tab == "consoles") systems.map<GameSystem, Shelf> { Shelf.Sys(it) } + Shelf.AddSystem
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

    /** Ajouter des jeux ou des applis à un dossier, depuis le dossier lui-même. */
    fun addToFolderMenu(folderId: String) {
        val f = folders.firstOrNull { it.id == folderId } ?: return
        fun inF(k: String) = folders.firstOrNull { it.id == folderId }?.keys?.contains(k) == true
        showMenu("Ajouter à « ${f.name} »", buildList {
            add(MenuItem("Des applis") {
                openPicker("Applis dans « ${f.name} »", apps.map { a ->
                    val k = "$ANDROID_ID|${a.pkg}/${a.activity}"
                    PickItem(k, a.label, app = a, checked = { inF(k) }) { toggleIn(folderId, k) }
                }, multi = true)
            })
            val withGames = systems.filter { it.id != ANDROID_ID && gamesOf(it).isNotEmpty() }
            if (withGames.isEmpty()) add(MenuItem("Des jeux (aucune plateforme n'a encore de jeux)") { })
            withGames.forEach { s ->
                add(MenuItem("Des jeux ${s.name}") {
                    openPicker("Jeux ${s.short} dans « ${f.name} »", gamesOf(s).map { g ->
                        PickItem(g.key, g.title, game = g, checked = { inF(g.key) }) { toggleIn(folderId, g.key) }
                    }, multi = true)
                })
            }
        })
    }

    private fun folderMenuFor(key: String, title: String) = MenuItem("Ajouter à un dossier") {
        showMenu("Ajouter « $title » à", folders.filter { it.id != FAV_ID }.map { f ->
            MenuItem((if (key in f.keys) "✓ " else "") + f.name) { toggleIn(f.id, key) }
        } + MenuItem("Nouveau dossier") { newFolder(key) })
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

    private fun span(key: String, def: Int) = prefs.getInt("span_$key", def)

    private fun shelfOf(key: String): Shelf? = when {
        key.startsWith("@sys:") -> sys(key.removePrefix("@sys:"))?.let { Shelf.Sys(it) }
        key == "@folder:recent" -> Shelf.Recent
        key.startsWith("@folder:") -> folders.firstOrNull { it.id == key.removePrefix("@folder:") }?.let { Shelf.Folder(it) }
        else -> null
    }

    /** Éléments de l'accueil, puis la case « + ». */
    fun homeItems(): List<HomeItem> = home.mapNotNull { key ->
        when {
            key == "@resume" -> recent.firstOrNull()?.let(::gameByKey)?.let { HomeItem.GameItem(it, key, resume = true) }
            key.startsWith("@sys:") || key.startsWith("@folder:") -> shelfOf(key)?.let { HomeItem.ShelfItem(it, key) }
            key.startsWith("@widget:") -> key.removePrefix("@widget:").toIntOrNull()?.let { HomeItem.Widget(it, key, str("wlabel_$it", "Widget"), span(key, 3)) }
            key.startsWith("@img:") -> HomeItem.Picture(key.removePrefix("@img:"), key, span(key, 2))
            key.startsWith("@") -> HOME_ACTIONS.firstOrNull { it.first == key }?.let { HomeItem.Action(it.second, it.third, key) }
            '|' in key -> gameByKey(key)?.let { HomeItem.GameItem(it, key) }
            else -> apps.firstOrNull { it.pkg + "/" + it.activity == key }?.let { HomeItem.App(it, key) }
        }
    } + HomeItem.Add

    private fun addHome(key: String, label: String) {
        if (key !in home) saveHome(home + key)
        toast = "$label ajouté à l'accueil"
        homeSel = homeItems().indexOfFirst { it.key == key }.coerceAtLeast(0)
    }

    /** Case « + » de l'accueil : que veut-on ajouter ? */
    fun addHomeMenu() {
        showMenu("Ajouter à l'accueil", buildList {
            add(MenuItem("Une appli") {
                openPicker("Applis à l'accueil", apps.map { a ->
                    val k = a.pkg + "/" + a.activity
                    PickItem(k, a.label, app = a, checked = { k in home }) { togglePin(k, a.label) }
                }, multi = true)
            })
            add(MenuItem("Une console") {
                showMenu("Console à l'accueil", systems.map { s -> MenuItem(s.name) { addHome("@sys:${s.id}", s.name) } })
            })
            add(MenuItem("Un jeu") {
                val withGames = systems.filter { gamesOf(it).isNotEmpty() }
                if (withGames.isEmpty()) toast = "Aucun jeu trouvé pour l'instant"
                else showMenu("Jeu de quelle plateforme ?", withGames.map { s ->
                    MenuItem(s.name) {
                        openPicker("Jeux ${s.short} à l'accueil", gamesOf(s).map { g ->
                            PickItem(g.key, g.title, game = g, checked = { g.key in home }) { togglePin(g.key, g.title) }
                        }, multi = true)
                    }
                })
            })
            add(MenuItem("Un dossier") {
                showMenu("Dossier à l'accueil", listOf(MenuItem(Shelf.Recent.name) { addHome("@folder:recent", Shelf.Recent.name) }) +
                    folders.map { f -> MenuItem(f.name) { addHome("@folder:${f.id}", f.name) } })
            })
            add(MenuItem("Un widget") { widgetPicker() })
            add(MenuItem("Une image ou un GIF") { pickers.image("home") })
            val missing = buildList {
                if ("@resume" !in home) add(MenuItem("Reprendre le dernier jeu") { addHome("@resume", "« Reprendre »") })
                HOME_ACTIONS.filter { it.first !in home }.forEach { (k, l, _) -> add(MenuItem(l) { addHome(k, l) }) }
            }
            if (missing.isNotEmpty()) add(MenuItem("Un raccourci (Wi‑Fi, Bluetooth, Reprendre)") { showMenu("Raccourci à l'accueil", missing) })
        })
    }

    private fun widgetPicker() {
        val mgr = android.appwidget.AppWidgetManager.getInstance(ctx)
        val list = try { mgr.installedProviders } catch (_: Exception) { emptyList() }
        if (list.isEmpty()) { toast = "Aucun widget disponible"; return }
        val d = ctx.resources.displayMetrics.densityDpi
        openPicker("Choisir un widget", list.map { info ->
            val label = try { info.loadLabel(ctx.packageManager) } catch (_: Exception) { info.provider.className }
            val icon = try { info.loadIcon(ctx, d)?.toBitmap(144, 144)?.asImageBitmap() } catch (_: Exception) { null }
            PickItem(info.provider.flattenToString(), label, icon = icon) {
                pickers.bindWidget(info) { id ->
                    if (id == null) toast = "Widget non ajouté"
                    else { put("wlabel_$id", label); addHome("@widget:$id", label) }
                }
            }
        })
    }

    fun addHomePicture(uri: Uri) = covers.copyHomeImage(uri) { name ->
        if (name == null) toast = "Image illisible" else addHome("@img:$name", "Image")
    }

    private fun removeHome(item: HomeItem) {
        saveHome(home - item.key)
        when (item) {
            is HomeItem.Widget -> pickers.deleteWidget(item.id)
            is HomeItem.Picture -> java.io.File(covers.homeDir, item.file).delete()
            else -> {}
        }
        toast = (if (item is HomeItem.GameItem && item.resume) "« Reprendre »" else item.label.ifEmpty { "Image" }) + " retiré de l'accueil"
        homeSel = homeSel.coerceAtMost((homeItems().size - 1).coerceAtLeast(0))
    }

    fun togglePin(key: String, label: String) {
        val inside = key in home
        saveHome(if (inside) home - key else home + key)
        toast = if (inside) "$label retiré de l'accueil" else "$label ajouté à l'accueil"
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
        if (inserting != null) return
        if (insert3d && g.rom != null && model3d(g.sys, g) != null) inserting = g else start(g)
    }

    /** Fin (ou passage) de l'animation d'insertion : le jeu se lance une seule fois. */
    fun finishInsert(g: Game) {
        if (inserting?.key != g.key) return
        inserting = null
        start(g)
    }

    fun insertClick() = sfx.play("confirm", sfxLevel)

    private fun start(g: Game) {
        recent = (listOf(g.key) + recent.filter { it != g.key }).take(30)
        put("recent", recent.joinToString("\n"))
        if (g.app != null) return launchApp(g.app)
        val mode = prefs.getString("launch_${g.sys.id}", "auto") ?: "auto"
        when (val r = Repo.launchRom(ctx, g.sys, g.rom!!, emuChoice(g.sys), mode)) {
            is Repo.Launch.Failed -> toast = r.message + ". Maintenez sur la plateforme > Façon de lancer les jeux"
            Repo.Launch.NeedEmulator -> emulatorMenu(g.sys) { start(g) }
            Repo.Launch.Ok -> {}
        }
    }

    fun openHomeItem(item: HomeItem) {
        when (item) {
            is HomeItem.App -> launchApp(item.app)
            is HomeItem.GameItem -> launch(item.game)
            is HomeItem.Action -> if (!Repo.start(ctx, Intent(item.action))) toast = "Réglage indisponible sur cet appareil"
            is HomeItem.ShelfItem -> openShelf(item.shelf)
            HomeItem.Add -> addHomeMenu()
            is HomeItem.Widget, is HomeItem.Picture -> {}
        }
    }

    /** Ouvre une console ou un dossier depuis un raccourci de l'accueil. */
    private fun openShelf(s: Shelf) {
        section = Section.EMU
        tab = if (s is Shelf.Sys) "consoles" else "dossiers"
        shelfSel = shelves().indexOfFirst { it.id == s.id }.coerceAtLeast(0)
        activateShelf(s)
    }

    private fun activateShelf(s: Shelf) {
        when {
            s == Shelf.NewFolder -> newFolder(null)
            s == Shelf.AddSystem -> addSystemMenu()
            s is Shelf.Sys && s.sys.id != ANDROID_ID && folder(s.sys.id) == null ->
                if (emuChoice(s.sys) == null) emulatorMenu(s.sys) { askFolder(s.sys) } else askFolder(s.sys)
            else -> {
                open = s; game = 0
                // Les jeux ajoutés depuis la dernière fois sont retrouvés à l'ouverture.
                if (s is Shelf.Sys && s.sys.id != ANDROID_ID && System.currentTimeMillis() - (lastScan[s.id] ?: 0L) > 20_000) folder(s.id)?.let { scan(s.sys, it) }
            }
        }
    }

    fun goHome() {
        inserting = null
        settingsOpen = false; menu = null; text = null; open = null; moving = null; colorPick = null; picker = null; crop = null; previewBg = false
        section = Section.HOME; homeSel = 0; blurRequest++
    }

    // ---------- Déplacement (manette ou doigt) ----------
    /** Remet l'ordre d'avant le déplacement en cours. */
    private var moveUndo: (() -> Unit)? = null

    private fun startMove(m: Moving) {
        val sel = listOf(shelfSel, homeSel, game, xmbSel[m.shelfId ?: ""] ?: 0)
        moveUndo = when (m.kind) {
            "systems" -> systemIds.let { ids -> { saveSystems(ids); shelfSel = sel[0] } }
            "folders" -> folders.let { f -> { saveFolders(f); shelfSel = sel[0] } }
            "home" -> home.let { h -> { saveHome(h); homeSel = sel[1] } }
            "games" -> {
                val id = m.shelfId!!
                val folderKeys = folders.firstOrNull { it.id == id }?.keys
                val order = orders[id]
                val back: () -> Unit = {
                    if (folderKeys != null) editFolder(id) { it.copy(keys = folderKeys) }
                    else if (order == null) { orders.remove(id); prefs.edit().remove("order_$id").apply() }
                    else { orders[id] = order; put("order_$id", order.joinToString("\n")) }
                    if (open == null) xmbSel[id] = sel[3] else game = sel[2]
                }
                back
            }
            else -> null
        }
        moving = m
        toast = "Déplacez avec la croix ou le doigt. A ou toucher l'élément : terminer. B ou toucher ailleurs : annuler"
    }

    private fun endMove() { moving = null; moveUndo = null; toast = "Ordre enregistré" }

    /** Annuler le déplacement (B, toucher un endroit vide, ou retour du téléphone). */
    fun cancelMove() {
        if (moving == null) return
        moveUndo?.invoke()
        moving = null; moveUndo = null
        toast = "Déplacement annulé"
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
            MoveCtx(list.size, idx, if (!xmb && gamesLayout == "grid") cols(6) else 1, !(!xmb && gamesLayout == "carousel")) { f, t ->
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
            Act.A, Act.START, Act.LONG -> { endMove(); return }
            Act.B -> { cancelMove(); return }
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
        else if (target == c.index) endMove()
    }

    // ---------- Sélecteur (applis, jeux, widgets) ----------
    fun widgetView(id: Int) = pickers.widgetView(id)

    fun openPicker(title: String, items: List<PickItem>, multi: Boolean = false) {
        if (items.isEmpty()) { toast = "Rien à choisir"; return }
        menu = null; pickQuery = ""; pickSel = 0
        picker = Picker(title, items, multi)
    }

    fun pickItems(): List<PickItem> {
        val p = picker ?: return emptyList()
        val q = norm(pickQuery.trim())
        return if (q.isEmpty()) p.items else p.items.filter { norm(it.label).contains(q) }
    }

    fun pickCols() = cols(7)

    fun choose(it: PickItem) {
        val p = picker ?: return
        if (!p.multi) picker = null
        it.run()
    }

    private fun pickerInput(a: Act) {
        val list = pickItems()
        when (a) {
            Act.A -> list.getOrNull(pickSel)?.let(::choose)
            Act.B -> if (pickQuery.isNotEmpty()) { pickQuery = ""; pickSel = 0 } else picker = null
            Act.START -> picker = null
            Act.Y -> pickSearchRequest++
            else -> pickSel = move(pickSel, a, pickCols(), list.size)
        }
    }

    // ---------- Images : choix puis recadrage ----------
    /** Rapport largeur / hauteur d'une jaquette selon le format choisi. */
    fun coverRatio(g: Game? = null, sys: GameSystem? = g?.sys): Float = when (coverShape) {
        // Boîte : le format exact de l'image quand elle est là (le cadre colle à l'image), sinon celui de la console.
        "box" -> g?.let { covers.images[it.key] }?.let { (it.width.toFloat() / it.height).coerceIn(.45f, 1.8f) } ?: boxRatio(sys?.id)
        // Cartouche : le format exact de l'image du support quand elle est là.
        "media", "3d" -> model3d(sys, g)?.let { Models3d.ratio(it) } ?: g?.takeIf { mediaOf(it.sys.id) == Media.CART }?.let { covers.images[Covers.mediaKey(it.key)] }
            ?.let { (it.width.toFloat() / it.height).coerceIn(.6f, 1.8f) } ?: mediaRatio(sys?.id)
        else -> 1f
    }

    /** Le cadre de la jaquette est rond (CD ou format rond). */
    fun coverRound(sys: GameSystem?) = coverShape == "round" || (asSupport && model3d(sys) == null && mediaOf(sys?.id) == Media.DISC)

    /** Jeux montrés par leur support, en image ou en 3D. */
    val asSupport get() = coverShape == "media" || coverShape == "3d"

    /** Modèle 3D à montrer pour ce jeu, ou null (autre format, pas de modèle, ou appareil sans OpenGL). */
    fun model3d(sys: GameSystem?, g: Game? = null): String? = if (coverShape == "3d" && !Stage3d.failed) Models3d.of(sys, g?.fileName) else null

    /** Les fonds sont toujours cadrés pour l'écran tenu à l'horizontale ; à la verticale, ils sont rognés sur les côtés. */
    fun bgRatio() = if (screenRatio >= 1f) screenRatio else 1f / screenRatio

    fun cardRatio() = if (cardCorner == "round") 1f else when (cardShape) { "square" -> 1f; "tall" -> .75f; else -> 1.6f }

    /** Image choisie dans le sélecteur d'Android pour [target]. */
    fun onImagePicked(target: String, uri: Uri) {
        when {
            target == "home" -> addHomePicture(uri)
            target == "background" -> { crop = CropJob(uri, "bg:global", bgRatio(), "Fond d'écran (cadré pour l'écran à l'horizontale)"); }
            target.startsWith("cover:") -> {
                val key = target.removePrefix("cover:")
                when {
                    key.startsWith("logo:") -> {
                        covers.setCustom(key, uri)
                        if (nameStyle != "logo") { nameStyle = "logo"; put("names", "logo") }
                        toast = "Logo enregistré (Affichage > Noms : Logo)"
                    }
                    key.startsWith("bg:") -> crop = CropJob(uri, key, bgRatio(), "Fond d'écran (cadré pour l'écran à l'horizontale)")
                    key.startsWith("btn:") -> crop = CropJob(uri, key, 1f, "Icône du bouton ${key.removePrefix("btn:").uppercase()}", round = true)
                    key.startsWith("media:") && model3d(sys(key.removePrefix("media:").substringBefore('|'))) != null -> scope.launch {
                        // En 3D, on choisit l'image de l'étiquette : le cadre a sa forme.
                        val s = sys(key.removePrefix("media:").substringBefore('|'))
                        val m = withContext(Dispatchers.IO) { Stage3d.model(ctx, model3d(s)!!) } ?: return@launch
                        crop = CropJob(uri, key, m.labelAspect, "Image de l'étiquette", round = m.texture != null)
                    }
                    key.startsWith("media:") -> sys(key.removePrefix("media:").substringBefore('|')).let { s ->
                        crop = CropJob(uri, key, mediaRatio(s?.id), "Image du support", round = mediaOf(s?.id) == Media.DISC)
                    }
                    key.startsWith("shelf:") -> crop = CropJob(uri, key, cardRatio(), "Image de la carte")
                    else -> {
                        val s = sys(key.substringBefore('|'))
                        val ratio = if (coverShape == "box") boxRatio(s?.id) else coverRatio(null, s)
                        crop = CropJob(uri, key, ratio, "Jaquette", round = coverRound(s))
                    }
                }
            }
        }
    }

    /** Fin du recadrage : [bmp] recadrée, ou null pour garder l'image entière. */
    fun finishCrop(bmp: android.graphics.Bitmap?) {
        val job = crop ?: return
        crop = null
        if (bmp == null) covers.setCustom(job.key, job.uri) else covers.saveBitmap(job.key, bmp)
        if (job.key == "bg:global") { bg = "image"; put("bg", "image") }
        toast = "Image enregistrée"
    }

    /** Options d'image communes (carte, logo, fond) pour une console, un dossier ou un jeu. */
    private fun imageItems(base: String, cardLabel: String?): List<MenuItem> = buildList {
        if (cardLabel != null) {
            add(MenuItem("$cardLabel") { pickers.image("cover:$base") })
            if (covers.hasCustom(base)) add(MenuItem("Retirer : $cardLabel") { covers.removeCustom(base) })
        }
        add(MenuItem("Nom en image (logo)") { pickers.image("cover:logo:$base") })
        if (covers.hasCustom("logo:$base")) add(MenuItem("Retirer le logo") { covers.removeCustom("logo:$base") })
        add(MenuItem("Fond d'écran") { pickers.image("cover:bg:$base") })
        if (covers.hasCustom("bg:$base")) add(MenuItem("Retirer le fond d'écran") { covers.removeCustom("bg:$base") })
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
            addAll(imageItems(g.key, if (g.rom != null) "Jaquette" else null))
            if (g.rom != null) {
                val mk = Covers.mediaKey(g.key)
                add(MenuItem("Image du support") { pickers.image("cover:$mk") })
                if (covers.hasCustom(mk)) add(MenuItem("Retirer : Image du support") { covers.removeCustom(mk) })
                if (covers.db.ready) add(MenuItem("Corriger le jeu reconnu") {
                    text = TextDialog("Titre exact du jeu (vide : automatique)", titleFix(g.key) ?: Titles.fromFile(g.fileName)) { t ->
                        put("fix_" + g.key, t.trim()); covers.recheck(g.key)
                    }
                })
            }
            g.app?.let { a -> add(MenuItem("Ne plus considérer comme un jeu") { toggleGameTag(a) }) }
        })
    }

    private fun appMenu(a: AppEntry, extra: List<MenuItem> = emptyList()) {
        val k = a.pkg + "/" + a.activity
        showMenu(a.label, buildList {
            addAll(extra)
            val gk = "$ANDROID_ID|$k"
            add(MenuItem(if (isFav(gk)) "Retirer des favoris" else "Ajouter aux favoris") { toggleIn(FAV_ID, gk) })
            if (section != Section.HOME) add(MenuItem(if (k in home) "Retirer de l'accueil" else "Ajouter à l'accueil") { togglePin(k, a.label) })
            add(MenuItem(if (isAndroidGame(a)) "Ne plus considérer comme un jeu" else "Marquer comme jeu (section Android)") { toggleGameTag(a) })
            add(folderMenuFor("$ANDROID_ID|$k", a.label))
            add(MenuItem("Infos de l'appli") {
                Repo.start(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}")))
            })
        })
    }

    private fun homeMenu(it: HomeItem) {
        if (it == HomeItem.Add) return addHomeMenu()
        val common = buildList {
            add(MenuItem("Déplacer") { startMove(Moving("home")) })
            add(MenuItem("Retirer de l'accueil") { removeHome(it) })
            if (it is HomeItem.Widget || it is HomeItem.Picture) add(MenuItem("Taille : ${it.span} case${if (it.span > 1) "s" else ""} (changer)") {
                put("span_${it.key}", if (it.span >= cols(HOME_COLS)) 1 else it.span + 1); home = home.toList()
            })
        }
        when (it) {
            is HomeItem.GameItem -> if (it.resume) showMenu("Reprendre · ${it.game.title}", common) else gameMenu(it.game, common)
            is HomeItem.App -> appMenu(it.app, common)
            is HomeItem.ShelfItem -> showMenu(it.label, common)
            is HomeItem.Widget -> showMenu(it.label, common)
            is HomeItem.Picture -> showMenu("Image", common)
            is HomeItem.Action -> showMenu(it.label, common)
            HomeItem.Add -> {}
        }
    }

    /** Lancement d'un jeu : la façon de passer le jeu à l'émulateur, et l'accès aux fichiers de l'émulateur. */
    private fun launchItems(sys: GameSystem): List<MenuItem> = buildList {
        val r = Repo.resolve(ctx, sys, emuChoice(sys))
        val cur = prefs.getString("launch_${sys.id}", "auto") ?: "auto"
        if (r?.startsWith("pkg:") == true) {
            val pkg = r.removePrefix("pkg:")
            add(MenuItem("Façon de lancer les jeux (${Repo.LAUNCH_MODES.firstOrNull { it.first == cur }?.second?.substringBefore(" (") ?: "Automatique"})") {
                showMenu("Façon de lancer les jeux ${sys.short}", Repo.LAUNCH_MODES.map { (k, l) ->
                    MenuItem((if (k == cur) "✓ " else "") + l) {
                        put("launch_${sys.id}", k)
                        toast = "Si l'émulateur s'ouvre sans le jeu, essayez une autre façon"
                    }
                })
            })
        }
        val pkg = r?.removePrefix("pkg:")?.takeIf { r.startsWith("pkg:") } ?: if (r?.startsWith("ra:") == true) Repo.retroArch(ctx) else null
        if (pkg != null) add(MenuItem("Accès aux fichiers de ${Repo.appLabel(ctx, pkg)}") {
            if (!Repo.openFileAccess(ctx, pkg)) toast = "Réglage indisponible sur cet appareil"
        })
    }

    private fun shelfMenu(s: Shelf) {
        when (s) {
            is Shelf.Sys -> showMenu(s.name, buildList {
                if (s.sys.id != ANDROID_ID) {
                    add(MenuItem("Changer d'émulateur (${emuLabels[s.id] ?: "aucun"})") { emulatorMenu(s.sys) })
                    add(MenuItem(if (folder(s.sys.id) == null) "Choisir le dossier des jeux" else "Changer le dossier des jeux") { pickers.folder(s.sys.id) })
                    folder(s.id)?.let { u -> add(MenuItem("Rescanner « ${Repo.folderLabel(u)} »") { scan(s.sys, u) }) }
                    launchItems(s.sys).forEach(::add)
                }
                add(MenuItem("Renommer") { text = TextDialog("Nouveau nom pour « ${s.name} »", s.name) { n -> if (n.isNotBlank()) editSystem(s.id, name = n.trim()) } })
                add(MenuItem("Changer la couleur") { openColorPick("Couleur de « ${s.name} »", s.color) { c -> editSystem(s.id, color = c) } })
                addAll(imageItems("shelf:${s.id}", "Image de la carte"))
                add(MenuItem("Déplacer") { startMove(Moving("systems")) })
                if (customSystems.any { it.id == s.id }) {
                    add(MenuItem("Types de fichiers (${s.sys.extensions.joinToString(", ").ifEmpty { "tous" }})") {
                        text = TextDialog("Extensions des jeux, séparées par des virgules (vide : tous les fichiers)", s.sys.extensions.joinToString(", ")) { ext ->
                            val e = parseExt(ext)
                            customSystems = customSystems.map { if (it.id == s.id) it.copy(extensions = e) else it }
                            saveCustomSystems()
                            sys(s.id)?.let { ns -> folder(s.id)?.let { scan(ns, it) } }
                        }
                    })
                    add(MenuItem("Supprimer la plateforme") {
                        customSystems = customSystems.filter { it.id != s.id }; saveCustomSystems()
                        saveSystems(systemIds - s.id); shelfSel = shelfSel.coerceAtMost(systemIds.lastIndex)
                        toast = "${s.name} supprimée"
                    })
                }
                if (systemIds.size > 1) add(MenuItem("Masquer la plateforme") {
                    saveSystems(systemIds - s.id); shelfSel = shelfSel.coerceAtMost(systemIds.lastIndex)
                    toast = "${s.name} masquée (Paramètres › Plateformes pour la remettre)"
                })
            })
            is Shelf.Folder -> showMenu(s.name, buildList {
                add(MenuItem("Renommer") { text = TextDialog("Renommer « ${s.name} »", s.name) { n -> if (n.isNotBlank()) editFolder(s.id) { it.copy(name = n.trim()) } } })
                add(MenuItem("Ajouter des jeux ou des applis") { addToFolderMenu(s.id) })
                add(MenuItem("Changer la couleur") { openColorPick("Couleur de « ${s.name} »", s.color) { c -> editFolder(s.id) { it.copy(color = c) } } })
                addAll(imageItems("shelf:${s.id}", "Image de la carte"))
                add(MenuItem("Déplacer") { startMove(Moving("folders")) })
                if (s.id != FAV_ID) add(MenuItem("Supprimer le dossier") {
                    saveFolders(folders.filter { it.id != s.id }); shelfSel = (shelfSel - 1).coerceAtLeast(0); open = null
                    toast = "Dossier supprimé (les jeux restent sur la console)"
                })
            })
            Shelf.Recent -> showMenu(s.name, listOf(MenuItem("Effacer l'historique") { recent = emptyList(); put("recent", "") }) + imageItems("shelf:recent", "Image de la carte"))
            Shelf.NewFolder -> newFolder(null)
            Shelf.AddSystem -> addSystemMenu()
        }
    }

    // ---------- Roue des couleurs ----------
    fun openColorPick(title: String, initial: Long, ok: (Long) -> Unit) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(initial.toInt(), hsv)
        pickH = hsv[0]; pickS = hsv[1]; pickV = hsv[2]
        colorPick = ColorPick(title, initial, ok)
    }

    /** Choisir une couleur prédéfinie dans la fenêtre de la roue. */
    fun setPickColor(c: Long) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(c.toInt(), hsv)
        pickH = hsv[0]; pickS = hsv[1]; pickV = hsv[2]
    }

    /** Couleur prédéfinie égale à la couleur en cours, ou -1. */
    fun pickPaletteIndex() = PALETTE.indexOfFirst { (it.second and 0xFFFFFF) == (pickedColor() and 0xFFFFFF) }

    private fun paletteStep(d: Int) {
        val i = pickPaletteIndex()
        val n = if (i < 0) (if (d > 0) 0 else PALETTE.lastIndex) else (i + d + PALETTE.size) % PALETTE.size
        setPickColor(PALETTE[n].second)
    }

    fun pickedColor(): Long = android.graphics.Color.HSVToColor(floatArrayOf(pickH, pickS, pickV)).toLong() and 0xFFFFFFFFL

    private fun colorInput(a: Act) {
        val p = colorPick ?: return
        when (a) {
            Act.LEFT -> pickH = (pickH + 350f) % 360f
            Act.RIGHT -> pickH = (pickH + 10f) % 360f
            Act.UP -> pickS = (pickS + .1f).coerceAtMost(1f)
            Act.DOWN -> pickS = (pickS - .1f).coerceAtLeast(0f)
            Act.L -> pickV = (pickV - .1f).coerceAtLeast(0f)
            Act.R -> pickV = (pickV + .1f).coerceAtMost(1f)
            Act.A, Act.LONG -> { colorPick = null; p.ok(pickedColor()) }
            Act.B, Act.START -> colorPick = null
            Act.X -> paletteStep(-1)
            Act.Y -> paletteStep(1)
            else -> {}
        }
    }

    // ---------- Paramètres ----------
    private fun choice(label: String, key: String, get: () -> String, set: (String) -> Unit, opts: List<Pair<String, String>>, after: () -> Unit = {}) =
        SRow.Choice(label, get, { set(it); put(key, it); after() }, opts)

    private fun toggle(label: String, key: String, get: () -> Boolean, set: (Boolean) -> Unit, after: () -> Unit = {}) =
        SRow.Toggle(label, get, { set(it); put(key, it); after() })

    /** Liste à choix unique affichée de haut en bas : un titre, puis une ligne par option. */
    private fun radio(label: String, get: () -> String, choose: (String) -> Unit, opts: List<Pair<String, String>>): List<SRow> =
        listOf(SRow.Header(label)) + opts.map { (id, l) -> SRow.Opt(l, { get() == id }) { choose(id) } }

    private fun chooseBg(id: String) {
        when (id) {
            "image" -> if (covers.hasCustom("bg:global")) { bg = "image"; put("bg", "image") } else pickers.image("background")
            "video" -> if (bgVideo != null) { bg = "video"; put("bg", "video") } else pickers.video()
            else -> { bg = id; put("bg", id) }
        }
    }

    private fun customButtonsMenu() = showMenu("Icônes personnalisées", listOf("a" to "A (valider)", "b" to "B (retour)", "x" to "X", "y" to "Y", "l" to "L", "r" to "R").map { (k, l) ->
        MenuItem((if (covers.hasCustom("btn:$k")) "✓ " else "") + "Bouton $l") {
            buttons = "custom"; put("buttons", "custom")
            pickers.image("cover:btn:$k")
        }
    } + MenuItem("Retirer les icônes personnalisées") {
        listOf("a", "b", "x", "y", "l", "r").forEach { covers.removeCustom("btn:$it") }
        buttons = "xbox"; put("buttons", "xbox")
    })

    val settingsCats: List<SCat> = listOf(
        SCat("Affichage", "display", listOf(
            choice("Onglets du haut", "tabs", { tabStyle }, { tabStyle = it }, listOf("both" to "Icônes et texte", "icons" to "Icônes", "text" to "Texte")),
            choice("Menu des émulateurs", "menu_mode", { menuMode }, { menuMode = it; open = null }, listOf("carousel" to "Carrousel", "xmb" to "PSP (XMB)", "grid" to "Grille")),
            // Un seul réglage pour le format et les coins des cartes des consoles.
            SRow.Choice("Forme des consoles", { if (cardCorner == "round") "round" else "$cardShape/$cardCorner" }, { v ->
                if (v == "round") cardCorner = "round" else { cardShape = v.substringBefore('/'); cardCorner = v.substringAfter('/') }
                put("card_shape", cardShape); put("card_corner", cardCorner)
            }, listOf(
                "wide/rounded" to "Rectangle arrondi", "wide/square" to "Rectangle", "square/rounded" to "Carré arrondi",
                "square/square" to "Carré", "tall/rounded" to "Portrait arrondi", "tall/square" to "Portrait", "round" to "Rond",
            )),
            choice("Style des consoles", "card_style", { cardStyle }, { cardStyle = it }, listOf("color" to "Couleur", "sober" to "Sobre", "outline" to "Contour")),
            choice("Affichage des jeux", "games_layout", { gamesLayout }, { gamesLayout = it }, listOf("list" to "Liste", "grid" to "Grille", "carousel" to "Carrousel")),
            choice("Format des jeux", "cover_shape", { coverShape }, { coverShape = it }, listOf(
                "box" to "Jaquette", "3d" to "Support (cartouche, CD, UMD)", "rsquare" to "Carré arrondi", "square" to "Carré", "round" to "Rond",
            )) { if (asSupport && !covers.db.ready) toast = "Pour les vraies images : Jeux et plateformes > Base des supports" },
            choice("Mouvement des supports 3D", "motion_3d_v2", { motion3d }, { motion3d = it }, listOf("spin" to "Tour complet (lent)", "still" to "Immobile")),
            choice("Insertion dans la console au lancement", "insert_3d", { insert3d.toString() }, { insert3d = it == "true" }, listOf("true" to "Oui (supports 3D)", "false" to "Non")),
            choice("Noms des plateformes et des jeux", "names", { nameStyle }, { nameStyle = it }, listOf("text" to "Texte", "logo" to "Logo (image) si disponible")),
            toggle("Fiche du jeu à côté de la liste", "game_sheet", { gameSheet }, { gameSheet = it }),
            choice("Taille des éléments", "size", { this@LauncherState.size }, { this@LauncherState.size = it }, listOf("s" to "Petite", "m" to "Moyenne", "l" to "Grande")),
            choice("Forme des icônes", "shape", { shape }, { shape = it }, listOf("rounded" to "Carré arrondi", "square" to "Carré", "round" to "Rond")),
            toggle("Indications des boutons", "hints", { hints }, { hints = it }),
        )),
        SCat("Thème", "theme", listOf(
            choice("Style de l'interface", "look", { look }, { look = it; Theme.set(it) }, listOf("ink" to "Dessiné", "punk" to "BD", "aero" to "Aero", "clean" to "Clair", "dark" to "Sombre")),
            SRow.Colors("Couleur principale (sélection, boutons)", { accent }, { accent = it; put("accent", it) }, ACCENTS) {
                openColorPick("Couleur principale", accentColor()) { c -> accent = hexColor(c); put("accent", accent) }
            },
            SRow.Colors("Couleur du texte", { textColor }, { textColor = it; put("text_color", it) }, TEXT_COLORS) {
                openColorPick("Couleur du texte", textColorValue()) { c -> textColor = hexColor(c); put("text_color", textColor) }
            },
            choice("Taille du texte", "text_size", { textSize }, { textSize = it }, listOf("s" to "Petite", "m" to "Normale", "l" to "Grande", "xl" to "Très grande")),
        ) + radio("Fond d'écran", { bg }, ::chooseBg, listOf(
            "tint" to "Couleur de la console sélectionnée", "night" to "Nuit", "squares" to "Carreaux animés", "dots" to "Points animés",
            "image" to "Image", "video" to "Vidéo",
        )) + listOf(
            SRow.Action("Changer l'image de fond") { pickers.image("background") },
            SRow.Action("Changer la vidéo de fond") { pickers.video() },
            SRow.Action("Aperçu du fond", { "cache les paramètres" }) { previewBg = true },
        )),
        SCat("Jeux et plateformes", "games", listOf(
            SRow.Action("Ajouter ou créer une plateforme", { "${systemIds.size} affichées" }) { addSystemMenu() },
            SRow.Action("Rescanner les jeux et les applis") { rescan() },
            toggle("Télécharger les jaquettes", "download", { download }, { download = it; covers.download = it }),
            SRow.Action("Base des supports et jaquettes", { dbProgress ?: if (covers.db.ready) "mettre à jour (Wi‑Fi conseillé)" else "télécharger (Wi‑Fi conseillé)" }) { updateMediaDb() },
            SRow.Action("Réessayer les jaquettes manquantes") { covers.retryMissing(); toast = "Nouvelle recherche des jaquettes" },
            SRow.Note("Astuce", "maintenez sur une plateforme, un dossier ou un jeu pour changer l'émulateur, le nom, la couleur et les images."),
        )),
        SCat("Sons", "sound", listOf(
            SRow.Level("Effets sonores", { sfxLevel }, { sfxLevel = it; put("sfx", it) }),
            SRow.Action("Musique de fond", { musicUri?.let { Repo.fileName(ctx, it) } ?: "Aucune" }) { pickers.audio() },
            SRow.Level("Volume de la musique", { musicLevel }, { musicLevel = it; put("music_level", it); music.set(musicUri, it) }),
            SRow.Action("Retirer la musique") { setMusic(null) },
        )),
        SCat("Manette", "pad", listOf(
            choice("Disposition des boutons", "layout", { layout }, { layout = it; if (keymap.isNotEmpty()) resetKeymap() }, listOf("nintendo" to "Nintendo (A à droite)", "xbox" to "Xbox (A en bas)")),
            SRow.Action("Reconfigurer les touches", { if (keymap.isEmpty()) "par défaut" else "personnalisées" }) { startRemap() },
            SRow.Action("Remettre les touches par défaut") { resetKeymap() },
            choice("Icônes des boutons", "buttons", { buttons }, { buttons = it }, listOf("xbox" to "Xbox", "nintendo" to "Nintendo", "ps" to "PlayStation", "custom" to "Personnalisées")),
            SRow.Action("Icônes personnalisées", { "vos propres images" }) { customButtonsMenu() },
        )),
        SCat("Double écran", "dual", listOf(
            choice("Second écran", "screen2", { screen2 }, { screen2 = it }, listOf("details" to "Fiche détaillée", "nav" to "Navigation tactile", "off" to "Désactivé")) { dual?.refresh() },
            choice("Méthode d'affichage", "screen2_method", { screen2Method }, { screen2Method = it }, listOf("auto" to "Automatique", "window" to "Fenêtre", "activity" to "Activité")) { dual?.stop(); dual?.start() },
            SRow.Action("Écran détecté", { secondDisplay ?: "Aucun" }) { dual?.refresh() },
        )),
        SCat("Système", "system", listOf(
            SRow.Action("Définir Kapsul comme launcher") { Repo.start(ctx, Intent(Settings.ACTION_HOME_SETTINGS)) },
            SRow.Action("Réglages Android") { Repo.start(ctx, Intent(Settings.ACTION_SETTINGS)) },
            SRow.Action("Version", { VERSION }) { },
        )),
    )

    /** Lignes de la catégorie ouverte. */
    val settingsRows: List<SRow> get() = settingsCats[setCat].rows

    /** Ligne qu'on peut sélectionner (les titres et les notes ne le sont pas). */
    fun selectable(r: SRow) = r !is SRow.Header && r !is SRow.Note

    /** Bouton ← des paramètres (même place que l'engrenage) : revient aux sections, puis ferme. */
    fun settingsBack() { if (setInRows) setInRows = false else settingsOpen = false }

    fun catCols() = if (portrait) 2 else 4

    fun setMusic(uri: Uri?) {
        musicUri = uri
        if (uri == null) prefs.edit().remove("music").apply() else put("music", uri.toString())
        music.set(uri, musicLevel)
        music.resume()
    }

    fun setVideo(uri: Uri) {
        bgVideo = uri; put("bg_video", uri.toString())
        bg = "video"; put("bg", "video")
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
            is SRow.Level -> if (!activate) r.set((r.get() + d).coerceIn(0, 10))
            is SRow.Action -> if (activate) r.run()
            is SRow.Opt -> if (activate) r.choose()
            is SRow.Header, is SRow.Note -> {}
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

    /** Ligne sélectionnable suivante (les titres de groupe sont sautés). */
    private fun nextRow(from: Int, d: Int): Int {
        val rows = settingsRows
        var i = from + d
        while (i in rows.indices && !selectable(rows[i])) i += d
        return if (i in rows.indices) i else from
    }

    private fun settingsInput(a: Act) {
        if (!setInRows) {
            when (a) {
                Act.A, Act.LONG -> { setInRows = true; setSel = nextRow(-1, 1) }
                Act.B, Act.START -> settingsOpen = false
                Act.UP, Act.DOWN, Act.LEFT, Act.RIGHT -> setCat = move(setCat, a, catCols(), settingsCats.size)
                else -> {}
            }
            return
        }
        val rows = settingsRows
        val r = rows.getOrNull(setSel) ?: return
        val adjustable = r is SRow.Choice || r is SRow.Level || r is SRow.Colors
        when (a) {
            Act.UP -> setSel = nextRow(setSel, -1)
            Act.DOWN -> setSel = nextRow(setSel, 1)
            Act.LEFT -> if (adjustable) changeRow(r, -1, false)
            Act.RIGHT -> if (adjustable) changeRow(r, 1, false)
            Act.A, Act.LONG -> changeRow(r, 1, true)
            Act.B -> setInRows = false
            Act.START -> settingsOpen = false
            else -> {}
        }
    }

    // ---------- Entrées ----------
    /** Taille des éléments → nombre de colonnes des grilles. */
    fun cols(base: Int): Int {
        val c = when (size) { "s" -> base + 1; "l" -> base - 1; else -> base }
        return if (portrait) (c / 2).coerceAtLeast(2) else c
    }

    private fun signature() = listOf(section, tab, shelfSel, open?.id, game, homeSel, appSel, setSel, setCat, setInRows, menuSel, menu, settingsOpen, xmbSel.toMap(), home, systemIds, pickSel, picker).hashCode()

    fun input(a: Act) {
        inserting?.let { g ->
            if (a == Act.A) finishInsert(g) else if (a == Act.B) inserting = null
            return
        }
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
        if (crop != null) { if (a == Act.B) crop = null else cropInput?.invoke(a); return }
        if (colorPick != null) return colorInput(a)
        if (picker != null && menu == null) return pickerInput(a)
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
        if (previewBg) { previewBg = false; return }
        if (settingsOpen) return settingsInput(a)
        when (a) {
            Act.START -> { openSettings(); return }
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

    fun openSettings() {
        settingsOpen = true; setInRows = false; previewBg = false
    }

    /** Recadrage : la croix déplace l'image, L / R zooment, A valide (fourni par l'écran de recadrage). */
    var cropInput: ((Act) -> Unit)? = null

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
            Act.X -> it?.takeIf { i -> i != HomeItem.Add }?.let(::removeHome)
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
            else -> appSel = move(appSel, a, cols(APP_COLS), list.size)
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
        val n = gameSlots(s)
        val g = list.getOrNull(game)
        val plus = hasPlus(s) && game == list.size
        val cl = if (gamesLayout == "grid") cols(6) else 1
        when (a) {
            Act.A -> if (plus) addGamesMenu(s) else g?.let(::launch)
            Act.B -> open = null
            Act.X -> g?.let { toggleIn(FAV_ID, it.key) }
            Act.Y -> {
                gamesLayout = when (gamesLayout) { "list" -> "grid"; "grid" -> "carousel"; else -> "list" }
                put("games_layout", gamesLayout)
            }
            Act.LONG -> if (plus) addGamesMenu(s) else g?.let { gameMenu(it) } ?: shelfMenu(s)
            Act.LEFT, Act.RIGHT -> when (gamesLayout) {
                "carousel" -> game = move(game, a, 1, n)
                "grid" -> game = move(game, a, cl, n)
                else -> {}
            }
            Act.UP, Act.DOWN -> if (gamesLayout != "carousel") game = move(game, a, cl, n)
            else -> {}
        }
    }

    // ---------- Toucher (écran 1 ou 2) ----------
    /** Toucher l'élément i de la liste affichée : le sélectionner, ou l'ouvrir s'il l'est déjà. */
    fun touch(i: Int) {
        when {
            menu != null -> { if (menuSel == i) input(Act.A) else menuSel = i }
            picker != null -> { pickSel = i; pickItems().getOrNull(i)?.let(::choose) }
            moving != null -> moveTo(i)
            settingsOpen -> {
                if (!setInRows) { setCat = i; setInRows = true; setSel = nextRow(-1, 1) }
                // Premier toucher : sélectionner ; deuxième : modifier.
                else settingsRows.getOrNull(i)?.let { r -> if (!selectable(r)) Unit else if (setSel == i) input(Act.A) else setSel = i }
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
        if (moving != null || menu != null || picker != null) return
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
