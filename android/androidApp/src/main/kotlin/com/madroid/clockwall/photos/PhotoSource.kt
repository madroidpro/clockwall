package com.madroid.clockwall.photos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.documentfile.provider.DocumentFile
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Where the wall's photos come from. The first version reads a folder on the tablet; Immich or
 * Google Photos can be added later as other sources without touching the display code.
 */
interface PhotoSource {
    /** The pictures available now. Called again each time round, so new pictures are picked up. */
    suspend fun list(): List<Uri>

    /** A picture scaled down to about [maxW]×[maxH], so big camera photos don't run an old tablet out of memory. */
    suspend fun load(uri: Uri, maxW: Int, maxH: Int): ImageBitmap?
}

/**
 * A folder the user picked once with Android's folder picker (Storage Access Framework).
 * The app keeps read access to that folder only, so no storage permission is needed.
 */
class FolderPhotoSource(private val context: Context, private val tree: Uri) : PhotoSource {

    override suspend fun list(): List<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = DocumentFile.fromTreeUri(context, tree) ?: return@runCatching emptyList()
            dir.listFiles().filter { f ->
                f.isFile && (f.type?.startsWith("image/") == true || f.name?.substringAfterLast('.', "")?.lowercase() in EXTENSIONS)
            }.map { it.uri }
        }.getOrDefault(emptyList())
    }

    override suspend fun load(uri: Uri, maxW: Int, maxH: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val cr = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            val rotation = cr.openInputStream(uri)?.use { ExifInterface(it).rotationDegrees } ?: 0
            val (w, h) = if (rotation % 180 == 0) bounds.outWidth to bounds.outHeight else bounds.outHeight to bounds.outWidth
            var sample = 1
            while (w / (sample * 2) >= maxW && h / (sample * 2) >= maxH) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.RGB_565 }
            val bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return@runCatching null
            val turned = if (rotation != 0) {
                Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
                    .also { if (it !== bmp) bmp.recycle() }
            } else bmp
            turned.asImageBitmap()
        }.getOrNull()
    }

    private companion object {
        val EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp")
    }
}
