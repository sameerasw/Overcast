package com.sameerasw.overcast.ui.features.weather

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.max

private const val DEFAULT_LONG_HALF_TAN = 0.75f
private const val PREVIEW_ASPECT = 9f / 16f

@Composable
internal fun rememberCameraAccess(onGranted: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val current = rememberUpdatedState(onGranted)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            current.value()
        } else {
            val activity = context.findActivity()
            if (activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)) {
                openAppSettings(context)
            }
        }
    }
    return remember(launcher) {
        { if (hasCameraPermission(context)) current.value() else launcher.launch(Manifest.permission.CAMERA) }
    }
}

internal fun hasCameraPermission(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

@Composable
internal fun CameraBackground(onError: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val currentOnError = rememberUpdatedState(onError)
    // TextureView mode lets the preview follow the view's scale and corner clipping.
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(owner) {
        val future = ProcessCameraProvider.getInstance(context)
        val preview = Preview.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                    .build(),
            )
            .build()
        var disposed = false
        future.addListener(
            {
                if (disposed) return@addListener
                try {
                    preview.surfaceProvider = previewView.surfaceProvider
                    future.get().bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
                } catch (_: Exception) {
                    currentOnError.value()
                }
            },
            ContextCompat.getMainExecutor(context),
        )
        onDispose {
            disposed = true
            if (future.isDone) runCatching { future.get().unbind(preview) }
        }
    }

    AndroidView(factory = { previewView }, modifier = modifier)
}

// Half-angle tangent of the back camera along the long side of the sensor.
internal fun cameraLongHalfTan(context: Context): Float = runCatching {
    val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    val characteristics = manager.cameraIdList
        .map { manager.getCameraCharacteristics(it) }
        .first { it.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK }
    val sensor = characteristics.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)!!
    val focalLength = characteristics.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)!!.first()
    max(sensor.width, sensor.height) / (2f * focalLength)
}.getOrDefault(DEFAULT_LONG_HALF_TAN)

// Pixel focal length that matches a preview filling a view of this size.
internal fun cameraFocal(width: Float, height: Float, longHalfTan: Float): Float =
    max(
        max(width, height) / (2f * longHalfTan),
        minOf(width, height) / (2f * longHalfTan * PREVIEW_ASPECT),
    )
