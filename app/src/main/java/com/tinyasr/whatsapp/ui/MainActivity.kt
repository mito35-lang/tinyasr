package com.tinyasr.whatsapp.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.tinyasr.whatsapp.R
import com.tinyasr.whatsapp.audio.AudioDecoder
import com.tinyasr.whatsapp.data.HistoryRepository
import com.tinyasr.whatsapp.data.ModelDownloader
import com.tinyasr.whatsapp.databinding.ActivityMainBinding
import com.tinyasr.whatsapp.engine.TinyAsrEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val engine = TinyAsrEngine()
    private lateinit var downloader: ModelDownloader
    private lateinit var history: HistoryRepository

    private var currentAudioFile: File? = null

    private val pickAudio = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri ?: return@registerForActivityResult
        lifecycleScope.launch {
            val local = copyUriToCache(uri)
            currentAudioFile = local
            binding.statusText.text = "Файл: ${local.name}"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        downloader = ModelDownloader(this)
        history = HistoryRepository(this)

        val languages = listOf(
            "Русский" to "ru",
            "English" to "en",
            "Українська" to "uk",
            getString(R.string.lang_he) to "he",
            getString(R.string.lang_auto) to "auto"
        )
        binding.languageSpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            languages.map { it.first }
        )

        binding.btnTranscribe.setOnClickListener {
            val idx = binding.languageSpinner.selectedItemPosition
            val langCode = languages[idx].second
            startTranscription(langCode)
        }

        binding.btnCopy.setOnClickListener {
            val text = binding.resultText.text?.toString().orEmpty()
            if (text.isNotBlank() && text != getString(R.string.result_hint)) {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("transcript", text))
                Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnShare.setOnClickListener {
            val text = binding.resultText.text?.toString().orEmpty()
            if (text.isNotBlank() && text != getString(R.string.result_hint)) {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                startActivity(Intent.createChooser(send, getString(R.string.share_text)))
            }
        }

        // Handle share from other apps if we were launched that way
        handleIncomingIntent(intent)

        // Long press on title opens file picker for testing
        binding.title.setOnLongClickListener {
            pickAudio.launch("audio/*")
            true
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND) {
            val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            if (uri != null) {
                lifecycleScope.launch {
                    val local = copyUriToCache(uri)
                    currentAudioFile = local
                    binding.statusText.text = "Получено из Share: ${local.name}"
                }
            }
        }
    }

    private fun startTranscription(langCode: String) {
        val audio = currentAudioFile
        if (audio == null || !audio.exists()) {
            Toast.makeText(this, R.string.error_no_audio, Toast.LENGTH_LONG).show()
            // For testing allow picking
            pickAudio.launch("audio/*")
            return
        }

        binding.progress.visibility = View.VISIBLE
        binding.btnTranscribe.isEnabled = false
        binding.statusText.text = getString(R.string.processing)

        lifecycleScope.launch {
            try {
                val pcmFile = File(cacheDir, "input.pcm")
                val decoded = withContext(Dispatchers.IO) {
                    AudioDecoder.decodeToPcm16kMono(audio.absolutePath, pcmFile)
                }
                if (!decoded) {
                    binding.statusText.text = getString(R.string.error_decode)
                    return@launch
                }

                binding.statusText.text = getString(R.string.downloading_model)
                val vad = withContext(Dispatchers.IO) { downloader.ensure(ModelDownloader.VAD) }
                val lang = if (langCode != "auto") langCode else withContext(Dispatchers.IO) {
                    engine.detectLanguage(downloader.ensure(ModelDownloader.TINYLID), vad, pcmFile)
                }
                val model = withContext(Dispatchers.IO) {
                    downloader.ensure(if (lang == "he") ModelDownloader.HE else ModelDownloader.EN_RU_UK)
                }

                binding.statusText.text = getString(R.string.processing)
                val text = withContext(Dispatchers.Default) {
                    engine.transcribe(model, vad, pcmFile, lang)
                }
                binding.resultText.text = text
                history.add(text, lang)
                binding.statusText.text = getString(R.string.model_ready)
            } catch (e: Exception) {
                binding.resultText.text = e.message
                binding.statusText.text = "Ошибка"
            } finally {
                binding.progress.visibility = View.GONE
                binding.btnTranscribe.isEnabled = true
            }
        }
    }

    private suspend fun copyUriToCache(uri: Uri): File = withContext(Dispatchers.IO) {
        val out = File(cacheDir, "shared_${System.currentTimeMillis()}.bin")
        contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(out).use { output ->
                input.copyTo(output)
            }
        }
        out
    }
}
