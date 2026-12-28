package com.kapsul.launcher

import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/** Un morceau d'un modèle, d'une seule matière. `vertices` : position (3), normale (3), coordonnées d'image (2). */
class Part3d(
    val vertices: FloatArray,
    val indices: ShortArray,
    /** Zone où se pose l'image du jeu. */
    val label: Boolean,
    val color: FloatArray,
    val metallic: Float,
    val roughness: Float,
    val blend: Boolean,
    val textured: Boolean,
) {
    /** Profondeur moyenne : les matières transparentes se dessinent de la plus lointaine à la plus proche. */
    val z = vertices.indices.step(8).map { vertices[it + 2] }.average().toFloat()
}

/** Rectangle en proportions de la face avant (0 à 1, origine en haut à gauche). */
class Area(val left: Float, val top: Float, val right: Float, val bottom: Float)

/** Un support en 3D, centré sur l'origine. `half` : demi-dimensions. `texture` : image fournie avec le modèle. */
class Model3d(val id: String, val parts: List<Part3d>, val texture: ByteArray?, val half: FloatArray) {
    val aspect get() = half[0] / half[1]
    val label: Area
    init {
        var l = Float.MAX_VALUE; var b = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var t = -Float.MAX_VALUE
        for (p in parts) if (p.label) for (i in p.vertices.indices step 8) {
            l = min(l, p.vertices[i]); r = max(r, p.vertices[i]); b = min(b, p.vertices[i + 1]); t = max(t, p.vertices[i + 1])
        }
        val w = 2 * half[0]; val h = 2 * half[1]
        label = Area(l / w + .5f, .5f - t / h, r / w + .5f, .5f - b / h)
    }
    val labelAspect get() = (label.right - label.left) * half[0] / ((label.bottom - label.top) * half[1])
}

/** Lecture des fichiers .glb (glTF binaire) : maillages, matières simples et une image. */
object Glb {
    fun read(id: String, bytes: ByteArray): Model3d {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(buf.getInt(0) == 0x46546C67) { "$id : pas un fichier glb" }
        val jsonLen = buf.getInt(12)
        val g = JSONObject(String(bytes, 20, jsonLen, Charsets.UTF_8))
        val bin = 20 + jsonLen + 8
        val views = g.getJSONArray("bufferViews")
        val accessors = g.getJSONArray("accessors")

        fun start(acc: JSONObject) = bin + views.getJSONObject(acc.getInt("bufferView")).optInt("byteOffset") + acc.optInt("byteOffset")
        fun floats(index: Int, size: Int): FloatArray {
            val a = accessors.getJSONObject(index)
            val o = start(a)
            val stride = views.getJSONObject(a.getInt("bufferView")).optInt("byteStride", size * 4)
            return FloatArray(a.getInt("count") * size) { buf.getFloat(o + it / size * stride + it % size * 4) }
        }

        val raw = ArrayList<Part3d>()
        val lo = floatArrayOf(Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE)
        val hi = floatArrayOf(-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
        val nodes = g.getJSONArray("nodes").objects()
        val meshes = g.getJSONArray("meshes")
        val data = ArrayList<Triple<JSONObject, Boolean, FloatArray>>()
        for (n in nodes) if (n.has("mesh")) for (p in meshes.getJSONObject(n.getInt("mesh")).getJSONArray("primitives").objects()) {
            val attr = p.getJSONObject("attributes")
            val pos = floats(attr.getInt("POSITION"), 3)
            val nor = floats(attr.getInt("NORMAL"), 3)
            val uv = if (attr.has("TEXCOORD_0")) floats(attr.getInt("TEXCOORD_0"), 2) else null
            val v = FloatArray(pos.size / 3 * 8)
            for (i in 0 until pos.size / 3) {
                for (k in 0..2) { v[i * 8 + k] = pos[i * 3 + k]; v[i * 8 + 3 + k] = nor[i * 3 + k]; lo[k] = min(lo[k], pos[i * 3 + k]); hi[k] = max(hi[k], pos[i * 3 + k]) }
                if (uv != null) { v[i * 8 + 6] = uv[i * 2]; v[i * 8 + 7] = uv[i * 2 + 1] }
            }
            data += Triple(p, n.optString("name") == "etiquette", v)
        }
        for ((p, label, v) in data) {
            for (i in v.indices step 8) for (k in 0..2) v[i + k] -= (lo[k] + hi[k]) / 2
            val ia = accessors.getJSONObject(p.getInt("indices"))
            require(ia.getInt("componentType") == 5123) { "$id : format d'indices non géré" }
            val io = start(ia)
            val m = g.getJSONArray("materials").getJSONObject(p.getInt("material"))
            val pbr = m.optJSONObject("pbrMetallicRoughness") ?: JSONObject()
            val c = pbr.optJSONArray("baseColorFactor")
            raw += Part3d(
                v, ShortArray(ia.getInt("count")) { buf.getShort(io + it * 2) }, label,
                FloatArray(4) { c?.getDouble(it)?.toFloat() ?: 1f },
                pbr.optDouble("metallicFactor", 1.0).toFloat(), pbr.optDouble("roughnessFactor", 1.0).toFloat(),
                m.optString("alphaMode") == "BLEND", pbr.has("baseColorTexture"),
            )
        }
        val tex = g.optJSONArray("images")?.optJSONObject(0)?.let { views.getJSONObject(it.getInt("bufferView")) }
            ?.let { val o = bin + it.optInt("byteOffset"); bytes.copyOfRange(o, o + it.getInt("byteLength")) }
        return Model3d(id, raw, tex, FloatArray(3) { (hi[it] - lo[it]) / 2 })
    }

    private fun JSONArray.objects() = List(length()) { getJSONObject(it) }
}

/** Placement de l'objet devant la caméra. Matrices 4 × 4 rangées par colonnes, comme OpenGL. */
object Camera3d {
    private val TAN = tan(8f * PI.toFloat() / 180f)
    const val REST = -24f
    const val TILT = 7f
    /** Air autour de l'objet, pour le trait et le liseré. */
    const val MARGIN = 1.10f

