"""
Servidor web endurecido para el Portal Médico, Sincronización Offline-First y Simulador de Triage (v2.0).

Mejoras de seguridad e integración:
- Secreto persistente autogenerado (nunca literal fijo).
- Límite estricto de 64 KB en cuerpos JSON y timeout de sockets.
- Rate limiting por IP en endpoints sensibles.
- Autenticación por X-Device-Token en lectura clínica y sincronización offline.
- CORS restringido a orígenes locales + manejo de preflight OPTIONS + cabeceras CSP/nosniff.
- Sirve también el prototipo del Launcher MALLI en /launcher/ para pruebas integradas sin fricción CORS.

Ejecución:
    python3 portal_medico/app.py
"""

from __future__ import annotations

import json
import os
import re
import threading
import time
from collections import defaultdict, deque
from dataclasses import asdict
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any, Deque, Dict, Optional
from urllib.parse import urlparse

from medical_store import MedicalStore, SessionLockedError
from triage_engine import evaluate_triage

BASE_DIR = Path(__file__).resolve().parent
STATIC_DIR = BASE_DIR / "static"
LAUNCHER_DIR = BASE_DIR.parent / "launcher_html"
DB_PATH = BASE_DIR / "data" / "agetech_pilot.db"

MAX_BODY_BYTES = 65_536  # 64 KB
LOCAL_ORIGIN_RE = re.compile(r"^https?://(127\.0\.0\.1|localhost)(:\d+)?$")

store = MedicalStore(DB_PATH)
DEFAULT_PATIENT_ID = "usr_001"
DEFAULT_DEVICE_TOKEN = store.issue_device_token(DEFAULT_PATIENT_ID)


class RateLimiter:
    """Limitador simple por ventana deslizante (thread-safe) para proteger endpoints sensibles."""

    def __init__(self, max_requests: int = 10, window_seconds: int = 60) -> None:
        self.max_requests = max_requests
        self.window_seconds = window_seconds
        self._hits: Dict[str, Deque[float]] = defaultdict(deque)
        self._lock = threading.Lock()

    def allow(self, key: str) -> bool:
        now = time.monotonic()
        cutoff = now - self.window_seconds
        with self._lock:
            q = self._hits[key]
            while q and q[0] < cutoff:
                q.popleft()
            if len(q) >= self.max_requests:
                return False
            q.append(now)
            return True


sensitive_limiter = RateLimiter(max_requests=15, window_seconds=60)


class PayloadTooLargeError(ValueError):
    pass


