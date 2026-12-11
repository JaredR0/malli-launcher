package com.agetech.malli.ui

import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agetech.malli.ui.theme.MalliColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Galería "Fotos" limpia, profesional y práctica:
 * 1. Vista previa en cuadrícula (2 columnas) con desplazamiento vertical fluido.
 * 2. Al tocar cualquier foto, se abre a pantalla completa con zoom por pellizco,
 *    botones uniformes para Enviar, Borrar, Anterior y Siguiente.
 * 3. Borrado real compatible con Android 8 a Android 14+ (MediaStore.createDeleteRequest).
 */
@Composable
fun PhotosGalleryScreen(
    fontBump: Float,
    onSpeak: (String) -> Unit,
    onBack: () -> Unit,
    onHelp: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var photoUris by remember { mutableStateOf<List<Pair<Uri, String>>>(emptyList()) }
    var selectedIndex by remember { mutableStateOf<Int?>(null) }
    var sharingUri by remember { mutableStateOf<Uri?>(null) }
    var confirmDeleteUri by remember { mutableStateOf<Uri?>(null) }
    var pendingDeleteUriForOs by remember { mutableStateOf<Uri?>(null) }

    fun reloadPhotosAfterDelete(deletedUri: Uri?) {
        scope.launch {
            val updated = withContext(Dispatchers.IO) { queryRecentPhotos(context) }
            photoUris = updated
            if (deletedUri != null) {
                val cur = selectedIndex
                selectedIndex = when {
                    updated.isEmpty() -> null
                    cur == null -> null
                    cur >= updated.size -> updated.lastIndex
                    else -> cur
                }
                onSpeak("Foto eliminada.")
            }
        }
    }

    val deletePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        val uri = pendingDeleteUriForOs
        pendingDeleteUriForOs = null
        if (res.resultCode == Activity.RESULT_OK && uri != null) {
            // En Android 10 (RecoverableSecurityException) hay que reintentar el delete tras conceder permiso
            if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
                try {
                    context.contentResolver.delete(uri, null, null)
                } catch (_: Exception) {
                }
            }
            reloadPhotosAfterDelete(uri)
        }
    }

    fun requestDeletePhoto(uri: Uri) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, listOf(uri))
                pendingDeleteUriForOs = uri
                deletePermissionLauncher.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
                return
            }
            val deleted = context.contentResolver.delete(uri, null, null)
            if (deleted > 0) {
                reloadPhotosAfterDelete(uri)
            } else {
                onSpeak("No se pudo borrar esta foto.")
            }
        } catch (sec: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
                pendingDeleteUriForOs = uri
                deletePermissionLauncher.launch(
                    IntentSenderRequest.Builder(sec.userAction.actionIntent.intentSender).build()
                )
            } else {
                onSpeak("No se pudo borrar esta foto por permisos del teléfono.")
            }
        } catch (_: Exception) {
            onSpeak("No se pudo borrar esta foto.")
        }
    }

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
            onDelete = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    // Android 11+ ya muestra su propio diálogo de confirmación oficial
                    requestDeletePhoto(uri)
                } else {
                    confirmDeleteUri = uri
                }
            },
            onClose = { selectedIndex = null }
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onBack,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.2.dp, MalliColors.Navy),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = null, tint = MalliColors.Navy, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Inicio", fontSize = (14.5f * fontBump).sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy, maxLines = 1)
                }
                Text(
                    "Fotos",
                    fontSize = (20f * fontBump).sp,
                    fontWeight = FontWeight.Bold,
                    color = MalliColors.Navy,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }

            if (photoUris.isEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MalliColors.Border),
                    shape = RoundedCornerShape(16.dp),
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

    if (confirmDeleteUri != null) {
        AlertDialog(
            onDismissRequest = { confirmDeleteUri = null },
            title = { Text("¿Borrar esta foto?", fontWeight = FontWeight.Bold, color = MalliColors.Navy) },
            text = { Text("La foto se eliminará de tu teléfono.", fontSize = (15f * fontBump).sp) },
            confirmButton = {
                Button(
                    onClick = {
                        val u = confirmDeleteUri!!
                        confirmDeleteUri = null
                        requestDeletePhoto(u)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Crimson),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Text("Sí, borrar", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { confirmDeleteUri = null },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(44.dp)
                ) {
                    Text("Cancelar", fontWeight = FontWeight.Bold, color = MalliColors.Navy, maxLines = 1)
                }
            }
        )
    }

    if (sharingUri != null) {
        AlertDialog(
            onDismissRequest = { sharingUri = null },
            title = { Text("¿Enviar esta foto?", fontWeight = FontWeight.Bold, color = MalliColors.Navy) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            sharePhotoToApp(context, sharingUri!!, "com.whatsapp")
                            sharingUri = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Text("Enviar por WhatsApp", fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            sharePhotoToApp(context, sharingUri!!, "com.facebook.orca")
                            sharingUri = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Text("Enviar por Messenger", fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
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
        shape = RoundedCornerShape(14.dp),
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
    onDelete: () -> Unit,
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
        // Barra superior uniforme (Fotos | 1 / N)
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
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.height(44.dp)
            ) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Fotos", fontSize = (14.5f * fontBump).sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Text(
                "${index + 1} / $total",
                color = Color.White,
                fontSize = (15f * fontBump).sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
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

        // Acciones uniformes abajo: Enviar / Borrar + Anterior / Siguiente (todos idéntica altura y ancho)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0F172A))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onShare,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF254A7C)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).height(46.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Enviar", fontSize = (14.5f * fontBump).sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = onDelete,
                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Crimson),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).height(46.dp)
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Borrar", fontSize = (14.5f * fontBump).sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onPrev?.invoke() },
                    enabled = onPrev != null,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = if (onPrev != null) 0.7f else 0.25f)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).height(46.dp)
                ) {
                    Icon(
                        Icons.Rounded.ChevronLeft,
                        contentDescription = null,
                        tint = if (onPrev != null) Color.White else Color.White.copy(alpha = 0.35f),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        "Anterior",
                        color = if (onPrev != null) Color.White else Color.White.copy(alpha = 0.35f),
                        fontSize = (14.5f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = { onNext?.invoke() },
                    enabled = onNext != null,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = if (onNext != null) 0.7f else 0.25f)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).height(46.dp)
                ) {
                    Text(
                        "Siguiente",
                        color = if (onNext != null) Color.White else Color.White.copy(alpha = 0.35f),
                        fontSize = (14.5f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = if (onNext != null) Color.White else Color.White.copy(alpha = 0.35f),
                        modifier = Modifier.size(20.dp)
                    )
                }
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
