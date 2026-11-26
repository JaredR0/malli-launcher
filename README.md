# IA ADULTO MAYOR MALLI (IEEE AgeTech / CONESCAPAN)

Ecosistema asistivo inteligente para adultos mayores enfocado en simplificación radical de Android, protección contra estafas, acompañamiento por voz e integración IoT segura.

## Estructura de la carpeta `IA ADULTO MAYOR MALLI`

- `launcher_html/` **(Prototipo Visual Interactivo en HTML — Etapa actual de diseño y pulido)**
  - `index.html`, `styles.css`, `app.js`: Simulador completo del Launcher **MALLI** sin dependencias externas (funciona 100% offline):
    - **Permiso Único Amigable:** Solicitud en lenguaje sencillo (*"Necesito acceso una sola vez para ayudarte en todo lo que necesites"*).
    - **Android ultra-simplificado:** Iconos grandes WCAG AAA para Llamar/Videollamada, WhatsApp, Messenger, YouTube Música, Mensajes SMS y Mi Doctor.
    - **Escudo DNS y Filtro de Mensajes:** Bloqueo de anuncios falsos e intercepción explicada de estafas en WhatsApp, Messenger y SMS.
    - **Comandos Rápidos por Voz del Launcher (Pre-IA):** *"Más brillo"*, *"Menos brillo"*, *"Más volumen"*, *"Ponlo en altavoz"*, *"Pon videollamada"* y *"Quiero poner música"* (directo a YouTube Música sin anuncios).
    - **Módulo para Doctores directo en el teléfono (Offline-First + QR):** El médico llena la receta directo en el teléfono (se guarda local si no hay internet y se sincroniza al llegar a casa) y abajo incluye el botón *"¿No puedes llenarlo aquí? Presiona acá para el QR"*.
    - **Optimización para Teléfonos de Gama Baja:** Interfaz ligera sin animaciones pesadas y limpieza de procesos innecesarios en segundo plano.
- `portal_medico/` **(Backend Python + Motor de Triage + Pruebas Unitarias)**
  - `medical_store.py`, `triage_engine.py`, `app.py`, `tests/test_core.py`.
- `android_launcher/` **(Base Nativa Kotlin + Jetpack Compose — para migrar cuando el diseño HTML esté pulido)**
  - `AndroidManifest.xml`, `DnsShieldVpnService.kt`, `PhishingAnalyzer.kt`, `SeniorLauncherScreen.kt`.

## Cómo visualizar y probar MALLI ahora mismo

### Opción 1 (Recomendada — Launcher + Backend sincronizados en tiempo real)
```bash
python3 portal_medico/app.py
```
- Launcher MALLI: `http://127.0.0.1:8080/launcher/`
- Portal Médico (destino del QR): `http://127.0.0.1:8080/`

### Opción 2 (100% Offline sin servidor)
Abre directamente `launcher_html/index.html` en cualquier navegador.

### Ejecutar las 14 pruebas unitarias y de seguridad
```bash
python3 -m unittest discover -s portal_medico/tests -v
```
