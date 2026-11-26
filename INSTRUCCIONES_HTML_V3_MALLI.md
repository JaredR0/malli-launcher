# INSTRUCCIONES DE IMPLEMENTACIÓN (ITERACIÓN v3.0) — LAUNCHER MALLI EN HTML
**Proyecto:** `IA ADULTO MAYOR MALLI` (IEEE AgeTech / CONESCAPAN)
**Ámbito de ejecución actual:** Pulido y expansión funcional del prototipo interactivo en `launcher_html/` para pruebas de usuario antes de pasar a Android nativo.

> **ORDEN DIRECTA PARA EL MODELO PROGRAMADOR:**
> 1. Trabaja **únicamente** dentro de `/Users/jaredruiz/.gemini/antigravity/scratch/IA ADULTO MAYOR MALLI/launcher_html/` (y si necesitas un endpoint auxiliar opcional en `portal_medico/app.py`, mantenlo 100% retrocompatible con las 14 pruebas unitarias existentes).
> 2. **NO migres todavía a Kotlin/Android (`android_launcher/`).** El objetivo de esta iteración es dejar el simulador HTML redondo para seguir testeando la experiencia completa con usuarios.
> 3. Mantén las garantías técnicas ya logradas en v2.0: **cero `innerHTML` con datos dinámicos (libre de XSS)**, **cero `onclick` inline**, **100% funcional offline (sin CDNs)**, compatibilidad con el esquema médico `agetech-fhir-lite-v2` y generador QR real ISO/IEC 18004 (`qr_generator.js`).

---

## 1. Correcciones Directas de UX Solicitadas tras Pruebas en v2.0

El modelo debe aplicar de inmediato estos **4 cambios estructurales** sobre el prototipo actual (`launcher_html/index.html`, `styles.css`, `app.js`):

### 1.1 Acceso Único Real (1 Solo Toque, Persistente, Cero Pasos Repetitivos)
- **Problema actual:** Al tocar `"Sí, dar acceso a MALLI"`, se abre `view-wizard` con 5 pasos técnicos seguidos y, además, al recargar la página vuelve a pedir permiso porque `permissionsGranted` no se persiste.
- **Cambio obligatorio:**
  - **Eliminar `view-wizard` del flujo del adulto mayor.**
  - En `view-onboarding`, dejar **una única pantalla cálida y simple** con un solo botón gigante: **`✅ Sí, activar MALLI una sola vez`**.
  - Al tocarlo, conceder todos los permisos internos del launcher en un solo acto, guardar `malli_onboarding_done_v3 = "true"` en `localStorage` y entrar directo a `view-home`.
  - En visitas posteriores (al recargar o abrir de nuevo), **nunca volver a mostrar la pantalla de permisos**; entrar directo al inicio (manteniendo únicamente en el panel lateral externo de pruebas el botón `"🔄 Reiniciar bienvenida (Demo)"` para demostraciones).
  - *(Nota de arquitectura para futura Etapa Android: los permisos técnicos del sistema los deja listos el familiar/instalador una sola vez al instalar la app; el adulto mayor jamás vuelve a ver cuadros de diálogo).*

### 1.2 Eliminar el Botón `"⚡ Más rápido"` y Hacer la Optimización 100% Automática
- **Problema actual:** El dock inferior muestra el botón `⚡ Más rápido` y existe la pantalla `view-optimizer`. Las personas mayores no deben preocuparse por limpiar memoria ni mantener el teléfono rápido.
- **Cambio obligatorio:**
  - **Eliminar** el botón `⚡ Más rápido` (`dock-speed`) del `bottomDock` y **eliminar** `view-optimizer` como pantalla manual del usuario.
  - Implementar un motor **`AutoOptimizer` silencioso en segundo plano** que se ejecute automáticamente al iniciar MALLI, al cerrar subpantallas y periódicamente (cada 60 s en simulación), liberando caché temporal, desactivando animaciones pesadas y bloqueando scripts publicitarios sin mostrar alertas ni botones manuales al adulto mayor (solo se registra silenciosamente en la bitácora técnica externa para métricas de CONESCAPAN).
  - Rediseñar el `bottomDock` fijo para que contenga únicamente **2 controles esenciales y siempre disponibles en toda la app**:
    1. **`🎙️ Hablar ("Di Malli")`** (también indica visualmente si la escucha manos libres está activa).
    2. **`🆘 AYUDA (SOS)`**.

