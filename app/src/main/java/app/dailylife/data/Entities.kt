package app.dailylife.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Dates are stored as ISO strings (they sort correctly); blocks and steps as JSON text. */

@Entity(tableName = "template_blocks", primaryKeys = ["template", "position"])
data class TemplateBlockEntity(val template: String, val position: Int, val blockJson: String)

@Entity(tableName = "override_blocks", primaryKeys = ["date", "position"])
data class OverrideBlockEntity(val date: String, val position: Int, val blockJson: String)

/** Marks a date as overridden, so an override with no blocks differs from no override at all. */
@Entity(tableName = "override_days")
data class OverrideDayEntity(@PrimaryKey val date: String)

@Entity(tableName = "done_blocks", primaryKeys = ["date", "blockId"])
data class DoneBlockEntity(val date: String, val blockId: String)

@Entity(tableName = "prayer_marks", primaryKeys = ["date", "slot"])
data class PrayerMarkEntity(val date: String, val slot: String, val onTime: Boolean)

@Entity(tableName = "limit_records")
data class LimitRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val blockId: String,
    val startedAt: String,
    val plannedMinutes: Int,
    val usedMinutes: Int,
    val overtimeMinutes: Int,
)

@Entity(tableName = "reading_entries")
data class ReadingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val bookId: String,
    val pages: Int,
    val minutes: Int,
)

/** One challenge per day: the unique index on [date] makes a second save replace the first. */
@Entity(tableName = "challenges", indices = [Index(value = ["date"], unique = true)])
data class ChallengeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val ideaId: String?,
    val skillStepId: String?,
    val text: String,
    val done: Boolean,
    val note: String,
)

@Entity(tableName = "practice_entries")
data class PracticeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val skillId: String,
    val stepId: String?,
    val minutes: Int,
    val note: String,
)

@Entity(tableName = "lock_off_events")
data class LockOffEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val atMillis: Long)

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey val id: String,
    val title: String,
    val totalPages: Int?,
    val currentPage: Int,
    val isCurrent: Boolean,
)

@Entity(tableName = "skills")
data class SkillEntity(@PrimaryKey val id: String, val name: String, val stepsJson: String)
