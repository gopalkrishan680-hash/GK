package com.gk.toonstudio.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.view.Surface
import com.gk.toonstudio.audio.Pcm
import com.gk.toonstudio.render.FrameRenderer
import com.gk.toonstudio.render.RenderSettings
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

class ExportCancelled : Exception("Export cancelled")

/**
 * Frames (Canvas) + audio ko MP4 (H.264 + AAC) mein badalta hai, poori tarah phone par.
 * Ek hi thread par blocking chalata hai (EGL context thread se juda hota hai).
 */
class VideoExporter(
    private val renderer: FrameRenderer,
    private val st: RenderSettings,
    private val totalSec: Float,
    private val audio: Pcm,
    private val out: File,
) {
    @Volatile var cancelled = false

    fun run(onProgress: (Float) -> Unit) {
        val muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            // 1) audio pehle AAC mein, memory mein rakho
            val (aFormat, aSamples) = encodeAudio(audio) { onProgress(it * 0.05f) }
            // 2) video
            encodeVideo(muxer, aFormat, aSamples) { onProgress(0.05f + it * 0.95f) }
        } finally {
            runCatching { muxer.release() }
        }
        if (cancelled) { out.delete(); throw ExportCancelled() }
    }

    private class Sample(val data: ByteArray, val pts: Long, val flags: Int)

    private fun encodeAudio(pcm: Pcm, progress: (Float) -> Unit): Pair<MediaFormat, List<Sample>> {
        val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, pcm.rate, 1)
        fmt.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        fmt.setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
        fmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        enc.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); enc.start()
        val info = MediaCodec.BufferInfo()
        val samples = ArrayList<Sample>()
        var outFmt: MediaFormat? = null
        var pos = 0
        var inDone = false; var outDone = false
        while (!outDone) {
            if (cancelled) throw ExportCancelled()
            if (!inDone) {
                val i = enc.dequeueInputBuffer(10000)
                if (i >= 0) {
                    val buf = enc.getInputBuffer(i)!!; buf.clear()
                    val n = minOf(buf.remaining() / 2, pcm.data.size - pos, 4096)
                    val pts = pos * 1_000_000L / pcm.rate
                    if (n <= 0) { enc.queueInputBuffer(i, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                    else {
                        buf.order(ByteOrder.LITTLE_ENDIAN)
                        for (k in 0 until n) buf.putShort(pcm.data[pos + k])
                        enc.queueInputBuffer(i, 0, n * 2, pts, 0); pos += n
                        progress(pos.toFloat() / pcm.data.size)
                    }
                }
            }
            val o = enc.dequeueOutputBuffer(info, 10000)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) outFmt = enc.outputFormat
            else if (o >= 0) {
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0) {
                    val b = enc.getOutputBuffer(o)!!; b.position(info.offset); b.limit(info.offset + info.size)
                    val arr = ByteArray(info.size); b.get(arr)
                    samples.add(Sample(arr, info.presentationTimeUs, info.flags))
                }
                enc.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
            }
        }
        enc.stop(); enc.release()
        return Pair(outFmt ?: throw IllegalStateException("AAC format not found"), samples)
    }

    private fun encodeVideo(muxer: MediaMuxer, aFormat: MediaFormat, aSamples: List<Sample>, progress: (Float) -> Unit) {
        val w = st.width; val h = st.height; val fps = st.fps
        val fmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h)
        fmt.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
        fmt.setInteger(MediaFormat.KEY_BIT_RATE, (w.toLong() * h * fps / 7).toInt().coerceIn(2_000_000, 16_000_000))
        fmt.setInteger(MediaFormat.KEY_FRAME_RATE, fps)
        fmt.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
        val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        enc.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val surface = enc.createInputSurface()
        enc.start()
        val egl = EglHelper(surface)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val gl = QuadDrawer()
        val info = MediaCodec.BufferInfo()
        var vTrack = -1; var started = false
        val frames = (totalSec * fps).toInt().coerceAtLeast(1)

        fun drain(end: Boolean) {
            while (true) {
                val o = enc.dequeueOutputBuffer(info, if (end) 10000 else 0)
                if (o == MediaCodec.INFO_TRY_AGAIN_LATER) { if (!end) return else continue }
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    vTrack = muxer.addTrack(enc.outputFormat)
                    val aTrack = muxer.addTrack(aFormat)
                    muxer.start(); started = true
                    val ab = MediaCodec.BufferInfo()
                    for (s in aSamples) {
                        ab.set(0, s.data.size, s.pts, s.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM.inv())
                        muxer.writeSampleData(aTrack, ByteBuffer.wrap(s.data), ab)
                    }
                    continue
                }
                if (o < 0) continue
                val b = enc.getOutputBuffer(o)!!
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                if (info.size > 0 && started) {
                    b.position(info.offset); b.limit(info.offset + info.size)
                    muxer.writeSampleData(vTrack, b, info)
                }
                enc.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
            }
        }

        try {
            for (i in 0 until frames) {
                if (cancelled) break
                val t = i.toFloat() / fps
                renderer.draw(canvas, t)
                gl.draw(bmp)
                egl.present(i * 1_000_000_000L / fps)
                drain(false)
                if (i % 10 == 0) progress(i.toFloat() / frames)
            }
            enc.signalEndOfInputStream()
            drain(true)
        } finally {
            runCatching { enc.stop() }; enc.release()
            gl.release(); egl.release(); surface.release(); bmp.recycle()
            if (started) runCatching { muxer.stop() }
        }
        progress(1f)
    }
}

