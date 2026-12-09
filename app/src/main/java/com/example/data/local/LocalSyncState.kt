package com.example.data.local

import androidx.room.TypeConverter
import com.example.data.models.Ability
import com.example.data.models.IdentificationDetails
import com.example.data.models.Move
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class LocalSyncState {
    LOCAL_ONLY,
    PENDING_CREATE,
    PENDING_UPDATE,
    PENDING_DELETE,
    SYNCED
}

@Serializable
internal data class AbilityRecord(
    val name: String,
    val level: Float
)

@Serializable
internal data class MoveRecord(
    val name: String,
    val type: String
)

class WildDexRoomConverters {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @TypeConverter
    fun fromSyncState(state: LocalSyncState): String = state.name

    @TypeConverter
    fun toSyncState(raw: String): LocalSyncState =
        LocalSyncState.entries.firstOrNull { it.name == raw } ?: LocalSyncState.LOCAL_ONLY

    fun encodeAbilities(abilities: List<Ability>): String =
        json.encodeToString(abilities.map { AbilityRecord(it.name, it.level) })

    fun decodeAbilities(raw: String): List<Ability> = runCatching {
        json.decodeFromString<List<AbilityRecord>>(raw).map { Ability(it.name, it.level) }
    }.getOrDefault(emptyList())

    fun encodeMoves(moves: List<Move>): String =
        json.encodeToString(moves.map { MoveRecord(it.name, it.type) })

    fun decodeMoves(raw: String): List<Move> = runCatching {
        json.decodeFromString<List<MoveRecord>>(raw).map { Move(it.name, it.type) }
    }.getOrDefault(emptyList())

    fun encodeIdentificationDetails(details: IdentificationDetails?): String? =
        details?.let { runCatching { json.encodeToString(it) }.getOrNull() }

    fun decodeIdentificationDetails(raw: String?): IdentificationDetails? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            json.decodeFromString<IdentificationDetails>(raw)
        }.getOrNull()
    }
}
