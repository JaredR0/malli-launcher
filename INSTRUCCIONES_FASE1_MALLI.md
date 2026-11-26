# ESPECIFICACIÓN MAESTRA Y AUDITORÍA INTEGRAL (v2.0) — FASE 1: LAUNCHER MALLI
**Proyecto:** `IA ADULTO MAYOR MALLI` (Enfoque **IEEE AgeTech** / **CONESCAPAN**)

> **⚠️ ACTUALIZACIÓN ACTIVA (ITERACIÓN v3.0 DEL PROTOTIPO HTML):**
> Los Pasos 1 y 2 base de este documento ya fueron ejecutados. Para la **siguiente iteración de mejoras en `launcher_html/`** (acceso único en 1 solo toque sin wizard, optimización 100% automática sin botón manual, cero jerga técnica como `"Python"`, activación manos libres `"Malli"` incluso en llamadas, aprendizaje de hábitos, Google Seguro, Bóveda de Contraseñas, Tienda verificada, Calendario, Lupa y Ubicación), **lee y ejecuta prioritariamente `INSTRUCCIONES_HTML_V3_MALLI.md`**.

> **INSTRUCCIÓN DIRECTA PARA EL PRÓXIMO MODELO DE IA / DESARROLLADOR:**
> Este documento es tu fuente única de verdad para programar la **Fase 1 de MALLI**. Fue elaborado tras auditar línea por línea todo el código existente y corregir vacíos críticos de la versión anterior de estas instrucciones.
>
> **Reglas estrictas de ejecución:**
> 1. Todo archivo debe crearse o editarse **exclusivamente** dentro de la carpeta `IA ADULTO MAYOR MALLI/`.
> 2. **Orden obligatorio:** Primero ejecuta el **Paso 1 (Backend e Integridad)** y el **Paso 2 (Prototipo Visual HTML completo en `launcher_html/`)**. **Detente y solicita validación visual del usuario antes de iniciar el Paso 3 (Migración a Android Nativo en `android_launcher/`)**.
> 3. **Cero dependencias externas de red (CDN):** Tanto el prototipo HTML como los módulos base deben funcionar **100% offline** (indispensable para consultorios sin señal, adultos mayores sin datos y demos en vivo en CONESCAPAN).

---

## 1. Visión del Sistema y Alcance Exacto de la Fase 1

**MALLI** es un ecosistema asistivo en 3 fases para personas mayores:
- **Fase 1 (Alcance de este documento):** Launcher Android ultra-simplificado que oculta la complejidad del sistema operativo, solicita acceso mediante una experiencia unificada y amable, protege contra anuncios falsos/phishing (Escudo DNS) y estafas en mensajes (WhatsApp, Messenger, SMS), ofrece **comandos rápidos de voz deterministas (Pre-IA)** para ajustes cotidianos (brillo, volumen, altavoz, videollamada, música en YouTube, llamadas, linterna, consulta de medicinas), integra un **módulo para doctores directo en el teléfono (Offline-First + opción QR abajo)** y optimiza el rendimiento para **teléfonos de gama baja**.
- **Fase 2 (Futura — dejar interfaces listas, NO programar LLM aún):** Asistente conversacional empático (estilo *"Her"*) con aprendizaje conversacional sobre Capa Nivel 2 y lectura estricta sobre Capa Nivel 1.
- **Fase 3 (Futura):** Hub central local (Raspberry Pi + Home Assistant) y sensores/actuadores IoT (ESP32).

---

## 2. Revisión de la Auditoría Previa: Qué Faltaba y Qué Contradicciones Se Corrigieron

Al auditar la primera versión de `INSTRUCCIONES_FASE1_MALLI.md` contra el código real del repositorio, se detectaron **8 omisiones y contradicciones técnicas graves** que habrían causado bloqueos al programar. Esta versión v2.0 las corrige de raíz:

1. **Contradicción criptográfica en recetas Offline-First (resuelta en Sección 5.1):** La auditoría v1 exigía verificar una firma `HMAC-SHA256` del servidor antes de mostrar cualquier medicina, pero también pedía que las recetas llenadas por el médico **sin internet en el teléfono** activaran recordatorios de inmediato. Si se usa HMAC simétrico con secreto de servidor, el teléfono sin internet no puede firmar (y poner el secreto maestro en el cliente rompe la seguridad). Se reemplaza por un **Modelo de Doble Sello (Sello Local de Sesión Médica + Contrafirma Asimétrica del Servidor)**.
2. **Condición de carrera (TOCTOU) en SQLite y falta de modo WAL (`medical_store.py`):** `save_doctor_record()` valida el código de 6 dígitos en una conexión y lo marca `used = 1` en otra conexión separada bajo `ThreadingHTTPServer`, permitiendo reutilizar un código de "un solo uso" en peticiones concurrentes.
3. **Bloqueo CORS real y vulnerabilidad DoS en `portal_medico/app.py`:** `PortalHandler` no implementa `do_OPTIONS` (cualquier `fetch` desde `launcher_html` en otro puerto o `file://` es bloqueado por el navegador) y ` _read_json()` lee `Content-Length` sin límite de tamaño ni *timeout* (riesgo de denegación de servicio por memoria agotada). Además, `portal_medico/static/app.js` (líneas 16–19) también tenía uso de `innerHTML` no reportado.
4. **Desconexión y bugs cruzados en el detector de estafas (`PhishingAnalyzer.kt` vs `launcher_html/app.js`):**
   - `app.js` no normaliza tildes (`"tu telefono tiene virus"` sin tilde evade el filtro).
   - `PhishingAnalyzer.kt` exige `http://`, `https://` o `www.` para evaluar `suspiciousTlds`; por ende, enlaces reales de smishing como `premio-gratis.top/clave` (incluso usados en el propio ejemplo de `app.js` línea 61) **no son detectados como enlaces en Kotlin**.
   - Faltaba cubrir la estafa #1 en Latinoamérica: **robo de cuenta de WhatsApp** (*"Te envié un código de 6 dígitos por error, pásamelo"*) y **suplantación de familiar** (*"Hola abuela, cambié de número, necesito una transferencia urgente"*).
