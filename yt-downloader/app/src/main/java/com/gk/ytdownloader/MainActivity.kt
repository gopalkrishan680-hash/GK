package com.gk.ytdownloader

import android.Manifest
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import com.gk.ytdownloader.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val vm: DownloadViewModel by viewModels()
    private val handler = Handler(Looper.getMainLooper())
    private val lookup = Runnable {
        vm.fetchInfo(extractUrl(binding.urlInput.text?.toString().orEmpty()))
    }

    private val storagePermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startDownload()
            else Toast.makeText(this, "Storage permission ke bina save nahi ho sakta", Toast.LENGTH_LONG).show()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (savedInstanceState == null) handleShareIntent(intent)

        binding.pasteButton.setOnClickListener {
            val clip = getSystemService(ClipboardManager::class.java).primaryClip
            val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
            if (text.isNullOrBlank()) toast("Clipboard khaali hai")
            else binding.urlInput.setText(extractUrl(text) ?: text.trim())
        }

        binding.downloadButton.setOnClickListener {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED
            ) {
                storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                startDownload()
            }
        }
        // Wait until typing/pasting settles, then check the video's sizes.
        binding.urlInput.doAfterTextChanged {
            handler.removeCallbacks(lookup)
            handler.postDelayed(lookup, 700)
        }

        binding.cancelButton.setOnClickListener { vm.cancel() }
        binding.updateButton.setOnClickListener { vm.updateEngine() }

        vm.state.observe(this) { render(it) }
        vm.info.observe(this) { renderInfo(it) }
    }

    private fun renderInfo(info: InfoState) {
        val labels = mapOf(
            Quality.BEST to binding.qBest to getString(R.string.q_best),
            Quality.P720 to binding.q720 to getString(R.string.q_720),
            Quality.P480 to binding.q480 to getString(R.string.q_480),
            Quality.MP3 to binding.qMp3 to getString(R.string.q_mp3),
        )
        binding.infoProgress.visibility = if (info is InfoState.Loading) View.VISIBLE else View.GONE
        when (info) {
            InfoState.None -> {
                binding.infoText.visibility = View.GONE
                labels.forEach { (pair, base) -> pair.second.text = base }
            }
            InfoState.Loading -> {
                binding.infoText.visibility = View.VISIBLE
                binding.infoText.text = "Video ka size check ho raha hai…"
                labels.forEach { (pair, base) -> pair.second.text = base }
            }
            is InfoState.Failed -> {
                binding.infoText.visibility = View.VISIBLE
                binding.infoText.text = "Size nahi mila: ${info.message}"
                labels.forEach { (pair, base) -> pair.second.text = base }
            }
            is InfoState.Ready -> {
                binding.infoText.visibility = View.VISIBLE
                binding.infoText.text = "🎬 ${info.title}\n⏱ ${formatDuration(info.durationSec)}"
                labels.forEach { (pair, base) ->
                    val (quality, button) = pair
                    val est = info.sizes[quality]
                    val res = est?.height?.let { h -> if (quality == Quality.BEST) " · ${h}p" else "" } ?: ""
                    button.text = "$base$res — ~${SizeEstimator.formatBytes(est?.bytes)}"
                }
            }
        }
    }

    private fun formatDuration(sec: Int): String {
        if (sec <= 0) return "—"
        val h = sec / 3600; val m = (sec % 3600) / 60; val s = sec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND) {
            intent.getStringExtra(Intent.EXTRA_TEXT)?.let { shared ->
                binding.urlInput.setText(extractUrl(shared) ?: shared)
            }
        }
    }

    private fun startDownload() {
        val url = extractUrl(binding.urlInput.text?.toString().orEmpty())
        if (url == null) {
            toast("Sahi link daalein (https://…)")
            return
        }
        val quality = when (binding.qualityGroup.checkedRadioButtonId) {
            R.id.q720 -> Quality.P720
            R.id.q480 -> Quality.P480
            R.id.qMp3 -> Quality.MP3
            else -> Quality.BEST
        }
        vm.download(url, quality)
    }

    private fun render(state: UiState) {
        val busy = state is UiState.Working
        binding.downloadButton.isEnabled = !busy
        binding.updateButton.isEnabled = !busy
        binding.cancelButton.visibility = if (busy) View.VISIBLE else View.GONE
        binding.progress.visibility = if (busy) View.VISIBLE else View.GONE

        when (state) {
            UiState.Idle -> binding.statusText.text = ""
            is UiState.Working -> {
                binding.statusText.text = state.message
                if (state.percent == null) {
                    binding.progress.isIndeterminate = true
                } else {
                    binding.progress.isIndeterminate = false
                    binding.progress.setProgressCompat(state.percent, true)
                }
            }
            is UiState.Done -> binding.statusText.text = state.message
            is UiState.Error -> binding.statusText.text = state.message
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    companion object {
        private val URL_REGEX = Regex("""https?://\S+""")
        fun extractUrl(text: String): String? = URL_REGEX.find(text)?.value
    }
}
