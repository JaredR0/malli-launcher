# ESPECIFICACIÓN MAESTRA DEFINITIVA — MALLI 1.0 (ANDROID NATIVO APK)
**Proyecto:** `IA ADULTO MAYOR MALLI` (IEEE AgeTech / CONESCAPAN)
**Objetivo:** Construir la primera versión completa **MALLI 1.0** en Android nativo (`android_launcher/`), libre de conflictos y fiel al diseño validado en `launcher_html/`, lista para compilar y cargar en un teléfono Android real (incluyendo gama baja).

---

## 1. Arquitectura Real de Interacción con WhatsApp y Apps Externas (Regla Fundamental)

En Android real, **MALLI NO modifica ni altera internamente el APK de WhatsApp, Messenger, Facebook, Instagram ni YouTube** (hacerlo viola el *sandbox* de Android y provoca bloqueo de cuenta en WhatsApp). Esas aplicaciones permanecen originales e intactas.

Para simplificar la experiencia y proteger al adulto mayor sin tocar el código interno de esas apps, debes implementar la **Arquitectura de 3 Capas de MALLI**:

### Capa 1 — "Ventanas Puente Simplificadas" (100% Nativas de MALLI)
Antes de lanzar al usuario a una app compleja o del sistema, MALLI presenta su propia ventana limpia con la paleta institucional (`#1B365D` Navy, `#1D6352` Teal, `#F5F7FA` Porcelana, tarjetas blancas `#FFFFFF`):
- **Llamadas Telefónicas (`ROLE_DIALER` + `InCallService`):** MALLI se registra como la **App de Teléfono predeterminada**. Así, tanto la **agenda con fotos grandes**, como la **pantalla al recibir una llamada** (foto gigante + botón verde **`🟢 CONTESTAR (Toca aquí)`** de 1 solo toque, sin deslizar) y la **pantalla durante la llamada** (botones gigantes de **Altavoz**, **Subir Volumen** y **Colgar**) son **100% ventanas de MALLI**.
- **Puente de WhatsApp / Videollamadas:** Al tocar `💬 WhatsApp` o `📹 Videollamada` en MALLI, se abre primero una ventana simple de MALLI con las **fotos grandes de sus contactos frecuentes** (*"¿Con quién quieres hablar?"*) + vista rápida de mensajes recientes seguros y un botón `Abrir todo WhatsApp`. Al elegir a un familiar:
  - Para **mensaje directo:** lanza `Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$phoneE164"))` con `setPackage("com.whatsapp")`.
  - Para **videollamada directa:** consulta `ContactsContract.Data` buscando el MIME `vnd.android.cursor.item/vnd.com.whatsapp.video.call` del contacto y dispara el `Intent` directo (con *fallback* automático a llamada normal en altavoz si no tiene WhatsApp o no hay internet).
- **Puente de `🖼️ Ver Fotos` -> Compartir:** Galería nativa propia (`MediaStore.Images.Media`) con scroll vertical fluido, zoom de pellizco (`transformable` / `pointerInput` `detectTransformGestures`) y botón `📤 Compartir` que pregunta si desea enviar por **WhatsApp** o **Messenger**, muestra los contactos frecuentes en MALLI o dispara `Intent.ACTION_SEND` con `type = "image/*"` y `setPackage("com.whatsapp" | "com.facebook.orca")`.
- **Apps 100% Internas de MALLI:** `🔍 Buscar en Google` (`WebView` seguro con analizador previo), `🔑 Contraseñas` (bóveda cifrada con teclado numérico gigante), `📅 Calendario`, `📦 Aplicaciones` (catálogo curado que abre `market://details?id=...` solo para paquetes verificados), `🔎 Lupa con Luz` (CameraX) y `📍 ¿Dónde estoy?` (FusedLocation / LocationManager + envío por SMS/WhatsApp y ruta `google.navigation:q=...`).

