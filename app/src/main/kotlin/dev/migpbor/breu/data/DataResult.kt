package dev.migpbor.breu.data

/** What every data source returns instead of throwing. */
sealed interface DataResult<out T> {
    data class Ok<T>(val value: T) : DataResult<T>

    /** There is nothing to show. */
    data object Missing : DataResult<Nothing>

    /** The data exists but could not be read. */
    data object Invalid : DataResult<Nothing>
}
