package com.agetech.malli.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agetech.malli.data.FamilyContact
import com.agetech.malli.ui.theme.MalliColors
import com.agetech.malli.ui.theme.MalliSubScreenHeader

/**
 * Pantalla "¿Dónde estoy? / Regresar a Casa":
 * - Lee la ubicación GPS más reciente disponible sin depender de servicios externos.
 * - Botón 1 toque para enviar ubicación exacta por WhatsApp o SMS al contacto principal.
 * - Botón 1 toque para abrir ruta guiada paso a paso hacia la dirección de casa.
 */
@Composable
fun LocationHelpScreen(
    fontBump: Float,
    homeAddress: String,
    primaryContact: FamilyContact?,
    onSpeak: (String) -> Unit,
    onBack: () -> Unit,
    onHelp: () -> Unit
) {
    val context = LocalContext.current
    val location = remember { readLastKnownLocation(context) }

    val mapsLink = if (location != null) {
        "https://maps.google.com/?q=${location.latitude},${location.longitude}"
    } else {
        null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MalliSubScreenHeader("📍 ¿Dónde estoy? y Regresar a Casa", fontBump, onBack, onHelp)

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, MalliColors.Border),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (location != null) {
                        "✅ Ubicación lista para enviar a tu familia"
                    } else {
                        "📍 Enciende la ubicación del teléfono si necesitas enviar tu punto exacto."
                    },
                    fontSize = (17f * fontBump).sp,
                    fontWeight = FontWeight.Bold,
                    color = MalliColors.Navy
                )
                Text(
                    text = "🏠 Tu casa guardada: $homeAddress",
                    fontSize = (16f * fontBump).sp,
                    color = MalliColors.Ink
                )

                Button(
                    onClick = {
                        val dest = homeAddress.trim()
                        if (dest.isBlank() || dest.startsWith("Mi Casa (configurar")) {
                            onSpeak("Pide a tu familia que guarde la dirección de tu casa en Ajustes de Familia.")
                        } else {
                            onSpeak("Abriendo el camino de regreso a tu casa.")
                            val navIntent = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("google.navigation:q=${Uri.encode(dest)}")
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            try {
                                context.startActivity(navIntent)
                            } catch (_: Exception) {
                                val fallback = Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://maps.google.com/?q=${Uri.encode(dest)}")
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(fallback)
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 62.dp)
                ) {
                    Text("🏠 Guíame de regreso a Casa", fontSize = (18f * fontBump).sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = {
                        val targetName = primaryContact?.name ?: "mi familia"
                        val msg = if (mapsLink != null) {
                            "Hola, estoy usando MALLI y te envío dónde estoy en este momento: $mapsLink"
                        } else {
                            "Hola, necesito ayuda para ubicarme. Por favor llámame."
                        }
                        onSpeak("Enviando tu ubicación a $targetName.")
                        shareLocationMessage(context, primaryContact?.phone, msg)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 62.dp)
                ) {
                    Text(
                        "📤 Enviar mi ubicación a ${primaryContact?.name ?: "mi familia"}",
                        fontSize = (17f * fontBump).sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@SuppressLint("MissingPermission")
private fun readLastKnownLocation(context: Context): Location? {
    return try {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        providers.mapNotNull { provider ->
            try {
                lm.getLastKnownLocation(provider)
            } catch (_: Exception) {
                null
            }
        }.maxByOrNull { it.time }
    } catch (_: Exception) {
        null
    }
}

private fun shareLocationMessage(context: Context, phone: String?, message: String) {
    val cleanPhone = phone?.replace(Regex("[^0-9+]"), "").orEmpty()
    val waIntent = if (cleanPhone.isNotBlank()) {
        Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$cleanPhone?text=${Uri.encode(message)}"))
    } else {
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
            setPackage("com.whatsapp")
        }
    }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    try {
        context.startActivity(waIntent)
    } catch (_: Exception) {
        val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$cleanPhone")).apply {
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(smsIntent)
        } catch (_: Exception) {
        }
    }
}
