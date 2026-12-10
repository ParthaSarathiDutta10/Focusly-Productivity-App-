package com.focusly.app.data.repository
import org.junit.Assert.*
import org.junit.Test
class BookmarkUrlTest {
  @Test fun hostGetsHttpsAndPathIsPreserved() {assertEquals("https://example.com/path?q=a",normalizeBookmarkUrl(" example.com/path?q=a "))}
  @Test fun unsafeAndInvalidSchemesFail() {
    listOf("javascript:alert(1)","file:///secret","https://user:password@example.com","not a website","").forEach {value->assertTrue(value,runCatching{normalizeBookmarkUrl(value)}.isFailure)}
  }
  @Test fun standardHttpRemainsSupported() {assertEquals("http://localhost:8080/page",normalizeBookmarkUrl("http://localhost:8080/page"))}
}
