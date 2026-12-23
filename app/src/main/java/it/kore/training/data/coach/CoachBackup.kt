package it.kore.training.data.coach

import it.kore.training.data.AppData
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Copia completa: gli stessi campi del backup KORE più la sezione "coach".
 * La versione stabile, se la apre, legge i dati di allenamento e ignora il diario.
 */
object CoachBackup {
    const val FORMAT = "kore-coach-backup-1"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(app: AppData, coach: CoachStore): String {
        val base = json.encodeToJsonElement(AppData.serializer(), app) as JsonObject
        val m = LinkedHashMap<String, JsonElement>()
        m["format"] = JsonPrimitive(FORMAT)
        m.putAll(base)
        m["coach"] = json.encodeToJsonElement(CoachStore.serializer(), coach)
        return JsonObject(m).toString()
    }

    /** Lettura rigorosa: serve solo per ripristinare copie create da KORE. Null se manca o è guasto qualcosa. */
    fun decode(text: String): Pair<AppData, CoachStore>? = try {
        val o = json.parseToJsonElement(text) as JsonObject
        val ok = (o["format"] as? JsonPrimitive)?.content == FORMAT && o["profile"] is JsonObject && o["history"] is JsonArray && o["coach"] is JsonObject
        if (!ok) null
        else json.decodeFromJsonElement(AppData.serializer(), o) to json.decodeFromJsonElement(CoachStore.serializer(), o["coach"]!!)
    } catch (e: Exception) {
        null
    }
}
