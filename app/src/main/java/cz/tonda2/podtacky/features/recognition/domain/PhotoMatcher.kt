package cz.tonda2.podtacky.features.recognition.domain

import kotlin.math.sqrt

/** Parameters of one photo search. Defaults are the best configuration based on benchmark. */
data class SearchConfig(
    val method: FeatureMethod = FeatureMethod.ORB,
    /** Lowe's ratio: a keypoint matches only if its nearest neighbour is closer than ratio × the second nearest. */
    val ratio: Float = DEFAULT_RATIO,
    /** How many coasters the search returns. */
    val k: Int = DEFAULT_K,
    /**
     * Minimum score of a returned coaster. If no coaster reaches it, the coaster on the photo is probably not in the collection.
     * Depends on the method and the ratio, 0 turns it off.
     */
    val threshold: Int = DEFAULT_THRESHOLD
) {
    companion object {
        const val DEFAULT_RATIO = 0.75f
        const val DEFAULT_K = 10
        /** Best threshold for ORB with ratio 0.75 in the benchmark (vmm/test5). */
        const val DEFAULT_THRESHOLD = 18
    }
}

/** Custom method to compare local features of two photos. Uses descriptors extracted by OpenCV. */
object PhotoMatcher {

    /**
     * Number of Lowe couples between the query photo and one collection photo. Can try several
     * threshold ratios at once (mainly for benchmarking).
     */
    fun countMatches(query: Descriptors, photo: Descriptors, method: FeatureMethod, ratios: List<Float>): IntArray =
        when (method) {
            FeatureMethod.SIFT, FeatureMethod.KAZE ->
                searchEuclidean(query.toFloatArray(), photo.toFloatArray(), ratios)
            FeatureMethod.AKAZE, FeatureMethod.BRISK, FeatureMethod.ORB ->
                searchHamming((query as ByteDescriptors).data, (photo as ByteDescriptors).data, ratios)
        }

    private fun searchEuclidean(queryDescriptors: Array<FloatArray>, photoDescriptor: Array<FloatArray>, ratios: List<Float>): IntArray {
        val results = IntArray(ratios.size)
        if (photoDescriptor.size < 2) return results

        queryDescriptors.forEach { queryDesc ->
            var smallestDist = Float.MAX_VALUE
            var secondSmallestDist = Float.MAX_VALUE

            photoDescriptor.forEach { refDesc ->
                val dist = compareFloatDescriptors(queryDesc, refDesc)
                if (dist < smallestDist) {
                    secondSmallestDist = smallestDist
                    smallestDist = dist
                }
                else if (dist < secondSmallestDist) {
                    secondSmallestDist = dist
                }
            }

            ratios.forEachIndexed { i, ratio ->
                val isLoweCouple = smallestDist < ratio * secondSmallestDist
                if (isLoweCouple) results[i]++
            }
        }

        return results
    }

    /**
     * Euclidean distance for SIFT and KAZE.
     */
    fun compareFloatDescriptors(query: FloatArray, reference: FloatArray): Float {
        var sum = 0f
        for (i in query.indices) {
            val diff = query[i] - reference[i]
            sum += diff * diff
        }
        return sqrt(sum)
    }

    private fun searchHamming(queryDescriptors: Array<ByteArray>, photoDescriptor: Array<ByteArray>, ratios: List<Float>): IntArray {
        val results = IntArray(ratios.size)
        if (photoDescriptor.size < 2) return results

        queryDescriptors.forEach { queryDesc ->
            var smallestDist = Int.MAX_VALUE
            var secondSmallestDist = Int.MAX_VALUE

            photoDescriptor.forEach { refDesc ->
                val dist = compareByteDescriptors(queryDesc, refDesc)
                if (dist < smallestDist) {
                    secondSmallestDist = smallestDist
                    smallestDist = dist
                }
                else if (dist < secondSmallestDist) {
                    secondSmallestDist = dist
                }
            }

            ratios.forEachIndexed { i, ratio ->
                val isLoweCouple = smallestDist < ratio * secondSmallestDist
                if (isLoweCouple) results[i]++
            }
        }

        return results
    }

    /**
     * Hamming distance for AKAZE, BRISK and ORB: the number of bits that differ.
     */
    fun compareByteDescriptors(query: ByteArray, reference: ByteArray): Int {
        var distance = 0
        for (i in query.indices) {
            // XOR gives 1 if bits differ
            distance += Integer.bitCount((query[i].toInt() xor reference[i].toInt()) and 0xFF)
        }
        return distance
    }
}
