package com.kapsul.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class Model3dTest {
    private val dir = File("src/main/assets/supports")
    private fun model(id: String) = Glb.read(id, File(dir, "$id.glb").readBytes())
    private fun sys(id: String, name: String = id) = GameSystem(id, name, name, "", 0, emptySet())

    @Test
    fun tousLesModeles() {
        val files = dir.listFiles { f -> f.extension == "glb" }!!
        assertEquals(50, files.size)
        for (f in files) {
            val m = model(f.nameWithoutExtension)
            assertTrue(m.id, m.parts.any { it.label } && m.labelAspect > 0)
            assertEquals(m.id, m.aspect, Models3d.ratio(m.id), .002f)
        }
    }

    @Test
    fun choixDuModele() {
        Models3d.loadNames(File(dir, "formats.json").readText())
        for (s in BASE_SYSTEMS + EXTRA_SYSTEMS) if (s.id != ANDROID_ID) assertTrue(s.id, File(dir, Models3d.of(s) + ".glb").exists())
        assertNull(Models3d.of(BASE_SYSTEMS.first { it.id == ANDROID_ID }))
        assertEquals("snes-us", Models3d.of(sys("snes"), "Jeu (USA).sfc"))
        assertEquals("snes-pal", Models3d.of(sys("snes"), "Jeu (USA, Europe).sfc"))
        assertEquals("famicom", Models3d.of(sys("nes"), "Jeu (Japan).nes"))
        assertEquals("switch", Models3d.of(sys("c1", "Nintendo Switch")))
        assertNull(Models3d.of(sys("c2", "Ma console")))
    }

    @Test
    fun decoupeDeLetiquette() {
        val m = model("gba")
        // Photo de la cartouche entière : on y prend l'étiquette. Jaquette carrée : on prend le centre.
        val whole = LabelArt.source(m, 570, 350, true)
        assertTrue(whole.left > 50 && whole.top > 50 && whole.right < 520 && whole.bottom < 330)
        val box = LabelArt.source(m, 400, 400, false)
        assertEquals(0, box.left); assertEquals(400, box.right)
        assertTrue(abs(box.width().toFloat() / box.height() - m.labelAspect) < .02f)
    }
}