### 1.3 Prohibición Absoluta de Jerga Técnica dentro de la Pantalla del Teléfono
- **Problema actual:** En `app.js` (ej. toasts de sincronización y etiquetas) aparecen términos como `"servidor Python"`, `"modo demo local"`, `"Escudo DNS"`, `"Sello local (Offline)"`, `"Sincronizado"`, `"Android 13–15"`, `"APK"`, `"ICE"`, `"RAM"`, `"MB"`. Las personas mayores no entienden esos términos y les generan ansiedad o desconfianza.
- **Regla estricta de lenguaje humano en `#phoneScreen` y en `speak()`:**
  - Queda **terminantemente prohibido** mostrar o pronunciar términos técnicos dentro del teléfono. Usar siempre estas equivalencias naturales:

| Prohibido mostrar al adulto mayor | Texto humano obligatorio en pantalla y voz |
| :--- | :--- |
| `"Wi-Fi conectado: ... (modo demo local sin servidor Python)"` | `"✅ Ya estás conectado en casa. Tus recetas quedaron bien guardadas."` |
| `"Sello local (Offline)"` / `"Sin red"` | `"Guardada en tu teléfono"` |
| `"Sincronizado y Firmado"` / `"server_verified"` | `"Respaldada y segura"` |
| `"Bloqueado por Escudo DNS"` / `"NXDOMAIN"` | `"MALLI bloqueó un anuncio engañoso para cuidarte"` |
| `"Tarjeta ICE"` | `"Ficha Médica de Emergencia"` |
| `"Modo Simulación Piloto"` (en texto principal) | Mostrar un indicador pequeño discreto arriba o en el panel lateral; al usuario hablarle con naturalidad. |

*(Toda telemetría técnica como `SHA-256`, `POST /api/sync/records`, `RAM`, `NXDOMAIN` o `ISO/IEC 18004` va **exclusivamente** a `#techLog` en el panel lateral derecho para los evaluadores del IEEE).*

### 1.4 Activación por Voz Manos Libres (`"Malli"` / `"Malla"`) en Cualquier Pantalla — Incluso en Llamada
- **Problema actual:** Para hablarle a MALLI hay que volver al inicio y abrir manualmente el modal de micrófono. Si la persona está en medio de una llamada y no oye, no sabe cómo activar el altavoz ni abrir el panel de voz.
- **Cambio obligatorio:**
  - Implementar un **Escuchador Omnipresente de Palabra de Activación (*Wake-Word*)** tolerante a variantes fonéticas del reconocimiento en español: **`"malli"`**, **`"malla"`**, **`"mayi"`**, **`"maly"`**, **`"oye malli"`**.
  - Funciona **en cualquier pantalla abierta**, incluyendo **durante una llamada telefónica o videollamada activa**, dentro de YouTube, Google, Calendario o Mensajes.
  - **Flujo natural de 1 sola frase o 2 tiempos:**
    - *En 1 sola frase:* Si el usuario dice **`"Malli pon altavoz no escucho"`** (o `"Malla súbele porque no oigo"`), detecta la palabra clave + la intención combinada: **activa el Altavoz + sube el Volumen al 95%** inmediatamente **sin salir de la llamada**, mostrando un aviso grande y claro (`📢 Puse el altavoz y subí el volumen`) y confirmándolo brevemente.
    - *En 2 tiempos:* Si solo dice **`"Malli"`** o **`"Malla"`**, responde con tono amable (*"Te escucho, dime qué necesitas"*) y ejecuta la siguiente frase que diga.
  - **Alcance total de permisos de acción por voz:**
    - Control en llamada: *"Malli pon altavoz no escucho"*, *"Malli cuelga la llamada"*, *"Malli sube el volumen"*.
    - Búsqueda directa en YouTube: *"Malli busca en YouTube música de tríos / Rocío Dúrcal / marimba"* -> navega a YouTube Música, ejecuta la búsqueda y reproduce directo en altavoz sin anuncios.
    - Búsqueda segura en Google: *"Malli busca en Google para qué sirve la manzanilla"* -> abre Google Seguro, analiza los sitios y muestra resultados verificados.
    - Navegación y utilidades: *"Malli abre mis contraseñas"*, *"Malli qué tengo en mi calendario"*, *"Malli prende la linterna"*, *"Malli más brillo"*, *"Malli dónde estoy"*, *"Malli abre la lupa"*.
  - En navegadores donde `SpeechRecognition` continuo se pause o no esté soportado, reconectar automáticamente cuando esté activo y proveer en el **Panel Lateral de Pruebas** un simulador directo de frases con wake-word (incluyendo el botón exacto **`📞 En llamada: "Malli pon altavoz no escucho"`**).

