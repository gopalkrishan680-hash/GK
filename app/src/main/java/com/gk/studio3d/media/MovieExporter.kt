package com.gk.studio3d.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.RgbMatrix
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.gk.studio3d.model.ClipType
import com.gk.studio3d.model.Project
import com.gk.studio3d.model.TextItem
import com.gk.studio3d.model.TextPos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

/**
 * Joins all clips into one MP4 with Media3 Transformer:
 * photo clips (already rendered to MP4) + trimmed videos, background music, text/captions,
 * colour filters and fade transitions.
 */
@UnstableApi
object MovieExporter {

    /** @param photoVideos clip id -> rendered MP4 of that 3D photo. */
    suspend fun export(
        context: Context,
        project: Project,
        photoVideos: Map<String, File>,
        out: File,
        onProgress: (Float) -> Unit,
    ) = withContext(Dispatchers.Main) {
        val w = project.outWidth
        val h = project.outHeight
        val hasMusic = project.musicUri != null
        val hasVideoAudio = project.clips.any { it.type == ClipType.VIDEO && !it.muteOriginal }

        var startUs = 0L
        val items = project.clips.map { clip ->
            val durUs = clip.playMs * 1000
            val effects = mutableListOf<Effect>()
            val audio = mutableListOf<AudioProcessor>()
            val mediaItem: MediaItem
            if (clip.type == ClipType.PHOTO) {
                mediaItem = MediaItem.fromUri(Uri.fromFile(photoVideos.getValue(clip.id)))
            } else {
                val end = if (clip.trimEndMs > 0) clip.trimEndMs else C.TIME_END_OF_SOURCE
                mediaItem = MediaItem.Builder()
                    .setUri(Uri.parse(clip.source))
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(clip.trimStartMs)
                            .setEndPositionMs(end)
                            .build(),
                    ).build()
                effects += FrameDropEffect.createDefaultFrameDropEffect(project.fps.toFloat())
                effects += Presentation.createForWidthAndHeight(w, h, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP)
                volumeProcessor(project.originalVolume)?.let { audio += it }
            }
            if (project.brightness != 0f) effects += Brightness(project.brightness.coerceIn(-1f, 1f))
            if (project.contrast != 0f) effects += Contrast(project.contrast.coerceIn(-1f, 1f))
            if (project.saturation != 0f) effects += HslAdjustment.Builder().adjustSaturation(project.saturation).build()
            if (project.grayscale) effects += RgbFilter.createGrayscaleFilter()
            val texts = project.texts.filter { it.endMs * 1000 > startUs && it.startMs * 1000 < startUs + durUs }
            if (texts.isNotEmpty()) effects += OverlayEffect(listOf(TextOverlay(texts, startUs, w, h)))
            if (project.fade && project.clips.size > 1) effects += FadeMatrix(durUs, project.fadeMs * 1000)

            startUs += durUs
            EditedMediaItem.Builder(mediaItem)
                .setRemoveAudio(clip.type == ClipType.VIDEO && clip.muteOriginal)
                .setEffects(Effects(audio, effects))
                .build()
        }

        val sequences = mutableListOf(EditedMediaItemSequence(items))
        if (hasMusic) {
            val music = EditedMediaItem.Builder(MediaItem.fromUri(Uri.parse(project.musicUri)))
                .setRemoveVideo(true)
                .setEffects(Effects(listOfNotNull(volumeProcessor(project.musicVolume)), emptyList()))
                .build()
            sequences += EditedMediaItemSequence(listOf(music), /* isLooping= */ true)
        }
        val composition = Composition.Builder(sequences)
            .experimentalSetForceAudioTrack(hasMusic || hasVideoAudio)
            .build()

