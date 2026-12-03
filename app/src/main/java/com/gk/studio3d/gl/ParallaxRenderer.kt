package com.gk.studio3d.gl

import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLUtils
import com.gk.studio3d.model.FrameParams
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Draws a photo with a depth map as a 3D parallax scene.
 *
 * For every output pixel the shader marches through depth layers from near (1) to far (0).
 * At layer L the camera (zoom, dolly, offset) maps the pixel to an image position; the first layer
 * whose depth-map value is >= L is the visible surface. A few bisection steps refine the hit.
 * Near objects therefore move more than far ones and correctly cover what is behind them.
 *
 * Must be used on a thread with a current GLES 2.0 context.
 */
class ParallaxRenderer {
    private var program = 0
    private var imageTex = 0
    private var depthTex = 0
    private var imageW = 1
    private var imageH = 1
    private val quad: FloatBuffer = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); position(0)
    }

    val hasImages: Boolean get() = imageTex != 0 && depthTex != 0

    fun init() {
        program = GlUtil.createProgram(VERTEX, FRAGMENT)
    }

    fun setImages(image: Bitmap, depth: Bitmap) {
        deleteTextures()
        imageTex = upload(image)
        depthTex = upload(depth)
        imageW = image.width
        imageH = image.height
    }

    private fun upload(bmp: Bitmap): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
        return ids[0]
    }

    /** Draws into the current framebuffer of size [viewW] x [viewH]. */
    fun draw(viewW: Int, viewH: Int, p: FrameParams) {
        GLES20.glViewport(0, 0, viewW, viewH)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        if (!hasImages) return

        // "Cover" fit: the part of the image (in image uv) one output uv unit spans.
        val outAspect = viewW.toFloat() / viewH
        val imgAspect = imageW.toFloat() / imageH
        val sx: Float
        val sy: Float
        if (imgAspect > outAspect) { sx = outAspect / imgAspect; sy = 1f } else { sx = 1f; sy = imgAspect / outAspect }

        // Keep pan centre inside the image so the border never shows.
        val ex = 0.5f * sx / p.zoom
        val ey = 0.5f * sy / p.zoom
        val cx = p.centerX.coerceIn(ex, 1f - ex)
        val cy = p.centerY.coerceIn(ey, 1f - ey)

        GLES20.glUseProgram(program)
        val aPos = GLES20.glGetAttribLocation(program, "aPos")
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, quad)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, imageTex)
        GLES20.glUniform1i(loc("uImage"), 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, depthTex)
        GLES20.glUniform1i(loc("uDepth"), 1)

        GLES20.glUniform2f(loc("uCoverScale"), sx, sy)
        GLES20.glUniform2f(loc("uOffset"), p.offsetX, p.offsetY)
        GLES20.glUniform1f(loc("uZoom"), p.zoom)
        GLES20.glUniform1f(loc("uDolly"), p.dolly)
        GLES20.glUniform1f(loc("uFocus"), p.focus)
        GLES20.glUniform2f(loc("uCenter"), cx, cy)
        GLES20.glUniform1f(loc("uVignette"), p.vignette)
        GLES20.glUniform1f(loc("uShowDepth"), if (p.showDepth) 1f else 0f)
        GLES20.glUniform1f(loc("uAspect"), outAspect)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(aPos)
    }

    private fun loc(name: String) = GLES20.glGetUniformLocation(program, name)

    private fun deleteTextures() {
        if (imageTex != 0 || depthTex != 0) {
            GLES20.glDeleteTextures(2, intArrayOf(imageTex, depthTex), 0)
        }
        imageTex = 0
        depthTex = 0
    }

    fun release() {
        deleteTextures()
        if (program != 0) GLES20.glDeleteProgram(program)
        program = 0
    }

    companion object {
        private const val VERTEX = """
            attribute vec2 aPos;
            varying vec2 vUv;
            void main() {
                vUv = aPos * 0.5 + 0.5;
                gl_Position = vec4(aPos, 0.0, 1.0);
            }
        """

        private const val FRAGMENT = """
            precision highp float;
            varying vec2 vUv;
            uniform sampler2D uImage;
            uniform sampler2D uDepth;
            uniform vec2 uCoverScale;
            uniform vec2 uOffset;
            uniform float uZoom;
            uniform float uDolly;
            uniform float uFocus;
            uniform vec2 uCenter;
            uniform float uVignette;
            uniform float uShowDepth;
            uniform float uAspect;

            const int STEPS = 48;

            // Image position seen by output point q when the surface is at depth layer L.
            vec2 mapAt(vec2 q, float L) {
                float k = L - uFocus;
                float s = uZoom * (1.0 + uDolly * k);
                return uCenter + (q - 0.5) * uCoverScale / s - uOffset * k;
            }

            float depthAt(vec2 p) {
                return texture2D(uDepth, clamp(p, 0.0, 1.0)).r;
            }

            void main() {
                vec2 q = vec2(vUv.x, 1.0 - vUv.y);
                float stepSize = 1.0 / float(STEPS);
                float L = 1.0;
                float prevL = 1.0;
                for (int i = 0; i <= STEPS; i++) {
                    L = 1.0 - float(i) * stepSize;
                    if (depthAt(mapAt(q, L)) >= L) break;
                    prevL = L;
                }
                float lo = L;
                float hi = prevL;
                for (int j = 0; j < 6; j++) {
                    float mid = 0.5 * (lo + hi);
                    if (depthAt(mapAt(q, mid)) >= mid) lo = mid; else hi = mid;
                }
                vec2 p = clamp(mapAt(q, lo), 0.0, 1.0);

                vec3 col = texture2D(uImage, p).rgb;
                if (uShowDepth > 0.5) col = vec3(texture2D(uDepth, p).r);

                vec2 d = (vUv - 0.5) * vec2(uAspect, 1.0) / max(uAspect, 1.0);
                float v = smoothstep(0.25, 0.8, length(d) * 1.2);
                col *= 1.0 - uVignette * v;
                gl_FragColor = vec4(col, 1.0);
            }
        """
    }
}

object GlUtil {
    fun createProgram(vs: String, fs: String): Int {
        val v = compile(GLES20.GL_VERTEX_SHADER, vs)
        val f = compile(GLES20.GL_FRAGMENT_SHADER, fs)
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, v)
        GLES20.glAttachShader(prog, f)
        GLES20.glLinkProgram(prog)
        val status = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(prog)
            GLES20.glDeleteProgram(prog)
            throw RuntimeException("GL link failed: $log")
        }
        GLES20.glDeleteShader(v)
        GLES20.glDeleteShader(f)
        return prog
    }

    private fun compile(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, src)
        GLES20.glCompileShader(s)
        val status = IntArray(1)
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(s)
            GLES20.glDeleteShader(s)
            throw RuntimeException("GL shader compile failed: $log")
        }
        return s
    }
}