---

## 2. Nuevas Funcionalidades Solicitadas por el Usuario

### 2.1 Aprendizaje Automático de Hábitos y Sugerencias Proactivas (`HabitLearner`)
- **Objetivo:** Que el launcher aprenda silenciosamente cómo actúa la persona mayor en su día a día y le ofrezca ayuda oportuna sin que tenga que buscarla.
- **Qué debe aprender localmente (`localStorage: malli_habits_v3`):**
  1. **Hábitos de llamadas familiares:** Personas a las que más llama, franja horaria habitual (mañana / tarde / noche) y días transcurridos desde la última llamada al contacto principal.
  2. **Gustos musicales frecuentes:** Géneros o artistas más escuchados en YouTube Música y a qué hora suele escucharlos.
  3. **Rutina diaria:** Próximas citas en el Calendario y horarios de medicinas.
- **Cómo se presenta en `view-home` (Sin abrumar):**
  - Una **Tarjeta Amable de Sugerencia Inteligente** (máximo **1 sugerencia activa a la vez**, ubicada arriba de los íconos principales, con letra clara y solo 2 botones: **`✅ Sí, por favor`** y **`Ahora no`**):
    - *Ejemplo Llamada:* `"💛 Casi siempre hablas con Hija María por la tarde (o llevas 3 días sin llamarla). ¿Quieres que la llamemos?"` -> Al tocar **`Sí, por favor`**, inicia la llamada directamente.
    - *Ejemplo Música:* `"🎵 ¿Te gustaría escuchar tus Boleros favoritos como acostumbras?"`
    - *Ejemplo Calendario:* `"📅 Recuerda: mañana a las 9:00 AM tienes control con la Dra. María López."`
  - **Aprendizaje real verificable en el HTML:** Si durante la prueba el usuario llama 2+ veces a *Hijo Carlos* o busca *Marimba*, el motor actualiza sus pesos locales y adapta las siguientes sugerencias a ese comportamiento real. Incluir botón en el panel de demo: **`🧠 Simular aprendizaje de rutina / 3 días sin llamar`**.

