package dev.appgym.ui.figure

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30.*
import androidx.compose.ui.graphics.Color
import dev.appgym.domain.Muscle
import dev.appgym.domain.Physique
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Dibuja la figura con el acabado de las ilustraciones. Tres pasadas: tonos planos y etiquetas, contorno negro a partir de
 * ellas y reducción al tamaño final. Hay que crearlo y usarlo siempre en el hilo que tiene el contexto de OpenGL.
 */
internal class FigureGl(assets: AssetManager) {
    private val body = program(BODY_VERTEX, BODY_FRAGMENT)
    private val ink = program(SCREEN_VERTEX, INK_FRAGMENT)
    private val shrink = program(SCREEN_VERTEX, SHRINK_FRAGMENT)
    private val places = HashMap<String, Int>()

    private val meshes: Map<Physique, Int>
    private val indexCount: Int
    private val textures: IntArray
    private val empty = IntArray(1).also { glGenVertexArrays(1, it, 0) }[0]

    /** Lienzo de trabajo: color, etiquetas con profundidad y color con contorno. Solo crece. */
    private val frames = IntArray(2)
    private var canvas = IntArray(0)
    private var depth = 0
    private var canvasWidth = 0
    private var canvasHeight = 0

    init {
        val mesh = Mesh.read(assets)
        indexCount = mesh.indices.capacity()
        val elements = buffer(GL_ELEMENT_ARRAY_BUFFER, mesh.indices, Short.SIZE_BYTES)
        meshes = mesh.vertices.mapValues { (_, data) ->
            val vao = IntArray(1).also { glGenVertexArrays(1, it, 0) }[0]
            glBindVertexArray(vao)
            buffer(GL_ARRAY_BUFFER, data, Short.SIZE_BYTES)
            listOf(Triple(0, 3, 0), Triple(1, 3, 6), Triple(2, 2, 12)).forEach { (at, size, offset) ->
                glEnableVertexAttribArray(at)
                glVertexAttribPointer(at, size, GL_SHORT, false, Mesh.STRIDE, offset)
            }
            glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, elements)
            glBindVertexArray(0)
            vao
        }
        val relief = listOf("relief", "slope_x", "slope_y").map { pixels(assets, it) }
        textures = intArrayOf(
            texture(relief, GL_RGB8, GL_RGB, smooth = true),
            texture(listOf(pixels(assets, "ink")), GL_R8, GL_RED, smooth = true),
            texture(listOf(pixels(assets, "labels")), GL_R8, GL_RED, smooth = false),
        )
        glGenFramebuffers(2, frames, 0)
    }

    /**
     * Dibuja [look] en [target] (0: la superficie activa), girado [turn] radianes. [density]: píxeles por dp.
     * [flip] lo deja con la primera fila arriba, como los mapas de bits.
     */
    fun draw(look: FigureLook, turn: Float, width: Int, height: Int, density: Float, target: Int = 0, flip: Boolean = false) {
        val scale = if (density < 2f) 2f else 1.5f
        val w = (width * scale).roundToInt()
        val h = (height * scale).roundToInt()
        prepare(w, h)
        val px = density * scale

        glBindFramebuffer(GL_FRAMEBUFFER, frames[0])
        glViewport(0, 0, w, h)
        glDisable(GL_BLEND)
        glEnable(GL_DEPTH_TEST)
        glClearColor(0f, 0f, 0f, 0f)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        glUseProgram(body)
        val k = if (look.physique == Physique.WOMAN) 170f / 180f else 1f
        glUniform4f(at(body, "cut"), 156.5f * k, 0.42f, 3f * k, 140f * k)
        glUniform1f(at(body, "line"), 0.6f * look.line * px)
        val colors = FloatArray(PARTS.size * 3)
        PARTS.forEachIndexed { i, muscle ->
            val c = if (muscle == null) look.skin else look.muscles[muscle] ?: look.idle
            put(colors, i * 3, c)
        }
        glUniform3fv(at(body, "palette"), PARTS.size, colors, 0)
        textures.forEachIndexed { i, t -> bind(body, listOf("relief", "grooves", "labels")[i], i, t) }
        glBindVertexArray(meshes.getValue(look.physique))
        val column = w / look.cameras.size
        look.cameras.forEachIndexed { i, camera ->
            glViewport(i * column, 0, column, h)
            glUniformMatrix3fv(at(body, "turn"), 1, false, rotation(camera.yaw + turn), 0)
            val zoom = 2f / camera.height
            glUniform4f(at(body, "view"), zoom * h / column, camera.y * k, zoom, camera.x * k)
            glDrawElements(GL_TRIANGLES, indexCount, GL_UNSIGNED_SHORT, 0)
        }

        glBindVertexArray(empty)
        glDisable(GL_DEPTH_TEST)
        glBindFramebuffer(GL_FRAMEBUFFER, frames[1])
        glViewport(0, 0, w, h)
        glUseProgram(ink)
        bind(ink, "colors", 0, canvas[0])
        bind(ink, "parts", 1, canvas[1])
        glUniform2f(at(ink, "size"), w.toFloat(), h.toFloat())
        glUniform2f(at(ink, "radius"), 0.75f * look.line * px, look.outline * px)
        glDrawArrays(GL_TRIANGLES, 0, 3)

        glBindFramebuffer(GL_FRAMEBUFFER, target)
        glViewport(0, 0, width, height)
        glUseProgram(shrink)
        bind(shrink, "drawing", 0, canvas[2])
        glUniform4f(at(shrink, "area"), w.toFloat() / canvasWidth, h.toFloat() / canvasHeight, 1f / width, if (flip) -1f / height else 1f / height)
        glDrawArrays(GL_TRIANGLES, 0, 3)
    }

    fun bitmap(look: FigureLook, width: Int, height: Int, density: Float): Bitmap {
        val frame = IntArray(1)
        val texture = IntArray(1)
        glGenFramebuffers(1, frame, 0)
        glGenTextures(1, texture, 0)
        try {
            glBindTexture(GL_TEXTURE_2D, texture[0])
            glTexStorage2D(GL_TEXTURE_2D, 1, GL_RGBA8, width, height)
            glBindFramebuffer(GL_FRAMEBUFFER, frame[0])
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture[0], 0)
            draw(look, 0f, width, height, density, frame[0], flip = true)
            val pixels = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
            glReadPixels(0, 0, width, height, GL_RGBA, GL_UNSIGNED_BYTE, pixels)
            // El sombreador ya entrega el color multiplicado por el alfa, como lo guarda Bitmap.
            return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(pixels) }
        } finally {
            glDeleteFramebuffers(1, frame, 0)
            glDeleteTextures(1, texture, 0)
        }
    }

    /** Suelta el lienzo de trabajo, que es lo que más ocupa. Se vuelve a crear solo. */
    fun releaseCanvas() {
        if (canvas.isEmpty()) return
        glDeleteTextures(canvas.size, canvas, 0)
        glDeleteRenderbuffers(1, intArrayOf(depth), 0)
        canvas = IntArray(0)
        canvasWidth = 0
        canvasHeight = 0
    }

    private fun prepare(width: Int, height: Int) {
        if (width <= canvasWidth && height <= canvasHeight) return
        val w = maxOf(width, canvasWidth)
        val h = maxOf(height, canvasHeight)
        releaseCanvas()
        canvasWidth = w
        canvasHeight = h
        canvas = IntArray(3).also { glGenTextures(3, it, 0) }
        canvas.forEachIndexed { i, t ->
            glBindTexture(GL_TEXTURE_2D, t)
            glTexStorage2D(GL_TEXTURE_2D, 1, GL_RGBA8, w, h)
            val filter = if (i == 2) GL_LINEAR else GL_NEAREST
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        }
        depth = IntArray(1).also { glGenRenderbuffers(1, it, 0) }[0]
        glBindRenderbuffer(GL_RENDERBUFFER, depth)
        glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, w, h)
        glBindFramebuffer(GL_FRAMEBUFFER, frames[0])
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, canvas[0], 0)
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT1, GL_TEXTURE_2D, canvas[1], 0)
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, depth)
        glDrawBuffers(2, intArrayOf(GL_COLOR_ATTACHMENT0, GL_COLOR_ATTACHMENT1), 0)
        glBindFramebuffer(GL_FRAMEBUFFER, frames[1])
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, canvas[2], 0)
        check(glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE) { "Lienzo de la figura incompleto" }
    }

    private fun at(program: Int, name: String) = places.getOrPut("$program $name") { glGetUniformLocation(program, name) }

    private fun bind(program: Int, name: String, unit: Int, texture: Int) {
        glUniform1i(at(program, name), unit)
        glActiveTexture(GL_TEXTURE0 + unit)
        glBindTexture(GL_TEXTURE_2D, texture)
    }

    private fun put(into: FloatArray, at: Int, c: Color) {
        into[at] = c.red
        into[at + 1] = c.green
        into[at + 2] = c.blue
    }

    private fun rotation(yaw: Float): FloatArray {
        val c = cos(yaw)
        val s = sin(yaw)
        return floatArrayOf(c, 0f, -s, 0f, 1f, 0f, s, 0f, c)
    }

    private companion object {
        /** Las etiquetas de la textura, en orden. La 0 es la piel; las dos últimas, el abdomen y sus costados. */
        val PARTS = listOf(
            null, Muscle.NECK, Muscle.TRAPS, Muscle.SHOULDERS, Muscle.CHEST, Muscle.LATS, Muscle.ABDOMINALS, Muscle.ABDUCTORS,
            Muscle.ADDUCTORS, Muscle.QUADRICEPS, Muscle.CALVES, Muscle.BICEPS, Muscle.TRICEPS, Muscle.FOREARMS,
            Muscle.MIDDLE_BACK, Muscle.LOWER_BACK, Muscle.GLUTES, Muscle.HAMSTRINGS, Muscle.ABDOMINALS,
        )
    }
}

