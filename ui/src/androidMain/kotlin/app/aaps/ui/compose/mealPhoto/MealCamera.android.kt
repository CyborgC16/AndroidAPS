package app.aaps.ui.compose.mealPhoto

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.scale
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.aaps.core.ui.CoreUiStrings
import app.aaps.core.ui.compose.AapsSpacing
import app.aaps.core.ui.compose.stringResource
import app.aaps.ui.UiStrings
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

actual val mealPhotoAvailable: Boolean = true

@Composable
internal actual fun MealCamera(onPhoto: (ByteArray) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var refused by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        granted = allowed
        refused = !allowed
    }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }

    when {
        granted -> CameraPicture(onPhoto = onPhoto, modifier = modifier)

        refused -> CameraMessage(text = stringResource(UiStrings.meal_photo_camera_refused), modifier = modifier) {
            Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) {
                Text(stringResource(CoreUiStrings.retry))
            }
        }

        else    -> Box(modifier)
    }
}

@Composable
private fun CameraPicture(onPhoto: (ByteArray) -> Unit, modifier: Modifier) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnPhoto by rememberUpdatedState(onPhoto)
    val mainExecutor = ContextCompat.getMainExecutor(LocalContext.current)
    val scope = rememberCoroutineScope()
    val capture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build() }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var disposed by remember { mutableStateOf(false) }
    var taking by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        onDispose {
            disposed = true
            cameraProvider?.unbindAll()
        }
    }

    if (failed) {
        CameraMessage(text = stringResource(UiStrings.meal_photo_camera_failed), modifier = modifier)
        return
    }

    Box(modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                // The whole picture and not a filled view: what is outside the view would be in the photo too.
                val previewView = PreviewView(viewContext).apply { scaleType = PreviewView.ScaleType.FIT_CENTER }
                val providerFuture = ProcessCameraProvider.getInstance(viewContext)
                providerFuture.addListener({
                    if (disposed) return@addListener
                    try {
                        val provider = providerFuture.get()
                        cameraProvider = provider
                        val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                        provider.unbindAll()
                        provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
                    } catch (_: Exception) {
                        // No camera on the back, or the camera service does not answer.
                        failed = true
                    }
                }, mainExecutor)
                previewView
            }
        )
        if (taking) CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        else if (cameraProvider != null) FloatingActionButton(
            onClick = {
                taking = true
                capture.takePicture(mainExecutor, object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        scope.launch {
                            val jpeg = withContext(Dispatchers.Default) { image.toSmallJpeg() }
                            taking = false
                            if (jpeg == null) failed = true else currentOnPhoto(jpeg)
                        }.invokeOnCompletion { image.close() }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        taking = false
                        failed = true
                    }
                })
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(AapsSpacing.xxLarge)
        ) {
            Icon(Icons.Filled.PhotoCamera, contentDescription = stringResource(UiStrings.meal_photo_take))
        }
    }
}

@Composable
private fun CameraMessage(text: String, modifier: Modifier, action: @Composable () -> Unit = {}) {
    Box(modifier = modifier.padding(AapsSpacing.xxLarge), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(AapsSpacing.large)) {
            Text(text = text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            action()
        }
    }
}

/**
 * The photo upright and at most [MAX_EDGE] pixels long, or null when there is not enough memory for it.
 *
 * It is drawn again from its pixels, so nothing the camera wrote beside them is in the result.
 */
private fun ImageProxy.toSmallJpeg(): ByteArray? =
    try {
        val full = toBitmap()
        val factor = MAX_EDGE.toFloat() / max(full.width, full.height)
        val small = if (factor < 1f) full.scale((full.width * factor).roundToInt(), (full.height * factor).roundToInt()) else full
        val turn = Matrix().apply { postRotate(imageInfo.rotationDegrees.toFloat()) }
        val upright = Bitmap.createBitmap(small, 0, 0, small.width, small.height, turn, true)
        ByteArrayOutputStream().also { upright.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }.toByteArray()
    } catch (_: OutOfMemoryError) {
        null
    }

/** Enough to tell foods and sizes apart. A larger photo is only slower to send. */
private const val MAX_EDGE = 1500
private const val JPEG_QUALITY = 85