    /** Angle à l'instant [t] (secondes). Part toujours de la position de repos. */
    fun angle(mode: String, t: Float): Float = when (mode) {
        // Tour complet, devant puis derrière, en 4 secondes. Démarre en douceur.
        "spin" -> REST + 90f * (if (t < .6f) t * t / 1.2f else t - .3f)
        "swing" -> REST * cos(t * 1.1f)
        else -> REST
    }

    /** Rotation de l'objet : autour de la verticale, puis légère plongée. */
    fun rotation(yaw: Float, pitch: Float = TILT): FloatArray {
        val a = yaw * PI.toFloat() / 180f; val b = pitch * PI.toFloat() / 180f
        val ca = cos(a); val sa = sin(a); val cb = cos(b); val sb = sin(b)
        return floatArrayOf(ca, sa * sb, -sa * cb, 0f, 0f, cb, sb, 0f, sa, -ca * sb, ca * cb, 0f, 0f, 0f, 0f, 1f)
    }

    /** Distance à laquelle l'objet tient dans le cadre pour tous les angles du mouvement. */
    fun distance(half: FloatArray, aspect: Float, mode: String): Float {
        var d = 0f
        val yaws = if (mode == "spin") (0..90 step 5).map { it.toFloat() } else listOf(0f, REST / 2, REST)
        for (yaw in yaws) {
            val r = rotation(yaw)
            for (c in 0 until 8) {
                val x = if (c and 1 == 0) half[0] else -half[0]; val y = if (c and 2 == 0) half[1] else -half[1]; val z = if (c and 4 == 0) half[2] else -half[2]
                val px = r[0] * x + r[4] * y + r[8] * z; val py = r[1] * x + r[5] * y + r[9] * z; val pz = r[2] * x + r[6] * y + r[10] * z
                d = max(d, pz + MARGIN * max(abs(py) / TAN, abs(px) / (TAN * aspect)))
            }
        }
        return d
    }

    /** Projection × recul de la caméra × rotation. [y] : décalage vertical à l'écran (-1 en bas, 1 en haut). */
    fun projection(rot: FloatArray, distance: Float, aspect: Float, radius: Float, y: Float = 0f): FloatArray {
        val near = max(distance - radius * 1.5f, distance * .05f); val far = distance + radius * 1.5f
        val sx = 1 / (TAN * aspect); val sy = 1 / TAN
        val a = (far + near) / (near - far); val b = 2 * far * near / (near - far)
        val m = FloatArray(16)
        for (c in 0..3) {
            val z = rot[c * 4 + 2] - (if (c == 3) distance else 0f)
            m[c * 4] = sx * rot[c * 4]; m[c * 4 + 1] = sy * rot[c * 4 + 1]
            m[c * 4 + 2] = a * z + (if (c == 3) b else 0f); m[c * 4 + 3] = -z
        }
        m[13] += y * distance
        return m
    }

    /** Tourne d'abord l'objet sur lui-même dans son plan (un disque qui tourne), de [angle] degrés. */
    fun rolled(rot: FloatArray, angle: Float): FloatArray {
        val a = angle * PI.toFloat() / 180f; val c = cos(a); val s = sin(a)
        return rot.copyOf().also { for (k in 0..2) { it[k] = rot[k] * c + rot[4 + k] * s; it[4 + k] = rot[4 + k] * c - rot[k] * s } }
    }

