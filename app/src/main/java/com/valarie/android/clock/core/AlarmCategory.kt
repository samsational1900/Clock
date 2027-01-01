package com.valarie.android.clock.core

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.min

/**
 * Semantic category for an alarm label, used to choose an expressive animated icon.
 *
 * Runtime resolution uses the configured offline model through [AlarmCategoryResolver].
 * [classifyAlarm] remains available as a deterministic utility but is not part of that pipeline.
 */
enum class AlarmCategory {
    FITNESS,
    FLIGHT,
    WORK,
    SLEEP,
    MEDICATION,
    MORNING,
    STUDY,
    FOOD,
    COMMUTE,
    CHORES,
    DEFAULT;

    companion object {
        /**
         * Safely parses free-form model output into an [AlarmCategory].
         * Strips surrounding whitespace/punctuation and falls back to [DEFAULT] on unknown text.
         */
        fun fromNameOrDefault(raw: String): AlarmCategory {
            val cleaned = raw.trim().uppercase(Locale.ROOT)
            if (cleaned.isEmpty()) return DEFAULT
            entries.firstOrNull { it.name == cleaned }?.let { return it }
            val tokens = cleaned.split(Regex("[^A-Z]+")).filter { it.isNotEmpty() }
            for (token in tokens) {
                entries.firstOrNull { it.name == token }?.let { return it }
            }
            return DEFAULT
        }
    }
}

/**
 * Asynchronous on-device category classifier.
 *
 * Returns `null` when the backend is unavailable or failed transiently so callers do not cache a
 * temporary miss.
 */
interface AlarmCategoryFallback {
    suspend fun classify(label: String): AlarmCategory?
}

/**
 * Coordinates instant Tier 1 classification with an optional cached Tier 2 fallback.
 */
class AlarmCategoryResolver(
    private val fallback: AlarmCategoryFallback? = null,
    private val maxCacheEntries: Int = 256,
) {
    private val cache = ConcurrentHashMap<String, AlarmCategory>()

    /**
     * Returns a previously model-classified value without suspending, or [AlarmCategory.DEFAULT].
     */
    fun classifyInstant(label: String): AlarmCategory {
        val key = normalizeLabelKey(label)
        if (key.isEmpty()) return AlarmCategory.DEFAULT
        return cache[key] ?: AlarmCategory.DEFAULT
    }

    /** Resolves [label] directly with the configured on-device model, without keyword matching. */
    suspend fun resolveModelFirst(label: String): AlarmCategory {
        val key = normalizeLabelKey(label)
        if (key.isEmpty()) return AlarmCategory.DEFAULT
        cache[key]?.let { return it }

        val backend = fallback ?: return AlarmCategory.DEFAULT
        val resolved = backend.classify(label.trim()) ?: return AlarmCategory.DEFAULT
        if (cache.size >= maxCacheEntries) cache.clear()
        cache[key] = resolved
        return resolved
    }

    /** The app's standard resolution path is the model-only path. */
    suspend fun resolve(label: String): AlarmCategory = resolveModelFirst(label)

    fun clearCache() {
        cache.clear()
    }
}

/** Canonical cache/comparison key for an alarm label. */
internal fun normalizeLabelKey(label: String): String =
    label.lowercase(Locale.ROOT)
        .replace(NON_WORD_REGEX, " ")
        .trim()
        .replace(MULTI_SPACE_REGEX, " ")

private val NON_WORD_REGEX = Regex("[^a-z0-9']+")
private val MULTI_SPACE_REGEX = Regex("\\s+")

private data class CategoryLexicon(
    val category: AlarmCategory,
    val phrases: Set<String>,
    val keywords: Set<String>,
)

/**
 * Ordered from most specific activity to most generic time-of-day cue so compound labels like
 * "Morning run" or "Morning standup" classify as FITNESS / WORK instead of MORNING.
 */