/** La malla de `assets/figure/figure.bin`: los dos cuerpos comparten triángulos y coordenadas de textura. */
private class Mesh(val vertices: Map<Physique, ByteBuffer>, val indices: java.nio.ShortBuffer) {
    companion object {
        const val STRIDE = 16

        fun read(assets: AssetManager): Mesh {
            val bytes = assets.open("figure/figure.bin").use { it.readBytes() }
            val head = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val n = head.int
            val triangles = head.int
            var at = 8
            // Diferencias con el anterior, en zigzag; primero todos los bytes bajos y luego los altos.
            fun plane(count: Int) = ShortArray(count).also { out ->
                var value = 0
                for (i in 0 until count) {
                    val z = (bytes[at + i].toInt() and 255) or ((bytes[at + count + i].toInt() and 255) shl 8)
                    value += (z ushr 1) xor -(z and 1)
                    out[i] = value.toShort()
                }
                at += count * 2
            }
            val bodies = List(2) { List(6) { plane(n) } }
            val uv = List(2) { plane(n) }
            val indices = plane(triangles)
            val vertices = Physique.entries.zip(bodies).associate { (physique, planes) ->
                val out = ByteBuffer.allocateDirect(n * STRIDE).order(ByteOrder.nativeOrder())
                for (i in 0 until n) (planes + uv).forEach { out.putShort(it[i]) }
                out.flip()
                physique to out
            }
            val order = ByteBuffer.allocateDirect(triangles * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
            order.put(indices).flip()
            return Mesh(vertices, order)
        }
    }
}

private fun buffer(kind: Int, data: java.nio.Buffer, unit: Int): Int {
    val id = IntArray(1).also { glGenBuffers(1, it, 0) }[0]
    glBindBuffer(kind, id)
    glBufferData(kind, if (data is ByteBuffer) data.remaining() else data.remaining() * unit, data, GL_STATIC_DRAW)
    return id
}

private class Pixels(val size: Int, val gray: ByteArray)

/** Un canal de la imagen, que son todas grises. */
private fun pixels(assets: AssetManager, name: String): Pixels {
    val bitmap = assets.open("figure/$name.webp").use { BitmapFactory.decodeStream(it) }
    val size = bitmap.width
    val gray = ByteArray(size * size)
    val row = IntArray(size)
    for (y in 0 until size) {
        bitmap.getPixels(row, 0, size, 0, y, size, 1)
        for (x in 0 until size) gray[y * size + x] = (row[x] shr 8).toByte()
    }
    bitmap.recycle()
    return Pixels(size, gray)
}

private fun texture(channels: List<Pixels>, store: Int, format: Int, smooth: Boolean): Int {
    val size = channels[0].size
    val data = ByteBuffer.allocateDirect(size * size * channels.size)
    if (channels.size == 1) data.put(channels[0].gray)
    else for (i in 0 until size * size) channels.forEach { data.put(it.gray[i]) }
    data.flip()
    val id = IntArray(1).also { glGenTextures(1, it, 0) }[0]
    glBindTexture(GL_TEXTURE_2D, id)
    glPixelStorei(GL_UNPACK_ALIGNMENT, 1)
    glTexImage2D(GL_TEXTURE_2D, 0, store, size, size, 0, format, GL_UNSIGNED_BYTE, data)
    if (smooth) {
        glGenerateMipmap(GL_TEXTURE_2D)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR)
    } else {
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST)
    }
    return id
}

