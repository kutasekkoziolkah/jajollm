package com.freellm.android.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(tableName = "providers")
@Serializable
data class ProviderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: ProviderType,
    val apiKey: String,
    val baseUrl: String? = null,
    val models: String = "", // Comma-separated model IDs
    val enabled: Boolean = true,
    val priority: Int = 0,
    val rpmLimit: Int? = null,
    val rpdLimit: Int? = null,
    val tpmLimit: Int? = null,
    val tpdLimit: Int? = null,
    val supportsVision: Boolean = false,
    val supportsTools: Boolean = false,
    val contextWindow: Int? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

enum class ProviderType(@Serializable(with = ProviderTypeSerializer::class) value: String) {
    OPENAI("openai"),
    GOOGLE("google"),
    ANTHROPIC("anthropic"),
    CUSTOM("custom"),
    OPENAI_COMPATIBLE("openai_compatible");

    companion object {
        fun fromString(value: String): ProviderType = values().firstOrNull { it.value == value } ?: CUSTOM
    }
}

class ProviderTypeSerializer : kotlinx.serialization.KSerializer<ProviderType> {
    override val descriptor = kotlinx.serialization.descriptors.PrimitiveSerialDescriptor("ProviderType", kotlinx.serialization.descriptors.PrimitiveKind.STRING)

    override fun serialize(encoder: kotlinx.serialization.Encoding, value: ProviderType) {
        encoder.encodeString(value.value)
    }

    override fun deserialize(decoder: kotlinx.serialization.Decoding): ProviderType {
        return ProviderType.fromString(decoder.decodeString())
    }
}