        out.parentFile?.mkdirs()
        out.delete()
        val done = CompletableDeferred<Unit>()
        val transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    done.complete(Unit)
                }

                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    done.completeExceptionally(exportException)
                }
            })
            .build()
        transformer.start(composition, out.absolutePath)
        val poller = launch {
            val holder = ProgressHolder()
            while (isActive) {
                if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(holder.progress / 100f)
                delay(300)
            }
        }
        try {
            done.await()
        } catch (e: CancellationException) {
            transformer.cancel()
            throw e
        } finally {
            poller.cancel()
        }
    }

    private fun volumeProcessor(volume: Float): AudioProcessor? {
        if (volume == 1f) return null
        return ChannelMixingAudioProcessor().apply {
            putChannelMixingMatrix(ChannelMixingMatrix.create(1, 1).scaleBy(volume))
            putChannelMixingMatrix(ChannelMixingMatrix.create(2, 2).scaleBy(volume))
        }
    }

    /**
     * Fades the clip in from black and out to black. Uses the first frame it sees as the clip start,
     * so it works whatever timestamps the pipeline gives each clip.
     */
    private class FadeMatrix(private val durationUs: Long, private val fadeUs: Long) : RgbMatrix {
        private var t0 = C.TIME_UNSET
        private val m = FloatArray(16)

        override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray {
            if (t0 == C.TIME_UNSET) t0 = presentationTimeUs
            val t = presentationTimeUs - t0
            val fin = (t.toFloat() / fadeUs).coerceIn(0f, 1f)
            val fout = ((durationUs - t).toFloat() / fadeUs).coerceIn(0f, 1f)
            val a = minOf(fin, fout)
            m.fill(0f)
            m[0] = a; m[5] = a; m[10] = a; m[15] = 1f
            return m
        }
    }

    /** Draws the captions active at each moment into a full-frame transparent bitmap. */
    private class TextOverlay(
        private val texts: List<TextItem>,
        private val clipStartUs: Long,
        private val w: Int,
        private val h: Int,
    ) : BitmapOverlay() {
        private var t0 = C.TIME_UNSET
        private var lastKey: String? = null
        private var current: Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)

        override fun getBitmap(presentationTimeUs: Long): Bitmap {
            if (t0 == C.TIME_UNSET) t0 = presentationTimeUs
            val globalMs = (clipStartUs + (presentationTimeUs - t0)) / 1000
            val active = texts.filter { globalMs >= it.startMs && globalMs < it.endMs }
            val key = active.joinToString("|") { it.id }
            if (key != lastKey) {
                lastKey = key
                // A new Bitmap object makes BitmapOverlay upload it again.
                current = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { drawTexts(Canvas(it), active, w, h) }
            }
            return current
        }
    }

    fun drawTexts(canvas: Canvas, texts: List<TextItem>, w: Int, h: Int) {
        for (t in texts) {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = t.color
                textSize = t.size * h
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                if (!t.background) setShadowLayer(textSize * 0.12f, 0f, textSize * 0.05f, Color.BLACK)
            }
            val maxW = (w * 0.86f).toInt()
            val layout = StaticLayout.Builder.obtain(t.text, 0, t.text.length, paint, maxW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(0f, 1.05f)
                .build()
            val blockH = layout.height
            val top = when (t.position) {
                TextPos.TOP -> h * 0.10f
                TextPos.CENTER -> (h - blockH) / 2f
                TextPos.BOTTOM -> h * 0.84f - blockH
            }
            val left = (w - maxW) / 2f
            if (t.background) {
                var lineMax = 0f
                for (i in 0 until layout.lineCount) lineMax = maxOf(lineMax, layout.getLineWidth(i))
                val pad = paint.textSize * 0.35f
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(150, 0, 0, 0) }
                canvas.drawRoundRect(
                    RectF(w / 2f - lineMax / 2 - pad, top - pad * 0.6f, w / 2f + lineMax / 2 + pad, top + blockH + pad * 0.6f),
                    pad, pad, bg,
                )
            }
            canvas.save()
            canvas.translate(left, top)
            layout.draw(canvas)
            canvas.restore()
        }
    }
}