private val LEXICONS: List<CategoryLexicon> = listOf(
    CategoryLexicon(
        category = AlarmCategory.FLIGHT,
        phrases = setOf(
            "check in", "bag drop", "catch flight", "board plane", "airport pickup",
            "airport drop", "airport shuttle", "flight check", "flight departure",
            "flight boarding",
        ),
        keywords = setOf(
            "flight", "flights", "airport", "plane", "airplane", "boarding", "board",
            "depart", "departure", "takeoff", "terminal", "gate", "checkin", "layover",
            "passport", "luggage", "suitcase", "airline", "aviation", "jet", "fly",
            "travel", "trip", "flighttime",
        ),
    ),
    CategoryLexicon(
        category = AlarmCategory.MEDICATION,
        phrases = setOf(
            "take pills", "take meds", "take medicine", "take vitamins", "blood pressure",
            "eye drops", "ear drops", "doctor appointment", "dentist appointment",
            "check up", "checkup", "medical appointment", "take tablet", "take dose",
            "refill prescription", "blood sugar",
        ),
        keywords = setOf(
            "medication", "medications", "medicine", "medicines", "meds", "med",
            "pill", "pills", "tablet", "tablets", "capsule", "vitamin", "vitamins",
            "supplement", "supplements", "dose", "dosage", "insulin", "inhaler",
            "prescription", "rx", "antibiotic", "antibiotics", "painkiller", "syrup",
            "drops", "doctor", "dentist", "clinic", "hospital", "pharmacy", "checkup",
            "therapy", "physio", "vaccine", "injection", "panadol", "paracetamol",
            "ibuprofen", "aspirin", "allergy", "omega", "creatine", "probiotic",
        ),
    ),
    CategoryLexicon(
        category = AlarmCategory.FITNESS,
        phrases = setOf(
            "leg day", "push day", "pull day", "chest day", "arm day", "back day",
            "upper body", "lower body", "full body", "work out", "warm up", "cool down",
            "spin class", "yoga class", "pilates class", "gym session", "morning run",
            "evening run", "morning walk", "push ups", "pushups", "sit ups", "pull ups",
            "jump rope", "home workout", "strength training",
        ),
        keywords = setOf(
            "gym", "workout", "workouts", "lift", "lifting", "weights", "weightlift",
            "weightlifting", "dumbbell", "barbell", "cardio", "run", "running", "jog",
            "jogging", "sprint", "marathon", "treadmill", "yoga", "pilates", "zumba",
            "swim", "swimming", "pool", "bike", "biking", "cycle", "cycling", "spin",
            "hiit", "crossfit", "calisthenics", "stretch", "stretching", "mobility",
            "exercise", "training", "fitness", "fit", "walk", "walking", "hike", "hiking",
            "steps", "football", "soccer", "basketball", "tennis", "badminton", "boxing",
            "sparring", "squash", "rowing", "squats", "deadlift", "bench", "plank",
            "abs", "core", "gains", "warmup", "cooldown", "sport", "sports",
        ),
    ),
    CategoryLexicon(
        category = AlarmCategory.COMMUTE,
        phrases = setOf(
            "school run", "bus stop", "train station", "catch bus", "catch train",
            "leave house", "leave home", "head out", "pick up kids", "drop off kids",
            "car pool", "beat traffic", "order ride", "book ride", "uber pickup",
        ),
        keywords = setOf(
            "commute", "commuting", "traffic", "drive", "driving", "car", "carpool",
            "bus", "train", "metro", "subway", "tram", "rail", "ferry", "uber", "bolt",
            "lyft", "taxi", "cab", "shuttle", "ride", "station", "pickup", "dropoff",
            "fuel", "petrol", "gas", "mechanic", "brt", "keke", "danfo", "okada",
            "transit", "leave",
        ),
    ),
    CategoryLexicon(
        category = AlarmCategory.WORK,
        phrases = setOf(
            "team sync", "daily standup", "client call", "work call", "team call",
            "zoom call", "sync call", "sales call", "status call", "design review",
            "code review", "sprint planning", "clock in", "clock out", "office hours",
            "deep work", "focus block", "all hands", "1 on 1", "one on one",
            "submit report", "send email", "check emails", "start shift", "end shift",
        ),
        keywords = setOf(
            "work", "working", "office", "standup", "scrum", "meeting", "meetings",
            "sync", "shift", "deadline", "deadlines", "deploy", "deployment", "release",
            "zoom", "teams", "slack", "presentation", "demo", "pitch", "client",
            "clients", "interview", "interviews", "report", "reports", "email", "emails",
            "inbox", "proposal", "invoice", "billing", "payroll", "sprint", "retro",
            "kanban", "briefing", "conference", "webinar", "workshop", "boss", "manager",
            "colleague", "desk", "overtime", "workday", "hustle", "deliverable", "ticket",
            "jira", "review", "hiring", "onboarding", "duty",
        ),
    ),
    CategoryLexicon(
        category = AlarmCategory.STUDY,
        phrases = setOf(
            "study group", "study session", "exam prep", "test prep", "flash cards",
            "read book", "do homework", "practice test", "mock exam", "online class",
            "night class", "morning class", "study time", "coding practice", "bible study",
            "language practice",
        ),
        keywords = setOf(
            "study", "studying", "exam", "exams", "test", "quiz", "midterm", "finals",
            "class", "classes", "lecture", "lectures", "seminar", "tutorial", "tutor",
            "revision", "revise", "homework", "assignment", "assignments", "coursework",
            "essay", "paper", "thesis", "dissertation", "research", "reading", "read",
            "book", "books", "chapter", "flashcards", "anki", "notes", "library",
            "school", "college", "university", "campus", "course", "lesson", "lessons",
            "practice", "learn", "learning", "coding", "duolingo", "spanish", "french",
            "math", "maths", "physics", "chemistry", "biology", "history", "scholarship",
        ),
    ),
    CategoryLexicon(
        category = AlarmCategory.FOOD,
        phrases = setOf(
            "meal prep", "make breakfast", "make lunch", "make dinner", "cook dinner",
            "cook lunch", "cook food", "drink water", "take lunch", "lunch break",
            "dinner reservation", "bake bread", "brew coffee", "make tea", "make coffee",
            "take out oven", "turn off stove", "turn off gas", "turn off oven",
        ),
        keywords = setOf(
            "food", "cook", "cooking", "bake", "baking", "oven", "stove", "roast",
            "grill", "fry", "boil", "breakfast", "brunch", "lunch", "dinner", "supper",
            "meal", "meals", "snack", "snacks", "eat", "eating", "hungry", "coffee",
            "espresso", "latte", "tea", "chai", "smoothie", "shake", "protein", "water",
            "hydrate", "hydration", "kitchen", "recipe", "jollof", "rice",
            "beans", "soup", "stew", "bread", "pasta", "pizza", "chicken", "meat",
            "fasting", "iftar", "suhoor", "suhur", "sahur", "break fast",
        ),
    ),
    CategoryLexicon(
        category = AlarmCategory.CHORES,
        phrases = setOf(
            "take out trash", "take out bin", "take out rubbish", "wash dishes",
            "do dishes", "do laundry", "fold clothes", "fold laundry", "hang clothes",
            "hang laundry", "clean room", "clean house", "clean kitchen", "water plants",
            "feed dog", "feed cat", "feed pet", "feed pets", "buy groceries",
            "grocery shopping", "wash car", "change sheets", "pay bills", "pay rent",
            "buy gas", "buy fuel", "fetch water", "pump water", "turn off generator",
            "turn on generator", "switch off gen",
        ),
        keywords = setOf(
            "chores", "chore", "laundry", "clothes", "wash", "washing", "dishes",
            "dishwasher", "clean", "cleaning", "tidy", "declutter", "vacuum", "hoover",
            "sweep", "sweeping", "mop", "mopping", "dust", "wipe", "scrub", "trash",
            "garbage", "rubbish", "bin", "bins", "recycling", "grocery", "groceries",
            "supermarket", "market", "shopping", "shop", "errand", "errands", "iron",
            "ironing", "plants", "garden", "lawn", "mow", "rent", "bills", "bank",
            "post", "parcel", "delivery", "package", "repair", "fix", "plumber",
            "electrician", "maintenance", "generator", "inverter", "nepa", "phcn",
            "battery", "charge", "trashday",
        ),
    ),
    CategoryLexicon(
        category = AlarmCategory.SLEEP,
        phrases = setOf(
            "power nap", "quick nap", "go to bed", "time for bed", "lights out",
            "wind down", "sleep mode", "get ready for bed", "bed time", "night routine",
            "evening routine", "no screens", "screens off", "stop scrolling",
        ),
        keywords = setOf(
            "sleep", "sleeping", "bed", "bedtime", "nap", "napping", "snooze", "siesta",
            "rest", "resting", "doze", "slumber", "pillow", "pajamas", "pyjamas",
            "lullaby", "nighttime", "night", "midnight", "goodnight", "relax", "unwind",
            "calm", "breathe", "breathing", "shutdown", "dream", "dreams",
        ),
    ),
    CategoryLexicon(
        category = AlarmCategory.MORNING,
        phrases = setOf(
            "wake up", "get up", "get ready", "good morning", "rise and shine",
            "morning routine", "brush teeth", "wash face", "skin care", "take shower",
            "make bed", "early start", "start day", "morning prayer", "quiet time",
        ),
        keywords = setOf(
            "morning", "wake", "wakeup", "awake", "sunrise", "dawn", "early", "routine",
            "shower", "bath", "skincare", "brush", "teeth", "shave", "dress", "ready",
            "fresh", "prayer", "prayers", "pray", "fajr", "devotion", "devotional",
            "meditate", "meditation", "mindfulness", "journal", "journaling", "gratitude",
            "sunlight", "alarm", "daybreak",
        ),
    ),
)

