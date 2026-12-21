package com.gk.ytdownloader

import android.Manifest
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.gk.ytdownloader.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val vm: DownloadViewModel by viewModels()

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
        binding.cancelButton.setOnClickListener { vm.cancel() }
        binding.updateButton.setOnClickListener { vm.updateEngine() }

        vm.state.observe(this) { render(it) }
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
