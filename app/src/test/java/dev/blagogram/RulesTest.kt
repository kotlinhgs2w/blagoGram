package dev.blagogram

import org.junit.Assert.*
import org.junit.Test

class RulesTest {
    @Test
    fun amounts() {
        listOf("", "0", "-1", "1.5", "1000000001", "99999999999999999999999").forEach {
            assertNull(amount(it))
        }
        assertEquals(1L, amount("1"))
        assertEquals(1000000000L, amount("1000000000"))
    }

    @Test
    fun project() {
        val url = "https://abcdefghijklmnopqrst.supabase.co"
        val key = "sb_publishable_abcdefghijklmnop"
        assertTrue(validProject(url, key))
        assertFalse(validProject(url + ".example.org", key))
        assertFalse(validProject(url.replace("https:", "http:"), key))
        assertFalse(validProject(url, "sb_secret_abcdefghijklmnop"))
    }

    @Test
    fun requestIds() {
        assertEquals(2000, (1..2000).map { nonce() }.toSet().size)
    }
}
