package dev.migpbor.breu.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.util.WeakHashMap
import kotlin.math.cbrt
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The picture as it is, or an outline in the place of one that is missing. */
internal object PlainCover : CoverVariant {
    override val id = "plain"

    @Composable
    override fun Cover(cover: Bitmap?, colorPolicy: ColorPolicy, modifier: Modifier) =
        if (cover == null) Box(modifier.coverOutline()) else BreuCoverPicture(cover, colorPolicy, modifier)

    @Composable
    override fun CoverInList(
        cover: Bitmap?,
        title: String?,
        colorPolicy: ColorPolicy,
        work: CoverWork,
        modifier: Modifier
    ) = if (cover == null) {
        BreuPlainCover(title, modifier)
    } else {
        Image(
            bitmap = remember(cover) { cover.asImageBitmap() },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            colorFilter = colorPolicy.imageFilter(ColorContent.BookCover),
            modifier = modifier.coverOutline()
        )
    }
}

internal object DotsCover : CoverVariant by HalftoneCover(Halftones())

/** Dots in the colors of the picture. In the place of a cover that is missing there are only small gray ones. */
internal class HalftoneCover(private val halftones: Halftones) : CoverVariant {
    override val id = "dots"
    override val redraws = true

    @Composable
    override fun Cover(cover: Bitmap?, colorPolicy: ColorPolicy, modifier: Modifier) {
        val background = MaterialTheme.colorScheme.background
        val faint = MaterialTheme.colorScheme.outlineVariant
        if (cover == null) {
            Spacer(
                modifier.drawWithCache {
                    val dots = emptyDots()
                    onDrawBehind { drawDots(dots, faint, EmptyDot.toPx()) }
                }
            )
            return
        }
        val inColor = colorPolicy.allowsColor(ColorContent.BookCover)
        Spacer(
            modifier.aspectRatio(cover.width / cover.height.toFloat()).drawWithCache {
                val pitch = Pitch.toPx().roundToInt().coerceAtLeast(2)
                val look = HalftoneLook(
                    columns = (size.width / pitch).toInt(),
                    rows = (size.height / pitch).toInt(),
                    pitch = pitch,
                    background = background,
                    inColor = inColor
                )
                val image = if (look.columns > 0 && look.rows > 0) halftones.of(cover, look) else null
                onDrawBehind { image?.let(::drawImage) }
            }
        )
    }

    /**
     * Until its halftone is drawn, the place is the same as the one of a missing cover. Only a page on screen has it
     * drawn. The size is only known once it
     * is laid out, and one that was already drawn is there in the same frame.
     */
    @Composable
    override fun CoverInList(
        cover: Bitmap?,
        title: String?,
        colorPolicy: ColorPolicy,
        work: CoverWork,
        modifier: Modifier
    ) {
        if (cover == null) return Missing(title, colorPolicy, modifier)
        val background = MaterialTheme.colorScheme.background
        val faint = MaterialTheme.colorScheme.outlineVariant
        val inColor = colorPolicy.allowsColor(ColorContent.BookCover)
        val density = LocalDensity.current
        val lookOf = remember(density, background, inColor) {
            { size: IntSize -> density.lookInList(size, background, inColor) }
        }
        var place by remember { mutableStateOf(IntSize.Zero) }
        var prepared by remember(cover, lookOf) { mutableIntStateOf(0) }
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(cover, lookOf, lifecycle) {
            // Leaving the page or Breu cancels it, also while it waits for another cover.
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                snapshotFlow { place }.collectLatest { size ->
                    val look = lookOf(size) ?: return@collectLatest
                    halftones.prepare(cover, look, work)
                    prepared++
                }
            }
        }
        Spacer(
            modifier.onSizeChanged { place = it }.drawWithCache {
                val look = lookOf(IntSize(size.width.roundToInt(), size.height.roundToInt()))
                // Reading it draws this again once the halftone is there.
                val image = if (look == null) null else halftones.find(cover, look).also { prepared }
                val dots = if (image == null) emptyDots() else emptyList()
                onDrawBehind { if (image == null) drawDots(dots, faint, EmptyDot.toPx()) else drawImage(image) }
            }
        )
    }

    /** The dots begin below the title, which could not be read over them. */
    @Composable
    private fun Missing(title: String?, colorPolicy: ColorPolicy, modifier: Modifier) {
        if (title == null) return Cover(null, colorPolicy, modifier)
        Column(modifier, verticalArrangement = Arrangement.spacedBy(BreuTheme.themeSpacing.extraSmall)) {
            Text(
                text = title,
                style = BreuTheme.typography.coverTitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                overflow = TextOverflow.Ellipsis
            )
            Cover(null, colorPolicy, Modifier.fillMaxWidth().weight(1f))
        }
    }

    private fun Density.lookInList(size: IntSize, background: Color, inColor: Boolean): HalftoneLook? {
        // A small cover would have too few dots to be known by.
        val between = if (size.width.toDp() < SmallCover) Pitch / 2 else Pitch
        val pitch = between.toPx().roundToInt().coerceAtLeast(2)
        val columns = size.width / pitch
        val rows = size.height / pitch
        if (columns == 0 || rows == 0) return null
        return HalftoneLook(columns, rows, pitch, background, inColor, fillsPlace = true)
    }

    private fun CacheDrawScope.emptyDots(): List<Offset> {
        val pitch = EmptyPitch.toPx()
        return List((size.height / pitch).toInt()) { row ->
            List((size.width / pitch).toInt()) { Offset((it + 0.5f) * pitch, (row + 0.5f) * pitch) }
        }.flatten()
    }

    private companion object {
        /** From one dot to the next, as in docs/design/reticula. */
        val Pitch = 4.dp

        /** Narrower ones have half the [Pitch]. */
        val SmallCover = 60.dp
        val EmptyPitch = 8.dp
        val EmptyDot = 2.dp
    }
}

