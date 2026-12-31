package app.pessoal.rotina.core

import java.time.Instant
import java.util.UUID
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

// O arquivo é o mesmo do app do iPhone, para um backup feito em um abrir no outro.
// Por isso as três formas abaixo, que são as do JSONEncoder do Swift.

internal val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

fun AppData.toJson(): String = json.encodeToString(AppData.serializer(), this)
fun appDataFromJson(text: String): AppData = json.decodeFromString(AppData.serializer(), text)

internal object UuidSerializer : KSerializer<UUID> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("UUID", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: UUID) = encoder.encodeString(value.toString().uppercase())
    override fun deserialize(decoder: Decoder): UUID = UUID.fromString(decoder.decodeString())
}

/** As de fábrica são gravadas só pelo nome, como sempre foram: os arquivos antigos continuam abrindo. */
internal object CategorySerializer : KSerializer<Category> {
    override val descriptor: SerialDescriptor = JsonElement.serializer().descriptor

    override fun serialize(encoder: Encoder, value: Category) = (encoder as JsonEncoder).encodeJsonElement(
        if (value.isBuiltIn) JsonPrimitive(value.id) else buildJsonObject {
            put("id", value.id); put("label", value.label); put("icon", value.icon); put("color", value.color); put("hasTimer", value.hasTimer)
        }
    )

    override fun deserialize(decoder: Decoder): Category {
        val e = (decoder as JsonDecoder).decodeJsonElement()
        if (e is JsonPrimitive) return Category.builtIn.find { it.id == e.content } ?: throw SerializationException("Atividade desconhecida: ${e.content}")
        fun text(key: String) = e.jsonObject[key]?.jsonPrimitive?.content
        return Category(
            text("id") ?: throw SerializationException("Atividade sem id"), text("label") ?: throw SerializationException("Atividade sem nome"),
            text("icon") ?: "estrela", text("color") ?: "roxo", e.jsonObject["hasTimer"]?.jsonPrimitive?.boolean ?: true,
        )
    }
}

/** Segundos desde 01/01/2001. */
internal object DateSerializer : KSerializer<Instant> {
    private const val REFERENCE_MS = 978_307_200_000L
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("Date", PrimitiveKind.DOUBLE)
    override fun serialize(encoder: Encoder, value: Instant) =
        encoder.encodeDouble((value.toEpochMilli() - REFERENCE_MS) / 1000.0)
    override fun deserialize(decoder: Decoder): Instant =
        Instant.ofEpochMilli(Math.round(decoder.decodeDouble() * 1000) + REFERENCE_MS)
}

/** Dicionário com chave UUID: uma lista que alterna chave e valor. */
internal open class UuidMapSerializer<V>(private val value: KSerializer<V>) : KSerializer<Map<UUID, V>> {
    override val descriptor: SerialDescriptor = ListSerializer(JsonElement.serializer()).descriptor

    override fun serialize(encoder: Encoder, value: Map<UUID, V>) {
        encoder as JsonEncoder
        encoder.encodeJsonElement(JsonArray(value.flatMap { (k, v) ->
            listOf(encoder.json.encodeToJsonElement(UuidSerializer, k), encoder.json.encodeToJsonElement(this.value, v))
        }))
    }

    override fun deserialize(decoder: Decoder): Map<UUID, V> {
        decoder as JsonDecoder
        return (decoder.decodeJsonElement() as JsonArray).chunked(2).associate { (k, v) ->
            decoder.json.decodeFromJsonElement(UuidSerializer, k) to decoder.json.decodeFromJsonElement(value, v)
        }
    }
}
