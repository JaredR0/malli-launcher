"""
Módulo de Almacenamiento Seguro de Memoria en Dos Capas — Esquema agetech-fhir-lite-v2.

- Capa Nivel 1 (Datos Clínicos Validados):
  Escrita únicamente por un médico (vía Portal Web con código temporal de un solo uso
  en transacción atómica, o sincronizada desde el formulario en el teléfono del paciente
  con Doble Sello: local_integrity_hash + server_signature).
  La IA tiene acceso estricto de SOLO LECTURA.
- Capa Nivel 2 (Memoria Personal / Rutinas):
  Aprendida por conversación con el adulto mayor. Cualquier mención de nuevos
  medicamentos queda registrada como "pending_doctor_or_family_verification".
"""

from __future__ import annotations

import hashlib
import hmac
import json
import os
import re
import secrets
import sqlite3
import uuid
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any, Dict, List, Optional

SCHEMA_VERSION = "agetech-fhir-lite-v2"
TIME_24H_RE = re.compile(r"^([01]\d|2[0-3]):[0-5]\d$")
MAX_SESSION_FAILED_ATTEMPTS = 3


class ClinicalWriteViolationError(PermissionError):
    """Se lanza si la IA o un proceso no autorizado intenta modificar la Capa Nivel 1."""


class SessionLockedError(ValueError):
    """Se lanza cuando un código de consulta fue bloqueado por exceso de intentos fallidos."""


def load_or_create_signing_secret(secret_file: Path, env_var: str = "AGETECH_SIGNING_SECRET") -> str:
    """Obtiene el secreto de firma desde entorno o genera uno aleatorio persistente (0600)."""
    env_val = os.environ.get(env_var, "").strip()
    if env_val:
        return env_val

    secret_file.parent.mkdir(parents=True, exist_ok=True)
    if secret_file.exists():
        stored = secret_file.read_text(encoding="utf-8").strip()
        if len(stored) >= 32:
            return stored

    generated = secrets.token_hex(32)
    secret_file.write_text(generated, encoding="utf-8")
    try:
        os.chmod(secret_file, 0o600)
    except OSError:
        pass
    return generated


