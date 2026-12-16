package `fun`.kirari.hanako.core.model

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import java.io.File

private const val HISTORY_IMAGES_DIR = "history_images"

fun String.decodeHistoryBitmap(): Bitmap? {
    return runCatching {
        val bytes = Base64.decode(this, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
}

fun Bitmap.saveToHistoryFile(context: Context, id: String, maxDimension: Int = 1280, quality: Int = 82): String {
    val dir = File(context.filesDir, HISTORY_IMAGES_DIR)
    if (!dir.exists()) dir.mkdirs()
    val file = File(dir, "$id.jpg")
    val scaled = scaleDownIfNeeded(maxDimension)
    try {
        file.outputStream().use { out ->
            check(scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)) { "无法保存截图" }
        }
    } catch (error: Throwable) {
        file.delete()
        throw error
    } finally {
        if (scaled !== this) scaled.recycle()
    }
    return file.absolutePath
}

fun String.loadHistoryBitmap(maxDimension: Int? = null): Bitmap? = runCatching {
    val file = File(this)
    if (!file.isFile) return@runCatching null
    if (maxDimension == null) return@runCatching BitmapFactory.decodeFile(file.absolutePath)
    require(maxDimension > 0)
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, options)
    val longest = maxOf(options.outWidth, options.outHeight)
    while (longest / options.inSampleSize.coerceAtLeast(1) > maxDimension * 2) {
        options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
    }
    options.inJustDecodeBounds = false
    BitmapFactory.decodeFile(file.absolutePath, options)
}.getOrNull()

fun ProcessingResult.loadFirstHistoryBitmap(): Bitmap? =
    allScreenshotPaths.firstNotNullOfOrNull { it.loadHistoryBitmap() } ?: screenshotBase64?.decodeHistoryBitmap()

fun ProcessingResult.loadHistoryBitmaps(): List<Bitmap> {
    val bitmaps = allScreenshotPaths.mapNotNull { it.loadHistoryBitmap() }.toMutableList()
    if (bitmaps.isEmpty()) {
        screenshotBase64?.decodeHistoryBitmap()?.let(bitmaps::add)
    }
    return bitmaps
}

fun migrateBase64ToFile(context: Context, result: ProcessingResult): ProcessingResult {
    if (result.screenshotPath != null) return result
    val base64 = result.screenshotBase64 ?: return result
    val bitmap = base64.decodeHistoryBitmap() ?: return result
    val path = bitmap.saveToHistoryFile(context, result.id)
    bitmap.recycle()
    return result.copy(screenshotBase64 = null, screenshotPath = path)
}

private fun Bitmap.scaleDownIfNeeded(maxDimension: Int): Bitmap {
    val longestEdge = maxOf(width, height)
    if (longestEdge <= maxDimension) return this
    val scale = maxDimension.toFloat() / longestEdge.toFloat()
    val targetWidth = (width * scale).toInt().coerceAtLeast(1)
    val targetHeight = (height * scale).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(this, targetWidth, targetHeight, true)
}

internal fun deleteHistoryScreenshots(filesDir: File, paths: Set<String>) {
    val directory = File(filesDir, HISTORY_IMAGES_DIR)
    if (!directory.isDirectory || directory.canonicalFile != File(filesDir.canonicalFile, HISTORY_IMAGES_DIR)) return
    paths.forEach { path ->
        runCatching {
            val image = File(path)
            if (image.parentFile == directory && image.canonicalFile == File(directory.canonicalFile, image.name)
                && image.isFile && image.extension == "jpg") {
                check(image.delete() || !image.exists())
            }
        }.onFailure { android.util.Log.w("HistoryImages", "无法删除历史截图") }
    }
}