private fun program(vertex: String, fragment: String): Int {
    val program = glCreateProgram()
    listOf(GL_VERTEX_SHADER to vertex, GL_FRAGMENT_SHADER to fragment).forEach { (kind, source) ->
        val shader = glCreateShader(kind)
        glShaderSource(shader, "#version 300 es\nprecision highp float;\nprecision highp int;\nprecision highp sampler2D;\n$source")
        glCompileShader(shader)
        val ok = IntArray(1).also { glGetShaderiv(shader, GL_COMPILE_STATUS, it, 0) }[0]
        check(ok != 0) { glGetShaderInfoLog(shader) }
        glAttachShader(program, shader)
        glDeleteShader(shader)
    }
    glLinkProgram(program)
    val ok = IntArray(1).also { glGetProgramiv(program, GL_LINK_STATUS, it, 0) }[0]
    check(ok != 0) { glGetProgramInfoLog(program) }
    return program
}

private const val BODY_VERTEX = """
layout(location=0) in vec3 position;
layout(location=1) in vec3 normal;
layout(location=2) in vec2 coord;
uniform mat3 turn;
uniform vec4 view;
out vec3 vNormal, vTurned, vBody;
out vec2 vCoord;
void main() {
    vBody = position / 150.0;
    vTurned = turn * vBody;
    vNormal = turn * normal / 511.0;
    vCoord = coord / 32767.0;
    gl_Position = vec4((vTurned.x - view.w) * view.x, (vTurned.y - view.y) * view.z, -vTurned.z * 0.004, 1.0);
}"""

