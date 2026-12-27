package com.kapsul.launcher

import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.view.Surface
import android.view.TextureView
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File

/** Widget Android posé sur l'accueil. */
@Composable
fun WidgetBox(st: LauncherState, id: Int, modifier: Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { c ->
            FrameLayout(c).apply {
                val v = st.widgetView(id)
                if (v != null) {
                    (v.parent as? ViewGroup)?.removeView(v)
                    addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                }
            }
        },
    )
}

/** Image ou GIF animé de l'accueil (GIF animé à partir d'Android 9). */
@Composable
fun PictureBox(file: File, modifier: Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { c ->
            ImageView(c).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                try {
                    if (Build.VERSION.SDK_INT >= 28) {
                        val d = android.graphics.ImageDecoder.decodeDrawable(android.graphics.ImageDecoder.createSource(file))
                        setImageDrawable(d)
                        (d as? android.graphics.drawable.AnimatedImageDrawable)?.start()
                    } else {
                        setImageBitmap(BitmapFactory.decodeFile(file.path))
                    }
                } catch (_: Exception) {
                }
            }
        },
    )
}

/** Vidéo de fond, en boucle et sans le son, recadrée pour remplir l'écran. */
@Composable
fun VideoBackdrop(uri: Uri, modifier: Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { c ->
            TextureView(c).apply {
                var player: MediaPlayer? = null
                fun fit(vw: Int, vh: Int) {
                    if (vw <= 0 || vh <= 0 || width == 0 || height == 0) return
                    val scale = maxOf(width.toFloat() / vw, height.toFloat() / vh)
                    setTransform(Matrix().apply { setScale(vw * scale / width, vh * scale / height, width / 2f, height / 2f) })
                }
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(t: SurfaceTexture, w: Int, h: Int) {
                        player = try {
                            MediaPlayer().apply {
                                setDataSource(c, uri)
                                setSurface(Surface(t))
                                isLooping = true
                                setVolume(0f, 0f)
                                setOnVideoSizeChangedListener { _, vw, vh -> fit(vw, vh) }
                                setOnPreparedListener { it.start() }
                                prepareAsync()
                            }
                        } catch (_: Exception) {
                            null
                        }
                    }

                    override fun onSurfaceTextureSizeChanged(t: SurfaceTexture, w: Int, h: Int) {
                        player?.let { fit(it.videoWidth, it.videoHeight) }
                    }

                    override fun onSurfaceTextureDestroyed(t: SurfaceTexture): Boolean {
                        try { player?.release() } catch (_: Exception) {}
                        player = null
                        return true
                    }

                    override fun onSurfaceTextureUpdated(t: SurfaceTexture) {}
                }
            }
        },
    )
}
