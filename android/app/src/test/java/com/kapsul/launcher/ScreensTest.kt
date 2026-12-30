package com.kapsul.launcher

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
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

    private fun support(w: Int, h: Int, round: Boolean) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
        val c = android.graphics.Canvas(it)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFB0452E.toInt() }
        if (round) {
            c.drawCircle(w / 2f, h / 2f, w / 2f, p)
            p.color = 0xFF222222.toInt(); c.drawCircle(w / 2f, h / 2f, w * .08f, p)
        } else {
            c.drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), 30f, 30f, p)
            p.color = 0xFFF0E2B6.toInt(); c.drawRect(w * .12f, h * .2f, w * .88f, h * .8f, p)
        }
    }.asImageBitmap()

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
    fun autresStyles() {
        sampleData()
        for ((k, name) in listOf("dark" to "s-sombre", "punk" to "s-bd", "aero" to "s-aero", "clean" to "s-clair")) {
            rule.runOnUiThread { st.look = k; Theme.set(k); st.open = null; st.section = Section.EMU; st.shelfSel = 1; st.gamesLayout = "list" }
            shot("$name-1-carrousel")
            press(Act.A); shot("$name-2-jeux")
            press(Act.LONG); shot("$name-3-menu")
            press(Act.B)
            rule.runOnUiThread { st.gamesLayout = "grid" }
            shot("$name-4-grille")
            if (k == "punk") { rule.runOnUiThread { st.open = null; st.section = Section.HOME }; shot("$name-5-accueil") }
            if (k == "aero" || k == "clean") {
                rule.runOnUiThread { st.open = null; st.section = Section.HOME }; shot("$name-5-accueil")
                rule.runOnUiThread { st.section = Section.APPS }; shot("$name-6-applis")
                rule.runOnUiThread { st.section = Section.EMU; st.openSettings() }; shot("$name-7-parametres")
                press(Act.RIGHT); press(Act.A); shot("$name-8-theme")
                rule.runOnUiThread { st.settingsOpen = false; st.setInRows = false }
            }
        }
        rule.runOnUiThread { Theme.set("ink") }
    }

    @Test
    fun screens() {
        sampleData()
        shot("01-carrousel")
        press(Act.RIGHT)
        shot("02-carrousel-psp")
        press(Act.A)
        shot("03-jeux-psp-liste")
        press(Act.Y, Act.RIGHT)
        shot("04-jeux-psp-grille")
        press(Act.Y)
        shot("05-jeux-psp-carrousel")
        press(Act.LONG)
        shot("06-menu-jeu")
        press(Act.B)
        rule.runOnUiThread { st.coverShape = "round"; st.gamesLayout = "grid" }
        shot("07-jaquettes-rondes")
        rule.runOnUiThread { st.coverShape = "media" }
        shot("07b-supports-umd")
        rule.runOnUiThread { st.open = Shelf.Sys(st.sys("gba")!!); st.game = 0 }
        shot("07c-supports-cartouches")
        // Vraies images de supports (dessinées ici) : cartouche détourée, puis UMD avec et sans coque.
        rule.runOnUiThread { st.covers.images[Covers.mediaKey(st.gamesOf(st.sys("gba")!!)[1].key)] = support(570, 350, round = false) }
        shot("07d-supports-images-cartouches")
        rule.runOnUiThread {
            st.covers.images[Covers.mediaKey(st.gamesOf(st.sys("psp")!!)[0].key)] = support(400, 400, round = true)
            st.covers.images[Covers.mediaKey(st.gamesOf(st.sys("psp")!!)[2].key)] = support(400, 440, round = false)
            st.open = Shelf.Sys(st.sys("psp")!!)
        }
        shot("07e-supports-images-umd")
        rule.runOnUiThread { st.coverShape = "box"; st.gamesLayout = "list"; st.open = Shelf.Sys(st.sys("psp")!!) }
        press(Act.B, Act.Y)
        rule.runOnUiThread { st.shelfSel = st.shelves().indexOfFirst { it.id == FAV_ID }; st.input(Act.A) }
        shot("08-dossier-favoris")
        press(Act.B)
        rule.runOnUiThread { st.menuMode = "xmb"; st.tab = "consoles"; st.shelfSel = 8 }
        press(Act.DOWN)
        shot("09-mode-psp")
        rule.runOnUiThread { st.menuMode = "grid"; st.cardStyle = "sober"; st.bg = "squares"; st.cardShape = "square"; st.shelfSel = st.shelves().lastIndex }
        shot("10-grille-plus")
        press(Act.START)
        shot("11-parametres")
        press(Act.RIGHT, Act.A)
        shot("12-parametres-theme")
        rule.runOnUiThread { st.openColorPick("Couleur principale", 0xFF3FB0FF) { c -> st.accent = hexColor(c) } }
        shot("13-roue-couleurs")
        press(Act.B, Act.B, Act.LEFT, Act.A)
        shot("14-parametres-affichage")
        rule.runOnUiThread { st.setCat = st.settingsCats.indexOfFirst { it.name == "Sons" }; st.setSel = 0 }
        shot("14b-parametres-sons")
        rule.runOnUiThread { st.startRemap() }
        shot("14c-reconfigurer-touches")
        rule.runOnUiThread { st.remapStep = null }
        press(Act.START)
        rule.runOnUiThread { st.menuMode = "carousel"; st.cardStyle = "color"; st.bg = "tint"; st.cardShape = "wide"; st.shelfSel = 3 }
        press(Act.LONG)
        shot("15-menu-console")
        rule.runOnUiThread { st.menu = null; st.emulatorMenu(st.systems[3]) }
        rule.runOnUiThread { st.menuSel = st.menu!!.items.indexOfFirst { it.label.startsWith("Autre appli") }; st.input(Act.A) }
        shot("16-autre-appli")
        press(Act.START, Act.L, Act.L)
        shot("17-applis")
        press(Act.LONG)
        shot("18-menu-appli")
        rule.runOnUiThread { st.menu = null; st.section = Section.HOME; st.homeSel = 0 }
        shot("19-accueil")
        rule.runOnUiThread { st.homeSel = st.homeItems().lastIndex }
        press(Act.A)
        shot("20-accueil-ajouter")
        rule.runOnUiThread { st.menu = null; st.hints = false; st.homeSel = 0 }
        press(Act.LONG)
        rule.runOnUiThread { st.menuSel = st.menu!!.items.indexOfFirst { it.label == "Déplacer" }; st.input(Act.A) }
        press(Act.RIGHT)
        shot("21-deplacement-accueil")
        press(Act.A)
        // Recadrage d'une image (fichier local).
        val f = File(rule.activity.cacheDir, "test.png")
        Bitmap.createBitmap(800, 500, Bitmap.Config.ARGB_8888).also { b ->
            val c = android.graphics.Canvas(b); c.drawColor(0xFF305080.toInt())
            val p = android.graphics.Paint().apply { color = 0xFFFFC94A.toInt() }
            c.drawCircle(400f, 250f, 180f, p)
            f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        rule.runOnUiThread { st.hints = true; st.crop = CropJob(android.net.Uri.fromFile(f), "gba|x", .75f, "Jaquette") }
        shot("22-recadrage")
        Thread.sleep(1500)
        rule.runOnUiThread { st.cropInput?.invoke(Act.R) }
        shot("22-recadrage")
        press(Act.A)
        rule.runOnUiThread { check(st.crop == null) }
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
            check(st.actForKey(android.view.KeyEvent.KEYCODE_BUTTON_B) == Act.A)
            // Touches reconfigurées : A sur la touche L2, le reste gardé.
            st.startRemap()
            st.remapKey(android.view.KeyEvent.KEYCODE_BUTTON_L2)
            repeat(REMAP_ROLES.size - 1) { st.skipRemap() }
            check(st.remapStep == null)
            check(st.actForKey(android.view.KeyEvent.KEYCODE_BUTTON_L2) == Act.A) { st.keymap.toString() }
            check(glyph(st, 'a').first == "L2") { glyph(st, 'a').first }
            st.resetKeymap()
            check(st.actForKey(android.view.KeyEvent.KEYCODE_BUTTON_L2) == null)
            // Déplacement annulé avec B : l'ordre revient.
            st.section = Section.EMU; st.open = null; st.tab = "consoles"
            val before = st.systemIds
            st.shelfSel = 2; st.input(Act.LONG)
            st.menuSel = st.menu!!.items.indexOfFirst { it.label == "Déplacer" }; st.input(Act.A)
            st.input(Act.RIGHT); st.input(Act.RIGHT)
            check(st.systemIds != before)
            st.input(Act.B)
            check(st.systemIds == before && st.moving == null)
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
        shot("e1-ecran2-fiche-jeu")
        rule.runOnUiThread { st.open = null; st.shelfSel = 8 }
        shot("e2-ecran2-fiche-console")
        rule.runOnUiThread { st.screen2 = "nav"; st.open = Shelf.Sys(st.systems[8]) }
        shot("e3-ecran2-navigation")
    }

}

/** Téléphone tenu à la verticale. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [32], qualifiers = "w400dp-h860dp-port-xhdpi")
class PortraitTest {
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

    @Test
    fun portrait() {
        rule.runOnUiThread {
            st.download = false; st.covers.download = false
            st.apps = listOf(AppEntry("Musique", "com.ex.music", "Main", false), AppEntry("Navigateur", "com.ex.web", "Main", false), AppEntry("Notes", "com.ex.notes", "Main", false))
            st.toast = null
        }
        shot("p1-portrait-consoles")
        rule.runOnUiThread { st.section = Section.HOME }
        shot("p2-portrait-accueil")
        rule.runOnUiThread { st.openSettings() }
        shot("p3-portrait-parametres")
    }
}
