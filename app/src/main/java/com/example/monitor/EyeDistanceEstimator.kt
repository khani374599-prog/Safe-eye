package com.example.monitor

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import kotlin.math.hypot
import kotlin.math.roundToInt

data class DistanceEstimationResult(
    val faceDetected: Boolean,
    val distanceCm: Int
)

class EyeDistanceEstimator(
    context: Context,
    private val childIpdMmProvider: () -> Float,
    private val onResult: (DistanceEstimationResult) -> Unit
) : ImageAnalysis.Analyzer {

    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setMinFaceSize(0.15f)
            .build()
    )

    private var lastAnalyzedTimestamp = 0L
    private var smoothedDistanceCm: Float? = null
    private val focalRatio: Float = resolveFrontCameraFocalRatio(context)

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val now = System.currentTimeMillis()
        if (now - lastAnalyzedTimestamp < 220L) {
            imageProxy.close()
            return
        }
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }
        lastAnalyzedTimestamp = now

        val rotation = imageProxy.imageInfo.rotationDegrees
        val uprightWidth = if (rotation == 90 || rotation == 270) {
            imageProxy.height.toFloat()
        } else {
            imageProxy.width.toFloat()
        }

        val inputImage = InputImage.fromMediaImage(mediaImage, rotation)
        detector.process(inputImage)
            .addOnSuccessListener { faces ->
                val largestFace = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
                if (largestFace == null) {
                    onResult(DistanceEstimationResult(faceDetected = false, distanceCm = 0))
                    return@addOnSuccessListener
                }

                val leftEye = largestFace.getLandmark(FaceLandmark.LEFT_EYE)?.position
                val rightEye = largestFace.getLandmark(FaceLandmark.RIGHT_EYE)?.position

                val ipdPx = if (leftEye != null && rightEye != null) {
                    hypot(
                        (rightEye.x - leftEye.x).toDouble(),
                        (rightEye.y - leftEye.y).toDouble()
                    ).toFloat()
                } else {
                    largestFace.boundingBox.width() * 0.43f
                }

                if (ipdPx > 6f && uprightWidth > 0f) {
                    val focalLengthPx = uprightWidth * focalRatio
                    val childIpdMm = childIpdMmProvider().coerceIn(48f, 66f)
                    val rawCm = ((childIpdMm * focalLengthPx) / (ipdPx * 10f)).coerceIn(10f, 110f)
                    val smoothed = smoothedDistanceCm?.let { prev ->
                        prev * 0.70f + rawCm * 0.30f
                    } ?: rawCm
                    smoothedDistanceCm = smoothed
                    onResult(
                        DistanceEstimationResult(
                            faceDetected = true,
                            distanceCm = smoothed.roundToInt()
                        )
                    )
                } else {
                    onResult(DistanceEstimationResult(faceDetected = false, distanceCm = 0))
                }
            }
            .addOnFailureListener {
                onResult(DistanceEstimationResult(faceDetected = false, distanceCm = 0))
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    fun resetSmoothing() {
        smoothedDistanceCm = null
    }

    fun close() {
        runCatching { detector.close() }
    }

    private fun resolveFrontCameraFocalRatio(context: Context): Float {
        return runCatching {
            val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                ?: return@runCatching 0.85f
            for (cameraId in manager.cameraIdList) {
                val chars = manager.getCameraCharacteristics(cameraId)
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                if (facing == CameraCharacteristics.LENS_FACING_FRONT) {
                    val focalLengths = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                    val sensorSize = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
                    if (focalLengths != null && focalLengths.isNotEmpty() && sensorSize != null && sensorSize.width > 0f) {
                        val ratio = focalLengths[0] / sensorSize.width
                        return@runCatching ratio.coerceIn(0.60f, 1.35f)
                    }
                }
            }
            0.85f
        }.getOrDefault(0.85f)
    }
}
