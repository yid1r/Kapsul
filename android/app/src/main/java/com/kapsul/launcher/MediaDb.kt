package com.kapsul.launcher

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/**
 * Base locale des jeux et de leurs images, construite sur l'appareil à partir de la LaunchBox Games Database.
 * Elle ne contient que des titres et des noms de fichiers d'images ; les images se téléchargent jeu par jeu.
 */
class MediaDb(ctx: Context) {
    private val file = File(ctx.noBackupFilesDir, "supports.db")
    private var db: SQLiteDatabase? = null
    /** Titres de la dernière plateforme comparée (la recherche approchée les parcourt tous). */
    private var names: Pair<String, List<String>>? = null

    val ready get() = file.exists()

    @Synchronized
    private fun open(): SQLiteDatabase? {
        if (db == null && file.exists()) db = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        return db
    }

    private fun SQLiteDatabase.strings(sql: String, vararg args: String): List<String> =
        rawQuery(sql, args).use { c -> buildList { while (c.moveToNext()) add(c.getString(0) ?: "") } }

    /** Numéro de la fiche du jeu, ou null. [title] : titre corrigé par l'utilisateur, s'il y en a un. */
    @Synchronized
    fun find(sysId: String, fileName: String, title: String?): Long? {
        val d = open() ?: return null
        for (p in PLATFORMS[sysId] ?: return null) {
            val keys = LinkedHashSet<String>()
            // Le catalogue connaît aussi des noms de fichiers sans rapport avec le titre.
            if (title == null) keys += d.strings("SELECT k FROM files WHERE platform=? AND file=?", p, fileName.substringBeforeLast('.').lowercase())
            keys += Titles.key(title ?: Titles.fromFile(fileName))
            for (k in keys) byKey(d, p, k)?.let { return it }
        }
        val k = Titles.key(title ?: Titles.fromFile(fileName))
        for (p in PLATFORMS[sysId]!!) {
            val all = names?.takeIf { it.first == p }?.second ?: d.strings("SELECT DISTINCT k FROM names WHERE platform=?", p).also { names = p to it }
            Titles.closest(k, all)?.let { byKey(d, p, it) }?.let { return it }
        }
        return null
    }

    /** À titre égal, la fiche qui a le plus d'images. */
    private fun byKey(d: SQLiteDatabase, platform: String, k: String): Long? = d.strings(
        "SELECT n.id FROM names n WHERE n.platform=? AND n.k=? ORDER BY (SELECT count(*) FROM images i WHERE i.id=n.id) DESC LIMIT 1", platform, k,
    ).firstOrNull()?.toLong()

    /** Adresse de la meilleure image : d'abord selon l'ordre de [types], puis selon la région. */
    @Synchronized
    fun imageUrl(id: Long, types: List<String>, regions: List<String>): String? {
        val d = open() ?: return null
        val all = d.rawQuery("SELECT type, region, file FROM images WHERE id=?", arrayOf(id.toString())).use { c ->
            buildList { while (c.moveToNext()) add(Triple(c.getString(0), c.getString(1), c.getString(2))) }
        }
        return all.filter { it.first in types }
            .minByOrNull { types.indexOf(it.first) * 100 + (regions.indexOf(it.second).takeIf { r -> r >= 0 } ?: 99) }
            ?.let { IMAGES + Uri.encode(it.third, "/") }
    }