### 2.2 Nueva App del Launcher: `🔍 Buscar en Google` (Con Escudo Analizador de Sitios y Captura de Contraseñas)
- **Objetivo:** Permitirles buscar información útil en internet sin caer en páginas falsas, estafas ni olvidar cuentas que creen.
- **Componentes obligatorios de `view-google`:**
  1. **Buscador Grande con Voz:** Campo amplio + botón **`🎙️ Hablar para buscar`** + sugerencias rápidas útiles (*Clima de hoy*, *Recetas de cocina saludables*, *Noticias*, *Trámites*).
  2. **Analizador Previo de Seguridad Web (`SafeWebScanner`) ANTES de entrar a cualquier sitio:**
     - Al tocar cualquier resultado o escribir una dirección web, mostrar durante `~600 ms` un escudo claro: **`🛡️ MALLI está revisando que esta página sea segura...`**.
     - **Si el sitio es SEGURO:** Muestra franja verde **`✅ Página segura verificada por MALLI`** y abre una **Vista Lectora Limpia** (texto grande, botón **`🗣️ Léemelo en voz alta`**, cero anuncios engañosos de *"Descargar"*).
     - **Si el sitio es PELIGROSO / ESTAFA** (incluir en los resultados de prueba tanto sitios legítimos como trampas realistas: ej. *"Sorteo Bono Adulto Mayor — Ingresa tu tarjeta"* o *"Banco Falso Verificación"*): **bloquea la entrada antes de abrir la página**, muestra alerta roja clara en español sencillo (*"🛑 MALLI bloqueó esta página antes de entrar porque es un engaño que intenta robar tus datos"*) y ofrece volver seguro a la búsqueda.
  3. **Detección Automática de Creación de Contraseña -> Guardado en App `Contraseñas`:**
     - Dentro de la vista de un sitio seguro (ej. *"Portal de Correo / Red Social / Clínica"*), incluir un formulario simple simulado de **"Crear cuenta o iniciar sesión"** (Servicio, Usuario/Correo y Contraseña).
     - En cuanto el usuario escribe o crea una contraseña nueva y envía el formulario, MALLI despliega automáticamente una tarjeta grande y amable:
       > **`🔑 ¿Quieres que MALLI guarde esta contraseña en tu app "Contraseñas" para que nunca se te olvide?`**
       - Con botones **`✅ Sí, guardarla segura`** y **`No guardar`**. Si acepta (y aún no ha creado su número secreto personal), le pide elegir su número fácil de 4 dígitos y la almacena cifrada al instante.

### 2.3 Nueva App del Launcher: `🔑 Contraseñas` (Protegida con el Número Secreto de la Persona Mayor)
- **Objetivo:** Que tengan un cuaderno digital seguro y facilísimo dentro del launcher donde consultar sus claves sin depender de papelitos perdidos, protegido únicamente por un número que la propia persona mayor eligió.
- **Requisitos obligatorios de `view-passwords`:**
  1. **Separación de PINs:** Este número secreto pertenece **a la persona mayor** (`malli_senior_vault_auth_v3`), independiente del PIN técnico del Modo Familiar.
  2. **Primera vez (Configuración ultra-simple):** Si aún no tiene número configurado, le pide con voz calmada: *"Elige un número fácil de 4 cifras que tú recuerdes para cuidar tus contraseñas"* usando un **Teclado Numérico Gigante en Pantalla** (botones grandes `0–9` + `Borrar`, sin depender del teclado pequeño del sistema).
  3. **Desbloqueo:** Cada vez que abre `🔑 Contraseñas` (por toque o diciendo *"Malli abre mis contraseñas"*), muestra el teclado numérico gigante, verifica el número y desbloquea la bóveda (bloqueándose de nuevo automáticamente al salir a Inicio).
  4. **Seguridad Criptográfica Local:** Cifrar las contraseñas almacenadas en `localStorage` usando **PBKDF2 + AES-GCM (Web Crypto API)** cuando esté disponible (y derivación autenticada con `sha256Hex` + cifrado de flujo autenticado como respaldo en contexto `file://` sin `crypto.subtle`), nunca guardando las contraseñas en texto plano en `localStorage`.
  5. **Interfaz dentro de la Bóveda:**
     - Aviso protector fijo arriba: **`🛡️ Nunca le dictes estas contraseñas a nadie que te llame por teléfono o te escriba por WhatsApp.`**.
     - Tarjetas grandes por cuenta (precargar ejemplos de prueba tras configurar el PIN o al guardarlas desde Google: ej. *Correo de Google*, *Facebook*, *Portal de Salud*) con: Nombre del servicio, Usuario/Correo, botón grande **`👁️ Ver contraseña en letra grande`** (la muestra en tamaño `1.5em` bien separada carácter por carácter para leerla fácil) y botón **`+ Guardar una contraseña nueva`**.

