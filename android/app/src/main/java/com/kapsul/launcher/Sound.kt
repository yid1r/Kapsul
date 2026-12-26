package com.kapsul.launcher

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Effets de menu générés (aucun fichier à fournir) : déplacement, validation, retour. */
class Sfx {
    private val rate = 44100
    private val tracks = HashMap<String, AudioTrack>()

    private fun tone(parts: List<Triple<Double, Double, Double>>): ShortArray {
        // (fréquence de départ, fréquence d'arrivée, durée en s), joués à la suite
        val total = parts.sumOf { it.third }
        val out = ShortArray((total * rate).toInt() + 1)
        var i = 0
        var phase = 0.0
        for ((f1, f2, d) in parts) {
            val n = (d * rate).toInt()
            for (k in 0 until n) {
                val t = k.toDouble() / n
                val f = f1 + (f2 - f1) * t
                phase += 2 * PI * f / rate
                val env = (if (k < 200) k / 200.0 else 1.0) * exp(-4.5 * t)
                if (i < out.size) out[i++] = (sin(phase) * env * 0.5 * Short.MAX_VALUE).toInt().toShort()
            }
        }
        return out
    }

    fun init() {
        if (tracks.isNotEmpty()) return
        mapOf(
            "move" to tone(listOf(Triple(1250.0, 1250.0, .045))),
            "confirm" to tone(listOf(Triple(660.0, 660.0, .07), Triple(990.0, 990.0, .12))),
            "back" to tone(listOf(Triple(620.0, 330.0, .12))),
        ).forEach { (k, pcm) ->
            try {
                val t = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(pcm.size * 2)
                    .build()
                t.write(pcm, 0, pcm.size)
                tracks[k] = t
            } catch (_: Exception) {
            }
        }
    }

    fun play(kind: String, level: Int) {
        if (level <= 0) return
        val t = tracks[kind] ?: return
        try {
            if (t.playState == AudioTrack.PLAYSTATE_PLAYING) t.stop()
            t.reloadStaticData()
            t.setVolume(level / 10f)
            t.play()
        } catch (_: Exception) {
        }
    }
}

/** Musique de fond choisie par l'utilisateur, en boucle, coupée dès qu'on lance un jeu. */
class Music(private val ctx: Context) {
    private var player: MediaPlayer? = null
    private var current: Uri? = null
    private var level = 4
    private var wanted = false

    fun set(uri: Uri?, level: Int) {
        this.level = level
        if (uri != current) {
            release(); current = uri
        }
        player?.setVolume(level / 10f * .6f, level / 10f * .6f)
        if (wanted) resume()
    }

    fun resume() {
        wanted = true
        val u = current ?: return
        if (level <= 0) { player?.pause(); return }
        val p = player
        if (p != null) { if (!p.isPlaying) p.start(); return }
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                setDataSource(ctx, u)
                isLooping = true
                setVolume(level / 10f * .6f, level / 10f * .6f)
                setOnPreparedListener { if (wanted) it.start() }
                prepareAsync()
            }
        } catch (_: Exception) {
            release()
        }
    }

    fun pause() {
        wanted = false
        try { player?.takeIf { it.isPlaying }?.pause() } catch (_: Exception) {}
    }

    private fun release() {
        try { player?.release() } catch (_: Exception) {}
        player = null
    }
}