    /** Recul pour que l'objet occupe au plus ces parts de la demi-hauteur et de la demi-largeur d'un cadre carré. */
    fun stageDistance(half: FloatArray) = max(half[1] / (.40f * TAN), half[0] / (.52f * TAN))

    /** Demi-taille à l'écran (1 = demi-cadre) d'une longueur [size] vue à [distance]. */
    fun onScreen(size: Float, distance: Float) = size / (TAN * distance)

    fun radius(half: FloatArray) = kotlin.math.sqrt(half[0] * half[0] + half[1] * half[1] + half[2] * half[2])
}

/** Le support au cours de son insertion dans la console, dans un cadre carré. [clip] : ce qui dépasse sous la fente est caché. */
class Pose3d(val rotation: FloatArray, val y: Float, val clip: Boolean)

/** Animation d'insertion : une cartouche descend dans sa fente, un disque se couche dans son lecteur et se met à tourner. */
object Insert3d {
    /** Hauteur de la fente et du lecteur dans le cadre (-1 en bas, 1 en haut). */
    const val SLOT = -.24f
    const val TRAY = -.32f
    /** Inclinaison du disque couché. */
    const val FLAT = -72f
    /** Moment où le support est en place, puis où le jeu se lance (secondes). */
    const val LANDED = 1.0f
    private const val TOP = .34f
    /** Supports qui disparaissent entièrement dans la console. Les autres dépassent de moitié. */
    private val SWALLOWED = setOf("umd", "ds", "3ds", "switch", "switch-2", "ps-vita", "mmc-ngage", "disquette-3-5", "disquette-5-25", "n64dd", "famicom-disk", "cassette")
    private val DISCS = listOf("cd-", "dvd", "gd-rom", "mini-dvd", "blu-ray", "disque-")

    fun isDisc(id: String) = DISCS.any { id.startsWith(it) }
    fun end(id: String) = if (isDisc(id)) 2.0f else 1.5f

    private fun smooth(t: Float, from: Float, to: Float): Float { val x = ((t - from) / (to - from)).coerceIn(0f, 1f); return x * x * (3 - 2 * x) }
    private fun mix(a: Float, b: Float, x: Float) = a + (b - a) * x