5. **Falsos positivos por negación y falsos negativos clínicos graves en `triage_engine.py`:**
   - Decir *"Hoy **no** me duele el pecho"* dispara Nivel 3 (llamada al 911) por búsqueda ingenua de subcadenas.
   - Síntomas críticos geriátricos como **sobredosis accidental** (*"Me tomé dos veces la pastilla de la presión"*), **signos de ACV/derrame** (*"Se me durmió la cara / un brazo"*, *"No puedo hablar bien"*) o **hipoglucemia severa** caían en Nivel 0 (conversación normal).
6. **Bug crítico de visibilidad en emergencias (`launcher_html`):** El `brightnessOverlay` (`z-index: 60`) queda por encima de `view-sos` y `phoneToast` (`z-index: 55`). Si el adulto mayor bajó el brillo al 30%, en una emergencia SOS la pantalla y la Tarjeta ICE para paramédicos quedan oscuras.
7. **Limitación real de Android para activar el Altavoz (`"Ponlo en altavoz"`) y Videollamadas:** En Android 10–15, una app común no puede forzar el altavoz de una llamada celular en curso controlada por el marcador nativo del fabricante a menos que inicie la llamada con extras de `TelecomManager` o actúe como **`InCallService` / Marcador Simplificado (`ROLE_DIALER`)**. Esto ahora queda especificado con las APIs exactas.
8. **Bloqueo por "Ajustes Restringidos" en Android 13/14/15 y `MissingForegroundServiceTypeException` en Android 14+:** En instalaciones APK de fase piloto (*sideload*), Android 13+ bloquea `NotificationListenerService` hasta habilitar *"Permitir ajustes restringidos"*, y Android 14+ crashea cualquier `VpnService` en primer plano que no declare su `foregroundServiceType` apropiado en el `AndroidManifest.xml`.

---

## 3. Auditoría Detallada del Código Actual (Qué Corregir Exactamente)

### 3.1 En `launcher_html/` (`index.html`, `styles.css`, `app.js`)
- **[SEGURIDAD - XSS] `app.js` líneas 354–370 (`renderMessages`), 434–443 (`renderRecipes`), 538–542 (`startSosFlow`):** Eliminar toda interpolación directa en `innerHTML`. Crear helpers seguros de DOM (`el(tag, props, children)`) o sanitización estricta. No usar `onclick="..."` inline con datos dinámicos en `index.html` ni `app.js`; usar delegación de eventos (`addEventListener`).
- **[BUG UX/SEGURIDAD FÍSICA] `styles.css` línea 94 y `app.js` línea 535 (`startSosFlow`):** Al entrar a `view-sos` o abrir la Tarjeta ICE, forzar temporalmente el brillo visual al **100%** (restaurando el valor previo al salir) y asegurar que los modales de emergencia nunca queden oscurecidos por `brightnessOverlay`.
- **[BUG FUNCIONAL] `index.html` línea 350 (`btnCancelSosTop`):** Actualmente usa `data-nav="home"`, cancelando el temporizador en silencio sin feedback hablado ni registro en bitácora. Unificar su comportamiento con `btnCancelSos`.
- **[INTEGRIDAD] `app.js` líneas 497–532 (`buildDemoQrSvg`):** Reemplazar el pseudo-QR decorativo por un **generador QR real ISO/IEC 18004** en JS puro local (`launcher_html/qr_generator.js`, nivel de corrección L/M, versión automática capaz de codificar URLs de consulta o payloads cortos).
- **[DATOS] `index.html` líneas 283–305 (`localDoctorForm`):** Actualmente solo permite 1 medicamento por receta y guarda el horario como texto libre (`"08:00 y 20:00"`), incompatible con alarmas reales. Cambiar a lista dinámica de **1 o más medicamentos** con horarios estructurados `HH:MM` (`<input type="time">` o chips predefinidos `Mañana 08:00`, `Mediodía 13:00`, `Noche 20:00`), indicador `Crítico` y esquema unificado `agetech-fhir-lite-v2`.
- **[ACCESIBILIDAD] `styles.css`:** Varios textos secundarios (`0.74rem`–`0.83rem`, aprox. `12–13px`) son demasiado pequeños para adultos mayores con presbiacusia/presbicia. Subir el tamaño mínimo dentro de la pantalla del teléfono a `0.92rem–1rem` (`>= 15–16px` en textos auxiliares y `>= 20–24px` en controles principales) y verificar contraste mínimo **WCAG AAA (7:1)**.

