const splitList = (val) =>
  val
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean);

// Si el médico abrió el enlace desde un código QR (?code=XXXXXX), prellenar automáticamente
(function preloadCodeFromUrl() {
  const params = new URLSearchParams(window.location.search);
  const code = (params.get("code") || "").replace(/[^0-9]/g, "");
  if (code) {
    const input = document.getElementById("sessionCode");
    if (input) input.value = code;
  }
})();

document.getElementById("btnGenSession").addEventListener("click", async () => {
  const patientId = document.getElementById("patientId").value.trim() || "usr_001";
  const res = await fetch("/api/session", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ patient_id: patientId }),
  });
  const data = await res.json();
  const resultBox = document.getElementById("sessionResult");
  resultBox.textContent = "";

  if (!res.ok) {
    const err = document.createElement("p");
    err.style.color = "#c62828";
    err.textContent = data.error || "No se pudo generar el código.";
    resultBox.appendChild(err);
    return;
  }

  document.getElementById("sessionCode").value = data.code;

  const codeDiv = document.createElement("div");
  codeDiv.className = "code-box";
  codeDiv.textContent = data.code;

  const expP = document.createElement("p");
  expP.style.cssText = "color:#5a6778; margin:6px 0 0;";
  expP.textContent = `Válido hasta: ${data.expires_at}`;

  resultBox.appendChild(codeDiv);
  resultBox.appendChild(expP);
});

document.getElementById("doctorForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  const payload = {
    session_code: document.getElementById("sessionCode").value.trim(),
    doctor_name: document.getElementById("doctorName").value.trim(),
    license_id: document.getElementById("licenseId").value.trim(),
    medical_profile: {
      blood_type: document.getElementById("bloodType").value.trim(),
      conditions: splitList(document.getElementById("conditions").value),
      allergies: splitList(document.getElementById("allergies").value),
      diet_rules: splitList(document.getElementById("dietRules").value),
    },
    medications: [
      {
        name: document.getElementById("medName").value.trim(),
        dose: document.getElementById("medDose").value.trim(),
        schedule_24h: splitList(document.getElementById("medSchedule").value),
        instructions: document.getElementById("medInstructions").value.trim(),
        critical: true,
      },
    ],
    emergency_triggers: splitList(document.getElementById("triggers").value),
  };

  const res = await fetch("/api/doctor/record", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  });
  const data = await res.json();
  const statusEl = document.getElementById("saveStatus");
  const outEl = document.getElementById("signedOutput");

  if (!res.ok) {
    statusEl.style.color = "#c62828";
    statusEl.textContent = "Error: " + (data.error || "No se pudo guardar.");
    outEl.style.display = "none";
    return;
  }

  statusEl.style.color = "#1b8a5a";
  statusEl.textContent = "Ficha médica firmada y guardada en Capa Nivel 1 (solo lectura para la IA).";
  outEl.style.display = "block";
  outEl.textContent = JSON.stringify(data.record, null, 2);
});

async function runTriage(sosHeld) {
  const patientId = document.getElementById("patientId").value.trim() || "usr_001";
  const utterance = document.getElementById("utterance").value;
  const res = await fetch("/api/triage", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      patient_id: patientId,
      utterance,
      sos_button_held: sosHeld,
    }),
  });
  const data = await res.json();
  const out = document.getElementById("triageOutput");
  out.style.display = "block";
  out.textContent = JSON.stringify(data, null, 2);
}

document.getElementById("btnTriage").addEventListener("click", () => runTriage(false));
document.getElementById("btnSos").addEventListener("click", () => runTriage(true));
