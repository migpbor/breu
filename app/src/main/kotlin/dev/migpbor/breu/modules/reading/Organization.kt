package dev.migpbor.breu.modules.reading

import androidx.annotation.StringRes
import dev.migpbor.breu.R
import dev.migpbor.breu.core.module.ChoiceOnPage
import dev.migpbor.breu.core.module.ModuleSettings
import dev.migpbor.breu.core.module.Setting
import dev.migpbor.breu.data.library.BookOrder
import dev.migpbor.breu.data.library.BookSeparation
import dev.migpbor.breu.data.library.TagFilter

/** What the user chose in the panel. */
internal data class Organization(val order: BookOrder, val separation: BookSeparation, val filter: TagFilter) {
    fun saveIn(settings: ModuleSettings): ModuleSettings = settings
        .with(bookOrder, OrderIds.getValue(order))
        .with(separateBy, SeparationIds.getValue(separation))
        .with(showOnly, filter.toText())

    companion object {
        private val OrderIds =
            mapOf(BookOrder.Recent to "recent", BookOrder.Title to "title", BookOrder.Author to "author")
        private val SeparationIds = mapOf(
            BookSeparation.Nothing to "nothing",
            BookSeparation.Tag to "tag",
            BookSeparation.Author to "author"
        )

        val bookOrder = Setting.Choice(
            key = "order",
            label = R.string.library_order,
            default = OrderIds.getValue(BookOrder.Recent),
            batteryImpact = false,
            options = OrderIds.map { (order, id) -> Setting.Option(id, order.label) }
        )

        /** Until it was this one, `by_tags` was on or off. `Layout.migrated` moves it here. */
        val separateBy = Setting.Choice(
            key = "separate_by",
            label = R.string.library_separate_by,
            default = SeparationIds.getValue(BookSeparation.Nothing),
            batteryImpact = false,
            options = SeparationIds.map { (separation, id) -> Setting.Option(id, separation.label) }
        )

        /** Null shows everything, as does a value that this version does not know. */
        val showOnly = ChoiceOnPage(key = "show_only")

        fun of(settings: ModuleSettings) = Organization(
            order = OrderIds.entries.first { it.value == settings[bookOrder] }.key,
            separation = SeparationIds.entries.first { it.value == settings[separateBy] }.key,
            filter = settings[showOnly].toFilter()
        )
    }
}

private const val UNTAGGED = "untagged"
private const val TAG_PREFIX = "tag:"

private fun TagFilter.toText(): String? = when (this) {
    TagFilter.Everything -> null
    TagFilter.Untagged -> UNTAGGED
    is TagFilter.Tagged -> TAG_PREFIX + tag
}

private fun String?.toFilter(): TagFilter = when {
    this == UNTAGGED -> TagFilter.Untagged
    this != null && startsWith(TAG_PREFIX) -> TagFilter.Tagged(removePrefix(TAG_PREFIX))
    else -> TagFilter.Everything
}

@get:StringRes
internal val BookOrder.label: Int
    get() = when (this) {
        BookOrder.Recent -> R.string.library_order_recent
        BookOrder.Title -> R.string.library_order_title
        BookOrder.Author -> R.string.library_author
    }

@get:StringRes
internal val BookSeparation.label: Int
    get() = when (this) {
        BookSeparation.Nothing -> R.string.library_separate_nothing
        BookSeparation.Tag -> R.string.library_separate_tag
        BookSeparation.Author -> R.string.library_author
    }
