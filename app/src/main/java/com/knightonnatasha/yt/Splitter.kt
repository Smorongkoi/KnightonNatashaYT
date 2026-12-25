package com.knightonnatasha.yt

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * รับภาพชุดเดียวจาก VirtualDisplay แล้ววาดออกหลายจอ (จอรถและมือถือ)
 * ไม่มีจอปลายทางก็ยังรับภาพต่อ วิดีโอจึงไม่หยุดเมื่อผู้ใช้สลับไปแผนที่
 * งาน GL ทั้งหมดอยู่บนเธรดเดียว
 */
class Splitter(width: Int, height: Int) {
    private class Output(val egl: EGLSurface, val w: Int, val h: Int)

    private val thread = HandlerThread("splitter").apply { start() }
    private val handler = Handler(thread.looper)
    private val outputs = LinkedHashMap<String, Output>()

    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var idle: EGLSurface = EGL14.EGL_NO_SURFACE
    private lateinit var config: EGLConfig
    private lateinit var texture: SurfaceTexture
    private var program = 0
    private var hasFrame = false
    private var released = false
    private val matrix = FloatArray(16)
    private var srcW = width
    private var srcH = height

    lateinit var input: Surface
        private set

    init {
        var failure: Throwable? = null
        sync { runCatching { setUp() }.onFailure { failure = it } }
        failure?.let { thread.quitSafely(); throw IllegalStateException("GL setup failed", it) }
    }

    fun resize(width: Int, height: Int) = sync {
        srcW = width
        srcH = height
        texture.setDefaultBufferSize(width, height)
    }

    fun add(name: String, surface: Surface, width: Int, height: Int) = sync {
        drop(name)
        if (released || !surface.isValid) return@sync
        val egl = runCatching {
            EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
        }.getOrNull()
        if (egl == null || egl == EGL14.EGL_NO_SURFACE) {
            Log.w("Splitter", "cannot draw on $name: ${EGL14.eglGetError()}")
            return@sync
        }
        val out = Output(egl, width, height)
        outputs[name] = out
        if (hasFrame) draw(name, out)
    }

    /** กลับมาเมื่อเลิกใช้ Surface แล้วจริง ๆ เจ้าของจึงทำลายต่อได้ปลอดภัย */
    fun remove(name: String) = sync { drop(name) }

    fun release() {
        sync {
            released = true
            outputs.keys.toList().forEach(::drop)
            input.release()
            texture.release()
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, idle)
            EGL14.eglDestroyContext(display, context)
        }
        thread.quitSafely()
    }

    private fun sync(block: () -> Unit) {
        val done = CountDownLatch(1)
        if (!handler.post { try { block() } finally { done.countDown() } }) return
        if (!done.await(3, TimeUnit.SECONDS)) Log.w("Splitter", "GL thread is slow")
    }

    private fun drop(name: String) {
        val o = outputs.remove(name) ?: return
        EGL14.eglMakeCurrent(display, idle, idle, context)
        EGL14.eglDestroySurface(display, o.egl)
    }

    private fun onFrame() {
        if (released) return
        EGL14.eglMakeCurrent(display, idle, idle, context)
        texture.updateTexImage()
        texture.getTransformMatrix(matrix)
        hasFrame = true
        outputs.entries.toList().forEach { (name, o) -> draw(name, o) }
    }

    private fun draw(name: String, o: Output) {
        if (!EGL14.eglMakeCurrent(display, o.egl, o.egl, context)) { drop(name); return }
        EGL14.eglSwapInterval(display, 0) // จอหนึ่งช้าต้องไม่หน่วงอีกจอ
        GLES20.glViewport(0, 0, o.w, o.h)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        val f = Fit.of(srcW, srcH, o.w, o.h)
        GLES20.glViewport(f.x, f.y, f.w, f.h)
        GLES20.glUseProgram(program)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "m"), 1, false, matrix, 0)
        val p = GLES20.glGetAttribLocation(program, "p")
        GLES20.glEnableVertexAttribArray(p)
        GLES20.glVertexAttribPointer(p, 2, GLES20.GL_FLOAT, false, 0, QUAD)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        if (!EGL14.eglSwapBuffers(display, o.egl)) drop(name)
    }

    private fun setUp() {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val v = IntArray(2)
        check(EGL14.eglInitialize(display, v, 0, v, 1)) { "eglInitialize" }
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        val want = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_NONE,
        )
        check(EGL14.eglChooseConfig(display, want, 0, configs, 0, 1, count, 0) && count[0] > 0) { "eglChooseConfig" }
        config = configs[0]!!
        context = EGL14.eglCreateContext(
            display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        idle = EGL14.eglCreatePbufferSurface(
            display, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
        check(EGL14.eglMakeCurrent(display, idle, idle, context)) { "eglMakeCurrent" }

        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, shader(GLES20.GL_VERTEX_SHADER, VERTEX))
        GLES20.glAttachShader(program, shader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT))
        GLES20.glLinkProgram(program)
        val ok = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, ok, 0)
        check(ok[0] == GLES20.GL_TRUE) { GLES20.glGetProgramInfoLog(program) }

        val id = IntArray(1)
        GLES20.glGenTextures(1, id, 0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, id[0])
        for (k in listOf(GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER))
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, k, GLES20.GL_LINEAR)
        for (k in listOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T))
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, k, GLES20.GL_CLAMP_TO_EDGE)
        texture = SurfaceTexture(id[0])
        texture.setDefaultBufferSize(srcW, srcH)
        texture.setOnFrameAvailableListener({ onFrame() }, handler)
        input = Surface(texture)
    }

    private fun shader(type: Int, source: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, source)
        GLES20.glCompileShader(s)
        val ok = IntArray(1)
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
        check(ok[0] == GLES20.GL_TRUE) { GLES20.glGetShaderInfoLog(s) }
        return s
    }

    private companion object {
        const val VERTEX = "attribute vec2 p; uniform mat4 m; varying vec2 t;" +
            "void main(){ gl_Position=vec4(p,0.0,1.0); t=(m*vec4(p*0.5+0.5,0.0,1.0)).xy; }"
        const val FRAGMENT = "#extension GL_OES_EGL_image_external : require\n" +
            "precision mediump float; varying vec2 t; uniform samplerExternalOES s;" +
            "void main(){ gl_FragColor=vec4(texture2D(s,t).rgb,1.0); }"
        val QUAD: FloatBuffer = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer()
            .apply { put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); position(0) }
    }
}
