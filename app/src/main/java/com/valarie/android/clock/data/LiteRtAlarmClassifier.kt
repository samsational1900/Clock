package com.valarie.android.clock.data

import android.content.Context
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.TensorBuffer
import com.valarie.android.clock.core.AlarmCategory
import com.valarie.android.clock.core.AlarmCategoryFallback
import com.valarie.android.clock.core.AlarmCategoryFeaturizer
import com.valarie.android.clock.core.AlarmCategoryResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Universal offline Tier 2 fallback classifier powered by LiteRT (`com.google.ai.edge.litert`).
 *
 * Runs the bundled 46 KB `alarm_classifier_v1.tflite` FlatBuffer on CPU via the modern
 * [CompiledModel] API. Unlike Gemini Nano, this works on 100% of Android devices offline
 * (no AICore, no Play Services, no network download required).
 */
class LiteRtAlarmClassifier(
    context: Context,
    private val minConfidence: Float = DEFAULT_MIN_CONFIDENCE,
) : AlarmCategoryFallback {

    private val appContext: Context = context.applicationContext
    private val mutex = Mutex()

    @Volatile
    private var compiledModel: CompiledModel? = null
    private var inputBuffers: List<TensorBuffer>? = null
    private var outputBuffers: List<TensorBuffer>? = null
    private val featureBuffer = FloatArray(AlarmCategoryFeaturizer.NUM_FEATURES)

    @Volatile
    private var loadFailed = false

    override suspend fun classify(label: String): AlarmCategory? {
        if (loadFailed || label.isBlank()) return null

        return withContext(Dispatchers.Default) {
            mutex.withLock {
                if (loadFailed) return@withLock null
                try {
                    val model = compiledModel ?: initModel()
                    val inputs = inputBuffers ?: return@withLock null
                    val outputs = outputBuffers ?: return@withLock null

                    AlarmCategoryFeaturizer.featurize(label, featureBuffer)
                    inputs[0].writeFloat(featureBuffer)
                    model.run(inputs, outputs)
                    val probs = outputs[0].readFloat()

                    val categories = AlarmCategoryFeaturizer.MODEL_CATEGORIES
                    if (probs.size < categories.size) return@withLock null

                    var bestIdx = categories.lastIndex
                    var bestProb = -1f
                    for (i in categories.indices) {
                        val p = probs[i]
                        if (p > bestProb) {
                            bestProb = p
                            bestIdx = i
                        }
                    }

                    if (bestProb >= minConfidence) categories[bestIdx] else AlarmCategory.DEFAULT
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    loadFailed = true
                    null
                }
            }
        }
    }

    private fun initModel(): CompiledModel {
        val modelFile = AlarmClassifierModelData.ensureModelFile(appContext.filesDir)
        val model = CompiledModel.create(
            modelFile.absolutePath,
            CompiledModel.Options(Accelerator.CPU),
        )
        compiledModel = model
        inputBuffers = model.createInputBuffers()
        outputBuffers = model.createOutputBuffers()
        return model
    }

    fun close() {
        try {
            inputBuffers?.forEach { it.close() }
            outputBuffers?.forEach { it.close() }
            compiledModel?.close()
        } catch (_: Throwable) {
        } finally {
            inputBuffers = null
            outputBuffers = null
            compiledModel = null
        }
    }

    private companion object {
        const val DEFAULT_MIN_CONFIDENCE = 0.35f
    }
}

/**
 * Shared app-wide resolver combining:
 * 1. **Tier 1**: instant deterministic keyword/phrase/fuzzy matcher
 * 2. **Tier 2**: bundled 46 KB LiteRT `.tflite` model (universal offline fallback for all phones)
 */
object AlarmCategoryPipeline {
    @Volatile
    private var initializedResolver: AlarmCategoryResolver? = null

    fun ensureInitialized(context: Context): AlarmCategoryResolver {
        initializedResolver?.let { return it }
        synchronized(this) {
            initializedResolver?.let { return it }
            val created = AlarmCategoryResolver(
                fallback = LiteRtAlarmClassifier(context.applicationContext),
            )
            initializedResolver = created
            return created
        }
    }

    fun resolver(context: Context): AlarmCategoryResolver = ensureInitialized(context)
}
