package com.desarrollodroide.adventurelog.feature.world.ui.screen

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14.*
import android.opengl.GLES20.*
import android.os.Handler
import android.os.HandlerThread
import android.view.TextureView
import androidx.compose.ui.graphics.Color
import com.desarrollodroide.adventurelog.feature.world.Camera
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Own the EGL setup so even context and window creation failures can return to World.
internal class GlobeView(
    context: Context,
    private val codes: Set<String>,
    private val colors: GlobeColors,
    private val unavailable: () -> Unit
) : TextureView(context), TextureView.SurfaceTextureListener {
    private var worker: Handler? = null
    @Volatile private var scene: Earth? = null
    @Volatile private var camera = Camera(0f, 0f, 1f)

    init {
        surfaceTextureListener = this
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!isHardwareAccelerated) post { if (isAttachedToWindow) unavailable() }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        // Superclass construction may call this before fields are initialized.
        if (visibility == VISIBLE && worker != null) render(camera)
    }

    fun pick(u: Float, v: Float, width: Float, height: Float, camera: Camera) =
        scene?.pick(u, v, width, height, camera)

    fun render(next: Camera) {
        camera = next
        worker?.run {
            removeCallbacks(draw)
            post(draw)
        }
    }

    private val draw = Runnable {
        val earth = scene ?: return@Runnable
        if (android.os.Looper.myLooper() !== earth.looper) return@Runnable
        try {
            earth.draw(camera)
        } catch (failure: Exception) {
            android.util.Log.w("World", "Globe unavailable", failure)
            post { if (scene === earth && isAttachedToWindow) unavailable() }
        }
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        val thread = HandlerThread("World globe").apply { start() }
        scene = Earth(context.applicationContext, codes, colors, texture, thread.looper)
        worker = Handler(thread.looper)
        render(camera)
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {
        render(camera)
    }

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        val handler = worker ?: return true
        val earth = scene
        scene = null
        worker = null
        handler.removeCallbacks(draw)
        handler.post {
            earth?.release()
            texture.release()
            handler.looper.quit()
        }
        return false
    }
}

