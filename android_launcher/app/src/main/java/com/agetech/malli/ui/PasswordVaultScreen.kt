package com.agetech.malli.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agetech.malli.data.EncryptedVaultRepository
import com.agetech.malli.data.PasswordVaultItem
import com.agetech.malli.ui.theme.MalliColors
import com.agetech.malli.ui.theme.MalliSubScreenHeader
import java.util.UUID

/**
 * Bóveda de Contraseñas para Adultos Mayores:
 * - Protegida por su número secreto de 4 cifras (teclado gigante 0-9).
 * - Recuperación familiar con clave de familia sin perder las contraseñas ya guardadas.
 * - Muestra cada contraseña grande y separada con espacios para leerla sin esfuerzo + copiar en 1 toque.
 */
@Composable
fun PasswordVaultScreen(
    fontBump: Float,
    repo: EncryptedVaultRepository,
    onSpeak: (String) -> Unit,
    onBack: () -> Unit,
    onHelp: () -> Unit
) {
    val context = LocalContext.current
    var hasPin by remember { mutableStateOf(repo.hasSeniorVaultPin()) }
    var unlocked by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showRecovery by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var passwords by remember { mutableStateOf(repo.getPasswords()) }
    var revealedId by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MalliSubScreenHeader("🔑 Mis Contraseñas Guardadas", fontBump, onBack, onHelp)

        if (!unlocked) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MalliColors.Border),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (hasPin) {
                            "Escribe tu número secreto de 4 cifras para ver tus contraseñas:"
                        } else {
                            "Crea un número secreto de 4 cifras fácil de recordar para guardar tus contraseñas:"
                        },
                        fontSize = (17f * fontBump).sp,
                        fontWeight = FontWeight.Bold,
                        color = MalliColors.Navy
                    )

                    Text(
                        text = List(4) { idx -> if (idx < pinInput.length) "●" else "○" }.joinToString("   "),
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        color = MalliColors.Navy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MalliColors.ScreenBg, RoundedCornerShape(12.dp))
                            .padding(vertical = 14.dp)
                    )

                    if (errorMsg != null) {
                        Text(errorMsg!!, color = MalliColors.DangerInk, fontSize = (15f * fontBump).sp, fontWeight = FontWeight.SemiBold)
                    }

                    val pad = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                        listOf("Limpiar", "0", "Borrar")
                    )
                    pad.forEach { row ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { key ->
                                OutlinedButton(
                                    onClick = {
                                        errorMsg = null
                                        when (key) {
                                            "Limpiar" -> pinInput = ""
                                            "Borrar" -> if (pinInput.isNotEmpty()) pinInput = pinInput.dropLast(1)
                                            else -> {
                                                if (pinInput.length < 4) {
                                                    pinInput += key
                                                    if (pinInput.length == 4) {
                                                        if (!hasPin) {
                                                            repo.setSeniorVaultPin(pinInput)
                                                            hasPin = true
                                                            unlocked = true
                                                            pinInput = ""
                                                            onSpeak("Número secreto guardado. Ya puedes ver y guardar tus contraseñas.")
                                                        } else if (repo.verifySeniorVaultPin(pinInput)) {
                                                            unlocked = true
                                                            pinInput = ""
                                                            passwords = repo.getPasswords()
                                                            onSpeak("Bóveda abierta.")
                                                        } else {
                                                            errorMsg = "Ese número no coincide. Intenta de nuevo o pide ayuda a tu familia."
                                                            pinInput = ""
                                                            onSpeak("Ese número no coincide. Intenta otra vez.")
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 60.dp)
                                ) {
                                    Text(
                                        text = key,
                                        fontSize = if (key.length > 1) 14.sp else 24.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MalliColors.Navy
                                    )
                                }
                            }
                        }
                    }

                    if (hasPin) {
                        TextButton(
                            onClick = { showRecovery = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "Olvidé mi número secreto (Ayuda de mi familia)",
                                fontSize = (15f * fontBump).sp,
                                fontWeight = FontWeight.Bold,
                                color = MalliColors.Navy
                            )
                        }
                    }
                }
            }
        } else {
            Button(
                onClick = { showAddDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) {
                Text("+ Guardar nueva contraseña", fontSize = (17f * fontBump).sp, fontWeight = FontWeight.Bold)
            }

            if (passwords.isEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.5.dp, MalliColors.Border),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Todavía no has guardado contraseñas. Toca el botón verde arriba para guardar tu correo, banco o página favorita.",
                        fontSize = (16f * fontBump).sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                passwords.forEach { item ->
                    val isRevealed = revealedId == item.id
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.5.dp, MalliColors.Border),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(item.service, fontSize = (19f * fontBump).sp, fontWeight = FontWeight.Bold, color = MalliColors.Navy)
                            if (item.username.isNotBlank()) {
                                Text("Usuario: ${item.username}", fontSize = (15f * fontBump).sp, color = MalliColors.InkMuted)
                            }
                            Text(
                                text = if (isRevealed) item.password.toCharArray().joinToString(" ") else "• • • • • • • •",
                                fontSize = (21f * fontBump).sp,
                                fontWeight = FontWeight.Bold,
                                color = MalliColors.Ink,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MalliColors.ScreenBg, RoundedCornerShape(10.dp))
                                    .padding(12.dp)
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { revealedId = if (isRevealed) null else item.id },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 50.dp)
                                ) {
                                    Text(
                                        if (isRevealed) "🙈 Ocultar" else "👁️ Ver letras",
                                        fontWeight = FontWeight.Bold,
                                        color = MalliColors.Navy
                                    )
                                }
                                Button(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("clave", item.password))
                                        onSpeak("Contraseña de ${item.service} copiada. Ya puedes pegarla.")
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Navy),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 50.dp)
                                ) {
                                    Text("📋 Copiar", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRecovery) {
        var famPin by remember { mutableStateOf("") }
        var newSeniorPin by remember { mutableStateOf("") }
        var recError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showRecovery = false },
            title = { Text("Recuperación Familiar (Sin perder datos)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Un familiar puede escribir su clave familiar para crear un número secreto nuevo sin borrar las contraseñas ya guardadas.")
                    OutlinedTextField(value = famPin, onValueChange = { famPin = it }, label = { Text("Clave familiar (4 dígitos)") }, singleLine = true)
                    OutlinedTextField(value = newSeniorPin, onValueChange = { if (it.length <= 4) newSeniorPin = it.filter(Char::isDigit) }, label = { Text("Nuevo número secreto (4 dígitos)") }, singleLine = true)
                    if (recError != null) Text(recError!!, color = MalliColors.DangerInk)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newSeniorPin.length != 4) {
                            recError = "El nuevo número debe tener 4 cifras."
                        } else if (repo.resetSeniorVaultPinWithFamilyPin(famPin.trim(), newSeniorPin)) {
                            unlocked = true
                            passwords = repo.getPasswords()
                            showRecovery = false
                            onSpeak("Número secreto actualizado con ayuda de tu familia.")
                        } else {
                            recError = "La clave familiar no es correcta."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal)
                ) {
                    Text("Restablecer")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRecovery = false }) { Text("Cancelar") }
            }
        )
    }

    if (showAddDialog) {
        var svc by remember { mutableStateOf("") }
        var user by remember { mutableStateOf("") }
        var pass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Guardar nueva contraseña", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = svc, onValueChange = { svc = it }, label = { Text("¿De qué es? (ej. Correo, Banco)") }, singleLine = true)
                    OutlinedTextField(value = user, onValueChange = { user = it }, label = { Text("Usuario o correo") }, singleLine = true)
                    OutlinedTextField(value = pass, onValueChange = { pass = it }, label = { Text("Contraseña") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (svc.isNotBlank() && pass.isNotBlank()) {
                            repo.addPassword(PasswordVaultItem(UUID.randomUUID().toString(), svc.trim(), user.trim(), pass.trim()))
                            passwords = repo.getPasswords()
                            showAddDialog = false
                            onSpeak("Contraseña de $svc guardada con seguridad.")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MalliColors.Teal)
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancelar") }
            }
        )
    }
}