### 2.4 Nueva App del Launcher: `📦 Aplicaciones` (Descarga Segura de Apps Verificadas)
- **Objetivo:** Permitir descargar aplicaciones que sí necesitan sin exponerlos al caos de Google Play lleno de apps falsas de "limpiadores", "linternas con anuncios" o malware.
- **Requisitos obligatorios de `view-appstore`:**
  1. **Buscador simple (texto y voz)** + **Catálogo Curado Verificado** con tarjetas grandes y botón **`⬇️ Instalar gratis y seguro`**:
     - Ejemplos legítimos disponibles para instalar en el prototipo: *Radio Nacional / Música*, *Zoom (Reuniones)*, *Juegos de Memoria y Sopa de Letras (Sin anuncios)*, *Banca Oficial Verificada*, *Biblia / Lectura en Audio*.
  2. **Análisis de Seguridad Pre-Instalación:** Al buscar o intentar instalar cualquier app:
     - Si es segura/verificada: muestra **`✅ Revisada por MALLI: sin virus ni anuncios engañosos`**, simula descarga rápida y **añade la app instalada a la sección `"Mis aplicaciones instaladas"`** para que pueda abrirla cuando quiera.
     - Si busca o prueba instalar una app riesgosa (incluir ejemplo de prueba en buscador/demo: *"Súper Limpiador Antivirus Gratis"* o *"Juego con Premios de Dinero"*): **bloquea la instalación** con explicación humana (*"🛑 MALLI detuvo esta descarga porque mete publicidad falsa a tu teléfono"*).

### 2.5 Nueva App del Launcher: `📅 Calendario` Simplificado
- **Objetivo:** Que no pierdan citas médicas, cumpleaños ni eventos familiares, sin calendarios mensuales diminutos imposibles de leer.
- **Requisitos obligatorios de `view-calendar`:**
  1. **Vista de Agenda Clara por Día:** Tarjetas grandes agrupadas en **`Hoy`**, **`Mañana`** y **`Próximos días`**, mostrando día en palabras (*"Viernes 27 de Noviembre — 9:00 AM"*), motivo y botón **`🗣️ Escuchar mi agenda`**.
  2. **Integración Automática con `Mi Doctor`:** Las citas o controles médicos aparecen reflejados automáticamente con ícono `🩺`.
  3. **Agregar Recordatorio / Evento en 1 Paso (Táctil o por Voz):**
     - Formulario mínimo (Qué tienes que hacer, Día, Hora) + soporte directo por comando de voz desde cualquier pantalla: *"Malli anota en mi calendario dentista mañana a las diez"*.

---

## 3. Investigación de Gerontotecnología: Qué Más le Faltaba al Launcher e Integrarlo Ahora

Con base en guías internacionales de usabilidad para adultos mayores (*ReDEAP*, *IEEE AgeTech*, *GrandPad*, *BIG Launcher* y estudios clínicos sobre envejecimiento visual, auditivo y motor), el modelo **debe integrar también estas 6 mejoras de alto impacto** que resuelven problemas reales de la vida diaria:

1. **Paginación Clara sin Saturar el Inicio (Máximo 6 Apps Grandes por Página, Cero *Swipe* Oculto):**
   - Al sumar *Google*, *Contraseñas*, *Aplicaciones*, *Calendario* y *Lupa/Ubicación*, meter 10–12 botones en una sola vista encogería los íconos y aumentaría la carga cognitiva.
   - **Solución obligatoria:** Mantener cuadros grandes (`>= 104px` de alto) divididos en **2 páginas claras** con un botón ancho y muy visible de cambio: **`➡️ Ver más herramientas (Página 2 de 2)`** / **`⬅️ Volver a las principales (Página 1 de 2)`**:
     - **Página 1 (Principales):** `📞 Llamar / Video`, `💬 WhatsApp`, `▶️ YouTube Música`, `📅 Calendario`, `🔍 Buscar en Google`, `🩺 Mi Doctor`.
     - **Página 2 (Herramientas y Cuidado):** `🔑 Contraseñas`, `📦 Aplicaciones`, `📩 Mensajes SMS`, `✉️ Messenger`, `🔎 Lupa con Luz`, `📍 ¿Dónde estoy?`.