private val FUZZY_CANDIDATES: List<Pair<String, AlarmCategory>> = buildList {
    for (lexicon in LEXICONS) {
        for (keyword in lexicon.keywords) {
            if (keyword.length >= 4) {
                add(keyword to lexicon.category)
            }
        }
    }
}

/**
 * Tier 1 classifier: instant, offline, deterministic keyword + phrase + light fuzzy matching.
 *
 * Returns [AlarmCategory.DEFAULT] when [label] is blank or no curated phrase/keyword matches.
 */
fun classifyAlarm(label: String): AlarmCategory {
    val normalized = normalizeLabelKey(label)
    if (normalized.isEmpty()) return AlarmCategory.DEFAULT

    val padded = " $normalized "
    // 1. Multi-word phrase check first so compound labels pick the specific action category.
    for (lexicon in LEXICONS) {
        for (phrase in lexicon.phrases) {
            if (padded.contains(" $phrase ")) {
                return lexicon.category
            }
        }
    }

    val tokens = normalized.split(' ').filter { it.isNotEmpty() }

    // 2. Exact keyword match (also checks collapsed repeated letters, e.g. "gyym" -> "gym",
    //    and light English stemming, e.g. "studying" -> "study", "flights" -> "flight").
    for (lexicon in LEXICONS) {
        for (token in tokens) {
            if (token in lexicon.keywords) return lexicon.category
            val collapsed = collapseRepeatedLetters(token)
            if (collapsed != token && collapsed in lexicon.keywords) return lexicon.category
            val stem = stemToken(token)
            if (stem != token && stem in lexicon.keywords) return lexicon.category
            val stemCollapsed = collapseRepeatedLetters(stem)
            if (stemCollapsed != stem && stemCollapsed in lexicon.keywords) return lexicon.category
        }
    }

    // Also try checking the global exact index? Already covered above while preserving priority.
    // 3. Light fuzzy match using optimal string alignment (Damerau-Levenshtein) for typo tolerance
    //    like "fligt", "wrokout", "medcine", "airprot".
    var bestCategory = AlarmCategory.DEFAULT
    var bestDistance = Int.MAX_VALUE
    var bestLength = 0
    for (token in tokens) {
        if (token.length < 4) continue
        val maxDist = if (token.length >= 6) 2 else 1
        for ((keyword, category) in FUZZY_CANDIDATES) {
            if (abs(token.length - keyword.length) > maxDist) continue
            val dist = optimalStringAlignmentDistance(token, keyword, maxDist)
            if (dist <= maxDist) {
                val better = dist < bestDistance ||
                    (dist == bestDistance && keyword.length > bestLength)
                if (better) {
                    bestDistance = dist
                    bestLength = keyword.length
                    bestCategory = category
                    if (dist == 1 && token.length <= 5) {
                        // Fast path for a single-edit hit on a short word when exact lookup missed.
                        return category
                    }
                }
            }
        }
    }
    return bestCategory
}

