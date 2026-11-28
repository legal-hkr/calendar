package sh.hnet.calendar.model

import org.junit.Assert.assertEquals
import org.junit.Test
import sh.hnet.calendar.model.EventLink.Parsed

class EventLinkTest {
    @Test
    fun anAddressWithoutASchemeGetsHttps() {
        assertEquals(Parsed.Valid("https://bilety.pl/koncert"), EventLink.parse("  bilety.pl/koncert "))
        assertEquals(Parsed.Valid("https://www.example.com:8443/a?b=c#d"), EventLink.parse("www.example.com:8443/a?b=c#d"))
        assertEquals(Parsed.Valid("https://bilety.pl:8080/a"), EventLink.parse("bilety.pl:8080/a"))
        assertEquals(Parsed.Valid("https://nas:5000/x"), EventLink.parse("nas:5000/x"))
    }

    @Test
    fun webAddressesStayAsTheyAre() {
        assertEquals(Parsed.Valid("http://example.com"), EventLink.parse("http://example.com"))
        assertEquals(Parsed.Valid("HTTPS://Example.com/Ścieżka"), EventLink.parse("HTTPS://Example.com/Ścieżka"))
    }

    @Test
    fun nothingTypedIsNoLink() {
        assertEquals(Parsed.None, EventLink.parse(""))
        assertEquals(Parsed.None, EventLink.parse("   "))
    }

    @Test
    fun whatIsNotAWebAddressIsInvalid() {
        // Spaces, other schemes, no host, what java.net.URI doesn't read
        for (text in listOf("bilety pl", "ftp://example.com/plik", "mailto:biuro@example.com", "https://", "https:///sciezka", "example.com/a b", "https://exa mple.com", "http://[::1")) {
            assertEquals(text, Parsed.Invalid, EventLink.parse(text))
        }
    }

    @Test
    fun aTapOpensAnAddressWithoutASchemeAsHttps() {
        assertEquals("https://gabinet.example.pl/rezerwacja/4711", EventLink.openable(" gabinet.example.pl/rezerwacja/4711"))
        assertEquals("https://bilety.pl:8080/a", EventLink.openable("bilety.pl:8080/a"))
        assertEquals("https://localhost:8080", EventLink.openable("localhost:8080"))
        assertEquals("http://example.com", EventLink.openable("http://example.com"))
        assertEquals("mailto:biuro@example.com", EventLink.openable("mailto:biuro@example.com"))
    }

    @Test
    fun aRowShowsTheAddressWithoutItsScheme() {
        assertEquals("bilety.pl/koncert/2026", EventLink.shown("https://bilety.pl/koncert/2026"))
        assertEquals("example.com", EventLink.shown("http://example.com/"))
        assertEquals("example.com/a/", EventLink.shown("HTTPS://example.com/a/"))
        assertEquals("mailto:biuro@example.com", EventLink.shown("mailto:biuro@example.com"))
    }
}
