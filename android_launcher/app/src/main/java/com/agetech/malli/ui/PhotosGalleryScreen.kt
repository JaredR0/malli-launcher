package com.agetech.malli.ui

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agetech.malli.ui.theme.MalliColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Galería "Fotos" limpia y práctica:
 * 1. Vista previa en cuadrícula (2 columnas) con desplazamiento vertical 100% libre y fluido
 *    (sin avisos estorbosos ni gestos que traben el scroll).
 * 2. Al tocar cualquier foto, se abre a PANTALLA COMPLETA (sin recortes) donde sí se puede
 *    pellizcar para agrandar/mover, avanzar/retroceder entre fotos y compartir por WhatsApp o Messenger.
 */
@Composable
fun PhotosGalleryScreen(
    fontBump: Float,
    onBack: () -> Unit,
    onHelp: () -> Unit
) {
    val context = LocalContext.current
    var photoUris by remember { mutableStateOf<List<Pair<Uri, String>>>(emptyList()) }
    var selectedIndex by remember { mutableStateOf<Int?>(null) }
    var sharingUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(Unit) {
        photoUris = withContext(Dispatchers.IO) { queryRecentPhotos(context) }
    }

    val activeIdx = selectedIndex
    if (activeIdx != null && activeIdx in photoUris.indices) {
        BackHandler { selectedIndex = null }
        val (uri, name) = photoUris[activeIdx]
        FullscreenPhotoViewer(
            uri = uri,
            title = name,
            index = activeIdx,
            total = photoUris.size,
            fontBump = fontBump,
            onPrev = if (activeIdx > 0) ({ selectedIndex = activeIdx - 1 }) else null,
            onNext = if (activeIdx < photoUris.lastIndex) ({ selectedIndex = activeIdx + 1 }) else null,
            onShare = { sharingUri = uri },
            onClose = { selectedIndex = null }
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Barra compacta superior para aprovechar toda la pantalla en las fotos
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onBack,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.5.dp, MalliColors.Navy),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.heightIn(min = 46.dp)
                ) {
                    Text("← Inicio", fontSize = (15f * fontBump).sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                }
                Text(
                    "Fotos",
                    fontSize = (20f * fontBump).sp,
                    fontWeight = FontWeight.Bold,
                    color = MalliColors.Navy,
                    modifier = Modifier.weight(1f)
                )
            }

            if (photoUris.isEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.5.dp, MalliColors.Border),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Todavía no hay fotos disponibles aquí o falta activar el permiso de fotos.",
                        fontSize = (16f * fontBump).sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(photoUris, key = { _, item -> item.first.toString() }) { index, (uri, name) ->
                        PhotoThumbnailTile(
                            uri = uri,
                            title = name,
                            onClick = { selectedIndex = index }
                        )
                    }
                }
            }
        }
    }

    if (sharingUri != null) {
        AlertDialog(
            onDismissRequest = { sharingUri = null },
            title = { Text("📤 ¿Enviar esta foto?", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            sharePhotoToApp(context, sharingUri!!, "com.whatsapp")
                            sharingUri = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                    ) {
                        Text("💬 Enviar por WhatsApp", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            sharePhotoToApp(context, sharingUri!!, "com.facebook.orca")
                            sharingUri = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                    ) {
                        Text("✉️ Enviar por Messenger", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { sharingUri = null }) {
                    Text("Cancelar", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun PhotoThumbnailTile(
    uri: Uri,
    title: String,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, uri) {
        value = withContext(Dispatchers.IO) { decodeSampledBitmap(context, uri, targetPx = 420) }
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MalliColors.Border),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFE9EFF5)),
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(24.dp), color = MalliColors.Navy)
            }
        }
    }
}

@Composable
private fun FullscreenPhotoViewer(
    uri: Uri,
    title: String,
    index: Int,
    total: Int,
    fontBump: Float,
    onPrev: (() -> Unit)?,
    onNext: (() -> Unit)?,
    onShare: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var scale by remember(uri) { mutableFloatStateOf(1f) }
    var offsetX by remember(uri) { mutableFloatStateOf(0f) }
    var offsetY by remember(uri) { mutableFloatStateOf(0f) }

    val bitmap by produceState<Bitmap?>(initialValue = null, uri) {
        value = withContext(Dispatchers.IO) { decodeSampledBitmap(context, uri, targetPx = 1440) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Barra superior en pantalla completa
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MalliColors.Navy)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onClose,
                colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.heightIn(min = 44.dp)
            ) {
                Text("⬅️ Fotos", fontSize = (15f * fontBump).sp, fontWeight = FontWeight.Bold)
            }
            Text(
                "${index + 1} / $total",
                color = Color.White,
                fontSize = (15f * fontBump).sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = onShare,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF254A7C)),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.heightIn(min = 44.dp)
            ) {
                Text("📤 Enviar", fontSize = (15f * fontBump).sp, fontWeight = FontWeight.Bold)
            }
        }

        // Imagen completa con pellizco y arrastre suave
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(0.dp))
                .pointerInput(uri) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 4f)
                        scale = nextScale
                        if (nextScale > 1.02f) {
                            offsetX += pan.x
                            offsetY += pan.y
                        } else {
                            offsetX = 0f
                            offsetY = 0f
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offsetX,
                            translationY = offsetY
                        )
                )
            } else {
                CircularProgressIndicator(color = Color.White)
            }
        }

        // Botones grandes Anterior / Siguiente para pasar fotos sin dificultad
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0F172A))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = { onPrev?.invoke() },
                enabled = onPrev != null,
                border = BorderStroke(1.dp, Color.White.copy(alpha = if (onPrev != null) 0.7f else 0.25f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) {
                Text(
                    "◀ Anterior",
                    color = if (onPrev != null) Color.White else Color.White.copy(alpha = 0.35f),
                    fontSize = (15f * fontBump).sp,
                    fontWeight = FontWeight.Bold
                )
            }
            OutlinedButton(
                onClick = { onNext?.invoke() },
                enabled = onNext != null,
                border = BorderStroke(1.dp, Color.White.copy(alpha = if (onNext != null) 0.7f else 0.25f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) {
                Text(
                    "Siguiente ▶",
                    color = if (onNext != null) Color.White else Color.White.copy(alpha = 0.35f),
                    fontSize = (15f * fontBump).sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

private fun queryRecentPhotos(context: Context): List<Pair<Uri, String>> {
    val out = mutableListOf<Pair<Uri, String>>()
    val projection = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME)
    try {
        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            "${MediaStore.Images.Media.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            while (cursor.moveToNext() && out.size < 80) {
                val id = cursor.getLong(idCol)
                val name = cursor.getString(nameCol) ?: "Foto"
                val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                out.add(uri to name)
            }
        }
    } catch (_: Exception) {
    }
    return out
}

private fun decodeSampledBitmap(context: Context, uri: Uri, targetPx: Int): Bitmap? {
    return try {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
        val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
        var sample = 1
        while (maxDim / sample > targetPx * 2) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
    } catch (_: Exception) {
        null
    }
}

private fun sharePhotoToApp(context: Context, uri: Uri, targetPkg: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/*"
        putExtra(Intent.EXTRA_STREAM, uri)
        setPackage(targetPkg)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        val fallback = Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(fallback, "Enviar foto"))
    }
}
