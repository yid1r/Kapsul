package com.kapsul.launcher

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Parcourt les écrans principaux à la manette et enregistre une capture de chacun
 * dans build/screens/. Sert à vérifier que rien ne plante et que tout s'affiche.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [32], qualifiers = "w960dp-h540dp-land-xhdpi")
class ScreensTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val st get() = Kapsul.state!!

    private fun shot(name: String) {
        rule.mainClock.autoAdvance = false
        repeat(3) {
            rule.mainClock.advanceTimeBy(400)
            org.robolectric.shadows.ShadowLooper.idleMainLooper(400, java.util.concurrent.TimeUnit.MILLISECONDS)
        }
        var bmp: Bitmap? = null
        rule.runOnUiThread {
            val v = rule.activity.window.decorView
            bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(android.graphics.Canvas(it)) }
        }
        val dir = File("build/screens").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp!!.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Jeux fictifs : le test n'a pas de vraies ROMs. */
    private fun sampleData() = rule.runOnUiThread {
        val ctx = rule.activity
        ctx.getSharedPreferences("kapsul", 0).edit()
            .putString("folder_gba", "content://com.android.externalstorage.documents/tree/primary%3AROMs%2Fgba")
            .putString("folder_psp", "content://com.android.externalstorage.documents/tree/primary%3AROMs%2Fpsp").apply()
        fun rom(sys: String, file: String) = Rom(Repo.cleanTitle(file), file, android.net.Uri.parse("content://x/$sys/${android.net.Uri.encode(file)}"))
        st.download = false; st.covers.download = false
        st.roms["gba"] = listOf("Advance Wars (USA).gba", "Golden Sun (USA, Europe).gba", "Metroid Fusion (USA).gba", "Pokemon - Emerald Version (USA, Europe).gba", "Mario Kart - Super Circuit (USA).gba").map { rom("gba", it) }
        st.roms["psp"] = listOf("Daxter (USA).iso", "Lumines (USA).iso", "Monster Hunter Freedom Unite (USA).iso", "Tekken 6 (USA).iso").map { rom("psp", it) }
        st.toggleIn(FAV_ID, "gba|" + st.roms["gba"]!![3].uri)
        st.toggleIn(FAV_ID, "psp|" + st.roms["psp"]!![0].uri)
        st.recent = listOf("psp|" + st.roms["psp"]!![2].uri, "gba|" + st.roms["gba"]!![1].uri)
        st.togglePin("gba|" + st.roms["gba"]!![3].uri, "Pokémon")
        st.apps = listOf(
            AppEntry("Asphalt", "com.ex.asphalt", "Main", true), AppEntry("Musique", "com.ex.music", "Main", false),
            AppEntry("Navigateur", "com.ex.web", "Main", false), AppEntry("Notes", "com.ex.notes", "Main", false),
        )
        st.toast = null
    }

    private fun press(vararg acts: Act) = acts.forEach { a -> rule.runOnUiThread { st.input(a) }; rule.mainClock.advanceTimeBy(400) }

    @Test
    fun screens() {
        sampleData()
        shot("01-carrousel")
        press(Act.RIGHT)
        shot("02-carrousel-psp")
        press(Act.A)
        shot("03-jeux-psp-liste")
        press(Act.Y, Act.RIGHT)
        shot("04-jeux-psp-jaquettes")
        press(Act.LONG)
        shot("05-menu-jeu")
        press(Act.B, Act.B, Act.Y)
        shot("06-dossiers")
        rule.runOnUiThread { st.menuMode = "xmb"; st.tab = "consoles"; st.shelfSel = 8 }
        press(Act.DOWN)
        shot("07-mode-psp")
        rule.runOnUiThread { st.menuMode = "grid"; st.cardStyle = "sober"; st.bg = "squares"; st.cardShape = "square" }
        shot("08-grille-carree")
        press(Act.START)
        shot("09-parametres")
        press(Act.DOWN, Act.A)
        shot("10-parametres-theme")
        press(Act.LEFT, Act.LEFT)
        rule.runOnUiThread { st.openColorPick("Couleur de sélection", 0xFF3FB0FF) { c -> st.accent = hexColor(c) } }
        shot("11-roue-couleurs")
        press(Act.RIGHT, Act.RIGHT, Act.A, Act.B, Act.B)
        rule.runOnUiThread { st.menuMode = "carousel"; st.cardStyle = "color"; st.bg = "tint"; st.cardShape = "wide"; st.shelfSel = 3 }
        press(Act.A)
        shot("12-choix-emulateur")
        press(Act.B, Act.L, Act.L)
        shot("13-applis")
        press(Act.LONG)
        shot("14-menu-appli")
        press(Act.DOWN, Act.A, Act.R)
        shot("15-accueil")
        rule.runOnUiThread { st.hints = false }
        press(Act.LONG)
        shot("16-menu-accueil")
        press(Act.A, Act.RIGHT)
        shot("17-deplacement-accueil")
        press(Act.A)
    }

    /** Ordre personnalisé, plateformes et applis marquées comme jeux. */
    @Test
    fun ordering() {
        sampleData()
        rule.runOnUiThread {
            // Déplacer PSP après PS2.
            st.shelfSel = 1
            st.input(Act.LONG)
            val i = st.menu!!.items.indexOfFirst { it.label == "Déplacer" }
            st.menuSel = i; st.input(Act.A)
            check(st.moving?.kind == "systems")
            st.input(Act.RIGHT); st.input(Act.A)
            check(st.systemIds.take(3) == listOf("android", "ps2", "psp")) { st.systemIds.toString() }
            check(st.moving == null)
            // Déplacer le 1er jeu GBA en 3e position.
            st.shelfSel = st.systemIds.indexOf("gba"); st.input(Act.A)
            check(st.open?.id == "gba")
            st.input(Act.LONG)
            st.menuSel = st.menu!!.items.indexOfFirst { it.label == "Déplacer" }; st.input(Act.A)
            st.input(Act.DOWN); st.input(Act.DOWN); st.input(Act.A)
            val titles = st.gamesOf(st.open!!).map { it.title }
            check(titles.indexOf("Advance Wars") == 2) { titles.toString() }
            // Une appli marquée comme jeu apparaît dans Android.
            st.input(Act.B)
            check(st.gamesOf(st.systems[0]).none { it.title == "Notes" })
            st.section = Section.APPS; st.appSel = st.filteredApps().indexOfFirst { it.label == "Notes" }
            st.input(Act.LONG)
            st.menuSel = st.menu!!.items.indexOfFirst { it.label.startsWith("Marquer comme jeu") }; st.input(Act.A)
            check(st.gamesOf(st.systems[0]).any { it.title == "Notes" })
            // Disposition Nintendo : les icônes suivent.
            st.layout = "nintendo"
            check(st.nintendoLayout)
        }
    }

    /** Écran 2 : on remplace le contenu de l'activité par l'interface du second écran. */
    @Test
    fun secondScreen() {
        rule.mainClock.autoAdvance = false
        sampleData()
        rule.runOnUiThread {
            st.section = Section.EMU; st.tab = "consoles"; st.shelfSel = 1; st.open = Shelf.Sys(st.systems[1]); st.game = 2
            rule.activity.setContent { SecondScreenUi(st) }
        }
        shot("12-ecran2-fiche-jeu")
        rule.runOnUiThread { st.open = null; st.shelfSel = 8 }
        shot("13-ecran2-fiche-console")
        rule.runOnUiThread { st.screen2 = "nav"; st.open = Shelf.Sys(st.systems[8]) }
        shot("14-ecran2-navigation")
    }
}
