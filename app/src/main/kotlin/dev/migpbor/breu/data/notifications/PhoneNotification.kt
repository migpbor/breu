package dev.migpbor.breu.data.notifications

/** What can be said about the notifications of the phone at one moment. */
sealed interface NotificationsNow {
    /** Breu does not listen, so Android starts nothing of it. */
    data object Off : NotificationsNow

    /** The user did not allow it on the screen of Android, or took it back there. */
    data object NotAllowed : NotificationsNow

    /** It is allowed, and Android did not give the notifications yet. */
    data object Waiting : NotificationsNow

    /** The newest first. */
    data class Shown(val notifications: List<PhoneNotification>) : NotificationsNow
}

/**
 * A notification that the user can dismiss. Only in memory: never save, log or export one.
 *
 * @param key tells it apart from every other one, and stays the same when the app changes it.
 * @param buttons what each of its buttons says.
 * @param group the same for all that its app put together, or null when it is alone.
 */
data class PhoneNotification(
    val key: String,
    val packageName: String,
    val title: String?,
    val text: String?,
    val millis: Long,
    val buttons: List<String> = emptyList(),
    val group: String? = null
) {
    /** Without anything that the notification says, so that no message about an error can have it. */
    override fun toString(): String = "PhoneNotification($packageName)"
}

/** How many there are, with each group as one. */
fun List<PhoneNotification>.countingGroupsOnce(): Int = distinctBy { it.group ?: it.key }.size
