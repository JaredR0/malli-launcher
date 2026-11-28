package com.agetech.malli.ui

import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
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
 * Lupa con Luz para leer frascos de medicinas, etiquetas y recibos con zoom 1x..4x y linterna integrada.
 */
@Composable
fun MagnifierScreen(
    fontBump: Float,
    onBack: () -> Unit,
    onHelp: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var zoom by remember { mutableFloatStateOf(2f) }
    var torchOn by remember { mutableStateOf(false) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    LaunchedEffect(previewViewRef) {
        val pv = previewViewRef ?: return@LaunchedEffect
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(pv.surfaceProvider) }
                provider.unbindAll()
                cameraRef = provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
                cameraRef?.cameraControl?.setZoomRatio(zoom)
            } catch (_: Exception) {
            }
        }, ContextCompat.getMainExecutor(context))
    }

    LaunchedEffect(zoom, cameraRef) {
        try {
            cameraRef?.cameraControl?.setZoomRatio(zoom)
        } catch (_: Exception) {
        }
    }

    LaunchedEffect(torchOn, cameraRef) {
        try {
            cameraRef?.cameraControl?.enableTorch(torchOn)
        } catch (_: Exception) {
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                cameraRef?.cameraControl?.enableTorch(false)
            } catch (_: Exception) {
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MalliSubScreenHeader("🔍 Lupa con Luz", fontBump, onBack, onHelp)

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, MalliColors.Border),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Acerca el teléfono a las letras pequeñas de tu medicina o recibo:",
                    fontSize = (15f * fontBump).sp,
                    color = MalliColors.InkMuted
                )
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(310.dp)
                        .clip(RoundedCornerShape(14.dp)),
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            previewViewRef = this
                        }
                    }
                )

                Text(
                    "Tamaño del aumento: ${"%.1f".format(zoom)}x",
                    fontSize = (17f * fontBump).sp,
                    fontWeight = FontWeight.Bold,
                    color = MalliColors.Navy
                )
                Slider(
                    value = zoom,
                    onValueChange = { zoom = it },
                    valueRange = 1f..4f,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = { torchOn = !torchOn },
                    colors = ButtonDefaults.buttonColors(containerColor = if (torchOn) MalliColors.Teal else MalliColors.Navy),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp)
                ) {
                    Text(
                        if (torchOn) "🔦 Apagar Luz de Lupa" else "🔦 Encender Luz para leer mejor",
                        fontSize = (17f * fontBump).sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
