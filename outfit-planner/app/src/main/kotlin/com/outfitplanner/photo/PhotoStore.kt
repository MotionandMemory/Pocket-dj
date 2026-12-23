package com.outfitplanner.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.LruCache
import androidx.core.content.FileProvider
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import com.outfitplanner.core.ServiceError
import com.outfitplanner.core.fitSize
import com.outfitplanner.core.opaqueBounds
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val WORK_SIDE = 1600
private const val SAVED_SIDE = 1000
private const val CACHE_BYTES = 48 * 1024 * 1024

/** Pictures of the clothes. Decoding and saving block, so call them off the main thread. */
class PhotoStore(private val context: Context) {
    private val folder = File(context.filesDir, "photos").apply { mkdirs() }
    private val cache = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    /** An empty file for the camera to fill. */
    fun cameraUri(): Uri {
        val camera = File(context.cacheDir, "camera").apply { deleteRecursively(); mkdirs() }
        return FileProvider.getUriForFile(context, "${context.packageName}.photos", File(camera, "photo.jpg"))
    }

    fun read(uri: Uri): Bitmap = decode(ImageDecoder.createSource(context.contentResolver, uri))

    /** Lifts the garment off its background, on the phone. */
    suspend fun cutOut(photo: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val options = SubjectSegmenterOptions.Builder().enableForegroundBitmap().build()
        val found = SubjectSegmentation.getClient(options).use { segmenter ->
            try {
                segmenter.process(InputImage.fromBitmap(photo, 0)).await().foregroundBitmap
            } catch (e: MlKitException) {
                throw ServiceError(
                    if (e.errorCode == MlKitException.UNAVAILABLE) "The cutout tool is still downloading. Try again in a minute."
                    else "The cutout didn't work. Try a photo on a plain background.",
                )
            }
        }
        found?.let(::trim) ?: throw ServiceError("No clothing found. Try a photo on a plain background.")
    }

    suspend fun readPressed(bytes: ByteArray): Bitmap = withContext(Dispatchers.Default) {
        val picture = decode(ImageDecoder.createSource(ByteBuffer.wrap(bytes)))
        if (Color.alpha(picture.getPixel(0, 0)) == 0) trim(picture) ?: picture else cutOut(picture)
    }

    /** What is sent to Google: only the garment, on white, never the room behind it. */
    fun forUpload(cutout: Bitmap): ByteArray {
        val flat = Bitmap.createBitmap(cutout.width, cutout.height, Bitmap.Config.ARGB_8888)
        Canvas(flat).apply {
            drawColor(Color.WHITE)
            drawBitmap(cutout, 0f, 0f, null)
        }
        return ByteArrayOutputStream().also { flat.compress(Bitmap.CompressFormat.JPEG, 92, it) }.toByteArray()
    }

    fun save(id: String, picture: Bitmap, pressed: Boolean) {
        val (w, h) = fitSize(picture.width, picture.height, SAVED_SIDE)
        val target = file(id, pressed)
        val temp = File(folder, "${target.name}.tmp")
        temp.outputStream().use { Bitmap.createScaledBitmap(picture, w, h, true).compress(Bitmap.CompressFormat.PNG, 100, it) }
        temp.renameTo(target)
        cache.evictAll()
    }

    fun has(id: String, pressed: Boolean) = file(id, pressed).exists()

    /** Falls back to the plain cutout when there is no pressed picture. */
    fun load(id: String, pressed: Boolean, maxSide: Int): Bitmap? {
        val source = file(id, pressed).takeIf { it.exists() } ?: file(id, false)
        if (!source.exists()) return null
        val name = "${source.name}@$maxSide"
        cache.get(name)?.let { return it }
        val full = BitmapFactory.decodeFile(source.path) ?: return null
        val (w, h) = fitSize(full.width, full.height, maxSide)
        return Bitmap.createScaledBitmap(full, w, h, true).also { cache.put(name, it) }
    }

    fun delete(id: String) {
        file(id, true).delete()
        file(id, false).delete()
        cache.evictAll()
    }

    private fun file(id: String, pressed: Boolean) = File(folder, if (pressed) "$id-pressed.png" else "$id-cut.png")

    private fun decode(source: ImageDecoder.Source): Bitmap = try {
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val (w, h) = fitSize(info.size.width, info.size.height, WORK_SIDE)
            decoder.setTargetSize(w, h)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } catch (_: IOException) {
        throw ServiceError("That picture couldn't be opened. Try another one.")
    }

    private fun trim(picture: Bitmap): Bitmap? {
        val pixels = IntArray(picture.width * picture.height)
        picture.getPixels(pixels, 0, picture.width, 0, 0, picture.width, picture.height)
        val b = opaqueBounds(pixels, picture.width, picture.height) ?: return null
        return Bitmap.createBitmap(picture, b.left, b.top, b.width, b.height)
    }
}
