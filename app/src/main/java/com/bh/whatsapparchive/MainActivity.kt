package com.bh.whatsapparchive

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var archiveList: LinearLayout
    private val archiveDir: File
        get() = File(getExternalFilesDir(null), "WhatsAppArchiveBH/Chats").apply { mkdirs() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        receiveSharedFiles(intent)
        refreshArchive()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receiveSharedFiles(intent)
    }

    private fun buildUi() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 36, 28, 28)
        }
        page.addView(TextView(this).apply {
            text = "WhatsApp Archive BH"
            textSize = 24f
            gravity = Gravity.CENTER
        })
        status = TextView(this).apply {
            text = "برای افزودن گفتگو، در WhatsApp گزینه Export Chat را انتخاب کن و فایل خروجی را با این برنامه به اشتراک بگذار."
            textSize = 16f
            setPadding(0, 24, 0, 20)
        }
        page.addView(status)
        page.addView(Button(this).apply {
            text = "وارد کردن فایل از گوشی"
            setOnClickListener {
                val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                startActivityForResult(picker, REQUEST_IMPORT)
            }
        })
        page.addView(Button(this).apply {
            text = "تازه‌سازی فهرست"
            setOnClickListener { refreshArchive() }
        })
        archiveList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(archiveList)
        setContentView(ScrollView(this).apply { addView(page) })
    }

    private fun receiveSharedFiles(source: Intent?) {
        if (source == null) return
        val incoming = mutableListOf<Uri>()
        when (source.action) {
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                (source.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))?.let(incoming::add)
                if (incoming.isEmpty()) source.data?.let(incoming::add)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                @Suppress("DEPRECATION")
                source.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.let(incoming::addAll)
            }
        }
        if (incoming.isEmpty()) return
        var saved = 0
        incoming.forEach { uri -> if (copyIntoArchive(uri)) saved++ }
        status.text = "$saved فایل به آرشیو داخلی برنامه افزوده شد."
        refreshArchive()
    }

    private fun copyIntoArchive(uri: Uri): Boolean = try {
        val original = displayName(uri) ?: "WhatsApp_export_${timestamp()}"
        val safeName = original.replace(Regex("[^A-Za-z0-9._-]"), "_")
        var destination = File(archiveDir, safeName)
        if (destination.exists()) {
            val dot = safeName.lastIndexOf('.')
            val renamed = if (dot > 0) safeName.substring(0, dot) + "_${timestamp()}" + safeName.substring(dot)
                          else safeName + "_${timestamp()}"
            destination = File(archiveDir, renamed)
        }
        contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destination).use { output -> input.copyTo(output) }
        } ?: return false
        true
    } catch (_: Exception) { false }

    private fun displayName(uri: Uri): String? = try {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    } catch (_: Exception) { null }

    @Deprecated("Kept for compatibility with the document picker result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_IMPORT && resultCode == RESULT_OK) {
            val uri = data?.data
            status.text = if (uri != null && copyIntoArchive(uri)) "فایل با موفقیت ذخیره شد." else "ذخیره فایل انجام نشد."
            refreshArchive()
        }
    }

    private fun refreshArchive() {
        if (!::archiveList.isInitialized) return
        archiveList.removeAllViews()
        val files = archiveDir.listFiles()?.sortedByDescending { it.lastModified() }.orEmpty()
        archiveList.addView(TextView(this).apply {
            text = "فایل‌های ذخیره‌شده: ${files.size}"
            textSize = 18f
            setPadding(0, 24, 0, 12)
        })
        if (files.isEmpty()) {
            archiveList.addView(TextView(this).apply { text = "هنوز فایلی ذخیره نشده است." })
        } else files.forEach { file ->
            archiveList.addView(TextView(this).apply {
                text = "• ${file.name}\n  ${formatSize(file.length())}"
                textSize = 15f
                setPadding(0, 10, 0, 10)
            })
        }
    }

    private fun timestamp() = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    private fun formatSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }
    companion object { private const val REQUEST_IMPORT = 41 }
}