    /** [from] : angle du support au moment où le jeu est choisi ; il revient de face par le plus court chemin. */
    fun pose(m: Model3d, from: Float, t: Float): Pose3d {
        val start = ((from % 360f) + 540f) % 360f - 180f
        val yaw = mix(start, 0f, smooth(t, 0f, .45f))
        val fall = ((t - .55f) / (LANDED - .55f)).coerceIn(0f, 1f).let { it * it }
        if (isDisc(m.id)) {
            val r = Camera3d.rotation(yaw, mix(Camera3d.TILT, FLAT, smooth(t, .15f, .7f)))
            val turn = (t - .5f).coerceAtLeast(0f)
            return Pose3d(Camera3d.rolled(r, -520f * turn * turn), mix(TOP, TRAY, fall), false)
        }
        val hh = Camera3d.onScreen(m.half[1], Camera3d.stageDistance(m.half))
        val sink = if (m.id in SWALLOWED) 1.08f else .5f
        // Petit rebond : la cartouche s'enfonce un peu trop, puis revient.
        val click = if (t > LANDED) -.03f * (1 - smooth(t, LANDED, LANDED + .16f)) else 0f
        val r = Camera3d.rotation(yaw, mix(Camera3d.TILT, 2f, smooth(t, 0f, .45f)))
        // Une disquette 3,5 pouces entre par son volet, placé en haut du modèle.
        val roll = if (m.id == "disquette-3-5") 180f * smooth(t, 0f, .5f) else 0f
        return Pose3d(Camera3d.rolled(r, roll), mix(TOP, SLOT + (1 - 2 * sink) * hh, fall) + click, true)
    }
}

/** Quel modèle pour quel jeu. */
object Models3d {
    /** Largeur / hauteur de chaque modèle. */
    private val RATIO = mapOf(
        "32x" to 1.738f, "3ds" to 0.994f, "atari-2600" to 0.827f, "atari-5200" to 0.920f, "blu-ray" to 1.000f, "cassette" to 1.562f,
        "cd-ps1" to 1.000f, "cd-ps2" to 1.000f, "cd-rom" to 1.000f, "colecovision" to 0.928f, "disque-wiiu" to 1.000f, "disquette-3-5" to 0.955f,
        "disquette-5-25" to 1.000f, "ds" to 0.943f, "dvd-wii" to 1.000f, "dvd" to 1.000f, "famicom-disk" to 0.844f, "famicom" to 1.543f,
        "game-boy-color" to 0.877f, "game-boy-dual" to 0.877f, "game-boy" to 0.877f, "game-gear" to 0.971f, "gba" to 1.629f, "gd-rom" to 1.000f,
        "hucard" to 0.628f, "intellivision" to 0.843f, "jaguar" to 1.271f, "lynx" to 0.915f, "master-system" to 1.543f, "mega-drive" to 1.614f,
        "mini-dvd-gamecube" to 1.000f, "mmc-ngage" to 0.750f, "msx" to 1.543f, "n64" to 1.549f, "n64dd" to 0.981f, "neo-geo-aes" to 1.310f,
        "neo-geo-mvs" to 1.276f, "neo-geo-pocket" to 0.863f, "nes" to 0.902f, "pokemon-mini" to 1.391f, "ps-vita" to 0.733f, "sega-card" to 0.628f,
        "snes-pal" to 1.505f, "snes-us" to 1.534f, "switch-2" to 0.677f, "switch" to 0.677f, "umd" to 0.985f, "vectrex" to 0.701f,
        "virtual-boy" to 1.111f, "wonderswan" to 1.128f,
    )
    private val BY_SYSTEM = mapOf(
        "psp" to "umd", "psx" to "cd-ps1", "ps2" to "dvd", "gc" to "mini-dvd-gamecube", "nds" to "ds", "3ds" to "3ds", "dc" to "gd-rom", "gba" to "gba",
        "snes" to "snes-pal", "md" to "mega-drive", "nes" to "nes", "gb" to "game-boy", "gbc" to "game-boy-color", "n64" to "n64", "vb" to "virtual-boy",
        "sms" to "master-system", "gg" to "game-gear", "segacd" to "cd-rom", "32x" to "32x", "saturn" to "cd-rom", "pce" to "hucard", "ngp" to "neo-geo-pocket",
        "neogeo" to "neo-geo-aes", "arcade" to "neo-geo-mvs", "ws" to "wonderswan", "a2600" to "atari-2600", "a7800" to "atari-2600", "lynx" to "lynx",
        "coleco" to "colecovision", "intv" to "intellivision", "msx" to "msx", "amiga" to "disquette-3-5", "dos" to "disquette-3-5", "vita" to "ps-vita",
    )
    private val TAG = Regex("[(,]\\s*(USA|U|Japan|J)\\s*[,)]", RegexOption.IGNORE_CASE)

    /** Plateformes créées par l'utilisateur : modèle retrouvé d'après leur nom, avec formats.json. */
    private var named: List<Pair<String, String>> = emptyList()

    fun loadNames(json: String) {
        val a = JSONArray(json)
        named = (0 until a.length()).flatMap { i ->
            val o = a.getJSONObject(i); val c = o.getJSONArray("consoles")
            (0 until c.length()).map { Titles.key(c.getString(it).replace(Regex("\\(.*?\\)"), "")) to o.getString("id") }
        }
    }

    /** Modèle du support de ce jeu, ou null s'il n'y en a pas (jeux Android, plateforme inconnue). */
    fun of(sys: GameSystem?, fileName: String? = null): String? {
        if (sys == null || sys.id == ANDROID_ID) return null
        val base = BY_SYSTEM[sys.id] ?: Titles.key(sys.name).let { k -> named.firstOrNull { it.first == k }?.second }
        val ext = fileName?.substringAfterLast('.', "")?.lowercase() ?: return base
        val region = TAG.find(fileName)?.groupValues?.get(1)?.first()?.uppercaseChar()
        return when {
            sys.id == "gc" && (ext == "wbfs" || ext == "wad") -> "dvd-wii"
            sys.id == "pce" && (ext == "chd" || ext == "cue") -> "cd-rom"
            sys.id == "nes" && ext == "fds" -> "famicom-disk"
            sys.id == "nes" && region == 'J' -> "famicom"
            sys.id == "snes" && region == 'U' && Titles.regions(fileName).indexOf("Europe") > 2 -> "snes-us"
            else -> base
        }
    }

