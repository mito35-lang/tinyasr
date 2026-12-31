package com.tinyasr.whatsapp.data

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

/** Downloads model files on first use. Pinned to the same commit as the engine. */
class ModelDownloader(private val context: Context) {

    companion object {
        private const val BASE = "https://raw.githubusercontent.com/dkaraush/tinyasr/" +
            "c2e03f26442ab2e4b9e14c3919a85eede2f86d84/models/"
        const val EN_RU_UK = "en-ru-uk.tzf"
        const val HE = "he.tzf"
        const val VAD = "silero_vad.onnx"
        const val TINYLID = "tinylid.bin"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    /** Returns the unpacked file, downloading it if needed. Blocking. */
    fun ensure(name: String): File {
        val dir = File(context.filesDir, "tinyasr_models").also { it.mkdirs() }
        val target = File(dir, name)
        if (target.exists()) return target

        // Write to a temporary file so an interrupted download is never used as a model.
        val part = File(dir, "$name.part")
        val request = Request.Builder().url("$BASE$name.gz").build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}: $name" }
            val body = checkNotNull(response.body) { "Empty response: $name" }
            GZIPInputStream(body.byteStream()).use { input ->
                part.outputStream().use { input.copyTo(it) }
            }
        }
        check(part.renameTo(target)) { "Cannot save $name" }
        return target
    }
}