### 3.2 En `portal_medico/` (`medical_store.py`, `triage_engine.py`, `app.py`, `static/app.js`)
- **[CONCURRENCIA E INTEGRIDAD] `medical_store.py` líneas 37–40 y 133–192:**
  - Activar `PRAGMA journal_mode=WAL;`, `PRAGMA foreign_keys=ON;` y `timeout=5.0` en `sqlite3.connect`.
  - En `save_doctor_record`, consumir el código de sesión de forma **atómica** en la misma transacción (`BEGIN IMMEDIATE`): actualizar `used = 1` solo si `used = 0`, `attempts < 3` y `expires_at > now`; si `rowcount == 0`, abortar y lanzar error.
- **[SEGURIDAD BACKEND] `app.py` líneas 26, 38–41, 55–116:**
  - Eliminar `"pilot-local-secret"` hardcodeado: cargar desde variable de entorno o generar en primer arranque un archivo local con permisos `0600` (`data/.secret_key` con `secrets.token_hex(32)`).
  - Limitar `Content-Length` a máximo `64 KB` (`65536` bytes), validar entero positivo y configurar `timeout` en sockets.
  - Implementar `do_OPTIONS` y cabeceras CORS restringidas a orígenes locales (`http://127.0.0.1:*`, `http://localhost:*`, `null` solo en modo desarrollo local explícito para pruebas de `launcher_html`), más cabeceras `X-Content-Type-Options: nosniff` y `Content-Security-Policy`.
  - Añadir ruta para servir opcionalmente el prototipo del launcher en `/launcher/` desde el mismo `app.py`, eliminando problemas de origen cruzado durante demos.
  - Añadir *rate limiting* en memoria/SQLite para `/api/doctor/record` y `/api/session` (bloqueo tras 3 códigos fallidos por sesión / 10 peticiones por minuto por IP).
- **[XSS] `portal_medico/static/app.js` líneas 16–19:** Reemplazar `innerHTML` por asignación segura con `textContent`.
- **[CLÍNICA / TRIAGE] `triage_engine.py` líneas 41–169:**
  - Añadir detector de negación contextual simple en español antes de disparar un keyword (ej. ventana de 3 palabras previas: `"no"`, `"nunca"`, `"sin"`, `"nada de"`, `"ya no"` -> no disparar Nivel 3, pasar a confirmación suave Nivel 0/1).
  - Agregar keywords críticos faltantes en **Nivel 3**: signos de ACV (*"se me durmio la cara"*, *"se me durmio el brazo"*, *"boca torcida"*, *"no puedo hablar bien"*), **sobredosis accidental** (*"tome doble pastilla"*, *"tome dos veces la medicina"*, *"me equivoque de pastilla"*), *hipoglucemia/desmayo*, *convulsión*, *caída con golpe en la cabeza*.

### 3.3 En `android_launcher/` (Archivos Kotlin y Manifest)
- **`SeniorLauncherScreen.kt`:** Actualmente está desactualizado respecto al diseño acordado (muestra *"Hablar con mi Asistente"* de Fase 2 y omite WhatsApp, Messenger, YouTube Música, SMS, Mi Doctor, indicadores de brillo/volumen/altavoz y barra inferior de Optimización + SOS). Debe rediseñarse en Etapa 1B para reflejar exactamente el prototipo HTML validado.
- **`DnsShieldVpnService.kt`:** Reemplazar el `TODO` por un motor DNS local funcional sin romper conectividad IPv4/IPv6 (detallado en Sección 4.2).
- **`PhishingAnalyzer.kt`:** Unificar reglas con la versión mejorada de JS (normalización NFD sin tildes, regex de dominios con o sin `http/www`, detección de robo de códigos de WhatsApp/OTP y suplantación de familiares).
- **`AndroidManifest.xml`:** Añadir permisos de Android 11–15, `<queries>`, receptores y tipos de servicio en primer plano (detallado en Sección 6.1).

---

## 4. Catálogo Completo de Features y Necesidades de la Fase 1

### 4.1 Etapa 1A — Funcionalidades que Debe Tener el Prototipo HTML Pulido (`launcher_html/`)

1. **Simplificación Total del Sistema Operativo (Cero Menús Confusos):**
   - Pantalla de inicio limpia con reloj/fecha legibles, batería clara, estado de red (`Wi-Fi en casa` vs `Sin internet — Modo local`), estado del Escudo DNS y medidores visibles de **Brillo, Volumen y Altavoz**.
   - Cuadrícula de iconos grandes con alto contraste: **Llamar / Videollamada**, **WhatsApp**, **Messenger**, **YouTube Música**, **Mensajes SMS** y **Mi Doctor**.
   - Botón fijo superior `← Volver al Inicio` en todas las sub-pantallas y botón contextual **`❓ ¿Para qué sirve esta pantalla?`** que lee en voz alta una explicación de 1 frase.
   - **Modo Familiar / Técnico protegido por PIN (ej. mantener presionado el logo 3 s + PIN `1234` configurable):** Oculta configuraciones delicadas al adulto mayor (editar contactos familiares, cambiar número de emergencias real vs. piloto, ajustar tamaño de letra Grande/Extra Grande, Modo Noche/Alto Contraste, velocidad de voz y exportar datos del piloto).

