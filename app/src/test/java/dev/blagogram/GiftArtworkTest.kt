package dev.blagogram

import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.PathParser
import org.junit.Assert.*
import org.junit.Test

class GiftArtworkTest {
    @Test
    fun eachRegularGiftHasItsOwnArtwork() {
        assertEquals(regularGifts.keys, giftArtwork.keys)
        assertEquals(regularGifts.size, giftArtwork.values.distinct().size)
    }

    @Test
    fun everyLayerParsesAsAClosedComposePath() {
        giftArtwork.forEach { (key, layers) ->
            assertTrue(key, layers.isNotEmpty())
            layers.forEach { layer ->
                val nodes = PathParser().parsePathString(layer.outline).toNodes()
                assertTrue(key, nodes.first() is PathNode.MoveTo)
                assertEquals(key, PathNode.Close, nodes.last())
                assertTrue(key, nodes.size >= 3)
            }
        }
    }
}
