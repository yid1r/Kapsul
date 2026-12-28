package com.kapsul.launcher

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap

/**
 * Une plateforme. `emulators` : applis autonomes connues (essayées dans l'ordre en mode automatique),
 * `cores` : cœurs RetroArch proposés (nom du fichier sans « _libretro_android.so »).
 */
data class GameSystem(
    val id: String,
    val name: String,
    val short: String,
    val maker: String,
    val color: Long,
    val extensions: Set<String>,
    val emulators: List<String> = emptyList(),
    val cores: List<Pair<String, String>> = emptyList(),
    /** Dépôt libretro-thumbnails des jaquettes de cette plateforme. */
    val thumbs: String = "",
)

val RETROARCH = listOf("com.retroarch.aarch64", "com.retroarch", "com.retroarch.ra32")

const val ANDROID_ID = "android"

private fun c(vararg p: Pair<String, String>) = p.toList()

/** Plateformes affichées par défaut. */
val BASE_SYSTEMS = listOf(
    GameSystem(ANDROID_ID, "Jeux Android", "Android", "Google", 0xFF2FBF71, emptySet()),
    GameSystem("psp", "PSP", "PSP", "Sony", 0xFF4A6FA0, setOf("iso", "cso", "chd", "pbp"), listOf("org.ppsspp.ppssppgold", "org.ppsspp.ppsspp"), c("ppsspp" to "PPSSPP"), "Sony_-_PlayStation_Portable"),
    GameSystem("ps2", "PlayStation 2", "PS2", "Sony", 0xFF2D5BD8, setOf("iso", "chd", "cso", "bin"), listOf("xyz.aethersx2.android", "xyz.aethersx2.custom"), thumbs = "Sony_-_PlayStation_2"),
    GameSystem("gc", "GameCube / Wii", "GameCube", "Nintendo", 0xFF6C4FD0, setOf("iso", "gcm", "rvz", "wbfs", "ciso"), listOf("org.dolphinemu.dolphinemu"), c("dolphin" to "Dolphin"), "Nintendo_-_GameCube"),
    GameSystem("psx", "PlayStation", "PS1", "Sony", 0xFF8A919C, setOf("chd", "cue", "pbp", "m3u", "iso"), listOf("com.github.stenzek.duckstation"), c("swanstation" to "SwanStation", "pcsx_rearmed" to "PCSX ReARMed"), "Sony_-_PlayStation"),
    GameSystem("nds", "Nintendo DS", "DS", "Nintendo", 0xFF8D97A5, setOf("nds", "zip"), listOf("me.magnum.melonds", "me.magnum.melonds.nightly", "com.dsemu.drastic"), c("melondsds" to "melonDS DS", "desmume" to "DeSmuME"), "Nintendo_-_Nintendo_DS"),
    GameSystem("3ds", "Nintendo 3DS", "3DS", "Nintendo", 0xFFC8102E, setOf("3ds", "cci", "cia", "3dsx"), listOf("org.azahar_emu.azahar", "io.github.lime3ds.android", "org.citra.citra_emu", "org.citra.emu"), thumbs = "Nintendo_-_Nintendo_3DS"),
    GameSystem("dc", "Dreamcast", "Dreamcast", "Sega", 0xFFE86A1C, setOf("chd", "gdi", "cdi"), listOf("com.flycast.emulator"), c("flycast" to "Flycast"), "Sega_-_Dreamcast"),
    GameSystem("gba", "Game Boy Advance", "GBA", "Nintendo", 0xFF4B3AA6, setOf("gba", "zip"), cores = c("mgba" to "mGBA", "vbam" to "VBA-M", "gpsp" to "gpSP"), thumbs = "Nintendo_-_Game_Boy_Advance"),
    GameSystem("snes", "Super Nintendo", "SNES", "Nintendo", 0xFF7D73C3, setOf("sfc", "smc", "zip"), cores = c("snes9x" to "Snes9x", "snes9x2010" to "Snes9x 2010", "bsnes" to "bsnes"), thumbs = "Nintendo_-_Super_Nintendo_Entertainment_System"),
    GameSystem("md", "Mega Drive", "Mega Drive", "Sega", 0xFFC9302C, setOf("md", "gen", "smd", "bin", "zip"), cores = c("genesis_plus_gx" to "Genesis Plus GX", "picodrive" to "PicoDrive"), thumbs = "Sega_-_Mega_Drive_-_Genesis"),
)

