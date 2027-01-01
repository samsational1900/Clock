package com.valarie.android.clock.core

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class AlarmCategoryTest {

    @Test
    fun tier1MatchesCommonExactKeywords() {
        assertEquals(AlarmCategory.FITNESS, classifyAlarm("Gym"))
        assertEquals(AlarmCategory.FITNESS, classifyAlarm("Workout"))
        assertEquals(AlarmCategory.FITNESS, classifyAlarm("Yoga"))
        assertEquals(AlarmCategory.FLIGHT, classifyAlarm("Flight to Abuja"))
        assertEquals(AlarmCategory.FLIGHT, classifyAlarm("Airport pickup"))
        assertEquals(AlarmCategory.WORK, classifyAlarm("Standup"))
        assertEquals(AlarmCategory.WORK, classifyAlarm("Office meeting"))
        assertEquals(AlarmCategory.MEDICATION, classifyAlarm("Take vitamins"))
        assertEquals(AlarmCategory.MEDICATION, classifyAlarm("Blood pressure pills"))
        assertEquals(AlarmCategory.SLEEP, classifyAlarm("Power nap"))
        assertEquals(AlarmCategory.SLEEP, classifyAlarm("Bedtime"))
        assertEquals(AlarmCategory.MORNING, classifyAlarm("Wake up"))
        assertEquals(AlarmCategory.MORNING, classifyAlarm("Morning routine"))
        assertEquals(AlarmCategory.STUDY, classifyAlarm("Exam revision"))
        assertEquals(AlarmCategory.STUDY, classifyAlarm("Calculus lecture"))
        assertEquals(AlarmCategory.FOOD, classifyAlarm("Meal prep"))
        assertEquals(AlarmCategory.FOOD, classifyAlarm("Jollof lunch"))
        assertEquals(AlarmCategory.COMMUTE, classifyAlarm("Catch bus"))
        assertEquals(AlarmCategory.COMMUTE, classifyAlarm("Order Bolt"))
        assertEquals(AlarmCategory.CHORES, classifyAlarm("Do laundry"))
        assertEquals(AlarmCategory.CHORES, classifyAlarm("Groceries"))
    }

    @Test
    fun tier1PrefersSpecificActionOverGenericMorning() {
        assertEquals(AlarmCategory.FITNESS, classifyAlarm("Morning run"))
        assertEquals(AlarmCategory.WORK, classifyAlarm("Morning standup"))
        assertEquals(AlarmCategory.FLIGHT, classifyAlarm("Morning flight"))
        assertEquals(AlarmCategory.MEDICATION, classifyAlarm("Morning meds"))
        assertEquals(AlarmCategory.COMMUTE, classifyAlarm("School run"))
        assertEquals(AlarmCategory.CHORES, classifyAlarm("Buy groceries"))
        assertEquals(AlarmCategory.MORNING, classifyAlarm("Morning prayer"))
    }

    @Test
    fun tier1HandlesTyposStemmingAndRepeatedLetters() {
        assertEquals(AlarmCategory.FLIGHT, classifyAlarm("fligt to lagos"))
        assertEquals(AlarmCategory.FLIGHT, classifyAlarm("airprot"))
        assertEquals(AlarmCategory.FITNESS, classifyAlarm("gyym"))
        assertEquals(AlarmCategory.FITNESS, classifyAlarm("wrokout"))
        assertEquals(AlarmCategory.FITNESS, classifyAlarm("running"))
        assertEquals(AlarmCategory.MEDICATION, classifyAlarm("medcine"))
        assertEquals(AlarmCategory.STUDY, classifyAlarm("studyng"))
        assertEquals(AlarmCategory.FOOD, classifyAlarm("brekfast"))
        assertEquals(AlarmCategory.CHORES, classifyAlarm("laudnry"))
        assertEquals(AlarmCategory.FLIGHT, classifyAlarm("flights"))
    }

    @Test
    fun tier1ReturnsDefaultForBlankOrUnknownLabels() {
        assertEquals(AlarmCategory.DEFAULT, classifyAlarm(""))
        assertEquals(AlarmCategory.DEFAULT, classifyAlarm("   "))
        assertEquals(AlarmCategory.DEFAULT, classifyAlarm("Check on Lola"))
        assertEquals(AlarmCategory.DEFAULT, classifyAlarm("Call Mom"))
        assertEquals(AlarmCategory.DEFAULT, classifyAlarm("12345"))
    }

    @Test
    fun fromNameOrDefaultParsesModelOutputsSafely() {
        assertEquals(AlarmCategory.FLIGHT, AlarmCategory.fromNameOrDefault("FLIGHT"))
        assertEquals(AlarmCategory.FITNESS, AlarmCategory.fromNameOrDefault("  fitness.\n"))
        assertEquals(AlarmCategory.MEDICATION, AlarmCategory.fromNameOrDefault("Category: MEDICATION"))
        assertEquals(AlarmCategory.DEFAULT, AlarmCategory.fromNameOrDefault("UNKNOWN_THING"))
        assertEquals(AlarmCategory.DEFAULT, AlarmCategory.fromNameOrDefault(""))
    }

    @Test
    fun resolverSkipsTier2WhenTier1MatchesOrLabelIsBlank() = runBlocking {
        var calls = 0
        val fake = object : AlarmCategoryFallback {
            override suspend fun classify(label: String): AlarmCategory? {
                calls++
                return AlarmCategory.WORK
            }
        }
        val resolver = AlarmCategoryResolver(fallback = fake)

        assertEquals(AlarmCategory.FITNESS, resolver.resolve("Gym"))
        assertEquals(AlarmCategory.FLIGHT, resolver.resolve("Flight to Abuja"))
        assertEquals(AlarmCategory.DEFAULT, resolver.resolve("   "))
        assertEquals(0, calls)
    }

    @Test
    fun resolverCallsTier2OnDefaultAndCachesResult() = runBlocking {
        var calls = 0
        val fake = object : AlarmCategoryFallback {
            override suspend fun classify(label: String): AlarmCategory? {
                calls++
                return AlarmCategory.MEDICATION
            }
        }
        val resolver = AlarmCategoryResolver(fallback = fake)

        assertEquals(AlarmCategory.DEFAULT, resolver.classifyInstant("See Dr. Ada"))
        assertEquals(AlarmCategory.MEDICATION, resolver.resolve("See Dr. Ada"))
        assertEquals(1, calls)
        // Normalized cache hit (different casing and trailing punctuation).
        assertEquals(AlarmCategory.MEDICATION, resolver.resolve("  see dr. ada  "))
        assertEquals(1, calls)
        // Instant lookup now returns the cached Tier 2 answer synchronously.
        assertEquals(AlarmCategory.MEDICATION, resolver.classifyInstant("SEE DR ADA"))
    }

    @Test
    fun resolverDoesNotCacheTransientNullFromTier2() = runBlocking {
        var calls = 0
        val responses = ArrayDeque<AlarmCategory?>(listOf(null, AlarmCategory.COMMUTE))
        val fake = object : AlarmCategoryFallback {
            override suspend fun classify(label: String): AlarmCategory? {
                calls++
                return responses.removeFirstOrNull()
            }
        }
        val resolver = AlarmCategoryResolver(fallback = fake)

        assertEquals(AlarmCategory.DEFAULT, resolver.resolve("Pick up Tunde"))
        assertEquals(1, calls)
        // Retries because previous Tier 2 call returned null (unavailable/transient error).
        assertEquals(AlarmCategory.COMMUTE, resolver.resolve("Pick up Tunde"))
        assertEquals(2, calls)
        // Subsequent call hits cache.
        assertEquals(AlarmCategory.COMMUTE, resolver.resolve("Pick up Tunde"))
        assertEquals(2, calls)
    }

    @Test
    fun featurizerHashesMatchPythonTrainingPipeline() {
        assertEquals(1831781073u, AlarmCategoryFeaturizer.fnv1a32("w:shuttle"))
        assertEquals(1716233196u, AlarmCategoryFeaturizer.fnv1a32("w:cardiologist"))
        assertEquals(3647899888u, AlarmCategoryFeaturizer.fnv1a32("c:<ga"))

        val vec = AlarmCategoryFeaturizer.featurize("see the cardiologist")
        assertEquals(AlarmCategoryFeaturizer.NUM_FEATURES, vec.size)
        val normSq = vec.fold(0.0) { acc, v -> acc + v * v }
        assertEquals(1.0, normSq, 1e-4)
    }
}
