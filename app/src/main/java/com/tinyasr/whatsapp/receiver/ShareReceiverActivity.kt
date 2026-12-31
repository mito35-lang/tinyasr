package com.tinyasr.whatsapp.receiver

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.tinyasr.whatsapp.ui.MainActivity

/**
 * Receives ACTION_SEND from WhatsApp and forwards to MainActivity.
 */
class ShareReceiverActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val stream = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM) ?: intent.data
        val sendIntent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_SEND
            type = intent.type
            putExtra(Intent.EXTRA_STREAM, stream)
            stream?.let { clipData = ClipData.newRawUri(null, it) }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(sendIntent)
        finish()
    }
}
