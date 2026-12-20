package dev.blagogram

import org.junit.Assert.*
import org.junit.Test

class RulesTest {
    @Test
    fun regularGiftPrices() {
        val ordinary=regularGifts.filterKeys { it !in specialKeys }.values
        assertEquals(listOf(15,15,25,25,50,50,50,100,100,100,50), ordinary.map { it.cost })
        assertEquals(11, ordinary.map { it.original }.distinct().size)
        assertTrue(ordinary.all { upgradeFlag(it.key)=="regular_upgrade" })
        assertEquals(6, specialKeys.size)
        assertEquals(listOf(100,500,150,250,200,100),regularGifts.filterKeys { it in specialKeys }.values.map { it.cost })
        assertTrue(specialKeys.all { upgradeFlag(it)=="special_upgrade" })
        assertEquals(17,regularGifts.values.map { it.original }.distinct().size)
        assertTrue(regularGifts.keys.none { it in designs })
    }
    @Test
    fun qrProofAndDeadline() {
        val digest = qrDigest(1800000000L,"test")
        assertEquals("ed3d4ecf5101a80ecf2702c69c9abf06a7c4d0ba406b80cbbffb4f35a6e737a5", digest)
        val code = PairCode(1800000000L,digest)
        assertEquals(code,parsePair(code.payload(),1799999900L))
        assertNull(parsePair(code.payload(),1800000000L))
        assertNull(parsePair(code.payload(),1799999700L))
        assertNull(parsePair("https://example.org",1799999900L))
    }
    @Test
    fun newConversationInputs() {
        assertEquals("Bob", peopleQuery(" @Bob "))
        assertEquals("", peopleQuery("@"))
        assertEquals(listOf("bob","alice"), memberNames(" @BOB, bob, @Alice "))
        assertTrue(memberNames("").isEmpty())
    }

    @Test
    fun collectibleNumbersKeepLeadingZeros() {
        assertEquals("+888 0404 0888", formatCollectibleNumber("+88804040888"))
        assertEquals("+888 0000 1234 5678", formatCollectibleNumber("+888000012345678"))
        assertEquals("+888", formatCollectibleNumber("+888"))
    }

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
    fun signupPolicy() {
        assertTrue(validPassword("ЭтоПароль12345"))
        assertTrue(validPassword("abcDEF123456"))
        assertFalse(validPassword("aaaaaaaaaaaaa1"))
        assertFalse(validPassword("abcdefghiJKLM"))
        assertFalse(validPassword("123456789012"))
        assertFalse(validPassword("abc123"))
        assertFalse(validPassword("abc123" + "4".repeat(123)))
    }

    @Test
    fun signupErrors() {
        assertEquals("username_taken", identityReason(409, "username_taken", "register"))
        assertEquals("registration_failed", identityReason(400, "identity", "register"))
        assertEquals("signing_unavailable", identityReason(503, "signing_unavailable", "login"))
        assertEquals("auth", identityReason(401, "identity", "login"))
        assertEquals("rate", identityReason(429, "identity", "login"))
    }

    @Test
    fun samplingStartsAtOneAndBoundsLargePortraits() {
        assertEquals(1, photoSample(800, 900, 900))
        assertEquals(2, photoSample(691, 1536, 900))
        assertEquals(4, photoSample(4032, 3024, 1536))
        assertEquals(8, photoSample(6000, 8000, 1536))
        assertThrows(IllegalArgumentException::class.java) { photoSample(-1, -1, 900) }
    }

    @Test
    fun catalogSizes() {
        assertEquals(520, designs.size)
        assertEquals("Snoop Cigar · Ice Prince", designs["BGCigarIcePrince"])
        assertEquals("Resistance Dog · Chrome", designs["BGDogChrome"])
        listOf("Bonded Ring", "Crystal Ball", "Evil Eye", "Hanging Star", "Jelly Bunny", "Love Potion", "Sakura Flower", "Signet Ring", "Snow Globe").forEach { assertEquals(5,series.getValue(it).size) }
        listOf("Swiss Watch","Astral Shard","Eternal Rose","Diamond Ring").forEach { assertEquals(5,series.getValue(it).size) }
        assertEquals(18, retiredModels.size)
        assertTrue(retiredModels.none { it in designs })
        assertTrue(listOf("Факелы","Рожки","Маски","Скакуны","Рюкзаки").none { it in series })
        assertEquals(42, series.getValue("Resistance Dog").size)
        assertEquals(39, series.getValue("Mood Pack").size)
        assertEquals(60, series.getValue("Pet Snake").size)
        assertEquals(50, series.getValue("Snoop Cigar").size)
        assertEquals(37, series.getValue("Top Hat").size)
        assertEquals(51, series.getValue("Lol Pop").size)
        assertEquals(50, series.getValue("Stellar Rocket").size)
    }

    @Test
    fun handlesBatch() {
        assertEquals(listOf("ax","sky","ab_1"),splitHandles("@Ax, sky\n@ab_1"))
        assertTrue(validHandles(splitHandles("aa; @x1")))
        assertFalse(validHandles(splitHandles("xx @XX")))
        assertFalse(validHandles(splitHandles("a 2bad")))
        assertFalse(validHandles(splitHandles("")))
        assertFalse(validHandles((0..10).map{"n$it"}))
    }
    @Test
    fun badgeLabels() {
        listOf("lox", "Автор", "VIP_7", "123456789012").forEach { assertTrue(validBadge(it)) }
        listOf("", "scAm", "СКАМ", "Verified", "✓", "a b", "1234567890123").forEach {
            assertFalse(validBadge(it))
        }
    }

    @Test
    fun betaNavigation() {
        assertEquals(listOf("Чаты", "Контакты", "Настройки", "Я"), mainTabs)
        assertEquals("", unreadLabel(0))
        assertEquals("12", unreadLabel(12))
        assertEquals("99+", unreadLabel(100))
    }

    @Test
    fun betaGesturesAndMessageLinks() {
        assertEquals(0f, tabPosition(-30f,400), .001f)
        assertEquals(1.5f, tabPosition(200f,400), .001f)
        assertEquals(3f, tabPosition(500f,400), .001f)
        val chat = nonce()
        val message = nonce()
        val url = messageLink(chat,message,"2026-12-15T10:00:00.999999Z")
        assertEquals(MessageLocation(chat,message,"2026-12-15T10:00:01Z"),parseMessage(url))
        assertNull(parseMessage(url + "/invalid"))
        assertNull(parseMessage("blagogram://message/abc"))
    }

    @Test
    fun stickerPositionsAndLimits() {
        val d = Decal("item","Milano",500,400)
        assertEquals(d.copy(x=750,y=600),d.move(50f,20f,200f,100f))
        assertEquals(d.copy(x=0,y=1000),d.move(-200f,200f,200f,100f))
        val editor = StickerEditor(emptyList())
        repeat(10) { editor.add(it.toString(),"Milano") }
        assertEquals(8,editor.layers.size)
        editor.remove()
        editor.add("0","Milano")
        assertEquals(7,editor.layers.size)
    }

    @Test
    fun requestIds() {
        assertEquals(2000, (1..2000).map { nonce() }.toSet().size)
    }
}
