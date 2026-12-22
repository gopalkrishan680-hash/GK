package com.gk.sketchreel

import android.graphics.Bitmap
import android.opengl.*
import android.view.Surface
import com.gk.sketchreel.core.RevealTiming
import com.gk.sketchreel.core.SketchMaps
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Offscreen GL context that draws straight into the video encoder. */
class EncoderSurface(private val surface: Surface) {
    private val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    private val context: EGLContext
    private val window: EGLSurface

    init {
        val v = IntArray(2)
        check(EGL14.eglInitialize(display, v, 0, v, 1)) { "EGL init" }
        val configs = arrayOfNulls<EGLConfig>(1)
        val n = IntArray(1)
        EGL14.eglChooseConfig(display, intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGLExt.EGL_RECORDABLE_ANDROID, 1, EGL14.EGL_NONE,
        ), 0, configs, 0, 1, n, 0)
        check(n[0] > 0) { "EGL config" }
        context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        window = EGL14.eglCreateWindowSurface(display, configs[0], surface, intArrayOf(EGL14.EGL_NONE), 0)
        check(EGL14.eglMakeCurrent(display, window, window, context)) { "EGL current" }
    }

    fun swap(ptsNs: Long) {
        EGLExt.eglPresentationTimeANDROID(display, window, ptsNs)
        check(EGL14.eglSwapBuffers(display, window)) { "EGL swap" }
    }

    fun release() {
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(display, window); EGL14.eglDestroyContext(display, context)
        EGL14.eglReleaseThread(); EGL14.eglTerminate(display); surface.release()
    }
}