private fun collapseRepeatedLetters(token: String): String {
    if (token.length < 2) return token
    val sb = StringBuilder(token.length)
    var prev = '\u0000'
    for (ch in token) {
        if (ch != prev) {
            sb.append(ch)
            prev = ch
        }
    }
    return sb.toString()
}

private fun stemToken(token: String): String {
    if (token.length <= 3) return token
    return when {
        token.endsWith("ies") && token.length > 4 -> token.dropLast(3) + "y"
        token.endsWith("ing") && token.length > 5 -> {
            val base = token.dropLast(3)
            if (base.length >= 3 && base[base.length - 1] == base[base.length - 2]) {
                base.dropLast(1)
            } else {
                base
            }
        }
        token.endsWith("ed") && token.length > 4 -> {
            val base = token.dropLast(2)
            if (base.length >= 3 && base[base.length - 1] == base[base.length - 2]) {
                base.dropLast(1)
            } else {
                base
            }
        }
        token.endsWith("es") && token.length > 4 -> token.dropLast(2)
        token.endsWith("s") && !token.endsWith("ss") && token.length > 3 -> token.dropLast(1)
        else -> token
    }
}

/**
 * Bounded optimal string alignment (restricted Damerau-Levenshtein) distance.
 * Returns `maxDist + 1` early if every entry in a row exceeds [maxDist].
 */
internal fun optimalStringAlignmentDistance(a: String, b: String, maxDist: Int): Int {
    val n = a.length
    val m = b.length
    if (abs(n - m) > maxDist) return maxDist + 1
    if (a == b) return 0

    var prevPrev = IntArray(m + 1)
    var prev = IntArray(m + 1) { it }
    var curr = IntArray(m + 1)

    for (i in 1..n) {
        curr[0] = i
        var rowMin = curr[0]
        val ca = a[i - 1]
        for (j in 1..m) {
            val cost = if (ca == b[j - 1]) 0 else 1
            var value = min(
                min(prev[j] + 1, curr[j - 1] + 1),
                prev[j - 1] + cost,
            )
            if (i > 1 && j > 1 && ca == b[j - 2] && a[i - 2] == b[j - 1]) {
                value = min(value, prevPrev[j - 2] + 1)
            }
            curr[j] = value
            if (value < rowMin) rowMin = value
        }
        if (rowMin > maxDist) return maxDist + 1
        val tmp = prevPrev
        prevPrev = prev
        prev = curr
        curr = tmp
    }
    return prev[m]
}