/** Plateformes qu'on peut ajouter depuis les paramètres. */
val EXTRA_SYSTEMS = listOf(
    GameSystem("nes", "NES", "NES", "Nintendo", 0xFFB8312F, setOf("nes", "fds", "unf", "zip"), cores = c("fceumm" to "FCEUmm", "nestopia" to "Nestopia", "mesen" to "Mesen"), thumbs = "Nintendo_-_Nintendo_Entertainment_System"),
    GameSystem("gb", "Game Boy", "Game Boy", "Nintendo", 0xFF7A8B3C, setOf("gb", "zip"), cores = c("gambatte" to "Gambatte", "sameboy" to "SameBoy", "mgba" to "mGBA"), thumbs = "Nintendo_-_Game_Boy"),
    GameSystem("gbc", "Game Boy Color", "GBC", "Nintendo", 0xFF9B3FB5, setOf("gbc", "zip"), cores = c("gambatte" to "Gambatte", "sameboy" to "SameBoy", "mgba" to "mGBA"), thumbs = "Nintendo_-_Game_Boy_Color"),
    GameSystem("n64", "Nintendo 64", "N64", "Nintendo", 0xFF1F8A4C, setOf("n64", "z64", "v64", "zip"), listOf("org.mupen64plusae.v3.fzurita"), c("mupen64plus_next" to "Mupen64Plus-Next", "parallel_n64" to "ParaLLEl N64"), "Nintendo_-_Nintendo_64"),
    GameSystem("vb", "Virtual Boy", "Virtual Boy", "Nintendo", 0xFFB01E1E, setOf("vb", "vboy", "zip"), cores = c("mednafen_vb" to "Beetle VB"), thumbs = "Nintendo_-_Virtual_Boy"),
    GameSystem("sms", "Master System", "Master System", "Sega", 0xFF2E6FD1, setOf("sms", "zip"), cores = c("genesis_plus_gx" to "Genesis Plus GX", "picodrive" to "PicoDrive"), thumbs = "Sega_-_Master_System_-_Mark_III"),
    GameSystem("gg", "Game Gear", "Game Gear", "Sega", 0xFF3A3F47, setOf("gg", "zip"), cores = c("genesis_plus_gx" to "Genesis Plus GX"), thumbs = "Sega_-_Game_Gear"),
    GameSystem("segacd", "Mega-CD", "Mega-CD", "Sega", 0xFF5A6E8C, setOf("chd", "cue", "iso"), cores = c("genesis_plus_gx" to "Genesis Plus GX", "picodrive" to "PicoDrive"), thumbs = "Sega_-_Mega-CD_-_Sega_CD"),
    GameSystem("32x", "Sega 32X", "32X", "Sega", 0xFFD9442B, setOf("32x", "zip"), cores = c("picodrive" to "PicoDrive"), thumbs = "Sega_-_32X"),
    GameSystem("saturn", "Saturn", "Saturn", "Sega", 0xFF4D5DA8, setOf("chd", "cue", "iso"), listOf("org.uoyabause.uoyabause"), c("yabasanshiro" to "YabaSanshiro", "mednafen_saturn" to "Beetle Saturn"), "Sega_-_Saturn"),
    GameSystem("pce", "PC Engine", "PC Engine", "NEC", 0xFFE0A21B, setOf("pce", "chd", "cue", "zip"), cores = c("mednafen_pce_fast" to "Beetle PCE Fast"), thumbs = "NEC_-_PC_Engine_-_TurboGrafx_16"),
    GameSystem("ngp", "Neo Geo Pocket", "NGP", "SNK", 0xFF3B8FD6, setOf("ngp", "ngc", "zip"), cores = c("mednafen_ngp" to "Beetle NeoPop"), thumbs = "SNK_-_Neo_Geo_Pocket_Color"),
    GameSystem("neogeo", "Neo Geo", "Neo Geo", "SNK", 0xFFC2A136, setOf("zip"), cores = c("fbneo" to "FinalBurn Neo"), thumbs = "SNK_-_Neo_Geo"),
    GameSystem("arcade", "Arcade", "Arcade", "Divers", 0xFFE04A8A, setOf("zip", "7z"), cores = c("fbneo" to "FinalBurn Neo", "mame2003_plus" to "MAME 2003-Plus"), thumbs = "FBNeo_-_Arcade_Games"),
    GameSystem("ws", "WonderSwan", "WonderSwan", "Bandai", 0xFF6BA3C7, setOf("ws", "wsc", "zip"), cores = c("mednafen_wswan" to "Beetle WonderSwan"), thumbs = "Bandai_-_WonderSwan_Color"),
    GameSystem("a2600", "Atari 2600", "Atari 2600", "Atari", 0xFFB5651D, setOf("a26", "bin", "zip"), cores = c("stella" to "Stella"), thumbs = "Atari_-_2600"),
    GameSystem("a7800", "Atari 7800", "Atari 7800", "Atari", 0xFF8C5A2B, setOf("a78", "zip"), cores = c("prosystem" to "ProSystem"), thumbs = "Atari_-_7800"),
    GameSystem("lynx", "Atari Lynx", "Lynx", "Atari", 0xFF5E5E5E, setOf("lnx", "zip"), cores = c("handy" to "Handy"), thumbs = "Atari_-_Lynx"),
    GameSystem("coleco", "ColecoVision", "ColecoVision", "Coleco", 0xFF444C66, setOf("col", "rom", "zip"), cores = c("gearcoleco" to "Gearcoleco"), thumbs = "Coleco_-_ColecoVision"),
    GameSystem("intv", "Intellivision", "Intellivision", "Mattel", 0xFF8A6D3B, setOf("int", "bin", "rom", "zip"), cores = c("freeintv" to "FreeIntv"), thumbs = "Mattel_-_Intellivision"),
    GameSystem("msx", "MSX", "MSX", "Microsoft", 0xFF3D7A8A, setOf("rom", "mx1", "mx2", "dsk", "zip"), cores = c("bluemsx" to "blueMSX", "fmsx" to "fMSX"), thumbs = "Microsoft_-_MSX"),
    GameSystem("amiga", "Amiga", "Amiga", "Commodore", 0xFFD05A2E, setOf("adf", "hdf", "lha", "zip"), cores = c("puae" to "PUAE"), thumbs = "Commodore_-_Amiga"),
    GameSystem("dos", "DOS", "DOS", "PC", 0xFF4A4A4A, setOf("zip", "dosz", "exe"), cores = c("dosbox_pure" to "DOSBox Pure"), thumbs = "DOS"),
    GameSystem("vita", "PS Vita", "Vita", "Sony", 0xFF2B4C9B, setOf("vpk", "zip"), listOf("org.vita3k.emulator"), thumbs = "Sony_-_PlayStation_Vita"),
)

