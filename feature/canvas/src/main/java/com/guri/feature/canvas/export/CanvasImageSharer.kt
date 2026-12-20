package com.guri.feature.canvas.export

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Writes [png] to the app's cache and opens the Android share sheet for it, with [message] as the
 * accompanying text. The file is shared through a FileProvider (see this module's manifest), so
 * no storage permission is needed and only the chosen app gets read access.
 */
suspend fun Context.shareCanvasPng(png: ByteArray, message: String) {
    val file = withContext(Dispatchers.IO) {
        val dir = File(cacheDir, SHARED_IMAGES_DIR).apply { mkdirs() }
        // One file, overwritten each time, so shared images don't pile up in the cache.
        File(dir, "guri-canvas-drawing.png").apply { writeBytes(png) }
    }
    val uri = FileProvider.getUriForFile(this, "$packageName$AUTHORITY_SUFFIX", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, message)
        clipData = ClipData.newRawUri(null, uri) // lets the share sheet show a preview
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    startActivity(Intent.createChooser(send, "Share drawing"))
}

/** Must match `cache-path` in res/xml/canvas_share_paths.xml. */
private const val SHARED_IMAGES_DIR = "shared_images"

/** Must match the provider's authority in this module's AndroidManifest.xml. */
private const val AUTHORITY_SUFFIX = ".canvasimages"
