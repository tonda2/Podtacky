package cz.tonda2.podtacky.features.recognition.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import cz.tonda2.podtacky.features.recognition.domain.ByteDescriptors
import cz.tonda2.podtacky.features.recognition.domain.FeatureMethod
import cz.tonda2.podtacky.features.recognition.domain.FloatDescriptors
import cz.tonda2.podtacky.features.recognition.domain.ImageFeatures
import org.opencv.android.Utils
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfKeyPoint
import org.opencv.features2d.AKAZE
import org.opencv.features2d.BRISK
import org.opencv.features2d.Feature2D
import org.opencv.features2d.KAZE
import org.opencv.features2d.ORB
import org.opencv.features2d.SIFT
import org.opencv.imgproc.Imgproc
import kotlin.math.max

/**
 * Finds keypoints in a photo and computes their descriptors.
 * The only place where OpenCV features2d is used, comparing the features is our own code.
 */
class FeatureExtractor(private val context: Context) {

    fun extract(
        uri: Uri,
        method: FeatureMethod,
        maxSide: Int = MAX_SIDE,
        maxKeypoints: Int = MAX_KEYPOINTS
    ): ImageFeatures {
        return extract(loadBitmap(uri, maxSide), method, maxKeypoints)
    }

    /** [bitmap] is expected to be already downscaled by [loadBitmap]. */
    fun extract(bitmap: Bitmap, method: FeatureMethod, maxKeypoints: Int = MAX_KEYPOINTS): ImageFeatures {
        val image = Mat()
        val keypoints = MatOfKeyPoint()
        val descriptors = Mat()
        try {
            Utils.bitmapToMat(bitmap, image)
            Imgproc.cvtColor(image, image, Imgproc.COLOR_RGBA2GRAY)
            createDetector(method, maxKeypoints).detectAndCompute(image, Mat(), keypoints, descriptors)
            return toImageFeatures(method, keypoints, descriptors, maxKeypoints)
        } finally {
            image.release()
            keypoints.release()
            descriptors.release()
        }
    }

    /** Loads the photo rotated according to EXIF and downscaled so that its longer side is at most [maxSide]. */
    fun loadBitmap(uri: Uri, maxSide: Int = MAX_SIDE): Bitmap {
        val resolver = context.contentResolver

        // Decoding a full-size camera photo would be slow, decode roughly 1–2× maxSide right away
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        val options = BitmapFactory.Options().apply {
            inSampleSize = max(1, max(bounds.outWidth, bounds.outHeight) / maxSide)
        }
        val decoded = resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IllegalArgumentException("Cannot decode image $uri")

        val orientation = resolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
        val scale = maxSide.toFloat() / max(decoded.width, decoded.height)
        val matrix = Matrix().apply {
            if (scale < 1f) postScale(scale, scale)
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
            }
        }
        return Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    }

    /** SIFT and ORB limit the number of keypoints themselves, the others are limited in [toImageFeatures]. */
    private fun createDetector(method: FeatureMethod, maxKeypoints: Int): Feature2D = when (method) {
        // Default parameters, only with descriptors as bytes instead of floats (their values are whole numbers 0–255)
        FeatureMethod.SIFT -> SIFT.create(maxKeypoints, 3, 0.04, 10.0, 1.6, CvType.CV_8U)
        FeatureMethod.KAZE -> KAZE.create()
        FeatureMethod.AKAZE -> AKAZE.create()
        FeatureMethod.BRISK -> BRISK.create()
        FeatureMethod.ORB -> ORB.create(maxKeypoints)
    }

    private fun toImageFeatures(
        method: FeatureMethod,
        keypointMat: MatOfKeyPoint,
        descriptorMat: Mat,
        maxKeypoints: Int
    ): ImageFeatures {
        val keypoints = keypointMat.toArray()
        val strongest = keypoints.indices.sortedByDescending { keypoints[it].response }.take(maxKeypoints)
        val xs = FloatArray(strongest.size) { keypoints[strongest[it]].pt.x.toFloat() }
        val ys = FloatArray(strongest.size) { keypoints[strongest[it]].pt.y.toFloat() }

        // Row i of the descriptor matrix belongs to keypoint i, copy just the rows of the strongest keypoints
        val size = descriptorMat.cols()
        val descriptors = if (method == FeatureMethod.KAZE) {
            val all = FloatArray(keypoints.size * size)
            if (all.isNotEmpty()) descriptorMat.get(0, 0, all)
            val kept = FloatArray(strongest.size * size)
            strongest.forEachIndexed { row, index -> all.copyInto(kept, row * size, index * size, (index + 1) * size) }
            FloatDescriptors(size, kept)
        } else {
            val all = ByteArray(keypoints.size * size)
            if (all.isNotEmpty()) descriptorMat.get(0, 0, all)
            val kept = ByteArray(strongest.size * size)
            strongest.forEachIndexed { row, index -> all.copyInto(kept, row * size, index * size, (index + 1) * size) }
            ByteDescriptors(size, kept)
        }
        return ImageFeatures(xs, ys, descriptors)
    }

    companion object {
        const val MAX_SIDE = 640
        const val MAX_KEYPOINTS = 500
    }
}