2. **Herramienta `🔎 Lupa con Luz` (Para Leer Cajas de Medicinas y Recibos):**
   - Una de las necesidades físicas más frecuentes en mayores de 65 años es no lograr leer la letra impresa diminuta en frascos de pastillas, fechas de vencimiento o facturas.
   - Crear `view-magnifier`: usa la cámara del dispositivo (`navigator.mediaDevices.getUserMedia` con fallback visual interactivo de muestra si no hay cámara disponible), con control deslizante enorme de **Zoom (`1x` a `4x`)**, botón de **Alto Contraste Blanco/Negro para lectura** y botón **`❄️ Congelar imagen`** para leer sin que tiemble la mano.
3. **Herramienta `📍 ¿Dónde estoy? / Regresar a Casa` (Orientación y Seguridad Fuera de Casa):**
   - Crear `view-location`: muestra en letra muy grande la referencia actual (usando geolocalización opcional o dirección simulada clara en modo offline) y 2 botones gigantes:
     - **`📤 Enviar mi ubicación actual a Hija María`** (un solo toque para cuando salen y necesitan que pasen por ellos).
     - **`🏠 Ver cómo regresar a Mi Casa`**.
4. **Guardián Automático contra "Modo Silencio Accidental" (*Anti-Accidental Mute*):**
   - Muchos adultos mayores bajan sin querer el volumen físico hasta `0%` y quedan incomunicados cuando su familia los llama preocupada.
   - Si el volumen baja a `< 20%`, MALLI lo corrige automáticamente (o restaura el timbre para llamadas de contactos familiares) avisando suavemente: *"Subí un poquito el volumen del timbre para que sí escuches si te llama tu familia"*.
5. **Tolerancia Motora: Filtro Anti-Temblor (*Debounce*) y Bordes Seguros (*Safe Palm Borders*):**
   - Añadir un *padding* perimetral seguro en `.screen-body` para evitar toques involuntarios con la palma de la mano al sostener el teléfono, y un filtro global anti-doble-clic involuntario (`350 ms`) en botones de navegación y llamadas para personas con temblor fino.
6. **Orientación Temporal Cognitiva en la Barra Superior y Botón `"🗣️ Léemelo"`:**
   - Mostrar junto a la fecha el momento del día en lenguaje natural (**`"Jueves por la tarde"`**, **`"Viernes por la mañana"`**, **`"Noche"`**), muy útil para orientación diaria.
   - Incluir botón **`🎙️ Dictar`** junto a los campos de búsqueda (Google, YouTube, Calendario) para que no estén obligados a teclear.

---

## 4. Nuevos Controles Requeridos en el Panel Lateral de Pruebas (`aside.demo-panel`)

Para que el usuario pueda testear cómodamente en el navegador todas las funciones nuevas sin configuraciones complejas, actualizar el panel derecho con botones de prueba de 1 clic para:
1. **`📞 Simular en llamada: "Malli pon altavoz no escucho"`** (abre una llamada activa sin altavoz y dispara el comando manos libres en vivo).
2. **`🎙️ Simular voz: "Malli busca en YouTube canciones de Rocío Dúrcal"`**.
3. **`🔍 Simular búsqueda en Google (Sitio seguro vs. Sitio trampa bloqueado)`**.
4. **`🔑 Simular registro en web -> Guardar contraseña automática`**.
5. **`📦 Simular intento de bajar app falsa en Tienda`**.
6. **`🧠 Simular aprendizaje de hábitos (3 días sin llamar a María)`**.
7. **`🔇 Simular error común: bajar volumen a silencio por accidente`** (demuestra el Guardián de Timbre).
8. Mantener los controles existentes de: *Sin internet / Llegar a casa*, *Hora de medicina*, *Estafa WhatsApp*, *Llamada desconocida*, *Batería baja*, *Reiniciar bienvenida*, *Modo Familiar* y *Exportar Telemetría JSON/CSV*.