class Painter {
    private val quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); position(0)
    }
    private val identity = FloatArray(16).also { Matrix.setIdentityM(it, 0) }

    // vUv has y pointing down, like the picture.
    private val vertex = """
        attribute vec2 p; varying vec2 vUv; uniform vec2 uScale;
        void main() { gl_Position = vec4(p, 0.0, 1.0); vUv = vec2(p.x, -p.y) * 0.5 * uScale + 0.5; }
    """
    private val sketch = program(vertex, """
        precision highp float; varying vec2 vUv;
        uniform sampler2D uColor, uLine, uMap; uniform vec2 uP; uniform float uAlpha;
        float rev(float t, float p) { return smoothstep(-${RevealTiming.EDGE}, ${RevealTiming.EDGE}, p - t); }
        void main() {
            vec4 m = texture2D(uMap, vUv);
            float l = 1.0 - (1.0 - texture2D(uLine, vUv).r) * rev(m.r, uP.x);
            vec3 c = mix(vec3(l), texture2D(uColor, vUv).rgb, rev(m.a, uP.y));
            gl_FragColor = vec4(mix(vec3(1.0), c, uAlpha), 1.0);
        }
    """)
    private val photo = program(vertex, """
        precision highp float; varying vec2 vUv; uniform sampler2D uColor; uniform float uAlpha;
        void main() { gl_FragColor = vec4(mix(vec3(1.0), texture2D(uColor, vUv).rgb, uAlpha), 1.0); }
    """)
    private val clip = program(vertex, """
        #extension GL_OES_EGL_image_external : require
        precision highp float; varying vec2 vUv; uniform samplerExternalOES uColor; uniform float uAlpha; uniform mat4 uTex;
        void main() {
            vec2 uv = (uTex * vec4(vUv.x, 1.0 - vUv.y, 0.0, 1.0)).xy;
            gl_FragColor = vec4(mix(vec3(1.0), texture2D(uColor, uv).rgb, uAlpha), 1.0);
        }
    """)

    fun clear(w: Int, h: Int) { GLES20.glViewport(0, 0, w, h); GLES20.glClearColor(1f, 1f, 1f, 1f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT) }

    fun sketch(color: Int, line: Int, map: Int, s: RevealTiming.State, alpha: Float, multiply: Boolean) {
        GLES20.glUseProgram(sketch)
        bind(sketch, "uColor", 0, GLES20.GL_TEXTURE_2D, color)
        bind(sketch, "uLine", 1, GLES20.GL_TEXTURE_2D, line)
        bind(sketch, "uMap", 2, GLES20.GL_TEXTURE_2D, map)
        GLES20.glUniform2f(GLES20.glGetUniformLocation(sketch, "uP"), s.line, s.color)
        if (multiply) { GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_DST_COLOR, GLES20.GL_ZERO) }
        draw(sketch, 1f, 1f, alpha)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    fun photo(tex: Int, zoom: Float, alpha: Float) {
        GLES20.glUseProgram(photo); bind(photo, "uColor", 0, GLES20.GL_TEXTURE_2D, tex); draw(photo, 1f / zoom, 1f / zoom, alpha)
    }

    fun clip(tex: Int, matrix: FloatArray?, sx: Float, sy: Float, alpha: Float) {
        GLES20.glUseProgram(clip); bind(clip, "uColor", 0, GLES11Ext.GL_TEXTURE_EXTERNAL_OES, tex)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(clip, "uTex"), 1, false, matrix ?: identity, 0)
        draw(clip, sx, sy, alpha)
    }

    private fun draw(p: Int, sx: Float, sy: Float, alpha: Float) {
        GLES20.glUniform2f(GLES20.glGetUniformLocation(p, "uScale"), sx, sy)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(p, "uAlpha"), alpha)
        val a = GLES20.glGetAttribLocation(p, "p")
        GLES20.glEnableVertexAttribArray(a)
        GLES20.glVertexAttribPointer(a, 2, GLES20.GL_FLOAT, false, 0, quad)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        val e = GLES20.glGetError(); check(e == GLES20.GL_NO_ERROR) { "GL error $e" }
    }

    private fun bind(p: Int, name: String, unit: Int, target: Int, tex: Int) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit); GLES20.glBindTexture(target, tex)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(p, name), unit)
    }

    companion object {
        fun texture(target: Int = GLES20.GL_TEXTURE_2D): Int {
            val id = IntArray(1)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glGenTextures(1, id, 0); GLES20.glBindTexture(target, id[0])
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            return id[0]
        }

        fun texture(b: Bitmap): Int = texture().also { GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0) }

        fun lineTexture(m: SketchMaps): Int = texture().also { upload(GLES20.GL_LUMINANCE, m.width, m.height, m.line) }

        /** Pencil time in the luminance channel, brush time in alpha. */
        fun mapTexture(m: SketchMaps): Int = texture().also {
            val both = ByteArray(m.lineTime.size * 2)
            for (i in m.lineTime.indices) { both[i * 2] = m.lineTime[i]; both[i * 2 + 1] = m.colorTime[i] }
            upload(GLES20.GL_LUMINANCE_ALPHA, m.mapWidth, m.mapHeight, both)
        }

        private fun upload(format: Int, w: Int, h: Int, data: ByteArray) {
            GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, format, w, h, 0, format, GLES20.GL_UNSIGNED_BYTE, ByteBuffer.wrap(data))
        }

        fun delete(vararg ids: Int) = GLES20.glDeleteTextures(ids.size, ids, 0)

        private fun program(v: String, f: String): Int {
            val p = GLES20.glCreateProgram()
            for ((type, src) in listOf(GLES20.GL_VERTEX_SHADER to v, GLES20.GL_FRAGMENT_SHADER to f)) {
                val s = GLES20.glCreateShader(type)
                GLES20.glShaderSource(s, src.trim()); GLES20.glCompileShader(s)
                val ok = IntArray(1); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
                check(ok[0] != 0) { "Shader: " + GLES20.glGetShaderInfoLog(s) }
                GLES20.glAttachShader(p, s)
            }
            GLES20.glLinkProgram(p)
            val ok = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
            check(ok[0] != 0) { "Program: " + GLES20.glGetProgramInfoLog(p) }
            return p
        }
    }
}
