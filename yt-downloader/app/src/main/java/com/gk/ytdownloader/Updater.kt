package com.gk.ytdownloader

import android.content.Context
import com.yausername.youtubedl_android.YoutubeDL

/** Keeps the app's yt-dlp up to date. */
object Updater {
    private const val PREFS = "updater"
    private const val KEY_LAST = "last_check"
    private const val KEY_NIGHTLY = "use_nightly"
    private const val DAY_MS = 24L * 60 * 60 * 1000

    enum class Channel { STABLE, NIGHTLY }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isDue(ctx: Context) =
        System.currentTimeMillis() - prefs(ctx).getLong(KEY_LAST, 0) > DAY_MS

    /** Once nightly was needed to fix a download, keep using it so it isn't "downgraded" to stable. */
    fun channel(ctx: Context) =
        if (prefs(ctx).getBoolean(KEY_NIGHTLY, false)) Channel.NIGHTLY else Channel.STABLE

    /** Blocking; call off the main thread. Returns true if a new version was installed. */
    fun update(ctx: Context, channel: Channel): Boolean {
        val ch = when (channel) {
            Channel.STABLE -> YoutubeDL.UpdateChannel._STABLE
            Channel.NIGHTLY -> YoutubeDL.UpdateChannel._NIGHTLY
        }
        val status = YoutubeDL.getInstance().updateYoutubeDL(ctx, ch)
        prefs(ctx).edit()
            .putLong(KEY_LAST, System.currentTimeMillis())
            .apply { if (channel == Channel.NIGHTLY) putBoolean(KEY_NIGHTLY, true) }
            .apply()
        return status == YoutubeDL.UpdateStatus.DONE
    }

    fun version(ctx: Context): String = YoutubeDL.getInstance().version(ctx) ?: "?"
}
