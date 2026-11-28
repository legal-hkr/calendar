package sh.hnet.calendar.model

import java.net.URI
import java.net.URISyntaxException

/**
 * An event's web address, the iCalendar URL (LINK.md, agreed with the owner 28 Nov 2026). The provider has no column for it, so it is kept as DAVx⁵ keeps it: an extended property of the event named [PROPERTY], the address itself as the value.
 */
object EventLink {
    /** DAVx⁵'s name for it (synctools `EventsContract.EXTNAME_URL`): a link written here goes to the server as the event's URL, and one from the server shows here. */
    const val PROPERTY = "vnd.android.cursor.item/vnd.ical4android.url"

    /** What the editor makes of what was typed. */
    sealed interface Parsed {
        /** Nothing typed: the event has no link. */
        data object None : Parsed
        /** A web address, with "https://" put in front when it had no scheme. */
        data class Valid(val url: String) : Parsed
        /** Not a web address: DAVx⁵ would drop it unsent, so it isn't saved. */
        data object Invalid : Parsed
    }

    /** A scheme before the first colon ("https:", "mailto:"): letters, digits, "+" and "-", but no dot, and no digit after the colon – "bilety.pl:8080/a" and "nas:5000" are a host with a port. */
    private val SCHEME = Regex("^[A-Za-z][A-Za-z0-9+-]*:(?!\\d)")

    /**
     * [input] as a link: trimmed, "https://" in front of an address without a scheme ("bilety.pl/koncert"), and valid only as an http or https address with a host that `java.net.URI` reads – as DAVx⁵ reads it before sending.
     */
    fun parse(input: String): Parsed {
        val text = input.trim()
        if (text.isEmpty()) return Parsed.None
        if (text.any { it.isWhitespace() }) return Parsed.Invalid
        val url = if (SCHEME.containsMatchIn(text)) text else "https://$text"
        val uri = try {
            URI(url)
        } catch (_: URISyntaxException) {
            return Parsed.Invalid
        }
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return Parsed.Invalid
        if (uri.rawAuthority.isNullOrBlank()) return Parsed.Invalid
        return Parsed.Valid(url)
    }

    /**
     * What a tap opens: [url] itself, or with "https://" in front when it has no scheme – a link another app or the server left as "gabinet.pl/rezerwacja", which no app would take as it is (the owner, 28 Nov 2026). The stored link stays as it is.
     */
    fun openable(url: String): String {
        val text = url.trim()
        return if (SCHEME.containsMatchIn(text)) text else "https://$text"
    }

    /** The address as a row shows it: without "https://" or "http://", and without the slash of an address that is only a site. */
    fun shown(url: String): String {
        val bare = url.trim().replaceFirst(Regex("^https?://", RegexOption.IGNORE_CASE), "")
        return if (bare.indexOf('/') == bare.length - 1) bare.dropLast(1) else bare
    }
}