2. **Experiencia de "Acceso Único" Realista (Bienvenida + Asistente Guiado):**
   - Primera pantalla empática con el mensaje central: *"Necesito tu permiso una sola vez para ayudarte en todo lo que necesites"*.
   - Al aceptar, mostrar una simulación fiel de cómo se verá en Android real: una **barra de progreso simple (Paso 1 de 5 a 5 de 5)** guiada por voz (1. Pantalla principal MALLI, 2. Escudo anti-anuncios/DNS, 3. Filtro de mensajes sospechosos, 4. Llamadas y micrófono para ajustes por voz, 5. Brillo y alarmas exactas de medicina), con opción de salto rápido en el panel de demo.

3. **Comandos Rápidos por Voz del Launcher (Pre-IA, Deterministas y Offline):**
   - Funciona con `SpeechRecognition` del navegador + caja de texto + chips rápidos, y responde con voz pausada (`SpeechSynthesis`).
   - Comandos obligatorios que deben funcionar con variantes naturales (con/sin tildes):
     - **Brillo:** *"más brillo"*, *"sube el brillo"*, *"menos brillo"*, *"muy oscuro"*, *"me lastima la luz"*.
     - **Volumen:** *"más volumen"*, *"no escucho"*, *"sube el volumen"*, *"baja el volumen"*.
     - **Altavoz:** *"ponlo en altavoz"*, *"activa el altavoz"*, *"quita el altavoz"*.
     - **Videollamada directa:** *"pon videollamada"*, *"videollamada con María / Carlos / doctora"* (entra directo a videollamada con altavoz activado por defecto).
     - **Llamada por voz:** *"llama a María"*, *"llamar a mi hijo"*, *"llamar al doctor"*.
     - **Música directa en YouTube:** *"quiero poner música"*, *"pon música de [artista/género]"* (abre el reproductor limpio de YouTube Música sin anuncios y en altavoz).
     - **Linterna:** *"prende la linterna"*, *"apaga la luz"* (muestra indicador visual claro de linterna encendida/apagada para que no olvide apagarla y gastar batería).
     - **Consulta segura de receta (Solo lectura Nivel 1):** *"¿qué medicina me toca?"*, *"¿a qué hora tomo mi pastilla?"*.
     - **Lectura segura de mensajes:** *"lee mis mensajes"* (lee en voz alta mensajes de contactos conocidos y advierte cuántos mensajes sospechosos fueron bloqueados sin abrir enlaces).

4. **Escudo DNS + Filtrado Anti-Estafas en Mensajes y Llamadas:**
   - **Mensajes (WhatsApp, Messenger, SMS):** Clasificación en `SEGURO`, `SOSPECHOSO (Amarillo)` y `ESTAFA BLOQUEADA (Rojo)`. Desactiva clics en enlaces sospechosos, explica en lenguaje cotidiano el motivo exacto (*"Nadie de un banco ni de WhatsApp te pide códigos de 6 dígitos"*) y da 2 botones grandes: **`🗑️ Borrar seguro`** (con confirmación) y **`📞 Preguntar a mi familiar`**.
   - **Filtro de Llamadas Desconocidas / Spam Telefónico:** Botón en el panel de pruebas para simular una llamada entrante de número desconocido; la pantalla muestra alerta clara (*"⚠️ Número desconocido — Posible llamada de venta o estafa. Nunca des claves ni datos de tarjetas"*) con botones **`🔴 Rechazar llamada`** y **`📢 Contestar en altavoz`**.

5. **Módulo para Doctores Directo en el Teléfono (Offline-First + Opción QR Abajo):**
   - **Vía Principal (En mano del doctor durante consulta):**
     - Formulario ágil dentro del teléfono del adulto mayor para registrar datos del médico (nombre, colegiado), alergias/tipo de sangre, dieta, signos de alarma y **múltiples medicamentos** con dosis, horarios exactos (`HH:MM`) e indicador de criticidad.
     - Si el teléfono está **Sin Internet**, guarda localmente en formato estructurado con **Sello Local**, activa inmediatamente los recordatorios de medicinas y encola el registro en `sync_queue`.
     - Al detectar conexión (**Wi-Fi en casa**), sincroniza automáticamente contra `portal_medico/app.py` (`POST /api/sync/records`), recibe la contrafirma del servidor y actualiza la insignia a `Sincronizado y Firmado`.
   - **Vía Alternativa (Debajo del formulario del doctor):**
     - Mantener visible al pie del formulario el bloque: **"¿No puedes llenarlo aquí ahora? Presiona acá para el QR y llénalo tú mismo"**.
     - Al pulsarlo: si hay red, solicita sesión real a `/api/session`; si no hay red, genera un token de emparejamiento temporal y renderiza un **código QR estándar escaneable real** junto al código de 6 dígitos.

6. **Recordatorios Activos de Medicamentos + Adherencia:**
   - Al llegar la hora programada (o al pulsar *"Simular hora de medicina"* en el panel de demo), despliega alerta a pantalla completa con voz clara: nombre del medicamento, dosis e instrucción del médico.
   - Botones gigantes: **`✅ Ya me la tomé`** y **`⏰ Recordar en 10 min`**.
   - Si una medicina marcada como `critical: true` se pospone/omite 2 veces seguidas, ejecuta escalamiento **Nivel 2** (notificación automática al familiar de confianza).

