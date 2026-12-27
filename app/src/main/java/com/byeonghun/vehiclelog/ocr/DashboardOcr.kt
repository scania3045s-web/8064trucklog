package com.byeonghun.vehiclelog.ocr

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * v1.3: 계기판 사진 온디바이스 OCR.
 *
 * ML Kit 의 번들 Latin 모델(`com.google.mlkit:text-recognition`)을 써서
 * 인터넷 연결·API 키 없이 100% 기기 안에서만 글자를 읽습니다.
 * 사진은 어디로도 전송하지 않습니다.
 */
object DashboardOcr {

    /** OCR에 넘기기 전 사진의 긴 변 최대 크기(px). OOM 방지용. */
    private const val MAX_DIMENSION = 1600

    private val recognizer: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    /**
     * 사진 Uri 를 읽어 스카니아 계기판 값을 뽑아냅니다.
     * 읽거나 해석할 수 없으면 빈 결과([DashboardOcrResult.hasNumbers] == false)를 돌려줍니다.
     */
    suspend fun recognize(context: Context, uri: Uri): DashboardOcrResult = withContext(Dispatchers.IO) {
        val bitmap = try {
            loadBitmap(context, uri)
        } catch (e: Exception) {
            null
        } ?: return@withContext DashboardOcrResult()

        try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val text = recognizer.process(image).await()
            val lines = text.textBlocks
                .flatMap { it.lines }
                .map { line -> line.toOcrLine() }
                .filter { it.text.isNotBlank() }
            DashboardOcrParser.parse(lines)
        } catch (e: Exception) {
            DashboardOcrResult()
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    /** 카메라 앱이 사진을 저장할 앱 전용 임시 파일 Uri (cacheDir/ocr/). */
    fun newCameraUri(context: Context): Uri {
        val dir = File(context.cacheDir, "ocr").apply { mkdirs() }
        // 하루 지난 임시 사진은 정리합니다. (실패해도 무시)
        runCatching {
            val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
            dir.listFiles()
                ?.filter { it.isFile && it.lastModified() < cutoff }
                ?.forEach { it.delete() }
        }
        val file = File(dir, "dashboard_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    /**
     * 사진 Uri → Bitmap.
     * - EXIF 회전 정보를 보정합니다. (세로로 찍은 사진이 눕지 않게)
     * - 긴 변이 [MAX_DIMENSION] 을 넘지 않도록 단계적으로 줄여 OOM을 막습니다.
     */
    fun loadBitmap(context: Context, uri: Uri): Bitmap? {
        val resolver = context.contentResolver

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, bounds)
        }
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0) return null

        var sampleSize = 1
        while (max(width, height) / sampleSize > MAX_DIMENSION * 2) {
            sampleSize *= 2
        }
        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = resolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOptions)
        } ?: return null

        val oriented = applyOrientation(decoded, readOrientation(resolver, uri))
        val longest = max(oriented.width, oriented.height)
        if (longest <= MAX_DIMENSION) return oriented

        val scale = MAX_DIMENSION.toFloat() / longest
        val targetWidth = max(1, (oriented.width * scale).roundToInt())
        val targetHeight = max(1, (oriented.height * scale).roundToInt())
        val scaled = Bitmap.createScaledBitmap(oriented, targetWidth, targetHeight, true)
        if (scaled !== oriented) oriented.recycle()
        return scaled
    }

    private fun Text.Line.toOcrLine(): OcrLine {
        val box = boundingBox
        return OcrLine(
            text = text,
            left = box?.left ?: 0,
            top = box?.top ?: 0,
            right = box?.right ?: 0,
            bottom = box?.bottom ?: 0,
        )
    }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { result ->
            if (continuation.isActive) continuation.resume(result)
        }
        addOnFailureListener { error ->
            if (continuation.isActive) continuation.resumeWithException(error)
        }
    }

    private fun readOrientation(resolver: ContentResolver, uri: Uri): Int {
        return try {
            resolver.openInputStream(uri)?.buffered()?.use { input ->
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (e: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return try {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) bitmap.recycle()
            rotated
        } catch (e: OutOfMemoryError) {
            bitmap
        }
    }
}
