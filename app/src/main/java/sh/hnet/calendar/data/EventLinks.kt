package sh.hnet.calendar.data

import android.content.ContentResolver
import android.provider.CalendarContract.ExtendedProperties
import sh.hnet.calendar.model.EventLink

/** The link of the event [eventId] ([EventLink]), empty when it has none. Any app with calendar access may read it; writing it is the sync adapter's. */
internal fun ContentResolver.eventLink(eventId: Long): String =
    query(
        ExtendedProperties.CONTENT_URI, arrayOf(ExtendedProperties.VALUE),
        "${ExtendedProperties.EVENT_ID} = ? AND ${ExtendedProperties.NAME} = ?", arrayOf(eventId.toString(), EventLink.PROPERTY), null,
    )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0).orEmpty().trim() else "" }.orEmpty()

/** The links of the events [ids] by their ids: asked for by id when they are few, else every link is read. */
internal fun ContentResolver.eventLinks(ids: Collection<Long>): Map<Long, String> {
    if (ids.isEmpty()) return emptyMap()
    val few = ids.size <= LINK_IDS
    val selection = "${ExtendedProperties.NAME} = ?" + if (few) " AND ${ExtendedProperties.EVENT_ID} IN (${ids.joinToString(",")})" else ""
    val result = HashMap<Long, String>()
    query(ExtendedProperties.CONTENT_URI, arrayOf(ExtendedProperties.EVENT_ID, ExtendedProperties.VALUE), selection, arrayOf(EventLink.PROPERTY), null)?.use { cursor ->
        while (cursor.moveToNext()) {
            val value = cursor.getString(1).orEmpty().trim()
            if (value.isNotEmpty()) result[cursor.getLong(0)] = value
        }
    }
    if (few) return result
    val wanted = ids.toHashSet()
    return result.filterKeys { it in wanted }
}

/** Up to so many events have their links asked for by id, as their reminders are. */
private const val LINK_IDS = 200