7. **Alertas Preventivas de Cuidado Diario (Batería Baja + SOS + ICE):**
   - Simulador de batería crítica (`<= 15%`): aviso hablado amable para conectar el cargador y alerta preventiva al familiar si baja del `10%` para evitar que el adulto mayor quede incomunicado.
   - Pantalla SOS con cuenta regresiva hablada de 12 s, brillo forzado al 100%, Tarjeta ICE completa y **Modo Simulación Piloto** activo por defecto.

8. **Exportador de Telemetría Anónima para CONESCAPAN (IEEE):**
   - Botón en el Panel de Pruebas / Modo Familiar que descarga un archivo `.json` y `.csv` **100% anonimizado** (sin nombres, teléfonos ni textos privados) con: total de amenazas DNS/mensajes bloqueados, aciertos/fallos de comandos de voz, tiempos de completado de tareas, eventos de adherencia médica y métricas simuladas/reales de memoria.

---

### 4.2 Etapa 1B — Arquitectura Nativa Android (`android_launcher/`) *(Ejecutar tras aprobar Etapa 1A)*

1. **Estructura Gradle y Compilación:**
   - Kotlin `2.0+`, Jetpack Compose (Material 3 accesible), `minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`.
   - Habilitar `isMinifyEnabled = true` y `isShrinkResources = true` en `release` con reglas R8 para mantener el **APK `< 15 MB`**.
2. **Launcher `HOME` y Bloqueo de Complejidad (`MainLauncherActivity.kt`):**
   - Categorías `CATEGORY_HOME` + `CATEGORY_DEFAULT`. Interceptar botón `Back` en la raíz para no salir accidentalmente a otro launcher.
   - Lanzadores directos seguros con `Intent` hacia WhatsApp (`com.whatsapp`), Messenger (`com.facebook.orca`), YouTube (`com.google.android.youtube` con `Intent.ACTION_SEARCH` y query `"música " + término`) y degradación amigable (instalar/usar vista interna) si alguna app no está instalada.
3. **Altavoz Real, Llamadas y Videollamadas:**
   - Implementar llamadas salientes con `TelecomManager.placeCall(uri, extras)` incluyendo `TelecomManager.EXTRA_START_CALL_WITH_SPEAKERPHONE = true` cuando el usuario pida altavoz o videollamada.
   - Ofrecer rol opcional `RoleManager.ROLE_DIALER` + `InCallService` propio simplificado para garantizar al 100%: (a) botón gigante de **Altavoz** funcional en todas las versiones de Android, y (b) pantalla de advertencia en llamadas entrantes de números desconocidos.
   - Para videollamada directa por WhatsApp: consultar `ContactsContract.Data` buscando el MIME `vnd.android.cursor.item/vnd.com.whatsapp.video.call` del contacto familiar; si no está disponible, iniciar llamada normal en altavoz avisando por voz.
4. **Escudo DNS Local Real (`DnsShieldVpnService.kt`):**
   - Configurar interfaz TUN dual-stack (`10.8.0.2/32` con DNS `10.8.0.1` en IPv4 y `fd00::2/128` con DNS `fd00::1` en IPv6) enrutando **únicamente** las IPs de los servidores DNS virtuales (split-tunneling solo DNS, cero impacto en velocidad de video/llamadas).
   - Loop en `Dispatchers.IO` leyendo paquetes IP/UDP puerto 53:
     - Extraer `QNAME`. Si coincide con `allowlist`, reenviar. Si coincide con `blocklist` (estructura compacta en memoria `< 5 MB`, ej. lista de dominios ordenados con búsqueda binaria o trie compacto cargado desde `assets/blocklist_compact.txt`), construir respuesta DNS inmediata con `RCode = 3 (NXDOMAIN)` o `0.0.0.0` / `::` e incrementar contador.
     - Si está permitido, reenviar consulta mediante `DatagramSocket` protegido con **`protect(socket)`** (crítico para evitar bucle infinito de VPN) hacia DNS seguro (ej. `1.1.1.2` / `9.9.9.9` malware-blocking DNS) o cliente DoH ligero con timeout de `2500 ms`.
5. **Filtro Local de SMS, Notificaciones y Enlaces:**
   - `SmsScamReceiver` (`Telephony.Sms.Intents.SMS_RECEIVED_ACTION`).
   - `MessagingNotificationFilterService` (`NotificationListenerService`): inspecciona únicamente paquetes `com.whatsapp` y `com.facebook.orca` en memoria volátil, ejecuta `PhishingAnalyzer`, y si `RiskLevel == HIGH` lanza notificación prioritaria/alerta hablada de MALLI sin guardar jamás el texto de conversaciones legítimas en disco.
   - `LinkGuardActivity`: actividad puente opcional para inspeccionar enlaces externos antes de delegarlos al navegador.
6. **Persistencia Clínica Cifrada y Alarmas Exactas:**
   - `Room` + `net.zetetic:sqlcipher-android` (AES-256) con passphrase generada aleatoriamente y envuelta con `MasterKey` en **Android Keystore**.
   - `WorkManager` (`OneTimeWorkRequest` + `Constraints(requiredNetworkType = CONNECTED)`) con política `BackoffPolicy.EXPONENTIAL` para sincronizar recetas creadas offline.
   - `AlarmManager.setExactAndAllowWhileIdle()` + notificación `fullScreenIntent` de alta prioridad para recordatorios de medicinas.