    fun ratio(model: String) = RATIO[model] ?: 1f
}

/** Programmes OpenGL ES 2 : lumière douce de studio, reflets d'un environnement dessiné par calcul. */
object Shaders3d {
    const val VERTEX = """
attribute vec3 aPos;
attribute vec3 aNor;
attribute vec2 aUv;
uniform mat4 uMvp;
uniform mat4 uRot;
uniform vec2 uShift;
varying vec3 vNor;
varying vec3 vPos;
varying vec2 vUv;
void main() {
  vNor = (uRot * vec4(aNor, 0.0)).xyz;
  vPos = (uRot * vec4(aPos, 1.0)).xyz;
  vUv = aUv;
  gl_Position = uMvp * vec4(aPos, 1.0);
  gl_Position.xy += uShift * gl_Position.w;
}
"""
    const val FRAGMENT = """
precision highp float;
uniform vec4 uColor;
uniform float uMetal;
uniform float uRough;
uniform float uTextured;
uniform float uToon;
uniform float uDot;
uniform vec4 uFlat;
uniform float uDistance;
uniform sampler2D uTex;
varying vec3 vNor;
varying vec3 vPos;
varying vec2 vUv;
vec3 studio(vec3 d, float r) {
  float up = smoothstep(-0.6 - r, 0.9 + r, d.y);
  vec3 c = mix(vec3(0.10, 0.11, 0.13), vec3(0.62, 0.65, 0.70), up);
  float w = 0.06 + r * 0.6;
  float key = smoothstep(0.80 - w, 0.80 + w, dot(d, normalize(vec3(-0.45, 0.62, 0.64))));
  float rim = smoothstep(0.86 - w, 0.86 + w, dot(d, normalize(vec3(0.85, 0.15, 0.50))));
  return c + vec3(1.5, 1.45, 1.38) * key * (1.0 - r * 0.6) + vec3(0.45, 0.52, 0.65) * rim * (1.0 - r * 0.6);
}
void main() {
  if (uToon > 1.5) { gl_FragColor = uFlat; return; }
  vec3 v = normalize(vec3(0.0, 0.0, uDistance) - vPos);
  vec3 n = normalize(vNor);
  if (dot(n, v) < 0.0) n = -n;
  vec4 base = uColor;
  if (uTextured > 0.5) {
    vec4 t = texture2D(uTex, vUv);
    base.rgb = mix(base.rgb, pow(t.rgb, vec3(2.2)), t.a);
  }
  if (uToon > 0.5) {
    // Style dessiné : trois tons nets et un éclat franc.
    base.rgb = base.rgb * 0.92 + 0.03;
    float l = dot(n, normalize(vec3(-0.40, 0.55, 0.80)));
    float tone = l > 0.62 ? 1.0 : (l > 0.28 ? 0.66 : 0.36);
    // Trame de points au bord de l'ombre.
    vec2 q = fract(gl_FragCoord.xy / uDot * mat2(0.7071, -0.7071, 0.7071, 0.7071)) - 0.5;
    if (l > 0.28 && l < 0.62 && length(q) < 0.62 * (0.62 - l) / 0.34 + 0.10) tone = 0.36;
    vec3 c = base.rgb * mix(vec3(0.80, 0.84, 1.10), vec3(1.0), tone) * tone;
    vec3 r = reflect(-v, n);
    if (uMetal > 0.5) c = base.rgb * (r.y + r.x * 0.6 > 0.25 ? 1.0 : (r.y > -0.45 ? 0.72 : 0.42));
    float shine = step(0.93, dot(r, normalize(vec3(-0.50, 0.55, 0.67)))) * step(uRough, 0.6);
    c = mix(c, vec3(1.0), shine * 0.55);
    float a = clamp(base.a + shine * 0.4, 0.0, 1.0);
    c = pow(clamp(c, 0.0, 1.0), vec3(1.0 / 2.2));
    gl_FragColor = vec4(c * a, a);
    return;
  }
  float key = max(dot(n, normalize(vec3(-0.45, 0.62, 0.80))), 0.0);
  float fill = max(dot(n, normalize(vec3(0.70, 0.10, 0.70))), 0.0);
  vec3 light = vec3(0.34, 0.35, 0.37) + vec3(0.72, 0.70, 0.67) * key + vec3(0.16, 0.18, 0.22) * fill;
  vec3 f0 = mix(vec3(0.04), base.rgb, uMetal);
  float fres = pow(1.0 - max(dot(n, v), 0.0), 5.0);
  vec3 f = f0 + (max(vec3(1.0 - uRough), f0) - f0) * fres;
  vec3 spec = studio(reflect(-v, n), uRough) * f;
  vec3 c = base.rgb * (1.0 - uMetal) * light * base.a + spec;
  float a = clamp(base.a + max(spec.r, max(spec.g, spec.b)) * (1.0 - base.a), 0.0, 1.0);
  c = pow(clamp(c / max(a, 0.001), 0.0, 1.0), vec3(1.0 / 2.2));
  gl_FragColor = vec4(c * a, a);
}
"""
}
