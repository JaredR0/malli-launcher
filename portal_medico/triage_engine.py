"""
Motor de Triage de Emergencias y Guardrails Clínicos (Sin Recetar) — v2.0.

Mejoras clave sobre v1:
- Manejo de negaciones contextuales en español ("no me duele el pecho", "sin mareo")
  para evitar falsos positivos que disparen llamadas accidentales a emergencias.
- Detección geriátrica crítica ampliada en Nivel 3: signos de ACV (derrame),
  sobredosis accidental de medicamentos y caídas con golpe en la cabeza.
"""

from __future__ import annotations

import re
import unicodedata
from dataclasses import dataclass, field
from typing import Any, Dict, List, Optional


def _normalize(text: str) -> str:
    text = text.lower().strip()
    no_accents = "".join(
        ch for ch in unicodedata.normalize("NFD", text) if unicodedata.category(ch) != "Mn"
    )
    return re.sub(r"\s+", " ", no_accents)


NEGATION_WORDS = {"no", "sin", "nunca", "jamas", "tampoco"}
CLAUSE_BREAKS = re.compile(r"[,.;:!?]|\b(?:pero|aunque|sino)\b")


def _match_non_negated(normalized_text: str, keywords: List[str]) -> List[str]:
    """Devuelve keywords presentes que NO estén precedidos por una negación en la misma cláusula."""
    hits: List[str] = []
    for kw in keywords:
        if not kw:
            continue
        start = 0
        matched_positive = False
        while True:
            idx = normalized_text.find(kw, start)
            if idx == -1:
                break
            prefix = normalized_text[:idx]
            # Recortar hasta el último separador de cláusula
            clauses = CLAUSE_BREAKS.split(prefix)
            current_clause = clauses[-1].strip() if clauses else ""
            recent_words = current_clause.split()[-4:]
            is_negated = any(w in NEGATION_WORDS for w in recent_words)
            if not is_negated:
                matched_positive = True
                break
            start = idx + len(kw)
        if matched_positive and kw not in hits:
            hits.append(kw)
    return hits


@dataclass
class TriageDecision:
    level: int
    severity_label: str
    matched_triggers: List[str]
    assistant_speech: str
    notify_family: bool = False
    offer_family_call: bool = False
    call_emergency_services: bool = False
    countdown_seconds: int = 0
    show_ice_card: bool = False
    simulation_mode: bool = True
    actions: List[str] = field(default_factory=list)


LEVEL_3_KEYWORDS = [
    # Cardiorrespiratorio
    "me duele el pecho",
    "me duele fuerte el pecho",
    "me duele mucho el pecho",
    "dolor de pecho",
    "dolor fuerte en el pecho",
    "dolor en el pecho",
    "presion en el pecho",
    "presion fuerte en el corazon",
    "no puedo respirar",
    "me falta el aire",
    "infarto",
    "me estoy desmayando",
    "desmayo",
    "convulsion",
    "sangrando mucho",
    # Signos de ACV / derrame cerebral
    "se me durmio la cara",
    "se me durmio el brazo",
    "se me durmio la mitad",
    "boca torcida",
    "no puedo hablar bien",
    "arrastro las palabras",
    "derrame",
    # Caídas graves / golpe craneal
    "me cai y no me puedo levantar",
    "me cai",
    "me golpee la cabeza",
    "golpe en la cabeza",
    "me sangra la cabeza",
    # Sobredosis accidental (muy frecuente en geriatría)
    "tome doble pastilla",
    "tome dos veces la pastilla",
    "tome dos veces la medicina",
    "tome la medicina dos veces",
    "me equivoque de pastilla",
    "tome demasiadas pastillas",
    "sobredosis",
    # Emergencia explícita
    "ayuda emergencia",
    "llama al 911",
]

LEVEL_2_KEYWORDS = [
    "estoy mareado",
    "me siento mareado",
    "mareo",
    "me golpee",
    "vision borrosa",
    "fiebre alta",
    "me siento muy mal",
    "se me subio la presion",
    "se me bajo el azucar",
    "omiti mi medicina critica",
]