---

## 5. Seguridad, Privacidad e Integridad de Datos (Contratos Técnicos)

### 5.1 Modelo de Doble Sello para Recetas Offline-First (`agetech-fhir-lite-v2`)
Para que las recetas guardadas **sin internet** sean seguras y verificables sin exponer secretos del servidor en el teléfono:

1. **Cuando el médico guarda en el teléfono (Online u Offline):**
   - Se genera un `record_uuid` (UUIDv4) y `created_at` (ISO-8601 UTC).
   - Se calcula `local_integrity_hash` (`SHA-256` canónico en el cliente; en Android firmado con clave privada del **Android Keystore** inaccesible para módulos externos).
   - El estado inicial es `"sync_status": "local_sealed"`. El sistema permite activar recordatorios locales verificando `local_integrity_hash`, mostrando la etiqueta transparente `"Guardado en consultorio (Pendiente de sincronizar)"`.
2. **Cuando el teléfono conecta a internet (o el médico usa el Portal Web con QR):**
   - El servidor valida el payload y añade `"server_signature"` (`HMAC-SHA256` en backend local o idealmente firma asimétrica **Ed25519 / ECDSA P-256** cuya clave pública reside en el cliente).
   - El estado pasa a `"sync_status": "server_verified"`.
3. **Regla inquebrantable de separación Capa Nivel 1 vs Nivel 2:**
   - La tabla `clinical_records_level1` rechaza cualquier escritura que no provenga del flujo autenticado del médico (`save_doctor_record` o `sync_doctor_record`).
   - Toda mención hablada de medicinas por parte del adulto mayor va exclusivamente a `personal_memory_level2` con `status = "pending_doctor_or_family_verification"`.

### 5.2 Esquema Canónico Unificado (`agetech-fhir-lite-v2`)
Tanto `launcher_html` como `portal_medico` y `android_launcher` **deben usar exactamente este JSON**:

```json
{
  "schema": "agetech-fhir-lite-v2",
  "record_uuid": "f47ac10b-58cc-4372-a567-0e02b2c3d479",
  "patient_id": "usr_001",
  "validation_origin": "in_device_doctor_form",
  "sync_status": "server_verified",
  "validated_by": {
    "doctor_name": "Dra. María López",
    "license_id": "MED-12345",
    "timestamp": "2026-11-26T18:00:00Z",
    "local_integrity_hash": "sha256:...",
    "server_signature": "hmac-sha256:..."
  },
  "medical_profile": {
    "blood_type": "O+",
    "conditions": ["Hipertensión arterial"],
    "allergies": ["Penicilina"],
    "diet_rules": ["Bajo en sodio"]
  },
  "medications": [
    {
      "med_id": "med_01",
      "name": "Losartán",
      "dose": "50 mg",
      "schedule_24h": ["08:00", "20:00"],
      "instructions": "Tomar después de comer",
      "critical": true
    }
  ],
  "emergency_triggers": ["Dolor de pecho", "Falta de aire", "Caída"]
}
```

### 5.3 Contratos de API del Backend (`portal_medico/app.py`)
- `POST /api/session` -> Crea código de 6 dígitos + `session_token` aleatorio para URL del QR (expira en 30 min, máx. 3 intentos fallidos).
- `POST /api/doctor/record` -> Guarda receta desde Portal Web usando `session_code` (transacción SQLite atómica).
- `POST /api/sync/records` -> Recibe lote de recetas creadas offline en el teléfono (`validation_origin = "in_device_doctor_form"`), verifica idempotencia por `record_uuid`, agrega `server_signature` y devuelve los registros firmados.
- `GET /api/record/<patient_id>` -> Requiere cabecera `X-Device-Token` (generada al emparejar en local) y verifica integridad antes de responder.
- `POST /api/triage` -> Evalúa texto/evento SOS con normalización de tildes, detección de negaciones y triggers ampliados.

---

## 6. Compatibilidad y Optimización para Teléfonos de Gama Baja

### 6.1 Matriz de Permisos y Cambios por Versión de Android (`minSdk 26` – `targetSdk 35`)
El modelo que programe `android_launcher` debe contemplar explícitamente:

| Versión Android | Requisito Técnico Obligatorio |
| :--- | :--- |
| **Android 8.0+ (API 26+)** | Canales de notificación (`NotificationChannel`) obligatorios para medicinas, SOS y alertas de estafa; inicio de VPN con `startForegroundService`. |
| **Android 10+ (API 29+)** | Restricción de inicio de Activities desde segundo plano: usar `fullScreenIntent` en notificaciones de alarma médica y emergencia SOS. |
| **Android 11+ (API 30+)** | Visibilidad de paquetes: declarar `<queries>` explícitos en `AndroidManifest.xml` para `com.whatsapp`, `com.facebook.orca`, `com.google.android.youtube` e intents `ACTION_DIAL` / `ACTION_TTS_SERVICE`. |
| **Android 12+ (API 31+)** | Declarar `android:exported="true/false"` en todos los componentes; usar `PendingIntent.FLAG_IMMUTABLE`; permiso `SCHEDULE_EXACT_ALARM` / `USE_EXACT_ALARM` para medicinas; usar `AudioManager.setCommunicationDevice()` en API 31+ con fallback a `setSpeakerphoneOn()` en API 26–30. |
| **Android 13+ (API 33+)** | Permiso en tiempo de ejecución `POST_NOTIFICATIONS`. En el Wizard de Acceso Único, incluir pantalla ilustrada explicando cómo activar **"Permitir ajustes restringidos"** en caso de instalación por APK directo (*sideload* en fase piloto). |
| **Android 14/15 (API 34–35)** | Declarar tipo de servicio en primer plano (`FOREGROUND_SERVICE_SYSTEM_EXEMPTED` / `FOREGROUND_SERVICE_SPECIAL_USE`) para `DnsShieldVpnService` y manejar insets *edge-to-edge* para que la barra de navegación del sistema no tape el botón SOS. |

