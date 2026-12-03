package com.gk.studio3d.media

import android.graphics.Bitmap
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
import com.gk.studio3d.gl.ParallaxRenderer
import com.gk.studio3d.model.Camera
import com.gk.studio3d.model.Clip
import java.io.File
import java.util.concurrent.CancellationException

/**
 * Renders one 3D photo clip into a silent H.264 MP4, frame by frame, on the GPU.
 * Blocking: call it from a background thread. The whole call runs on that one thread (EGL is thread-bound).
 */
object ParallaxVideoEncoder {
    private const val EGL_RECORDABLE_ANDROID = 0x3142

    fun encode(
        image: Bitmap,
        depth: Bitmap,
        clip: Clip,
        width: Int,
        height: Int,
        fps: Int,
        out: File,
        onProgress: (Float) -> Unit,
        isCancelled: () -> Boolean,
    ) {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, (width.toLong() * height * fps / 6).coerceIn(2_000_000, 20_000_000).toInt())
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = encoder.createInputSurface()
        encoder.start()

        out.parentFile?.mkdirs()
        out.delete()
        val muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var track = -1
        var muxerStarted = false
        val info = MediaCodec.BufferInfo()

        fun drain(endOfStream: Boolean) {
            while (true) {
                val idx = encoder.dequeueOutputBuffer(info, 10_000)
                when {
                    idx == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) return
                    idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        track = muxer.addTrack(encoder.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                    idx >= 0 -> {
                        val buf = encoder.getOutputBuffer(idx)!!
                        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                        if (info.size > 0 && muxerStarted) {
                            buf.position(info.offset)
                            buf.limit(info.offset + info.size)
                            muxer.writeSampleData(track, buf, info)
                        }
                        encoder.releaseOutputBuffer(idx, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }
        }

        // ---- EGL setup on the encoder's input surface ----
        val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1)) { "eglInitialize failed" }
        val attribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL_RECORDABLE_ANDROID, 1,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val num = IntArray(1)
        check(EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, num, 0) && num[0] > 0) { "No EGL config" }
        val ctx: EGLContext = EGL14.eglCreateContext(
            display, configs[0], EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0,
        )
        val surface: EGLSurface = EGL14.eglCreateWindowSurface(display, configs[0], inputSurface, intArrayOf(EGL14.EGL_NONE), 0)
        check(EGL14.eglMakeCurrent(display, surface, surface, ctx)) { "eglMakeCurrent failed" }

        val renderer = ParallaxRenderer()
        try {
            renderer.init()
            renderer.setImages(image, depth)
            val total = ((clip.durationMs * fps) / 1000).toInt().coerceAtLeast(1)
            for (i in 0 until total) {
                if (isCancelled()) throw CancellationException("Cancelled")
                val t = Camera.progress(clip.preset, i, total)
                renderer.draw(width, height, Camera.compute(clip.preset, clip.intensity, clip.focus, clip.vignette, t))
                EGLExt.eglPresentationTimeANDROID(display, surface, i * 1_000_000_000L / fps)
                EGL14.eglSwapBuffers(display, surface)
                drain(false)
                onProgress((i + 1).toFloat() / total)
            }
            encoder.signalEndOfInputStream()
            drain(true)
        } finally {
            renderer.release()
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, surface)
            EGL14.eglDestroyContext(display, ctx)
            // No eglTerminate: the display is shared with the live preview in this process.
            EGL14.eglReleaseThread()
            runCatching { encoder.stop() }
            encoder.release()
            inputSurface.release()
            runCatching { if (muxerStarted) muxer.stop() }
            muxer.release()
        }
    }
}
