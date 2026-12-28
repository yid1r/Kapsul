package com.kapsul.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TitlesTest {
    private fun k(file: String) = Titles.key(Titles.fromFile(file))

    @Test
    fun memeTitre() {
        assertEquals(Titles.key("The Legend of Lumen: The Tiny Cap"), k("Legend of Lumen, The - The Tiny Cap (USA).gba"))
        assertEquals(Titles.key("Crystal Harbor III"), k("crystal_harbor_3 [!].iso"))
        assertEquals(Titles.key("Pokétest Emerald Version"), k("Poketest - Emerald Version (France).zip"))
        assertEquals(Titles.key("Brain & Co"), k("Brain.and.Co.nds"))
    }

    @Test
    fun approchant() {
        val all = listOf("Final Quest VII", "Final Quest VIII", "Blue Runner", "Legend of Lumen: Tiny Cap", "Tiny Cap Racing").map(Titles::key)
        assertEquals("final quest 8", Titles.closest(k("Final Qest 8.chd"), all))
        assertNull(Titles.closest(k("Final Quest IX.chd"), all))
        assertEquals("legend of lumen tiny cap", Titles.closest(k("Lumen Tiny Cap.gba"), all))
        assertNull(Titles.closest(k("Tiny Cap.gba"), all)) // deux jeux possibles
    }

    @Test
    fun regions() {
        assertEquals("North America", Titles.regions("Jeu (USA, Europe).gba").first())
        assertEquals("France", Titles.regions("Jeu.gba").first())
    }
}
