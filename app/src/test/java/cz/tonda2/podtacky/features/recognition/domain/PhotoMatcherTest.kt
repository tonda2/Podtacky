package cz.tonda2.podtacky.features.recognition.domain

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class PhotoMatcherTest {

    @Test
    fun hammingCountsDifferentBitsAlsoForNegativeBytes() {
        assertEquals(1, PhotoMatcher.compareByteDescriptors(byteArrayOf(0x80.toByte()), byteArrayOf(0)))
        assertEquals(8, PhotoMatcher.compareByteDescriptors(byteArrayOf(0xFF.toByte()), byteArrayOf(0)))
        assertEquals(0, PhotoMatcher.compareByteDescriptors(byteArrayOf(0x80.toByte()), byteArrayOf(0x80.toByte())))
        assertEquals(3, PhotoMatcher.compareByteDescriptors(byteArrayOf(0b0111, 0), byteArrayOf(0, 0)))
    }

    @Test
    fun siftBytesAreComparedAsValuesFrom0To255() {
        val sift = ByteDescriptors(arrayOf(byteArrayOf(200.toByte()), byteArrayOf(100))).toFloatArray()

        assertEquals(100f, PhotoMatcher.compareFloatDescriptors(sift[0], sift[1]), 0f)
        assertEquals(5f, PhotoMatcher.compareFloatDescriptors(floatArrayOf(3f, 4f), floatArrayOf(0f, 0f)), 0f)
    }

    @Test
    fun countsMatchNaiveRatioTestForEveryRatio() {
        val random = Random(42)
        val query = Array(40) { random.nextBytes(32) }
        val photo = Array(60) { random.nextBytes(32) }
        val ratios = listOf(0.5f, 0.8f, 0.95f)

        val counts = PhotoMatcher.countMatches(ByteDescriptors(query), ByteDescriptors(photo), FeatureMethod.ORB, ratios)

        val expected = ratios.map { ratio ->
            query.count { descriptor ->
                val sorted = photo.map { PhotoMatcher.compareByteDescriptors(descriptor, it) }.sorted()
                sorted[0] < ratio * sorted[1]
            }
        }
        assertArrayEquals(expected.toIntArray(), counts)
    }

    @Test
    fun siftUsesEuclideanAndOrbHammingDistance() {
        // From 0: 3 = 0b11 is at L2 3 and Hamming 2, 16 = 0b10000 is at L2 16 and Hamming 1
        val query = ByteDescriptors(arrayOf(byteArrayOf(0)))
        val photo = ByteDescriptors(arrayOf(byteArrayOf(3), byteArrayOf(16)))

        // SIFT: 3 < 0.3 × 16, ORB: 1 > 0.3 × 2
        assertArrayEquals(intArrayOf(1), PhotoMatcher.countMatches(query, photo, FeatureMethod.SIFT, listOf(0.3f)))
        assertArrayEquals(intArrayOf(0), PhotoMatcher.countMatches(query, photo, FeatureMethod.ORB, listOf(0.3f)))
    }

    @Test
    fun photoWithSingleKeypointHasNoMatches() {
        val query = FloatDescriptors(arrayOf(floatArrayOf(0f), floatArrayOf(1f)))
        val photo = FloatDescriptors(arrayOf(floatArrayOf(0f)))

        assertArrayEquals(intArrayOf(0, 0), PhotoMatcher.countMatches(query, photo, FeatureMethod.KAZE, listOf(0.8f, 0.9f)))
    }
}