### 6.2 Presupuesto de Rendimiento en Gama Baja (1–2 GB RAM / Android Go)
- **Cero falsos "Task Killers":** No usar bucles de `killBackgroundProcesses` (Android reinicia los servicios y drena la batería). En su lugar:
  1. Mantener el Launcher MALLI debajo de **`40 MB` de RAM** y **APK `< 15 MB`**.
  2. Desactivar transiciones pesadas, sombras dinámicas costosas, *blur* en tiempo real y `WebView` residentes.
  3. El botón **`⚡ Hacer más rápido`** debe: limpiar cachés temporales internas de MALLI, liberar referencias de memoria, verificar que el Escudo DNS esté activo (reduciendo carga de red/CPU de anuncios en el navegador) y ofrecer acceso guiado para silenciar apps ruidosas.
- **Pantallas pequeñas y densidad alta de fuente:** Probar diseño fluido desde `320px` de ancho (teléfonos compactos de 4.7"–5" o usuarios con escala de fuente del sistema al `130%–150%`) sin que ningún texto se corte ni se superpongan botones.

---

## 7. Aportes de Alto Impacto para CONESCAPAN / IEEE AgeTech

Estos elementos diferencian el proyecto frente a un jurado técnico y ético del IEEE:
1. **Arquitectura Clínica Offline-First con Doble Sello:** Adaptada a la realidad de clínicas y centros de salud públicos en Centroamérica donde la conectividad móvil dentro del consultorio suele ser nula.
2. **Interfaz Pre-IA Determinista de Latencia Cero:** Demuestra criterio de ingeniería al no depender de un LLM en la nube para subir el volumen, activar el altavoz o encender la linterna, garantizando disponibilidad offline y costo cero por comando operativo.
3. **Protección Contextualizada a Fraudes de Latinoamérica:** Detección específica de secuestro de WhatsApp por código de 6 dígitos, enlaces sin `http://`, premios falsos y suplantación de familiares, explicada sin jerga técnica.
4. **Instrumentación Científica Lista para Publicación (IEEE Paper):** Generación local de datos anónimos listos para cruzar con el cuestionario estándar **SUS (*System Usability Scale*)**, tasa de finalización de tareas (*Task Completion Rate*) y tiempo en tarea (*Time on Task*) comparando Android estándar vs. Launcher MALLI en adultos mayores.

---

## 8. Plan de Trabajo Ejecutable Paso a Paso (Instrucciones para el Modelo Programador)

### PASO 1: Endurecimiento e Integridad del Backend (`portal_medico/`)
1. Actualizar `portal_medico/medical_store.py`:
   - Migrar al esquema `agetech-fhir-lite-v2` soportando `record_uuid`, múltiples medicamentos con `schedule_24h` validado (`^\d{2}:\d{2}$`), `local_integrity_hash` y `server_signature`.
   - Habilitar SQLite `WAL`, límite de 3 intentos fallidos por `session_code` y consumo atómico en una sola transacción `BEGIN IMMEDIATE`.
   - Implementar método `sync_offline_records(records: List[Dict])` idempotente por `record_uuid`.
2. Actualizar `portal_medico/triage_engine.py`:
   - Implementar manejo de negaciones simples en español (`no`, `sin`, `ya no`, `nunca` antes del síntoma).
   - Añadir detección de ACV, sobredosis accidental y caída con golpe craneal en Nivel 3.
3. Actualizar `portal_medico/app.py` y `portal_medico/static/app.js`:
   - Secreto persistente autogenerado (eliminar literal por defecto), límite de `64 KB` en `Content-Length`, `do_OPTIONS` + cabeceras de seguridad, *rate limiting* por IP, endpoint `POST /api/sync/records` y servicio estático opcional de `/launcher` apuntando a `../launcher_html/`.
   - Eliminar el uso de `innerHTML` en `portal_medico/static/app.js`.
4. Ampliar `portal_medico/tests/test_core.py` con al menos **12 pruebas unitarias** (concurrencia/un solo uso de sesión, bloqueo al 3er intento fallido, negaciones en triage, sobredosis en Nivel 3, idempotencia de sincronización offline, rechazo de horario malformado, detección de alteración de dosis). Ejecutar `python3 -m unittest discover -s portal_medico/tests -v` hasta lograr **100% OK**.

