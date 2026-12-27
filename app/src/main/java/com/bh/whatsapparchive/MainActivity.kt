package com.bh.whatsapparchive

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun roundedBackground(
        colors: IntArray,
        radius: Int = 22,
        strokeColor: Int = Color.TRANSPARENT,
        strokeWidth: Int = 0
    ) = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM, colors
    ).apply {
        cornerRadius = dp(radius).toFloat()
        if (strokeWidth > 0) setStroke(dp(strokeWidth), strokeColor)
    }

    private fun glassCard(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(16), dp(18), dp(16))
        background = roundedBackground(
            intArrayOf(Color.argb(224, 27, 43, 51), Color.argb(210, 15, 28, 36)),
            24, Color.argb(95, 190, 226, 218), 1
        )
        elevation = dp(3).toFloat()
    }

    private fun styledButton(label: String, primary: Boolean, action: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 14f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            setTextColor(if (primary) Color.rgb(7, 35, 29) else Color.rgb(225, 239, 237))
            setPadding(dp(16), dp(15), dp(16), dp(15))
            background = if (primary) roundedBackground(
                intArrayOf(Color.rgb(126, 232, 190), Color.rgb(72, 190, 153)), 17
            ) else roundedBackground(
                intArrayOf(Color.argb(145, 61, 83, 88), Color.argb(125, 37, 57, 64)),
                17, Color.argb(90, 190, 226, 218), 1
            )
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
        }

    private fun buildUi() {
        window.statusBarColor = Color.rgb(8, 20, 27)
        window.navigationBarColor = Color.rgb(8, 20, 27)
        window.decorView.systemUiVisibility = 0

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(28))
            background = roundedBackground(
                intArrayOf(Color.rgb(8, 20, 27), Color.rgb(13, 39, 43), Color.rgb(8, 20, 27)),
                0
            )
        }

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(28), dp(18), dp(24))
            background = roundedBackground(
                intArrayOf(Color.rgb(29, 77, 69), Color.rgb(17, 47, 53)),
                28, Color.argb(110, 143, 231, 202), 1
            )
        }
        hero.addView(TextView(this).apply {
            text = "✦"
            textSize = 28f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(148, 244, 204))
        })
        hero.addView(TextView(this).apply {
            text = "WhatsApp Archive BH"
            textSize = 23f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(0, dp(5), 0, dp(7))
        })
        hero.addView(TextView(this).apply {
            text = "آرشیو امن گفتگوها و رسانه‌های شما"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(202, 225, 219))
        })
        page.addView(hero, LinearLayout.LayoutParams(-1, -2).apply {
            bottomMargin = dp(18)
        })

        val statusCard = glassCard()
        statusCard.addView(TextView(this).apply {
            text = "وضعیت آرشیو"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(147, 229, 196))
        })
        status = TextView(this).apply {
            text = "در WhatsApp گزینه Export Chat را انتخاب کن و خروجی را با این برنامه به اشتراک بگذار."
            textSize = 14f
            setTextColor(Color.rgb(232, 241, 239))
            setLineSpacing(dp(4).toFloat(), 1f)
            setPadding(0, dp(8), 0, 0)
        }
        statusCard.addView(status)
        page.addView(statusCard, LinearLayout.LayoutParams(-1, -2).apply {
            bottomMargin = dp(18)
        })

        val actions = glassCard()
        actions.addView(TextView(this).apply {
            text = "مدیریت و واردکردن فایل‌ها"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, dp(14))
        })
        actions.addView(styledButton("＋  انتخاب محل ذخیره گفتگوها", true) {
            val picker = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            startActivityForResult(picker, REQUEST_FOLDER)
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) })
        actions.addView(styledButton("⇧  وارد کردن فایل یا رسانه از گوشی", false) {
            val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
            startActivityForResult(picker, REQUEST_IMPORT)
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) })
        actions.addView(styledButton("⌂  استفاده از محل پیش‌فرض برنامه", false) {
            prefs.edit().remove(KEY_TREE_URI).apply()
            updateDestinationLabel()
            refreshArchive()
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) })
        actions.addView(styledButton("↻  تازه‌سازی آرشیو", false) {
            refreshArchive()
        })
        page.addView(actions, LinearLayout.LayoutParams(-1, -2).apply {
            bottomMargin = dp(18)
        })

        val filesCard = glassCard()
        filesCard.addView(TextView(this).apply {
            text = "گفتگوها و فایل‌های ذخیره‌شده"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, dp(5))
        })
        filesCard.addView(TextView(this).apply {
            text = "برای مشاهده روی فایل بزن؛ برای حذف، انگشتت را نگه‌دار. فایل ZIP بدون استخراج نگهداری می‌شود."
            textSize = 12f
            setTextColor(Color.rgb(171, 194, 191))
            setPadding(0, 0, 0, dp(12))
        })
        archiveList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        filesCard.addView(archiveList)
        page.addView(filesCard)

        val footer = TextView(this).apply {
            text = "WHATSAPP ARCHIVE BH  •  PRIVATE LOCAL ARCHIVE"
            textSize = 10f
            gravity = Gravity.CENTER
            letterSpacing = 0.08f
            setTextColor(Color.rgb(112, 151, 145))
            setPadding(0, dp(20), 0, dp(8))
        }
        page.addView(footer)

        setContentView(ScrollView(this).apply {
            clipToPadding = false
            setPadding(0, 0, 0, dp(10))
            addView(page)
        })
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
                textSize = 14f
                setTextColor(Color.rgb(229, 241, 237))
                setLineSpacing(dp(3).toFloat(), 1f)
                setPadding(dp(14), dp(15), dp(14), dp(15))
                background = roundedBackground(
                    intArrayOf(Color.argb(150, 47, 69, 73), Color.argb(115, 27, 47, 52)),
                    17, Color.argb(65, 174, 218, 203), 1
                )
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