/** Luz en tres tonos y líneas en los surcos. La etiqueta del músculo se decide con los cuatro texeles vecinos, sin mezclarlos. */
private const val BODY_FRAGMENT = """
in vec3 vNormal, vTurned, vBody;
in vec2 vCoord;
layout(location=0) out vec4 color;
layout(location=1) out vec4 part;
uniform vec4 cut;
uniform sampler2D relief, grooves, labels;
uniform mat3 turn;
uniform vec3 palette[19];
uniform float line;
const vec3 LIGHT = vec3(-0.5254, 0.6264, 0.6062);
void main() {
    // El cuello se corta en un plano inclinado; lo que se ve por el hueco es la tapa.
    if (vBody.y > cut.x - cut.y * (vBody.z - cut.z) && vBody.y > cut.w) discard;
    bool cap = !gl_FrontFacing;
    vec2 size = vec2(textureSize(labels, 0));
    vec2 u = vCoord * size - 0.5, f = fract(u);
    ivec2 base = ivec2(floor(u)), top = ivec2(size) - 1;
    int k[4];
    float w[4];
    for (int i = 0; i < 4; i++) {
        ivec2 e = ivec2(i & 1, i >> 1);
        k[i] = int(texelFetch(labels, clamp(base + e, ivec2(0), top), 0).r * 255.0 / 13.0 + 0.5);
        w[i] = (e.x == 1 ? f.x : 1.0 - f.x) * (e.y == 1 ? f.y : 1.0 - f.y);
    }
    int id = 0;
    float best = -1.0;
    for (int i = 0; i < 4; i++) {
        float s = 0.0;
        for (int j = 0; j < 4; j++) if (k[j] == k[i]) s += w[j];
        if (s > best) { best = s; id = k[i]; }
    }
    id = min(id, 18);
    float tall = cut.x / 156.5, y = vBody.y / tall;
    // El cuádriceps acaba en curva encima de la rodilla.
    if (id == 9 && y < 55.0 + min(2.5, 0.5 * pow(max(0.0, 7.0 - abs(vBody.x) / tall), 2.0))) id = 0;
    float groove = texture(grooves, vCoord).r;
    vec3 n = normalize(vNormal);
    vec2 slope = (texture(relief, vCoord, 1.4).gb - 0.502) * (255.0 / 36.0) * size / 255.0 * 1.1;
    vec2 tx = dFdx(vCoord), ty = dFdy(vCoord);
    vec3 dx = dFdx(vTurned), dy = dFdy(vTurned), r1 = cross(dy, n), r2 = cross(n, dx);
    float det = dot(dx, r1);
    vec3 m = normalize(abs(det) * n - sign(det) * (dot(slope, tx) * r1 + dot(slope, ty) * r2));
    if (cap) { m = normalize(turn * vec3(0.0, 1.0, cut.y)); id = 0; groove = 0.0; }
    float l = dot(m, LIGHT) * 0.5 + 0.5, soft = fwidth(l) * 0.8 + 0.004;
    float tone = mix(0.55, 0.86, smoothstep(0.44 - soft, 0.44 + soft, l));
    tone = mix(tone, 1.22, smoothstep(0.885 - soft, 0.885 + soft, l));
    float texel = sqrt(abs(tx.x * ty.y - tx.y * ty.x)) * size.x;
    float far = max(0.0, (1.0 - groove) * 255.0 / 14.0 - 0.6) / max(texel, 1e-4);
    float mark = 1.0 - smoothstep(line - 0.6, line + 0.6, far);
    if (abs(vBody.x) < 1.3 && vBody.z < 0.0) mark = 0.0;
    if (id == 0 && y > 40.0 && y < 62.0) mark = 0.0;
    // La línea del centro de la espalda, que la textura no trae limpia.
    if (vBody.z < 0.0 && (id == 16 || id == 2 || id == 15)) {
        float mid = abs(vBody.x) / max(fwidth(vBody.x), 1e-5);
        mark = max(mark, (1.0 - smoothstep(line - 0.6, line + 0.6, mid)) * (id == 2 ? 1.0 - smoothstep(138.0, 146.0, y) : 1.0));
    }
    vec3 c = palette[id];
    c = tone <= 1.0 ? c * tone : mix(c, vec3(1.0), tone - 1.0);
    color = vec4(mix(c, vec3(0.043), mark), 1.0);
    float z = clamp(vTurned.z / 120.0 + 0.5, 0.0, 1.0) * 255.0;
    part = vec4(float(id == 18 ? 6 : id) / 32.0 + 0.02, floor(z) / 255.0, fract(z), 1.0);
}"""

