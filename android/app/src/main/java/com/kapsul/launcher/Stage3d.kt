package com.kapsul.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.util.Log
import android.view.Choreographer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.suspendCancellableCoroutine
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.resume

/**
 * Dessine les supports en 3D. Un seul fil et un seul contexte OpenGL pour toute l'appli : il produit les images
 * fixes des listes et anime les supports sélectionnés ([Live]).
 */
object Stage3d {
    /** OpenGL indisponible sur cet appareil : l'appli revient aux supports en images. */
    var failed by mutableStateOf(false)
        private set

    private val handler by lazy { Handler(HandlerThread("supports-3d", Process.THREAD_PRIORITY_DISPLAY).apply { start() }.looper) }
    private val models = HashMap<String, Model3d>()

    /** Angle du dernier support animé, pour enchaîner sur l'insertion sans saut. */
    @Volatile var lastYaw = Camera3d.REST
        private set

    /** Lit un modèle (à appeler hors du fil principal : les plus gros demandent un instant). */
    fun model(ctx: Context, id: String): Model3d? = synchronized(models) {
        models[id] ?: try {
            Glb.read(id, ctx.assets.open("supports/$id.glb").use { it.readBytes() }).also { models[id] = it }
        } catch (e: Exception) {
            Log.w("Kapsul", "Modèle $id illisible", e); null
        }
    }

    /** Un support animé à l'écran. */
    class Live(val model: Model3d, val label: Bitmap, val mode: String, val from: Float = Camera3d.REST) {
        internal var surface: EGLSurface? = null
        internal var texture = 0
        internal var width = 1
        internal var height = 1
        internal var start = 0L
        internal var paused = false
        internal var drawn = false
    }

    // ---------- À partir d'ici, tout se passe sur le fil 3D ----------
    private class Gpu(val buffers: IntArray, val texture: Int)
    private class Program(val id: Int) {
        val mvp = GLES20.glGetUniformLocation(id, "uMvp"); val rot = GLES20.glGetUniformLocation(id, "uRot"); val distance = GLES20.glGetUniformLocation(id, "uDistance")
        val color = GLES20.glGetUniformLocation(id, "uColor"); val metal = GLES20.glGetUniformLocation(id, "uMetal"); val rough = GLES20.glGetUniformLocation(id, "uRough")
        val textured = GLES20.glGetUniformLocation(id, "uTextured")
        val shift = GLES20.glGetUniformLocation(id, "uShift"); val toon = GLES20.glGetUniformLocation(id, "uToon"); val flat = GLES20.glGetUniformLocation(id, "uFlat"); val dot = GLES20.glGetUniformLocation(id, "uDot")
    }

    private var display: EGLDisplay? = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext? = EGL14.EGL_NO_CONTEXT
    private var config: EGLConfig? = null
    private var idle: EGLSurface? = EGL14.EGL_NO_SURFACE
    private var program: Program? = null
    private val gpu = HashMap<String, Gpu>()
    private val lives = LinkedHashSet<Live>()
    private var looping = false

    private fun check(ok: Boolean, what: String) { if (!ok) throw IllegalStateException("$what (EGL ${EGL14.eglGetError()}, GL ${GLES20.glGetError()})") }

    private fun setup() {
        if (context != EGL14.EGL_NO_CONTEXT) return
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val v = IntArray(2)
        check(EGL14.eglInitialize(display, v, 0, v, 1), "eglInitialize")
        config = config(4) ?: config(0)
        check(config != null, "eglChooseConfig")
        context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        check(context != EGL14.EGL_NO_CONTEXT, "eglCreateContext")
        idle = pbuffer(1, 1)
        current(idle)
        program = Program(link())
    }