### Capa 2 — "Capa Superpuesta por Arriba" (`SYSTEM_ALERT_WINDOW` + `AccessibilityService`)
Mientras el usuario está dentro de WhatsApp, Messenger, Facebook, Instagram o YouTube real:
1. **Píldora Flotante de Regreso y Ayuda (`MalliOverlayService` con `WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY`):**
   - Muestra en un borde seguro (arrastrable, sin tapar el teclado) un botón flotante limpio: **`🏠 Volver a MALLI`** + **`🎙️ Ayuda`**. Si el adulto mayor se pierde dentro de WhatsApp o YouTube, con 1 toque regresa a la pantalla principal de MALLI.
2. **Protector antes de Subir Historias / Estados (`MalliGuardianAccessibilityService`):**
   - Configurado en `res/xml/accessibility_service_config.xml` filtrando únicamente `com.whatsapp`, `com.facebook.katana`, `com.facebook.orca` y `com.instagram.android` (`typeWindowStateChanged` | `typeViewClicked`, **procesamiento 100% en memoria local, prohibido guardar textos de pantalla**).
   - Si detecta nodos/títulos de creación o envío de historia/estado público (`"Mi estado"`, `"Añadir a mi estado"`, `"Crear historia"`, `"Tu historia"`, `"Compartir ahora"` en contexto de historia), muestra **por arriba** un overlay de confirmación de MALLI:
     > *"✋ Espera un momento: esta foto la verán TODOS tus contactos y familiares. ¿Seguro que quieres subirla?"*
     - Botón verde grande **`❌ No, me equivoqué (Cancelar)`** -> ejecuta `performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)` y cierra el overlay.
     - Botón secundario **`✅ Sí, publicarla`** -> oculta el overlay por 30 segundos para permitirle publicar sin volver a interrumpir.

### Capa 3 — "Escudo Invisible por Debajo" (`VpnService` + `NotificationListenerService` + `NetworkCallback`)
- **Escudo DNS (`DnsShieldVpnService`):** Bloquea dominios de publicidad engañosa y phishing a nivel de red local sin *root*.
- **Filtro Anti-Estafas en Mensajes (`MessagingNotificationFilterService` + `SmsScamReceiver`):** Analiza en RAM notificaciones entrantes de WhatsApp, Messenger y SMS con `PhishingAnalyzer`; si detecta riesgo alto (ej. código de 6 dígitos de WhatsApp, premio falso, banco bloqueado), lanza alerta visual y hablada de MALLI **por arriba** advirtiendo del engaño.
- **Monitor Activo de Señal, Reconexión y Conexión a Wi-Fi en Otra Casa (`NetworkHealthMonitor` + `WifiConnectDialog`):**
  - Detecta apagado accidental de Wi-Fi, señal Wi-Fi muy débil (`RSSI < -78 dBm` -> *"Acércate a la cajita del internet"*) o Modo Avión, mostrando avisos explicativos humanos.
  - **Botón Superior Interactivo `📶 Wi-Fi: [Nombre]` (y comando de voz `"Malli conéctame al internet"`):** Permite conectar el teléfono al internet cuando el adulto mayor visita otra casa (ej. casa de un hijo o clínica) **sin exponer el menú completo de Configuración de Android ni requerir el PIN Familiar**. En Android 10+ (API 29+), al tocar este botón abre un diálogo limpio de MALLI que lanza **`Intent(Settings.Panel.ACTION_WIFI)`** (tarjeta flotante oficial del sistema que muestra *únicamente* la lista de redes Wi-Fi para ingresar la contraseña o escanear QR Wi-Fi sin poder tocar ni desconfigurar ningún otro ajuste del teléfono; en API 26–28 usa un selector limpio con `WifiManager` / `ACTION_WIFI_SETTINGS` supervisado).

---

## 2. Conflictos Técnicos Detectados y Cómo Debes Evitarlos al Programar

