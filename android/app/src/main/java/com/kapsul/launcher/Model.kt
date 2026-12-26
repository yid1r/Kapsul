package com.kapsul.launcher

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap

/** Une console. `emulators` : paquets essayés dans l'ordre ; si aucun n'est installé, Android propose un choix. */
data class GameSystem(
    val id: String,
    val name: String,
    val short: String,
    val maker: String,
    val color: Long,
    val extensions: Set<String>,
    val emulators: List<String>,
    /** Cœurs RetroArch proposés (nom de fichier sans « _libretro_android.so »), le premier par défaut. */
    val cores: List<Pair<String, String>> = emptyList(),
    /** Dépôt libretro-thumbnails des jaquettes de cette console. */
    val thumbs: String = "",
)

val RETROARCH = listOf("com.retroarch.aarch64", "com.retroarch", "com.retroarch.ra32")

const val ANDROID_ID = "android"

val SYSTEMS = listOf(
    GameSystem(ANDROID_ID, "Jeux Android", "Android", "Google", 0xFF2FBF71, emptySet(), emptyList()),
    GameSystem("psp", "PSP", "PSP", "Sony", 0xFF4A6FA0, setOf("iso", "cso", "chd", "pbp"), listOf("org.ppsspp.ppssppgold", "org.ppsspp.ppsspp"), thumbs = "Sony_-_PlayStation_Portable"),
    GameSystem("ps2", "PlayStation 2", "PS2", "Sony", 0xFF2D5BD8, setOf("iso", "chd", "cso", "bin"), listOf("xyz.aethersx2.android"), thumbs = "Sony_-_PlayStation_2"),
    GameSystem("gc", "GameCube / Wii", "GameCube", "Nintendo", 0xFF6C4FD0, setOf("iso", "gcm", "rvz", "wbfs", "ciso"), listOf("org.dolphinemu.dolphinemu"), thumbs = "Nintendo_-_GameCube"),
    GameSystem("psx", "PlayStation", "PS1", "Sony", 0xFF8A919C, setOf("chd", "cue", "pbp", "m3u", "iso"), listOf("com.github.stenzek.duckstation"), thumbs = "Sony_-_PlayStation"),
    GameSystem("nds", "Nintendo DS", "DS", "Nintendo", 0xFF8D97A5, setOf("nds", "zip"), listOf("me.magnum.melonds"), thumbs = "Nintendo_-_Nintendo_DS"),
    GameSystem("3ds", "Nintendo 3DS", "3DS", "Nintendo", 0xFFC8102E, setOf("3ds", "cci", "cia", "3dsx"), listOf("org.azahar_emu.azahar", "io.github.lime3ds.android"), thumbs = "Nintendo_-_Nintendo_3DS"),
    GameSystem("dc", "Dreamcast", "Dreamcast", "Sega", 0xFFE86A1C, setOf("chd", "gdi", "cdi"), listOf("com.flycast.emulator"), thumbs = "Sega_-_Dreamcast"),
    GameSystem("gba", "Game Boy Advance", "GBA", "Nintendo", 0xFF4B3AA6, setOf("gba", "zip"), RETROARCH,
        listOf("mgba" to "mGBA", "vbam" to "VBA-M", "gpsp" to "gpSP"), "Nintendo_-_Game_Boy_Advance"),
    GameSystem("snes", "Super Nintendo", "SNES", "Nintendo", 0xFF7D73C3, setOf("sfc", "smc", "zip"), RETROARCH,
        listOf("snes9x" to "Snes9x", "snes9x2010" to "Snes9x 2010", "bsnes" to "bsnes"), "Nintendo_-_Super_Nintendo_Entertainment_System"),
    GameSystem("md", "Mega Drive", "Mega Drive", "Sega", 0xFFC9302C, setOf("md", "gen", "smd", "bin", "zip"), RETROARCH,
        listOf("genesis_plus_gx" to "Genesis Plus GX", "picodrive" to "PicoDrive"), "Sega_-_Mega_Drive_-_Genesis"),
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

sealed interface HomeItem {
    val label: String
    data class App(val app: AppEntry) : HomeItem { override val label get() = app.label }
    data class Action(override val label: String, val action: String) : HomeItem
    data class GameItem(val game: Game, val resume: Boolean = false) : HomeItem {
        override val label get() = if (resume) "Reprendre" else game.title
    }
}

enum class Section(val label: String) { HOME("Accueil"), EMU("Émulateurs"), APPS("Applis") }

enum class Act { UP, DOWN, LEFT, RIGHT, A, B, X, Y, L, R, START, LONG }
