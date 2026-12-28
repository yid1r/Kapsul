package com.kapsul.launcher

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Rendu 3D réel, sur un appareil ou un émulateur. */
@RunWith(AndroidJUnit4::class)
class Stage3dTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext

    private fun red() = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).apply {
        eraseColor(Color.RED)
        for (y in 256 until 512) for (x in 0 until 512) setPixel(x, y, Color.BLUE)
    }

    @Test
    fun chaqueModeleSeDessine() = runBlocking {
        for (f in ctx.assets.list("supports")!!.filter { it.endsWith(".glb") }) {
            val m = Stage3d.model(ctx, f.removeSuffix(".glb"))!!
            val b = Stage3d.snapshot(m, red(), 200, (200 / m.aspect).toInt(), "swing", 0f)
            assertNotNull(m.id, b)
            var filled = 0; var redUp = 0; var blueUp = 0; val h = b!!.height
            for (y in 0 until h) for (x in 0 until 200) {
                val c = b.getPixel(x, y)
                if (Color.alpha(c) > 100) filled++
                val lx = 100 + (x - 100) * Camera3d.MARGIN; val ly = h / 2 + (y - h / 2) * Camera3d.MARGIN
                val inLabel = ly > m.label.top * h && ly < m.label.bottom * h && lx > m.label.left * 200 && lx < m.label.right * 200
                val up = if (ly < ((m.label.top + m.label.bottom) / 2 * h)) 1 else -1
                if (inLabel && Color.red(c) > 120 && Color.red(c) - Color.blue(c) > 50 && Color.red(c) - Color.green(c) > 50) redUp += up
                if (inLabel && Color.blue(c) > 120 && Color.blue(c) - Color.red(c) > 50) blueUp += up
            }
            assertTrue("${m.id} rempli à ${filled * 100 / (200 * h)} %", filled > 200 * h * .4)
            assertEquals("${m.id} coin transparent", 0, Color.alpha(b.getPixel(0, h - 1)))
            assertTrue("${m.id} image à l'endroit ($redUp, $blueUp)", redUp > 0 && blueUp < 0)
        }
        assertFalse(Stage3d.failed)
    }

    private fun textures(v: View): List<TextureView> = when (v) {
        is TextureView -> listOf(v)
        is ViewGroup -> (0 until v.childCount).flatMap { textures(v.getChildAt(it)) }
        else -> emptyList()
    }

    @Test
    fun leJeuSelectionneBouge() {
        ActivityScenario.launch(MainActivity::class.java).use { sc ->
            sc.onActivity { a ->
                val st = Kapsul.state!!
                st.download = false; st.covers.download = false
                a.getSharedPreferences("kapsul", 0).edit().putString("folder_gba", "content://x/tree/gba").apply()
                st.roms["gba"] = listOf("Un (USA).gba", "Deux (USA).gba", "Trois (USA).gba").map { Rom(Repo.cleanTitle(it), it, Uri.parse("content://x/" + it.replace(" ", ""))) }
                st.coverShape = "3d"; st.gamesLayout = "grid"
                st.section = Section.EMU; st.open = Shelf.Sys(st.sys("gba")!!); st.game = 1
            }
            fun frame(): Bitmap? { var b: Bitmap? = null; sc.onActivity { a -> b = textures(a.window.decorView).singleOrNull()?.bitmap }; return b }
            fun Bitmap.solid() = (0 until width * height step 7).count { Color.alpha(getPixel(it % width, it / width)) > 100 }
            var first: Bitmap? = null
            for (n in 0 until 60) { Thread.sleep(500); first = frame(); if (first != null && first.solid() > 0) break }
            assertNotNull("aucune surface 3D à l'écran", first)
            assertTrue("surface vide", first!!.solid() > 0)
            Thread.sleep(900)
            assertFalse("le support ne bouge pas", first.sameAs(frame()))
            // Changer de jeu plusieurs fois, puis revenir au format image : tout doit se fermer proprement.
            for (n in listOf(0, 2, 1)) { sc.onActivity { Kapsul.state!!.game = n }; Thread.sleep(600) }
            // Lancement : le support s'insère (deux surfaces à l'écran), puis Kapsul tente d'ouvrir le jeu une seule fois.
            sc.onActivity { val st = Kapsul.state!!; st.input(Act.A) }
            var most = 0; var done = false
            for (n in 0 until 100) {
                Thread.sleep(100)
                sc.onActivity { a -> most = maxOf(most, textures(a.window.decorView).size); done = Kapsul.state!!.inserting == null }
                if (done) break
            }
            assertTrue("insertion non affichée ($most)", most >= 2)
            assertTrue("insertion sans fin", done)
            sc.onActivity { val st = Kapsul.state!!; assertTrue("le jeu n'a pas été lancé", st.menu != null || st.toast != null || st.recent.isNotEmpty()); st.menu = null }
            // Retour pendant l'insertion : rien ne se lance.
            sc.onActivity { val st = Kapsul.state!!; st.launch(st.gamesOf(st.sys("gba")!!)[0]); assertNotNull(st.inserting); st.input(Act.B); assertEquals(null, st.inserting) }
            Thread.sleep(400)
            sc.onActivity { Kapsul.state!!.coverShape = "box" }
            Thread.sleep(800)
            sc.onActivity { a -> assertTrue(textures(a.window.decorView).isEmpty()) }
            assertFalse(Stage3d.failed)
        }
    }
}
