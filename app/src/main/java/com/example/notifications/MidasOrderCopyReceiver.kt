package com.example.notifications

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast

/**
 * Copies a single Midas order field (symbol, lot count, entry price, or target price)
 * to the clipboard straight from the notification action button so the user never
 * has to leave the Midas app while placing their order.
 */
class MidasOrderCopyReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_COPY_MIDAS_FIELD) return
        val label = intent.getStringExtra(EXTRA_LABEL).orEmpty().ifBlank { "Midas Emir" }
        val value = intent.getStringExtra(EXTRA_VALUE).orEmpty()
        if (value.isBlank()) return

        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))

        Toast.makeText(
            context.applicationContext,
            "$label panoya kopyalandı: $value",
            Toast.LENGTH_SHORT
        ).show()
    }

    companion object {
        const val ACTION_COPY_MIDAS_FIELD = "com.example.notifications.ACTION_COPY_MIDAS_FIELD"
        const val EXTRA_LABEL = "extra_midas_label"
        const val EXTRA_VALUE = "extra_midas_value"
    }
}
