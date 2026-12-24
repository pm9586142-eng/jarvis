package com.example.core

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Pluggable embedding interface so AM AI can upgrade from deterministic local
 * hashed embeddings to on-device or self-hosted neural embeddings without schema changes.
 */
interface MemoryEmbedder {
    val modelId: String
    val dimensions: Int
    fun embed(text: String): FloatArray
}

/**
 * Zero-dependency, offline-first deterministic 64-dim L2-normalized embedder
 * combining word tokens and character trigrams (supports English, Hindi, and Hinglish).
 */
class HashedNgramLocalEmbedder(
    override val dimensions: Int = DEFAULT_DIMENSIONS
) : MemoryEmbedder {
    override val modelId: String = "am-local-ngram-v1-$dimensions"

    override fun embed(text: String): FloatArray {
        val vec = FloatArray(dimensions)
        val normalized = text.lowercase()
            .replace(NON_WORD_REGEX, " ")
            .trim()
        if (normalized.isEmpty()) return vec

        val tokens = normalized.split(SPACE_REGEX).filter { it.length >= 2 }
        for (tok in tokens) {
            addFeature(vec, "w:$tok", 2.0f)
            if (tok.length >= 4) {
                for (i in 0..(tok.length - 3)) {
                    addFeature(vec, "c:${tok.substring(i, i + 3)}", 0.7f)
                }
            }
        }
        for (i in 0 until (tokens.size - 1)) {
            addFeature(vec, "b:${tokens[i]}_${tokens[i + 1]}", 1.2f)
        }
        return normalizeL2(vec)
    }

    private fun addFeature(vec: FloatArray, feature: String, weight: Float) {
        val hash = fnv1a32(feature)
        val idx = (hash and 0x7FFFFFFF) % dimensions
        val sign = if ((hash and 1) == 0) 1f else -1f
        vec[idx] += sign * weight
    }

    private fun fnv1a32(input: String): Int {
        var h = -0x7ee3623b // 0x811c9dc5
        for (ch in input) {
            h = h xor ch.code
            h *= 0x01000193
        }
        return h
    }

    companion object {
        const val DEFAULT_DIMENSIONS = 64
        private val NON_WORD_REGEX = Regex("[^a-zA-Z0-9\\u0900-\\u097F\\u0A80-\\u0AFF]+")
        private val SPACE_REGEX = Regex("\\s+")

        fun normalizeL2(vec: FloatArray): FloatArray {
            var sumSq = 0.0
            for (v in vec) sumSq += (v * v).toDouble()
            val norm = sqrt(sumSq).toFloat()
            if (norm <= 1e-6f) return vec
            return FloatArray(vec.size) { i -> vec[i] / norm }
        }

        fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
            if (a.isEmpty() || b.isEmpty() || a.size != b.size) return 0f
            var dot = 0.0
            var na = 0.0
            var nb = 0.0
            for (i in a.indices) {
                dot += (a[i] * b[i]).toDouble()
                na += (a[i] * a[i]).toDouble()
                nb += (b[i] * b[i]).toDouble()
            }
            val denom = sqrt(na) * sqrt(nb)
            if (denom <= 1e-6) return 0f
            return abs((dot / denom).toFloat()).coerceIn(0f, 1f).let {
                if (dot < 0.0) 0f else it
            }
        }

        fun toBytes(vec: FloatArray): ByteArray {
            val buf = ByteBuffer.allocate(vec.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            for (v in vec) buf.putFloat(v)
            return buf.array()
        }

        fun fromBytes(bytes: ByteArray?): FloatArray {
            if (bytes == null || bytes.size < 4 || bytes.size % 4 != 0) return FloatArray(0)
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            return FloatArray(bytes.size / 4) { buf.float }
        }
    }
}