class AppEntry(val label: String, val pkg: String, val activity: String, val isGame: Boolean) {
    var icon by mutableStateOf<ImageBitmap?>(null)
}

/** `cover` : image trouvée à côté de la ROM (même nom de fichier). */
data class Rom(val title: String, val fileName: String, val uri: Uri, val cover: Uri? = null)

/** Un jeu, ROM ou jeu Android. `key` l'identifie partout (dossiers, favoris, jaquettes, historique). */
class Game(val key: String, val sys: GameSystem, val title: String, val fileName: String, val rom: Rom?, val app: AppEntry?)

data class GameFolder(val id: String, val name: String, val color: Long, val keys: List<String>)

const val FAV_ID = "fav"
val FOLDER_COLORS = listOf(0xFFE3A913, 0xFF3F9FD6, 0xFFE0442F, 0xFF8A4FD0, 0xFF2FB37A, 0xFFD6457A, 0xFF5B8DEF)

/** Une étagère : une console, un dossier, l'historique ou l'entrée « Nouveau dossier ». */
sealed interface Shelf {
    val id: String
    val name: String
    val short: String
    val color: Long

    data class Sys(val sys: GameSystem) : Shelf {
        override val id get() = sys.id
        override val name get() = sys.name
        override val short get() = sys.short
        override val color get() = sys.color
    }

    data class Folder(val folder: GameFolder) : Shelf {
        override val id get() = folder.id
        override val name get() = folder.name
        override val short get() = folder.name
        override val color get() = folder.color
    }

    data object Recent : Shelf {
        override val id = "recent"
        override val name = "Récemment joués"
        override val short = "Récents"
        override val color = 0xFF5B6B80
    }

    /** Case « + » à la fin des consoles : ajouter ou créer une plateforme. */
    data object AddSystem : Shelf {
        override val id = "addsys"
        override val name = "Ajouter une plateforme"
        override val short = "+"
        override val color = 0xFF2A3442
    }

    data object NewFolder : Shelf {
        override val id = "new"
        override val name = "Nouveau dossier"
        override val short = "+ Nouveau"
        override val color = 0xFF2A3442
    }
}

class MenuItem(val label: String, val run: () -> Unit)
class Menu(val title: String, val items: List<MenuItem>)
class TextDialog(val title: String, val initial: String, val ok: (String) -> Unit)

