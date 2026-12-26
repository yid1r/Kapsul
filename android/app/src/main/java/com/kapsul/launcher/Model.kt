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
)

val RETROARCH = listOf("com.retroarch.aarch64", "com.retroarch", "com.retroarch.ra32")

const val ANDROID_ID = "android"

val SYSTEMS = listOf(
    GameSystem(ANDROID_ID, "Jeux Android", "Android", "Google", 0xFF2FBF71, emptySet(), emptyList()),
    GameSystem("psp", "PSP", "PSP", "Sony", 0xFF4A6FA0, setOf("iso", "cso", "chd", "pbp"), listOf("org.ppsspp.ppssppgold", "org.ppsspp.ppsspp")),
    GameSystem("ps2", "PlayStation 2", "PS2", "Sony", 0xFF2D5BD8, setOf("iso", "chd", "cso", "bin"), listOf("xyz.aethersx2.android")),
    GameSystem("gc", "GameCube / Wii", "GameCube", "Nintendo", 0xFF6C4FD0, setOf("iso", "gcm", "rvz", "wbfs", "ciso"), listOf("org.dolphinemu.dolphinemu")),
    GameSystem("psx", "PlayStation", "PS1", "Sony", 0xFF8A919C, setOf("chd", "cue", "pbp", "m3u", "iso"), listOf("com.github.stenzek.duckstation")),
    GameSystem("nds", "Nintendo DS", "DS", "Nintendo", 0xFF8D97A5, setOf("nds", "zip"), listOf("me.magnum.melonds")),
    GameSystem("3ds", "Nintendo 3DS", "3DS", "Nintendo", 0xFFC8102E, setOf("3ds", "cci", "cia", "3dsx"), listOf("org.azahar_emu.azahar", "io.github.lime3ds.android")),
    GameSystem("dc", "Dreamcast", "Dreamcast", "Sega", 0xFFE86A1C, setOf("chd", "gdi", "cdi"), listOf("com.flycast.emulator")),
    GameSystem("gba", "Game Boy Advance", "GBA", "Nintendo", 0xFF4B3AA6, setOf("gba", "zip"), RETROARCH,
        listOf("mgba" to "mGBA", "vbam" to "VBA-M", "gpsp" to "gpSP")),
    GameSystem("snes", "Super Nintendo", "SNES", "Nintendo", 0xFF7D73C3, setOf("sfc", "smc", "zip"), RETROARCH,
        listOf("snes9x" to "Snes9x", "snes9x2010" to "Snes9x 2010", "bsnes" to "bsnes")),
    GameSystem("md", "Mega Drive", "Mega Drive", "Sega", 0xFFC9302C, setOf("md", "gen", "smd", "bin", "zip"), RETROARCH,
        listOf("genesis_plus_gx" to "Genesis Plus GX", "picodrive" to "PicoDrive")),
)

class AppEntry(val label: String, val pkg: String, val activity: String, val isGame: Boolean) {
    var icon by mutableStateOf<ImageBitmap?>(null)
}

data class Rom(val title: String, val fileName: String, val uri: Uri)

sealed interface HomeItem {
    val label: String
    data class App(val app: AppEntry) : HomeItem { override val label get() = app.label }
    data class Action(override val label: String, val action: String) : HomeItem
}

enum class Section(val label: String) { HOME("Accueil"), EMU("Émulateurs"), APPS("Applis") }

enum class Act { UP, DOWN, LEFT, RIGHT, A, B, X, Y, L, R, START, LONG }
