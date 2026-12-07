package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File

data class UpiParsedResult(
    val status: String,
    val transactionId: String,
    val approvalRefNo: String,
    val txnRef: String
) {
    val bestReferenceId: String
        get() = transactionId.ifBlank { approvalRefNo }.ifBlank { txnRef }

    val isFailure: Boolean
        get() = status.equals("FAILURE", ignoreCase = true) ||
            status.equals("FAILED", ignoreCase = true) ||
            status.equals("CANCELLED", ignoreCase = true) ||
            status.equals("CANCELED", ignoreCase = true)
}

object UpiPaymentHelper {

    fun generateTransactionRef(nowMillis: Long = System.currentTimeMillis()): String =
        "SC$nowMillis"

    fun formatUpiAmount(amount: Long): String = "${amount.coerceAtLeast(1L)}.00"

    fun buildUpiPaymentNote(
        studentName: String,
        className: String,
        dueMonths: List<String>,
        invoiceTitle: String
    ): String {
        val cleanStudent = studentName.trim().ifBlank { "Student" }
        val cleanClass = className.trim()
        val studentWithClass = if (cleanClass.isNotBlank()) {
            "$cleanStudent ($cleanClass)"
        } else {
            cleanStudent
        }
        val cleanMonths = dueMonths.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val monthsPart = when {
            cleanMonths.isNotEmpty() -> {
                val monthWord = if (cleanMonths.size == 1) "1 Month" else "${cleanMonths.size} Months"
                val shortMonths = cleanMonths.joinToString(", ") { it.take(3) }
                "$monthWord Fee ($shortMonths)"
            }
            invoiceTitle.isNotBlank() -> invoiceTitle.trim()
            else -> "School Fee"
        }
        return "$studentWithClass - $monthsPart".take(80)
    }

    fun buildUpiPaymentUri(
        upiId: String,
        payeeName: String,
        amount: Long,
        transactionRef: String,
        note: String
    ): Uri {
        val cleanPa = upiId.trim()
        val cleanPn = payeeName.trim().ifBlank { "ST. John's School" }.take(60)
        val cleanTn = note.trim().ifBlank { "School Fee Payment" }.take(80)
        val cleanTr = transactionRef.trim().ifBlank { generateTransactionRef() }.take(35)
        return Uri.Builder()
            .scheme("upi")
            .authority("pay")
            .apply {
                if (cleanPa.isNotBlank()) {
                    appendQueryParameter("pa", cleanPa)
                }
                appendQueryParameter("pn", cleanPn)
                appendQueryParameter("tr", cleanTr)
                appendQueryParameter("tn", cleanTn)
                appendQueryParameter("am", formatUpiAmount(amount))
                appendQueryParameter("cu", "INR")
            }
            .build()
    }

    fun buildUpiIntent(upiUri: Uri): Intent =
        Intent(Intent.ACTION_VIEW, upiUri)

    fun parseUpiIntentResult(data: Intent?): UpiParsedResult? {
        if (data == null) return null
        val parsedMap = linkedMapOf<String, String>()

        val rawResponse = data.getStringExtra("response")?.trim().orEmpty()
        if (rawResponse.isNotBlank()) {
            rawResponse.split("&").forEach { pair ->
                val eqIdx = pair.indexOf('=')
                if (eqIdx > 0) {
                    val key = pair.substring(0, eqIdx).trim().lowercase()
                    val value = Uri.decode(pair.substring(eqIdx + 1).trim())
                    if (key.isNotBlank() && value.isNotBlank()) {
                        parsedMap[key] = value
                    }
                }
            }
        }

        listOf("Status", "status", "txnId", "ApprovalRefNo", "approvalRefNo", "transactionId", "txnRef").forEach { key ->
            val extraVal = data.getStringExtra(key)?.trim().orEmpty()
            if (extraVal.isNotBlank()) {
                parsedMap.putIfAbsent(key.lowercase(), extraVal)
            }
        }

        if (parsedMap.isEmpty()) return null

        val status = parsedMap["status"].orEmpty()
        val txnId = parsedMap["txnid"]
            ?: parsedMap["transactionid"]
            ?: ""
        val approvalRef = parsedMap["approvalrefno"].orEmpty()
        val txnRef = parsedMap["txnref"].orEmpty()

        return UpiParsedResult(
            status = status,
            transactionId = txnId,
            approvalRefNo = approvalRef,
            txnRef = txnRef
        )
    }

    fun saveQrDataUrlToDevice(
        context: Context,
        qrDataUrl: String,
        fileNamePrefix: String = "SchoolConnect_Fee_QR"
    ): Result<String> {
        val bitmap = MediaAndPdfUtils.decodeDataUrlToBitmap(qrDataUrl)
            ?: return Result.failure(IllegalStateException("Invalid QR code image"))
        val fileName = "${fileNamePrefix}_${System.currentTimeMillis()}.jpg"
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/SchoolConnect")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return Result.failure(IllegalStateException("Unable to open Pictures storage"))
                val compressed = resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
                } ?: false
                if (!compressed) {
                    resolver.delete(uri, null, null)
                    return Result.failure(IllegalStateException("Failed to save QR image"))
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                Result.success("Pictures/SchoolConnect/$fileName")
            } else {
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, fileName)
                file.outputStream().use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
                }
                Result.success(file.absolutePath)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun copyToClipboard(context: Context, label: String, text: String): Boolean {
        val clean = text.trim()
        if (clean.isBlank()) return false
        return try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return false
            clipboard.setPrimaryClip(ClipData.newPlainText(label, clean))
            true
        } catch (_: Exception) {
            false
        }
    }

    fun readClipboardText(context: Context): String? {
        return try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return null
            val clip = clipboard.primaryClip ?: return null
            if (clip.itemCount <= 0) return null
            clip.getItemAt(0)?.coerceToText(context)?.toString()?.trim()?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    fun extractReferenceFromClipboard(
        currentClipboard: String?,
        previousClipboard: String? = null
    ): String? {
        val clean = currentClipboard?.trim().orEmpty()
        if (clean.isBlank()) return null
        if (previousClipboard != null && clean == previousClipboard.trim()) return null

        val lines = clean.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.size == 1) {
            val single = lines.first()
            val afterColon = single.substringAfter(":", "").trim()
            if (afterColon.isNotBlank() && single.contains(":")) {
                return afterColon.take(120)
            }
            return single.take(120)
        }

        val tokenRegex = Regex("""[A-Za-z0-9._-]{6,64}""")
        val labeledMatch = lines.firstNotNullOfOrNull { line ->
            val lower = line.lowercase()
            if (lower.contains("txn") || lower.contains("transaction") || lower.contains("utr") || lower.contains("ref")) {
                val afterColon = line.substringAfter(":", "").trim()
                if (afterColon.isNotBlank()) {
                    tokenRegex.find(afterColon)?.value
                } else {
                    null
                }
            } else {
                null
            }
        }
        if (!labeledMatch.isNullOrBlank()) return labeledMatch.take(120)

        val candidate = lines.lastOrNull { line ->
            val token = tokenRegex.matchEntire(line)?.value
            token != null && token.any { it.isDigit() }
        }
        return (candidate ?: lines.firstOrNull())?.take(120)
    }
}