1. **CONFLICTO CRÍTICO DE GRADLE / MANIFEST EN EL CÓDIGO ACTUAL:**
   - En `android_launcher/app/src/main/AndroidManifest.xml` existe `package="com.agetech.asistente"`. En **Android Gradle Plugin (AGP) 8.x**, el atributo `package` en `AndroidManifest.xml` **causa error de compilación**.
   - **Solución:** Elimina `package="..."` de `AndroidManifest.xml` y decláralo como `namespace = "com.agetech.malli"` y `applicationId = "com.agetech.malli"` en `app/build.gradle.kts` (actualizando los paquetes Kotlin a `com.agetech.malli`).
2. **CONFLICTO CRÍTICO DEL VPN ACTUAL (DEJA AL TELÉFONO SIN INTERNET):**
   - El archivo `DnsShieldVpnService.kt` actual intercepta `10.8.0.1` pero tiene un `TODO` sin responder consultas UDP/53. Si se arranca así, rompe todo el internet del teléfono.
   - **Solución:** Implementa el bucle completo en `Dispatchers.IO` que lee paquetes IPv4+UDP/53 del `ParcelFileDescriptor` TUN, parsea el dominio DNS (`QNAME`), responde `NXDOMAIN` (`RCode = 3`) si está en `blocklist`, y si está permitido reenvía los bytes DNS por un `DatagramSocket` protegido con **`protect(socket)`** a `1.1.1.2:53` (Cloudflare Family/Malware Blocking) con *timeout* de `2500 ms`, devolviendo la respuesta IPv4/UDP construida al túnel TUN. **Regla Fail-Safe:** Si el hilo lector lanza excepción irrecuperable, cerrar `vpnInterface` para jamás dejar sin internet al usuario.
3. **CONFLICTO DE MICRÓFONO EN LLAMADAS Y DRENAJE DE BATERÍA ("DI MALLI"):**
   - En Android real, mantener `SpeechRecognizer` abierto 24/7 con pantalla apagada agota la batería y **choca con el micrófono durante llamadas telefónicas (`ERROR_BUSY`)**.
   - **Solución en 3 partes:**
     1. Durante una llamada telefónica en `MalliInCallActivity`: el botón gigante **`📢 ALTAVOZ`** controla directamente `InCallService.setAudioRoute(CallAudioState.ROUTE_SPEAKER)`. Además, añade opción automática por **sensor de proximidad**: si el usuario separa el teléfono de la oreja durante más de 2 segundos en llamada, puede ofrecer o activar altavoz fácilmente, y un botón táctil enorme **`🎙️ Pedir a Malli`** para dictar sin conflicto continuo.
     2. Fuera de llamadas: el escuchador de palabra clave (`"malli"`, `"malla"`, `"mayi"`) solo corre mientras la pantalla está activa y en primer plano, o al tocar el botón fijo inferior **`🎙️ Di "Malli"`** / la píldora flotante.
4. **CONFLICTO DE ANDROID 14+ CON `ForegroundService`:**
   - En `targetSdk = 34/35`, iniciar `VpnService` en primer plano sin declarar tipo lanza `MissingForegroundServiceTypeException`.
   - **Solución:** Declarar `<uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE" />` y en el `<service>` de VPN añadir `android:foregroundServiceType="specialUse"` con su `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" android:value="local_dns_protection" />`.
5. **CONFLICTO DE "PERMISO DE UNA SOLA VEZ" EN ANDROID REAL (ANDROID 13–15 SIDELOAD):**
   - Separar la configuración inicial en dos estados persistidos en `DataStore` / `SharedPreferences`:
     - **Estado 1 — Configuración Inicial por Familiar/Instalador (Solo al instalar el APK):** Pantalla limpia pensada para quien instala la app (hijo/nieto/equipo del piloto) con botones directos que abren los permisos del sistema (`ACTION_HOME_SETTINGS`, `RoleManager.ROLE_DIALER`, `ACTION_MANAGE_OVERLAY_PERMISSION`, `ACTION_NOTIFICATION_LISTENER_SETTINGS`, `ACTION_ACCESSIBILITY_SETTINGS`, `VpnService.prepare`, `ACTION_MANAGE_WRITE_SETTINGS` y permisos runtime de Teléfono/Contactos/Micrófono/SMS/Fotos/Ubicación/Notificaciones), incluyendo una nota breve de 2 líneas sobre *"Permitir ajustes restringidos"* en Android 13+.
     - **Estado 2 — Bienvenida Única del Adulto Mayor:** Una vez listo (o si se pulsa *"Continuar a modo prueba"*), el adulto mayor solo ve la pantalla cálida con **1 único botón**: **`✅ Sí, activar MALLI una sola vez`**. Se guarda `senior_onboarding_done = true` y **jamás vuelve a pedir nada**, ni siquiera tras reiniciar el teléfono (`BootCompletedReceiver`).

