package dev.appgym.ui.figure

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.util.LruCache
import android.view.Choreographer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** El hilo con el contexto de OpenGL: mueve las figuras que se ven y saca imágenes sueltas. */
internal object FigureEngine {
    private const val TAG = "Figura"

    /** 60 por segundo aunque la pantalla vaya a 120: el giro es lento y así gasta la mitad. */
    private const val FRAME_NANOS = 15_000_000L

    private val thread by lazy { HandlerThread("figura").apply { start() } }
    private val handler by lazy { Handler(thread.looper) }

    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var config: EGLConfig? = null
    private var idle: EGLSurface = EGL14.EGL_NO_SURFACE
    private var gl: FigureGl? = null
    private var broken = false

    private class Screen(val figure: LiveFigure, val surface: EGLSurface, val width: Int, val height: Int)

    private val screens = LinkedHashMap<SurfaceTexture, Screen>()
    private var running = false
    private var last = 0L
    private val frame = Choreographer.FrameCallback(::tick)

    private data class Key(val look: FigureLook, val width: Int, val height: Int)

    private val images = object : LruCache<Key, ImageBitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: Key, value: ImageBitmap) = value.width * value.height * 4
    }

    /** Lo deja listo antes de que haga falta. */
    fun warm(app: Context) {
        handler.post { ready(app) }
    }

    fun attach(app: Context, texture: SurfaceTexture, figure: LiveFigure, width: Int, height: Int) {
        handler.post {
            release(texture)
            if (!ready(app)) return@post
            val surface = EGL14.eglCreateWindowSurface(display, config, texture, intArrayOf(EGL14.EGL_NONE), 0)
            if (surface == null || surface == EGL14.EGL_NO_SURFACE) return@post
            screens[texture] = Screen(figure, surface, width, height)
            wake()
        }
    }

    /** Suelta la textura al acabar: hasta entonces puede haber un dibujo a medias. */
    fun detach(texture: SurfaceTexture) {
        handler.post {
            release(texture)
            texture.release()
            if (screens.isEmpty()) gl?.releaseCanvas()
        }
    }

    /** Hay algo nuevo que dibujar. */
    fun invalidate() {
        handler.post(::wake)
    }

    fun cached(look: FigureLook, width: Int, height: Int): ImageBitmap? = images[Key(look, width, height)]

    /** La figura quieta; null si el móvil no puede dibujarla. */
    suspend fun image(app: Context, look: FigureLook, width: Int, height: Int, density: Float): ImageBitmap? =
        suspendCancellableCoroutine { next ->
            handler.post {
                val key = Key(look, width, height)
                val image = images[key] ?: try {
                    if (next.isActive && ready(app) && current(idle)) gl?.bitmap(look, width, height, density)?.asImageBitmap()
                        ?.also { images.put(key, it) } else null
                } catch (e: RuntimeException) {
                    Log.w(TAG, "No se ha podido dibujar", e)
                    null
                }
                if (screens.isEmpty()) gl?.releaseCanvas()
                next.resume(image)
            }
        }

    private fun release(texture: SurfaceTexture) {
        val screen = screens.remove(texture) ?: return
        current(idle)
        EGL14.eglDestroySurface(display, screen.surface)
    }

    private fun wake() {
        if (running || screens.isEmpty()) return
        running = true
        Choreographer.getInstance().postFrameCallback(frame)
    }

    private fun tick(now: Long) {
        running = false
        val gl = gl ?: return
        if (now - last < FRAME_NANOS) return wake()
        last = now
        var more = false
        screens.values.toList().forEach { screen ->
            val look = screen.figure.step(now) ?: return@forEach
            more = more || screen.figure.moving
            if (!current(screen.surface)) return@forEach
            try {
                gl.draw(look, screen.figure.turn, screen.width, screen.height, screen.figure.density)
            } catch (e: RuntimeException) {
                Log.w(TAG, "No se ha podido dibujar", e)
                broken = true
                return
            }
            EGL14.eglSwapBuffers(display, screen.surface)
        }
        if (more) wake()
    }

    private fun current(surface: EGLSurface) = EGL14.eglMakeCurrent(display, surface, surface, context)

    private fun ready(app: Context): Boolean {
        if (gl != null) return true
        if (broken) return false
        try {
            open()
            gl = FigureGl(app.assets)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Sin figura 3D", e)
            broken = true
        }
        return gl != null
    }

    private fun open() {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1)) { "eglInitialize" }
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        val wanted = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_NONE,
        )
        check(EGL14.eglChooseConfig(display, wanted, 0, configs, 0, 1, count, 0) && count[0] > 0) { "eglChooseConfig" }
        config = configs[0]
        context = EGL14.eglCreateContext(
            display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0,
        )
        check(context != EGL14.EGL_NO_CONTEXT) { "eglCreateContext" }
        idle = EGL14.eglCreatePbufferSurface(display, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
        check(current(idle)) { "eglMakeCurrent" }
    }
}
