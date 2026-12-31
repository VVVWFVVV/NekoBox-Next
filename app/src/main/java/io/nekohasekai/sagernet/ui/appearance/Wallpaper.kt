package io.nekohasekai.sagernet.ui.appearance

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.AtomicFile
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** A private, bounded copy. No persistent URI grants, metadata, or paths in the settings database. */
internal object Wallpaper {
    private fun storage(context: Context) = AtomicFile(File(context.noBackupFilesDir, "glass.jpg"))

    fun exists(context: Context) = storage(context).baseFile.isFile

    suspend fun remove(context: Context) = withContext(Dispatchers.IO) {
        synchronized(this@Wallpaper) {
            storage(context).delete()
            !exists(context)
        }
    }

    suspend fun load(context: Context): Bitmap? = withContext(Dispatchers.IO) {
        synchronized(this@Wallpaper) {
            try {
                if (exists(context)) storage(context).openRead().use { BitmapFactory.decodeStream(it) }
                else null
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun save(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        require(uri.scheme == "content")
        val source = File.createTempFile("wallpaper-", ".tmp", context.noBackupFilesDir)
        try {
            requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                source.outputStream().use { output ->
                    val buffer = ByteArray(32768)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= ImageLimits.MAX_BYTES)
                        output.write(buffer, 0, count)
                    }
                }
            }
            val image = scaledImage(source)
            synchronized(this@Wallpaper) {
                val target = storage(context)
                val stream = target.startWrite()
                try {
                    check(image.compress(Bitmap.CompressFormat.JPEG, 92, stream))
                    target.finishWrite(stream)
                } catch (error: Throwable) {
                    target.failWrite(stream)
                    throw error
                } finally {
                    image.recycle()
                }
            }
        } finally {
            source.delete()
        }
    }

    private fun scaledImage(source: File): Bitmap {
        val path = source.absolutePath
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, options)
        options.inSampleSize = ImageLimits.sampleSize(options.outWidth, options.outHeight)
        options.inJustDecodeBounds = false
        val orientation = runCatching {
            ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
        }.getOrDefault(1)
        val decoded = requireNotNull(BitmapFactory.decodeFile(path, options))
        val scale = (ImageLimits.MAX_SIDE.toFloat() / maxOf(decoded.width, decoded.height)).coerceAtMost(1f)
        val matrix = Matrix().apply {
            when (orientation) {
                2 -> setScale(-1f, 1f)
                3 -> setRotate(180f)
                4 -> setScale(1f, -1f)
                5 -> { setRotate(90f); postScale(-1f, 1f) }
                6 -> setRotate(90f)
                7 -> { setRotate(-90f); postScale(-1f, 1f) }
                8 -> setRotate(-90f)
            }
            postScale(scale, scale)
        }
        return Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            .also { if (decoded !== it) decoded.recycle() }
    }
}
