package com.bh.whatsapparchive

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipInputStream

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
            textSize = 25f
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 8)
        })
        page.addView(TextView(this).apply {
            text = "آرشیو خصوصی گفتگوها و رسانه‌های WhatsApp"
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 12)
        })
        status = TextView(this).apply {
            text = "در WhatsApp گزینه Export Chat را انتخاب کن و خروجی را با این برنامه به اشتراک بگذار."
            textSize = 16f
            setPadding(0, 18, 0, 18)
        }
        page.addView(status)
        page.addView(Button(this).apply {
            text = "وارد کردن فایل یا رسانه از گوشی"
            setOnClickListener {
                val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }
                startActivityForResult(picker, REQUEST_IMPORT)
            }
        })
        page.addView(Button(this).apply {
            text = "تازه‌سازی آرشیو"
            setOnClickListener { refreshArchive() }
        })
        page.addView(TextView(this).apply {
            text = "برای بازکردن فایل روی آن بزن؛ برای حذف، آن را نگه‌دار."
            textSize = 13f
            setPadding(0, 18, 0, 8)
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
        importUris(incoming)
    }

    private fun importUris(uris: List<Uri>) {
        var saved = 0
        uris.distinct().forEach { uri -> if (copyIntoArchive(uri)) saved++ }
        status.text = "$saved فایل به آرشیو داخلی برنامه افزوده شد."
        refreshArchive()
    }

    private fun copyIntoArchive(uri: Uri): Boolean {
        return try {
            val original = displayName(uri) ?: "WhatsApp_export_${timestamp()}"
            val destination = uniqueFile(archiveDir, sanitize(original))
            val input = contentResolver.openInputStream(uri) ?: return false
            input.use { source ->
                FileOutputStream(destination).use { output -> source.copyTo(output) }
            }
            if (destination.extension.equals("zip", true)) {
                val unpackDir = File(archiveDir, destination.nameWithoutExtension + "_files").apply { mkdirs() }
                extractZipSafely(destination, unpackDir)
            }
            true
        } catch (e: Exception) {
            status.text = "خطا در ذخیره فایل: ${e.localizedMessage ?: "نامشخص"}"
            false
        }
    }

    private fun extractZipSafely(zipFile: File, targetDir: File) {
        ZipInputStream(zipFile.inputStream().buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val output = File(targetDir, entry.name).canonicalFile
                val root = targetDir.canonicalFile
                if (output.path == root.path || output.path.startsWith(root.path + File.separator)) {
                    if (entry.isDirectory) output.mkdirs()
                    else {
                        output.parentFile?.mkdirs()
                        FileOutputStream(output).use { out -> zip.copyTo(out) }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
    }

    private fun uniqueFile(parent: File, name: String): File {
        var candidate = File(parent, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var index = 2
        while (candidate.exists()) {
            candidate = File(parent, "${base}_$index$ext")
            index++
        }
        return candidate
    }

    private fun sanitize(name: String): String =
        name.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(160).ifBlank { "WhatsApp_export_${timestamp()}" }

    private fun displayName(uri: Uri): String? = try {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    } catch (_: Exception) { null }

    @Deprecated("Kept for compatibility with the document picker result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_IMPORT || resultCode != RESULT_OK || data == null) return
        val uris = mutableListOf<Uri>()
        data.data?.let(uris::add)
        data.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) uris.add(clip.getItemAt(i).uri)
        }
        importUris(uris)
    }

    private fun refreshArchive() {
        if (!::archiveList.isInitialized) return
        archiveList.removeAllViews()
        val files = archiveDir.walkTopDown().filter { it.isFile && !it.name.startsWith(".") }
            .toList().sortedByDescending { it.lastModified() }
        archiveList.addView(TextView(this).apply {
            text = "مجموع فایل‌ها: ${files.size}"
            textSize = 18f
            setPadding(0, 20, 0, 12)
        })
        if (files.isEmpty()) {
            archiveList.addView(TextView(this).apply { text = "هنوز فایلی ذخیره نشده است." })
        } else files.forEach { file ->
            val item = TextView(this).apply {
                text = "${fileIcon(file)}  ${file.name}\n   ${formatSize(file.length())}"
                textSize = 15f
                setPadding(8, 14, 8, 14)
                setOnClickListener { openArchiveItem(file) }
                setOnLongClickListener {
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("حذف از آرشیو")
                        .setMessage("آیا این فایل از آرشیو برنامه حذف شود؟")
                        .setNegativeButton("لغو", null)
                        .setPositiveButton("حذف") { _, _ ->
                            if (file.delete()) {
                                Toast.makeText(this@MainActivity, "فایل حذف شد.", Toast.LENGTH_SHORT).show()
                                refreshArchive()
                            } else Toast.makeText(this@MainActivity, "حذف فایل ممکن نشد.", Toast.LENGTH_SHORT).show()
                        }.show()
                    true
                }
            }
            archiveList.addView(item, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
        }
    }

    private fun fileIcon(file: File): String = when (file.extension.lowercase(Locale.ROOT)) {
        "jpg", "jpeg", "png", "webp", "gif" -> "🖼"
        "mp4", "3gp", "mkv", "mov" -> "🎬"
        "mp3", "m4a", "ogg", "opus", "wav", "aac" -> "🎵"
        "txt", "text", "log" -> "💬"
        "pdf" -> "📄"
        "zip" -> "🗜"
        else -> "📁"
    }

    private fun openArchiveItem(file: File) {
        when (file.extension.lowercase(Locale.ROOT)) {
            "txt", "text", "log" -> showTextFile(file)
            "jpg", "jpeg", "png", "webp", "gif" -> showImageFile(file)
            "mp4", "3gp", "mkv", "mov", "mp3", "m4a", "ogg", "opus", "wav", "aac" -> openWithOtherApp(file)
            else -> showFileInfo(file)
        }
    }

    private fun showTextFile(file: File) {
        try {
            val body = TextView(this).apply {
                text = file.readText(Charsets.UTF_8)
                textSize = 14f
                setTextIsSelectable(true)
                setPadding(24, 18, 24, 18)
            }
            AlertDialog.Builder(this).setTitle(file.name)
                .setView(ScrollView(this).apply { addView(body) })
                .setPositiveButton("بستن", null).show()
        } catch (_: Exception) {
            Toast.makeText(this, "خواندن فایل ممکن نشد.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showImageFile(file: File) {
        try {
            val image = ImageView(this).apply {
                setImageBitmap(BitmapFactory.decodeFile(file.absolutePath))
                adjustViewBounds = true
                setPadding(8, 8, 8, 8)
            }
            AlertDialog.Builder(this).setTitle(file.name)
                .setView(ScrollView(this).apply { addView(image) })
                .setPositiveButton("بستن", null).show()
        } catch (_: Exception) {
            openWithOtherApp(file)
        }
    }

    private fun openWithOtherApp(file: File) {
        try {
            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
            val mime = when (file.extension.lowercase(Locale.ROOT)) {
                "mp4", "3gp", "mkv", "mov" -> "video/*"
                "mp3", "m4a", "ogg", "opus", "wav", "aac" -> "audio/*"
                "pdf" -> "application/pdf"
                else -> "*/*"
            }
            val view = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(view, "بازکردن فایل با"))
        } catch (_: Exception) {
            showFileInfo(file)
        }
    }

    private fun showFileInfo(file: File) {
        AlertDialog.Builder(this).setTitle(file.name)
            .setMessage("نوع: ${file.extension.ifBlank { "نامشخص" }}\nحجم: ${formatSize(file.length())}\n\nاین فایل در فضای خصوصی برنامه نگهداری می‌شود.")
            .setPositiveButton("باشه", null).show()
    }

    private fun timestamp() = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    private fun formatSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }

    companion object { private const val REQUEST_IMPORT = 41 }
}