private class Earth(
    private val context: Context,
    private val visited: Set<String>,
    private val colors: GlobeColors,
    private val texture: SurfaceTexture,
    val looper: android.os.Looper
) {
    private var display = EGL_NO_DISPLAY
    private var surface = EGL_NO_SURFACE
    private var egl = EGL_NO_CONTEXT

    private fun initialize() {
        display = eglGetDisplay(EGL_DEFAULT_DISPLAY)
        check(eglInitialize(display, null, 0, null, 0))
        val attributes = intArrayOf(
            EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT, EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
            EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_NONE
        )
        val configs = arrayOfNulls<android.opengl.EGLConfig>(1)
        val count = IntArray(1)
        check(eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0) && count[0] > 0)
        egl = eglCreateContext(display, configs[0], EGL_NO_CONTEXT, intArrayOf(EGL_CONTEXT_CLIENT_VERSION, 2, EGL_NONE), 0)
        check(egl != EGL_NO_CONTEXT)
        surface = eglCreateWindowSurface(display, configs[0], texture, intArrayOf(EGL_NONE), 0)
        check(surface != EGL_NO_SURFACE && eglMakeCurrent(display, surface, surface, egl))
        glGetIntegerv(GL_MAX_TEXTURE_SIZE, count, 0)
        check(count[0] >= 4096)
        upload()
    }

    fun release() {
        if (display == EGL_NO_DISPLAY) return
        eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT)
        if (surface != EGL_NO_SURFACE) eglDestroySurface(display, surface)
        if (egl != EGL_NO_CONTEXT) eglDestroyContext(display, egl)
        eglTerminate(display)
        eglReleaseThread()
    }

    private var program = 0
    private var names = emptyList<String>()
    @Volatile private var indices: ByteArray? = null

    // Invert the exact camera used by the fragment shader. Screen y grows downward.
    fun pick(u: Float, v: Float, width: Float, height: Float, c: Camera): String? {
        val map = indices ?: return null
        val index = c.pixel(u, v, width, height) ?: return null
        return names[map[index].toInt() and 255]
    }
    private val quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        put(floatArrayOf(-1f,-1f, 1f,-1f, -1f,1f, 1f,1f))
        position(0)
    }

    private fun upload() {
        program = glCreateProgram()
        fun attach(type: Int, source: String) {
            val shader = glCreateShader(type)
            glShaderSource(shader, source)
            glCompileShader(shader)
            val compiled = IntArray(1)
            glGetShaderiv(shader, GL_COMPILE_STATUS, compiled, 0)
            check(compiled[0] == GL_TRUE) { glGetShaderInfoLog(shader) }
            glAttachShader(program, shader)
            glDeleteShader(shader)
        }
        attach(GL_VERTEX_SHADER, "attribute vec2 p; varying vec2 uv; void main(){ uv=p; gl_Position=vec4(p,0.,1.); }")
        attach(GL_FRAGMENT_SHADER, fragment)
        glBindAttribLocation(program, 0, "p")
        glLinkProgram(program)
        val linked = IntArray(1)
        glGetProgramiv(program, GL_LINK_STATUS, linked, 0)
        check(linked[0] == GL_TRUE) { glGetProgramInfoLog(program) }
        glUseProgram(program)
        fun tint(name: String, color: Color) {
            glUniform3f(glGetUniformLocation(program, name), color.red, color.green, color.blue)
        }
        tint("bg", colors.background)
        tint("visited", colors.visited)
        tint("other", colors.other)
        tint("ocean", colors.ocean)
        tint("border", colors.border)
        tint("rim", colors.rim)
        glEnableVertexAttribArray(0)
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 0, quad)

        // The bundled raster stores a country index per pixel and a 256-entry ISO alpha-2 table.
        val pixels = ByteArray(4096 * 2048)
        DataInputStream(context.assets.open("earth.bin").buffered()).use { input ->
            val header = ByteArray(512)
            input.readFully(header)
            names = String(header, Charsets.US_ASCII).chunked(2)
            val palette = names.mapIndexed { i, iso ->
                when { i == 0 -> 0; iso in visited -> 255; else -> 128 }.toByte()
            }.toByteArray()
            input.readFully(pixels)
            indices = pixels.copyOf()
            for (i in pixels.indices) {
                val id = pixels[i]
                val edge = (i % 4096 != 4095 && pixels[i + 1] != id && pixels[i + 1] != 0.toByte()) ||
                    (i < pixels.size - 4096 && pixels[i + 4096] != id && pixels[i + 4096] != 0.toByte())
                val value = palette[id.toInt() and 255].toInt() and 255
                pixels[i] = (if (edge && value != 0) value - 46 else value).toByte()
            }
        }
        val id = IntArray(1)
        glGenTextures(1, id, 0)
        glBindTexture(GL_TEXTURE_2D, id[0])
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        glTexImage2D(GL_TEXTURE_2D, 0, GL_LUMINANCE, 4096, 2048, 0, GL_LUMINANCE, GL_UNSIGNED_BYTE, ByteBuffer.wrap(pixels))
    }

    fun draw(c: Camera) {
        if (display == EGL_NO_DISPLAY) initialize()
        val size = IntArray(2)
        check(eglQuerySurface(display, surface, EGL_WIDTH, size, 0))
        check(eglQuerySurface(display, surface, EGL_HEIGHT, size, 1))
        glViewport(0, 0, size[0], size[1])
        val short = minOf(size[0], size[1]).coerceAtLeast(1).toFloat()
        glUniform2f(glGetUniformLocation(program, "area"), size[0] / short, size[1] / short)
        val tilt = c.lat * PI / 180
        glUniform4f(glGetUniformLocation(program, "eye"), c.lon/360f, sin(tilt).toFloat(), cos(tilt).toFloat(), c.scale)
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)
        check(glGetError() == GL_NO_ERROR && eglSwapBuffers(display, surface))
    }
}

// Orthographic projection. Rotate the front hemisphere into geographic coordinates.
private const val fragment = """
precision highp float;
varying vec2 uv;
uniform vec2 area;
uniform vec4 eye;
uniform vec3 bg, visited, other, ocean, border, rim;
uniform sampler2D earth;
void main(){
    vec2 p = uv * area / (0.916 * eye.w);
    float r = length(p);
    if(r > 1.0){
        gl_FragColor = vec4(mix(bg, rim, 0.35 * exp(-55.0*(r-1.0))), 1.);
        return;
    }
    float z = sqrt(max(0.,1.-r*r));
    float y = p.y*eye.z + z*eye.y;
    float lon = atan(p.x,z*eye.z-p.y*eye.y);
    vec2 st = vec2(0.5+eye.x+lon/6.2831853,0.5-asin(clamp(y,-1.,1.))/3.14159265);
    float v = texture2D(earth,st).r;
    vec3 land = mix(other,visited,smoothstep(0.55,0.90,v));
    vec3 color = mix(ocean,land,smoothstep(0.06,0.42,v));
    color = mix(color, border, 0.5 * (1.0 - smoothstep(0.0,0.16,min(abs(v-0.322),abs(v-0.82)))));
    float light = dot(vec3(p,z),vec3(-0.4,0.42,0.81));
    color *= 0.74 + 0.32*light;
    color = mix(color, rim, 0.35*pow(1.-z,3.));
    gl_FragColor = vec4(color,1.);
}
"""