class PortalHandler(BaseHTTPRequestHandler):
    timeout = 10

    def _allowed_cors_origin(self) -> Optional[str]:
        origin = self.headers.get("Origin", "").strip()
        if not origin:
            return None
        if origin == "null" or LOCAL_ORIGIN_RE.match(origin):
            return origin
        return None

    def _send_common_headers(self) -> None:
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("Referrer-Policy", "no-referrer")
        self.send_header(
            "Content-Security-Policy",
            "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:;",
        )
        allowed_origin = self._allowed_cors_origin()
        if allowed_origin:
            self.send_header("Access-Control-Allow-Origin", allowed_origin)
            self.send_header("Vary", "Origin")
            self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
            self.send_header("Access-Control-Allow-Headers", "Content-Type, X-Device-Token")

    def _send_json(self, payload: Dict[str, Any], status: int = HTTPStatus.OK) -> None:
        body = json.dumps(payload, ensure_ascii=False, indent=2).encode("utf-8")
        self.send_response(status)
        self._send_common_headers()
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def _read_json(self) -> Dict[str, Any]:
        raw_len = self.headers.get("Content-Length", "0").strip()
        try:
            length = int(raw_len)
        except ValueError as exc:
            raise ValueError("Content-Length inválido.") from exc
        if length < 0:
            raise ValueError("Content-Length negativo.")
        if length > MAX_BODY_BYTES:
            raise PayloadTooLargeError(f"El cuerpo excede el límite permitido de {MAX_BODY_BYTES} bytes.")
        raw = self.rfile.read(length) if length > 0 else b"{}"
        data = json.loads(raw.decode("utf-8"))
        if not isinstance(data, dict):
            raise ValueError("El payload JSON debe ser un objeto.")
        return data

    def _serve_file(self, base_dir: Path, filename: str, content_type: str) -> None:
        # Prevenir directory traversal
        resolved_base = base_dir.resolve()
        file_path = (resolved_base / filename).resolve()
        if not str(file_path).startswith(str(resolved_base)) or not file_path.is_file():
            self.send_error(HTTPStatus.NOT_FOUND, "Archivo no encontrado")
            return
        data = file_path.read_bytes()
        self.send_response(HTTPStatus.OK)
        self._send_common_headers()
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def _client_ip(self) -> str:
        return self.client_address[0] if self.client_address else "unknown"

    def _require_device_auth(self, patient_id: str) -> bool:
        token = self.headers.get("X-Device-Token", "").strip()
        if not store.verify_device_token(token, patient_id=patient_id):
            self._send_json(
                {"error": "No autorizado: se requiere cabecera X-Device-Token válida."},
                status=HTTPStatus.UNAUTHORIZED,
            )
            return False
        return True

    def do_OPTIONS(self) -> None:
        self.send_response(HTTPStatus.NO_CONTENT)
        self._send_common_headers()
        self.send_header("Content-Length", "0")
        self.end_headers()

    def do_GET(self) -> None:
        parsed = urlparse(self.path)
        route = parsed.path

        # Portal Médico estático
        if route in ("/", "/index.html"):
            self._serve_file(STATIC_DIR, "index.html", "text/html; charset=utf-8")
            return
        if route == "/app.js":
            self._serve_file(STATIC_DIR, "app.js", "application/javascript; charset=utf-8")
            return

        # Prototipo Launcher MALLI servido desde el mismo origen (cero problemas CORS)
        if route in ("/launcher", "/launcher/", "/launcher/index.html"):
            self._serve_file(LAUNCHER_DIR, "index.html", "text/html; charset=utf-8")
            return
        if route == "/launcher/styles.css":
            self._serve_file(LAUNCHER_DIR, "styles.css", "text/css; charset=utf-8")
            return
        if route == "/launcher/app.js":
            self._serve_file(LAUNCHER_DIR, "app.js", "application/javascript; charset=utf-8")
            return
        if route == "/launcher/qr_generator.js":
            self._serve_file(LAUNCHER_DIR, "qr_generator.js", "application/javascript; charset=utf-8")
            return
        if route == "/launcher/crypto_vault.js":
            self._serve_file(LAUNCHER_DIR, "crypto_vault.js", "application/javascript; charset=utf-8")
            return

        # Bootstrap seguro solo desde loopback (127.0.0.1 / ::1) para demo local
        if route == "/api/device/bootstrap":
            if self._client_ip() not in ("127.0.0.1", "::1"):
                self._send_json({"error": "Bootstrap disponible solo en localhost."}, status=HTTPStatus.FORBIDDEN)
                return
            self._send_json({"patient_id": DEFAULT_PATIENT_ID, "device_token": DEFAULT_DEVICE_TOKEN})
            return

        if route.startswith("/api/record/"):
            patient_id = route.removeprefix("/api/record/").strip("/")
            if not self._require_device_auth(patient_id):
                return
            try:
                records = store.list_clinical_records(patient_id)
                latest = records[0] if records else None
                self._send_json({"found": latest is not None, "verified": True, "record": latest, "records": records})
            except ValueError as exc:
                self._send_json({"error": str(exc)}, status=HTTPStatus.CONFLICT)
            return

        self.send_error(HTTPStatus.NOT_FOUND, "Ruta no encontrada")

    def do_POST(self) -> None:
        parsed = urlparse(self.path)
        route = parsed.path

        try:
            body = self._read_json()
        except PayloadTooLargeError as exc:
            self._send_json({"error": str(exc)}, status=HTTPStatus.REQUEST_ENTITY_TOO_LARGE)
            return
        except (json.JSONDecodeError, ValueError) as exc:
            self._send_json({"error": f"Solicitud inválida: {exc}"}, status=HTTPStatus.BAD_REQUEST)
            return

        if route == "/api/session":
            if not sensitive_limiter.allow(f"session:{self._client_ip()}"):
                self._send_json({"error": "Demasiadas solicitudes. Intenta en un minuto."}, status=HTTPStatus.TOO_MANY_REQUESTS)
                return
            patient_id = str(body.get("patient_id", DEFAULT_PATIENT_ID)).strip() or DEFAULT_PATIENT_ID
            session = store.create_consultation_session(patient_id=patient_id, ttl_minutes=30)
            self._send_json(session, status=HTTPStatus.CREATED)
            return

        if route == "/api/doctor/record":
            if not sensitive_limiter.allow(f"doctor:{self._client_ip()}"):
                self._send_json({"error": "Demasiados intentos. Intenta más tarde."}, status=HTTPStatus.TOO_MANY_REQUESTS)
                return
            try:
                signed = store.save_doctor_record(
                    session_code=str(body.get("session_code", "")).strip(),
                    doctor_name=str(body.get("doctor_name", "")),
                    license_id=str(body.get("license_id", "")),
                    medical_profile=body.get("medical_profile", {}),
                    medications=body.get("medications", []),
                    emergency_triggers=body.get("emergency_triggers"),
                    session_token=body.get("session_token"),
                )
                self._send_json({"saved": True, "record": signed}, status=HTTPStatus.CREATED)
            except SessionLockedError as exc:
                self._send_json({"error": str(exc)}, status=HTTPStatus.TOO_MANY_REQUESTS)
            except ValueError as exc:
                self._send_json({"error": str(exc)}, status=HTTPStatus.BAD_REQUEST)
            return

        if route == "/api/sync/records":
            patient_id = str(body.get("patient_id", DEFAULT_PATIENT_ID)).strip() or DEFAULT_PATIENT_ID
            if not self._require_device_auth(patient_id):
                return
            try:
                synced = store.sync_offline_records(patient_id=patient_id, records=body.get("records", []))
                self._send_json({"synced": True, "count": len(synced), "records": synced}, status=HTTPStatus.OK)
            except ValueError as exc:
                self._send_json({"error": str(exc)}, status=HTTPStatus.BAD_REQUEST)
            return

        if route == "/api/triage":
            patient_id = str(body.get("patient_id", DEFAULT_PATIENT_ID)).strip() or DEFAULT_PATIENT_ID
            utterance = str(body.get("utterance", ""))
            sos_held = bool(body.get("sos_button_held", False))
            record = store.get_latest_clinical_record(patient_id)
            decision = evaluate_triage(
                user_utterance=utterance,
                clinical_record=record,
                sos_button_held=sos_held,
                simulation_mode=True,
            )
            self._send_json(asdict(decision))
            return

        self.send_error(HTTPStatus.NOT_FOUND, "Endpoint no encontrado")


def main() -> None:
    host = "127.0.0.1"
    port = int(os.environ.get("PORT", "8080"))
    server = ThreadingHTTPServer((host, port), PortalHandler)
    print(f"Portal Médico AgeTech ejecutándose en http://{host}:{port}")
    print(f"Launcher MALLI integrado disponible en http://{host}:{port}/launcher/")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nServidor detenido.")
    finally:
        server.server_close()


if __name__ == "__main__":
    main()
