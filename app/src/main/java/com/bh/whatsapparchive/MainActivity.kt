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
import android.webkit.MimeTypeMap
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var archiveList: LinearLayout
    private val prefs by lazy { getSharedPreferences("archive_settings", MODE_PRIVATE) }
    private val selectedTreeUri: Uri?
        get() = prefs.getString(KEY_TREE_URI, null)?.let(Uri::parse)
    private val archiveDir: File
        get() = File(getExternalFilesDir(null), "WhatsAppArchiveBH/Chats").apply { mkdirs() }

    private data class ArchiveEntry(
        val name: String,
        val size: Long,
        val file: File? = null,
        val document: DocumentFile? = null
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        updateDestinationLabel()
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
            text = "انتخاب محل ذخیره گفتگوها"
            setOnClickListener {
                val picker = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                startActivityForResult(picker, REQUEST_FOLDER)
            }
        })
        page.addView(Button(this).apply {
            text = "استفاده از محل پیش‌فرض برنامه"
            setOnClickListener {
                prefs.edit().remove(KEY_TREE_URI).apply()
                updateDestinationLabel()
                refreshArchive()
            }
        })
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
            text = "برای بازکردن فایل روی آن بزن؛ برای حذف، آن را نگه‌دار. فایل ZIP بدون استخراج ذخیره می‌شود."
            textSize = 13f
            setPadding(0, 18, 0, 8)
        })
        archiveList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(archiveList)
        setContentView(ScrollView(this).apply { addView(page) })
    }

    private fun updateDestinationLabel() {
        val tree = selectedTreeUri?.let { DocumentFile.fromTreeUri(this, it) }
        status.text = if (tree?.canWrite() == true) {
            "محل ذخیره انتخاب‌شده: ${tree.name ?: "پوشه انتخاب‌شده"}\nفایل‌های جدید در همین پوشه ذخیره می‌شوند."
        } else {
            "محل ذخیره: پوشه پیش‌فرض خصوصی برنامه. برای انتخاب پوشه دلخواه، دکمه انتخاب محل ذخیره را بزن."
        }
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
        if (incoming.isNotEmpty()) importUris(incoming)
    }

    private fun importUris(uris: List<Uri>) {
        var saved = 0
        uris.distinct().forEach { uri -> if (copyIntoArchive(uri)) saved++ }
        status.text = "$saved فایل ذخیره شد.\n" + destinationDescription()
        refreshArchive()
    }

    private fun destinationDescription(): String {
        val tree = selectedTreeUri?.let { DocumentFile.fromTreeUri(this, it) }
        return if (tree?.canWrite() == true) "محل ذخیره: ${tree.name}" else "محل ذخیره: پوشه خصوصی برنامه"
    }

    private fun copyIntoArchive(uri: Uri): Boolean {
        return try {
            val original = sanitize(displayName(uri) ?: "WhatsApp_export_${timestamp()}")
            val treeUri = selectedTreeUri
            val tree = treeUri?.let { DocumentFile.fromTreeUri(this, it) }
            if (tree != null && tree.canWrite()) {
                val name = uniqueDocumentName(tree, original)
                val mime = contentResolver.getType(uri) ?: mimeForName(name)
                val destination = tree.createFile(mime, name) ?: return false
                val input = contentResolver.openInputStream(uri) ?: return false
                input.use { source ->
                    val output = contentResolver.openOutputStream(destination.uri) ?: return false
                    output.use { sink -> source.copyTo(sink) }
                }
            } else {
                val destination = uniqueFile(archiveDir, original)
                val input = contentResolver.openInputStream(uri) ?: return false
                input.use { source ->
                    FileOutputStream(destination).use { output -> source.copyTo(output) }
                }
            }
            // ZIP files are deliberately kept intact. No automatic extraction.
            true
        } catch (e: Exception) {
            status.text = "خطا در ذخیره فایل: ${e.localizedMessage ?: "نامشخص"}"
            false
        }
    }

    private fun uniqueDocumentName(parent: DocumentFile, name: String): String {
        val existing = parent.listFiles().mapNotNull { it.name }.toSet()
        if (name !in existing) return name
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var index = 2
        while ("${base}_$index$ext" in existing) index++
        return "${base}_$index$ext"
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

    private fun mimeForName(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    private fun displayName(uri: Uri): String? = try {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    } catch (_: Exception) { null }

    @Deprecated("Kept for compatibility with the document and folder picker results")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return

        if (requestCode == REQUEST_FOLDER) {
            val treeUri = data.data ?: return
            val flags = data.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            try {
                contentResolver.takePersistableUriPermission(treeUri, flags)
                prefs.edit().putString(KEY_TREE_URI, treeUri.toString()).apply()
                updateDestinationLabel()
                status.text = "محل ذخیره انتخاب شد.\nفایل‌های بعدی در این پوشه ذخیره می‌شوند."
                refreshArchive()
            } catch (e: Exception) {
                status.text = "دسترسی پوشه ذخیره نشد: ${e.localizedMessage}"
            }
            return
        }

        if (requestCode != REQUEST_IMPORT) return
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
        val tree = selectedTreeUri?.let { DocumentFile.fromTreeUri(this, it) }
        val entries = if (tree?.canRead() == true) {
            tree.listFiles().filter { it.isFile }.map {
                ArchiveEntry(it.name ?: "file", it.length(), document = it)
            }.sortedByDescending { it.document?.lastModified() ?: 0L }
        } else {
            archiveDir.listFiles()?.filter { it.isFile }?.map {
                ArchiveEntry(it.name, it.length(), file = it)
            }?.sortedByDescending { it.file?.lastModified() ?: 0L } ?: emptyList()
        }

        archiveList.addView(TextView(this).apply {
            text = "مجموع فایل‌ها: ${entries.size}"
            textSize = 18f
            setPadding(0, 20, 0, 12)
        })
        if (entries.isEmpty()) {
            archiveList.addView(TextView(this).apply { text = "هنوز فایلی در این محل ذخیره نشده است." })
        } else entries.forEach { entry ->
            val item = TextView(this).apply {
                text = "${fileIcon(entry.name)}  ${entry.name}\n   ${formatSize(entry.size)}"
                textSize = 15f
                setPadding(8, 14, 8, 14)
                setOnClickListener { openArchiveItem(entry) }
                setOnLongClickListener {
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("حذف از آرشیو")
                        .setMessage("آیا این فایل از محل آرشیو حذف شود؟")
                        .setNegativeButton("لغو", null)
                        .setPositiveButton("حذف") { _, _ ->
                            val deleted = entry.document?.delete() ?: entry.file?.delete() ?: false
                            if (deleted) {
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

    private fun fileIcon(name: String): String = when (name.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
        "jpg", "jpeg", "png", "webp", "gif" -> "🖼"
        "mp4", "3gp", "mkv", "mov" -> "🎬"
        "mp3", "m4a", "ogg", "opus", "wav", "aac" -> "🎵"
        "txt", "text", "log" -> "💬"
        "pdf" -> "📄"
        "zip" -> "🗜"
        else -> "📁"
    }

    private fun openArchiveItem(entry: ArchiveEntry) {
        val ext = entry.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        when (ext) {
            "txt", "text", "log" -> showTextFile(entry)
            "jpg", "jpeg", "png", "webp", "gif" -> showImageFile(entry)
            "mp4", "3gp", "mkv", "mov", "mp3", "m4a", "ogg", "opus", "wav", "aac", "pdf" -> openWithOtherApp(entry)
            else -> showFileInfo(entry)
        }
    }

    private fun openInput(entry: ArchiveEntry) =
        entry.document?.uri?.let { contentResolver.openInputStream(it) }
            ?: entry.file?.inputStream()

    private fun showTextFile(entry: ArchiveEntry) {
        try {
            val textContent = openInput(entry)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            val body = TextView(this).apply {
                text = textContent
                textSize = 14f
                setTextIsSelectable(true)
                setPadding(24, 18, 24, 18)
            }
            AlertDialog.Builder(this).setTitle(entry.name)
                .setView(ScrollView(this).apply { addView(body) })
                .setPositiveButton("بستن", null).show()
        } catch (_: Exception) {
            Toast.makeText(this, "خواندن فایل ممکن نشد.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showImageFile(entry: ArchiveEntry) {
        try {
            val bitmap = openInput(entry)?.use { BitmapFactory.decodeStream(it) }
            if (bitmap == null) {
                showFileInfo(entry)
                return
            }
            val image = ImageView(this).apply {
                setImageBitmap(bitmap)
                adjustViewBounds = true
                setPadding(8, 8, 8, 8)
            }
            AlertDialog.Builder(this).setTitle(entry.name)
                .setView(ScrollView(this).apply { addView(image) })
                .setPositiveButton("بستن", null).show()
        } catch (_: Exception) {
            showFileInfo(entry)
        }
    }

    private fun openWithOtherApp(entry: ArchiveEntry) {
        try {
            val uri = entry.document?.uri ?: entry.file?.let {
                FileProvider.getUriForFile(this, "${packageName}.fileprovider", it)
            } ?: return
            val ext = entry.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
            val mime = when (ext) {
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
            showFileInfo(entry)
        }
    }

    private fun showFileInfo(entry: ArchiveEntry) {
        AlertDialog.Builder(this).setTitle(entry.name)
            .setMessage("حجم: ${formatSize(entry.size)}\n\nفایل ZIP بدون استخراج خودکار نگهداری می‌شود.")
            .setPositiveButton("باشه", null).show()
    }

    private fun timestamp() = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    private fun formatSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }

    companion object {
        private const val REQUEST_IMPORT = 41
        private const val REQUEST_FOLDER = 42
        private const val KEY_TREE_URI = "archive_tree_uri"
    }
}