/**
 * All that a halftone of one cover depends on. [pitch] is in pixels. One that [fillsPlace] leaves out what a cover of
 * another shape has at its sides, or above and below.
 */
internal data class HalftoneLook(
    val columns: Int,
    val rows: Int,
    val pitch: Int,
    val background: Color,
    val inColor: Boolean,
    val fillsPlace: Boolean = false
)

/**
 * The halftones that were already drawn, so that each cover is drawn once in each size and in its colors. They are kept
 * for as long as the cache of the books, or whoever else shows it, keeps the cover itself. Only for the main thread.
 */
internal class Halftones(private val draw: (Bitmap, HalftoneLook) -> Bitmap = ::halftoneOf) {
    private val drawn = WeakHashMap<Bitmap, MutableMap<HalftoneLook, ImageBitmap>>()

    /** One at a time, so that a cover that is twice on screen is drawn once, and the ones that left it are skipped. */
    private val preparing = Mutex()

    fun of(cover: Bitmap, look: HalftoneLook): ImageBitmap = find(cover, look) ?: keep(cover, look, draw(cover, look))

    /** Null when it was not drawn yet. */
    fun find(cover: Bitmap, look: HalftoneLook): ImageBitmap? = drawn[cover]?.get(look)

    /** Draws it with [work], unless it is already there. */
    suspend fun prepare(cover: Bitmap, look: HalftoneLook, work: CoverWork) = preparing.withLock {
        if (find(cover, look) != null) return@withLock
        var image: Bitmap? = null
        // The first frame with it then does not wait for the graphics memory.
        work.run { image = draw(cover, look).apply { prepareToDraw() } }
        image?.let { keep(cover, look, it) }
    }

    private fun keep(cover: Bitmap, look: HalftoneLook, image: Bitmap): ImageBitmap =
        image.asImageBitmap().also { drawn.getOrPut(cover) { Looks() }[look] = it }

    /** The ones used last. While the user changes the size of a module, each step has another one. */
    private class Looks : LinkedHashMap<HalftoneLook, ImageBitmap>(MOST_LOOKS, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<HalftoneLook, ImageBitmap>) = size > MOST_LOOKS
    }

    private companion object {
        /** Two sizes, in color and in gray. */
        const val MOST_LOOKS = 4
    }
}

/**
 * One dot for each part of the [cover], in its mean color. The further its lightness is from the background, the larger it is, so
 * on a dark page a light part has large dots and on paper a dark one has. A color that would not be seen on the page
 * gets lighter or darker, as the one of an app marker does. The rest is transparent.
 */
internal fun halftoneOf(cover: Bitmap, look: HalftoneLook): Bitmap {
    val (columns, rows, pitch, background) = look
    val part = if (look.fillsPlace) cover.middleWithShapeOf(columns, rows) else Rect(0, 0, cover.width, cover.height)
    val image = createBitmap(columns * pitch, rows * pitch)
    val canvas = Canvas(image)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val isDark = background.luminance() < 0.5f
    val policy = if (look.inColor) ColorPolicy() else ColorPolicy(inColor = emptySet())
    // Many parts of a cover have the same color.
    val seen = HashMap<Int, Int>()
    val pixels = IntArray(part.width() * part.height())
    cover.getPixels(pixels, 0, part.width(), part.left, part.top, part.width(), part.height())
    for (row in 0 until rows) {
        for (column in 0 until columns) {
            val mean = pixels.meanColor(
                part.width(),
                columns = partOf(column, columns, part.width()),
                rows = partOf(row, rows, part.height())
            )
            val lightness = mean.lightness()
            val size = SMALLEST + (1 - SMALLEST) * if (isDark) lightness else 1 - lightness
            paint.color = seen.getOrPut(mean.toArgb()) {
                policy.flatColor(ColorContent.BookCover, mean).seenOn(background).toArgb()
            }
            canvas.drawCircle((column + 0.5f) * pitch, (row + 0.5f) * pitch, size * pitch / 2, paint)
        }
    }
    return image
}

/** The largest part in the middle of a picture that has [columns] for each of the [rows]. */
private fun Bitmap.middleWithShapeOf(columns: Int, rows: Int): Rect {
    val wide = minOf(width, height * columns / rows).coerceAtLeast(1)
    val tall = minOf(height, width * rows / columns).coerceAtLeast(1)
    val left = (width - wide) / 2
    val top = (height - tall) / 2
    return Rect(left, top, left + wide, top + tall)
}

/** The pixels that one of [count] equal parts of [length] has, always at least one. */
private fun partOf(index: Int, count: Int, length: Int): IntRange {
    val start = index * length / count
    return start until maxOf((index + 1) * length / count, start + 1)
}

private fun IntArray.meanColor(width: Int, columns: IntRange, rows: IntRange): Color {
    var red = 0
    var green = 0
    var blue = 0
    for (y in rows) {
        for (x in columns) {
            val pixel = this[y * width + x]
            red += pixel shr 16 and 0xFF
            green += pixel shr 8 and 0xFF
            blue += pixel and 0xFF
        }
    }
    val count = columns.count() * rows.count()
    return Color(red / count, green / count, blue / count)
}

/** As the eye sees it, from 0 to 1: the L* of CIELAB. */
private fun Color.lightness(): Float {
    val light = luminance()
    return if (light > 0.008856f) 1.16f * cbrt(light) - 0.16f else 9.033f * light
}

/** The width of the dot of the part that is most like the page, compared with the largest one, which touches the next. */
private const val SMALLEST = 0.38f
