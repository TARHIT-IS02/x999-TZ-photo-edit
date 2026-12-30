package com.tzerone.tzphotoedit.engine.vector

import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Kotlin JNI bridge for the official VTracer 1.1.0 Rust engine (`libvtracer_jni.so`).
 *
 * - Runs completely offline (zero servers, Python, or GPL code).
 * - Automatically caps longest image side to 2048px to prevent OOM crashes.
 * - Executes on `Dispatchers.Default`.
 * - Honest error reporting: never returns dummy/fake SVG data if native `.so` is not built.
 */
object VTracerNative {

    const val MAX_IMAGE_DIM = 2048

    enum class Preset(val id: Int, val label: String) {
        BW(0, "সাদা-কালো (B&W)"),
        POSTER(1, "পোস্টার (Poster)"),
        PHOTO(2, "ফটো (Photo)")
    }

    data class Options(
        val preset: Preset = Preset.POSTER,
        val filterSpeckle: Int = 4,
        val colorPrecision: Int = 6,
        val layerDifference: Int = 16,
        val cornerThreshold: Int = 60,
        val simplifyTolerance: Double = 1.0
    )

    val loadError: String?
    val isAvailable: Boolean

    init {
        var err: String? = null
        val loaded = try {
            System.loadLibrary("vtracer_jni")
            true
        } catch (t: Throwable) {
            err = t.message ?: "libvtracer_jni.so not found in app/src/main/jniLibs/"
            false
        }
        loadError = err
        isAvailable = loaded
    }

    /**
     * Converts an Android [Bitmap] into an SVG string using native VTracer 1.1.0.
     * Downscales longest side to [MAX_IMAGE_DIM] (2048px) and runs on [Dispatchers.Default].
     */
    suspend fun traceBitmapToSvg(
        source: Bitmap,
        options: Options = Options()
    ): Result<String> = withContext(Dispatchers.Default) {
        if (!isAvailable) {
            return@withContext Result.failure(
                IllegalStateException(
                    "VTracer native library (libvtracer_jni.so) এখনও বিল্ড করা হয়নি। " +
                        "app/src/main/rust/build_android.sh চালিয়ে arm64-v8a ও armeabi-v7a .so ফাইল " +
                        "app/src/main/jniLibs/ ফোল্ডারে রাখুন। (${loadError ?: "UnsatisfiedLinkError"})"
                )
            )
        }
        if (source.isRecycled || source.width <= 0 || source.height <= 0) {
            return@withContext Result.failure(IllegalArgumentException("অবৈধ বা খালি ছবি।"))
        }

        var working: Bitmap? = null
        var ownsWorking = false
        try {
            val origW = source.width
            val origH = source.height
            val longest = max(origW, origH)
            val scale = if (longest > MAX_IMAGE_DIM) MAX_IMAGE_DIM.toFloat() / longest.toFloat() else 1f
            val targetW = max(1, (origW * scale).roundToInt())
            val targetH = max(1, (origH * scale).roundToInt())

            val scaled = if (targetW != origW || targetH != origH) {
                ownsWorking = true
                Bitmap.createScaledBitmap(source, targetW, targetH, true)
            } else {
                source
            }
            working = scaled

            val argb = if (scaled.config == Bitmap.Config.ARGB_8888) {
                scaled
            } else {
                val converted = scaled.copy(Bitmap.Config.ARGB_8888, false)
                if (ownsWorking && scaled !== source && !scaled.isRecycled) {
                    scaled.recycle()
                }
                ownsWorking = true
                working = converted
                converted
            }

            val byteCount = argb.width * argb.height * 4
            val buffer = ByteBuffer.allocateDirect(byteCount)
            argb.copyPixelsToBuffer(buffer)
            buffer.rewind()
            val rgbaBytes = ByteArray(byteCount)
            buffer.get(rgbaBytes)

            val svg = nativeTraceRgbaToSvg(
                rgbaBytes = rgbaBytes,
                width = argb.width,
                height = argb.height,
                preset = options.preset.id,
                filterSpeckle = options.filterSpeckle.coerceIn(0, 64),
                colorPrecision = options.colorPrecision.coerceIn(1, 8),
                layerDifference = options.layerDifference.coerceIn(0, 255),
                cornerThreshold = options.cornerThreshold.coerceIn(0, 180),
                simplifyTolerance = options.simplifyTolerance.coerceAtLeast(0.0)
            )
            Result.success(svg)
        } catch (oom: OutOfMemoryError) {
            Result.failure(Exception("ছবিটি খুব বড় — মেমোরি শেষ হয়ে গেছে। অনুগ্রহ করে ছোট ছবি ব্যবহার করুন।", oom))
        } catch (t: Throwable) {
            Result.failure(Exception("VTracer কনভার্সন ব্যর্থ হয়েছে: ${t.message ?: t.javaClass.simpleName}", t))
        } finally {
            if (ownsWorking && working != null && working !== source && !working.isRecycled) {
                runCatching { working.recycle() }
            }
        }
    }

    @JvmStatic
    private external fun nativeTraceRgbaToSvg(
        rgbaBytes: ByteArray,
        width: Int,
        height: Int,
        preset: Int,
        filterSpeckle: Int,
        colorPrecision: Int,
        layerDifference: Int,
        cornerThreshold: Int,
        simplifyTolerance: Double
    ): String
}
