package com.zerotwodev.recall.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * The only way the UI talks to memory data.
 * Backed by Room on Android and iOS. A sync source can be added
 * behind this interface later without touching any screen.
 */
interface MemoryRepository {
    fun observeRecent(limit: Int): Flow<List<Memory>>
    fun observeTimeline(query: String): Flow<List<Memory>>

    /** Memories from earlier years that happened on today's month and day. Hidden ones are excluded. */
    fun observeOnThisDay(): Flow<List<Memory>>

    fun observeMemory(id: String): Flow<Memory?>

    /** Saves a new memory and returns its id. */
    suspend fun create(draft: MemoryDraft): String

    /** Saves a photo memory and all its media records together, or none of them. */
    suspend fun createPhotos(draft: MemoryDraft, fileNames: List<String>): String

    fun observeDetails(id: String): Flow<MemoryDetails?>

    /** Everyone added so far, for suggestions. */
    fun observePeople(): Flow<List<Person>>

    suspend fun setTitle(id: String, title: String)
    suspend fun setBody(id: String, body: String)

    /** A voice note's words live in both body and transcript. */
    suspend fun setVoiceText(id: String, text: String)
    suspend fun setMood(id: String, mood: Mood?)

    /** Blank clears it. */
    suspend fun setLesson(id: String, lesson: String)
    suspend fun addPhotos(id: String, fileNames: List<String>)

    /** Reuses an existing person with the same name, ignoring case. */
    suspend fun addPerson(id: String, name: String)

    /** Removes the person from this memory only. */
    suspend fun removePerson(id: String, personId: String)

    /** Adds a "Looking back" thought to a memory. */
    suspend fun addReflection(id: String, text: String)

    /** One place per memory. Null clears it. */
    suspend fun setPlace(id: String, name: String?)
    suspend fun update(memory: Memory)
    suspend fun setHidden(id: String, hidden: Boolean)

    /** Soft delete: the record stays with deletedAt set, so the delete can sync later. */
    suspend fun delete(id: String)
}

/** Colour theme from the Appearance screen. Each has a light and a dark version. */
enum class AppTheme { WARM, FRESH }

/** Light/dark choice from the Appearance screen. SYSTEM follows the device setting. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class UserSettings(
    val reminderEnabled: Boolean = true,
    /** Minutes after midnight, local time. Default 21:30. */
    val reminderMinuteOfDay: Int = 21 * 60 + 30,
    val appLockEnabled: Boolean = false,
    val onboardingDone: Boolean = false,
    val theme: AppTheme = AppTheme.WARM,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val lockAfter: LockAfter = LockAfter.PHONE_LOCK,
    /** Off until the person turns it on, since it may mean a large one-time download. */
    val suggestionsEnabled: Boolean = false,
)

/** When app lock asks again after you leave Recall. [awayMs] is null for "when the phone locks". */
enum class LockAfter(val label: String, val awayMs: Long?) {
    IMMEDIATELY("Immediately", 0),
    ONE_MINUTE("After 1 minute", 60_000),
    FIVE_MINUTES("After 5 minutes", 300_000),
    PHONE_LOCK("When phone locks", null),
}

interface SettingsRepository {
    /** A StateFlow so the first frame already uses the saved theme (no flash of the default). */
    val settings: StateFlow<UserSettings>
    suspend fun setReminderEnabled(enabled: Boolean)
    suspend fun setReminderMinuteOfDay(minuteOfDay: Int)
    suspend fun setAppLockEnabled(enabled: Boolean)
    suspend fun setLockAfter(lockAfter: LockAfter)
    suspend fun setSuggestionsEnabled(enabled: Boolean)
    suspend fun setOnboardingDone()
    suspend fun setTheme(theme: AppTheme)
    suspend fun setThemeMode(mode: ThemeMode)
}
