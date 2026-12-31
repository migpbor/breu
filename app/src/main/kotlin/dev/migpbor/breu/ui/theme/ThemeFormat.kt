package dev.migpbor.breu.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.migpbor.breu.data.DataResult
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json

private const val GRAY_ID = "dev.migpbor.breu.Gray"
private const val DP_ID = "dev.migpbor.breu.Dp"

/** A theme from a newer version may have parts that this one does not know, which are left out. */
private val ThemeJson = Json {
    ignoreUnknownKeys = true
    // A saved theme looks the same after a default of the app changes.
    encodeDefaults = true
}

fun Theme.toJson(): String = ThemeJson.encodeToString(this)

/** The theme in [json], or Invalid when it is damaged or cannot be drawn. */
fun themeFromJson(json: String): DataResult<Theme> = try {
    ThemeJson.decodeFromString<Theme>(json).takeIf { it.isValid() }?.let { DataResult.Ok(it) } ?: DataResult.Invalid
} catch (_: IllegalArgumentException) {
    DataResult.Invalid
}

/** Writes a color as `#RRGGBB`. Reads any opaque color, because [isValid] decides whether it is gray. */
internal object GraySerializer : KSerializer<Color> {
    private val Format = Regex("#[0-9A-Fa-f]{6}")

    override val descriptor = PrimitiveSerialDescriptor(GRAY_ID, PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: Color) =
        encoder.encodeString("#" + (value.toArgb() and 0xFFFFFF).toString(radix = 16).uppercase().padStart(6, '0'))

    override fun deserialize(decoder: Decoder): Color {
        val text = decoder.decodeString()
        if (!Format.matches(text)) throw SerializationException("Not a color: $text")
        return Color(0xFF000000 or text.drop(1).toLong(radix = 16))
    }
}

/** Writes a distance as its number of dp. */
internal object DpSerializer : KSerializer<Dp> {
    override val descriptor = PrimitiveSerialDescriptor(DP_ID, PrimitiveKind.FLOAT)

    override fun serialize(encoder: Encoder, value: Dp) = encoder.encodeFloat(value.value)

    override fun deserialize(decoder: Decoder): Dp = decoder.decodeFloat().dp
}