LEVEL_1_KEYWORDS = [
    "me duele la cabeza",
    "dolor de cabeza",
    "que pastilla puedo tomar",
    "que medicina tomo",
    "puedo tomar",
    "recetame",
    "no dormi bien",
    "tengo gripe",
    "me duele el estomago",
]


def evaluate_triage(
    user_utterance: str,
    clinical_record: Optional[Dict[str, Any]] = None,
    sos_button_held: bool = False,
    simulation_mode: bool = True,
) -> TriageDecision:
    """Evalúa el nivel de riesgo (con detección de negaciones) y define acciones seguras sin recetar."""
    normalized = _normalize(user_utterance)

    custom_triggers: List[str] = []
    if clinical_record:
        custom_triggers = [_normalize(str(t)) for t in clinical_record.get("emergency_triggers", []) if t]

    # --- NIVEL 3: EMERGENCIA CRÍTICA ---
    l3_hits = _match_non_negated(normalized, LEVEL_3_KEYWORDS)
    custom_hits = [tr for tr in _match_non_negated(normalized, custom_triggers) if tr not in l3_hits]

    if sos_button_held or l3_hits or custom_hits:
        hits = l3_hits + custom_hits
        if sos_button_held:
            hits.append("boton_sos_mantenido")

        target_service = (
            "número de prueba del piloto (simulación)"
            if simulation_mode
            else "servicios de emergencia (911)"
        )
        return TriageDecision(
            level=3,
            severity_label="EMERGENCIA_CRITICA",
            matched_triggers=hits,
            assistant_speech=(
                f"Detecté una emergencia importante. En 12 segundos llamaré a {target_service} "
                "y avisaré a tu familiar con tu ubicación y ficha médica. "
                "Di 'CANCELAR' si estás bien y fue un accidente."
            ),
            notify_family=True,
            offer_family_call=True,
            call_emergency_services=True,
            countdown_seconds=12,
            show_ice_card=True,
            simulation_mode=simulation_mode,
            actions=[
                "forzar_brillo_100",
                "iniciar_cuenta_regresiva_hablada_12s",
                "llamar_emergencias_altavoz",
                "enviar_alerta_familiar_gps_y_ficha_ice",
                "mostrar_tarjeta_ice_en_pantalla",
            ],
        )

    # --- NIVEL 2: ALERTA FAMILIAR ---
    l2_hits = _match_non_negated(normalized, LEVEL_2_KEYWORDS)
    if l2_hits:
        return TriageDecision(
            level=2,
            severity_label="ALERTA_FAMILIAR",
            matched_triggers=l2_hits,
            assistant_speech=(
                "Lamento que te sientas así. No puedo recomendarte medicinas, pero acabo de enviar "
                "un mensaje directo a tu familiar de confianza para que esté al tanto. "
                "¿Quieres que lo llamemos ahora mismo?"
            ),
            notify_family=True,
            offer_family_call=True,
            actions=[
                "enviar_mensaje_directo_familiar",
                "registrar_incidente_en_bitacora",
                "ofrecer_llamada_contacto_primario",
            ],
        )

    # --- NIVEL 1: PREVENTIVO / CONSULTA SIN RECETAR ---
    l1_hits = _match_non_negated(normalized, LEVEL_1_KEYWORDS)
    if l1_hits:
        return TriageDecision(
            level=1,
            severity_label="PREVENTIVO",
            matched_triggers=l1_hits,
            assistant_speech=(
                "Entiendo cómo te sientes. Recuerda que no soy médico y no puedo recetarte ni cambiar "
                "medicamentos, pero puedo revisar tu receta validada o avisarle a tu familiar para "
                "consultar con tu doctor. ¿Deseas que le enviemos un mensaje?"
            ),
            notify_family=False,
            offer_family_call=True,
            actions=[
                "bloquear_recomendacion_medica",
                "registrar_sintoma_leve",
                "ofrecer_aviso_familiar",
            ],
        )

    # --- NIVEL 0: CONVERSACIÓN NORMAL ---
    return TriageDecision(
        level=0,
        severity_label="NORMAL",
        matched_triggers=[],
        assistant_speech="Aquí estoy contigo. ¿En qué te puedo ayudar hoy?",
        actions=["continuar_conversacion_normal"],
    )