---

## 2B. Checklist de Vida Diaria (12 Funciones Esenciales para Cero Errores de Lógica en la Primera Versión)

Para evitar tener que reconectar el teléfono a la computadora por funciones cotidianas olvidadas, **todos estos elementos deben venir incluidos desde la primera compilación del APK**:

1. **Teclado Numérico Telefónico (`🔢 Marcar un número`):** Dentro de `CallsAndInCallScreen.kt`, además de las fotos de familiares, incluir un teclado gigante `0–9`, `*`, `#` para marcar a una farmacia, taxi, vecino o consulta de saldo (`*123#`), con botón `+ Guardar contacto` directo.
2. **"¿Cuál es mi propio número?" Visible:** Mostrar en la parte superior de `CallsAndInCallScreen.kt` (y responder por voz a *"Malli cuál es mi número"*) el número propio del teléfono del adulto mayor para cuando se lo pidan en una clínica o farmacia.
3. **Aviso Claro de Llamadas Perdidas:** Leer `CallLog.Calls` (tipo `MISSED_TYPE`) o registrar desde `MalliInCallService` las llamadas no contestadas y mostrar en Inicio/Llamadas una tarjeta grande: *"📞 [Nombre] te llamó — Toca aquí para devolverle la llamada"*.
4. **App Independiente `📷 Tomar Foto` (`SimpleCameraScreen.kt` — Separada de `🖼️ Ver Fotos`):**
   - **No mezclar la cámara dentro de la galería.** En la Página 1 de Inicio deben aparecer como dos aplicaciones separadas lado a lado: **`📷 Tomar Foto`** y **`🖼️ Ver Fotos`**.
   - Dentro de `SimpleCameraScreen.kt` (usando `CameraX` `Preview` + `ImageCapture`): incluir visor amplio y 4 controles en español cotidiano (sin tecnicismos): **`⚡ Luz (Flash): Automático / Encendido / Apagado`**, **`🔄 Cambiar cámara (Ver hacia adelante / Verme a mí)`**, **`🔍 Acercar imagen: Normal (1x) · Cerca (2x) · Muy cerca (3x)`** (`cameraControl.setZoomRatio`) y el disparador gigante **`📸 TOMAR FOTO AHORA`**, guardando en `MediaStore.Images.Media` y mostrando un botón rápido `🖼️ Ver la foto que acabo de tomar`.