    /** Télécharge la base et la remplace. Renvoie le nombre de jeux. [progress] : octets reçus, total (ou -1). */
    fun update(progress: (Long, Long) -> Unit): Int {
        val c = URL(SOURCE).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15000; c.readTimeout = 30000
            if (c.responseCode != 200) throw IOException("réponse ${c.responseCode}")
            val total = c.contentLengthLong
            var read = 0L
            var shown = 0L
            return import(object : FilterInputStream(c.inputStream) {
                private fun count(n: Int) = n.also {
                    if (n > 0) read += n
                    if (read - shown > 500_000) { shown = read; progress(read, total) }
                }
                override fun read(): Int = super.read().also { if (it >= 0) count(1) }
                override fun read(b: ByteArray, off: Int, len: Int): Int = count(super.read(b, off, len))
            })
        } finally {
            c.disconnect()
        }
    }

    /** Construit la base à partir de l'archive, lue au fil de l'eau (elle n'est jamais enregistrée en entier). */
    fun import(archive: InputStream): Int {
        val tmp = File(file.path + ".new")
        SQLiteDatabase.deleteDatabase(tmp)
        try {
            val out = SQLiteDatabase.openOrCreateDatabase(tmp, null)
            val games = try { fill(out, archive) } finally { out.close() }
            if (games == 0) throw IOException("base vide")
            synchronized(this) {
                db?.close(); db = null; names = null
                if (!tmp.renameTo(file)) throw IOException("enregistrement impossible")
            }
            return games
        } finally {
            SQLiteDatabase.deleteDatabase(tmp)
        }
    }

    private fun fill(d: SQLiteDatabase, archive: InputStream): Int {
        d.execSQL("CREATE TABLE games(id INTEGER PRIMARY KEY, platform TEXT)")
        d.execSQL("CREATE TABLE names(platform TEXT, k TEXT, id INTEGER)")
        d.execSQL("CREATE TABLE alt(k TEXT, id INTEGER)")
        d.execSQL("CREATE TABLE files(platform TEXT, file TEXT, k TEXT)")
        d.execSQL("CREATE TABLE images(id INTEGER, type TEXT, region TEXT, file TEXT)")
        val platforms = PLATFORMS.values.flatten().toSet()
        val types = (SUPPORT_TYPES.values.flatten() + BOX_TYPES).toSet()
        d.beginTransaction()
        try {
            val game = d.compileStatement("INSERT OR IGNORE INTO games VALUES(?,?)")
            val name = d.compileStatement("INSERT INTO names VALUES(?,?,?)")
            val alt = d.compileStatement("INSERT INTO alt VALUES(?,?)")
            val rom = d.compileStatement("INSERT INTO files VALUES(?,?,?)")
            val image = d.compileStatement("INSERT INTO images VALUES(?,?,?,?)")
            val zip = ZipInputStream(archive.buffered(1 shl 16))
            while (true) {
                val e = zip.nextEntry ?: break
                when (e.name) {
                    "Metadata.xml" -> records(zip, setOf("Game", "GameAlternateName", "GameImage")) { tag, f ->
                        val id = f["DatabaseID"]?.toLongOrNull() ?: return@records
                        when (tag) {
                            "Game" -> {
                                val p = f["Platform"]; val n = f["Name"]
                                if (p in platforms && !n.isNullOrEmpty()) {
                                    game.bindLong(1, id); game.bindString(2, p); game.executeInsert()
                                    name.bindString(1, p); name.bindString(2, Titles.key(n)); name.bindLong(3, id); name.executeInsert()
                                }
                            }
                            "GameAlternateName" -> f["AlternateName"]?.takeIf { it.isNotEmpty() }?.let {
                                alt.bindString(1, Titles.key(it)); alt.bindLong(2, id); alt.executeInsert()
                            }
                            else -> if (f["Type"] in types && !f["FileName"].isNullOrEmpty()) {
                                image.bindLong(1, id); image.bindString(2, f["Type"]); image.bindString(3, f["Region"] ?: ""); image.bindString(4, f["FileName"]); image.executeInsert()
                            }
                        }
                    }
                    "Files.xml" -> records(zip, setOf("File")) { _, f ->
                        val p = f["Platform"]; val file = f["FileName"]; val n = f["GameName"]
                        if (p in platforms && !file.isNullOrEmpty() && !n.isNullOrEmpty()) {
                            rom.bindString(1, p); rom.bindString(2, file.lowercase()); rom.bindString(3, Titles.key(n)); rom.executeInsert()
                        }
                    }
                }
            }
            d.execSQL("INSERT INTO names SELECT g.platform, a.k, a.id FROM alt a JOIN games g ON g.id=a.id")
            d.execSQL("DROP TABLE alt")
            d.execSQL("DELETE FROM images WHERE id NOT IN (SELECT id FROM games)")
            d.execSQL("CREATE INDEX i_names ON names(platform, k)")
            d.execSQL("CREATE INDEX i_files ON files(platform, file)")
            d.execSQL("CREATE INDEX i_images ON images(id)")
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
        return d.strings("SELECT count(*) FROM games").first().toInt()
    }

    /** Lit chaque élément [tags] placé sous la racine et donne ses champs. Ne ferme pas le flux. */
    private fun records(input: InputStream, tags: Set<String>, use: (String, Map<String, String>) -> Unit) {
        val p = Xml.newPullParser()
        p.setInput(input, null)
        val fields = HashMap<String, String>()
        var tag: String? = null
        var field: String? = null
        val text = StringBuilder()
        while (true) {
            when (p.next()) {
                XmlPullParser.START_TAG -> when (p.depth) {
                    2 -> { tag = p.name.takeIf { it in tags }; fields.clear() }
                    3 -> { field = p.name; text.setLength(0) }
                }
                XmlPullParser.TEXT -> if (tag != null && field != null) text.append(p.text)
                XmlPullParser.END_TAG -> when (p.depth) {
                    3 -> { if (tag != null) fields[field!!] = text.toString().trim(); field = null }
                    2 -> { tag?.let { use(it, fields) }; tag = null }
                }
                XmlPullParser.END_DOCUMENT -> return
            }
        }
    }

    companion object {
        private const val SOURCE = "https://gamesdb.launchbox-app.com/Metadata.zip"
        private const val IMAGES = "https://images.launchbox-app.com/"

        private val CART = listOf("Cart - Front", "Fanart - Cart - Front")
        private val DISC = listOf("Disc", "Fanart - Disc")
        val SUPPORT_TYPES = mapOf(Media.CART to CART + DISC, Media.CARD to CART + DISC, Media.DISC to DISC, Media.UMD to DISC + CART)
        val BOX_TYPES = listOf("Box - Front", "Box - Front - Reconstructed", "Fanart - Box - Front")

        /** Plateformes de la base pour chaque console de Kapsul. */
        private val PLATFORMS = mapOf(
            "psp" to listOf("Sony PSP"), "ps2" to listOf("Sony Playstation 2"), "psx" to listOf("Sony Playstation"), "vita" to listOf("Sony Playstation Vita"),
            "gc" to listOf("Nintendo GameCube", "Nintendo Wii"), "nds" to listOf("Nintendo DS"), "3ds" to listOf("Nintendo 3DS"),
            "gba" to listOf("Nintendo Game Boy Advance"), "gb" to listOf("Nintendo Game Boy", "Nintendo Game Boy Color"), "gbc" to listOf("Nintendo Game Boy Color", "Nintendo Game Boy"),
            "nes" to listOf("Nintendo Entertainment System", "Nintendo Famicom Disk System"), "snes" to listOf("Super Nintendo Entertainment System"),
            "n64" to listOf("Nintendo 64"), "vb" to listOf("Nintendo Virtual Boy"),
            "md" to listOf("Sega Genesis"), "sms" to listOf("Sega Master System"), "gg" to listOf("Sega Game Gear"), "segacd" to listOf("Sega CD"),
            "32x" to listOf("Sega 32X"), "saturn" to listOf("Sega Saturn"), "dc" to listOf("Sega Dreamcast"),
            "pce" to listOf("NEC TurboGrafx-16", "NEC TurboGrafx-CD", "PC Engine SuperGrafx"),
            "ngp" to listOf("SNK Neo Geo Pocket Color", "SNK Neo Geo Pocket"), "neogeo" to listOf("SNK Neo Geo AES"),
            "ws" to listOf("WonderSwan Color", "WonderSwan"),
            "a2600" to listOf("Atari 2600"), "a7800" to listOf("Atari 7800"), "lynx" to listOf("Atari Lynx"),
            "coleco" to listOf("ColecoVision"), "intv" to listOf("Mattel Intellivision"), "msx" to listOf("Microsoft MSX", "Microsoft MSX2"),
            "amiga" to listOf("Commodore Amiga"), "dos" to listOf("MS-DOS"),
        )
    }
}
