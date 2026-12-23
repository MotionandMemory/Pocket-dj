package com.outfitplanner.core
import kotlin.test.*
class PhotosTest {
    private val clear = 0; private val solid = 0xFF102030.toInt(); private val faint = 0x05FFFFFF
    @Test fun trimsEmptyEdges() {
        val px = IntArray(20) { clear }; px[6] = solid; px[12] = solid; px[0] = faint // 5 wide, 4 tall
        assertEquals(Bounds(1, 1, 2, 2), opaqueBounds(px, 5, 4))
    }
    @Test fun emptyPictureHasNoBounds() = assertNull(opaqueBounds(IntArray(4), 2, 2))
    @Test fun largePhotoScaledTo1600() {
        assertEquals(1600 to 1200, fitSize(4000, 3000, 1600))
        assertEquals(800 to 600, fitSize(800, 600, 1600))
        assertEquals(1600 to 1, fitSize(90000, 2, 1600))
    }
}
