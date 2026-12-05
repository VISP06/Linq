package com.vishruth.linq.debug

import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class PngEncoderTest {

    @Test
    fun producesAPngThatImageIoCanDecodePixelForPixel() {
        val png = PngEncoder.encodeRgb(7, 5) { x, y -> (x * 30 shl 16) or (y * 50 shl 8) or (x + y) }
        val image = assertNotNull(ImageIO.read(ByteArrayInputStream(png)))
        assertEquals(7, image.width)
        assertEquals(5, image.height)
        for (y in 0 until 5) {
            for (x in 0 until 7) {
                assertEquals((x * 30 shl 16) or (y * 50 shl 8) or (x + y), image.getRGB(x, y) and 0xFFFFFF)
            }
        }
    }

    @Test
    fun handlesImagesLargerThanOneStoredBlock() {
        val png = PngEncoder.encodeRgb(320, 200) { x, y -> (x and 0xFF shl 16) or (y and 0xFF) }
        val image = assertNotNull(ImageIO.read(ByteArrayInputStream(png)))
        assertEquals(320, image.width)
        assertEquals(200, image.height)
        assertEquals(0x000000C7, image.getRGB(0, 199) and 0xFFFFFF)
    }
}