    private fun config(samples: Int): EGLConfig? {
        val want = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_DEPTH_SIZE, 16,
            EGL14.EGL_SAMPLE_BUFFERS, if (samples > 0) 1 else 0, EGL14.EGL_SAMPLES, samples, EGL14.EGL_NONE,
        )
        val out = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
        return if (EGL14.eglChooseConfig(display, want, 0, out, 0, 1, n, 0) && n[0] > 0) out[0] else null
    }

    private fun pbuffer(w: Int, h: Int): EGLSurface = EGL14.eglCreatePbufferSurface(display, config, intArrayOf(EGL14.EGL_WIDTH, w, EGL14.EGL_HEIGHT, h, EGL14.EGL_NONE), 0)
        .also { check(it != null && it != EGL14.EGL_NO_SURFACE, "eglCreatePbufferSurface") }

    private fun current(s: EGLSurface?) = check(EGL14.eglMakeCurrent(display, s, s, context), "eglMakeCurrent")

    private fun link(): Int {
        fun shader(type: Int, src: String): Int {
            val s = GLES20.glCreateShader(type)
            GLES20.glShaderSource(s, src); GLES20.glCompileShader(s)
            val ok = IntArray(1); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0, "shader : " + GLES20.glGetShaderInfoLog(s))
            return s
        }
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, Shaders3d.VERTEX))
        GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, Shaders3d.FRAGMENT))
        listOf("aPos", "aNor", "aUv").forEachIndexed { i, n -> GLES20.glBindAttribLocation(p, i, n) }
        GLES20.glLinkProgram(p)
        val ok = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0, "programme : " + GLES20.glGetProgramInfoLog(p))
        return p
    }

    /** Oublie tout (contexte perdu, par exemple après la mise en veille) : la suite repart de zéro. */
    private fun reset() {
        lives.forEach { l -> l.surface?.let { EGL14.eglDestroySurface(display, it) }; l.surface = null; l.texture = 0 }
        lives.clear(); gpu.clear(); program = null
        if (display != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (idle != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, idle)
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
        }
        idle = EGL14.EGL_NO_SURFACE; context = EGL14.EGL_NO_CONTEXT
    }

    /** Image rangée en 512 × 512 (les coordonnées sont en proportions), avec ses réductions pour rester nette de loin. */
    private fun upload(b: Bitmap): Int {
        val t = IntArray(1)
        GLES20.glGenTextures(1, t, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t[0])
        val pot = if (b.width == 512 && b.height == 512) b else Bitmap.createScaledBitmap(b, 512, 512, true)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, pot, 0)
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return t[0]
    }

    private fun gpu(m: Model3d) = gpu.getOrPut(m.id) {
        val b = IntArray(m.parts.size * 2)
        GLES20.glGenBuffers(b.size, b, 0)
        m.parts.forEachIndexed { i, p ->
            val v = ByteBuffer.allocateDirect(p.vertices.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(p.vertices).apply { position(0) }
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, b[i * 2])
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, p.vertices.size * 4, v, GLES20.GL_STATIC_DRAW)
            val x = ByteBuffer.allocateDirect(p.indices.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().put(p.indices).apply { position(0) }
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, b[i * 2 + 1])
            GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, p.indices.size * 2, x, GLES20.GL_STATIC_DRAW)
        }
        Gpu(b, m.texture?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.let(::upload) ?: 0)
    }

    /** [flip] : image retournée, pour que glReadPixels (qui commence par le bas) la donne à l'endroit. */
    private fun draw(m: Model3d, label: Int, w: Int, h: Int, mode: String, yaw: Float, flip: Boolean) =
        draw(m, label, w, h, Pose3d(Camera3d.rotation(yaw), 0f, false), Camera3d.distance(m.half, w.toFloat() / h, mode), flip)

    private fun draw(m: Model3d, label: Int, w: Int, h: Int, pose: Pose3d, d: Float, flip: Boolean) {
        val g = gpu(m); val p = program!!
        val aspect = w.toFloat() / h
        val rot = pose.rotation
        val mvp = Camera3d.projection(rot, d, aspect, Camera3d.radius(m.half), pose.y)
        if (flip) for (c in 0..3) mvp[c * 4 + 1] = -mvp[c * 4 + 1]
        GLES20.glViewport(0, 0, w, h)
        GLES20.glDepthMask(true)
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        if (pose.clip) {
            val slot = ((1 + Insert3d.SLOT) / 2 * h).toInt()
            GLES20.glEnable(GLES20.GL_SCISSOR_TEST); GLES20.glScissor(0, slot, w, h - slot)
        }
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glUseProgram(p.id)
        GLES20.glUniformMatrix4fv(p.mvp, 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(p.rot, 1, false, rot, 0)
        GLES20.glUniform1f(p.distance, d)
        val front = rot[10] >= 0
        val (glass, solid) = m.parts.indices.partition { m.parts[it].blend }
        val ink = Theme.ink
        GLES20.glUniform1f(p.toon, if (ink) 1f else 0f)
        GLES20.glUniform1f(p.dot, (minOf(w, h) * .022f).coerceAtLeast(3f))
        GLES20.glUniform2f(p.shift, 0f, 0f)
        if (ink) {
            // Découpe d'autocollant : liseré blanc, trait noir, puis l'intérieur effacé (coques translucides).
            GLES20.glDisable(GLES20.GL_BLEND); GLES20.glDepthMask(false); GLES20.glDisable(GLES20.GL_DEPTH_TEST)
            val px = (minOf(w, h) * .013f).coerceIn(1.5f, 7f)
            m.parts.indices.forEach { outline(m, g, it, px * 2.3f, w, h, white = true) }
            m.parts.indices.forEach { outline(m, g, it, px, w, h) }
            GLES20.glUniform1f(p.toon, 2f); GLES20.glUniform4f(p.flat, 0f, 0f, 0f, 0f)
            m.parts.indices.forEach { mesh(m, g, it) }
            GLES20.glUniform1f(p.toon, 1f)
            GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        }
        for (i in solid + glass.sortedBy { if (front) m.parts[it].z else -m.parts[it].z }) {
            val part = m.parts[i]
            if (ink && part.label && front) {
                // Liseré autour de l'étiquette, posé juste devant la coque.
                GLES20.glDisable(GLES20.GL_BLEND); GLES20.glDepthMask(false)
                GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL); GLES20.glPolygonOffset(-1f, -4f)
                outline(m, g, i, (minOf(w, h) * .008f).coerceIn(1f, 4f), w, h)
                GLES20.glPolygonOffset(-2f, -8f)
                GLES20.glUniform1f(p.toon, 1f)
            }
            if (part.blend) GLES20.glEnable(GLES20.GL_BLEND) else GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glDepthMask(!part.blend)
            val tex = if (part.label) label else if (part.textured) g.texture else 0
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
            GLES20.glUniform1f(p.textured, if (tex != 0) 1f else 0f)
            GLES20.glUniform4fv(p.color, 1, part.color, 0)
            GLES20.glUniform1f(p.metal, part.metallic)
            GLES20.glUniform1f(p.rough, part.roughness)
            mesh(m, g, i)
            GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)
        }
        if (pose.clip) GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
    }

    private fun mesh(m: Model3d, g: Gpu, i: Int) {
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, g.buffers[i * 2])
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, g.buffers[i * 2 + 1])
        for ((slot, size, offset) in ATTRS) {
            GLES20.glEnableVertexAttribArray(slot)
            GLES20.glVertexAttribPointer(slot, size, GLES20.GL_FLOAT, false, 32, offset)
        }
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, m.parts[i].indices.size, GLES20.GL_UNSIGNED_SHORT, 0)
    }

    /** Le morceau [i] en encre, décalé de [px] pixels dans huit directions. */
    private fun outline(m: Model3d, g: Gpu, i: Int, px: Float, w: Int, h: Int, white: Boolean = false) {
        val p = program!!
        GLES20.glUniform1f(p.toon, 2f)
        if (white) GLES20.glUniform4f(p.flat, 1f, 1f, 1f, 1f) else GLES20.glUniform4f(p.flat, .051f, .043f, .078f, 1f)
        for (k in 0 until 8) {
            val a = k * Math.PI / 4
            GLES20.glUniform2f(p.shift, (Math.cos(a) * px * 2 / w).toFloat(), (Math.sin(a) * px * 2 / h).toFloat())
            mesh(m, g, i)
        }
        GLES20.glUniform2f(p.shift, 0f, 0f)
    }

    private val ATTRS = listOf(Triple(0, 3, 0), Triple(1, 3, 12), Triple(2, 2, 24))

    private fun render(m: Model3d, label: Bitmap, w: Int, h: Int, mode: String, yaw: Float): Bitmap {
        setup()
        val s = pbuffer(w, h)
        try {
            current(s)
            val t = upload(label)
            draw(m, t, w, h, mode, yaw, flip = true)
            val px = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
            GLES20.glPixelStorei(GLES20.GL_PACK_ALIGNMENT, 1)
            GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, px)
            GLES20.glDeleteTextures(1, intArrayOf(t), 0)
            val e = GLES20.glGetError()
            if (e != GLES20.GL_NO_ERROR) throw IllegalStateException("OpenGL $e")
            px.position(0)
            return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(px) }
        } finally {
            EGL14.eglMakeCurrent(display, idle, idle, context)
            EGL14.eglDestroySurface(display, s)
        }
    }

    private val frame = Choreographer.FrameCallback { now ->
        looping = false
        for (l in lives.toList()) if (!l.paused || !l.drawn) try {
            drawLive(l, now)
        } catch (e: Exception) {
            Log.w("Kapsul", "Support 3D interrompu", e)
            reset(); return@FrameCallback
        }
        loop()
    }

    private fun loop() {
        if (looping || lives.none { !it.paused || !it.drawn }) return
        looping = true
        Choreographer.getInstance().postFrameCallback(frame)
    }

    private fun drawLive(l: Live, now: Long) {
        val s = l.surface ?: return
        current(s)
        if (l.texture == 0) l.texture = upload(l.label)
        if (l.start == 0L) l.start = now
        val t = (now - l.start) / 1e9f
        if (l.mode == "insert") draw(l.model, l.texture, l.width, l.height, Insert3d.pose(l.model, l.from, t), Camera3d.stageDistance(l.model.half), flip = false)
        else {
            val yaw = Camera3d.angle(l.mode, t)
            lastYaw = yaw
            draw(l.model, l.texture, l.width, l.height, l.mode, yaw, flip = false)
        }
        check(EGL14.eglSwapBuffers(display, s), "eglSwapBuffers")
        l.drawn = true
    }

    // ---------- Appels depuis le reste de l'appli ----------

    /** Image fixe du support, sur fond transparent. Null si la 3D ne marche pas ici. */
    suspend fun snapshot(m: Model3d, label: Bitmap, w: Int, h: Int, mode: String, yaw: Float = Camera3d.REST): Bitmap? = suspendCancellableCoroutine { k ->
        handler.post {
            if (!k.isActive) return@post
            var out: Bitmap? = null
            // Deux essais : le premier peut tomber sur un contexte perdu pendant la veille.
            for (n in 0..1) try {
                out = render(m, label, w, h, mode, yaw); break
            } catch (e: Throwable) {
                Log.w("Kapsul", "Rendu 3D impossible", e)
                try { reset() } catch (_: Throwable) {}
                if (n == 1) failed = true
            }
            k.resume(out)
        }
    }

    fun attach(l: Live, target: SurfaceTexture, w: Int, h: Int) = handler.post {
        try {
            setup()
            l.width = w; l.height = h
            l.surface = EGL14.eglCreateWindowSurface(display, config, target, intArrayOf(EGL14.EGL_NONE), 0)
            check(l.surface != null && l.surface != EGL14.EGL_NO_SURFACE, "eglCreateWindowSurface")
            current(l.surface!!)
            EGL14.eglSwapInterval(display, 0)
            lives += l
            loop()
        } catch (e: Exception) {
            Log.w("Kapsul", "Support 3D non animé", e)
            l.surface = null
        }
    }

    fun resize(l: Live, w: Int, h: Int) = handler.post { l.width = w; l.height = h; l.drawn = false; loop() }

    fun pause(l: Live, on: Boolean) = handler.post { l.paused = on; loop() }

    /** La surface n'est rendue à Android qu'une fois le dessin arrêté. */
    fun detach(l: Live, target: SurfaceTexture) = handler.post {
        lives -= l
        try {
            if (context != EGL14.EGL_NO_CONTEXT) {
                EGL14.eglMakeCurrent(display, idle, idle, context)
                if (l.texture != 0) GLES20.glDeleteTextures(1, intArrayOf(l.texture), 0)
                l.surface?.let { EGL14.eglDestroySurface(display, it) }
            }
        } catch (_: Exception) {
        }
        l.texture = 0; l.surface = null
        target.release()
    }
}
