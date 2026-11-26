package com.agetech.malli.data

/**
 * Motor local de aprendizaje de hábitos (100% privado en el dispositivo).
 * Observa llamadas frecuentes y citas próximas para mostrar 1 sugerencia amable en Inicio.
 */
class HabitLearner(private val repo: EncryptedVaultRepository) {

    data class ProactiveSuggestion(
        val id: String,
        val message: String,
        val actionType: String, // "call", "calendar", "music"
        val targetName: String
    )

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

    fun dismissSuggestion(id: String) {
        repo.putString("habit_dismissed_id", id)
    }

    fun getTopSuggestion(contacts: List<FamilyContact>, events: List<CalendarEventItem>): ProactiveSuggestion? {
        val dismissed = repo.getString("habit_dismissed_id", "")

        // 1. Sugerir llamada si han pasado >= 3 días sin hablar con el contacto principal
        val primary = contacts.firstOrNull()
        if (primary != null) {
            val lastTs = repo.getLong("habit_call_ts_${primary.name}", 0L)
            val daysAgo = if (lastTs == 0L) 3L else (System.currentTimeMillis() - lastTs) / (1000L * 60 * 60 * 24)
            val sugId = "call_${primary.name}_$daysAgo"
            if (daysAgo >= 3 && dismissed != sugId) {
                return ProactiveSuggestion(
                    id = sugId,
                    message = "Hace unos días que no hablas con ${primary.name}. ¿Quieres que la llamemos ahora?",
                    actionType = "call",
                    targetName = primary.name
                )
            }
        }

        // 2. Cita médica hoy o mañana
        val docEvent = events.firstOrNull { it.isDoctor && (it.dayGroup == "Hoy" || it.dayGroup == "Mañana") }
        if (docEvent != null) {
            val sugId = "cal_${docEvent.id}"
            if (dismissed != sugId) {
                return ProactiveSuggestion(
                    id = sugId,
                    message = "Recuerda: ${docEvent.dayGroup.lowercase()} a las ${docEvent.time24h} tienes ${docEvent.title}.",
                    actionType = "calendar",
                    targetName = docEvent.title
                )
            }
        }

        // 3. Música favorita habitual
        val favMusic = repo.getString("habit_fav_music", "")
        if (favMusic.isNotBlank()) {
            val sugId = "music_$favMusic"
            if (dismissed != sugId) {
                return ProactiveSuggestion(
                    id = sugId,
                    message = "¿Te gustaría escuchar \"$favMusic\" como acostumbras?",
                    actionType = "music",
                    targetName = favMusic
                )
            }
        }
        return null
    }
}