5. **Acceso a "Mis Otras Aplicaciones" Instaladas:** En `VerifiedAppStoreScreen.kt`, listar con letra grande e ícono real las apps de usuario instaladas en el teléfono (`PackageManager.getInstalledApplications` filtrando paquetes del sistema y ocultando `com.android.settings`), para que pueda abrir la app real de su banco, iglesia o radio sin buscarla en la tienda cada vez.
6. **Datos Móviles + Wi-Fi de Otra Casa + App Independiente `🔊 Conectar tu Bocina o Audífonos` (CERO jerga "Bluetooth"):**
   - **Wi-Fi / Datos:** Al tocar el botón superior `📶 Wi-Fi: [Red]`, abrir `Settings.Panel.ACTION_INTERNET_CONNECTIVITY` para conectarse al Wi-Fi de otra casa o activar Datos Móviles en la calle sin entrar a Ajustes completos.
   - **App `🔊 Conectar tu Bocina o Audífonos` (`AudioSpeakerConnectScreen.kt` en Página 2 + comando `"Malli conecta mi bocina / audífonos"`):** **Prohibido usar la palabra técnica `"Bluetooth"` frente al adulto mayor.** La pantalla debe decir *"Enciende tu bocina o tus audífonos. MALLI los está buscando cerca de ti..."*, escanear/listar dispositivos filtrando exclusivamente clase de audio (`BluetoothClass.Device.Major.AUDIO_VIDEO` / `AudioManager.getDevices`, con permisos `BLUETOOTH_SCAN` y `BLUETOOTH_CONNECT` en Android 12+) sin mostrar direcciones MAC ni impresoras/TVs ajenas, permitiendo emparejar (`createBond`) o enrutar el audio con un único botón verde **`✅ Conectar aquí`**.
7. **Avisador / Temporizador de Cocina y Despertador Sonoro:** Dentro de `CalendarSimpleScreen.kt` (y por voz *"Malli avísame en 15 minutos"*), incluir temporizadores rápidos con alarma fuerte para recordar apagar la estufa, calentar comida o tomar una siesta.
8. **Calculadora Hablada por Voz:** En `VoiceCommandProcessor.kt`, resolver operaciones cotidianas de compras/mercado (*"Malli cuánto es 150 menos 38"* -> responde en voz alta y en pantalla).
9. **Recuperación Familiar del Número Secreto de Contraseñas:** En `PasswordVaultScreen.kt`, guardar una copia de la llave maestra envuelta con el PIN Familiar (*key-wrapping*), de modo que si al adulto mayor se le olvida su número de 4 cifras un mes después, un familiar pueda ayudarle a elegir uno nuevo **sin perder sus contraseñas guardadas**.
10. **Orientación Fija Vertical (`portrait`):** Declarar `android:screenOrientation="portrait"` en las actividades de MALLI para que la pantalla nunca gire horizontalmente por error cuando usa el teléfono acostado o inclinado.
11. **Tiempo de Pantalla Encendida Extendido (90 segundos):** Con permiso `WRITE_SETTINGS`, ajustar `Settings.System.SCREEN_OFF_TIMEOUT` a `90000` ms para que la pantalla no se le apague en 15 segundos mientras lee con calma.
12. **Bloqueo Total de Arrastre/Borrado de Íconos:** Los cuadros de Inicio nunca deben moverse ni ofrecer *"Desinstalar"* al mantenerlos presionados por accidente.

---

## 3. Estructura Completa del Proyecto `android_launcher/` a Generar

Debes dejar una estructura Android Studio **100% completa y lista para compilar** dentro de `/Users/jaredruiz/.gemini/antigravity/scratch/IA ADULTO MAYOR MALLI/android_launcher/` (eliminando los archivos viejos en `com/agetech/asistente` para no dejar clases duplicadas):