/** Un élément de l'accueil. `key` : son identifiant dans la liste enregistrée (ordre choisi par l'utilisateur). */
sealed interface HomeItem {
    val label: String
    val key: String
    /** Largeur en cases de la grille. */
    val span: Int get() = 1
    data class App(val app: AppEntry, override val key: String) : HomeItem { override val label get() = app.label }
    data class Action(override val label: String, val action: String, override val key: String) : HomeItem
    data class GameItem(val game: Game, override val key: String, val resume: Boolean = false) : HomeItem {
        override val label get() = if (resume) "Reprendre" else game.title
    }
    /** Raccourci vers une console ou un dossier. */
    data class ShelfItem(val shelf: Shelf, override val key: String) : HomeItem { override val label get() = shelf.name }
    data class Widget(val id: Int, override val key: String, override val label: String, override val span: Int) : HomeItem
    /** Image ou GIF décoratif. */
    data class Picture(val file: String, override val key: String, override val span: Int) : HomeItem { override val label get() = "" }
    /** Case « + » : ajouter quelque chose à l'accueil. */
    data object Add : HomeItem { override val label = "Ajouter"; override val key = "@add" }
}

/** Raccourcis système qu'on peut ajouter à l'accueil (clé, libellé, action Android). */
val HOME_ACTIONS = listOf(
    Triple("@settings", "Réglages Android", android.provider.Settings.ACTION_SETTINGS),
    Triple("@wifi", "Wi‑Fi", android.provider.Settings.ACTION_WIFI_SETTINGS),
    Triple("@bt", "Bluetooth", android.provider.Settings.ACTION_BLUETOOTH_SETTINGS),
    Triple("@display", "Affichage", android.provider.Settings.ACTION_DISPLAY_SETTINGS),
    Triple("@launcher", "Launcher par défaut", android.provider.Settings.ACTION_HOME_SETTINGS),
)

/** Ce qu'on est en train de déplacer (consoles, dossiers, jeux d'une étagère, éléments de l'accueil). */
data class Moving(val kind: String, val shelfId: String? = null)

/**
 * Sélecteur plein écran avec recherche (applis, jeux, widgets…). `multi` : le sélecteur reste ouvert
 * et chaque élément se coche ou se décoche ; sinon il se ferme au premier choix.
 */
class PickItem(
    val key: String,
    val label: String,
    val app: AppEntry? = null,
    val game: Game? = null,
    val color: Long? = null,
    val icon: ImageBitmap? = null,
    val checked: () -> Boolean = { false },
    val run: () -> Unit,
)

class Picker(val title: String, val items: List<PickItem>, val multi: Boolean = false)

/** Recadrage d'une image choisie. `ratio` : largeur / hauteur du cadre ; `round` : cadre rond (CD). */
class CropJob(val uri: Uri, val key: String, val ratio: Float, val title: String, val round: Boolean = false)

/** Choix d'une couleur sur la roue. */
class ColorPick(val title: String, val initial: Long, val ok: (Long) -> Unit)

enum class Section(val label: String) { HOME("Accueil"), EMU("Émulateurs"), APPS("Applis") }

enum class Act { UP, DOWN, LEFT, RIGHT, A, B, X, Y, L, R, START, LONG }

/** Support d'un jeu, pour le format « Support » des jaquettes. */
enum class Media { CART, DISC, UMD, CARD }

fun mediaOf(sysId: String?): Media = when (sysId) {
    "psx", "ps2", "gc", "dc", "saturn", "segacd", "amiga", "dos" -> Media.DISC
    "psp" -> Media.UMD
    "vita", ANDROID_ID, null -> Media.CARD
    else -> Media.CART
}

/** Largeur / hauteur de la boîte d'un jeu de cette console (format le plus courant des jaquettes). */
fun boxRatio(sysId: String?): Float = when (sysId) {
    "psp", "vita" -> .58f
    "ps2", "gc", "md", "32x" -> .71f
    "nds" -> .9f
    "3ds" -> .86f
    "snes", "n64" -> 1.38f
    "nes", "a2600", "a7800", "coleco", "intv", "sms" -> .72f
    "gba", "gb", "gbc", "ngp", "ws", "vb", "gg", "lynx", "psx", "dc", "saturn", "segacd", ANDROID_ID -> 1f
    "pce" -> .86f
    else -> .75f
}

/** Largeur / hauteur du support (cartouche, disque, UMD) de cette console. */
fun mediaRatio(sysId: String?): Float = when (mediaOf(sysId)) {
    Media.DISC -> 1f
    Media.UMD -> .9f
    Media.CARD -> .85f
    Media.CART -> when (sysId) {
        "gba", "lynx" -> 1.6f
        "snes", "gg", "msx", "ws" -> 1.3f
        "n64", "nds", "3ds", "a2600" -> 1.12f
        "gb", "gbc", "ngp", "vb" -> .88f
        "nes", "md", "32x", "sms", "neogeo", "intv" -> .8f
        "pce" -> .72f
        else -> 1f
    }
}
