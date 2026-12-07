package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Base64
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object MediaAndPdfUtils {

    val ACADEMIC_FEE_MONTHS = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )

    fun todayDateString(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun currentMonthKey(): String =
        SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

    fun greetingForTimeOfDay(): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when {
            hour < 12 -> "Good Morning"
            hour < 17 -> "Good Afternoon"
            else -> "Good Evening"
        }
    }

    fun formatCurrency(amount: Long): String {
        val formatter = NumberFormat.getNumberInstance(Locale("en", "IN"))
        return "₹${formatter.format(amount)}"
    }

    /**
     * Compresses a selected Photo Picker image URI into a lightweight Base64 data URI (< 180 KB)
     * so it can be safely stored in Firestore without requiring external Storage setup.
     */
    fun encodeImageUriToDataUrl(context: Context, uri: Uri, maxDimPx: Int = 720): Result<String> {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: return Result.failure(IllegalStateException("Cannot open selected image"))
            val original = inputStream.use { BitmapFactory.decodeStream(it) }
                ?: return Result.failure(IllegalStateException("Unsupported image format"))

            val scale = minOf(
                maxDimPx.toFloat() / original.width.coerceAtLeast(1),
                maxDimPx.toFloat() / original.height.coerceAtLeast(1),
                1f
            )
            val targetW = (original.width * scale).toInt().coerceAtLeast(1)
            val targetH = (original.height * scale).toInt().coerceAtLeast(1)
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(original, targetW, targetH, true)
            } else {
                original
            }

            var quality = 78
            val baos = ByteArrayOutputStream()
            do {
                baos.reset()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                quality -= 12
            } while (baos.size() > 160_000 && quality >= 30)

            val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            Result.success("data:image/jpeg;base64,$encoded")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun decodeDataUrlToBitmap(dataUrl: String): Bitmap? {
        if (!dataUrl.startsWith("data:image")) return null
        return try {
            val base64Part = dataUrl.substringAfter("base64,", "")
            if (base64Part.isBlank()) return null
            val bytes = Base64.decode(base64Part, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    fun readFileName(context: Context, uri: Uri): String {
        var name = "attachment"
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                name = cursor.getString(idx) ?: name
            }
        }
        return name
    }

    fun encodeAttachmentUriToDataUrl(context: Context, uri: Uri): Result<Pair<String, String>> {
        val fileName = readFileName(context, uri).ifBlank { "attachment" }
        val resolvedMime = context.contentResolver.getType(uri)
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(fileName.substringAfterLast('.', "").lowercase())
            ?: "application/octet-stream"

        if (resolvedMime.startsWith("image/")) {
            return encodeImageUriToDataUrl(context, uri, 960).map { dataUrl ->
                fileName to dataUrl
            }
        }

        return try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return Result.failure(IllegalStateException("Unable to read selected file"))
            if (bytes.isEmpty()) {
                return Result.failure(IllegalStateException("Selected file is empty"))
            }
            if (bytes.size > 210_000) {
                return Result.failure(
                    IllegalArgumentException("File is too large (${bytes.size / 1024} KB). Max direct upload size is ~200 KB; use a smaller PDF/photo or paste a link.")
                )
            }
            val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
            Result.success(fileName to "data:$resolvedMime;base64,$encoded")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun openAttachmentOrUrl(
        context: Context,
        attachmentUrl: String,
        attachmentName: String = ""
    ): Result<Unit> {
        val cleanUrl = attachmentUrl.trim()
        if (cleanUrl.isBlank()) {
            return Result.failure(IllegalArgumentException("No file or link attached"))
        }
        return try {
            if (cleanUrl.startsWith("http://", ignoreCase = true) || cleanUrl.startsWith("https://", ignoreCase = true)) {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl))
                context.startActivity(intent)
                Result.success(Unit)
            } else if (cleanUrl.startsWith("data:", ignoreCase = true)) {
                val header = cleanUrl.substringBefore(";base64,", "")
                val mimeType = header.removePrefix("data:").ifBlank { "application/octet-stream" }
                val base64Part = cleanUrl.substringAfter("base64,", "")
                if (base64Part.isBlank()) {
                    return Result.failure(IllegalStateException("Invalid uploaded file data"))
                }
                val bytes = Base64.decode(base64Part, Base64.DEFAULT)
                val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)?.let { ".$it" } ?: ""
                val safeBase = attachmentName.trim()
                    .ifBlank { "attachment_${System.currentTimeMillis()}$ext" }
                    .replace(Regex("[^A-Za-z0-9._-]"), "_")
                val dir = File(context.cacheDir, "attachments")
                if (!dir.exists()) dir.mkdirs()
                val outFile = File(dir, safeBase)
                outFile.writeBytes(bytes)
                val contentUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(contentUri, mimeType)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(viewIntent, "Open ${attachmentName.ifBlank { "Resource" }}"))
                Result.success(Unit)
            } else {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl))
                context.startActivity(intent)
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun isImageAttachment(url: String, name: String = ""): Boolean {
        val cleanUrl = url.trim().lowercase()
        val cleanName = name.trim().lowercase()
        if (cleanUrl.startsWith("data:image")) return true
        val urlPath = cleanUrl.substringBefore('?')
        return listOf(".jpg", ".jpeg", ".png", ".webp", ".gif").any { ext ->
            cleanName.endsWith(ext) || urlPath.endsWith(ext)
        }
    }

    fun isPdfAttachment(url: String, name: String = ""): Boolean {
        val cleanUrl = url.trim().lowercase()
        val cleanName = name.trim().lowercase()
        if (cleanUrl.startsWith("data:application/pdf")) return true
        val urlPath = cleanUrl.substringBefore('?')
        return cleanName.endsWith(".pdf") || urlPath.endsWith(".pdf")
    }

    fun renderPdfDataUrlToBitmaps(
        context: Context,
        dataUrl: String,
        maxPages: Int = 5
    ): Result<List<Bitmap>> {
        val cleanUrl = dataUrl.trim()
        if (!cleanUrl.startsWith("data:", ignoreCase = true) || !cleanUrl.contains("base64,", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Only uploaded PDF files support inline page rendering."))
        }
        val base64Part = cleanUrl.substringAfter("base64,", "")
        if (base64Part.isBlank()) {
            return Result.failure(IllegalStateException("Uploaded PDF data is empty."))
        }
        var tempFile: File? = null
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        return try {
            val bytes = Base64.decode(base64Part, Base64.DEFAULT)
            if (bytes.isEmpty()) {
                return Result.failure(IllegalStateException("Uploaded PDF file is empty."))
            }
            val dir = File(context.cacheDir, "pdf_preview")
            if (!dir.exists()) dir.mkdirs()
            tempFile = File.createTempFile("leave_preview_", ".pdf", dir)
            tempFile.writeBytes(bytes)
            pfd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(pfd)
            val totalPages = renderer.pageCount
            if (totalPages <= 0) {
                return Result.failure(IllegalStateException("PDF has no readable pages."))
            }
            val count = minOf(totalPages, maxPages)
            val pages = mutableListOf<Bitmap>()
            for (index in 0 until count) {
                val page = renderer.openPage(index)
                try {
                    val targetWidth = 1080
                    val ratio = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                    val targetHeight = (targetWidth * ratio).toInt().coerceIn(320, 2000)
                    val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    canvas.drawColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    pages.add(bitmap)
                } finally {
                    page.close()
                }
            }
            Result.success(pages)
        } catch (t: Throwable) {
            Result.failure(
                (t as? Exception) ?: IllegalStateException(t.localizedMessage ?: "PDF preview unavailable", t)
            )
        } finally {
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
            runCatching { tempFile?.delete() }
        }
    }

    fun writeDocumentPdf(
        outputStream: OutputStream,
        title: String,
        subtitle: String,
        lines: List<Pair<String, String>>,
        footerNote: String
    ) {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        val headerPaint = Paint().apply {
            color = Color.rgb(30, 64, 175)
            style = Paint.Style.FILL
        }
        canvas.drawRect(0f, 0f, 595f, 110f, headerPaint)

        val titlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 22f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.rgb(219, 234, 254)
            textSize = 13f
            isAntiAlias = true
        }
        canvas.drawText(title, 36f, 52f, titlePaint)
        canvas.drawText(subtitle, 36f, 80f, subtitlePaint)

        val labelPaint = Paint().apply {
            color = Color.rgb(71, 85, 105)
            textSize = 12f
            isAntiAlias = true
        }
        val valuePaint = Paint().apply {
            color = Color.rgb(15, 23, 42)
            textSize = 13f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.rgb(226, 232, 240)
            strokeWidth = 1f
        }

        var y = 155f
        lines.forEach { (label, value) ->
            if (y < 760f) {
                canvas.drawText(label, 36f, y, labelPaint)
                canvas.drawText(value, 240f, y, valuePaint)
                y += 14f
                canvas.drawLine(36f, y, 559f, y, linePaint)
                y += 24f
            }
        }

        val footerPaint = Paint().apply {
            color = Color.rgb(100, 116, 139)
            textSize = 11f
            isAntiAlias = true
        }
        canvas.drawText(footerNote, 36f, 804f, footerPaint)

        doc.finishPage(page)
        doc.writeTo(outputStream)
        doc.close()
    }

    data class CsvStudentRow(
        val admissionNumber: String,
        val fullName: String,
        val className: String,
        val section: String,
        val rollNumber: String,
        val parentName: String,
        val parentPhone: String,
        val parentEmail: String,
        val admissionDate: String = "",
        val aadharNumber: String = ""
    )

    fun parseStudentsCsv(csvText: String): List<CsvStudentRow> {
        return csvText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .dropWhile { it.lowercase().startsWith("admission") }
            .mapNotNull { line ->
                val cols = line.split(",").map { it.trim() }
                if (cols.size >= 7 && cols[0].isNotBlank() && cols[1].isNotBlank()) {
                    CsvStudentRow(
                        admissionNumber = cols[0],
                        fullName = cols[1],
                        className = cols[2],
                        section = cols[3],
                        rollNumber = cols[4],
                        parentName = cols[5],
                        parentPhone = cols[6],
                        parentEmail = cols.getOrElse(7) { "" }.lowercase(),
                        admissionDate = cols.getOrElse(8) { "" },
                        aadharNumber = cols.getOrElse(9) { "" }
                    )
                } else null
            }
            .toList()
    }
}
