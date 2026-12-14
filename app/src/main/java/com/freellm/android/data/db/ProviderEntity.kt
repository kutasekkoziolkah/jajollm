package com.freellm.android.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

@Entity(tableName = "providers")
@Serializable
data class ProviderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: ProviderType,
    val apiKey: String,
    val baseUrl: String? = null,
    val models: String = "",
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

@Serializable(with = ProviderTypeSerializer::class)
enum class ProviderType(val value: String) {
    OPENAI("openai"),
    GOOGLE("google"),
    ANTHROPIC("anthropic"),
    CUSTOM("custom"),
    OPENAI_COMPATIBLE("openai_compatible");

    companion object {
        fun fromString(value: String): ProviderType =
            entries.firstOrNull { it.value.equals(value, ignoreCase = true) } ?: CUSTOM
    }
}

object ProviderTypeSerializer : KSerializer<ProviderType> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("ProviderType", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: ProviderType) {
        encoder.encodeString(value.value)
    }

    override fun deserialize(decoder: Decoder): ProviderType {
        return ProviderType.fromString(decoder.decodeString())
    }
}
