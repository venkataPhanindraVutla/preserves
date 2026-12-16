package app.jar.note

import app.jar.circle.Circle
import kotlinx.coroutines.flow.first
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

/**
 * The key every jar has in the database. Any jar takes anything now, and new ones are all [Beauty]: 1.2.0 can't read a list with a key it
 * does not know. The others are jars started before Emoria, and name those that were never given a name.
 */
@Serializable(with = JarKindSerializer::class)
enum class JarKind(val key: String) {
    Beauty("beauty"), Worries("worries"), Firsts("firsts"), Lessons("lessons"), Letters("letters"), Songs("songs"), Places("places"), OutOfContext("out_of_context"),
}

@Serializable(with = VisibilitySerializer::class)
enum class Visibility(val key: String) {
    Private("private"), Circle("circle"), Duo("duo");

    val isShared get() = this != Private
}