/** Encoder ki Surface ke liye EGL setup. */
private class EglHelper(surface: Surface) {
    private val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    private val context: EGLContext
    private val eglSurface: EGLSurface

    init {
        val v = IntArray(2); EGL14.eglInitialize(display, v, 0, v, 1)
        val attribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, 0x3142 /* EGL_RECORDABLE_ANDROID */, 1, EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1); val num = IntArray(1)
        EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, num, 0)
        context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        eglSurface = EGL14.eglCreateWindowSurface(display, configs[0], surface, intArrayOf(EGL14.EGL_NONE), 0)
        EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)
    }

    fun present(ptsNs: Long) {
        EGLExt.eglPresentationTimeANDROID(display, eglSurface, ptsNs)
        EGL14.eglSwapBuffers(display, eglSurface)
    }

    fun release() {
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(display, eglSurface)
        EGL14.eglDestroyContext(display, context)
        EGL14.eglTerminate(display)
    }
}

/** Bitmap ko poori screen par texture ki tarah draw karta hai. */
private class QuadDrawer {
    private val program: Int
    private val tex: Int
    private var uploaded = false
    private val verts: FloatBuffer = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        // x, y, u, v  (bitmap ki pehli row = screen ka upar)
        put(floatArrayOf(-1f, -1f, 0f, 1f, 1f, -1f, 1f, 1f, -1f, 1f, 0f, 0f, 1f, 1f, 1f, 0f)); position(0)
    }

    init {
        val vs = "attribute vec2 p; attribute vec2 uv; varying vec2 v; void main(){ v=uv; gl_Position=vec4(p,0.0,1.0); }"
        val fs = "precision mediump float; varying vec2 v; uniform sampler2D t; void main(){ gl_FragColor=texture2D(t,v); }"
        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, shader(GLES20.GL_VERTEX_SHADER, vs))
        GLES20.glAttachShader(program, shader(GLES20.GL_FRAGMENT_SHADER, fs))
        GLES20.glLinkProgram(program)
        val t = IntArray(1); GLES20.glGenTextures(1, t, 0); tex = t[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    }

    private fun shader(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type); GLES20.glShaderSource(s, src); GLES20.glCompileShader(s); return s
    }

    fun draw(bmp: Bitmap) {
        GLES20.glViewport(0, 0, bmp.width, bmp.height)
        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        if (!uploaded) { GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0); uploaded = true }
        else GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, bmp)
        val p = GLES20.glGetAttribLocation(program, "p"); val uv = GLES20.glGetAttribLocation(program, "uv")
        verts.position(0); GLES20.glVertexAttribPointer(p, 2, GLES20.GL_FLOAT, false, 16, verts); GLES20.glEnableVertexAttribArray(p)
        verts.position(2); GLES20.glVertexAttribPointer(uv, 2, GLES20.GL_FLOAT, false, 16, verts); GLES20.glEnableVertexAttribArray(uv)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "t"), 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    fun release() {
        GLES20.glDeleteTextures(1, intArrayOf(tex), 0); GLES20.glDeleteProgram(program)
    }
}