private const val SCREEN_VERTEX = """
void main() {
    vec2 p = vec2(gl_VertexID == 1 ? 3.0 : -1.0, gl_VertexID == 2 ? 3.0 : -1.0);
    gl_Position = vec4(p, 0.0, 1.0);
}"""

/** Traza donde cambia el músculo o salta la profundidad (radio x) y alrededor de la silueta (radio y). */
private const val INK_FRAGMENT = """
uniform sampler2D colors, parts;
uniform vec2 size, radius;
out vec4 result;
float deep(vec4 d) { return (d.g * 255.0 + d.b) / 255.0 * 120.0; }
void main() {
    ivec2 p = ivec2(gl_FragCoord.xy), top = ivec2(size) - 1;
    vec4 c = texelFetch(colors, p, 0), d = texelFetch(parts, p, 0);
    float inside = 0.0, around = 0.0;
    for (int j = 0; j < 2; j++) {
        float r = j == 0 ? 0.5 : 1.0;
        for (int i = 0; i < 8; i++) {
            float a = float(i) * 0.3927 + (j == 0 ? 0.2 : 0.0);
            vec2 v = vec2(cos(a), sin(a));
            ivec2 near = ivec2(round(v * radius.x * r)), away = ivec2(round(v * radius.y * r));
            if (d.a > 0.5) {
                vec4 p1 = texelFetch(parts, clamp(p + near, ivec2(0), top), 0), p2 = texelFetch(parts, clamp(p - near, ivec2(0), top), 0);
                if ((p1.a > 0.5 && abs(p1.r - d.r) > 0.01) || (p2.a > 0.5 && abs(p2.r - d.r) > 0.01)) inside = 1.0;
                if (p1.a > 0.5 && p2.a > 0.5 && abs(deep(p1) + deep(p2) - 2.0 * deep(d)) > 1.6) inside = 1.0;
            }
            float f1 = texelFetch(parts, clamp(p + away, ivec2(0), top), 0).a, f2 = texelFetch(parts, clamp(p - away, ivec2(0), top), 0).a;
            if ((f1 > 0.5) != (d.a > 0.5) || (f2 > 0.5) != (d.a > 0.5)) around = 1.0;
        }
    }
    float alpha = d.a > 0.5 || around > 0.0 ? 1.0 : 0.0;
    result = vec4(mix(c.rgb, vec3(0.043), max(inside, around)) * alpha, alpha);
}"""

private const val SHRINK_FRAGMENT = """
uniform sampler2D drawing;
uniform vec4 area;
out vec4 result;
void main() {
    vec2 unit = vec2(area.z, abs(area.w)), at = gl_FragCoord.xy * unit;
    if (area.w < 0.0) at.y = 1.0 - at.y;
    vec4 sum = vec4(0.0);
    for (int i = 0; i < 4; i++) sum += texture(drawing, (at + (vec2(i & 1, i >> 1) - 0.5) * 0.5 * unit) * area.xy);
    result = sum * 0.25;
}"""
