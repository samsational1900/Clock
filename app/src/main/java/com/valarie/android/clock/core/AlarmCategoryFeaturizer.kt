package com.valarie.android.clock.core

import kotlin.math.sqrt

/**
 * Deterministic text featurizer shared with the offline LiteRT alarm category model.
 *
 * Uses signed feature hashing (FNV-1a 32-bit) over normalized word unigrams, word bigrams,
 * and bounded character 3/4-grams, then L2-normalizes the resulting 1024-dim vector.
 * Matches the training script (`train_alarm_model.py`) bit-for-bit.
 */
object AlarmCategoryFeaturizer {
    const val NUM_FEATURES: Int = 1024

    /** Exact class index order expected by the bundled `alarm_classifier_v1.tflite` output tensor. */
    val MODEL_CATEGORIES: List<AlarmCategory> = listOf(
        AlarmCategory.FITNESS,
        AlarmCategory.FLIGHT,
        AlarmCategory.WORK,
        AlarmCategory.SLEEP,
        AlarmCategory.MEDICATION,
        AlarmCategory.MORNING,
        AlarmCategory.STUDY,
        AlarmCategory.FOOD,
        AlarmCategory.COMMUTE,
        AlarmCategory.CHORES,
        AlarmCategory.DEFAULT,
    )

    fun fnv1a32(text: String): UInt {
        var h = 0x811C9DC5u
        val bytes = text.encodeToByteArray()
        for (b in bytes) {
            h = h xor (b.toInt() and 0xFF).toUInt()
            h *= 0x01000193u
        }
        return h
    }

    fun featurize(label: String, out: FloatArray = FloatArray(NUM_FEATURES)): FloatArray {
        out.fill(0f)
        val norm = normalizeLabelKey(label)
        if (norm.isEmpty()) return out

        val tokens = norm.split(' ').filter { it.isNotEmpty() }
        for (tok in tokens) {
            addSignedHash(out, "w:$tok", 2.0f)
            val padded = "<$tok>"
            for (n in 3..4) {
                if (padded.length >= n) {
                    for (i in 0..(padded.length - n)) {
                        addSignedHash(out, "c:${padded.substring(i, i + n)}", 0.65f)
                    }
                }
            }
        }
        for (i in 0 until (tokens.size - 1)) {
            addSignedHash(out, "b:${tokens[i]}_${tokens[i + 1]}", 1.4f)
        }

        var sumSq = 0.0
        for (v in out) {
            sumSq += v.toDouble() * v.toDouble()
        }
        val l2 = sqrt(sumSq).toFloat()
        if (l2 > 1e-8f) {
            val inv = 1f / l2
            for (i in out.indices) {
                out[i] *= inv
            }
        }
        return out
    }

    private fun addSignedHash(vec: FloatArray, key: String, weight: Float) {
        val h = fnv1a32(key)
        val idx = (h % NUM_FEATURES.toUInt()).toInt()
        val sign = if ((h and 0x80000000u) == 0u) 1f else -1f
        vec[idx] += sign * weight
    }
}
