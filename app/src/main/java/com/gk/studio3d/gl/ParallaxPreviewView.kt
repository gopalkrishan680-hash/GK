package com.gk.studio3d.gl

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLSurfaceView
import android.os.SystemClock
import com.gk.studio3d.model.Camera
import com.gk.studio3d.model.MotionPreset
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/** Live, looping preview of one 3D photo clip. */
class ParallaxPreviewView(context: Context) : GLSurfaceView(context) {

    @Volatile var preset: MotionPreset = MotionPreset.ZOOM_IN
    @Volatile var intensity: Float = 0.5f
    @Volatile var focus: Float = 0f
    @Volatile var vignette: Float = 0f
    @Volatile var durationMs: Long = 5000
    @Volatile var showDepth: Boolean = false

    private var image: Bitmap? = null
    private var depth: Bitmap? = null
    @Volatile private var dirty = false
    private val start = SystemClock.elapsedRealtime()

    private val renderer = object : Renderer {
        private val r = ParallaxRenderer()
        private var w = 1
        private var h = 1

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            r.init()
            dirty = true // new GL context: textures must be uploaded again
        }

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
            w = width; h = height
        }

        override fun onDrawFrame(gl: GL10?) {
            if (dirty) {
                val i = image
                val d = depth
                if (i != null && d != null) r.setImages(i, d)
                dirty = false
            }
            val dur = durationMs.coerceAtLeast(500)
            val elapsed = (SystemClock.elapsedRealtime() - start) % dur
            val t = elapsed.toFloat() / dur
            val p = Camera.compute(preset, intensity, focus, vignette, t).copy(showDepth = showDepth)
            r.draw(w, h, p)
        }
    }

    init {
        setEGLContextClientVersion(2)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun setBitmaps(image: Bitmap, depth: Bitmap) {
        if (image === this.image && depth === this.depth) return
        this.image = image
        this.depth = depth
        dirty = true
    }
}
