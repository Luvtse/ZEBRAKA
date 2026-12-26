package com.example.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.FileProvider
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object DreamCardSharer {
    private const val SHARED_DIR = "shared_dreams"
    private const val FILE_PREFIX = "zebraka_dream_"
    private const val MAX_CACHED_FILES = 6

    suspend fun saveCardAsPng(
        context: Context,
        imageBitmap: ImageBitmap,
    ): File = withContext(Dispatchers.IO) {
        val outputDir = File(context.cacheDir, SHARED_DIR).apply {
            if (!exists()) {
                mkdirs()
            }
        }
        pruneOldCaptures(outputDir)

        val pngFile = File(outputDir, "$FILE_PREFIX${System.currentTimeMillis()}.png")
        val rawBitmap = imageBitmap.asAndroidBitmap()
        // Copy to software ARGB_8888 bitmap to guarantee lossless PNG compression on all hardware layers.
        val softwareBitmap = if (rawBitmap.config == Bitmap.Config.HARDWARE) {
            rawBitmap.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            rawBitmap
        }

        try {
            FileOutputStream(pngFile).use { stream ->
                check(softwareBitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                    "Failed to encode dream card bitmap to PNG."
                }
            }
        } finally {
            if (softwareBitmap !== rawBitmap) {
                softwareBitmap.recycle()
            }
        }
        pngFile
    }

    fun openShareSheet(
        context: Context,
        pngFile: File,
        sceneTitle: String,
        captionOverride: String? = null,
        chooserTitleOverride: String? = null,
    ) {
        val authority = "${context.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(context, authority, pngFile)
        val baseCaption = captionOverride ?: context.getString(R.string.share_dream_caption)
        val caption = "$baseCaption: \"$sceneTitle\""
        val chooserTitle = chooserTitleOverride ?: context.getString(R.string.share_dream_chooser_title)

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_TEXT, caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val chooser = Intent.createChooser(
            sendIntent,
            chooserTitle,
        ).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
    }

    private fun pruneOldCaptures(directory: File) {
        val files = directory.listFiles()
            ?.filter { it.name.startsWith(FILE_PREFIX) && it.extension == "png" }
            ?.sortedByDescending { it.lastModified() }
            ?: return
        files.drop(MAX_CACHED_FILES).forEach { stale ->
            stale.delete()
        }
    }
}
