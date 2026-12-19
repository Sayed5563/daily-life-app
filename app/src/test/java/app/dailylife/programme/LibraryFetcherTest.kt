package app.dailylife.programme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryFetcherTest {
    private fun bytes(n: Int) = ByteArray(n) { 'a'.code.toByte() }.inputStream()

    @Test
    fun underCapIsReturned() = assertEquals("aaa", LibraryFetcher.readBounded(bytes(3), 10))

    @Test
    fun exactlyAtCapIsReturned() = assertEquals(20_000, LibraryFetcher.readBounded(bytes(20_000), 20_000)!!.length)

    @Test
    fun overCapIsNull() = assertNull(LibraryFetcher.readBounded(bytes(20_001), 20_000))

    @Test
    fun emptyIsEmptyString() = assertEquals("", LibraryFetcher.readBounded(bytes(0), 10))
}