---

## 5. Orden de Ejecución y Criterios de Aceptación para el Modelo Programador

### Secuencia recomendada de codificación
1. **Modularizar `launcher_html/` limpiamente** (por ejemplo separando `crypto_vault.js` para cifrado de contraseñas + SHA-256, `qr_generator.js` ya existente, y `app.js` bien estructurado, cargados con `<script src="...">` locales sin módulos ES que fallen en `file://`).
2. Aplicar las **4 correcciones de UX** (Onboarding de 1 solo toque persistente sin wizard, quitar `⚡ Más rápido` y activar `AutoOptimizer` silencioso, limpiar el 100% de jerga técnica como `"Python"`/`"DNS"`/`"Offline"` dentro del teléfono, e implementar el escuchador manos libres `"Malli"`/`"Malla"` en todas las pantallas incluyendo llamadas activas).
3. Implementar **`HabitLearner`** y la tarjeta de sugerencia proactiva en `view-home`, junto con la paginación limpia de 2 páginas de íconos grandes.
4. Implementar las **6 vistas nuevas**: `view-google` (con `SafeWebScanner` y captura automática de contraseñas), `view-passwords` (con teclado numérico gigante y cifrado local por número del adulto mayor), `view-appstore` (tienda verificada), `view-calendar` (agenda integrada), `view-magnifier` (lupa con zoom/contraste) y `view-location` (¿dónde estoy?).
5. Integrar el **Guardián anti-silencio**, el **filtro anti-temblor (debounce)** y los nuevos botones de simulación en el panel lateral.
6. Verificar sintaxis JavaScript, comprobar `grep -rnE "innerHTML|onclick="` = **0 ocurrencias**, comprobar que **no exista la palabra `"Python"` ni tecnicismos en textos visibles del teléfono**, y ejecutar `python3 -m unittest discover -s portal_medico/tests -v` para asegurar que las 14 pruebas del backend siguen intactas.

### Checklist de Aceptación (Definition of Done — HTML v3.0)
- [ ] Al abrir por primera vez, **un solo toque** activa todo MALLI y al recargar la página **ya no vuelve a pedir permisos**.
- [ ] El botón `⚡ Más rápido` ya no existe; la optimización y el Guardián de Timbre corren solos en automático.
- [ ] Ningún mensaje, alerta, etiqueta ni audio dirigido al adulto mayor menciona `"Python"`, `"DNS"`, `"Offline"`, `"Servidor"`, `"RAM"` ni jerga informática.
- [ ] Decir (o simular) **`"Malli pon altavoz no escucho"`** en medio de una llamada activa enciende el altavoz y sube el volumen sin salir de la llamada; decir **`"Malli busca en YouTube..."`** reproduce la música directamente.
- [ ] El inicio aprende hábitos reales y sugiere proactivamente llamar a un familiar o escuchar música habitual.
- [ ] **Google Seguro** analiza cada sitio antes de entrar, bloquea páginas trampa y ofrece guardar contraseñas recién creadas en la app **`🔑 Contraseñas`**.
- [ ] La app **`🔑 Contraseñas`** usa el número secreto elegido por el adulto mayor con teclado numérico gigante y guarda los datos cifrados en `localStorage`.
- [ ] Existen y funcionan de forma ultra-simple **`📦 Aplicaciones`** (bloqueando apps basura), **`📅 Calendario`**, **`🔎 Lupa con Luz`** y **`📍 ¿Dónde estoy?`**, distribuidas en 2 páginas de botones grandes sin saturar la pantalla.
