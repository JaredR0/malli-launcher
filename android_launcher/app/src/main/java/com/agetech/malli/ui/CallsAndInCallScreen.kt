package com.agetech.malli.ui

import android.telecom.Call
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agetech.malli.data.FamilyContact
import com.agetech.malli.system.MalliInCallService
import com.agetech.malli.system.MalliRingtonePlayer
import com.agetech.malli.ui.theme.MalliColors
import com.agetech.malli.ui.theme.MalliSubScreenHeader

/**
 * Pantalla de Llamadas y Ventana de Llamada Entrante/Activa (1 toque sin deslizar + Altavoz real + Teclado numérico + 3 Timbres integrados).
 */
@Composable
fun CallsAndInCallScreen(
    fontBump: Float,
    myOwnNumber: String,
    contacts: List<FamilyContact>,
    liveCall: MalliInCallService.LiveCallState?,
    selectedRingtoneId: String,
    onSelectRingtone: (String) -> Unit,
    onPreviewRingtone: (String) -> Unit,
    onImportDeviceContacts: () -> Unit,
    onSaveOwnPhoneNumber: (String) -> Unit,
    onPlacePhoneCall: (phone: String, name: String, withSpeaker: Boolean) -> Unit,
    onPlaceWhatsAppVideo: (contact: FamilyContact) -> Unit,
    onSaveNewContact: (name: String, phone: String) -> Unit,
    onVolumeUp: () -> Unit,
    onBack: () -> Unit,
    onHelp: () -> Unit
) {
    var showDialpad by remember { mutableStateOf(false) }
    var showRingtonePicker by remember { mutableStateOf(false) }
    var showEditOwnNumber by remember { mutableStateOf(false) }
    var dialNumber by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Si hay llamada entrante o activa real (ROLE_DIALER), mostrar interfaz gigante sin deslizar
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
                    border = BorderStroke(2.dp, if (isKnown) MalliColors.Teal else MalliColors.WarnBorder),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = if (isKnown) "📞 LLAMADA DE TU FAMILIA" else "⚠️ NÚMERO DESCONOCIDO",
                            fontSize = (16f * fontBump).sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isKnown) MalliColors.SafeInk else MalliColors.WarnInk
                        )
                        Surface(
                            color = if (isKnown) MalliColors.Teal else MalliColors.WarnInk,
                            shape = CircleShape,
                            modifier = Modifier.size(96.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    matchedName.firstOrNull()?.uppercase() ?: "?",
                                    fontSize = 40.sp,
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
                            modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp)
                        ) {
                            Text("🟢 CONTESTAR (Toca aquí)", fontSize = (20f * fontBump).sp, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { MalliInCallService.rejectOrHangUp() },
                            colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Crimson),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp)
                        ) {
                            Text("🔴 NO CONTESTAR", fontSize = (18f * fontBump).sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                return
            } else {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MalliColors.NavyDark),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("📞 En llamada", color = Color.White.copy(alpha = 0.85f), fontSize = (16f * fontBump).sp)
                        Text(matchedName, color = Color.White, fontSize = (26f * fontBump).sp, fontWeight = FontWeight.Bold)
                        Button(
                            onClick = { MalliInCallService.setSpeakerphone(!liveCall.speakerOn) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (liveCall.speakerOn) MalliColors.Teal else Color(0xFF475569)
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
                        ) {
                            Text(
                                if (liveCall.speakerOn) "📢 ALTAVOZ: ACTIVADO" else "📢 PONER EN ALTAVOZ",
                                fontSize = (19f * fontBump).sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Button(
                            onClick = onVolumeUp,
                            colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp)
                        ) {
                            Text("🔊 Subir Volumen", fontSize = (18f * fontBump).sp, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { MalliInCallService.rejectOrHangUp() },
                            colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Crimson),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
                        ) {
                            Text("🔴 COLGAR LLAMADA", fontSize = (19f * fontBump).sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                return
            }
        }

        // Vista normal de agenda + Mi propio número + Teclado telefónico
        MalliSubScreenHeader("Llamar y Teléfono", fontBump, onBack, onHelp)

        Surface(
            color = Color(0xFFEDF3FA),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Color(0xFFB6C8DE)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "📱 Mi propio número",
                        fontSize = (13f * fontBump).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MalliColors.InkMuted
                    )
                    Text(
                        text = myOwnNumber.ifBlank { "No detectado por el chip (toca Anotar)" },
                        fontSize = (17f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        color = MalliColors.Navy
                    )
                }
                OutlinedButton(
                    onClick = { showEditOwnNumber = true },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("✏️ Anotar", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                }
            }
        }

        OutlinedButton(
            onClick = onImportDeviceContacts,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.5.dp, MalliColors.Teal),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) {
            Text(
                "📒 Cargar mis contactos del teléfono",
                fontSize = (15f * fontBump).sp,
                fontWeight = FontWeight.Bold,
                color = MalliColors.Teal,
                textAlign = TextAlign.Center
            )
        }

        OutlinedButton(
            onClick = { showDialpad = !showDialpad },
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.5.dp, MalliColors.Navy),
            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
        ) {
            Text(
                if (showDialpad) "Ocultar teclado numérico" else "🔢 Marcar un número nuevo (Teclado)",
                fontSize = (16f * fontBump).sp,
                fontWeight = FontWeight.Bold,
                color = MalliColors.Navy
            )
        }

        OutlinedButton(
            onClick = { showRingtonePicker = true },
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.5.dp, MalliColors.Teal),
            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
        ) {
            val activeTone = MalliRingtonePlayer.findOption(selectedRingtoneId)
            Text(
                "🔔 Timbre: ${activeTone.label.removePrefix("🔔 ").removePrefix("🎶 ").removePrefix("✨ ")}",
                fontSize = (15f * fontBump).sp,
                fontWeight = FontWeight.Bold,
                color = MalliColors.Teal
            )
        }

        if (showDialpad) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MalliColors.Border),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = dialNumber.ifBlank { "Escribe el número" },
                        fontSize = (24f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MalliColors.ScreenBg, RoundedCornerShape(10.dp))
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
                                    modifier = Modifier.weight(1f).heightIn(min = 58.dp)
                                ) {
                                    Text(k, fontSize = if (k == "Borrar") 15.sp else 22.sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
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
                            modifier = Modifier.weight(1f).heightIn(min = 56.dp)
                        ) {
                            Text("📞 Llamar", fontSize = (17f * fontBump).sp, fontWeight = FontWeight.Bold)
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
                            modifier = Modifier.weight(1f).heightIn(min = 56.dp)
                        ) {
                            Text("+ Guardar", fontSize = (16f * fontBump).sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                        }
                    }
                }
            }
        }

        // Contactos reales del teléfono y familiares
        if (contacts.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MalliColors.Border),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Aún no hay contactos cargados en MALLI",
                        fontSize = (17f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        color = MalliColors.Navy
                    )
                    Text(
                        "Toca el botón verde 'Cargar mis contactos del teléfono' de arriba para traer tu agenda real, o usa el teclado numérico para marcar.",
                        fontSize = (14f * fontBump).sp,
                        color = MalliColors.InkMuted
                    )
                }
            }
        } else {
            contacts.forEach { c ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.5.dp, MalliColors.Border),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Surface(color = MalliColors.Navy, shape = CircleShape, modifier = Modifier.size(62.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(c.name.firstOrNull()?.uppercase() ?: "F", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Column {
                                Text(c.name, fontSize = (19f * fontBump).sp, fontWeight = FontWeight.Bold)
                                Text("${c.role} · ${c.phone}", fontSize = (14f * fontBump).sp, color = MalliColors.InkMuted)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onPlacePhoneCall(c.phone, c.name, false) },
                                colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 54.dp)
                            ) {
                                Text("📞 Llamar", fontSize = (16f * fontBump).sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { onPlaceWhatsAppVideo(c) },
                                colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 54.dp)
                            ) {
                                Text("📹 Video", fontSize = (16f * fontBump).sp, fontWeight = FontWeight.Bold)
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
            title = { Text("📱 Anotar mi propio número", fontWeight = FontWeight.Bold, color = MalliColors.Navy) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Algunos chips no muestran el número automáticamente. Anótalo una sola vez para tenerlo siempre a la vista:",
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

    if (showRingtonePicker) {
        AlertDialog(
            onDismissRequest = {
                MalliRingtonePlayer.stop()
                showRingtonePicker = false
            },
            title = { Text("🔔 Elige el sonido del timbre", fontWeight = FontWeight.Bold, color = MalliColors.Navy) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Toca cualquier sonido para escucharlo y dejarlo elegido:",
                        fontSize = (15f * fontBump).sp
                    )
                    MalliRingtonePlayer.RINGTONE_OPTIONS.forEach { opt ->
                        val isSelected = selectedRingtoneId == opt.id
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) MalliColors.SafeBg else MalliColors.ScreenBg
                            ),
                            border = BorderStroke(
                                if (isSelected) 2.dp else 1.dp,
                                if (isSelected) MalliColors.Teal else MalliColors.Border
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    opt.label,
                                    fontSize = (16f * fontBump).sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MalliColors.Navy
                                )
                                Text(opt.description, fontSize = (13f * fontBump).sp, color = MalliColors.InkMuted)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onPreviewRingtone(opt.id) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("▶️ Escuchar", fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                                    }
                                    Button(
                                        onClick = {
                                            onSelectRingtone(opt.id)
                                            onPreviewRingtone(opt.id)
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isSelected) MalliColors.Teal else MalliColors.Navy
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(if (isSelected) "✅ Elegido" else "Usar este", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        MalliRingtonePlayer.stop()
                        showRingtonePicker = false
                    }
                ) {
                    Text("Listo", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}