```text
android_launcher/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
├── gradle/
│   └── libs.versions.toml
├── .github/workflows/
│   └── release-apk-qr.yml           # Compila APK firmado, publica en GitHub Releases (/latest/download/malli-launcher.apk) y despliega página con QR
├── descarga_qr/
│   └── index.html                   # Página ligera para GitHub Pages con Código QR gigante de descarga directa del APK + pasos de instalación Android
├── README_INSTALACION_APK.md        # Guía de descarga por QR e instalación sin cables
└── app/
    ├── build.gradle.kts             # namespace = "com.agetech.malli", minSdk = 26, targetSdk = 34, Compose + Room + SQLCipher + CameraX + R8
    ├── proguard-rules.pro
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── assets/
        │   │   └── blocklist_compact.txt
        │   ├── res/
        │   │   ├── values/strings.xml
        │   │   ├── values/themes.xml
        │   │   └── xml/accessibility_service_config.xml
        │   └── java/com/agetech/malli/
        │       ├── MalliApp.kt
        │       ├── MainLauncherActivity.kt
        │       ├── data/
        │       │   ├── MedicalFhirModels.kt         # Esquema agetech-fhir-lite-v2 + verificación SHA-256 canónico
        │       │   ├── EncryptedVaultRepository.kt  # EncryptedSharedPreferences (AES256-GCM) para Contraseñas, Recetas, Hábitos y Calendario
        │       │   ├── HabitLearner.kt              # Motor proactivo local (llamadas frecuentes, días sin hablar, música, citas)
        │       │   └── PilotTelemetryExporter.kt    # Exportación JSON/CSV anónima vía Share/Downloads para CONESCAPAN
        │       ├── security/
        │       │   ├── DnsShieldVpnService.kt       # Túnel DNS UDP/53 funcional con protect(socket) y fail-safe
        │       │   ├── PhishingAnalyzer.kt          # Normalización NFD, links con/sin http, código 6 dígitos WhatsApp, suplantación
        │       │   ├── SafeWebScanner.kt            # Verificador previo de URLs para Google Seguro
        │       │   ├── MessagingNotificationFilterService.kt
        │       │   ├── SmsScamReceiver.kt
        │       │   └── MalliGuardianAccessibilityService.kt # Detector de Historias/Estados accidentales
        │       ├── system/
        │       │   ├── VoiceCommandProcessor.kt     # Wake-word "Malli/Malla" + comandos rápidos (altavoz, volumen, brillo, linterna, YouTube, Google, etc.)
        │       │   ├── NetworkHealthMonitor.kt      # Avisos activos humanos ("Acércate a la cajita del internet", recuperador Wi-Fi)
        │       │   ├── RingtoneGuardian.kt          # Evita silencio accidental (<20% de timbre) + AutoOptimizer silencioso
        │       │   ├── MalliInCallService.kt        # Servicio ROLE_DIALER para llamadas 1-toque sin deslizar y control real de Altavoz
        │       │   ├── MalliOverlayService.kt       # Píldora flotante "🏠 Volver a MALLI" sobre WhatsApp/YouTube + overlay de Historias
        │       │   ├── MedicationAlarmReceiver.kt   # Alarmas exactas de medicina + escalamiento Nivel 2 tras 2 omisiones críticas
        │       │   └── BootCompletedReceiver.kt
        │       └── ui/
        │           ├── theme/MalliTheme.kt          # Paleta institucional seria (#1B365D, #1D6352, #F5F7FA, #9E2226) + Alto Contraste + Modo Noche + Letra XL
        │           ├── SetupAndOnboardingScreen.kt  # Checklist técnico para familiar + Bienvenida de 1 solo toque para adulto mayor
        │           ├── HomeLauncherScreen.kt        # Página 1 (Llamar, WhatsApp, Tomar Foto, Ver Fotos, YouTube, Doctor) + Página 2 (Dónde estoy, Calendario, Google, Contraseñas, Apps, Bocina/Audífonos, Lupa, SMS, Messenger)
        │           ├── CallsAndInCallScreen.kt      # Agenda con foto grande, mi número, llamadas perdidas, teclado numérico y llamada 1-toque
        │           ├── SimpleCameraScreen.kt        # App independiente "Tomar Foto" (Luz/Flash, Acercar 1x/2x/3x, Cámara frontal/trasera)
        │           ├── PhotosGalleryScreen.kt       # Galería limpia MediaStore con scroll vertical, pinch-to-zoom y compartir a WhatsApp/Messenger
        │           ├── AudioSpeakerConnectScreen.kt # App "Conectar tu Bocina o Audífonos" (búsqueda automática filtrada sin decir "Bluetooth")
        │           ├── GoogleSafeBrowserScreen.kt   # Buscador + WebView seguro + captura guiada de contraseñas
        │           ├── PasswordVaultScreen.kt       # Teclado numérico gigante 0-9 + número secreto de 4 cifras del adulto mayor
        │           ├── VerifiedAppStoreScreen.kt    # Tienda curada segura + bloqueo de apps engañosas
        │           ├── CalendarSimpleScreen.kt      # Agenda Hoy/Mañana/Semana + lectura TTS
        │           ├── MagnifierScreen.kt           # Lupa con luz (CameraX + zoom slider + alto contraste + congelar)
        │           ├── LocationHelpScreen.kt        # ¿Dónde estoy? + enviar ubicación 1-toque + ruta a Mi Casa
        │           ├── DoctorModuleScreen.kt        # Formulario multi-medicamento offline-first + generador QR real ISO/IEC 18004
        │           ├── SosEmergencyScreen.kt        # Brillo forzado 100% + cuenta regresiva 12s + Ficha Médica de Emergencia
        │           └── FamilySettingsScreen.kt      # Ajustes protegidos con PIN 1234 + exportación de telemetría
        └── test/java/com/agetech/malli/
            └── CoreLogicTest.kt                     # Pruebas JUnit4 de PhishingAnalyzer, SafeWebScanner, VoiceCommandProcessor y SHA-256 FHIR
```

