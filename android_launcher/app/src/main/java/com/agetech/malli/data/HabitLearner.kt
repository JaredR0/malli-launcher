package com.agetech.malli.data

/**
 * Motor local de aprendizaje de hábitos (100% privado en el dispositivo).
 * Regla anti-molestia: al tocar "Ahora no", la tarjeta desaparece por completo (24 horas)
 * y jamás entra en carrusel mostrando otras sugerencias seguidas.
 */
class HabitLearner(private val repo: EncryptedVaultRepository) {

    data class ProactiveSuggestion(
        val id: String,
        val message: String,
        val actionType: String, // "call", "calendar", "music"
        val targetName: String
    )

    companion object {
        private const val COOLDOWN_24H_MS = 24L * 60L * 60L * 1000L
    }

    fun recordCallTo(contactName: String) {
        val countKey = "habit_call_count_$contactName"
        val timeKey = "habit_call_ts_$contactName"
        repo.putInt(countKey, repo.getInt(countKey, 0) + 1)
        repo.putLong(timeKey, System.currentTimeMillis())
        repo.putString("habit_top_contact", contactName)
    }

    fun recordMusicPreference(query: String) {
        repo.putString("habit_fav_music", query)
    }

    /** Oculta esta sugerencia permanentemente Y silencia nuevas sugerencias por 24 horas (sin carrusel). */
    fun dismissSuggestion(id: String, nowMs: Long = System.currentTimeMillis()) {
        val currentSet = getDismissedIds().toMutableSet()
        currentSet.add(id)
        repo.putString("habit_dismissed_ids", currentSet.joinToString("|"))
        repo.putLong("habit_cooldown_until_ms", nowMs + COOLDOWN_24H_MS)
    }

    private fun getDismissedIds(): Set<String> =
        repo.getString("habit_dismissed_ids", "")
            .split("|")
            .filter { it.isNotBlank() }
            .toSet()

    fun getTopSuggestion(
        contacts: List<FamilyContact>,
        events: List<CalendarEventItem>,
        nowMs: Long = System.currentTimeMillis()
    ): ProactiveSuggestion? {
        // Respetar el descanso de 24h si el usuario tocó "Ahora no"
        val cooldownUntil = repo.getLong("habit_cooldown_until_ms", 0L)
        if (nowMs < cooldownUntil) return null

        val dismissed = getDismissedIds()

        // 1. Cita médica real hoy o mañana
        val docEvent = events.firstOrNull { it.isDoctor && (it.dayGroup == "Hoy" || it.dayGroup == "Mañana") }
        if (docEvent != null) {
            val sugId = "cal_${docEvent.id}"
            if (sugId !in dismissed) {
                return ProactiveSuggestion(
                    id = sugId,
                    message = "Recuerda: ${docEvent.dayGroup.lowercase()} a las ${docEvent.time24h} tienes ${docEvent.title}.",
                    actionType = "calendar",
                    targetName = docEvent.title
                )
            }
        }

        // 2. Sugerir llamada solo para un contacto real al que YA se le ha llamado antes y pasaron >= 3 días
        val primary = contacts.firstOrNull()
        if (primary != null) {
            val lastTs = repo.getLong("habit_call_ts_${primary.name}", 0L)
            if (lastTs > 0L) {
                val daysAgo = (nowMs - lastTs) / COOLDOWN_24H_MS
                val sugId = "call_${primary.name}_$daysAgo"
                if (daysAgo >= 3 && sugId !in dismissed) {
                    return ProactiveSuggestion(
                        id = sugId,
                        message = "Hace unos días que no hablas con ${primary.name}. ¿Quieres llamar ahora?",
                        actionType = "call",
                        targetName = primary.name
                    )
                }
            }
        }

        return null
    }
}
