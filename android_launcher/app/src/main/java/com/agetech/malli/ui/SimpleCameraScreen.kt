package com.agetech.malli.ui

import android.content.ContentValues
import android.os.Build
import android.provider.MediaStore
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.agetech.malli.ui.theme.MalliColors
import com.agetech.malli.ui.theme.MalliSubScreenHeader

/**
 * App independiente "Tomar Foto" (separada de Ver Fotos).
 * Controles claros en español: Luz (Flash), Cambiar cámara (Verme a mí / Adelante),
 * Acercar imagen (1x / 2x / 3x) y disparador gigante que guarda directo en MediaStore.
 */
@Composable
fun SimpleCameraScreen(
    fontBump: Float,
    onPhotoSaved: () -> Unit,
    onOpenPhotos: () -> Unit,
    onBack: () -> Unit,
    onHelp: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_AUTO) }
    var useFrontCamera by remember { mutableStateOf(false) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var justSaved by remember { mutableStateOf(false) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    val imageCapture = remember { ImageCapture.Builder().setFlashMode(ImageCapture.FLASH_MODE_AUTO).build() }

    LaunchedEffect(flashMode) { imageCapture.flashMode = flashMode }
    LaunchedEffect(useFrontCamera, previewViewRef) {
        val pv = previewViewRef ?: return@LaunchedEffect
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(pv.surfaceProvider)
                }
                val selector = if (useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                provider.unbindAll()
                cameraRef = provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
                cameraRef?.cameraControl?.setZoomRatio(zoomRatio)
            } catch (_: Exception) {
            }
        }, ContextCompat.getMainExecutor(context))
    }
    LaunchedEffect(zoomRatio, cameraRef) {
        try {
            cameraRef?.cameraControl?.setZoomRatio(zoomRatio)
        } catch (_: Exception) {
        }
    }

    val flashLabel = when (flashMode) {
        ImageCapture.FLASH_MODE_ON -> "Encendido"
        ImageCapture.FLASH_MODE_OFF -> "Apagado"
        else -> "Automático"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MalliSubScreenHeader("📷 Tomar Foto", fontBump, onBack, onHelp)

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, MalliColors.Border),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .clip(RoundedCornerShape(14.dp)),
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            previewViewRef = this
                        }
                    }
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            flashMode = when (flashMode) {
                                ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                                ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_OFF
                                else -> ImageCapture.FLASH_MODE_AUTO
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                    ) {
                        Text("⚡ Luz: $flashLabel", fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                    }
                    OutlinedButton(
                        onClick = { useFrontCamera = !useFrontCamera },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                    ) {
                        Text(
                            if (useFrontCamera) "🔄 Verme a mí" else "🔄 Adelante",
                            fontWeight = FontWeight.Bold,
                            color = MalliColors.Navy
                        )
                    }
                }

                Text(
                    "🔍 Acercar imagen:",
                    fontSize = (15f * fontBump).sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1f to "Normal (1x)", 2f to "Cerca (2x)", 3f to "Muy cerca (3x)").forEach { (z, lbl) ->
                        val selected = zoomRatio == z
                        if (selected) {
                            Button(
                                onClick = { zoomRatio = z },
                                colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                contentPadding = PaddingValues(4.dp)
                            ) {
                                Text(lbl, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { zoomRatio = z },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                contentPadding = PaddingValues(4.dp)
                            ) {
                                Text(lbl, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MalliColors.Navy)
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        val name = "MALLI_${System.currentTimeMillis()}.jpg"
                        val values = ContentValues().apply {
                            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/MALLI")
                            }
                        }
                        val opts = ImageCapture.OutputFileOptions.Builder(
                            context.contentResolver,
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                            values
                        ).build()
                        imageCapture.takePicture(
                            opts,
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                    justSaved = true
                                    onPhotoSaved()
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    justSaved = false
                                }
                            }
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp)
                ) {
                    Text("📸 TOMAR FOTO AHORA", fontSize = (20f * fontBump).sp, fontWeight = FontWeight.Bold)
                }

                if (justSaved) {
                    OutlinedButton(
                        onClick = onOpenPhotos,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                    ) {
                        Text("🖼️ Ver la foto que acabo de tomar", fontSize = (16f * fontBump).sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                    }
                }
            }
        }
    }
}
