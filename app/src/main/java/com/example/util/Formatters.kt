package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    fun bytes(size: Long): String = when {
        size <= 0L -> "0 B"
        size < 1024L -> "$size B"
        size < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", size / 1024.0)
        size < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f MB", size / (1024.0 * 1024.0))
        else -> String.format(Locale.US, "%.2f GB", size / (1024.0 * 1024.0 * 1024.0))
    }

    fun dateTime(epochMs: Long): String {
        if (epochMs <= 0L) return "Never"
        return SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(epochMs))
    }

    fun shortDate(epochMs: Long): String {
        if (epochMs <= 0L) return "—"
        return SimpleDateFormat("dd MMM • HH:mm", Locale.getDefault()).format(Date(epochMs))
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun shareFile(context: Context, file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun shareText(context: Context, text: String, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