---

## 4. Reglas de Diseño Visual, Lenguaje y Rendimiento (Innegociables)

1. **Paleta Seria y Tipografía Confiable (`MalliTheme.kt`):**
   - Prohibido usar mosaicos de colores arcoíris chillones.
   - Fondo de pantalla `#F5F7FA`, tarjetas blancas `#FFFFFF` con borde fino `#D5DFEA` y medallones de ícono con fondo pastel suave, barra superior Azul Marino Pizarra `#1B365D`, acciones positivas Verde Bosque `#1D6352`, emergencias/bloqueos Carmesí `#9E2226`.
   - Pesos tipográficos equilibrados (`FontWeight.Medium`, `SemiBold`, `Bold`), interlineado amplio y filtro anti-temblor (`350 ms` *debounce* en clics de navegación).
2. **Cero Jerga Técnica Frente al Adulto Mayor:**
   - Prohibido mostrar en la interfaz del usuario términos como `"DNS"`, `"VPN"`, `"Offline"`, `"Servidor"`, `"Python"`, `"SHA-256"`, `"APK"`, `"ICE"` o `"RAM"`. Todo mensaje visual y hablado (`TextToSpeech` en español a velocidad `0.88f`) debe ser cálido, cotidiano y tranquilizador.
3. **Optimización Real para Teléfonos de Gama Baja (`minSdk = 26`):**
   - Cero animaciones pesadas infinitas, cero librerías gigantes innecesarias.
   - Usar `androidx.security:security-crypto` (`EncryptedSharedPreferences` con `MasterKey.KeyScheme.AES256_GCM` respaldado en `AndroidKeyStore`) para cifrar tanto la bóveda de contraseñas como las fichas médicas locales sin sobrecargar el tamaño del APK (`< 15 MB` con R8).
   - Para el código QR del módulo médico, reutilizar la lógica ligera ISO/IEC 18004 en Kotlin puro (Canvas de Compose) sin arrastrar SDKs pesados de cámara si no hacen falta.

---

## 5. Orden Exacto de Ejecución para el Modelo Programador (Neon en Alto)

