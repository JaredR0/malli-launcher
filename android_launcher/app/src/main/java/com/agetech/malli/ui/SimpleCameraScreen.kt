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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.agetech.malli.ui.theme.MalliColors

/**
 * Cámara "Tomar Foto" a 1 sola pantalla (CERO desplazamiento):
 * - Controles rápidos en una sola fila arriba (Inicio, Luz, Voltear cámara, Zoom 1x/2x/3x).
 * - Visor grande flexible (weight(1f)) al centro.
 * - Botón gigante "📸 TOMAR FOTO" directamente debajo del visor, siempre visible al instante.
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

    val flashShort = when (flashMode) {
        ImageCapture.FLASH_MODE_ON -> "⚡ Sí"
        ImageCapture.FLASH_MODE_OFF -> "⚡ No"
        else -> "⚡ Auto"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Fila superior compacta: Inicio + Luz + Voltear + Zoom (todo en 1 fila para no empujar el botón)
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onBack,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.5.dp, MalliColors.Navy),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier.fillMaxHeight().heightIn(min = 44.dp)
            ) {
                Text("← Inicio", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
            }
            OutlinedButton(
                onClick = {
                    flashMode = when (flashMode) {
                        ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                        ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_OFF
                        else -> ImageCapture.FLASH_MODE_AUTO
                    }
                },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 44.dp)
            ) {
                Text(flashShort, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy, textAlign = TextAlign.Center)
            }
            OutlinedButton(
                onClick = { useFrontCamera = !useFrontCamera },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 44.dp)
            ) {
                Text(
                    if (useFrontCamera) "🔄 Yo" else "🔄 Voltear",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MalliColors.Navy,
                    textAlign = TextAlign.Center
                )
            }
            OutlinedButton(
                onClick = {
                    zoomRatio = when (zoomRatio) {
                        1f -> 2f
                        2f -> 3f
                        else -> 1f
                    }
                },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                modifier = Modifier.fillMaxHeight().heightIn(min = 44.dp)
            ) {
                Text("🔍 ${zoomRatio.toInt()}x", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
            }
        }

        // Visor de cámara adaptable (ocupa todo el espacio disponible)
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(16.dp)),
            factory = { ctx ->
                PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    previewViewRef = this
                }
            }
        )

        // Botón gigante "TOMAR FOTO" directamente debajo del visor (cero scroll)
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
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
                modifier = Modifier.weight(1.4f).fillMaxHeight().heightIn(min = 66.dp)
            ) {
                Text(
                    "📸 TOMAR FOTO",
                    fontSize = (19f * fontBump).sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }

            if (justSaved) {
                OutlinedButton(
                    onClick = onOpenPhotos,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, MalliColors.Navy),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier.weight(0.75f).fillMaxHeight().heightIn(min = 66.dp)
                ) {
                    Text(
                        "🖼️ Ver\nfotos",
                        fontSize = (14f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        color = MalliColors.Navy,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
