package sh.hnet.calendar.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import sh.hnet.calendar.model.Avatars

/**
 * A guest found among the phone's contacts by address (the owner, 28 Nov 2026): the contact's name and photo, as Dialer shows them.
 *
 * @param photo The thumbnail's address, [GuestContacts.photoAddress]; null without a photo
 * @param largePhoto The full photo's address, for an avatar larger than the thumbnail
 * @param initials Given and family name's first letters, null when neither begins with a letter
 */
data class GuestContact(val contactId: Long, val lookupKey: String, val name: String, val photo: String?, val largePhoto: String?, val initials: String?)

/** The guests of an event among the phone's contacts, read only with the contacts permission; without it the guests stay as the event has them. */
class GuestContacts(private val context: Context) {
    private val resolver get() = context.contentResolver

    fun hasAccess(): Boolean = context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** The contacts with any of [addresses], by the address in lower case; empty without access. An address two contacts share goes to the first. */
    suspend fun find(addresses: Collection<String>): Map<String, GuestContact> = withContext(Dispatchers.IO) {
        val wanted = addresses.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }.distinct()
        if (wanted.isEmpty() || !hasAccess()) return@withContext emptyMap()
        try {
            // The address to its contact
            val byAddress = LinkedHashMap<String, Long>()
            for (chunk in wanted.chunked(CHUNK)) {
                resolver.query(
                    Email.CONTENT_URI, arrayOf(Email.ADDRESS, Email.CONTACT_ID),
                    "LOWER(TRIM(${Email.ADDRESS})) IN (${chunk.joinToString(",") { "?" }})", chunk.toTypedArray(), "${Email.CONTACT_ID} ASC",
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val address = cursor.getString(0)?.trim()?.lowercase(Locale.ROOT) ?: continue
                        byAddress.putIfAbsent(address, cursor.getLong(1))
                    }
                }
            }
            val contacts = byAddress.values.distinct().mapNotNull { id -> contact(id)?.let { id to it } }.toMap()
            byAddress.mapNotNull { (address, id) -> contacts[id]?.let { address to it } }.toMap()
        } catch (_: Exception) {
            // Access taken away meanwhile, or the contacts storage failed: the guests as the event has them – names and photos are not worth the event page
            emptyMap()
        }
    }

    /** One contact as Dialer reads it for its person page (ContactSource.details): the shown name, the photos, the initials of the name the shown one comes from. */
    private fun contact(id: Long): GuestContact? {
        val uri = android.content.ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id)
        var contact: GuestContact? = null
        resolver.query(
            uri,
            arrayOf(
                ContactsContract.Contacts.DISPLAY_NAME_PRIMARY, ContactsContract.Contacts.LOOKUP_KEY, ContactsContract.Contacts.PHOTO_URI,
                ContactsContract.Contacts.PHOTO_THUMBNAIL_URI, ContactsContract.Contacts.PHOTO_FILE_ID, ContactsContract.Contacts.PHOTO_ID,
            ),
            null, null, null,
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return null
            contact = GuestContact(
                contactId = id,
                lookupKey = cursor.getString(1).orEmpty(),
                name = cursor.getString(0).orEmpty().trim(),
                photo = photoAddress(cursor.getString(3), cursor.getString(4), cursor.getString(5)),
                largePhoto = photoAddress(cursor.getString(2), cursor.getString(4), cursor.getString(5)),
                initials = null,
            )
        }
        val found = contact ?: return null
        var initials: String? = null
        var named = false
        var fromShown = false
        resolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(StructuredName.GIVEN_NAME, StructuredName.FAMILY_NAME, ContactsContract.Data.RAW_CONTACT_ID, ContactsContract.Contacts.NAME_RAW_CONTACT_ID, StructuredName.MIDDLE_NAME),
            "${ContactsContract.Data.CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?", arrayOf(id.toString(), StructuredName.CONTENT_ITEM_TYPE),
            ContactsContract.Data._ID,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                // The same choice as Dialer's: the entry the shown name comes from
                val shown = !cursor.isNull(3) && cursor.getLong(2) == cursor.getLong(3)
                if (fromShown || (named && !shown)) continue
                // An entry with any part of a name counts, as in Dialer, even when none begins with a letter: the name's first letter stands in then
                if (listOf(cursor.getString(0), cursor.getString(4), cursor.getString(1)).any { !it.isNullOrBlank() }) {
                    initials = Avatars.initials(cursor.getString(0), cursor.getString(1), Locale.getDefault())
                    named = true
                    fromShown = shown
                }
            }
        }
        return found.copy(initials = initials)
    }

    companion object {
        /** How many addresses go into one question; SQLite takes 999 values at most. */
        private const val CHUNK = 400

        /**
         * A photo's address with what tells this photo from the next (as Dialer and Contacts): the storage keeps the same address when a contact's photo is replaced, so the file's and the row's ids go into the fragment, which [sh.hnet.calendar.ui.components.Avatar] drops before reading.
         */
        fun photoAddress(uri: String?, fileId: String?, photoId: String?): String? = uri?.let { "$it#${fileId.orEmpty()}.${photoId.orEmpty()}" }
    }
}
