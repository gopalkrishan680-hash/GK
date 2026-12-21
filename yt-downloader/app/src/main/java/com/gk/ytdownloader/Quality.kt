package com.gk.ytdownloader

/** yt-dlp options for each choice in the UI. */
enum class Quality(val args: List<String>) {
    BEST(
        listOf(
            "-f", "bv*[ext=mp4]+ba[ext=m4a]/b[ext=mp4]/bv*+ba/b",
            "--merge-output-format", "mp4",
        )
    ),
    P720(
        listOf(
            "-f", "bv*[height<=720][ext=mp4]+ba[ext=m4a]/b[height<=720][ext=mp4]/bv*[height<=720]+ba/b[height<=720]",
            "--merge-output-format", "mp4",
        )
    ),
    P480(
        listOf(
            "-f", "bv*[height<=480][ext=mp4]+ba[ext=m4a]/b[height<=480][ext=mp4]/bv*[height<=480]+ba/b[height<=480]",
            "--merge-output-format", "mp4",
        )
    ),
    MP3(
        listOf(
            "-f", "ba/b",
            "-x", "--audio-format", "mp3", "--audio-quality", "0",
        )
    ),
}
