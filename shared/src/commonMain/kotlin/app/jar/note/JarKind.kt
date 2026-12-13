package app.jar.note

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

object JarKindSerializer : KSerializer<JarKind> {
    override val descriptor = PrimitiveSerialDescriptor("JarKind", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: JarKind) = encoder.encodeString(value.key)
    override fun deserialize(decoder: Decoder) = decoder.decodeString().let { k -> JarKind.entries.first { it.key == k } }
}

object VisibilitySerializer : KSerializer<Visibility> {
    override val descriptor = PrimitiveSerialDescriptor("Visibility", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: Visibility) = encoder.encodeString(value.key)
    override fun deserialize(decoder: Decoder) = decoder.decodeString().let { k -> Visibility.entries.first { it.key == k } }
}

/** Mirrors the jar_kinds seed in the database. */
@Serializable(with = JarKindSerializer::class)
enum class JarKind(
    val key: String,
    val allowsPhoto: Boolean = false,
    val allowsLink: Boolean = false,
    val allowsPlace: Boolean = false,
    /** Voice is offered where a moment is being kept (the database takes it anywhere). */
    val allowsVoice: Boolean = false,
    val maxBody: Int = 2000,
) {
    Beauty("beauty", allowsPhoto = true, allowsVoice = true),
    Worries("worries"),
    Firsts("firsts", allowsPhoto = true, allowsVoice = true),
    Lessons("lessons"),
    Letters("letters", maxBody = 10000),
    Songs("songs", allowsLink = true),
    Places("places", allowsPhoto = true, allowsPlace = true),
    OutOfContext("out_of_context"),
}

@Serializable(with = VisibilitySerializer::class)
enum class Visibility(val key: String) {
    Private("private"), Circle("circle"), Duo("duo");

    val isShared get() = this != Private
}
