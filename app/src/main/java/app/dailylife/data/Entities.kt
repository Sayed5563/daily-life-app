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

/** A started programme. [snapshotJson] is the programme as it was at start; later library updates never touch it. */
@Entity(tableName = "programme_runs")
data class ProgrammeRunEntity(
    @PrimaryKey val id: String,
    val programmeId: String,
    val level: String,
    val startDate: Long,
    val reminderMinutes: Int?,
    val state: String,
    val stoppedDay: Int?,
    val finishSeen: Boolean,
    val snapshotJson: String,
    val createdAt: Long,
)

@Entity(
    tableName = "programme_days",
    primaryKeys = ["runId", "day"],
    indices = [Index(value = ["runId"])],
)
data class ProgrammeDayEntity(
    val runId: String,
    val day: Int,
    val date: Long,
    val done: Boolean,
    val note: String?,
    val photo: String?,
)

/** Learn progress. Dates are epoch days. */
@Entity(tableName = "learn_lessons", primaryKeys = ["pathId", "lessonId"])
data class LearnLessonEntity(
    val pathId: String,
    val lessonId: String,
    val firstDoneDate: Long,
    val bestScore: Int,
    val lastDoneDate: Long,
)

@Entity(tableName = "learn_reviews")
data class LearnReviewEntity(
    @PrimaryKey val questionId: String,
    val pathId: String,
    val lessonId: String,
    val dueDate: Long,
    val step: Int,
)

/** A day on which something was learned (feeds the streak). */
@Entity(tableName = "learn_days")
data class LearnDayEntity(@PrimaryKey val date: Long)

@Entity(tableName = "learn_paths_done")
data class LearnPathDoneEntity(@PrimaryKey val pathId: String, val date: Long)

/** A meal plan the user added from a file, from the day it counts. [id] comes from its content; [json] is the plan itself. */
@Entity(tableName = "meal_plans")
data class MealPlanEntity(@PrimaryKey val addedAt: Long, val id: String, val fromDate: Long, val json: String)

/** What was chosen, eaten and followed on one day, as places in the plan [planId]. [date] is an epoch day. */
@Entity(tableName = "meal_days")
data class MealDayEntity(@PrimaryKey val date: Long, val planId: String, val json: String, val changedAt: Long)

/** A run that is over, or a strength session. [day] is an epoch day, [at] when it ended. */
@Entity(tableName = "runs")
data class RunEntity(
    @PrimaryKey val id: String, val at: Long, val day: Long, val session: String, val kind: String, val week: Int, val runSeconds: Int,
    val totalSeconds: Int, val km: Double?, val effort: Int?, val note: String, val complete: Boolean,
)

/** The user's running plan and their choices, one [json] each. */
@Entity(tableName = "run_state")
data class RunStateEntity(@PrimaryKey val name: String, val json: String)
