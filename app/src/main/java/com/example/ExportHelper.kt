package com.example

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

object ExportHelper {

    data class ExportResult(
        val success: Boolean,
        val displayName: String,
        val message: String,
        val shareIntent: Intent? = null
    )

    fun saveBase64Export(
        context: Context,
        base64Data: String,
        rawFileName: String,
        rawMimeType: String?
    ): ExportResult {
        return try {
            val safeName = sanitizeFileName(rawFileName)
            val ext = safeName.substringAfterLast('.', "").lowercase()
            val mimeType = resolveMimeType(rawMimeType, ext)
            val bytes = Base64.decode(base64Data, Base64.DEFAULT)

            // Save to app cache for immediate FileProvider sharing on all API levels
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val cacheFile = File(exportDir, safeName)
            FileOutputStream(cacheFile).use { it.write(bytes) }

            val shareUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                cacheFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, shareUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            // Also persist to public Downloads via MediaStore on API 29+ (zero permissions required)
            val savedToDownloads = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveToMediaStoreDownloads(context, safeName, mimeType, bytes)
            } else {
                val appExtDir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                    "RedRockStudio"
                ).apply { mkdirs() }
                FileOutputStream(File(appExtDir, safeName)).use { it.write(bytes) }
                true
            }

            val locationText = if (savedToDownloads) "Saved to Downloads" else "Ready to share"
            ExportResult(
                success = true,
                displayName = safeName,
                message = "$locationText: $safeName",
                shareIntent = shareIntent
            )
        } catch (e: Exception) {
            ExportResult(
                success = false,
                displayName = rawFileName,
                message = "Could not save file: ${e.localizedMessage ?: "unknown error"}"
            )
        }
    }

    private fun saveToMediaStoreDownloads(
        context: Context,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): Boolean {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/RedRockStudio")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
        return try {
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return false
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } catch (_: Exception) {
            resolver.delete(uri, null, null)
            false
        }
    }

    private fun sanitizeFileName(raw: String): String {
        val baseOnly = raw.substringAfterLast('/').substringAfterLast('\\').trim()
        val cleaned = baseOnly.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return if (cleaned.isBlank() || cleaned == "." || cleaned == "..") {
            "Red_Rock_Studio_Export_${System.currentTimeMillis()}"
        } else {
            cleaned
        }
    }

    private fun resolveMimeType(rawMime: String?, ext: String): String {
        if (!rawMime.isNullOrBlank() && rawMime != "application/octet-stream") {
            return rawMime
        }
        return when (ext) {
            "pdf" -> "application/pdf"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "zip" -> "application/zip"
            "json" -> "application/json"
            "html", "htm" -> "text/html"
            "txt" -> "text/plain"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?: "application/octet-stream"
        }
    }
}
