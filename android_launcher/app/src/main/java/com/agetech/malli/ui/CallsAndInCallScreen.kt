package com.agetech.malli.ui

import android.telecom.Call
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agetech.malli.data.FamilyContact
import com.agetech.malli.system.MalliInCallService
import com.agetech.malli.ui.theme.MalliColors
import com.agetech.malli.ui.theme.MalliSubScreenHeader

/**
 * Pantalla de Teléfono y Llamadas profesional (LazyWeb-inspired):
 * - Carga los contactos reales del teléfono automáticamente sin botones manuales extra.
 * - Usa los timbres nativos del teléfono (sin selector de timbres propios del launcher).
 * - Íconos vectoriales redondeados, llamadas directas en 1 toque y teclado numérico amplio.
 */
@Composable
fun CallsAndInCallScreen(
    fontBump: Float,
    myOwnNumber: String,
    contacts: List<FamilyContact>,
    liveCall: MalliInCallService.LiveCallState?,
    onSaveOwnPhoneNumber: (String) -> Unit,
    onPlacePhoneCall: (phone: String, name: String, withSpeaker: Boolean) -> Unit,
    onPlaceWhatsAppVideo: (contact: FamilyContact) -> Unit,
    onSaveNewContact: (name: String, phone: String) -> Unit,
    onVolumeUp: () -> Unit,
    onBack: () -> Unit,
    onHelp: () -> Unit
) {
    var showDialpad by remember { mutableStateOf(false) }
    var showEditOwnNumber by remember { mutableStateOf(false) }
    var dialNumber by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Interfaz gigante para llamada entrante o en curso (ROLE_DIALER)
        if (liveCall != null) {
            val matchedName = contacts.firstOrNull {
                liveCall.phoneNumber.endsWith(it.phone.takeLast(7)) && it.phone.length >= 7
            }?.name ?: liveCall.phoneNumber
            val isKnown = contacts.any {
                liveCall.phoneNumber.endsWith(it.phone.takeLast(7)) && it.phone.length >= 7
            }

            if (liveCall.state == Call.STATE_RINGING) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = if (isKnown) MalliColors.SafeBg else MalliColors.WarnBg),
                    border = BorderStroke(1.5.dp, if (isKnown) MalliColors.Teal else MalliColors.WarnBorder),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = if (isKnown) "LLAMADA DE TU CONTACTO" else "NÚMERO DESCONOCIDO",
                            fontSize = (15f * fontBump).sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isKnown) MalliColors.SafeInk else MalliColors.WarnInk
                        )
                        Surface(
                            color = if (isKnown) MalliColors.Teal else MalliColors.WarnInk,
                            shape = CircleShape,
                            modifier = Modifier.size(92.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    matchedName.firstOrNull()?.uppercase() ?: "?",
                                    fontSize = 38.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                        Text(
                            text = "Te llama $matchedName",
                            fontSize = (24f * fontBump).sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        if (!isKnown) {
                            Text(
                                "Ten cuidado: nunca des contraseñas ni códigos de 6 dígitos por llamada.",
                                fontSize = (15f * fontBump).sp,
                                textAlign = TextAlign.Center,
                                color = MalliColors.WarnInk
                            )
                        }
                        Button(
                            onClick = { MalliInCallService.answerIncomingCall(withSpeaker = true) },
                            colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 66.dp)
                        ) {
                            Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("CONTESTAR", fontSize = (20f * fontBump).sp, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { MalliInCallService.rejectOrHangUp() },
                            colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Crimson),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp)
                        ) {
                            Icon(Icons.Rounded.CallEnd, contentDescription = null, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("NO CONTESTAR", fontSize = (18f * fontBump).sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                return
            } else {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MalliColors.NavyDark),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("En llamada", color = Color.White.copy(alpha = 0.8f), fontSize = (16f * fontBump).sp)
                        Text(matchedName, color = Color.White, fontSize = (26f * fontBump).sp, fontWeight = FontWeight.Bold)
                        Button(
                            onClick = { MalliInCallService.setSpeakerphone(!liveCall.speakerOn) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (liveCall.speakerOn) MalliColors.Teal else Color(0xFF334155)
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 62.dp)
                        ) {
                            Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                if (liveCall.speakerOn) "ALTAVOZ ACTIVADO" else "PONER EN ALTAVOZ",
                                fontSize = (18f * fontBump).sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Button(
                            onClick = onVolumeUp,
                            colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        ) {
                            Text("Subir volumen", fontSize = (17f * fontBump).sp, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { MalliInCallService.rejectOrHangUp() },
                            colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Crimson),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 62.dp)
                        ) {
                            Icon(Icons.Rounded.CallEnd, contentDescription = null, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("COLGAR", fontSize = (19f * fontBump).sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                return
            }
        }

        // Vista normal de Teléfono + Contactos cargados automáticamente
        MalliSubScreenHeader("Teléfono", fontBump, onBack, onHelp)

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MalliColors.Border),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(color = MalliColors.BadgeCallsBg, shape = RoundedCornerShape(12.dp), modifier = Modifier.size(40.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Smartphone, contentDescription = null, tint = MalliColors.BadgeCallsFg, modifier = Modifier.size(22.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Mi número",
                        fontSize = (13f * fontBump).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MalliColors.InkMuted
                    )
                    Text(
                        text = myOwnNumber.ifBlank { "Toca Anotar para guardarlo" },
                        fontSize = (16.5f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        color = MalliColors.Navy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FilledTonalButton(
                    onClick = { showEditOwnNumber = true },
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFFEAF1F8)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, tint = MalliColors.Navy, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Anotar", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                }
            }
        }

        OutlinedButton(
            onClick = { showDialpad = !showDialpad },
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.2.dp, MalliColors.Navy),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) {
            Icon(Icons.Rounded.Dialpad, contentDescription = null, tint = MalliColors.Navy, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                if (showDialpad) "Ocultar teclado" else "Marcar un número",
                fontSize = (16f * fontBump).sp,
                fontWeight = FontWeight.Bold,
                color = MalliColors.Navy
            )
        }

        if (showDialpad) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MalliColors.Border),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = dialNumber.ifBlank { "Escribe el número" },
                        fontSize = (24f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        color = if (dialNumber.isBlank()) MalliColors.InkMuted else MalliColors.Ink,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MalliColors.ScreenBg, RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    )
                    val rows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                        listOf("*", "0", "Borrar")
                    )
                    rows.forEach { row ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { k ->
                                OutlinedButton(
                                    onClick = {
                                        if (k == "Borrar") {
                                            if (dialNumber.isNotEmpty()) dialNumber = dialNumber.dropLast(1)
                                        } else if (dialNumber.length < 15) {
                                            dialNumber += k
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, MalliColors.Border),
                                    modifier = Modifier.weight(1f).heightIn(min = 56.dp)
                                ) {
                                    Text(k, fontSize = if (k == "Borrar") 14.sp else 22.sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                                }
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (dialNumber.isNotBlank()) {
                                    onPlacePhoneCall(dialNumber, "Número $dialNumber", true)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 54.dp)
                        ) {
                            Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(19.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Llamar", fontSize = (16f * fontBump).sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                if (dialNumber.isNotBlank()) {
                                    onSaveNewContact("Teléfono $dialNumber", dialNumber)
                                    dialNumber = ""
                                    showDialpad = false
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MalliColors.Border),
                            modifier = Modifier.weight(1f).heightIn(min = 54.dp)
                        ) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = MalliColors.Navy, modifier = Modifier.size(19.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Guardar", fontSize = (15.5f * fontBump).sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                        }
                    }
                }
            }
        }

        // Contactos reales sincronizados automáticamente
        if (contacts.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MalliColors.Border),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Sin contactos guardados todavía",
                        fontSize = (16.5f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        color = MalliColors.Navy
                    )
                    Text(
                        "Usa el teclado de arriba para marcar o guardar tu primer contacto.",
                        fontSize = (14f * fontBump).sp,
                        color = MalliColors.InkMuted
                    )
                }
            }
        } else {
            contacts.forEach { c ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MalliColors.Border),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Surface(color = MalliColors.Navy, shape = CircleShape, modifier = Modifier.size(54.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        c.name.firstOrNull()?.uppercase() ?: "C",
                                        color = Color.White,
                                        fontSize = 23.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    c.name,
                                    fontSize = (18f * fontBump).sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    c.phone,
                                    fontSize = (14f * fontBump).sp,
                                    color = MalliColors.InkMuted
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onPlacePhoneCall(c.phone, c.name, false) },
                                colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 50.dp)
                            ) {
                                Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(19.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Llamar", fontSize = (15.5f * fontBump).sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { onPlaceWhatsAppVideo(c) },
                                border = BorderStroke(1.2.dp, MalliColors.Navy),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 50.dp)
                            ) {
                                Icon(Icons.Rounded.Videocam, contentDescription = null, tint = MalliColors.Navy, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Video", fontSize = (15.5f * fontBump).sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditOwnNumber) {
        var editedNumber by remember(myOwnNumber) { mutableStateOf(myOwnNumber) }
        AlertDialog(
            onDismissRequest = { showEditOwnNumber = false },
            title = { Text("Anotar mi número", fontWeight = FontWeight.Bold, color = MalliColors.Navy) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Anótalo una sola vez para tenerlo siempre a la vista:",
                        fontSize = 14.sp,
                        color = MalliColors.InkMuted
                    )
                    OutlinedTextField(
                        value = editedNumber,
                        onValueChange = { editedNumber = it },
                        label = { Text("Tu número de teléfono") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveOwnPhoneNumber(editedNumber.trim())
                        showEditOwnNumber = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal)
                ) {
                    Text("Guardar", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditOwnNumber = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}