def compute_local_integrity_hash(record: Dict[str, Any]) -> str:
    """
    Calcula el SHA-256 canónico del contenido clínico independiente del estado de sincronización
    y de la contrafirma del servidor. Permite verificar integridad tanto offline como online.
    """
    copy_rec = json.loads(json.dumps(record))
    copy_rec.pop("sync_status", None)
    validated = copy_rec.get("validated_by")
    if isinstance(validated, dict):
        validated.pop("local_integrity_hash", None)
        validated.pop("server_signature", None)

    canonical = json.dumps(copy_rec, sort_keys=True, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    return f"sha256:{hashlib.sha256(canonical).hexdigest()}"


def validate_medications(medications: Any) -> List[Dict[str, Any]]:
    """Valida estrictamente la lista de medicamentos y sus horarios HH:MM (24h)."""
    if not isinstance(medications, list) or len(medications) == 0:
        raise ValueError("Debe registrar al menos un medicamento válido.")

    normalized: List[Dict[str, Any]] = []
    for idx, med in enumerate(medications, start=1):
        if not isinstance(med, dict):
            raise ValueError(f"El medicamento #{idx} tiene un formato inválido.")

        name = str(med.get("name", "")).strip()
        dose = str(med.get("dose", "")).strip()
        if not name or not dose:
            raise ValueError(f"El medicamento #{idx} requiere nombre y dosis.")

        raw_schedule = med.get("schedule_24h", med.get("schedule"))
        if not isinstance(raw_schedule, list) or len(raw_schedule) == 0:
            raise ValueError(f"El medicamento '{name}' requiere al menos un horario en formato HH:MM.")

        clean_times: List[str] = []
        for t in raw_schedule:
            t_str = str(t).strip()
            if not TIME_24H_RE.match(t_str):
                raise ValueError(
                    f"Horario inválido '{t_str}' en '{name}'. Use formato 24h HH:MM (ej. 08:00, 20:00)."
                )
            if t_str not in clean_times:
                clean_times.append(t_str)

        normalized.append(
            {
                "med_id": str(med.get("med_id") or f"med_{idx:02d}").strip(),
                "name": name,
                "dose": dose,
                "schedule_24h": sorted(clean_times),
                "instructions": str(med.get("instructions", "")).strip(),
                "critical": bool(med.get("critical", True)),
            }
        )
    return normalized


def _normalize_str_list(value: Any) -> List[str]:
    if not isinstance(value, list):
        return []
    return [str(item).strip() for item in value if str(item).strip()]


class MedicalStore:
    def __init__(self, db_path: str | Path, signing_secret: Optional[str] = None) -> None:
        self.db_path = Path(db_path)
        self.db_path.parent.mkdir(parents=True, exist_ok=True)
        if signing_secret is None:
            secret = load_or_create_signing_secret(self.db_path.parent / ".secret_key")
        else:
            if len(signing_secret.strip()) < 8:
                raise ValueError("El secreto de firma debe tener al menos 8 caracteres.")
            secret = signing_secret.strip()
        self._signing_secret = secret.encode("utf-8")
        self._init_db()

    def _connect(self) -> sqlite3.Connection:
        conn = sqlite3.connect(self.db_path, timeout=5.0, isolation_level=None)
        conn.row_factory = sqlite3.Row
        conn.execute("PRAGMA journal_mode=WAL;")
        conn.execute("PRAGMA foreign_keys=ON;")
        conn.execute("PRAGMA busy_timeout=5000;")
        return conn

    def _init_db(self) -> None:
        conn = self._connect()
        try:
            conn.executescript(
                """
                CREATE TABLE IF NOT EXISTS consultation_sessions (
                    code TEXT PRIMARY KEY,
                    session_token TEXT NOT NULL,
                    patient_id TEXT NOT NULL,
                    created_at TEXT NOT NULL,
                    expires_at TEXT NOT NULL,
                    used INTEGER NOT NULL DEFAULT 0,
                    failed_attempts INTEGER NOT NULL DEFAULT 0
                );

                CREATE TABLE IF NOT EXISTS clinical_records_level1 (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    record_uuid TEXT UNIQUE NOT NULL,
                    patient_id TEXT NOT NULL,
                    validation_origin TEXT NOT NULL,
                    sync_status TEXT NOT NULL,
                    payload_json TEXT NOT NULL,
                    local_integrity_hash TEXT NOT NULL,
                    server_signature TEXT NOT NULL,
                    doctor_name TEXT NOT NULL,
                    license_id TEXT NOT NULL,
                    created_at TEXT NOT NULL
                );

                CREATE TABLE IF NOT EXISTS personal_memory_level2 (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    patient_id TEXT NOT NULL,
                    category TEXT NOT NULL,
                    content TEXT NOT NULL,
                    status TEXT NOT NULL DEFAULT 'confirmed',
                    created_at TEXT NOT NULL
                );

                CREATE TABLE IF NOT EXISTS device_tokens (
                    token TEXT PRIMARY KEY,
                    patient_id TEXT NOT NULL,
                    created_at TEXT NOT NULL
                );
                """
            )
        finally:
            conn.close()

    # ------------------------------------------------------------------
    # Tokens de Dispositivo (Autenticación local de lectura y sync)
    # ------------------------------------------------------------------
    def issue_device_token(self, patient_id: str) -> str:
        patient_id = patient_id.strip() or "usr_001"
        conn = self._connect()
        try:
            row = conn.execute(
                "SELECT token FROM device_tokens WHERE patient_id = ? LIMIT 1",
                (patient_id,),
            ).fetchone()
            if row:
                return str(row["token"])
            token = secrets.token_urlsafe(32)
            now = datetime.now(timezone.utc).isoformat()
            conn.execute(
                "INSERT INTO device_tokens (token, patient_id, created_at) VALUES (?, ?, ?)",
                (token, patient_id, now),
            )
            return token
        finally:
            conn.close()

    def verify_device_token(self, token: str, patient_id: Optional[str] = None) -> Optional[str]:
        if not token:
            return None
        conn = self._connect()
        try:
            row = conn.execute(
                "SELECT patient_id FROM device_tokens WHERE token = ?",
                (token.strip(),),
            ).fetchone()
        finally:
            conn.close()
        if not row:
            return None
        bound_patient = str(row["patient_id"])
        if patient_id is not None and bound_patient != patient_id:
            return None
        return bound_patient

    # ------------------------------------------------------------------
    # Firma y Verificación de Doble Sello
    # ------------------------------------------------------------------
    def _sign_server_payload(self, payload: Dict[str, Any]) -> str:
        copy_rec = json.loads(json.dumps(payload))
        validated = copy_rec.get("validated_by")
        if isinstance(validated, dict):
            validated.pop("server_signature", None)
        canonical = json.dumps(copy_rec, sort_keys=True, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
        digest = hmac.new(self._signing_secret, canonical, hashlib.sha256).hexdigest()
        return f"hmac-sha256:{digest}"

    def verify_record_integrity(self, record: Dict[str, Any]) -> bool:
        """Verifica el sello local (SHA-256) y, si está sincronizado, la contrafirma del servidor."""
        validated = record.get("validated_by", {})
        if not isinstance(validated, dict):
            return False

        stored_local = str(validated.get("local_integrity_hash", ""))
        if not stored_local:
            return False
        expected_local = compute_local_integrity_hash(record)
        if not hmac.compare_digest(stored_local, expected_local):
            return False

        if record.get("sync_status") == "server_verified":
            stored_sig = str(validated.get("server_signature", ""))
            if not stored_sig:
                return False
            expected_sig = self._sign_server_payload(record)
            if not hmac.compare_digest(stored_sig, expected_sig):
                return False

        return True

    # ------------------------------------------------------------------
    # Flujo de Sesión Temporal para el Médico (código de 6 dígitos + token)
    # ------------------------------------------------------------------
    def create_consultation_session(self, patient_id: str, ttl_minutes: int = 30) -> Dict[str, str]:
        patient_id = patient_id.strip() or "usr_001"
        now = datetime.now(timezone.utc)
        expires = now + timedelta(minutes=ttl_minutes)
        session_token = secrets.token_urlsafe(16)

        conn = self._connect()
        try:
            conn.execute("BEGIN IMMEDIATE")
            for _ in range(10):
                code = f"{secrets.randbelow(1_000_000):06d}"
                try:
                    conn.execute(
                        """
                        INSERT INTO consultation_sessions
                            (code, session_token, patient_id, created_at, expires_at, used, failed_attempts)
                        VALUES (?, ?, ?, ?, ?, 0, 0)
                        """,
                        (code, session_token, patient_id, now.isoformat(), expires.isoformat()),
                    )
                    conn.execute("COMMIT")
                    return {
                        "code": code,
                        "session_token": session_token,
                        "patient_id": patient_id,
                        "expires_at": expires.isoformat(),
                    }
                except sqlite3.IntegrityError:
                    continue
            conn.execute("ROLLBACK")
            raise RuntimeError("No se pudo generar un código de sesión único.")
        except Exception:
            if conn.in_transaction:
                conn.execute("ROLLBACK")
            raise
        finally:
            conn.close()

    def register_failed_session_attempt(self, code: str) -> int:
        """Incrementa intentos fallidos para un código existente; al llegar a 3 queda bloqueado."""
        conn = self._connect()
        try:
            conn.execute("BEGIN IMMEDIATE")
            row = conn.execute(
                "SELECT failed_attempts FROM consultation_sessions WHERE code = ?",
                (code,),
            ).fetchone()
            if not row:
                conn.execute("COMMIT")
                return 0
            new_count = int(row["failed_attempts"]) + 1
            conn.execute(
                "UPDATE consultation_sessions SET failed_attempts = ? WHERE code = ?",
                (new_count, code),
            )
            conn.execute("COMMIT")
            return new_count
        finally:
            conn.close()

    def _build_signed_record(
        self,
        patient_id: str,
        doctor_name: str,
        license_id: str,
        medical_profile: Dict[str, Any],
        medications: List[Dict[str, Any]],
        emergency_triggers: Optional[List[str]],
        validation_origin: str,
        record_uuid: Optional[str] = None,
        timestamp_iso: Optional[str] = None,
    ) -> Dict[str, Any]:
        if not doctor_name.strip() or not license_id.strip():
            raise ValueError("Se requiere el nombre y número de colegiado del médico.")

        validated_meds = validate_medications(medications)
        now_iso = timestamp_iso or datetime.now(timezone.utc).isoformat()
        rec_uuid = str(record_uuid or uuid.uuid4()).strip()

        profile_dict = medical_profile if isinstance(medical_profile, dict) else {}
        triggers = _normalize_str_list(emergency_triggers) if emergency_triggers else [
            "Dolor de pecho",
            "Falta de aire",
            "Mareo severo",
            "Caída",
        ]

        record: Dict[str, Any] = {
            "schema": SCHEMA_VERSION,
            "record_uuid": rec_uuid,
            "patient_id": patient_id,
            "validation_origin": validation_origin,
            "sync_status": "server_verified",
            "validated_by": {
                "doctor_name": doctor_name.strip(),
                "license_id": license_id.strip(),
                "timestamp": now_iso,
            },
            "medical_profile": {
                "blood_type": str(profile_dict.get("blood_type", "Desconocido")).strip() or "Desconocido",
                "conditions": _normalize_str_list(profile_dict.get("conditions", [])),
                "allergies": _normalize_str_list(profile_dict.get("allergies", [])),
                "diet_rules": _normalize_str_list(profile_dict.get("diet_rules", [])),
            },
            "medications": validated_meds,
            "emergency_triggers": triggers,
        }

        record["validated_by"]["local_integrity_hash"] = compute_local_integrity_hash(record)
        record["validated_by"]["server_signature"] = self._sign_server_payload(record)
        return record

    # ------------------------------------------------------------------
    # Capa Nivel 1: Datos Clínicos Validados (Portal Web — Transacción Atómica)
    # ------------------------------------------------------------------
    def save_doctor_record(
        self,
        session_code: str,
        doctor_name: str,
        license_id: str,
        medical_profile: Dict[str, Any],
        medications: List[Dict[str, Any]],
        emergency_triggers: Optional[List[str]] = None,
        session_token: Optional[str] = None,
    ) -> Dict[str, Any]:
        """Consume el código de consulta de forma atómica (sin TOCTOU) y firma la ficha."""
        clean_code = session_code.strip().replace("-", "")
        now_iso = datetime.now(timezone.utc).isoformat()

        conn = self._connect()
        try:
            conn.execute("BEGIN IMMEDIATE")
            row = conn.execute(
                """
                SELECT patient_id, session_token, expires_at, used, failed_attempts
                FROM consultation_sessions
                WHERE code = ?
                """,
                (clean_code,),
            ).fetchone()

            if not row:
                conn.execute("ROLLBACK")
                raise ValueError("Código de consulta inválido, expirado o ya utilizado.")

            if int(row["failed_attempts"]) >= MAX_SESSION_FAILED_ATTEMPTS:
                conn.execute("ROLLBACK")
                raise SessionLockedError("Código bloqueado por exceso de intentos fallidos.")

            if session_token is not None and not hmac.compare_digest(str(row["session_token"]), session_token):
                new_attempts = int(row["failed_attempts"]) + 1
                conn.execute(
                    "UPDATE consultation_sessions SET failed_attempts = ? WHERE code = ?",
                    (new_attempts, clean_code),
                )
                conn.execute("COMMIT")
                if new_attempts >= MAX_SESSION_FAILED_ATTEMPTS:
                    raise SessionLockedError("Código bloqueado por exceso de intentos fallidos.")
                raise ValueError("Token de sesión inválido.")

            if int(row["used"]) == 1 or datetime.now(timezone.utc) > datetime.fromisoformat(str(row["expires_at"])):
                conn.execute("ROLLBACK")
                raise ValueError("Código de consulta inválido, expirado o ya utilizado.")

            patient_id = str(row["patient_id"])
            try:
                signed_record = self._build_signed_record(
                    patient_id=patient_id,
                    doctor_name=doctor_name,
                    license_id=license_id,
                    medical_profile=medical_profile,
                    medications=medications,
                    emergency_triggers=emergency_triggers,
                    validation_origin="doctor_web_portal",
                    timestamp_iso=now_iso,
                )
            except ValueError:
                new_attempts = int(row["failed_attempts"]) + 1
                conn.execute(
                    "UPDATE consultation_sessions SET failed_attempts = ? WHERE code = ?",
                    (new_attempts, clean_code),
                )
                conn.execute("COMMIT")
                raise

            # Consumo atómico con guarda contra race conditions
            cur = conn.execute(
                """
                UPDATE consultation_sessions
                SET used = 1
                WHERE code = ? AND used = 0 AND failed_attempts < ? AND expires_at > ?
                """,
                (clean_code, MAX_SESSION_FAILED_ATTEMPTS, now_iso),
            )
            if cur.rowcount != 1:
                conn.execute("ROLLBACK")
                raise ValueError("Código de consulta ya utilizado concurrentemente.")

            conn.execute(
                """
                INSERT INTO clinical_records_level1
                    (record_uuid, patient_id, validation_origin, sync_status, payload_json,
                     local_integrity_hash, server_signature, doctor_name, license_id, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    signed_record["record_uuid"],
                    patient_id,
                    signed_record["validation_origin"],
                    signed_record["sync_status"],
                    json.dumps(signed_record, ensure_ascii=False),
                    signed_record["validated_by"]["local_integrity_hash"],
                    signed_record["validated_by"]["server_signature"],
                    signed_record["validated_by"]["doctor_name"],
                    signed_record["validated_by"]["license_id"],
                    now_iso,
                ),
            )
            conn.execute("COMMIT")
            return signed_record
        except Exception:
            if conn.in_transaction:
                conn.execute("ROLLBACK")
            raise
        finally:
            conn.close()

    # ------------------------------------------------------------------
    # Sincronización Offline-First Idempotente (Doble Sello)
    # ------------------------------------------------------------------
    def sync_offline_records(self, patient_id: str, records: List[Dict[str, Any]]) -> List[Dict[str, Any]]:
        """
        Recibe recetas creadas offline en el teléfono del paciente (validation_origin = in_device_doctor_form),
        verifica su sello local SHA-256 (si se envía), asegura idempotencia por record_uuid
        y devuelve los registros contrafirmados por el servidor.
        """
        if not isinstance(records, list) or len(records) == 0:
            raise ValueError("Se requiere una lista no vacía de recetas para sincronizar.")

        synced_results: List[Dict[str, Any]] = []
        conn = self._connect()
        try:
            conn.execute("BEGIN IMMEDIATE")
            for raw in records:
                if not isinstance(raw, dict):
                    raise ValueError("Cada receta debe ser un objeto JSON válido.")

                rec_uuid = str(raw.get("record_uuid", "")).strip()
                if not rec_uuid:
                    raise ValueError("Cada receta offline debe incluir record_uuid.")

                # Idempotencia: si ya existe, verificar integridad y devolverlo sin duplicar
                existing = conn.execute(
                    "SELECT payload_json FROM clinical_records_level1 WHERE record_uuid = ? AND patient_id = ?",
                    (rec_uuid, patient_id),
                ).fetchone()
                if existing:
                    existing_rec = json.loads(existing["payload_json"])
                    if not self.verify_record_integrity(existing_rec):
                        raise ValueError("Alerta de seguridad: registro existente alterado.")
                    synced_results.append(existing_rec)
                    continue

                origin = str(raw.get("validation_origin", "in_device_doctor_form")).strip()
                if origin != "in_device_doctor_form":
                    raise ValueError("Solo se permite sincronizar recetas creadas mediante formulario médico en dispositivo.")

                validated_in = raw.get("validated_by", {})
                if not isinstance(validated_in, dict):
                    raise ValueError("Falta bloque validated_by en la receta offline.")

                doctor_name = str(validated_in.get("doctor_name", "")).strip()
                license_id = str(validated_in.get("license_id", "")).strip()
                timestamp_iso = str(validated_in.get("timestamp") or datetime.now(timezone.utc).isoformat())

                # Verificar sello local enviado por el dispositivo para detectar alteraciones en tránsito/local
                provided_local_hash = str(validated_in.get("local_integrity_hash", "")).strip()
                if provided_local_hash:
                    recomputed_incoming = compute_local_integrity_hash(raw)
                    if not hmac.compare_digest(provided_local_hash, recomputed_incoming):
                        raise ValueError(
                            f"Alerta de integridad: el sello local de la receta {rec_uuid} no coincide."
                        )

                signed_record = self._build_signed_record(
                    patient_id=patient_id,
                    doctor_name=doctor_name,
                    license_id=license_id,
                    medical_profile=raw.get("medical_profile", {}),
                    medications=raw.get("medications", []),
                    emergency_triggers=raw.get("emergency_triggers"),
                    validation_origin="in_device_doctor_form",
                    record_uuid=rec_uuid,
                    timestamp_iso=timestamp_iso,
                )

                conn.execute(
                    """
                    INSERT INTO clinical_records_level1
                        (record_uuid, patient_id, validation_origin, sync_status, payload_json,
                         local_integrity_hash, server_signature, doctor_name, license_id, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    (
                        signed_record["record_uuid"],
                        patient_id,
                        signed_record["validation_origin"],
                        signed_record["sync_status"],
                        json.dumps(signed_record, ensure_ascii=False),
                        signed_record["validated_by"]["local_integrity_hash"],
                        signed_record["validated_by"]["server_signature"],
                        signed_record["validated_by"]["doctor_name"],
                        signed_record["validated_by"]["license_id"],
                        timestamp_iso,
                    ),
                )
                synced_results.append(signed_record)

            conn.execute("COMMIT")
            return synced_results
        except Exception:
            if conn.in_transaction:
                conn.execute("ROLLBACK")
            raise
        finally:
            conn.close()

    def get_latest_clinical_record(self, patient_id: str) -> Optional[Dict[str, Any]]:
        """Lectura segura de la ficha clínica vigente (verifica integridad antes de devolver)."""
        conn = self._connect()
        try:
            row = conn.execute(
                """
                SELECT payload_json FROM clinical_records_level1
                WHERE patient_id = ?
                ORDER BY id DESC LIMIT 1
                """,
                (patient_id,),
            ).fetchone()
        finally:
            conn.close()

        if not row:
            return None

        record = json.loads(row["payload_json"])
        if not self.verify_record_integrity(record):
            raise ValueError("Alerta de seguridad: la firma de la ficha médica no coincide.")
        return record

    def list_clinical_records(self, patient_id: str) -> List[Dict[str, Any]]:
        conn = self._connect()
        try:
            rows = conn.execute(
                """
                SELECT payload_json FROM clinical_records_level1
                WHERE patient_id = ?
                ORDER BY id DESC
                """,
                (patient_id,),
            ).fetchall()
        finally:
            conn.close()

        records: List[Dict[str, Any]] = []
        for row in rows:
            rec = json.loads(row["payload_json"])
            if not self.verify_record_integrity(rec):
                raise ValueError("Alerta de seguridad: una ficha médica almacenada fue alterada.")
            records.append(rec)
        return records

    def ai_attempt_modify_clinical_record(self, patient_id: str, spoken_note: str) -> None:
        """
        Bloquea explícitamente cualquier intento de la IA de modificar la Capa Nivel 1.
        Registra la mención en Capa Nivel 2 como pendiente de verificación y lanza error.
        """
        self.add_personal_memory(
            patient_id=patient_id,
            category="medication_mention",
            content=spoken_note,
            status="pending_doctor_or_family_verification",
        )
        raise ClinicalWriteViolationError(
            "Acceso denegado: la IA tiene permiso de SOLO LECTURA en la Capa Nivel 1. "
            "La nota fue registrada como pendiente de verificación para el médico o familiar."
        )

    # ------------------------------------------------------------------
    # Capa Nivel 2: Memoria Personal / Rutinas (Escritura permitida a la IA)
    # ------------------------------------------------------------------
    def add_personal_memory(
        self,
        patient_id: str,
        category: str,
        content: str,
        status: str = "confirmed",
    ) -> int:
        now_iso = datetime.now(timezone.utc).isoformat()
        conn = self._connect()
        try:
            cur = conn.execute(
                """
                INSERT INTO personal_memory_level2 (patient_id, category, content, status, created_at)
                VALUES (?, ?, ?, ?, ?)
                """,
                (patient_id, category, content.strip(), status, now_iso),
            )
            return int(cur.lastrowid)
        finally:
            conn.close()

    def list_personal_memory(self, patient_id: str) -> List[Dict[str, Any]]:
        conn = self._connect()
        try:
            rows = conn.execute(
                """
                SELECT id, category, content, status, created_at
                FROM personal_memory_level2
                WHERE patient_id = ?
                ORDER BY id DESC
                """,
                (patient_id,),
            ).fetchall()
            return [dict(r) for r in rows]
        finally:
            conn.close()