### PASO 2: Pulido Integral del Prototipo HTML (`launcher_html/`)
1. Eliminar **todo** `innerHTML` inseguro y `onclick` inline en `launcher_html/app.js` e `index.html`.
2. Añadir `launcher_html/qr_generator.js` (generador QR real ISO/IEC 18004 autónomo sin red) y conectarlo al botón *"¿No puedes llenarlo aquí ahora? Presiona acá para el QR y llénalo tú mismo"*.
3. Actualizar el formulario del doctor en el teléfono para soportar **múltiples medicamentos**, horarios `HH:MM`, flag `Crítico`, esquema `agetech-fhir-lite-v2` con `SHA-256` local (`Web Crypto` con fallback JS puro para contexto `file://`) y sincronización real con `POST /api/sync/records` al activar Wi-Fi (con degradación limpia si el servidor Python no está levantado).
4. Implementar las vistas y funciones faltantes en `launcher_html/`:
   - Wizard visual de 5 pasos tras el botón de Acceso Único.
   - Modal/pantalla completa de **Recordatorio de Medicina** (`Ya me la tomé` / `Recordar en 10 min` + alerta Nivel 2 al omitir 2 veces medicina crítica).
   - **Modo Familiar con PIN** (edición de contactos, tamaño de texto Grande/Extra Grande, Modo Noche/Alto Contraste, velocidad de voz, modo simulación SOS).
   - **Filtro mejorado anti-estafas** (normalización sin tildes, enlaces sin `http`, fraude de código WhatsApp y suplantación de familiar) + **Simulador de llamada entrante desconocida**.
   - Nuevos comandos rápidos por voz (*"Llama a..."*, *"¿Qué medicina me toca?"*, *"Prende/apaga la linterna"*, *"Lee mis mensajes"*).
   - Brillo forzado al 100% en vista SOS/ICE + alerta preventiva de batería crítica (`<= 15%`) + botón **`❓ ¿Qué hace esta pantalla?`**.
   - Botón de **Exportar Telemetría Anónima (JSON / CSV)** para CONESCAPAN.
5. Verificar responsividad desde `320px` de ancho, contraste WCAG AAA y cero errores de consola. **Pausar aquí y presentar al usuario para revisión.**

### PASO 3: Compilación Nativa Android (`android_launcher/`) *(Solo tras visto bueno del usuario al Paso 2)*
1. Generar proyecto Gradle completo (`settings.gradle.kts`, `build.gradle.kts`, wrapper, catálogo de versiones, reglas R8).
2. Portar fielmente todas las pantallas y flujos validados del Paso 2 a Kotlin + Jetpack Compose (`SeniorLauncherScreen`, `WizardPermissionsScreen`, `DoctorFormScreen` con QR real ZXing/embebido, `MessagesProtectedScreen`, `MedicationAlarmActivity`, `SosIceActivity`, `FamilyPinDialog`).
3. Completar `DnsShieldVpnService.kt` (IPv4/IPv6 split-DNS, `protect(socket)`, bloqueo compacto en `< 5 MB` RAM, notificación foreground compatible con Android 14+).
4. Implementar `PhishingAnalyzer.kt` actualizado + `SmsScamReceiver` + `MessagingNotificationFilterService` + llamadas con altavoz vía `TelecomManager` / `InCallService` opcional + comandos de voz con `SpeechRecognizer` y `TextToSpeech`.
5. Implementar base de datos `Room + SQLCipher` con clave en `AndroidKeyStore`, `WorkManager` para sincronización offline y `AlarmManager` para recordatorios exactos.
6. Ejecutar pruebas unitarias JUnit (analizador de phishing, parser DNS, motor de triage, integridad de recetas) y verificar generación de APK ligero.

---

## 9. Criterios de Aceptación Finales de Fase 1 (Definition of Done)

- [ ] **Seguridad Web y Backend:** 0 usos de `innerHTML` con datos no escapados en todo el repositorio; límite de tamaño HTTP, CORS local, *rate limiting* y transacciones SQLite atómicas verificadas con `unittest` al 100%.
- [ ] **Integridad Clínica Offline/Online:** Receta multi-medicamento guardada sin internet genera sello local, activa recordatorios exactos y obtiene contrafirma del servidor automáticamente al volver a estar online sin duplicarse.
- [ ] **QR Real:** El código QR generado en la parte inferior del formulario del doctor es escaneable con la cámara de un teléfono real.
- [ ] **Detección Anti-Estafas:** Detecta estafas con y sin tildes, enlaces sin `http://`, intento de robo de código de WhatsApp y llamadas de desconocidos, sin bloquear mensajes legítimos de contactos familiares.
- [ ] **Triage Clínico Seguro:** Nunca receta; maneja negaciones simples (*"no me duele el pecho"* no llama al 911); detecta ACV y sobredosis accidental en Nivel 3; fuerza brillo al 100% en SOS/ICE y respeta el Modo Simulación por defecto.
- [ ] **Comandos de Voz Pre-IA:** Ajustan brillo, volumen, altavoz, linterna, llamadas, videollamadas, música en YouTube y lectura de próxima medicina sin requerir LLM ni internet.
- [ ] **Compatibilidad Gama Baja:** Diseño fluido desde `320px`, tipografía y contraste WCAG AAA, cero dependencias CDN y arquitectura Android preparada para `minSdk 26`–`targetSdk 35` con `< 40 MB` de RAM y `< 15 MB` de APK.
- [ ] **Datos para CONESCAPAN:** Exporta reporte anónimo en JSON/CSV listo para análisis estadístico de la fase piloto.
