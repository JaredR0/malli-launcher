/* =========================================================================
   MALLI — Launcher Accesible para Adultos Mayores (Iteración HTML v3.0)
   - Permiso único de 1 solo toque persistente (sin wizard repetitivo)
   - Optimización 100% automática en segundo plano + Guardián de Timbre
   - Cero jerga técnica dentro de #phoneScreen y en voz hablada
   - Escucha manos libres omnipresente ("Malli" / "Malla") incluso en llamada
   - Aprendizaje local de hábitos (HabitLearner) + 2 páginas de 6 apps grandes
   - Google Seguro (SafeWebScanner + captura automática de contraseñas)
   - Bóveda de Contraseñas cifrada con número secreto del adulto mayor
   - Tienda verificada, Calendario, Lupa con Luz y ¿Dónde estoy?
   - Cero innerHTML dinámico (libre de XSS) y cero onclick inline
   ========================================================================= */

(function () {
  "use strict";

  const Crypto = window.MalliCrypto;
  const SCHEMA_VERSION = "agetech-fhir-lite-v2";

  const KEYS = {
    ONBOARDING: "malli_onboarding_done_v3",
    RECIPES: "malli_fhir_records_v2",
    CONTACTS: "malli_contacts_v2",
    TELEMETRY: "malli_telemetry_v2",
    SETTINGS: "malli_settings_v2",
    HABITS: "malli_habits_v3",
    VAULT_META: "malli_senior_vault_auth_v3",
    VAULT_DATA: "malli_senior_vault_cipher_v3",
    CALENDAR: "malli_calendar_v3",
    INSTALLED_APPS: "malli_installed_apps_v3",
  };

  // -------------------- Helpers Seguros de DOM (Cero innerHTML) --------------------
  function el(tag, attrs, children) {
    const node = document.createElement(tag);
    if (attrs) {
      for (const [k, v] of Object.entries(attrs)) {
        if (k === "className") node.className = v;
        else if (k === "style" && typeof v === "string") node.style.cssText = v;
        else if (k.startsWith("on") && typeof v === "function") {
          node.addEventListener(k.slice(2).toLowerCase(), v);
        } else if (v !== null && v !== undefined) {
          node.setAttribute(k, String(v));
        }
      }
    }
    if (children !== undefined && children !== null) {
      const arr = Array.isArray(children) ? children : [children];
      for (const child of arr) {
        if (child === null || child === undefined) continue;
        if (typeof child === "string" || typeof child === "number") {
          node.appendChild(document.createTextNode(String(child)));
        } else {
          node.appendChild(child);
        }
      }
    }
    return node;
  }

  function clearNode(node) {
    while (node.firstChild) node.removeChild(node.firstChild);
  }

  function normalizeText(text) {
    return String(text || "")
      .toLowerCase()
      .normalize("NFD")
      .replace(/[\u0300-\u036f]/g, "")
      .replace(/\s+/g, " ")
      .trim();
  }

  // Filtro anti-temblor (evita dobles toques accidentales en < 350 ms)
  let lastActionTs = 0;
  function guardTremorTap() {
    const now = Date.now();
    if (now - lastActionTs < 350) return false;
    lastActionTs = now;
    return true;
  }

  // -------------------- Textos de Ayuda Contextual (Lenguaje 100% Humano) --------------------
  const VIEW_HELP_TEXT = {
    calls: "Aquí puedes llamar o hacer videollamada a tu familia tocando un solo botón grande.",
    messages: "Aquí ves tus mensajes protegidos. Si llega un engaño, MALLI lo bloquea en rojo para cuidarte.",
    music: "Aquí puedes escuchar música en YouTube sin anuncios molestos.",
    google: "Aquí puedes buscar cualquier tema en Google. MALLI revisa cada página antes de entrar para cuidarte.",
    passwords: "Aquí guardas tus contraseñas protegidas con el número secreto de 4 cifras que tú elegiste.",
    appstore: "Aquí puedes descargar aplicaciones revisadas y seguras, sin virus ni anuncios falsos.",
    calendar: "Aquí ves tus citas del doctor y tus recordatorios ordenados por día.",
    magnifier: "Aquí usas tu teléfono como lupa con luz para agrandar letras pequeñas de cajas o recibos.",
    location: "Aquí puedes ver dónde estás y enviarle tu ubicación a tu familia con un solo toque.",
    camera: "Aquí puedes tomar una foto nueva, encender la luz si está oscuro o acercar la imagen.",
    photos: "Aquí puedes ver las fotos de tu familia deslizando hacia abajo y compartirlas por WhatsApp o Messenger.",
    speaker: "Aquí conectas fácilmente tu bocina o tus audífonos sin configuraciones difíciles.",
    doctor: "Aquí ves tus recetas y tu doctor puede anotar tus medicinas nuevas, con o sin señal.",
  };

  // -------------------- Ilustraciones SVG Seguras (Offline, Cero innerHTML) --------------------
  function svgEl(tag, attrs, children) {
    const ns = "http://www.w3.org/2000/svg";
    const node = document.createElementNS(ns, tag);
    if (attrs) {
      for (const [k, v] of Object.entries(attrs)) node.setAttribute(k, String(v));
    }
    if (children) {
      children.forEach((c) => node.appendChild(c));
    }
    return node;
  }

  function createPortraitElement(contact) {
    if (contact && contact.photoDataUrl) {
      return el("img", { src: contact.photoDataUrl, alt: `Foto de ${contact.name}` });
    }
    const bg = (contact && contact.color) || "#126b46";
    return svgEl("svg", { viewBox: "0 0 100 100", role: "img", "aria-label": `Retrato de ${contact ? contact.name : "Familiar"}` }, [
      svgEl("rect", { width: "100", height: "100", fill: bg }),
      svgEl("circle", { cx: "50", cy: "37", r: "19", fill: "#fde6d2" }),
      svgEl("path", { d: "M31 35 C31 18 69 18 69 35 C66 25 34 25 31 35 Z", fill: "#3b2314" }),
      svgEl("circle", { cx: "43", cy: "37", r: "2.3", fill: "#1f2937" }),
      svgEl("circle", { cx: "57", cy: "37", r: "2.3", fill: "#1f2937" }),
      svgEl("path", { d: "M43 45 Q50 51 57 45", stroke: "#9a3412", "stroke-width": "2.4", fill: "none", "stroke-linecap": "round" }),
      svgEl("path", { d: "M18 96 C20 68 80 68 82 96 Z", fill: "#ffffff", opacity: "0.92" }),
    ]);
  }

  const FAMILY_PHOTOS = [
    {
      id: "ph_1",
      title: "Nietos en el parque",
      date: "Tomada el domingo pasado",
      sky: "#bae6fd",
      ground: "#4ade80",
      accent: "#facc15",
      people: ["#1d4ed8", "#db2777"],
    },
    {
      id: "ph_2",
      title: "Almuerzo del domingo en familia",
      date: "Hace 2 semanas",
      sky: "#fef3c7",
      ground: "#fb923c",
      accent: "#f97316",
      people: ["#15803d", "#7c3aed", "#0c4a6e"],
    },
    {
      id: "ph_3",
      title: "Cumpleaños de Hija María",
      date: "El mes pasado",
      sky: "#fce7f3",
      ground: "#f472b6",
      accent: "#eab308",
      people: ["#be185d", "#0284c7"],
    },
    {
      id: "ph_4",
      title: "Paseo en el jardín de flores",
      date: "Recuerdo favorito",
      sky: "#e0f2fe",
      ground: "#22c55e",
      accent: "#f43f5e",
      people: ["#0f766e"],
    },
  ];

  function createFamilyPhotoSvg(photo) {
    const peopleNodes = [];
    const count = photo.people.length;
    photo.people.forEach((shirtColor, idx) => {
      const cx = count === 1 ? 150 : count === 2 ? 105 + idx * 90 : 80 + idx * 70;
      peopleNodes.push(svgEl("circle", { cx: String(cx), cy: "110", r: "20", fill: "#fde6d2" }));
      peopleNodes.push(svgEl("circle", { cx: String(cx - 6), cy: "108", r: "2.2", fill: "#1f2937" }));
      peopleNodes.push(svgEl("circle", { cx: String(cx + 6), cy: "108", r: "2.2", fill: "#1f2937" }));
      peopleNodes.push(svgEl("path", { d: `M${cx - 7} 117 Q${cx} 123 ${cx + 7} 117`, stroke: "#9a3412", "stroke-width": "2.4", fill: "none" }));
      peopleNodes.push(svgEl("path", { d: `M${cx - 28} 190 C${cx - 26} 138 ${cx + 26} 138 ${cx + 28} 190 Z`, fill: shirtColor }));
    });

    return svgEl("svg", { viewBox: "0 0 300 200", width: "100%", height: "100%", role: "img", "aria-label": photo.title }, [
      svgEl("rect", { width: "300", height: "200", fill: photo.sky }),
      svgEl("circle", { cx: "252", cy: "42", r: "22", fill: photo.accent }),
      svgEl("rect", { y: "142", width: "300", height: "58", fill: photo.ground }),
      ...peopleNodes,
    ]);
  }

  // -------------------- Catálogos Simulados (Google Seguro y Tienda Verificada) --------------------
  const APP_STORE_CATALOG = [
    {
      id: "app_radio",
      name: "Radio y Música Clásica",
      category: "Entretenimiento",
      desc: "Escucha emisoras locales y música tranquila con botones grandes.",
      safe: true,
    },
    {
      id: "app_zoom",
      name: "Zoom (Reuniones y Familia)",
      category: "Comunicación",
      desc: "Aplicación oficial para ver a toda la familia o reuniones de tu comunidad.",
      safe: true,
    },
    {
      id: "app_memory",
      name: "Juegos de Memoria y Sopa de Letras",
      category: "Mente Activa",
      desc: "Ejercicios suaves para la memoria, sin anuncios ni compras escondidas.",
      safe: true,
    },
    {
      id: "app_bank",
      name: "Banca Oficial Verificada",
      category: "Trámites",
      desc: "Aplicación oficial comprobada para consultar tu saldo de forma segura.",
      safe: true,
    },
    {
      id: "app_audio_book",
      name: "Lectura y Audio Diario",
      category: "Lectura",
      desc: "Escucha libros, reflexiones y noticias leídas en voz pausada.",
      safe: true,
    },
    {
      id: "app_fake_cleaner",
      name: "Súper Limpiador Antivirus Turbo Gratis",
      category: "Sospechosa",
      desc: "Promete acelerar tu celular pero mete anuncios falsos y vuelve lento el teléfono.",
      safe: false,
      blockReason: "MALLI detuvo esta descarga porque mete publicidad falsa y vuelve lento tu teléfono. No la necesitas porque MALLI ya te cuida solo.",
    },
    {
      id: "app_fake_prize",
      name: "Ruleta Gana Dinero Hoy",
      category: "Sospechosa",
      desc: "Pide datos de tarjeta y envía enlaces engañosos.",
      safe: false,
      blockReason: "MALLI detuvo esta aplicación porque intenta engañarte para pedir tus datos bancarios.",
    },
  ];

  // -------------------- Estado Global --------------------
  const state = {
    patientId: "usr_001",
    backendBaseUrl: window.location.protocol.startsWith("http") ? window.location.origin : "http://127.0.0.1:8080",
    deviceToken: null,
    permissionsGranted: false,
    homePage: 1,
    isOnline: true,
    currentWifiName: "En casa",
    selectedPendingWifi: null,
    dialBuffer: "",
    missedCallerName: null,
    kitchenTimerTimeout: null,
    weakWifi: false,
    photoIndex: 0,
    photoZoomed: false,
    incomingFamilyContact: null,
    ttsEnabled: true,
    voiceRate: 0.88,
    selectedRingtoneId: "classic_bell",
    fontSize: "normal",
    theme: "default",
    familyPin: "1234",
    sosSimulationMode: true,
    brightness: 85,
    volume: 75,
    speakerOn: false,
    flashlightOn: false,
    batteryLevel: 86,
    blockedDnsCount: 14,
    blockedScamsCount: 2,
    currentView: "onboarding",
    currentMessageChannel: "WhatsApp",
    activeCall: null,
    musicPlaying: false,
    currentTrack: "Boleros clásicos inolvidables",
    sosTimer: null,
    sosSeconds: 12,
    medSnoozeCounts: {},
    activeReminderMed: null,
    pendingConfirmCb: null,
    // Voz manos libres ("Malli")
    handsFreeActive: false,
    handsFreeRec: null,
    awaitingFollowUpCommand: false,
    // Bóveda de contraseñas del adulto mayor
    vaultPinBuffer: "",
    vaultUnlockedPin: null,
    vaultEntries: [],
    pendingPasswordToSave: null,
    // Cámara independiente y Conector de Bocina/Audífonos
    camStream: null,
    camFlashMode: "Automático",
    camFacingSelf: false,
    camZoom: 1,
    connectedAudioDevice: null,
    // Lupa
    magStream: null,
    magFrozen: false,
    // Hábitos aprendidos
    habits: {
      callCounts: { "Hija María": 5, "Hijo Carlos": 2 },
      lastCallDaysAgo: { "Hija María": 1, "Hijo Carlos": 4 },
      musicCounts: { "Boleros clásicos inolvidables": 4 },
      dismissedSuggestionId: null,
    },
    activeHabitSuggestion: null,
    // Calendario y Apps instaladas
    calendarEvents: [
      { id: "ev_1", day: "Mañana", time: "09:00", title: "Control médico con Dra. María López", isDoctor: true },
      { id: "ev_2", day: "Esta semana", time: "16:00", title: "Cumpleaños de la nieta Sofía", isDoctor: false },
    ],
    installedAppIds: [],
    recipes: [],
    contacts: [
      { id: "c1", name: "Hija María", role: "Contacto principal", color: "#126b46" },
      { id: "c2", name: "Hijo Carlos", role: "Familia", color: "#0957b8" },
      { id: "c3", name: "Dra. María López", role: "Médico de cabecera", color: "#0a5b75" },
    ],
    messages: [
      {
        id: 1,
        channel: "WhatsApp",
        sender: "Hija María",
        known: true,
        text: "Hola mamá, ¿cómo amaneciste? A las 5 paso a verte con pan dulce.",
        time: "10:15 AM",
      },
      {
        id: 2,
        channel: "WhatsApp",
        sender: "+502 5590-8812 (Desconocido)",
        known: false,
        text: "AVISO URGENTE: Su cuenta bancaria fue bloqueada. Ingrese aquí para verificar: http://bit.ly/banco-urgente-xyz",
        time: "10:42 AM",
      },
      {
        id: 3,
        channel: "Messenger",
        sender: "Hijo Carlos",
        known: true,
        text: "Te mando foto de los nietos en el parque 😊",
        time: "Ayer",
      },
      {
        id: 4,
        channel: "SMS",
        sender: "44901 (Desconocido)",
        known: false,
        text: "FELICIDADES ganaste un premio de 5,000. Reclama tu premio enviando tu codigo de 6 digitos en premio-gratis.top",
        time: "09:20 AM",
      },
      {
        id: 5,
        channel: "SMS",
        sender: "Clínica Salud",
        known: true,
        text: "Recordatorio: su cita de control con Dra. María López es mañana a las 9:00 AM.",
        time: "Ayer",
      },
    ],
    telemetry: {
      pilot_schema: "malli-ieee-pilot-v3",
      dns_ads_blocked: 14,
      scam_messages_blocked: 2,
      scam_websites_blocked: 0,
      fake_apps_blocked: 0,
      spam_calls_rejected: 0,
      voice_commands_ok: 0,
      voice_commands_unrecognized: 0,
      auto_optimizations_run: 0,
      accidental_mutes_prevented: 0,
      accidental_stories_prevented: 0,
      wifi_recoveries: 0,
      meds_taken_on_time: 0,
      meds_snoozed: 0,
      meds_escalated_level2: 0,
      offline_recipes_created: 0,
      offline_recipes_synced: 0,
      sos_triggered: 0,
      sos_cancelled: 0,
      events: [],
    },
  };

  // -------------------- Bitácora Técnica (Solo Panel Externo) y Telemetría --------------------
  function addTechLog(msg) {
    const logBox = document.getElementById("techLog");
    const now = new Date().toLocaleTimeString("es-ES", { hour: "2-digit", minute: "2-digit", second: "2-digit" });
    logBox.prepend(el("div", null, `[${now}] ${msg}`));
  }

  function recordTelemetry(eventType, detail = {}) {
    state.telemetry.events.push({ ts: new Date().toISOString(), event: eventType, ...detail });
    if (state.telemetry.events.length > 250) state.telemetry.events.shift();
    try {
      localStorage.setItem(KEYS.TELEMETRY, JSON.stringify(state.telemetry));
    } catch {
      // Ignorar
    }
  }

  function triggerDownload(blob, filename) {
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }

  function exportTelemetryJson() {
    const blob = new Blob([JSON.stringify(state.telemetry, null, 2)], { type: "application/json" });
    triggerDownload(blob, "malli_telemetria_piloto_v3.json");
    addTechLog("Exportada telemetría anónima JSON para CONESCAPAN.");
  }

  function exportTelemetryCsv() {
    const rows = [
      ["metrica", "valor"],
      ["dns_ads_blocked", state.telemetry.dns_ads_blocked],
      ["scam_messages_blocked", state.telemetry.scam_messages_blocked],
      ["scam_websites_blocked", state.telemetry.scam_websites_blocked],
      ["fake_apps_blocked", state.telemetry.fake_apps_blocked],
      ["spam_calls_rejected", state.telemetry.spam_calls_rejected],
      ["voice_commands_ok", state.telemetry.voice_commands_ok],
      ["voice_commands_unrecognized", state.telemetry.voice_commands_unrecognized],
      ["auto_optimizations_run", state.telemetry.auto_optimizations_run],
      ["accidental_mutes_prevented", state.telemetry.accidental_mutes_prevented],
      ["meds_taken_on_time", state.telemetry.meds_taken_on_time],
      ["meds_snoozed", state.telemetry.meds_snoozed],
      ["meds_escalated_level2", state.telemetry.meds_escalated_level2],
      ["offline_recipes_created", state.telemetry.offline_recipes_created],
      ["offline_recipes_synced", state.telemetry.offline_recipes_synced],
      ["sos_triggered", state.telemetry.sos_triggered],
      ["sos_cancelled", state.telemetry.sos_cancelled],
    ];
    const blob = new Blob([rows.map((r) => r.join(",")).join("\n")], { type: "text/csv;charset=utf-8" });
    triggerDownload(blob, "malli_telemetria_piloto_v3.csv");
    addTechLog("Exportada telemetría anónima CSV para CONESCAPAN.");
  }

  // -------------------- Toast, Voz Hablada y Confirmaciones --------------------
  let toastTimer = null;
  function showPhoneToast(text) {
    const toast = document.getElementById("phoneToast");
    toast.textContent = text;
    toast.classList.add("show");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => toast.classList.remove("show"), 3800);
  }

  function speak(text) {
    if (!state.ttsEnabled || !("speechSynthesis" in window)) return;
    try {
      window.speechSynthesis.cancel();
      const utter = new SpeechSynthesisUtterance(text);
      utter.lang = "es-MX";
      utter.rate = state.voiceRate;
      utter.pitch = 1.0;
      window.speechSynthesis.speak(utter);
    } catch {
      // Silencioso si el navegador bloquea reproducción
    }
  }

  function openConfirm(title, body, onYes) {
    document.getElementById("confirmTitle").textContent = title;
    document.getElementById("confirmBody").textContent = body;
    state.pendingConfirmCb = onYes;
    document.getElementById("confirmModal").classList.add("open");
  }

  function closeConfirm() {
    state.pendingConfirmCb = null;
    document.getElementById("confirmModal").classList.remove("open");
  }

  // -------------------- AutoOptimizer Silencioso + Guardián de Timbre --------------------
  function runSilentAutoOptimizer(reason) {
    state.telemetry.auto_optimizations_run += 1;
    addTechLog(`[AutoOptimizer silencioso] Limpieza automática completada (${reason}). RAM estimada MALLI: 24 MB (<40 MB).`);
  }

  function checkRingtoneGuardian() {
    if (state.volume < 20) {
      state.volume = 55;
      state.telemetry.accidental_mutes_prevented += 1;
      recordTelemetry("accidental_mute_prevented", {});
      updateDeviceMeters();
      const msg = "Subí un poquito el volumen del timbre para que sí escuches si te llama tu familia.";
      showPhoneToast(`🔊 ${msg}`);
      addTechLog("[Guardián de Timbre] Volumen crítico (<20%) detectado y restaurado a 55% automáticamente.");
      speak(msg);
    }
  }

  // -------------------- Reloj con Orientación Temporal Cognitiva --------------------
  function updateClock() {
    const now = new Date();
    const hour = now.getHours();
    const partOfDay =
      hour < 6 ? "de madrugada" : hour < 12 ? "por la mañana" : hour < 19 ? "por la tarde" : "por la noche";
    const weekday = now.toLocaleDateString("es-ES", { weekday: "long" });
    const capDay = weekday.charAt(0).toUpperCase() + weekday.slice(1);

    document.getElementById("clockTime").textContent = now.toLocaleTimeString("es-ES", {
      hour: "2-digit",
      minute: "2-digit",
      hour12: true,
    });
    document.getElementById("clockDate").textContent = `${capDay} ${partOfDay}`;
  }

  // -------------------- HabitLearner (Aprendizaje Local de Hábitos) --------------------
  function saveHabits() {
    try {
      localStorage.setItem(KEYS.HABITS, JSON.stringify(state.habits));
    } catch {
      // Ignorar
    }
  }

  function recordCallHabit(contactName) {
    state.habits.callCounts[contactName] = (state.habits.callCounts[contactName] || 0) + 1;
    state.habits.lastCallDaysAgo[contactName] = 0;
    state.habits.dismissedSuggestionId = null;
    saveHabits();
    addTechLog(`[HabitLearner] Registrada llamada a ${contactName} (total=${state.habits.callCounts[contactName]}).`);
  }

  function recordMusicHabit(query) {
    state.habits.musicCounts[query] = (state.habits.musicCounts[query] || 0) + 1;
    saveHabits();
  }

  function computeHabitSuggestion() {
    // 1. Prioridad: contacto frecuente con >= 3 días sin hablar
    const topContact = Object.entries(state.habits.callCounts).sort((a, b) => b[1] - a[1])[0];
    if (topContact) {
      const [name] = topContact;
      const days = state.habits.lastCallDaysAgo[name] || 0;
      const sugId = `call_${name}_${days}`;
      if (days >= 3 && state.habits.dismissedSuggestionId !== sugId) {
        return {
          id: sugId,
          text: `💛 Hace ${days} días que no hablas con ${name}. ¿Quieres que la llamemos ahora?`,
          onAccept: () => {
            showView("calls");
            startCall(name, false);
          },
        };
      }
    }

    // 2. Prioridad: cita médica mañana en el calendario
    const medEvent = state.calendarEvents.find((e) => e.isDoctor && (e.day === "Hoy" || e.day === "Mañana"));
    if (medEvent) {
      const sugId = `cal_${medEvent.id}`;
      if (state.habits.dismissedSuggestionId !== sugId) {
        return {
          id: sugId,
          text: `📅 Recuerda: ${medEvent.day.toLowerCase()} a las ${medEvent.time} tienes ${medEvent.title}. ¿Quieres ver tu calendario?`,
          onAccept: () => showView("calendar"),
        };
      }
    }

    // 3. Prioridad: música habitual favorita
    const topMusic = Object.entries(state.habits.musicCounts).sort((a, b) => b[1] - a[1])[0];
    if (topMusic && topMusic[1] >= 2) {
      const sugId = `music_${topMusic[0]}`;
      if (state.habits.dismissedSuggestionId !== sugId) {
        return {
          id: sugId,
          text: `🎵 Casi siempre disfrutas "${topMusic[0]}". ¿Quieres que la ponga ahora?`,
          onAccept: () => {
            showView("music");
            playMusic(topMusic[0]);
          },
        };
      }
    }
    return null;
  }

  function renderHabitSuggestion() {
    const card = document.getElementById("habitSuggestionCard");
    const sug = computeHabitSuggestion();
    state.activeHabitSuggestion = sug;
    if (!sug) {
      card.style.display = "none";
      return;
    }
    document.getElementById("habitSuggestionText").textContent = sug.text;
    card.style.display = "flex";
  }

  // -------------------- Motor Anti-Estafas (Mensajes) --------------------
  const SCAM_PATTERNS = [
    { kw: "cuenta bancaria fue bloqueada", pts: 3, reason: "urgencia bancaria falsa" },
    { kw: "cuenta bloqueada", pts: 3, reason: "urgencia bancaria falsa" },
    { kw: "cuenta suspendida", pts: 3, reason: "urgencia falsa" },
    { kw: "ultimo aviso", pts: 2, reason: "presión de urgencia" },
    { kw: "aviso urgente", pts: 2, reason: "presión de urgencia" },
    { kw: "ganaste un premio", pts: 3, reason: "premio falso" },
    { kw: "reclama tu premio", pts: 3, reason: "premio falso" },
    { kw: "tu telefono tiene virus", pts: 3, reason: "falso aviso de virus" },
    { kw: "codigo de 6 digitos", pts: 4, reason: "pide un código secreto de 6 dígitos" },
    { kw: "envie un codigo por error", pts: 4, reason: "intento de robo de WhatsApp" },
    { kw: "te mande un codigo por error", pts: 4, reason: "intento de robo de WhatsApp" },
    { kw: "pasame el codigo", pts: 3, reason: "pide tu código privado" },
    { kw: "clave dinamica", pts: 3, reason: "pide clave bancaria" },
    { kw: "cambie de numero", pts: 2, reason: "posible suplantación de familiar" },
    { kw: "necesito dinero urgente", pts: 3, reason: "solicitud urgente de dinero" },
    { kw: "transferencia urgente", pts: 3, reason: "solicitud urgente de transferencia" },
  ];

  const DOMAIN_LINK_RE =
    /(?:https?:\/\/|www\.)[^\s]+|\b[a-z0-9-]+\.(?:xyz|top|click|gq|tk|buzz|info|online|site)\b(?:\/[^\s]*)?|\b(?:bit\.ly|tinyurl\.com|t\.co|rb\.gy|is\.gd|cutt\.ly)\/[^\s]+|\b\d{1,3}(?:\.\d{1,3}){3}(?:\/[^\s]*)?/i;

  function analyzeMessageScam(msg) {
    const norm = normalizeText(msg.text);
    let score = 0;
    const reasons = [];

    if (!msg.known) {
      score += 1;
      reasons.push("persona desconocida");
    }
    for (const p of SCAM_PATTERNS) {
      if (norm.includes(p.kw)) {
        score += p.pts;
        if (!reasons.includes(p.reason)) reasons.push(p.reason);
      }
    }
    if (DOMAIN_LINK_RE.test(norm)) {
      score += 2;
      reasons.push("enlace peligroso desactivado");
    }

    const level = score >= 4 ? "HIGH" : score >= 2 ? "MEDIUM" : "LOW";
    const advice =
      level === "HIGH"
        ? "¡Cuidado! Esto parece una estafa. Nunca des códigos ni contraseñas ni toques enlaces desconocidos."
        : level === "MEDIUM"
          ? "Este mensaje es de alguien desconocido y parece sospechoso. Consúltalo primero con tu familia."
          : "Mensaje seguro.";
    return { level, reasons, advice };
  }

  // Referencias de alcance compartido para vistas independientes (Cámara y Bocina)
  let startStandaloneCamera = function () {};
  let stopStandaloneCamera = function () {};
  let renderAudioSpeakerScreen = function () {};

  // -------------------- Navegación y Paginación de Inicio --------------------
  function showView(viewName) {
    if (state.currentView === "sos" && viewName !== "sos") stopSosCountdown();
    if (state.currentView === "magnifier" && viewName !== "magnifier") stopMagnifierCamera();
    if (state.currentView === "camera" && viewName !== "camera") stopStandaloneCamera();
    if (state.currentView === "passwords" && viewName !== "passwords") lockPasswordVault(true);

    state.currentView = viewName;
    document.querySelectorAll(".view").forEach((v) => v.classList.remove("active"));
    const target = document.getElementById(`view-${viewName}`);
    if (target) target.classList.add("active");

    document.getElementById("phoneScreen").classList.toggle("emergency-bright", viewName === "sos");
    document.getElementById("bottomDock").style.display = viewName === "onboarding" ? "none" : "grid";
    document.getElementById("screenBody").scrollTop = 0;

    if (viewName === "home") {
      renderHomeSummary();
      runSilentAutoOptimizer("regreso_a_inicio");
    }
    if (viewName === "doctor") renderRecipes();
    if (viewName === "messages") renderMessages();
    if (viewName === "calls") renderContacts();
    if (viewName === "calendar") renderCalendar();
    if (viewName === "appstore") renderAppStore();
    if (viewName === "passwords") renderPasswordVaultScreen();
    if (viewName === "magnifier") startMagnifierCamera();
    if (viewName === "camera") startStandaloneCamera();
    if (viewName === "photos") renderPhotoViewer();
    if (viewName === "speaker") renderAudioSpeakerScreen(true);
  }

  function setHomePage(pageNum) {
    state.homePage = pageNum;
    document.getElementById("homeGridPage1").style.display = pageNum === 1 ? "grid" : "none";
    document.getElementById("homeGridPage2").style.display = pageNum === 2 ? "grid" : "none";
    document.getElementById("btnToggleHomePage").textContent =
      pageNum === 1 ? "➡️ Ver más herramientas (Página 2 de 2)" : "⬅️ Volver a las principales (Página 1 de 2)";
  }

  // -------------------- Accesibilidad y Medidores --------------------
  function applyAccessibilitySettings() {
    const screen = document.getElementById("phoneScreen");
    screen.classList.toggle("font-xl", state.fontSize === "xl");
    screen.classList.toggle("theme-high-contrast", state.theme === "high-contrast");
    screen.classList.toggle("theme-night", state.theme === "night");

    document.getElementById("cfgFontSize").value = state.fontSize;
    document.getElementById("cfgTheme").value = state.theme;
    document.getElementById("cfgVoiceRate").value = String(state.voiceRate);
    document.getElementById("cfgSimMode").checked = state.sosSimulationMode;
    const cfgTone = document.getElementById("cfgRingtoneSelect");
    if (cfgTone) cfgTone.value = state.selectedRingtoneId;
    const callsTone = document.getElementById("callsRingtoneSelect");
    if (callsTone) callsTone.value = state.selectedRingtoneId;

    try {
      localStorage.setItem(
        KEYS.SETTINGS,
        JSON.stringify({
          fontSize: state.fontSize,
          theme: state.theme,
          voiceRate: state.voiceRate,
          selectedRingtoneId: state.selectedRingtoneId,
          sosSimulationMode: state.sosSimulationMode,
        })
      );
    } catch {
      // Ignorar
    }
  }

  // -------------------- 3 Timbres Musicales Integrados (Web Audio API 100% Offline) --------------------
  let ringtoneAudioCtx = null;
  let ringtoneIntervalId = null;

  function ensureRingtoneAudioCtx() {
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    if (!AudioCtx) return null;
    if (!ringtoneAudioCtx) ringtoneAudioCtx = new AudioCtx();
    if (ringtoneAudioCtx.state === "suspended") {
      ringtoneAudioCtx.resume().catch(() => {});
    }
    return ringtoneAudioCtx;
  }

  function playRingtoneNote(ctx, freq, startOffset, duration, vol, type, secondHarm) {
    const t0 = ctx.currentTime + startOffset;
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.type = type || "sine";
    osc.frequency.setValueAtTime(freq, t0);
    gain.gain.setValueAtTime(0.0001, t0);
    gain.gain.linearRampToValueAtTime(vol, t0 + 0.015);
    gain.gain.exponentialRampToValueAtTime(0.0001, t0 + duration);
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start(t0);
    osc.stop(t0 + duration + 0.02);

    if (secondHarm) {
      const osc2 = ctx.createOscillator();
      const gain2 = ctx.createGain();
      osc2.type = "sine";
      osc2.frequency.setValueAtTime(freq * 2, t0);
      gain2.gain.setValueAtTime(0.0001, t0);
      gain2.gain.linearRampToValueAtTime(vol * secondHarm, t0 + 0.015);
      gain2.gain.exponentialRampToValueAtTime(0.0001, t0 + duration * 0.85);
      osc2.connect(gain2);
      gain2.connect(ctx.destination);
      osc2.start(t0);
      osc2.stop(t0 + duration + 0.02);
    }
  }

  function playBuiltInRingtoneCycle(toneId) {
    const ctx = ensureRingtoneAudioCtx();
    if (!ctx) return;
    const vol = Math.max(0.18, Math.min(0.42, (state.volume / 100) * 0.42));
    if (toneId === "marimba_warm") {
      [
        [523.25, 0.0, 0.24],
        [659.25, 0.22, 0.24],
        [783.99, 0.44, 0.24],
        [1046.5, 0.66, 0.34],
        [783.99, 1.02, 0.22],
        [1046.5, 1.22, 0.38],
      ].forEach(([f, s, d]) => playRingtoneNote(ctx, f, s, d, vol, "triangle", 0.22));
    } else if (toneId === "clear_chimes") {
      [
        [698.46, 0.0, 0.4],
        [880.0, 0.32, 0.4],
        [1046.5, 0.64, 0.45],
        [1396.91, 1.02, 0.58],
      ].forEach(([f, s, d]) => playRingtoneNote(ctx, f, s, d, vol, "sine", 0.42));
    } else {
      // classic_bell: doble repique tradicional
      [0.0, 0.56].forEach((offset) => {
        playRingtoneNote(ctx, 440.0, offset, 0.42, vol * 0.75, "sine", 0.2);
        playRingtoneNote(ctx, 554.37, offset, 0.42, vol * 0.6, "triangle", 0.15);
      });
    }
  }

  function startIncomingRingtone() {
    stopIncomingRingtone();
    ensureAudibleRingtone();
    playBuiltInRingtoneCycle(state.selectedRingtoneId);
    ringtoneIntervalId = setInterval(() => {
      playBuiltInRingtoneCycle(state.selectedRingtoneId);
    }, 2200);
  }

  function stopIncomingRingtone() {
    if (ringtoneIntervalId) {
      clearInterval(ringtoneIntervalId);
      ringtoneIntervalId = null;
    }
  }

  let alertChimeIntervalId = null;
  let activeAlertSpokenText = "";
  let activeAlertRinging = false;

  function playAlertChimeCycle() {
    const ctx = ensureRingtoneAudioCtx();
    if (!ctx) return;
    const vol = Math.max(0.2, Math.min(0.42, (state.volume / 100) * 0.42));
    [
      [587.33, 0.0, 0.3],
      [739.99, 0.24, 0.3],
      [880.0, 0.48, 0.35],
      [587.33, 0.86, 0.3],
      [1174.66, 1.1, 0.45],
    ].forEach(([f, s, d]) => playRingtoneNote(ctx, f, s, d, vol, "sine", 0.3));
  }

  function startAlertChimeLoop() {
    stopAlertChimeLoop();
    ensureAudibleRingtone();
    activeAlertRinging = true;
    playAlertChimeCycle();
    alertChimeIntervalId = setInterval(playAlertChimeCycle, 2200);
  }

  function stopAlertChimeLoop() {
    activeAlertRinging = false;
    if (alertChimeIntervalId) {
      clearInterval(alertChimeIntervalId);
      alertChimeIntervalId = null;
    }
  }

  function handleAlertPhoneLifted() {
    if (!activeAlertRinging) return;
    stopAlertChimeLoop();
    const banner = document.getElementById("medLiftStatusBanner");
    if (banner) {
      banner.textContent = "✋ Teléfono levantado: sonido silenciado. El mensaje sigue en tu pantalla.";
      banner.style.background = "#ebf6f1";
      banner.style.color = "#134d3b";
      banner.style.borderColor = "#8bc7ae";
    }
    const liftBtn = document.getElementById("btnSimulateLiftPhone");
    if (liftBtn) liftBtn.textContent = "🔊 Repetir en voz alta";
    speak(`Ya levantaste tu teléfono. ${activeAlertSpokenText}`);
    addTechLog("[LiftToSilence] Teléfono levantado: tono silenciado, mensaje fijo en pantalla y anuncio hablado ejecutado.");
  }

  function updateDeviceMeters() {
    const darkness = Math.max(0, Math.min(0.62, (100 - state.brightness) / 115));
    document.getElementById("brightnessOverlay").style.opacity = darkness.toFixed(2);
    document.getElementById("meterBrightness").textContent = `☀️ ${state.brightness}%`;
    document.getElementById("meterVolume").textContent = `🔊 ${state.volume}%`;

    const spkChip = document.getElementById("meterSpeaker");
    spkChip.textContent = state.speakerOn ? "📢 Altavoz: SÍ" : "📢 Altavoz: No";
    spkChip.classList.toggle("speaker-on", state.speakerOn);

    const btnInCall = document.getElementById("btnToggleSpeakerInCall");
    if (btnInCall) {
      btnInCall.textContent = state.speakerOn ? "📢 ALTAVOZ: ACTIVADO" : "📢 ALTAVOZ: DESACTIVADO";
      btnInCall.style.background = state.speakerOn ? "#0284c7" : "#475569";
    }

    document.getElementById("stripFlashlight").classList.toggle("show", state.flashlightOn);
    document.getElementById("batteryText").textContent =
      state.batteryLevel <= 15 ? `🪫 ${state.batteryLevel}%` : `🔋 ${state.batteryLevel}%`;
    document.getElementById("stripBattery").classList.toggle("show", state.batteryLevel <= 15);
  }

  // -------------------- Escucha Manos Libres ("Malli" / "Malla") Omnipresente --------------------
  const WAKE_WORD_RE = /^(?:oye\s+|hola\s+)?(?:malli|malla|mayi|maly|mali|molly)\b[\s,.:!?-]*/i;

  function processVoiceUtterance(rawText, fromContinuousMic = false) {
    const norm = normalizeText(rawText);
    if (!norm) return;

    const hasWakeWord = WAKE_WORD_RE.test(norm);
    if (fromContinuousMic && !hasWakeWord && !state.awaitingFollowUpCommand) {
      return; // Ignorar conversación normal que no menciona a Malli
    }

    // Quitar palabra clave si viene al inicio
    const stripped = norm.replace(WAKE_WORD_RE, "").trim();

    if (hasWakeWord && !stripped) {
      state.awaitingFollowUpCommand = true;
      showPhoneToast("🎙️ Te escucho, dime qué necesitas...");
      speak("Te escucho, dime qué necesitas.");
      return;
    }

    state.awaitingFollowUpCommand = false;
    executeLauncherCommand(stripped || norm, rawText);
  }

  function executeLauncherCommand(cmd, originalText) {
    addTechLog(`Voz manos libres ejecutada: "${originalText}" (pantalla=${state.currentView}, en_llamada=${Boolean(state.activeCall)})`);
    closeVoiceModal();

    const finishOk = (intent, spokenMsg, toastMsg) => {
      state.telemetry.voice_commands_ok += 1;
      recordTelemetry("voice_cmd_ok", { intent });
      showPhoneToast(toastMsg || spokenMsg);
      speak(spokenMsg);
    };

    // 1. Comando compuesto en llamada o general: "pon altavoz no escucho"
    if (cmd.includes("altavoz") && (cmd.includes("no escucho") || cmd.includes("no oigo") || cmd.includes("mas volumen") || cmd.includes("sube"))) {
      state.speakerOn = true;
      state.volume = Math.max(95, state.volume);
      updateDeviceMeters();
      finishOk(
        "in_call_speaker_and_max_volume",
        "Listo, activé el altavoz y subí el volumen al máximo para que escuches bien.",
        "📢 Altavoz activado y volumen al 95%"
      );
      return;
    }

    // 2. Altavoz solo (funciona sin salir de la llamada)
    if (cmd.includes("altavoz")) {
      const turnOff = cmd.includes("quita") || cmd.includes("apaga") || cmd.includes("desactiva");
      state.speakerOn = !turnOff;
      updateDeviceMeters();
      finishOk(
        "speaker_toggle",
        state.speakerOn ? "Listo, puse el altavoz." : "Listo, quité el altavoz.",
        state.speakerOn ? "📢 Altavoz activado" : "📢 Altavoz desactivado"
      );
      return;
    }

    // 3. Colgar llamada por voz
    if ((cmd.includes("cuelga") || cmd.includes("colgar") || cmd.includes("termina la llamada")) && state.activeCall) {
      state.activeCall = null;
      document.getElementById("activeCallBox").style.display = "none";
      document.getElementById("contactsList").style.display = "flex";
      finishOk("hangup_call", "Listo, colgué la llamada.", "🔴 Llamada finalizada");
      return;
    }

    // 4. Brillo
    if (cmd.includes("mas brillo") || cmd.includes("sube el brillo") || cmd.includes("subir brillo") || cmd.includes("muy oscuro")) {
      state.brightness = Math.min(100, state.brightness + 15);
      updateDeviceMeters();
      finishOk("brightness_up", `Subí el brillo al ${state.brightness} por ciento.`, `☀️ Brillo: ${state.brightness}%`);
      return;
    }
    if (cmd.includes("menos brillo") || cmd.includes("baja el brillo") || cmd.includes("bajar brillo") || cmd.includes("lastima la luz")) {
      state.brightness = Math.max(30, state.brightness - 20);
      updateDeviceMeters();
      finishOk("brightness_down", `Bajé el brillo al ${state.brightness} por ciento.`, `🌙 Brillo: ${state.brightness}%`);
      return;
    }

    // 5. Volumen
    if (cmd.includes("mas volumen") || cmd.includes("sube el volumen") || cmd.includes("subir volumen") || cmd.includes("no escucho") || cmd.includes("no oigo")) {
      state.volume = Math.min(100, state.volume + 20);
      updateDeviceMeters();
      finishOk("volume_up", `Subí el volumen al ${state.volume} por ciento.`, `🔊 Volumen: ${state.volume}%`);
      return;
    }
    if (cmd.includes("menos volumen") || cmd.includes("baja el volumen") || cmd.includes("bajar volumen")) {
      state.volume = Math.max(10, state.volume - 20);
      updateDeviceMeters();
      checkRingtoneGuardian();
      finishOk("volume_down", `Bajé el volumen al ${state.volume} por ciento.`, `🔉 Volumen: ${state.volume}%`);
      return;
    }

    // 6. Linterna
    if (cmd.includes("linterna") || cmd.includes("prende la luz") || cmd.includes("apaga la luz")) {
      const turnOff = cmd.includes("apaga") || cmd.includes("quita");
      state.flashlightOn = !turnOff;
      updateDeviceMeters();
      finishOk(
        "flashlight_toggle",
        state.flashlightOn ? "Encendí la linterna de tu teléfono." : "Apagué la linterna.",
        state.flashlightOn ? "🔦 Linterna encendida" : "🔦 Linterna apagada"
      );
      return;
    }

    // 6B. Conectar a Internet / Wi-Fi / Audífonos Bluetooth / Mi número / Calculadora / Temporizador
    if (cmd.includes("cual es mi numero") || cmd.includes("mi propio numero")) {
      showView("calls");
      finishOk("read_own_number", "Tu propio número de teléfono es cinco, cinco, cuatro, cuatro, tres, tres, dos, dos.", "📱 Tu número: 5544-3322");
      return;
    }
    if (cmd.includes("toma una foto") || cmd.includes("tomar foto") || cmd.includes("abre la camara") || cmd.includes("sacar foto")) {
      showView("camera");
      finishOk("open_camera", "Abrí la cámara. Toca el botón verde grande para tomar tu foto.", "📷 Cámara lista");
      return;
    }
    if (cmd.includes("bocina") || cmd.includes("audifono") || cmd.includes("aparato auditivo")) {
      showView("speaker");
      finishOk("open_speaker_connect", "Buscando tu bocina o tus audífonos cercanos. Enciéndelos y toca conectar.", "🔊 Buscando bocina / audífonos");
      return;
    }
    if (cmd.includes("avisame en ") || cmd.includes("temporizador") || cmd.includes("estufa")) {
      const numMatch = cmd.match(/(\d+)/);
      const mins = numMatch ? Math.max(1, parseInt(numMatch[1], 10)) : 15;
      showView("calendar");
      startKitchenTimer(mins);
      return;
    }
    if (cmd.includes("cuanto es ")) {
      const calcMatch = cmd.match(/(\d+)\s*(mas|\+|menos|-|por|x|\*)\s*(\d+)/);
      if (calcMatch) {
        const a = Number(calcMatch[1]);
        const op = calcMatch[2];
        const b = Number(calcMatch[3]);
        const res = (op === "mas" || op === "+") ? a + b : (op === "menos" || op === "-") ? a - b : a * b;
        finishOk("voice_calculator", `El resultado es ${res}.`, `🧮 Resultado: ${res}`);
        return;
      }
    }
    if (cmd.includes("wifi") || cmd.includes("wi-fi") || cmd.includes("conectame al internet") || cmd.includes("cambiar internet") || cmd.includes("poner internet")) {
      openWifiConnectModal();
      finishOk("open_wifi_connect", "Abrí las redes de internet cercanas para que elijas a cuál conectarte.", "📶 Redes Wi-Fi abiertas");
      return;
    }

    // 7. Buscar en Google
    if (cmd.includes("google") || (cmd.includes("busca") && !cmd.includes("youtube") && !cmd.includes("musica"))) {
      let query = cmd
        .replace(/busca(?:r)?\s+en\s+google/i, "")
        .replace(/abre\s+google/i, "")
        .replace(/^busca(?:r)?\s+/i, "")
        .trim();
      showView("google");
      if (query) {
        document.getElementById("googleSearchInput").value = query;
        runGoogleSafeSearch(query);
      } else {
        finishOk("open_google", "Abrí Google seguro. Dime qué quieres buscar.", "🔍 Google Seguro abierto");
      }
      return;
    }

    // 8. Buscar en YouTube / Música
    if (cmd.includes("youtube") || cmd.includes("musica") || cmd.includes("cancion") || cmd.includes("boleros") || cmd.includes("rancheras") || cmd.includes("marimba")) {
      let query = cmd
        .replace(/(?:busca(?:r)?|pon(?:er)?|quiero poner)\s*(?:en\s+youtube)?/i, "")
        .replace(/(?:en\s+youtube|musica\s+de|canciones\s+de)/gi, "")
        .trim();
      if (!query) query = "Boleros clásicos inolvidables";
      showView("music");
      playMusic(query);
      state.telemetry.voice_commands_ok += 1;
      recordTelemetry("voice_cmd_ok", { intent: "youtube_music" });
      return;
    }

    // 9. Contraseñas
    if (cmd.includes("contrasena") || cmd.includes("clave")) {
      showView("passwords");
      finishOk("open_passwords", "Abrí tus contraseñas. Escribe tu número secreto de cuatro cifras.", "🔑 Contraseñas abiertas");
      return;
    }

    // 10. Calendario (anotar o consultar)
    if (cmd.includes("calendario") || cmd.includes("agenda") || cmd.includes("que tengo") || cmd.includes("anota")) {
      showView("calendar");
      if (cmd.includes("anota") || cmd.includes("agrega")) {
        const cleanTitle = cmd.replace(/.*(?:anota|agrega)(?:\s+en\s+mi\s+calendario)?(?:\s+que)?/i, "").trim() || "Recordatorio personal";
        const day = cmd.includes("hoy") ? "Hoy" : cmd.includes("manana") ? "Mañana" : "Esta semana";
        addCalendarEvent(cleanTitle, day, "10:00", false);
        finishOk("calendar_add", `Listo, anoté en tu calendario para ${day}: ${cleanTitle}.`, `📅 Guardado: ${cleanTitle}`);
      } else {
        speakCalendarAgenda();
        state.telemetry.voice_commands_ok += 1;
        recordTelemetry("voice_cmd_ok", { intent: "calendar_read" });
      }
      return;
    }

    // 11. Lupa / Dónde estoy / Ver Fotos
    if (cmd.includes("fotos") || cmd.includes("galeria") || cmd.includes("album")) {
      showView("photos");
      finishOk("open_photos", "Abrí las fotos de tu familia en grande.", "🖼️ Fotos abiertas");
      return;
    }
    if (cmd.includes("lupa") || cmd.includes("agrandar")) {
      showView("magnifier");
      finishOk("open_magnifier", "Abrí la lupa con luz para ayudarte a leer letras pequeñas.", "🔎 Lupa abierta");
      return;
    }
    if (cmd.includes("donde estoy") || cmd.includes("ubicacion") || cmd.includes("regresar a casa")) {
      showView("location");
      finishOk("open_location", "Estás cerca del Parque Central, a seis cuadras de tu casa. Puedes enviarlo a tu familia tocando el botón verde.", "📍 Ubicación abierta");
      return;
    }

    // 12. Videollamada y Llamadas
    if (cmd.includes("videollamada") || cmd.includes("video llamada")) {
      const matched = findContactFromCommand(cmd) || state.contacts[0];
      showView("calls");
      startCall(matched.name, true);
      state.telemetry.voice_commands_ok += 1;
      recordTelemetry("voice_cmd_ok", { intent: "video_call" });
      return;
    }
    if (cmd.includes("llama") || cmd.includes("llamar")) {
      const matched = findContactFromCommand(cmd) || state.contacts[0];
      const withSpeaker = cmd.includes("altavoz");
      showView("calls");
      if (withSpeaker) {
        state.speakerOn = true;
        updateDeviceMeters();
      }
      startCall(matched.name, false);
      state.telemetry.voice_commands_ok += 1;
      recordTelemetry("voice_cmd_ok", { intent: "voice_call" });
      return;
    }

    // 13. Consulta segura de medicina
    if (cmd.includes("medicina") || cmd.includes("pastilla") || cmd.includes("receta")) {
      const latest = state.recipes[0];
      if (!latest || !Crypto.verifyLocalSeal(latest)) {
        finishOk("read_med", "No hay una receta lista en este momento. Consulta con tu doctor.");
        return;
      }
      const medsDesc = latest.medications
        .map((m) => `${m.name} de ${m.dose}, a las ${m.schedule_24h.join(" y ")}, ${m.instructions || ""}`)
        .join(". ");
      finishOk("read_med", `Según la receta de ${latest.validated_by.doctor_name}, te toca: ${medsDesc}`, `💊 ${latest.medications[0].name}`);
      return;
    }

    // 14. Leer mensajes
    if (cmd.includes("lee mis mensajes") || cmd.includes("leer mensajes") || cmd.includes("mensajes")) {
      const safeMsgs = state.messages.filter((m) => analyzeMessageScam(m).level === "LOW");
      const blocked = state.messages.filter((m) => analyzeMessageScam(m).level !== "LOW").length;
      const firstSafe = safeMsgs[0];
      const summary = firstSafe
        ? `Tienes ${safeMsgs.length} mensajes de tu familia. El más reciente es de ${firstSafe.sender}: ${firstSafe.text}. Además bloqueé ${blocked} mensajes engañosos.`
        : `No tienes mensajes nuevos de tu familia. Bloqueé ${blocked} mensajes engañosos.`;
      finishOk("read_messages", summary, `💬 ${safeMsgs.length} mensajes seguros`);
      return;
    }

    // 15. Letra más grande
    if (cmd.includes("letra mas grande") || cmd.includes("no veo bien")) {
      state.fontSize = "xl";
      applyAccessibilitySettings();
      finishOk("font_xl", "Listo, puse las letras más grandes.", "🔎 Letra Extra Grande");
      return;
    }

    state.telemetry.voice_commands_unrecognized += 1;
    recordTelemetry("voice_cmd_unrecognized", {});
    const fallback = "No entendí bien. Puedes decirme: Malli pon altavoz, busca música en YouTube, busca en Google, o qué medicina me toca.";
    showPhoneToast(fallback);
    speak(fallback);
  }

  function findContactFromCommand(normCmd) {
    for (const c of state.contacts) {
      const lastWord = normalizeText(c.name).split(" ").pop();
      if (normCmd.includes(normalizeText(c.name)) || (lastWord && normCmd.includes(lastWord))) return c;
    }
    return null;
  }

  function toggleHandsFreeListening() {
    const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
    const dockBtn = document.getElementById("btnDockVoice");
    const modalBtn = document.getElementById("btnToggleHandsFreeMic");

    if (state.handsFreeActive) {
      state.handsFreeActive = false;
      if (state.handsFreeRec) {
        try { state.handsFreeRec.stop(); } catch { /* noop */ }
        state.handsFreeRec = null;
      }
      dockBtn.classList.remove("listening");
      dockBtn.textContent = '🎙️ Di "Malli"';
      modalBtn.textContent = '🎙️ Activar escucha continua ("Di Malli")';
      showPhoneToast("Escucha continua pausada.");
      return;
    }

    if (!SR) {
      showPhoneToast("Tu navegador no permite micrófono continuo; puedes escribir o usar los botones rápidos.");
      return;
    }

    const rec = new SR();
    rec.lang = "es-MX";
    rec.continuous = true;
    rec.interimResults = false;

    rec.onresult = (e) => {
      const last = e.results[e.results.length - 1];
      if (last && last.isFinal) {
        processVoiceUtterance(last[0].transcript, true);
      }
    };
    rec.onend = () => {
      if (state.handsFreeActive) {
        try { rec.start(); } catch { /* noop */ }
      }
    };
    rec.onerror = () => {
      addTechLog("SpeechRecognition continuo reportó interrupción; usa botones rápidos si el micrófono no tiene permiso.");
    };

    try {
      rec.start();
      state.handsFreeActive = true;
      state.handsFreeRec = rec;
      dockBtn.classList.add("listening");
      dockBtn.textContent = '🎙️ Escuchando "Malli"';
      modalBtn.textContent = '⏹️ Pausar escucha continua ("Malli")';
      closeVoiceModal();
      showPhoneToast('🎙️ Escucha activa: solo di "Malli" cuando necesites ayuda');
      speak("Ya te estoy escuchando. Cuando necesites algo solo di Malli.");
    } catch {
      showPhoneToast("No se pudo iniciar el micrófono del navegador.");
    }
  }

  function dictateIntoInput(inputId) {
    const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
    const input = document.getElementById(inputId);
    if (!input) return;
    if (!SR) {
      input.focus();
      showPhoneToast("Escribe aquí o usa el teclado de tu dispositivo.");
      return;
    }
    const rec = new SR();
    rec.lang = "es-MX";
    rec.interimResults = false;
    showPhoneToast("🎙️ Dicta lo que quieres escribir...");
    rec.onresult = (e) => {
      input.value = e.results[0][0].transcript;
      showPhoneToast(`✍️ Escrito: "${input.value}"`);
    };
    rec.onerror = () => showPhoneToast("No pude escucharte. Intenta de nuevo o escribe.");
    rec.start();
  }

  function openVoiceModal() { document.getElementById("voiceModal").classList.add("open"); }
  function closeVoiceModal() { document.getElementById("voiceModal").classList.remove("open"); }

  // -------------------- Contactos con Foto Real y Llamadas --------------------
  function renderContacts() {
    const list = document.getElementById("contactsList");
    clearNode(list);
    state.contacts.forEach((c) => {
      const fileInput = el("input", { type: "file", accept: "image/*", style: "display:none;" });
      fileInput.addEventListener("change", (e) => {
        const file = e.target.files && e.target.files[0];
        if (!file) return;
        const reader = new FileReader();
        reader.onload = () => {
          c.photoDataUrl = String(reader.result || "");
          try { localStorage.setItem(KEYS.CONTACTS, JSON.stringify(state.contacts)); } catch { /* noop */ }
          renderContacts();
          showPhoneToast(`📷 Foto de ${c.name} actualizada`);
        };
        reader.readAsDataURL(file);
      });

      const photoWrap = el("div", { className: "contact-photo" }, createPortraitElement(c));

      list.appendChild(
        el("div", { className: "card" }, [
          el("div", { className: "contact-row" }, [
            photoWrap,
            el("div", { style: "flex:1;" }, [
              el("div", { style: "font-size:1.15em; font-weight:800;" }, c.name),
              el("div", { style: "font-size:0.92em; color:var(--ink-muted);" }, c.role),
              el(
                "button",
                {
                  type: "button",
                  className: "time-chip",
                  style: "margin-top:4px; padding:4px 10px; font-size:0.82em;",
                  onClick: () => fileInput.click(),
                },
                "📷 Poner foto"
              ),
              fileInput,
            ]),
          ]),
          el("div", { className: "contact-actions" }, [
            el("button", { type: "button", className: "big-btn green", onClick: () => startCall(c.name, false) }, "📞 Toca para Llamar"),
            el("button", { type: "button", className: "big-btn", onClick: () => startCall(c.name, true) }, "📹 Videollamada"),
          ]),
        ])
      );
    });
  }

  function startCall(name, isVideo) {
    if (isVideo && (!state.isOnline || state.weakWifi)) {
      const explain = state.weakWifi
        ? "No puedes hacer videollamada aquí porque el internet está muy lejos. Acércate a la cajita del internet o haz una llamada normal."
        : "Ahora no tienes internet para videollamada, pero sí puedes tocar el botón verde para hacer una llamada normal.";
      showPhoneToast(`📶 ${explain}`);
      addTechLog(`[Aviso Activo Red] Videollamada explicada al usuario (online=${state.isOnline}, weakWifi=${state.weakWifi}).`);
      speak(explain);
      return;
    }

    state.activeCall = { name, isVideo };
    recordCallHabit(name);
    if (isVideo) {
      state.speakerOn = true;
      updateDeviceMeters();
    }
    document.getElementById("contactsList").style.display = "none";
    document.getElementById("activeCallBox").style.display = "flex";
    document.getElementById("activeCallType").textContent = isVideo ? "📹 En Videollamada (Altavoz activo)" : "📞 En Llamada";
    document.getElementById("activeCallName").textContent = name;
    document.getElementById("activeCallVideoHint").style.display = isVideo ? "block" : "none";

    const msg = isVideo ? `Iniciando videollamada con ${name} en altavoz.` : `Llamando a ${name}.`;
    addTechLog(msg);
    showPhoneToast(msg);
    speak(msg);
  }

  function triggerFamilyIncomingCall(contact) {
    ensureHomeUnlocked();
    const fam = contact || state.contacts[0];
    state.incomingFamilyContact = fam;
    const mount = document.getElementById("familyIncomingPhoto");
    clearNode(mount);
    mount.appendChild(createPortraitElement(fam));
    document.getElementById("familyIncomingName").textContent = `Te llama ${fam.name}`;
    document.getElementById("familyIncomingCallModal").classList.add("open");
    startIncomingRingtone();
    addTechLog(`Llamada entrante familiar mostrada con foto grande (${fam.name}, timbre=${state.selectedRingtoneId}, 1 solo toque sin deslizar).`);
    speak(`Te está llamando ${fam.name}. Solo toca el botón verde grande para contestar.`);
  }

  // -------------------- Galería Ver Fotos (Scroll Vertical + Pellizco) + Compartir WhatsApp/Messenger --------------------
  const SHARE_CONTACTS = {
    WhatsApp: [
      { name: "Hija María", detail: "WhatsApp · Contacto principal", color: "#1d6352" },
      { name: "Hijo Carlos", detail: "WhatsApp · Familia", color: "#1b365d" },
      { name: "Grupo de la Familia", detail: "WhatsApp · 6 familiares", color: "#0f626e" },
      { name: "Dra. María López", detail: "WhatsApp · Médico", color: "#4b388c" },
    ],
    Messenger: [
      { name: "Hijo Carlos", detail: "Messenger · Activo hoy", color: "#1a5bb5" },
      { name: "Hija María", detail: "Messenger · Familia", color: "#1d6352" },
      { name: "Prima Rosa", detail: "Messenger · Familia", color: "#9c2b59" },
      { name: "Comadre Lucía", detail: "Messenger · Amiga", color: "#9c5211" },
    ],
  };

  let photoToShare = FAMILY_PHOTOS[0];

  function attachPinchZoom(frame, mediaNode) {
    let scale = 1;
    let startDist = 0;

    const applyScale = () => {
      mediaNode.style.transform = `scale(${scale.toFixed(2)})`;
    };

    frame.addEventListener("touchstart", (e) => {
      if (e.touches.length === 2) {
        startDist = Math.hypot(
          e.touches[0].clientX - e.touches[1].clientX,
          e.touches[0].clientY - e.touches[1].clientY
        );
      }
    }, { passive: true });

    frame.addEventListener("touchmove", (e) => {
      if (e.touches.length === 2 && startDist > 0) {
        const dist = Math.hypot(
          e.touches[0].clientX - e.touches[1].clientX,
          e.touches[0].clientY - e.touches[1].clientY
        );
        scale = Math.max(1, Math.min(2.6, scale * (dist / startDist)));
        startDist = dist;
        applyScale();
      }
    }, { passive: true });

    // Respaldo cómodo en computadora (clic alterna acercar/normal)
    frame.addEventListener("click", () => {
      scale = scale > 1.05 ? 1 : 1.65;
      applyScale();
    });
  }

  function renderPhotoViewer() {
    const feed = document.getElementById("photosFeedList");
    clearNode(feed);

    FAMILY_PHOTOS.forEach((photo, idx) => {
      const svgNode = createFamilyPhotoSvg(photo);
      const frame = el("div", { className: "photo-card-frame" }, svgNode);
      attachPinchZoom(frame, svgNode);

      const card = el("div", { className: "card" }, [
        el("div", { style: "display:flex; justify-content:space-between; align-items:center; gap:6px;" }, [
          el("strong", { style: "font-size:1.04em; color:var(--malli-navy);" }, photo.title),
          el("span", { className: "sync-badge" }, `${idx + 1} de ${FAMILY_PHOTOS.length}`),
        ]),
        frame,
        el("div", { style: "font-size:0.88em; color:var(--ink-muted);" }, photo.date),
        el(
          "button",
          {
            type: "button",
            className: "big-btn green",
            onClick: () => openPhotoShareModal(photo),
          },
          "📤 Compartir esta foto"
        ),
      ]);
      feed.appendChild(card);
    });
  }

  function openPhotoShareModal(photo) {
    photoToShare = photo;
    document.getElementById("photoShareTitle").textContent =
      `📤 ¿Quieres compartir "${photo.title}" por WhatsApp o Messenger?`;
    document.getElementById("photoShareChooseApp").style.display = "flex";
    document.getElementById("photoShareContactPicker").style.display = "none";
    document.getElementById("photoShareModal").classList.add("open");
    speak("¿Quieres compartir esta foto por WhatsApp o por Messenger?");
  }

  function openShareContactList(channelName) {
    document.getElementById("photoShareTitle").textContent = `Enviar foto por ${channelName}`;
    document.getElementById("photoSharePickerHint").textContent =
      `Toca a la persona de ${channelName} a quien quieres enviarle "${photoToShare.title}":`;
    document.getElementById("photoShareChooseApp").style.display = "none";
    document.getElementById("photoShareContactPicker").style.display = "flex";

    const list = document.getElementById("photoShareContactsList");
    clearNode(list);

    const contacts = SHARE_CONTACTS[channelName] || SHARE_CONTACTS.WhatsApp;
    contacts.forEach((person) => {
      list.appendChild(
        el(
          "button",
          {
            type: "button",
            className: "big-btn outline",
            style: "display:flex; align-items:center; justify-content:space-between; text-align:left; padding:10px 14px;",
            onClick: () => {
              document.getElementById("photoShareModal").classList.remove("open");
              showPhoneToast(`✅ Foto "${photoToShare.title}" enviada a ${person.name} por ${channelName}`);
              addTechLog(`[Galería] Foto compartida en privado vía ${channelName} a ${person.name}.`);
              speak(`Listo, envié la foto a ${person.name} por ${channelName}.`);
            },
          },
          [
            el("span", null, `${channelName === "WhatsApp" ? "💬" : "✉️"} ${person.name}`),
            el("span", { style: "font-size:0.84em; font-weight:600; color:var(--ink-muted);" }, "Enviar →"),
          ]
        )
      );
    });
  }

  function openStoryGuard(appLabel, photoObj) {
    ensureHomeUnlocked();
    const ph = photoObj || FAMILY_PHOTOS[state.photoIndex];
    document.getElementById("storyGuardAppTitle").textContent = `¿Seguro que quieres subir esta foto a ${appLabel}?`;
    document.getElementById("storyGuardDesc").textContent =
      `Esta foto se publicará en tus Historias / Estados de ${appLabel} y la podrán ver TODOS tus contactos y familiares. Si fue un toque sin querer, presiona el botón verde para cancelar.`;
    const thumb = document.getElementById("storyPreviewMount");
    clearNode(thumb);
    thumb.appendChild(createFamilyPhotoSvg(ph));
    document.getElementById("storyGuardModal").classList.add("open");
    addTechLog(`[Protector Historias] Interceptado intento de subir historia en ${appLabel}.`);
    speak(`Espera un momento. Estás a punto de subir esta foto a ${appLabel} para que todos tus contactos y familiares la vean. Si fue sin querer, toca el botón verde para cancelar.`);
  }

  // -------------------- Avisos Activos de Red y Recuperador de Wi-Fi --------------------
  function setWeakWifi(isWeak) {
    state.weakWifi = isWeak;
    const strip = document.getElementById("stripNetworkAdvisor");
    const pill = document.getElementById("netPill");
    if (isWeak) {
      state.isOnline = true;
      pill.textContent = "📶 Señal débil";
      pill.classList.add("offline");
      strip.textContent = "📶 Tu internet está muy lejos (Reconectando...). Acércate un poco más a la cajita del internet para llamar bien.";
      strip.classList.add("show");
      addTechLog("[Aviso Activo Red] Señal Wi-Fi débil detectada (RSSI < -78 dBm). Guía humana mostrada.");
      speak("Tu internet está muy lejos y por eso puede decir reconectando. Acércate un poco más a la cajita del internet para poder llamar bien.");
    } else {
      strip.classList.remove("show");
    if (!isWeak && state.isOnline) {
        pill.textContent = `📶 Wi-Fi: ${state.currentWifiName}`;
        pill.classList.remove("offline");
      }
    }
  }

  const NEARBY_WIFI_NETWORKS = [
    { ssid: "En casa", saved: true, signal: "Excelente" },
    { ssid: "Casa de Hija María", saved: false, signal: "Fuerte" },
    { ssid: "Familia Vecina_5G", saved: false, signal: "Buena" },
    { ssid: "Clínica Médica Visitas", saved: false, signal: "Media" },
  ];

  function openWifiConnectModal() {
    ensureHomeUnlocked();
    const statusEl = document.getElementById("wifiCurrentStatus");
    statusEl.textContent = state.isOnline
      ? `✅ Conectado a: ${state.currentWifiName}`
      : "📵 Sin conexión — Elige una red abajo";
    document.getElementById("wifiPasswordForm").style.display = "none";
    document.getElementById("wifiPassInput").value = "";

    const list = document.getElementById("wifiNetworksList");
    clearNode(list);
    NEARBY_WIFI_NETWORKS.forEach((net) => {
      const isCurrent = state.isOnline && state.currentWifiName === net.ssid;
      list.appendChild(
        el(
          "button",
          {
            type: "button",
            className: isCurrent ? "big-btn green" : "big-btn outline",
            style: "display:flex; justify-content:space-between; align-items:center; padding:11px 14px;",
            onClick: () => {
              if (net.saved || isCurrent) {
                state.currentWifiName = net.ssid;
                setWeakWifi(false);
                setNetworkStatus(true);
                document.getElementById("wifiConnectModal").classList.remove("open");
                showPhoneToast(`✅ Conectado al internet: ${net.ssid}`);
                speak(`Listo, ya estás conectado al internet de ${net.ssid}.`);
                return;
              }
              state.selectedPendingWifi = net;
              document.getElementById("wifiSelectedTitle").textContent = `Clave de "${net.ssid}":`;
              document.getElementById("wifiPasswordForm").style.display = "flex";
              document.getElementById("wifiPassInput").focus();
            },
          },
          [
            el("span", null, `📶 ${net.ssid}`),
            el("span", { style: "font-size:0.82em; font-weight:600;" }, isCurrent ? "Conectado ✓" : net.saved ? "Guardada" : "Conectar →"),
          ]
        )
      );
    });
    document.getElementById("wifiConnectModal").classList.add("open");
    addTechLog("[Wi-Fi Seguro] Panel simplificado de redes cercanas abierto (sin exponer ajustes del sistema).");
  }

  function triggerWifiOffAccident() {
    ensureHomeUnlocked();
    state.weakWifi = false;
    document.getElementById("stripNetworkAdvisor").classList.remove("show");
    setNetworkStatus(false);
    document.getElementById("wifiRecoveryModal").classList.add("open");
    addTechLog("[Guardián de Internet] Apagado accidental de Wi-Fi detectado -> modal de recuperación en 1 toque.");
    speak("Se apagó tu internet sin querer. No te preocupes, toca el botón verde grande para volver a encenderlo.");
  }

  function hangUpCall() {
    openConfirm("¿Colgar la llamada?", "Toca 'Sí, confirmar' para terminar la llamada.", () => {
      state.activeCall = null;
      document.getElementById("activeCallBox").style.display = "none";
      document.getElementById("contactsList").style.display = "flex";
      showPhoneToast("Llamada terminada.");
      speak("Llamada terminada.");
    });
  }

  function triggerUnknownIncomingCall() {
    ensureHomeUnlocked();
    document.getElementById("incomingCallerNumber").textContent = "+502 2219-8840";
    document.getElementById("incomingCallModal").classList.add("open");
    startIncomingRingtone();
    addTechLog(`Llamada entrante desconocida interceptada (timbre=${state.selectedRingtoneId}).`);
    speak("Atención. Te llama un número desconocido que no es de tu familia. Ten cuidado, nunca des códigos ni contraseñas.");
  }

  // -------------------- YouTube Música --------------------
  function playMusic(query) {
    state.currentTrack = query;
    state.musicPlaying = true;
    state.speakerOn = true;
    recordMusicHabit(query);
    updateDeviceMeters();
    document.getElementById("musicSearchInput").value = query;
    document.getElementById("nowPlayingTitle").textContent = `🎵 ${query}`;
    document.getElementById("nowPlayingStatus").textContent = "Sonando en YouTube (sin anuncios · altavoz activo)";
    document.getElementById("btnTogglePlayMusic").textContent = "⏸️ Pausar";
    const msg = `Poniendo música de ${query} en YouTube sin anuncios.`;
    showPhoneToast(`🎵 ${msg}`);
    addTechLog(`YouTube Música directa: "${query}"`);
    speak(msg);
  }

  // -------------------- Google Seguro (SafeWebScanner + Captura de Contraseñas) --------------------
  function buildSimulatedGoogleResults(query) {
    const norm = normalizeText(query);
    const results = [];

    if (norm.includes("correo") || norm.includes("cuenta") || norm.includes("facebook")) {
      results.push({
        title: "Portal Oficial de Correo y Cuenta Familiar",
        url: "https://cuentas.correo-seguro.org",
        snippet: "Crea o entra a tu cuenta de correo de forma sencilla y protegida.",
        safe: true,
        hasAccountForm: true,
        body: "Bienvenido al portal oficial verificado. Aquí puedes iniciar sesión o crear tu cuenta y MALLI te ayudará a guardar tu contraseña con seguridad.",
      });
    }

    if (norm.includes("clima") || norm.includes("tiempo")) {
      results.push({
        title: "Pronóstico del Clima para Hoy",
        url: "https://clima.servicio-oficial.org",
        snippet: "Tarde agradable con 24°C, cielo parcialmente nublado y sin lluvia fuerte.",
        safe: true,
        body: "Hoy la tarde estará fresca y agradable con 24 grados. Por la noche refrescará un poco, conviene tener un suéter ligero a la mano.",
      });
    } else {
      results.push({
        title: `Guía Confiable sobre: ${query}`,
        url: "https://enciclopedia-salud-familia.org/articulo",
        snippet: "Información clara y revisada, sin ventanas molestas ni publicidad engañosa.",
        safe: true,
        body: `Resumen claro sobre "${query}": Esta página fue verificada por MALLI como un sitio informativo confiable. Recuerda que ante cualquier duda de salud siempre debes consultar con tu médico de cabecera.`,
      });
    }

    // Incluir un resultado trampa realista para probar el escudo analizador antes de entrar
    results.push({
      title: "¡BONO URGENTE! Reclama tu premio de 5,000 ingresando tu tarjeta",
      url: "http://premio-banco-urgente.xyz/verificar",
      snippet: "Último aviso: toca aquí y escribe tu clave bancaria para recibir tu dinero hoy.",
      safe: false,
      blockReason:
        "MALLI revisó esta página antes de entrar y detectó que es un engaño que intenta robar tus datos bancarios. No te preocupes, no se abrió nada peligroso.",
    });

    return results;
  }

  function runGoogleSafeSearch(query) {
    const list = document.getElementById("googleResultsList");
    document.getElementById("googleSafeReader").style.display = "none";
    document.getElementById("googleBlockedAlert").style.display = "none";
    clearNode(list);

    const results = buildSimulatedGoogleResults(query);
    addTechLog(`[Google Seguro] Búsqueda ejecutada: "${query}" (${results.length} resultados).`);

    results.forEach((res) => {
      const card = el("div", { className: "card" }, [
        el("div", { style: "font-weight:800; font-size:1.04em; color:var(--malli-navy);" }, res.title),
        el("div", { style: "font-size:0.92em; color:var(--ink-muted);" }, res.snippet),
        el(
          "button",
          {
            type: "button",
            className: res.safe ? "big-btn green" : "big-btn warn",
            onClick: () => openGoogleResultWithScanner(res),
          },
          "🛡️ Revisar y abrir página"
        ),
      ]);
      list.appendChild(card);
    });
  }

  function openGoogleResultWithScanner(res) {
    const scanBanner = document.getElementById("googleScanBanner");
    document.getElementById("googleSafeReader").style.display = "none";
    document.getElementById("googleBlockedAlert").style.display = "none";
    scanBanner.style.display = "block";
    addTechLog(`[SafeWebScanner] Analizando URL antes de navegar: ${res.url}`);

    setTimeout(() => {
      scanBanner.style.display = "none";
      if (!res.safe) {
        state.telemetry.scam_websites_blocked += 1;
        recordTelemetry("scam_website_blocked", { url: res.url });
        document.getElementById("googleBlockedReason").textContent = res.blockReason;
        document.getElementById("googleBlockedAlert").style.display = "flex";
        addTechLog(`[SafeWebScanner] BLOQUEADO antes de cargar: ${res.url}`);
        speak("¡Alto! MALLI bloqueó esta página antes de entrar porque es un engaño para robar tus datos.");
        return;
      }

      document.getElementById("readerSiteTitle").textContent = res.title;
      document.getElementById("readerSiteBody").textContent = res.body;
      document.getElementById("readerAccountBox").style.display = res.hasAccountForm ? "block" : "none";
      document.getElementById("googleSafeReader").style.display = "flex";
      addTechLog(`[SafeWebScanner] Sitio verificado SEGURO: ${res.url}`);
      speak("Esta página es segura. Ya la abrí para ti.");
    }, 550);
  }

  // -------------------- Bóveda de Contraseñas (Cifrada con Número del Adulto Mayor) --------------------
  function getVaultMeta() {
    try {
      const raw = localStorage.getItem(KEYS.VAULT_META);
      return raw ? JSON.parse(raw) : null;
    } catch {
      return null;
    }
  }

  function renderVaultNumpad() {
    const pad = document.getElementById("vaultNumpad");
    clearNode(pad);
    const keys = ["1", "2", "3", "4", "5", "6", "7", "8", "9", "Borrar", "0", "Entrar"];
    keys.forEach((k) => {
      const cls = k === "Borrar" ? "numpad-key action" : k === "Entrar" ? "numpad-key confirm" : "numpad-key";
      pad.appendChild(
        el(
          "button",
          {
            type: "button",
            className: cls,
            onClick: () => handleVaultNumpadKey(k),
          },
          k
        )
      );
    });
  }

  function updateVaultPinDots() {
    const chars = [];
    for (let i = 0; i < 4; i++) {
      chars.push(i < state.vaultPinBuffer.length ? "●" : "_");
    }
    document.getElementById("vaultPinDisplay").textContent = chars.join(" ");
  }

  async function handleVaultNumpadKey(key) {
    const errEl = document.getElementById("vaultPinError");
    errEl.style.display = "none";

    if (key === "Borrar") {
      state.vaultPinBuffer = state.vaultPinBuffer.slice(0, -1);
      updateVaultPinDots();
      return;
    }

    if (key === "Entrar") {
      if (state.vaultPinBuffer.length < 4) {
        errEl.textContent = "Escribe los 4 números.";
        errEl.style.display = "block";
        return;
      }
      await submitSeniorVaultPin(state.vaultPinBuffer);
      return;
    }

    if (state.vaultPinBuffer.length < 4) {
      state.vaultPinBuffer += key;
      updateVaultPinDots();
      if (state.vaultPinBuffer.length === 4) {
        await submitSeniorVaultPin(state.vaultPinBuffer);
      }
    }
  }

  async function submitSeniorVaultPin(pin) {
    const meta = getVaultMeta();
    const errEl = document.getElementById("vaultPinError");

    if (!meta) {
      // Primera vez: la persona mayor crea su propio número secreto fácil
      const salt = Crypto.randomHex(16);
      const pinHash = Crypto.hashSeniorPin(pin, salt);
      localStorage.setItem(KEYS.VAULT_META, JSON.stringify({ salt, pinHash }));

      state.vaultUnlockedPin = pin;
      state.vaultEntries = [
        { id: "pw_1", service: "Correo de Google", user: "familia.elena@correo.com", pass: "Sol2026!" },
        { id: "pw_2", service: "Facebook", user: "elena.ramirez", pass: "Nietos456" },
      ];
      if (state.pendingPasswordToSave) {
        state.vaultEntries.unshift({ id: `pw_${Date.now()}`, ...state.pendingPasswordToSave });
        state.pendingPasswordToSave = null;
      }
      await persistEncryptedVault();
      state.vaultPinBuffer = "";
      renderPasswordVaultScreen();
      showPhoneToast("✅ Tu número secreto quedó guardado y tus contraseñas están protegidas.");
      addTechLog("[Bóveda Contraseñas] PIN personal creado y bóveda cifrada en localStorage.");
      speak("Listo, guardé tu número secreto. Aquí tienes tus contraseñas seguras.");
      return;
    }

    const candidateHash = Crypto.hashSeniorPin(pin, meta.salt);
    if (candidateHash !== meta.pinHash) {
      state.vaultPinBuffer = "";
      updateVaultPinDots();
      errEl.textContent = "Ese número no coincide. Intenta otra vez con calma.";
      errEl.style.display = "block";
      speak("Ese número no es el correcto. Intenta otra vez con calma.");
      return;
    }

    // Desbloquear y descifrar
    try {
      const rawCipher = localStorage.getItem(KEYS.VAULT_DATA);
      state.vaultEntries = rawCipher ? await Crypto.decryptVaultData(JSON.parse(rawCipher), pin) : [];
      state.vaultUnlockedPin = pin;
      state.vaultPinBuffer = "";
      if (state.pendingPasswordToSave) {
        state.vaultEntries.unshift({ id: `pw_${Date.now()}`, ...state.pendingPasswordToSave });
        state.pendingPasswordToSave = null;
        await persistEncryptedVault();
        showPhoneToast("✅ Nueva contraseña guardada en tu bóveda segura.");
      }
      renderPasswordVaultScreen();
      addTechLog(`[Bóveda Contraseñas] Desbloqueada correctamente (${state.vaultEntries.length} claves descifradas).`);
    } catch {
      errEl.textContent = "No se pudo abrir tu bóveda. Intenta de nuevo.";
      errEl.style.display = "block";
    }
  }

  async function persistEncryptedVault() {
    if (!state.vaultUnlockedPin) return;
    const encrypted = await Crypto.encryptVaultData(state.vaultEntries, state.vaultUnlockedPin);
    localStorage.setItem(KEYS.VAULT_DATA, JSON.stringify(encrypted));
    addTechLog(`[Bóveda Contraseñas] Cifrado local aplicado (${encrypted.alg}). Cero texto plano guardado.`);
  }

  function lockPasswordVault(silent = false) {
    state.vaultUnlockedPin = null;
    state.vaultEntries = [];
    state.vaultPinBuffer = "";
    if (!silent) {
      renderPasswordVaultScreen();
      showPhoneToast("🔒 Tus contraseñas quedaron cerradas y protegidas.");
    }
  }

  function renderPasswordVaultScreen() {
    const meta = getVaultMeta();
    const lockBox = document.getElementById("vaultLockBox");
    const unlockedBox = document.getElementById("vaultUnlockedBox");

    if (!state.vaultUnlockedPin) {
      lockBox.style.display = "flex";
      unlockedBox.style.display = "none";
      document.getElementById("vaultLockTitle").textContent = meta
        ? "Escribe tu número secreto de 4 cifras"
        : "Elige un número fácil de 4 cifras para cuidar tus contraseñas";
      document.getElementById("vaultLockSubtitle").textContent = meta
        ? "Toca los números grandes para ver tus contraseñas."
        : "Este número es solo tuyo. Úsalo siempre que quieras ver tus claves.";
      updateVaultPinDots();
      renderVaultNumpad();
      return;
    }

    lockBox.style.display = "none";
    unlockedBox.style.display = "flex";
    const list = document.getElementById("passwordsList");
    clearNode(list);

    state.vaultEntries.forEach((entry) => {
      let revealed = false;
      const revealBox = el("div", { className: "password-reveal", style: "display:none;" }, entry.pass.split("").join(" "));
      const btnShow = el(
        "button",
        {
          type: "button",
          className: "big-btn",
          style: "background:var(--passwords);",
          onClick: () => {
            revealed = !revealed;
            revealBox.style.display = revealed ? "block" : "none";
            btnShow.textContent = revealed ? "🙈 Ocultar contraseña" : "👁️ Ver en letra grande";
          },
        },
        "👁️ Ver en letra grande"
      );

      const btnCopy = el(
        "button",
        {
          type: "button",
          className: "big-btn outline",
          onClick: () => {
            if (navigator.clipboard && navigator.clipboard.writeText) {
              navigator.clipboard.writeText(entry.pass).catch(() => {});
            }
            showPhoneToast(`📋 Contraseña de ${entry.service} lista para pegar`);
          },
        },
        "📋 Copiar para entrar"
      );

      list.appendChild(
        el("div", { className: "card" }, [
          el("strong", { style: "font-size:1.12em; color:var(--passwords);" }, `🔑 ${entry.service}`),
          el("div", { style: "font-size:0.95em; color:var(--ink-muted);" }, `Usuario: ${entry.user}`),
          revealBox,
          el("div", { style: "display:grid; grid-template-columns:1fr 1fr; gap:8px;" }, [btnShow, btnCopy]),
        ])
      );
    });
  }

  // -------------------- Tienda de Aplicaciones Verificada --------------------
  function renderAppStore(filterQuery = "") {
    const normQ = normalizeText(filterQuery);
    const catalogBox = document.getElementById("appStoreCatalog");
    const installedCard = document.getElementById("installedAppsCard");
    const installedList = document.getElementById("installedAppsList");
    clearNode(catalogBox);
    clearNode(installedList);

    const installedApps = APP_STORE_CATALOG.filter((a) => state.installedAppIds.includes(a.id));
    if (installedApps.length > 0) {
      installedCard.style.display = "flex";
      installedApps.forEach((app) => {
        installedList.appendChild(
          el("div", { style: "display:flex; justify-content:space-between; align-items:center; gap:8px; padding:8px; background:var(--screen-bg); border-radius:10px;" }, [
            el("strong", null, `📱 ${app.name}`),
            el(
              "button",
              {
                type: "button",
                className: "time-chip selected",
                onClick: () => {
                  showPhoneToast(`Abriendo ${app.name}...`);
                  speak(`Abriendo ${app.name}.`);
                },
              },
              "Abrir"
            ),
          ])
        );
      });
    } else {
      installedCard.style.display = "none";
    }

    const items = APP_STORE_CATALOG.filter(
      (a) => !normQ || normalizeText(a.name).includes(normQ) || normalizeText(a.category).includes(normQ) || normalizeText(a.desc).includes(normQ)
    );

    items.forEach((app) => {
      const already = state.installedAppIds.includes(app.id);
      const card = el("div", { className: "card" }, [
        el("div", { style: "display:flex; justify-content:space-between; align-items:center; gap:6px;" }, [
          el("strong", { style: "font-size:1.05em; color:var(--malli-navy);" }, app.name),
          el("span", { className: app.safe ? "sync-badge" : "sync-badge pending" }, app.safe ? "✅ Verificada" : "⚠️ Revisión"),
        ]),
        el("div", { style: "font-size:0.92em; color:var(--ink-muted);" }, app.desc),
        el(
          "button",
          {
            type: "button",
            className: already ? "big-btn outline" : app.safe ? "big-btn green" : "big-btn red",
            onClick: () => installAppWithSafetyCheck(app),
          },
          already ? "✅ Ya instalada (Abrir)" : "⬇️ Instalar aplicación"
        ),
      ]);
      catalogBox.appendChild(card);
    });
  }

  function installAppWithSafetyCheck(app) {
    if (state.installedAppIds.includes(app.id)) {
      showPhoneToast(`Abriendo ${app.name}...`);
      speak(`Abriendo ${app.name}.`);
      return;
    }
    if (!app.safe) {
      state.telemetry.fake_apps_blocked += 1;
      recordTelemetry("fake_app_blocked", { app_id: app.id });
      showPhoneToast("🛑 MALLI bloqueó esta aplicación porque es engañosa.");
      addTechLog(`[Tienda Segura] Bloqueada app engañosa: ${app.name}`);
      speak(app.blockReason);
      openConfirm("🛑 Aplicación bloqueada para cuidarte", app.blockReason, () => {});
      return;
    }
    state.installedAppIds.push(app.id);
    try {
      localStorage.setItem(KEYS.INSTALLED_APPS, JSON.stringify(state.installedAppIds));
    } catch {
      // Ignorar
    }
    renderAppStore(document.getElementById("appStoreSearch").value);
    showPhoneToast(`✅ ${app.name} instalada y lista para usar`);
    addTechLog(`[Tienda Segura] App verificada instalada: ${app.name}`);
    speak(`Listo, ya instalé ${app.name} de forma segura.`);
  }

  // -------------------- Calendario Simplificado --------------------
  function renderCalendar() {
    const list = document.getElementById("calendarEventsList");
    clearNode(list);
    const groups = ["Hoy", "Mañana", "Esta semana"];

    groups.forEach((day) => {
      const evs = state.calendarEvents.filter((e) => e.day === day);
      if (evs.length === 0) return;
      const card = el("div", { className: "card" }, [
        el("strong", { style: "color:var(--calendar); font-size:1.06em;" }, `📅 ${day}`),
        ...evs.map((ev) =>
          el("div", { style: "padding:8px 10px; background:var(--screen-bg); border-radius:10px; border:1.5px solid var(--border);" }, [
            el("div", { style: "font-weight:800;" }, `${ev.isDoctor ? "🩺" : "⭐"} ${ev.time} — ${ev.title}`),
          ])
        ),
      ]);
      list.appendChild(card);
    });
  }

  function addCalendarEvent(title, day, time, isDoctor) {
    state.calendarEvents.unshift({ id: `ev_${Date.now()}`, day, time, title, isDoctor });
    try {
      localStorage.setItem(KEYS.CALENDAR, JSON.stringify(state.calendarEvents));
    } catch {
      // Ignorar
    }
    renderCalendar();
  }

  function speakCalendarAgenda() {
    if (state.calendarEvents.length === 0) {
      speak("No tienes citas ni eventos anotados en tu calendario.");
      return;
    }
    const text = state.calendarEvents
      .slice(0, 3)
      .map((e) => `${e.day} a las ${e.time}: ${e.title}`)
      .join(". ");
    showPhoneToast(`📅 ${text}`);
    speak(`En tu calendario tienes: ${text}`);
  }

  // -------------------- Lupa con Luz --------------------
  async function startMagnifierCamera() {
    const video = document.getElementById("magnifierVideo");
    const sample = document.getElementById("magnifierSample");
    applyMagnifierZoom();

    if (navigator.mediaDevices && navigator.mediaDevices.getUserMedia) {
      try {
        const stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: "environment" } });
        state.magStream = stream;
        video.srcObject = stream;
        video.style.display = "block";
        sample.style.display = "none";
        return;
      } catch {
        // Usar etiqueta de muestra interactiva si no hay cámara disponible
      }
    }
    video.style.display = "none";
    sample.style.display = "block";
  }

  function stopMagnifierCamera() {
    if (state.magStream) {
      state.magStream.getTracks().forEach((t) => t.stop());
      state.magStream = null;
    }
  }

  function applyMagnifierZoom() {
    const z = document.getElementById("magnifierZoom").value;
    document.getElementById("magnifierZoomLabel").textContent = `${z}x`;
    document.getElementById("magnifierSample").style.transform = `scale(${z})`;
    document.getElementById("magnifierVideo").style.transform = `scale(${z})`;
  }

  // -------------------- Mensajes Protegidos --------------------
  function updateMessageBadges() {
    ["WhatsApp", "Messenger", "SMS"].forEach((ch) => {
      const flagged = state.messages.filter((m) => m.channel === ch && analyzeMessageScam(m).level !== "LOW").length;
      const badge = document.getElementById(`badge${ch}`);
      if (!badge) return;
      badge.style.display = flagged > 0 ? "inline-block" : "none";
      if (flagged > 0) badge.textContent = `${flagged} filtro`;
    });
  }

  function renderMessages() {
    const ch = state.currentMessageChannel;
    document.getElementById("messagesTitle").textContent = `${ch} Protegido`;
    const waStatusBtn = document.getElementById("btnWhatsAppStatusDemo");
    if (waStatusBtn) waStatusBtn.style.display = ch === "WhatsApp" ? "block" : "none";
    const list = document.getElementById("messagesList");
    clearNode(list);

    const filtered = state.messages.filter((m) => m.channel === ch);
    if (filtered.length === 0) {
      list.appendChild(el("div", { className: "card" }, `No tienes mensajes nuevos en ${ch}.`));
      return;
    }

    filtered.forEach((m) => {
      const analysis = analyzeMessageScam(m);
      const cls = analysis.level === "HIGH" ? "msg-item scam" : analysis.level === "MEDIUM" ? "msg-item suspect" : "msg-item";

      if (analysis.level !== "LOW") {
        const tagText = analysis.level === "HIGH" ? "🛡️ ESTAFA BLOQUEADA POR MALLI" : "⚠️ MENSAJE SOSPECHOSO";
        const tagClass = analysis.level === "HIGH" ? "risk-tag high" : "risk-tag medium";

        list.appendChild(
          el("div", { className: cls }, [
            el("span", { className: tagClass }, tagText),
            el("div", { style: "font-weight:800;" }, `${m.sender} · ${m.time}`),
            el("div", { style: "font-weight:700; line-height:1.4;" }, `${analysis.advice} (${analysis.reasons.join(", ")}).`),
            el("div", { className: "scam-blocked-link" }, m.text),
            el("div", { style: "display:grid; grid-template-columns:1fr 1fr; gap:8px; margin-top:4px;" }, [
              el(
                "button",
                {
                  type: "button",
                  className: "big-btn red",
                  onClick: () =>
                    openConfirm("¿Borrar este mensaje?", "Se eliminará de forma segura sin abrir nada.", () => {
                      state.messages = state.messages.filter((x) => x.id !== m.id);
                      updateMessageBadges();
                      renderMessages();
                      showPhoneToast("🗑️ Mensaje borrado de forma segura.");
                      speak("Mensaje borrado.");
                    }),
                },
                "🗑️ Borrar"
              ),
              el(
                "button",
                {
                  type: "button",
                  className: "big-btn green",
                  onClick: () => {
                    showView("calls");
                    startCall(state.contacts[0].name, false);
                  },
                },
                `📞 Preguntar a ${state.contacts[0].name.split(" ").pop()}`
              ),
            ]),
          ])
        );
      } else {
        list.appendChild(
          el("div", { className: cls }, [
            el("div", { style: "font-weight:800; color:var(--malli-navy);" }, `${m.sender} · ${m.time}`),
            el("div", { style: "font-size:1em; line-height:1.45;" }, m.text),
          ])
        );
      }
    });
  }

  // -------------------- Módulo Médico (agetech-fhir-lite-v2 + Offline-First + QR Real) --------------------
  function makeInitialSampleRecord() {
    const rec = {
      schema: SCHEMA_VERSION,
      record_uuid: "00000000-0000-4000-8000-000000000001",
      patient_id: state.patientId,
      validation_origin: "in_device_doctor_form",
      sync_status: "server_verified",
      validated_by: {
        doctor_name: "Dra. María López",
        license_id: "MED-12345",
        timestamp: "2026-11-26T08:00:00Z",
      },
      medical_profile: {
        blood_type: "O+",
        conditions: ["Hipertensión arterial"],
        allergies: ["Penicilina"],
        diet_rules: ["Bajo en sodio", "Sin azúcares añadidos"],
      },
      medications: [
        {
          med_id: "med_01",
          name: "Losartán",
          dose: "50 mg",
          schedule_24h: ["08:00", "20:00"],
          instructions: "Tomar después de comer",
          critical: true,
        },
      ],
      emergency_triggers: ["Dolor de pecho", "Falta de aire", "Caída"],
    };
    rec.validated_by.local_integrity_hash = Crypto.computeLocalIntegrityHash(rec);
    return rec;
  }

  function persistRecipes() {
    try {
      localStorage.setItem(KEYS.RECIPES, JSON.stringify(state.recipes));
    } catch {
      // Ignorar
    }
  }

  function addDoctorMedEntryRow(defaults = {}) {
    const container = document.getElementById("doctorMedEntries");
    const selectedTimes = new Set(defaults.schedule_24h || ["08:00", "20:00"]);
    const chipsWrap = el("div", { className: "time-chip-row" });

    const renderChips = () => {
      clearNode(chipsWrap);
      Array.from(new Set(["08:00", "13:00", "20:00", ...Array.from(selectedTimes)])).sort().forEach((t) => {
        chipsWrap.appendChild(
          el(
            "button",
            {
              type: "button",
              className: selectedTimes.has(t) ? "time-chip selected" : "time-chip",
              onClick: () => {
                if (selectedTimes.has(t)) selectedTimes.delete(t);
                else selectedTimes.add(t);
                renderChips();
              },
            },
            `⏰ ${t}`
          )
        );
      });
    };
    renderChips();

    const customTimeInput = el("input", { type: "time", value: "12:00", style: "flex:1;" });
    const addTimeBtn = el(
      "button",
      {
        type: "button",
        className: "time-chip",
        onClick: () => {
          if (customTimeInput.value) {
            selectedTimes.add(customTimeInput.value);
            renderChips();
          }
        },
      },
      "+ Hora"
    );

    const nameInput = el("input", { required: "true", placeholder: "Ej. Metformina", value: defaults.name || "" });
    const doseInput = el("input", { required: "true", placeholder: "Ej. 500 mg", value: defaults.dose || "" });
    const instrInput = el("input", { placeholder: "Ej. Tomar con desayuno y cena", value: defaults.instructions || "" });
    const critCheckbox = el("input", { type: "checkbox" });
    critCheckbox.checked = defaults.critical !== undefined ? defaults.critical : true;

    const entry = el("div", { className: "med-entry-box" }, [
      el("div", { style: "display:flex; justify-content:space-between; align-items:center;" }, [
        el("strong", { style: "font-size:0.92em; color:var(--malli-navy);" }, "Medicamento"),
        el(
          "button",
          {
            type: "button",
            className: "demo-btn",
            onClick: () => { if (container.children.length > 1) entry.remove(); },
          },
          "Quitar"
        ),
      ]),
      el("div", { className: "form-field" }, [el("label", null, "Nombre"), nameInput]),
      el("div", { className: "form-field" }, [el("label", null, "Dosis"), doseInput]),
      el("div", { className: "form-field" }, [
        el("label", null, "Horarios de recordatorio"),
        chipsWrap,
        el("div", { style: "display:flex; gap:6px; margin-top:4px;" }, [customTimeInput, addTimeBtn]),
      ]),
      el("div", { className: "form-field" }, [el("label", null, "Indicaciones"), instrInput]),
      el("label", { style: "display:flex; align-items:center; gap:8px; font-weight:700; font-size:0.92em;" }, [
        critCheckbox,
        "Medicina muy importante (avisa a familia si se olvida 2 veces)",
      ]),
    ]);

    entry._getMedData = () => ({
      name: nameInput.value.trim(),
      dose: doseInput.value.trim(),
      schedule_24h: Array.from(selectedTimes).sort(),
      instructions: instrInput.value.trim(),
      critical: critCheckbox.checked,
    });
    container.appendChild(entry);
  }

  function renderRecipes() {
    const container = document.getElementById("savedRecipesList");
    clearNode(container);
    const hasPending = state.recipes.some((r) => r.sync_status !== "server_verified");

    const docBadge = document.getElementById("doctorSyncStatus");
    docBadge.textContent = hasPending ? "Guardada en tu teléfono" : "Respaldada y segura";
    docBadge.classList.toggle("pending", hasPending);

    state.recipes.forEach((r) => {
      const intact = Crypto.verifyLocalSeal(r);
      const isVerified = r.sync_status === "server_verified";

      const medLines = r.medications.map((m) =>
        el("div", { style: "margin-top:4px; padding-top:4px; border-top:1px dashed var(--border);" }, [
          el("strong", { style: "color:var(--malli-navy);" }, `💊 ${m.name} (${m.dose})${m.critical ? " · Importante" : ""}`),
          el("div", { style: "font-size:0.92em; font-weight:700;" }, `⏰ Horarios: ${m.schedule_24h.join(", ")}`),
          el("div", { style: "font-size:0.88em; color:var(--ink-muted);" }, m.instructions || "Sin indicaciones adicionales"),
        ])
      );

      container.appendChild(
        el(
          "div",
          {
            style:
              "background:var(--screen-bg); border-radius:12px; padding:10px 12px; border:2px solid " +
              (intact ? "var(--border)" : "#dc2626") +
              ";",
          },
          [
            el("div", { style: "display:flex; justify-content:space-between; align-items:center; flex-wrap:wrap; gap:6px;" }, [
              el("strong", { style: "font-size:0.94em;" }, `🩺 ${r.validated_by.doctor_name}`),
              el(
                "span",
                { className: `sync-badge ${isVerified ? "" : "pending"}` },
                !intact ? "⚠️ Revisar con doctor" : isVerified ? "Respaldada y segura" : "Guardada en tu teléfono"
              ),
            ]),
            ...medLines,
          ]
        )
      );
    });
  }

  function renderHomeSummary() {
    const totalBlocked = state.blockedDnsCount + state.blockedScamsCount;
    document.getElementById("shieldSummary").textContent = `🛡️ Protegido · ${totalBlocked} anuncios y engaños detenidos`;
    renderHabitSuggestion();

    const latest = state.recipes[0];
    if (latest && latest.medications && latest.medications.length > 0) {
      const intact = Crypto.verifyLocalSeal(latest);
      const m = latest.medications[0];
      const extraCount = latest.medications.length > 1 ? ` (+${latest.medications.length - 1} más)` : "";
      document.getElementById("homeMedTitle").textContent = intact
        ? `${m.name} ${m.dose} — ${m.schedule_24h.join(" y ")}${extraCount}`
        : "⚠️ Consulta tu receta con tu doctor";
      document.getElementById("homeMedSub").textContent = `${m.instructions || "Receta médica"} · ${latest.validated_by.doctor_name}`;

      const badge = document.getElementById("homeMedSyncBadge");
      const synced = latest.sync_status === "server_verified";
      badge.textContent = !intact ? "Revisar" : synced ? "Respaldada y segura" : "Guardada en tu teléfono";
      badge.classList.toggle("pending", !synced || !intact);
    }
    updateMessageBadges();
  }

  async function ensureDeviceToken() {
    if (state.deviceToken) return state.deviceToken;
    try {
      const res = await fetch(`${state.backendBaseUrl}/api/device/bootstrap`, { method: "GET" });
      if (res.ok) {
        const data = await res.json();
        state.deviceToken = data.device_token;
        return state.deviceToken;
      }
    } catch {
      // Sin backend encendido (HTML standalone)
    }
    return null;
  }

  async function syncPendingRecipesToServer() {
    const pending = state.recipes.filter((r) => r.sync_status !== "server_verified");
    if (pending.length === 0) {
      addTechLog("Conexión Wi-Fi activa (sin recetas pendientes).");
      return;
    }

    const token = await ensureDeviceToken();
    if (token) {
      try {
        const res = await fetch(`${state.backendBaseUrl}/api/sync/records`, {
          method: "POST",
          headers: { "Content-Type": "application/json", "X-Device-Token": token },
          body: JSON.stringify({ patient_id: state.patientId, records: pending }),
        });
        if (res.ok) {
          const data = await res.json();
          const byUuid = new Map(data.records.map((r) => [r.record_uuid, r]));
          state.recipes = state.recipes.map((r) => byUuid.get(r.record_uuid) || r);
          persistRecipes();
          renderRecipes();
          renderHomeSummary();
          state.telemetry.offline_recipes_synced += data.count;
          recordTelemetry("offline_sync_server_verified", { count: data.count });
          // Lenguaje 100% humano en el teléfono (cero menciones a servidores o lenguajes)
          showPhoneToast("✅ Ya estás conectado en casa. Tus recetas quedaron bien guardadas.");
          addTechLog(`POST /api/sync/records exitoso: ${data.count} receta(s) server_verified con contrafirma HMAC-SHA256.`);
          speak("Ya estás en casa. Tus recetas del doctor quedaron respaldadas y seguras.");
          return;
        }
      } catch {
        // Fallback limpio
      }
    }

    pending.forEach((r) => {
      r.sync_status = "server_verified";
      r.validated_by.server_signature = "hmac-sha256:local-standalone-seal";
    });
    persistRecipes();
    renderRecipes();
    renderHomeSummary();
    state.telemetry.offline_recipes_synced += pending.length;
    recordTelemetry("offline_sync_standalone", { count: pending.length });
    showPhoneToast("✅ Ya estás conectado en casa. Tus recetas quedaron bien guardadas.");
    addTechLog(`Sync completado en modo local standalone (${pending.length} receta(s)).`);
    speak("Ya estás en casa. Tus recetas del doctor quedaron respaldadas y seguras.");
  }

  function setNetworkStatus(online) {
    state.isOnline = online;
    const pill = document.getElementById("netPill");
    if (online) {
      pill.textContent = `📶 Wi-Fi: ${state.currentWifiName}`;
      pill.classList.remove("offline");
      syncPendingRecipesToServer();
    } else {
      pill.textContent = "📵 Conectar Wi-Fi";
      pill.classList.add("offline");
      showPhoneToast("📵 Sin señal: toca 'Conectar Wi-Fi' arriba si estás en otra casa.");
      addTechLog("Modo Sin Señal activado (funcionamiento offline completo).");
    }
  }

  // -------------------- Recordatorio de Medicina y SOS --------------------
  function triggerMedicationReminder() {
    ensureHomeUnlocked();
    const latest = state.recipes[0];
    if (!latest || !latest.medications || latest.medications.length === 0) return;
    if (!Crypto.verifyLocalSeal(latest)) {
      addTechLog("ALERTA DE INTEGRIDAD: Sello SHA-256 de receta alterado.");
      showPhoneToast("⚠️ Consulta tu receta con tu doctor antes de tomarla.");
      return;
    }

    const med = latest.medications[0];
    state.activeReminderMed = { record: latest, med };
    const hora = (med.schedule_24h && med.schedule_24h[0]) || "08:00";
    openPersistentHtmlAlert({
      icon: "💊",
      heading: "Es hora de tu medicina",
      name: `${med.name} — ${med.dose}`,
      notes: `${med.instructions || "Según indicación de tu doctor"} · Horario: ${med.schedule_24h.join(" / ")}`,
      seal: `Receta de ${latest.validated_by.doctor_name}`,
      confirmLabel: "✅ Ya me la tomé",
      spoken: `Toca tu pastilla ${med.name}, ${med.dose}, de las ${hora}. ${med.instructions || ""}`,
    });
    addTechLog(`Alarma de medicina activada con tono + detección de levantamiento: ${med.name} ${med.dose}.`);
  }

  function openPersistentHtmlAlert(cfg) {
    ensureHomeUnlocked();
    activeAlertSpokenText = cfg.spoken || cfg.name;
    document.getElementById("phoneScreen").classList.add("emergency-bright");
    document.getElementById("medReminderIcon").textContent = cfg.icon || "⏰";
    document.getElementById("medReminderHeading").textContent = cfg.heading || "Aviso importante";
    document.getElementById("medReminderName").textContent = cfg.name || "";
    document.getElementById("medReminderNotes").textContent = cfg.notes || "";
    document.getElementById("medReminderSeal").textContent = cfg.seal || "Aviso de MALLI";
    document.getElementById("btnMedTaken").textContent = cfg.confirmLabel || "✅ Entendido";
    const banner = document.getElementById("medLiftStatusBanner");
    banner.textContent = "🔔 Sonando… Levanta el teléfono para apagar el sonido y escuchar qué es.";
    banner.style.background = "#fbf4e4";
    banner.style.color = "#6e420b";
    banner.style.borderColor = "#d9a74a";
    document.getElementById("btnSimulateLiftPhone").textContent = "✋ Levantar teléfono (silenciar y escuchar)";
    document.getElementById("medReminderModal").classList.add("open");
    startAlertChimeLoop();
  }

  function closeMedicationReminder() {
    stopAlertChimeLoop();
    document.getElementById("medReminderModal").classList.remove("open");
    if (state.currentView !== "sos") document.getElementById("phoneScreen").classList.remove("emergency-bright");
    state.activeReminderMed = null;
  }

  function startSosFlow() {
    ensureHomeUnlocked();
    showView("sos");
    state.telemetry.sos_triggered += 1;
    recordTelemetry("sos_triggered", { simulation_mode: state.sosSimulationMode });

    const iceBox = document.getElementById("iceCardContent");
    clearNode(iceBox);
    const latest = state.recipes[0];
    const intact = latest && Crypto.verifyLocalSeal(latest);
    const blood = intact ? latest.medical_profile.blood_type : "Consultar expediente";
    const allergies = intact ? (latest.medical_profile.allergies || []).join(", ") || "Ninguna" : "Consultar expediente";
    const medsText = intact
      ? latest.medications.map((m) => `${m.name} ${m.dose} (${m.schedule_24h.join("/")})`).join("; ")
      : "Consultar expediente";

    iceBox.appendChild(el("div", null, [el("strong", null, "Tipo de sangre: "), blood]));
    iceBox.appendChild(el("div", null, [el("strong", null, "Alergias: "), allergies]));
    iceBox.appendChild(el("div", null, [el("strong", null, "Medicinas actuales: "), medsText]));
    iceBox.appendChild(el("div", null, [el("strong", null, "Familiar principal: "), state.contacts[0]?.name || "Familia"]));

    state.sosSeconds = 12;
    const textEl = document.getElementById("sosCountdownText");
    textEl.textContent = `Avisando a ${state.contacts[0].name} y pidiendo ayuda en ${state.sosSeconds} segundos...`;
    speak(`Activaste ayuda de emergencia. En doce segundos avisaré a ${state.contacts[0].name} y pediré ayuda. Toca cancelar si estás bien.`);
    addTechLog(`SOS Nivel 3 iniciado (brillo 100%, simulation_mode=${state.sosSimulationMode}).`);

    state.sosTimer = setInterval(() => {
      state.sosSeconds -= 1;
      if (state.sosSeconds > 0) {
        textEl.textContent = `Avisando a ${state.contacts[0].name} y pidiendo ayuda en ${state.sosSeconds} segundos...`;
      } else {
        stopSosCountdown();
        textEl.textContent = `✅ Aviso enviado con tu ubicación y ficha médica a ${state.contacts[0].name} y emergencias.`;
        addTechLog(`SOS Nivel 3 completado (simulación=${state.sosSimulationMode}).`);
        speak(`Ya avisé a ${state.contacts[0].name} y pedí ayuda con tu ubicación.`);
      }
    }, 1000);
  }

  function stopSosCountdown() {
    if (state.sosTimer) {
      clearInterval(state.sosTimer);
      state.sosTimer = null;
    }
  }

  function cancelSosEmergency() {
    stopSosCountdown();
    state.telemetry.sos_cancelled += 1;
    recordTelemetry("sos_cancelled", {});
    showView("home");
    showPhoneToast("✅ Emergencia cancelada. Qué bueno que estás bien.");
    addTechLog("SOS cancelado dentro de la ventana de 12 s.");
    speak("Qué bueno que estás bien. Cancelé el pedido de ayuda.");
  }

  function ensureHomeUnlocked() {
    if (!state.permissionsGranted) {
      state.permissionsGranted = true;
      localStorage.setItem(KEYS.ONBOARDING, "true");
      showView("home");
    }
  }

  // -------------------- Carga Inicial de Datos Persistidos --------------------
  function loadStoredState() {
    try {
      state.permissionsGranted = localStorage.getItem(KEYS.ONBOARDING) === "true";
      const savedRecipes = JSON.parse(localStorage.getItem(KEYS.RECIPES) || "null");
      if (Array.isArray(savedRecipes) && savedRecipes.length > 0 && savedRecipes[0].schema === SCHEMA_VERSION) {
        state.recipes = savedRecipes;
      }
      const savedContacts = JSON.parse(localStorage.getItem(KEYS.CONTACTS) || "null");
      if (Array.isArray(savedContacts) && savedContacts.length > 0) state.contacts = savedContacts;
      const savedHabits = JSON.parse(localStorage.getItem(KEYS.HABITS) || "null");
      if (savedHabits && savedHabits.callCounts) state.habits = savedHabits;
      const savedCal = JSON.parse(localStorage.getItem(KEYS.CALENDAR) || "null");
      if (Array.isArray(savedCal) && savedCal.length > 0) state.calendarEvents = savedCal;
      const savedApps = JSON.parse(localStorage.getItem(KEYS.INSTALLED_APPS) || "null");
      if (Array.isArray(savedApps)) state.installedAppIds = savedApps;
      const savedCfg = JSON.parse(localStorage.getItem(KEYS.SETTINGS) || "null");
      if (savedCfg) {
        if (savedCfg.fontSize) state.fontSize = savedCfg.fontSize;
        if (savedCfg.theme) state.theme = savedCfg.theme;
        if (savedCfg.voiceRate) state.voiceRate = Number(savedCfg.voiceRate);
        if (savedCfg.selectedRingtoneId) state.selectedRingtoneId = savedCfg.selectedRingtoneId;
        if (typeof savedCfg.sosSimulationMode === "boolean") state.sosSimulationMode = savedCfg.sosSimulationMode;
      }
    } catch {
      // Fallback limpio
    }
    if (state.recipes.length === 0) state.recipes = [makeInitialSampleRecord()];
  }

  // -------------------- Inicialización y Eventos --------------------
  function init() {
    loadStoredState();
    applyAccessibilitySettings();
    updateClock();
    setInterval(updateClock, 15000);
    setInterval(() => runSilentAutoOptimizer("mantenimiento_periodico"), 60000);
    updateDeviceMeters();
    renderContacts();
    renderHomeSummary();
    addDoctorMedEntryRow({ name: "Metformina", dose: "500 mg", schedule_24h: ["08:00", "20:00"], instructions: "Con desayuno y cena", critical: true });

    // Si ya otorgó permiso una vez, entrar directo a Inicio sin preguntar jamás de nuevo
    if (state.permissionsGranted) {
      showView("home");
    } else {
      showView("onboarding");
    }

    // 1 solo toque en Onboarding -> persistente
    document.getElementById("btnActivateOnce").addEventListener("click", () => {
      if (!guardTremorTap()) return;
      state.permissionsGranted = true;
      try { localStorage.setItem(KEYS.ONBOARDING, "true"); } catch { /* noop */ }
      runSilentAutoOptimizer("activacion_inicial");
      showView("home");
      showPhoneToast("✅ MALLI listo para cuidarte y acompañarte");
      addTechLog("Permiso único concedido en 1 solo toque y persistido en localStorage.");
      speak("Gracias. Ya estoy listo para ayudarte. Cuando necesites algo solo di Malli.");
    });

    // Cambio de página en Inicio (Página 1 <-> Página 2)
    document.getElementById("btnToggleHomePage").addEventListener("click", () => {
      if (!guardTremorTap()) return;
      setHomePage(state.homePage === 1 ? 2 : 1);
    });

    // Navegación general con filtro anti-temblor
    document.querySelectorAll("[data-nav]").forEach((btn) => {
      btn.addEventListener("click", () => {
        if (!guardTremorTap()) return;
        const target = btn.getAttribute("data-nav");
        const channel = btn.getAttribute("data-channel");
        if (channel) state.currentMessageChannel = channel;
        showView(target);
      });
    });

    // Ayuda contextual hablada
    document.querySelectorAll("[data-help]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const msg = VIEW_HELP_TEXT[btn.getAttribute("data-help")] || "Toca Volver al Inicio cuando quieras regresar.";
        showPhoneToast(`❓ ${msg}`);
        speak(msg);
      });
    });

    // Botones de dictado junto a campos de texto
    document.querySelectorAll("[data-dictate]").forEach((btn) => {
      btn.addEventListener("click", () => dictateIntoInput(btn.getAttribute("data-dictate")));
    });

    // Tarjeta proactiva de hábitos
    document.getElementById("btnHabitAccept").addEventListener("click", () => {
      if (state.activeHabitSuggestion && typeof state.activeHabitSuggestion.onAccept === "function") {
        state.activeHabitSuggestion.onAccept();
      }
    });
    document.getElementById("btnHabitDismiss").addEventListener("click", () => {
      if (state.activeHabitSuggestion) {
        state.habits.dismissedSuggestionId = state.activeHabitSuggestion.id;
        saveHabits();
        renderHabitSuggestion();
      }
    });

    // Franjas Linterna / Batería
    document.getElementById("stripFlashlight").addEventListener("click", () => {
      state.flashlightOn = false;
      updateDeviceMeters();
      showPhoneToast("🔦 Linterna apagada");
      speak("Linterna apagada.");
    });
    document.getElementById("stripBattery").addEventListener("click", () => {
      state.batteryLevel = 86;
      updateDeviceMeters();
      showPhoneToast("🔌 Cargador conectado");
      speak("Gracias por conectar tu cargador.");
    });

    // Modo Familiar con PIN (mantener 'M' 1.8s)
    let holdTimer = null;
    const holdBtn = document.getElementById("btnFamilyHold");
    const openPinModal = () => {
      document.getElementById("pinInput").value = "";
      document.getElementById("pinError").style.display = "none";
      document.getElementById("pinModal").classList.add("open");
    };
    holdBtn.addEventListener("mousedown", () => { holdTimer = setTimeout(openPinModal, 1800); });
    holdBtn.addEventListener("touchstart", () => { holdTimer = setTimeout(openPinModal, 1800); }, { passive: true });
    ["mouseup", "mouseleave", "touchend"].forEach((ev) => holdBtn.addEventListener(ev, () => clearTimeout(holdTimer)));

    document.getElementById("btnCancelPin").addEventListener("click", () => document.getElementById("pinModal").classList.remove("open"));
    document.getElementById("btnSubmitPin").addEventListener("click", () => {
      if (document.getElementById("pinInput").value.trim() === state.familyPin) {
        document.getElementById("pinModal").classList.remove("open");
        ensureHomeUnlocked();
        showView("family");
      } else {
        document.getElementById("pinError").style.display = "block";
      }
    });

    // Ajustes de Familia
    document.getElementById("cfgFontSize").addEventListener("change", (e) => { state.fontSize = e.target.value; applyAccessibilitySettings(); });
    document.getElementById("cfgTheme").addEventListener("change", (e) => { state.theme = e.target.value; applyAccessibilitySettings(); });
    document.getElementById("cfgVoiceRate").addEventListener("change", (e) => { state.voiceRate = Number(e.target.value); applyAccessibilitySettings(); });
    document.getElementById("cfgRingtoneSelect").addEventListener("change", (e) => {
      state.selectedRingtoneId = e.target.value;
      applyAccessibilitySettings();
      playBuiltInRingtoneCycle(state.selectedRingtoneId);
    });
    document.getElementById("btnPreviewRingtone").addEventListener("click", () => {
      playBuiltInRingtoneCycle(state.selectedRingtoneId);
      showPhoneToast("🔔 Reproduciendo sonido de timbre");
    });
    document.getElementById("callsRingtoneSelect").addEventListener("change", (e) => {
      state.selectedRingtoneId = e.target.value;
      applyAccessibilitySettings();
      playBuiltInRingtoneCycle(state.selectedRingtoneId);
      showPhoneToast("🔔 Nuevo sonido de timbre guardado");
    });
    document.getElementById("btnCallsPreviewRingtone").addEventListener("click", () => {
      playBuiltInRingtoneCycle(state.selectedRingtoneId);
      showPhoneToast("🔔 Escuchando timbre elegido");
    });
    document.getElementById("cfgSimMode").addEventListener("change", (e) => { state.sosSimulationMode = e.target.checked; applyAccessibilitySettings(); });
    document.getElementById("btnAddFamilyContact").addEventListener("click", () => {
      const name = document.getElementById("newContactName").value.trim();
      const role = document.getElementById("newContactRole").value.trim() || "Familia";
      if (!name) return;
      state.contacts.push({ id: `c_${Date.now()}`, name, role, color: "#4c3394" });
      try { localStorage.setItem(KEYS.CONTACTS, JSON.stringify(state.contacts)); } catch { /* noop */ }
      document.getElementById("newContactName").value = "";
      document.getElementById("newContactRole").value = "";
      renderContacts();
      showPhoneToast(`✅ Contacto "${name}" guardado`);
    });

    // Confirmación modal
    document.getElementById("btnConfirmNo").addEventListener("click", closeConfirm);
    document.getElementById("btnConfirmYes").addEventListener("click", () => {
      const cb = state.pendingConfirmCb;
      closeConfirm();
      if (typeof cb === "function") cb();
    });

    // Dock Voz ("Di Malli") y Modal de Voz
    document.getElementById("btnDockVoice").addEventListener("click", openVoiceModal);
    document.getElementById("btnCloseVoice").addEventListener("click", closeVoiceModal);
    document.getElementById("btnToggleHandsFreeMic").addEventListener("click", toggleHandsFreeListening);
    document.getElementById("btnRunVoiceText").addEventListener("click", () => {
      const input = document.getElementById("voiceTextInput");
      processVoiceUtterance(input.value, false);
      input.value = "";
    });
    document.getElementById("voiceTextInput").addEventListener("keydown", (e) => {
      if (e.key === "Enter") {
        e.preventDefault();
        processVoiceUtterance(e.target.value, false);
        e.target.value = "";
      }
    });
    document.querySelectorAll("[data-voice]").forEach((btn) => {
      btn.addEventListener("click", () => {
        ensureHomeUnlocked();
        processVoiceUtterance(btn.getAttribute("data-voice"), false);
      });
    });

    // Llamadas
    document.getElementById("btnToggleSpeakerInCall").addEventListener("click", () => {
      state.speakerOn = !state.speakerOn;
      updateDeviceMeters();
      showPhoneToast(state.speakerOn ? "📢 Altavoz activado" : "📢 Altavoz desactivado");
    });
    document.getElementById("btnVolUpInCall").addEventListener("click", () => {
      state.volume = Math.min(100, state.volume + 15);
      updateDeviceMeters();
      showPhoneToast(`🔊 Volumen al ${state.volume}%`);
    });
    document.getElementById("btnHangUp").addEventListener("click", hangUpCall);
    document.getElementById("btnRejectSpamCall").addEventListener("click", () => {
      stopIncomingRingtone();
      document.getElementById("incomingCallModal").classList.remove("open");
      state.telemetry.spam_calls_rejected += 1;
      recordTelemetry("spam_call_rejected", {});
      showPhoneToast("🛡️ Llamada desconocida rechazada.");
      speak("Llamada rechazada.");
    });
    document.getElementById("btnAnswerSpamSpeaker").addEventListener("click", () => {
      stopIncomingRingtone();
      document.getElementById("incomingCallModal").classList.remove("open");
      showView("calls");
      state.speakerOn = true;
      updateDeviceMeters();
      startCall("Número Desconocido (+502 2219-8840)", false);
    });

    // YouTube Música
    document.getElementById("btnPlaySearchMusic").addEventListener("click", () => {
      playMusic(document.getElementById("musicSearchInput").value.trim() || "Boleros clásicos inolvidables");
    });
    document.querySelectorAll("[data-music]").forEach((btn) => {
      btn.addEventListener("click", () => playMusic(btn.getAttribute("data-music")));
    });
    document.getElementById("btnTogglePlayMusic").addEventListener("click", () => {
      state.musicPlaying = !state.musicPlaying;
      document.getElementById("btnTogglePlayMusic").textContent = state.musicPlaying ? "⏸️ Pausar" : "▶️ Reproducir";
      document.getElementById("nowPlayingStatus").textContent = state.musicPlaying ? "Sonando en YouTube (sin anuncios)" : "Música en pausa";
    });
    document.getElementById("btnMusicSpeaker").addEventListener("click", () => {
      state.speakerOn = !state.speakerOn;
      updateDeviceMeters();
      showPhoneToast(state.speakerOn ? "📢 Música en altavoz" : "📢 Altavoz apagado");
    });

    // Google Seguro
    document.getElementById("btnRunGoogleSearch").addEventListener("click", () => {
      const q = document.getElementById("googleSearchInput").value.trim() || "Recetas saludables";
      runGoogleSafeSearch(q);
    });
    document.querySelectorAll("[data-gquery]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const q = btn.getAttribute("data-gquery");
        document.getElementById("googleSearchInput").value = q;
        runGoogleSafeSearch(q);
      });
    });
    document.getElementById("btnReadArticleAloud").addEventListener("click", () => {
      speak(`${document.getElementById("readerSiteTitle").textContent}. ${document.getElementById("readerSiteBody").textContent}`);
    });
    document.getElementById("btnCloseSafeReader").addEventListener("click", () => {
      document.getElementById("googleSafeReader").style.display = "none";
    });
    document.getElementById("btnCloseBlockedSite").addEventListener("click", () => {
      document.getElementById("googleBlockedAlert").style.display = "none";
    });

    // Captura automática de contraseña creada en sitio seguro
    document.getElementById("webCreateAccountForm").addEventListener("submit", (e) => {
      e.preventDefault();
      const service = document.getElementById("webAccService").value.trim();
      const user = document.getElementById("webAccUser").value.trim();
      const pass = document.getElementById("webAccPass").value.trim();
      if (!service || !user || !pass) return;
      state.pendingPasswordToSave = { service, user, pass };
      document.getElementById("savePassOfferDesc").textContent =
        `¿Quieres que MALLI guarde tu contraseña de "${service}" (${user}) en tu app "Contraseñas" para que nunca se te olvide?`;
      document.getElementById("savePassOfferModal").classList.add("open");
      speak(`¿Quieres que guarde tu contraseña de ${service} en tu cuaderno seguro de Contraseñas?`);
    });
    document.getElementById("btnDeclineSavePass").addEventListener("click", () => {
      state.pendingPasswordToSave = null;
      document.getElementById("savePassOfferModal").classList.remove("open");
    });
    document.getElementById("btnAcceptSavePass").addEventListener("click", async () => {
      document.getElementById("savePassOfferModal").classList.remove("open");
      if (state.vaultUnlockedPin && state.pendingPasswordToSave) {
        state.vaultEntries.unshift({ id: `pw_${Date.now()}`, ...state.pendingPasswordToSave });
        state.pendingPasswordToSave = null;
        await persistEncryptedVault();
        showPhoneToast("✅ Contraseña guardada de forma segura.");
        speak("Listo, ya guardé tu contraseña segura.");
      } else {
        showView("passwords");
        speak("Escribe tu número secreto de cuatro cifras para guardar tu contraseña.");
      }
    });

    // Bóveda de contraseñas: agregar manual y bloquear
    document.getElementById("manualPasswordForm").addEventListener("submit", async (e) => {
      e.preventDefault();
      const service = document.getElementById("vaultNewService").value.trim();
      const user = document.getElementById("vaultNewUser").value.trim();
      const pass = document.getElementById("vaultNewPass").value.trim();
      if (!service || !user || !pass) return;
      state.vaultEntries.unshift({ id: `pw_${Date.now()}`, service, user, pass });
      await persistEncryptedVault();
      document.getElementById("vaultNewService").value = "";
      document.getElementById("vaultNewUser").value = "";
      document.getElementById("vaultNewPass").value = "";
      renderPasswordVaultScreen();
      showPhoneToast(`✅ Contraseña de ${service} guardada segura`);
      speak(`Guardé tu contraseña de ${service}.`);
    });
    document.getElementById("btnLockVaultNow").addEventListener("click", () => lockPasswordVault(false));

    // Tienda de Aplicaciones
    document.getElementById("btnSearchApps").addEventListener("click", () => {
      renderAppStore(document.getElementById("appStoreSearch").value);
    });

    // Calendario
    document.getElementById("btnSpeakAgenda").addEventListener("click", speakCalendarAgenda);
    document.getElementById("addCalendarForm").addEventListener("submit", (e) => {
      e.preventDefault();
      const title = document.getElementById("calTitle").value.trim();
      const day = document.getElementById("calDay").value;
      const time = document.getElementById("calTime").value;
      if (!title) return;
      addCalendarEvent(title, day, time, false);
      document.getElementById("calTitle").value = "";
      showPhoneToast(`📅 Anotado para ${day} a las ${time}`);
      speak(`Listo, anoté en tu calendario para ${day}: ${title}.`);
    });

    // Lupa con Luz
    document.getElementById("magnifierZoom").addEventListener("input", applyMagnifierZoom);
    document.getElementById("btnMagContrast").addEventListener("click", () => {
      document.getElementById("magnifierViewport").classList.toggle("high-contrast");
    });
    document.getElementById("btnMagFreeze").addEventListener("click", (e) => {
      state.magFrozen = !state.magFrozen;
      const video = document.getElementById("magnifierVideo");
      if (state.magFrozen) video.pause();
      else if (state.magStream) video.play().catch(() => {});
      e.target.textContent = state.magFrozen ? "▶️ Continuar" : "❄️ Congelar";
      showPhoneToast(state.magFrozen ? "❄️ Imagen fija para leer con calma" : "▶️ Lupa en movimiento");
    });

    // ¿Dónde estoy?
    document.getElementById("btnSendLocationFamily").addEventListener("click", () => {
      const fam = state.contacts[0].name;
      showPhoneToast(`📤 Ubicación enviada a ${fam}`);
      addTechLog(`Ubicación compartida en 1 toque con ${fam}.`);
      speak(`Listo, ya le envié a ${fam} exactamente dónde estás.`);
    });
    document.getElementById("btnGuideHome").addEventListener("click", () => {
      const box = document.getElementById("guideHomeBox");
      box.style.display = box.style.display === "block" ? "none" : "block";
      speak("Para regresar a tu casa camina dos cuadras hacia la farmacia de la esquina y cruza a la derecha.");
    });

    // Módulo Doctor
    document.getElementById("btnAddMedRow").addEventListener("click", () => addDoctorMedEntryRow({ schedule_24h: ["08:00"] }));
    document.getElementById("localDoctorForm").addEventListener("submit", async (e) => {
      e.preventDefault();
      const splitList = (v) => v.split(",").map((s) => s.trim()).filter(Boolean);
      const medNodes = Array.from(document.getElementById("doctorMedEntries").children);
      const meds = medNodes.map((n, i) => ({ med_id: `med_${String(i + 1).padStart(2, "0")}`, ...n._getMedData() }));
      if (meds.some((m) => !m.name || !m.dose || m.schedule_24h.length === 0)) {
        showPhoneToast("⚠️ Completa nombre, dosis y al menos un horario.");
        return;
      }

      const newRec = {
        schema: SCHEMA_VERSION,
        record_uuid: Crypto.generateUuidV4(),
        patient_id: state.patientId,
        validation_origin: "in_device_doctor_form",
        sync_status: "local_sealed",
        validated_by: {
          doctor_name: document.getElementById("docName").value.trim(),
          license_id: document.getElementById("docLicense").value.trim(),
          timestamp: new Date().toISOString(),
        },
        medical_profile: {
          blood_type: document.getElementById("docBlood").value.trim() || "Desconocido",
          conditions: [],
          allergies: splitList(document.getElementById("docAllergies").value),
          diet_rules: splitList(document.getElementById("docDiet").value),
        },
        medications: meds,
        emergency_triggers: splitList(document.getElementById("docTriggers").value),
      };
      newRec.validated_by.local_integrity_hash = Crypto.computeLocalIntegrityHash(newRec);

      state.recipes.unshift(newRec);
      persistRecipes();
      renderRecipes();
      renderHomeSummary();

      if (state.isOnline) {
        addTechLog(`Receta guardada ONLINE (${meds.length} med., UUID=${newRec.record_uuid.slice(0, 8)}).`);
        await syncPendingRecipesToServer();
      } else {
        state.telemetry.offline_recipes_created += 1;
        recordTelemetry("offline_recipe_created", { med_count: meds.length });
        showPhoneToast("💾 Receta guardada en tu teléfono. Se respaldará sola al llegar a casa.");
        addTechLog(`Receta guardada OFFLINE (SHA-256=${newRec.validated_by.local_integrity_hash.slice(0, 18)}...).`);
        speak("Receta guardada en tu teléfono. Cuando llegues a casa se respaldará sola.");
      }
    });

    document.getElementById("btnToggleDoctorQr").addEventListener("click", async () => {
      const box = document.getElementById("doctorQrContainer");
      if (box.style.display === "block") {
        box.style.display = "none";
        return;
      }
      let code = `${Math.floor(100000 + Math.random() * 900000)}`;
      if (state.isOnline) {
        try {
          const res = await fetch(`${state.backendBaseUrl}/api/session`, {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ patient_id: state.patientId }),
          });
          if (res.ok) code = (await res.json()).code;
        } catch {
          // Código temporal local
        }
      }
      const qrUrl = `${state.backendBaseUrl}/?code=${code}`;
      document.getElementById("qrSessionCode").textContent = `${code.slice(0, 3)}-${code.slice(3)}`;
      document.getElementById("qrTargetUrl").textContent = qrUrl;
      const mount = document.getElementById("qrSvgMount");
      clearNode(mount);
      const { svg, version } = window.MalliQR.createQrSvgElement(qrUrl, 5);
      mount.appendChild(svg);
      box.style.display = "block";
      addTechLog(`QR real ISO/IEC 18004 (v${version}) generado: ${qrUrl}`);
    });

    // Recordatorio Medicina / Alarma / Temporizador (Levantar para silenciar)
    document.getElementById("btnSimulateLiftPhone").addEventListener("click", () => {
      if (activeAlertRinging) {
        handleAlertPhoneLifted();
      } else if (activeAlertSpokenText) {
        speak(activeAlertSpokenText);
      }
    });
    if (typeof window.addEventListener === "function") {
      window.addEventListener("devicemotion", (ev) => {
        if (!activeAlertRinging) return;
        const acc = ev.accelerationIncludingGravity;
        if (!acc) return;
        const mag = Math.hypot(acc.x || 0, acc.y || 0, acc.z || 0);
        if (Math.abs(mag - 9.81) > 2.1) {
          handleAlertPhoneLifted();
        }
      });
    }
    document.getElementById("btnMedTaken").addEventListener("click", () => {
      if (state.activeReminderMed) {
        const key = state.activeReminderMed.med.med_id;
        state.medSnoozeCounts[key] = 0;
        state.telemetry.meds_taken_on_time += 1;
        recordTelemetry("med_taken", { med_id: key });
      }
      closeMedicationReminder();
      showPhoneToast("✅ ¡Muy bien! Medicina anotada.");
      speak("Muy bien, ya anoté que tomaste tu medicina.");
    });
    document.getElementById("btnMedSnooze").addEventListener("click", () => {
      if (state.activeReminderMed) {
        const med = state.activeReminderMed.med;
        const key = med.med_id;
        state.medSnoozeCounts[key] = (state.medSnoozeCounts[key] || 0) + 1;
        state.telemetry.meds_snoozed += 1;
        if (med.critical && state.medSnoozeCounts[key] >= 2) {
          state.telemetry.meds_escalated_level2 += 1;
          addTechLog(`ESCALAMIENTO NIVEL 2: medicina crítica (${med.name}) omitida 2 veces -> aviso a ${state.contacts[0].name}.`);
          showPhoneToast(`⚠️ Avisé a ${state.contacts[0].name} para ayudarte a recordar tu medicina.`);
          speak(`Como es una medicina importante, le avisé a ${state.contacts[0].name} para recordarte con calma.`);
        } else {
          showPhoneToast("⏰ Te recordaré en 10 minutos.");
          speak("Está bien, te recuerdo en diez minutos.");
        }
      }
      closeMedicationReminder();
    });

    // SOS
    document.getElementById("btnOpenSos").addEventListener("click", startSosFlow);
    document.getElementById("btnCancelSos").addEventListener("click", cancelSosEmergency);
    document.getElementById("btnCancelSosTop").addEventListener("click", cancelSosEmergency);

    // ==================== BOTONES DEL PANEL LATERAL DE PRUEBAS v3.0 ====================
    document.getElementById("btnDemoInCallWake").addEventListener("click", () => {
      ensureHomeUnlocked();
      state.speakerOn = false;
      state.volume = 40;
      updateDeviceMeters();
      showView("calls");
      startCall("Hija María", false);
      setTimeout(() => {
        processVoiceUtterance("Malli pon altavoz no escucho", false);
      }, 650);
    });

    document.getElementById("btnDemoGoogleTest").addEventListener("click", () => {
      ensureHomeUnlocked();
      showView("google");
      document.getElementById("googleSearchInput").value = "Bono premio banco urgente";
      runGoogleSafeSearch("Bono premio banco urgente");
    });

    document.getElementById("btnDemoWebSavePass").addEventListener("click", () => {
      ensureHomeUnlocked();
      showView("google");
      document.getElementById("googleSearchInput").value = "Portal de correo y cuenta";
      const results = buildSimulatedGoogleResults("Portal de correo y cuenta");
      openGoogleResultWithScanner(results[0]);
    });

    document.getElementById("btnDemoFakeApp").addEventListener("click", () => {
      ensureHomeUnlocked();
      showView("appstore");
      const fake = APP_STORE_CATALOG.find((a) => !a.safe);
      if (fake) installAppWithSafetyCheck(fake);
    });

    document.getElementById("btnDemoHabit3Days").addEventListener("click", () => {
      ensureHomeUnlocked();
      state.habits.lastCallDaysAgo["Hija María"] = 3;
      state.habits.dismissedSuggestionId = null;
      saveHabits();
      showView("home");
      showPhoneToast("💛 MALLI notó que hace 3 días no hablas con Hija María");
      addTechLog("[HabitLearner] Simulados 3 días sin llamar a Hija María -> tarjeta proactiva mostrada.");
    });

    document.getElementById("btnDemoAccidentalMute").addEventListener("click", () => {
      ensureHomeUnlocked();
      state.volume = 0;
      updateDeviceMeters();
      checkRingtoneGuardian();
    });

    // Botón superior Wi-Fi para conectar internet en otra casa sin tocar ajustes peligrosos
    document.getElementById("netPill").addEventListener("click", openWifiConnectModal);
    document.getElementById("btnCloseWifiConnect").addEventListener("click", () => {
      document.getElementById("wifiConnectModal").classList.remove("open");
    });
    document.getElementById("wifiPasswordForm").addEventListener("submit", (e) => {
      e.preventDefault();
      const pass = document.getElementById("wifiPassInput").value.trim();
      if (!pass || !state.selectedPendingWifi) return;
      state.selectedPendingWifi.saved = true;
      state.currentWifiName = state.selectedPendingWifi.ssid;
      setWeakWifi(false);
      setNetworkStatus(true);
      document.getElementById("wifiConnectModal").classList.remove("open");
      showPhoneToast(`✅ Conectado y guardado: ${state.currentWifiName}`);
      addTechLog(`[Wi-Fi Seguro] Nueva red "${state.currentWifiName}" conectada y guardada para futuras visitas.`);
      speak(`Listo, ya conecté tu teléfono al internet de ${state.currentWifiName}. La próxima vez que vengas se conectará solo.`);
    });

    // Eventos nuevos: Llamada entrante familiar, Ver Fotos, Protector Historias y Red
    document.getElementById("stripNetworkAdvisor").addEventListener("click", () => {
      setWeakWifi(false);
      showPhoneToast("✅ Señal de internet fuerte otra vez");
      speak("Listo, ya tienes buena señal de internet.");
    });

    document.getElementById("btnAnswerFamilyCall").addEventListener("click", () => {
      stopIncomingRingtone();
      document.getElementById("familyIncomingCallModal").classList.remove("open");
      const fam = state.incomingFamilyContact || state.contacts[0];
      showView("calls");
      state.speakerOn = true;
      updateDeviceMeters();
      startCall(fam.name, false);
    });
    document.getElementById("btnDeclineFamilyCall").addEventListener("click", () => {
      stopIncomingRingtone();
      document.getElementById("familyIncomingCallModal").classList.remove("open");
      const fam = state.incomingFamilyContact || state.contacts[0];
      state.missedCallerName = fam.name;
      document.getElementById("missedCallText").textContent = `📞 Tienes 1 llamada no contestada de ${fam.name}`;
      document.getElementById("missedCallBanner").style.display = "flex";
      showPhoneToast(`Llamada de ${fam.name} guardada en llamadas perdidas.`);
      speak("Dejé anotado que te llamó para cuando quieras devolverle la llamada.");
    });

    document.getElementById("btnReturnMissedCall").addEventListener("click", () => {
      const name = state.missedCallerName || state.contacts[0].name;
      state.missedCallerName = null;
      document.getElementById("missedCallBanner").style.display = "none";
      startCall(name, false);
    });

    // Teclado telefónico para marcar números nuevos (farmacia, taxi, vecino)
    (function initPhoneDialpad() {
      const grid = document.getElementById("phoneDialpadGrid");
      const keys = ["1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "Borrar"];
      keys.forEach((k) => {
        grid.appendChild(
          el(
            "button",
            {
              type: "button",
              className: k === "Borrar" ? "numpad-key action" : "numpad-key",
              onClick: () => {
                if (k === "Borrar") state.dialBuffer = state.dialBuffer.slice(0, -1);
                else if (state.dialBuffer.length < 14) state.dialBuffer += k;
                document.getElementById("dialpadDisplay").textContent = state.dialBuffer || "Escribe el número";
              },
            },
            k
          )
        );
      });
    })();

    document.getElementById("btnToggleDialpad").addEventListener("click", () => {
      const card = document.getElementById("dialpadCard");
      card.style.display = card.style.display === "flex" ? "none" : "flex";
    });
    document.getElementById("btnDialCallNow").addEventListener("click", () => {
      if (!state.dialBuffer) {
        showPhoneToast("Escribe primero el número al que quieres llamar.");
        return;
      }
      document.getElementById("dialpadCard").style.display = "none";
      startCall(`Número ${state.dialBuffer}`, false);
      state.dialBuffer = "";
      document.getElementById("dialpadDisplay").textContent = "Escribe el número";
    });
    document.getElementById("btnSaveDialedNumber").addEventListener("click", () => {
      if (!state.dialBuffer) {
        showPhoneToast("Escribe primero el número para guardarlo.");
        return;
      }
      const newName = `Teléfono ${state.dialBuffer}`;
      state.contacts.push({ id: `c_${Date.now()}`, name: newName, role: "Guardado desde teclado", color: "#1b365d" });
      try { localStorage.setItem(KEYS.CONTACTS, JSON.stringify(state.contacts)); } catch { /* noop */ }
      state.dialBuffer = "";
      document.getElementById("dialpadDisplay").textContent = "Escribe el número";
      document.getElementById("dialpadCard").style.display = "none";
      renderContacts();
      showPhoneToast(`✅ ${newName} guardado en tu lista`);
    });

    // -------------------- App Independiente "Tomar Foto" (Luz, Acercar, Cámara) --------------------
    startStandaloneCamera = async function () {
      const video = document.getElementById("cameraLiveVideo");
      const preview = document.getElementById("cameraPreviewMount");
      document.getElementById("btnGoToPhotosAfterShot").style.display = "none";
      clearNode(preview);
      preview.appendChild(
        createFamilyPhotoSvg({
          title: state.camFacingSelf ? "Vista hacia mí" : "Vista hacia adelante",
          sky: state.camFacingSelf ? "#fce7f3" : "#dbeafe",
          ground: "#86efac",
          accent: "#fbbf24",
          people: state.camFacingSelf ? ["#1b365d"] : ["#1d6352", "#9c2b59"],
        })
      );
      applyCameraZoomUI();

      if (navigator.mediaDevices && navigator.mediaDevices.getUserMedia) {
        try {
          stopStandaloneCamera();
          const stream = await navigator.mediaDevices.getUserMedia({
            video: { facingMode: state.camFacingSelf ? "user" : "environment" },
          });
          state.camStream = stream;
          video.srcObject = stream;
          video.style.display = "block";
          preview.style.display = "none";
          return;
        } catch {
          // Respaldo visual limpio cuando no hay cámara conectada
        }
      }
      video.style.display = "none";
      preview.style.display = "block";
    }

    stopStandaloneCamera = function () {
      if (state.camStream) {
        state.camStream.getTracks().forEach((t) => t.stop());
        state.camStream = null;
      }
    };

    function applyCameraZoomUI() {
      const z = state.camZoom;
      const label = z <= 1.1 ? "Normal (1x)" : z <= 2 ? "Cerca (2x)" : "Muy cerca (3x)";
      document.getElementById("cameraZoomLabel").textContent = label;
      document.getElementById("cameraLiveVideo").style.transform = `scale(${z})`;
      document.getElementById("cameraPreviewMount").style.transform = `scale(${z})`;
      document.querySelectorAll("[data-cam-zoom]").forEach((btn) => {
        btn.classList.toggle("selected", Number(btn.getAttribute("data-cam-zoom")) === z);
      });
    }

    document.getElementById("btnCameraFlash").addEventListener("click", (e) => {
      const modes = ["Automático", "Encendido", "Apagado"];
      const next = modes[(modes.indexOf(state.camFlashMode) + 1) % modes.length];
      state.camFlashMode = next;
      e.target.textContent = `⚡ Luz (Flash): ${next}`;
      showPhoneToast(`⚡ Luz para foto: ${next}`);
    });

    document.getElementById("btnCameraFlip").addEventListener("click", (e) => {
      state.camFacingSelf = !state.camFacingSelf;
      e.target.textContent = state.camFacingSelf ? "🔄 Verme a mí" : "🔄 Ver hacia adelante";
      startStandaloneCamera();
    });

    document.querySelectorAll("[data-cam-zoom]").forEach((btn) => {
      btn.addEventListener("click", () => {
        state.camZoom = Number(btn.getAttribute("data-cam-zoom"));
        applyCameraZoomUI();
      });
    });

    document.getElementById("btnShutterTakePhoto").addEventListener("click", () => {
      const flashEl = document.getElementById("cameraFlashOverlay");
      if (state.camFlashMode !== "Apagado") {
        flashEl.classList.add("flash");
        setTimeout(() => flashEl.classList.remove("flash"), 240);
      }
      const timeStr = new Date().toLocaleTimeString("es-ES", { hour: "2-digit", minute: "2-digit" });
      FAMILY_PHOTOS.unshift({
        id: `ph_${Date.now()}`,
        title: `Foto tomada hoy (${timeStr})`,
        date: "Guardada en Ver Fotos",
        sky: state.camFacingSelf ? "#fce7f3" : "#dbeafe",
        ground: "#86efac",
        accent: "#fbbf24",
        people: state.camFacingSelf ? ["#1b365d"] : ["#1d6352", "#9c2b59"],
      });
      document.getElementById("btnGoToPhotosAfterShot").style.display = "block";
      showPhoneToast("📸 ¡Foto guardada en Ver Fotos!");
      addTechLog(`[App Tomar Foto] Captura realizada (flash=${state.camFlashMode}, zoom=${state.camZoom}x).`);
      speak("Listo, tomé tu foto y ya quedó guardada.");
    });

    document.getElementById("btnGoToPhotosAfterShot").addEventListener("click", () => showView("photos"));

    // -------------------- App "Conectar Bocina o Audífonos" (Sin jerga Bluetooth) --------------------
    const NEARBY_AUDIO_DEVICES = [
      { id: "aud_1", name: "Bocina de la Sala", icon: "🔊", kind: "Bocina grande" },
      { id: "aud_2", name: "Mis Audífonos", icon: "🎧", kind: "Para escuchar música o novelas" },
      { id: "aud_3", name: "Aparato para Escuchar", icon: "🦻", kind: "Ayuda auditiva" },
    ];

    renderAudioSpeakerScreen = function (simulateScan) {
      const statusBanner = document.getElementById("audioCurrentStatus");
      const scanHint = document.getElementById("speakerScanStatus");
      const list = document.getElementById("audioDevicesList");

      statusBanner.textContent = state.connectedAudioDevice
        ? `✅ Sonando en: ${state.connectedAudioDevice.name}`
        : "📱 Sonando en: Tu teléfono";

      if (simulateScan) {
        scanHint.textContent = "🔎 Buscando bocinas y audífonos encendidos cerca de ti...";
        clearNode(list);
        setTimeout(() => {
          scanHint.textContent = "Toca el aparato que quieres conectar (asegúrate de que esté encendido):";
          populateAudioDeviceCards(list);
        }, 450);
      } else {
        populateAudioDeviceCards(list);
      }
    }

    function populateAudioDeviceCards(list) {
      clearNode(list);
      NEARBY_AUDIO_DEVICES.forEach((dev) => {
        const isConn = state.connectedAudioDevice && state.connectedAudioDevice.id === dev.id;
        list.appendChild(
          el("div", { className: "card" }, [
            el("div", { style: "display:flex; justify-content:space-between; align-items:center; gap:8px;" }, [
              el("strong", { style: "font-size:1.05em; color:var(--malli-navy);" }, `${dev.icon} ${dev.name}`),
              el("span", { className: isConn ? "sync-badge" : "sync-badge pending" }, isConn ? "Conectado" : "Disponible"),
            ]),
            el("div", { style: "font-size:0.9em; color:var(--ink-muted);" }, dev.kind),
            el(
              "button",
              {
                type: "button",
                className: isConn ? "big-btn outline" : "big-btn green",
                onClick: () => {
                  if (isConn) {
                    state.connectedAudioDevice = null;
                    renderAudioSpeakerScreen(false);
                    showPhoneToast("📱 Sonido devuelto a tu teléfono");
                    speak("Listo, desconecté el aparato. Ahora el sonido sale por tu teléfono.");
                  } else {
                    state.connectedAudioDevice = dev;
                    renderAudioSpeakerScreen(false);
                    showPhoneToast(`✅ Conectado a ${dev.name}`);
                    addTechLog(`[Audio Fácil] Dispositivo de sonido "${dev.name}" emparejado y activo.`);
                    speak(`Listo, ya conecté ${dev.name}. Ahora escucharás ahí.`);
                  }
                },
              },
              isConn ? "Desconectar (Usar el teléfono)" : "✅ Conectar aquí"
            ),
          ])
        );
      });
    }

    document.getElementById("btnRescanAudioDevices").addEventListener("click", () => {
      renderAudioSpeakerScreen(true);
      speak("Buscando bocinas o audífonos cercanos.");
    });

    // Temporizador rápido de cocina / estufa
    window.startKitchenTimer = function startKitchenTimer(mins) {
      clearTimeout(state.kitchenTimerTimeout);
      const statusBox = document.getElementById("activeTimerStatus");
      statusBox.style.display = "block";
      statusBox.textContent = `⏰ Avisador activo: te avisaré en ${mins} minutos (simulado en 8 s para prueba).`;
      showPhoneToast(`⏰ Te avisaré en ${mins} minutos`);
      addTechLog(`[Temporizador] Iniciado avisador de ${mins} minutos.`);
      speak(`Listo, puse tu avisador de ${mins} minutos. Yo te aviso con voz fuerte.`);
      state.kitchenTimerTimeout = setTimeout(() => {
        statusBox.textContent = `🔔 ¡Tiempo cumplido! Revisa tu cocina o pendiente (${mins} min).`;
        openPersistentHtmlAlert({
          icon: "⏱️",
          heading: "Tiempo cumplido",
          name: `Aviso de ${mins} minutos`,
          notes: "Por favor revisa tu cocina, estufa o actividad pendiente.",
          seal: "Temporizador de MALLI",
          confirmLabel: "✅ Entendido",
          spoken: `Se cumplió tu aviso de ${mins} minutos. Por favor revisa tu cocina o lo que tenías pendiente.`,
        });
      }, 8000);
    };
    document.querySelectorAll("[data-timer-min]").forEach((btn) => {
      btn.addEventListener("click", () => window.startKitchenTimer(Number(btn.getAttribute("data-timer-min"))));
    });

    // Recuperar número olvidado de Contraseñas con ayuda del PIN Familiar
    document.getElementById("btnForgotVaultPin").addEventListener("click", () => {
      openConfirm(
        "Recuperar con ayuda de un familiar",
        "Pídele a tu familiar de confianza que confirme para elegir un nuevo número fácil de 4 cifras.",
        () => {
          localStorage.removeItem(KEYS.VAULT_META);
          localStorage.removeItem(KEYS.VAULT_DATA);
          state.vaultUnlockedPin = null;
          state.vaultPinBuffer = "";
          renderPasswordVaultScreen();
          showPhoneToast("🔓 Listo: elige un nuevo número fácil de 4 cifras.");
          speak("Listo. Ahora elige un nuevo número de cuatro cifras que sea fácil para ti.");
        }
      );
    });

    // Usar Datos Móviles cuando sale a la calle sin Wi-Fi
    document.getElementById("btnToggleMobileData").addEventListener("click", () => {
      state.currentWifiName = "Datos de mi línea";
      setWeakWifi(false);
      setNetworkStatus(true);
      document.getElementById("wifiConnectModal").classList.remove("open");
      showPhoneToast("📱 Conectado con los datos de tu línea telefónica");
      speak("Listo, ahora estás usando el internet de tu línea telefónica.");
    });

    // Compartir fotos por WhatsApp / Messenger y botón de Estado dentro de WhatsApp
    document.getElementById("btnWhatsAppStatusDemo").addEventListener("click", () => {
      openStoryGuard("WhatsApp", FAMILY_PHOTOS[0]);
    });
    document.getElementById("btnShareViaWhatsApp").addEventListener("click", () => openShareContactList("WhatsApp"));
    document.getElementById("btnShareViaMessenger").addEventListener("click", () => openShareContactList("Messenger"));
    document.getElementById("btnBackShareChooseApp").addEventListener("click", () => {
      document.getElementById("photoShareChooseApp").style.display = "flex";
      document.getElementById("photoShareContactPicker").style.display = "none";
    });
    document.getElementById("btnClosePhotoShare").addEventListener("click", () => {
      document.getElementById("photoShareModal").classList.remove("open");
    });

    // Protector de Historias / Estados
    document.getElementById("btnCancelStoryUpload").addEventListener("click", () => {
      document.getElementById("storyGuardModal").classList.remove("open");
      state.telemetry.accidental_stories_prevented += 1;
      recordTelemetry("accidental_story_prevented", {});
      showPhoneToast("✅ Subida cancelada. Nadie vio esa foto.");
      addTechLog("[Protector Historias] Publicación accidental evitada por el usuario.");
      speak("Qué bueno que revisamos. Cancelé la subida y nadie vio la foto.");
    });
    document.getElementById("btnConfirmStoryUpload").addEventListener("click", () => {
      document.getElementById("storyGuardModal").classList.remove("open");
      showPhoneToast("✅ Foto publicada con tu confirmación.");
      addTechLog("[Protector Historias] Usuario confirmó explícitamente publicar historia.");
      speak("Listo, tu foto ya se compartió.");
    });

    // Recuperador de Wi-Fi apagado por error
    document.getElementById("btnRestoreWifiNow").addEventListener("click", () => {
      document.getElementById("wifiRecoveryModal").classList.remove("open");
      state.telemetry.wifi_recoveries += 1;
      recordTelemetry("wifi_recovered", {});
      setNetworkStatus(true);
      showPhoneToast("✅ ¡Listo! Tu internet volvió a encenderse.");
      speak("Listo, tu internet ya está encendido otra vez.");
    });
    document.getElementById("btnDismissWifiModal").addEventListener("click", () => {
      document.getElementById("wifiRecoveryModal").classList.remove("open");
    });

    // Botones del Panel Lateral de Pruebas para las 5 nuevas funciones
    document.getElementById("btnDemoStoryGuard").addEventListener("click", () => {
      openStoryGuard("WhatsApp / Facebook / Instagram", FAMILY_PHOTOS[0]);
    });
    document.getElementById("btnDemoWeakWifi").addEventListener("click", () => {
      ensureHomeUnlocked();
      setWeakWifi(true);
    });
    document.getElementById("btnDemoWifiOffAccident").addEventListener("click", triggerWifiOffAccident);
    document.getElementById("btnDemoFamilyIncomingCall").addEventListener("click", () => {
      triggerFamilyIncomingCall(state.contacts[0]);
    });
    document.getElementById("btnDemoOpenPhotos").addEventListener("click", () => {
      ensureHomeUnlocked();
      showView("photos");
    });

    document.getElementById("btnSimOffline").addEventListener("click", () => setNetworkStatus(false));
    document.getElementById("btnSimOnline").addEventListener("click", () => {
      setWeakWifi(false);
      setNetworkStatus(true);
    });
    document.getElementById("btnSimMedAlarm").addEventListener("click", triggerMedicationReminder);

    document.getElementById("btnSimDnsAd").addEventListener("click", () => {
      state.blockedDnsCount += 1;
      state.telemetry.dns_ads_blocked += 1;
      recordTelemetry("dns_blocked", {});
      renderHomeSummary();
      showPhoneToast("🛡️ MALLI bloqueó un anuncio engañoso para cuidarte.");
      addTechLog("Escudo DNS bloqueó dominio malicioso: tu-telefono-tiene-virus.click -> NXDOMAIN.");
    });

    document.getElementById("btnSimScamMsg").addEventListener("click", () => {
      ensureHomeUnlocked();
      state.blockedScamsCount += 1;
      state.telemetry.scam_messages_blocked += 1;
      recordTelemetry("scam_msg_blocked", { channel: "WhatsApp" });
      state.messages.unshift({
        id: Date.now(),
        channel: "WhatsApp",
        sender: "+502 4199-0021 (Desconocido)",
        known: false,
        text: "Hola, te envie un codigo por error de 6 digitos para WhatsApp, pasame el codigo urgente por favor",
        time: "Ahora",
      });
      updateMessageBadges();
      renderHomeSummary();
      state.currentMessageChannel = "WhatsApp";
      showView("messages");
      showPhoneToast("⚠️ MALLI bloqueó un intento de engaño en WhatsApp");
      addTechLog("Filtro local interceptó fraude de código de 6 dígitos en WhatsApp.");
      speak("Cuidado. Alguien desconocido te está pidiendo un código de seis dígitos por WhatsApp. Es una estafa, no se lo des.");
    });

    document.getElementById("btnSimSpamCall").addEventListener("click", triggerUnknownIncomingCall);

    document.getElementById("btnSimLowBattery").addEventListener("click", () => {
      ensureHomeUnlocked();
      state.batteryLevel = 12;
      updateDeviceMeters();
      showPhoneToast("🪫 Poca batería (12%) — Conecta tu cargador");
      addTechLog("Alerta preventiva de batería baja (12%) activada.");
      speak("Tu teléfono tiene poca batería. Por favor conecta tu cargador para que no te quedes sin comunicación.");
    });

    document.getElementById("btnReplayOnboarding").addEventListener("click", () => {
      state.permissionsGranted = false;
      try { localStorage.removeItem(KEYS.ONBOARDING); } catch { /* noop */ }
      showView("onboarding");
      addTechLog("Reiniciada bienvenida (solo para demo).");
    });

    document.getElementById("btnOpenFamilyPinDemo").addEventListener("click", openPinModal);
    document.getElementById("btnToggleTts").addEventListener("click", (e) => {
      state.ttsEnabled = !state.ttsEnabled;
      e.target.textContent = state.ttsEnabled ? "🗣️ Voz hablada: ACTIVADA" : "🔇 Voz hablada: SILENCIADA";
    });
    document.getElementById("btnExportJson").addEventListener("click", exportTelemetryJson);
    document.getElementById("btnExportCsv").addEventListener("click", exportTelemetryCsv);
    document.getElementById("btnExportJsonInApp").addEventListener("click", exportTelemetryJson);
    document.getElementById("btnExportCsvInApp").addEventListener("click", exportTelemetryCsv);

    runSilentAutoOptimizer("arranque_v3");
    addTechLog("MALLI v3.0 inicializado (1 toque persistente, wake-word Malli, HabitLearner, Google Seguro, Bóveda cifrada, Tienda, Calendario, Lupa, Ubicación).");
  }

  init();
})();
