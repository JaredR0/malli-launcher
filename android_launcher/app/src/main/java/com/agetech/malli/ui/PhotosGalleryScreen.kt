package com.agetech.malli.ui

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.agetech.malli.ui.theme.MalliSubScreenHeader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Galería "Ver Fotos" limpia:
 * - Scroll vertical fluido (desliza hacia abajo para ver todas las fotos).
 * - Gesto natural de pellizco para agrandar/achicar (sin botón extra).
 * - Compartir por WhatsApp o Messenger directo (sin mezclar Historias aquí).
 */
@Composable
fun PhotosGalleryScreen(
    fontBump: Float,
    onBack: () -> Unit,
    onHelp: () -> Unit
) {
    val context = LocalContext.current
    var photoUris by remember { mutableStateOf<List<Pair<Uri, String>>>(emptyList()) }
    var sharingUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(Unit) {
        photoUris = withContext(Dispatchers.IO) { queryRecentPhotos(context) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MalliSubScreenHeader("🖼️ Ver Fotos de mi Familia", fontBump, onBack, onHelp)

        Surface(
            color = Color(0xFFEDF3FA),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Color(0xFFB6C8DE)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "🤏 Pellizca para hacer pequeña la foto o abre tus dedos para agrandarla.",
                    fontSize = (14f * fontBump).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MalliColors.Navy
                )
                Text(
                    "👇 Desliza hacia abajo para ver todas las demás fotos.",
                    fontSize = (14f * fontBump).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MalliColors.Navy
                )
            }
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
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(photoUris, key = { it.first.toString() }) { (uri, name) ->
                    PhotoFeedCard(
                        uri = uri,
                        title = name,
                        fontBump = fontBump,
                        onShare = { sharingUri = uri }
                    )
                }
            }
        }
    }

    if (sharingUri != null) {
        AlertDialog(
            onDismissRequest = { sharingUri = null },
            title = { Text("📤 ¿Enviar esta foto por WhatsApp o Messenger?", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Elige la aplicación para seleccionar a qué familiar enviársela:")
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
private fun PhotoFeedCard(
    uri: Uri,
    title: String,
    fontBump: Float,
    onShare: () -> Unit
) {
    val context = LocalContext.current
    var scale by remember { mutableFloatStateOf(1f) }
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, uri) {
        value = withContext(Dispatchers.IO) { decodeSampledBitmap(context, uri) }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, MalliColors.Border),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .pointerInput(Unit) {
                        detectTransformGestures { _, _, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 3f)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap!!.asImageBitmap(),
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(scaleX = scale, scaleY = scale)
                    )
                } else {
                    Text("Cargando foto...", color = MalliColors.InkMuted)
                }
            }
            Button(
                onClick = onShare,
                colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
            ) {
                Text("📤 Compartir esta foto", fontSize = (17f * fontBump).sp, fontWeight = FontWeight.Bold)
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
            while (cursor.moveToNext() && out.size < 30) {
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

private fun decodeSampledBitmap(context: Context, uri: Uri): android.graphics.Bitmap? {
    return try {
        val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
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
