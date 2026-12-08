package com.mcq_tracker

import com.mcq_tracker.domain.Flashcards
import com.mcq_tracker.domain.ImageOcclusion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageOcclusionTest {
    private fun card(
        image: String = "content://media/1",
        x: Double = 0.0,
        y: Double = 0.0,
        w: Double = 100.0,
        h: Double = 100.0,
        label: String = "Nucleus",
        back: String = "Nucleus"
    ) = Flashcards.Card(
        id = "c1",
        title = "Diagram",
        cardType = "image-occlusion",
        front = "What is hidden?",
        back = back,
        image = image,
        maskX = x,
        maskY = y,
        maskW = w,
        maskH = h,
        maskLabel = label
    )

    @Test
    fun normalizeClampsOriginAndSizeLikeThePlugin() {
        val mask = ImageOcclusion.normalize(ImageOcclusion.Mask(95.0, 97.0, 80.0, 80.0, "A"))
        assertEquals(95.0, mask.x, 1e-9)
        assertEquals(97.0, mask.y, 1e-9)
        assertEquals(5.0, mask.w, 1e-9)
        assertEquals(3.0, mask.h, 1e-9)
    }

    @Test
    fun normalizeRejectsTinyAndNonFiniteBoxes() {
        val mask = ImageOcclusion.normalize(ImageOcclusion.Mask(Double.NaN, -5.0, 0.0, 0.0))
        assertEquals(0.0, mask.x, 1e-9)
        assertEquals(0.0, mask.y, 1e-9)
        assertEquals(1.0, mask.w, 1e-9)
        assertEquals(1.0, mask.h, 1e-9)
    }

    @Test
    fun dragFromBottomRightToTopLeftStillProducesAPositiveBox() {
        val mask = ImageOcclusion.fromDrag(60.0, 70.0, 20.0, 30.0, "Mito")
        assertEquals(20.0, mask.x, 1e-9)
        assertEquals(30.0, mask.y, 1e-9)
        assertEquals(40.0, mask.w, 1e-9)
        assertEquals(40.0, mask.h, 1e-9)
    }

    @Test
    fun aTinyDragKeepsTheMinimumSize() {
        val mask = ImageOcclusion.fromDrag(10.0, 10.0, 10.05, 10.05)
        assertEquals(ImageOcclusion.MIN_SIZE, mask.w, 1e-9)
        assertEquals(ImageOcclusion.MIN_SIZE, mask.h, 1e-9)
    }

    @Test
    fun percentMapsBetweenPixelsAndTheImage() {
        assertEquals(25.0, ImageOcclusion.percent(50f, 200f), 1e-9)
        assertEquals(0.0, ImageOcclusion.percent(10f, 0f), 1e-9)
        val box = ImageOcclusion.boxIn(ImageOcclusion.Mask(25.0, 50.0, 50.0, 25.0), 400f, 200f)
        assertEquals(100f, box.left, 1e-3f)
        assertEquals(100f, box.top, 1e-3f)
        assertEquals(200f, box.width, 1e-3f)
        assertEquals(50f, box.height, 1e-3f)
    }

    @Test
    fun moveAndResizeStayInsideTheImage() {
        val moved = ImageOcclusion.move(ImageOcclusion.Mask(10.0, 10.0, 20.0, 20.0), 100.0, -100.0)
        assertEquals(80.0, moved.x, 1e-9)
        assertEquals(0.0, moved.y, 1e-9)
        val resized = ImageOcclusion.resize(ImageOcclusion.Mask(10.0, 10.0, 20.0, 20.0), -100.0, -100.0)
        assertEquals(ImageOcclusion.MIN_SIZE, resized.w, 1e-9)
        assertEquals(ImageOcclusion.MIN_SIZE, resized.h, 1e-9)
    }

    @Test
    fun maskRowsParseLikeThePluginTextarea() {
        val masks = ImageOcclusion.parseMaskLines("20, 30, 15, 10, Nucleus\n55,60,12,10,Mitochondrion\nbroken line")
        assertEquals(2, masks.size)
        assertEquals("Nucleus", masks[0].label)
        assertEquals(20.0, masks[0].x, 1e-9)
        assertEquals("Mitochondrion", masks[1].label)
    }

    @Test
    fun labelFallsBackToTheCardBackOnReveal() {
        val withLabel = ImageOcclusion.revealLabel(card())
        assertEquals("Nucleus", withLabel)
        val withoutLabel = ImageOcclusion.revealLabel(card(label = "", back = "Nucleus"))
        assertEquals("Nucleus", withoutLabel)
    }

    @Test
    fun onlyPickedLocalUrisAreDecodable() {
        assertTrue(ImageOcclusion.isLocalImage("content://media/external/images/1"))
        assertTrue(ImageOcclusion.isLocalImage("file:///sdcard/diagram.png"))
        assertFalse(ImageOcclusion.isLocalImage("diagram.png"))
        assertTrue(ImageOcclusion.isRemoteImage("https://example.com/a.png"))
    }

    @Test
    fun missingImageUsesThePluginFallbackCopy() {
        assertEquals(ImageOcclusion.NO_IMAGE, ImageOcclusion.diagramHint(""))
        assertEquals("Diagram: diagram.png", ImageOcclusion.diagramHint("diagram.png"))
    }

    @Test
    fun numberFormattingDropsTheDecimalForWholeValues() {
        assertEquals("20", ImageOcclusion.number(20.0))
        assertEquals("12.5", ImageOcclusion.number(12.5))
    }
}
