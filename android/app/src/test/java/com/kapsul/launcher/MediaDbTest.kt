package com.kapsul.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Construit la base à partir d'une archive au format de LaunchBox, avec des jeux fictifs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class MediaDbTest {
    private fun game(id: Int, platform: String, name: String) = "<Game><Name>$name</Name><DatabaseID>\n $id \n</DatabaseID><Platform>$platform</Platform></Game>"
    private fun image(id: Int, type: String, region: String?, file: String) =
        "<GameImage><DatabaseID>$id</DatabaseID><FileName>$file</FileName><Type>$type</Type>${region?.let { "<Region>$it</Region>" } ?: ""}</GameImage>"

    private fun archive(): ByteArray = ByteArrayOutputStream().also { o ->
        ZipOutputStream(o).use { z ->
            z.putNextEntry(ZipEntry("Files.xml"))
            z.write("<LaunchBox><File><Platform>Sega Genesis</Platform><FileName>blurun</FileName><GameName>Blue Runner</GameName></File></LaunchBox>".toByteArray())
            z.putNextEntry(ZipEntry("Metadata.xml"))
            z.write(("<LaunchBox>" + game(1, "Sony PSP", "Crystal Harbor II") + game(2, "Sega Genesis", "Blue Runner") + game(3, "Nintendo GameCube", "Brain &amp; Co") + game(4, "Autre console", "Ignoré") +
                "<GameAlternateName><AlternateName>Port Cristal 2</AlternateName><DatabaseID>1</DatabaseID></GameAlternateName>" +
                image(1, "Disc", "Japan", "jp.png") + image(1, "Disc", "Europe", "eu 1.png") + image(1, "Box - Front", "France", "box.png") + image(4, "Disc", null, "x.png") + "</LaunchBox>").toByteArray())
        }
    }.toByteArray()

    @Test
    fun reconnaissance() {
        val db = MediaDb(RuntimeEnvironment.getApplication())
        assertNull(db.find("psp", "Crystal Harbor II.iso", null))
        assertEquals(3, db.import(archive().inputStream()))
        assertTrue(db.ready)
        assertEquals(1L, db.find("psp", "Port Cristal 2 (France).iso", null))
        assertEquals(1L, db.find("psp", "ULES00000.iso", "Crystal Harbor 2"))
        assertEquals(2L, db.find("md", "blurun.md", null))
        assertEquals(3L, db.find("gc", "Brain and Co.iso", null))
        assertNull(db.find("psp", "Crystal Harbor III.iso", null))
        assertNull(db.find("arcade", "x.zip", null))
        val support = MediaDb.SUPPORT_TYPES.getValue(Media.UMD)
        assertEquals("https://images.launchbox-app.com/eu%201.png", db.imageUrl(1, support, Titles.regions("Jeu (France).iso")))
        assertEquals("https://images.launchbox-app.com/jp.png", db.imageUrl(1, support, Titles.regions("Jeu (Japan).iso")))
        assertNull(db.imageUrl(2, support, Titles.regions("Jeu.md")))
        // Archive abîmée : l'ancienne base reste en place.
        assertTrue(runCatching { db.import(ByteArray(50).inputStream()) }.isFailure)
        assertEquals(1L, db.find("psp", "Crystal Harbor II.iso", null))
    }
}