1. **Limpieza inicial:** Elimina la carpeta vieja `android_launcher/app/src/main/java/com/agetech/asistente` para evitar colisión de paquetes y migra todo limpiamente a `com.agetech.malli`.
2. **Configuración de Build y CI:** Crea `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`, `app/build.gradle.kts`, `proguard-rules.pro` y `.github/workflows/build-apk.yml` (usando versiones estables probadas: AGP `8.5.2`, Kotlin `2.0.20`, Compose BOM `2024.09.00`, `compileSdk = 34`, `targetSdk = 34`, `minSdk = 26`).
3. **Capa de Datos y Seguridad (`data/` y `security/`):** Implementa `MedicalFhirModels.kt` (compatible con `portal_medico/app.py`), `EncryptedVaultRepository.kt`, `HabitLearner.kt`, `PilotTelemetryExporter.kt`, `PhishingAnalyzer.kt`, `SafeWebScanner.kt`, `DnsShieldVpnService.kt` (con reenvío UDP/53 real + `protect(socket)`), `MessagingNotificationFilterService.kt`, `SmsScamReceiver.kt` y `MalliGuardianAccessibilityService.kt`.
4. **Capa de Sistema (`system/`):** Implementa `VoiceCommandProcessor.kt`, `NetworkHealthMonitor.kt`, `RingtoneGuardian.kt`, `MalliInCallService.kt`, `MalliOverlayService.kt`, `MedicationAlarmReceiver.kt` y `BootCompletedReceiver.kt`.
5. **Interfaz Compose Completa (`ui/` y `MainLauncherActivity.kt`):** Implementa `MalliTheme.kt` y todas las pantallas conectadas con navegación instantánea sin animaciones pesadas y bordes seguros anti-palma.
6. **Manifiesto, Recursos y Pruebas:** Completa `AndroidManifest.xml` (con `<queries>`, servicios, receptores, `ROLE_DIALER`, `HOME`), `accessibility_service_config.xml`, `CoreLogicTest.kt` y `README_INSTALACION_APK.md` (explicando tanto cómo abrirlo y darle *Run* en Android Studio con el teléfono conectado por USB, como cómo descargar el APK compilado desde GitHub Actions o instalar JDK 17 + SDK por Homebrew).
7. **Verificación de Coherencia:** Revisa que todos los `import`, firmas de funciones, nombres de clases declarados en `AndroidManifest.xml` y referencias de recursos (`@string/...`, `@xml/...`, `@style/...`) coincidan exactamente sin un solo símbolo huérfano.

---

## 6. Distribución Sin Cables por Código QR (GitHub Actions + Releases + OTA)

El usuario instalará MALLI en teléfonos Android **escaneando un código QR sin conectar cables a la computadora**. Debes dejar implementado este flujo completo desde la raíz del repositorio:

1. **Workflow `.github/workflows/release-apk-qr.yml` (En la raíz del repositorio Git):**
   - Se dispara en `push` a `main` y en `workflow_dispatch` con `permissions: contents: write, pages: write, id-token: write`.
   - Configura Ubuntu + `actions/setup-java@v4` (Temurin JDK `17`) + `gradle/actions/setup-gradle@v4` (sin depender de `gradle-wrapper.jar` binario local: usa Gradle `8.7` directo en el action para compilar limpiamente `./android_launcher`).
   - Genera o usa una firma determinística consistente de pruebas piloto para producir un APK instalable con nombre exacto **`malli-launcher.apk`**.
   - Publica o actualiza el Release **`latest`** (`softprops/action-gh-release@v2` o `gh release upload --clobber`) para que la URL fija permanente sea siempre:
     `https://github.com/<OWNER>/<REPO>/releases/latest/download/malli-launcher.apk`
   - Despliega la carpeta `descarga_qr/` a **GitHub Pages** inyectando automáticamente `<OWNER>/<REPO>` para que muestre en pantalla un **Código QR estándar ISO/IEC 18004** (reutilizando `qr_generator.js`) apuntando directo a la descarga del `.apk`, además de un botón gigante **`⬇️ Descargar MALLI 1.0 para Android`**.
2. **Actualizador Sin Cables dentro de `FamilySettingsScreen.kt`:**
   - Añadir un botón **`🔄 Buscar actualización de MALLI`** que abra en el navegador/descargador la URL `releases/latest/download/malli-launcher.apk`, permitiendo actualizar teléfonos del piloto en segundos sin volver a conectarlos por cable jamás.
3. **Archivo `.gitignore` de Seguridad en la Raíz:**
   - Asegurar un `.gitignore` estricto que excluya `*.db`, `.secret_key`, tokens locales, `build/` y `.DS_Store` para que **jamás se suba ningún secreto ni dato de prueba a GitHub**.
