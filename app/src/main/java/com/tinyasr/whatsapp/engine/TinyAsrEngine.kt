package com.tinyasr.whatsapp.engine

import org.json.JSONArray
import java.io.File

/** Wrapper around the TinyASR C API. Call from a background thread. */
class TinyAsrEngine {

    private external fun nativeDetectLanguage(
        lid: String, vad: String, pcm: String, candidates: String
    ): ByteArray

    private external fun nativeTranscribe(
        asr: String, vad: String, pcm: String, language: String, threads: Int
    ): ByteArray

    fun detectLanguage(lid: File, vad: File, pcm: File): String {
        load
        return String(
            nativeDetectLanguage(lid.absolutePath, vad.absolutePath, pcm.absolutePath, "ru,en,uk,he"),
            Charsets.UTF_8
        )
    }

    fun transcribe(asr: File, vad: File, pcm: File, language: String, threads: Int = 2): String {
        load
        val bytes = nativeTranscribe(
            asr.absolutePath, vad.absolutePath, pcm.absolutePath, language, threads
        )
        val batches = JSONArray(String(bytes, Charsets.UTF_8))
        val text = StringBuilder()
        for (i in 0 until batches.length()) {
            val pieces = batches.getJSONArray(i)
            for (j in 0 until pieces.length()) {
                val piece = pieces.getJSONObject(j).getString("text")
                if (text.isNotEmpty() && !text.endsWith("\n") && !piece.startsWith("\n")) text.append(' ')
                text.append(piece)
            }
        }
        return text.toString().trim()
    }

    private companion object {
        val load: Unit by lazy { System.loadLibrary("tinyasr_jni") }
    }
}
