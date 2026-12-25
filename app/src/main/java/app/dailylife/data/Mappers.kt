package app.dailylife.data

import app.dailylife.core.limit.TimeLimitSession
import app.dailylife.core.lock.ActiveUnlock
import app.dailylife.core.lock.LockState
import app.dailylife.core.lock.NightLockSettings
import app.dailylife.core.lock.WaitState
import app.dailylife.core.plan.Anchor
import app.dailylife.core.plan.Block
import app.dailylife.core.plan.BlockKind
import app.dailylife.core.plan.DayTemplate
import app.dailylife.core.plan.Goal
import app.dailylife.core.plan.PathPick
import app.dailylife.core.prayer.Coordinates
import app.dailylife.core.prayer.HighLatRule
import app.dailylife.core.prayer.PrayerSlot
import app.dailylife.core.programme.Level
import app.dailylife.core.settings.AppSettings
import app.dailylife.core.focus.FocusBlocks
import app.dailylife.core.focus.FocusPlan
import app.dailylife.core.settings.Feature
import app.dailylife.core.things.Thing
import app.dailylife.core.settings.Lang
import app.dailylife.core.settings.Place
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

internal val json = Json {
    encodeDefaults = true
    ignoreUnknownKeys = true
}

@Serializable
data class AnchorDto(val type: String, val time: String? = null, val slot: String? = null, val minutes: Int = 0)

@Serializable
data class BlockDto(
    val id: String,
    val kind: String,
    val customTitle: String? = null,
    val anchor: AnchorDto,
    val durationMinutes: Int,
    val timeLimitMinutes: Int? = null,
)

@Serializable
data class PlaceDto(
    val name: String, val latitude: Double, val longitude: Double, val zone: String, val names: Map<String, String> = emptyMap(),
)

@Serializable
data class NightLockSettingsDto(
    val bedtime: String,
    val wake: String,
    val lockedPackages: List<String>,
    val enabled: Boolean,
)

@Serializable
data class AppSettingsDto(
    val lang: String,
    val place: PlaceDto? = null,
    val nudges: Map<String, Int>,
    val reminderMinutes: Int,
    val highLat: String,
    val lock: NightLockSettingsDto,
    val week: Map<String, String>,
    val setupDone: Boolean,
    val goals: List<String> = emptyList(),
    val level: String? = null,
    val pathPick: PathPickDto? = null,
    val adhanName: String? = null,
    val adhanSlots: List<String> = emptyList(),
    val things: List<ThingDto> = emptyList(),
    val gamingMinutes: Int = 90,
    val gamingWaits: Boolean = true,
    val gamingClosed: Boolean = false,
    val gamingApps: List<String> = emptyList(),
    val hidden: List<String> = emptyList(),
)

@Serializable
data class ThingDto(val id: String, val name: String, val time: String? = null, val days: List<String>, val minutes: Int? = null, val focus: FocusPlanDto? = null)

@Serializable
data class FocusBlocksDto(val focus: Int, val pause: Int, val longPause: Int, val longEvery: Int)

@Serializable
data class FocusPlanDto(val limit: Boolean = false, val minutes: Int, val blocks: FocusBlocksDto? = null)

internal fun FocusPlan.toDto() = FocusPlanDto(limit, minutes, blocks?.let { FocusBlocksDto(it.focus, it.pause, it.longPause, it.longEvery) })

internal fun FocusPlanDto.toPlan() = FocusPlan(limit, minutes, blocks?.let { FocusBlocks(it.focus, it.pause, it.longPause, it.longEvery) }).sane()

@Serializable
data class PathPickDto(val pathId: String, val since: String)

@Serializable
data class ActiveUnlockDto(val pkg: String, val until: String)

@Serializable
data class WaitStateDto(val pkg: String, val since: String)

@Serializable
data class LockStateDto(
    val unlocksUsed: Map<String, Int>,
    val active: ActiveUnlockDto? = null,
    val wait: WaitStateDto? = null,
)

@Serializable
data class TimeLimitSessionDto(val blockId: String, val startedAt: String, val limitMinutes: Int, val extended: Boolean)

@Serializable
data class SkillStepDto(val id: String, val title: String, val done: Boolean)

fun Anchor.toDto(): AnchorDto = when (this) {
    is Anchor.Clock -> AnchorDto("clock", time = time.toString())
    is Anchor.AfterPrayer -> AnchorDto("afterPrayer", slot = slot.name, minutes = minutes)
}

fun AnchorDto.toAnchor(): Anchor = when (type) {
    "clock" -> Anchor.Clock(LocalTime.parse(time))
    else -> Anchor.AfterPrayer(PrayerSlot.valueOf(slot!!), minutes)
}

fun Block.toDto() = BlockDto(id, kind.name, customTitle, anchor.toDto(), durationMinutes, timeLimitMinutes)

fun BlockDto.toBlock() =
    Block(id, BlockKind.valueOf(kind), customTitle, anchor.toAnchor(), durationMinutes, timeLimitMinutes)

fun Block.toJson(): String = json.encodeToString(BlockDto.serializer(), toDto())

fun blockFromJson(s: String): Block = json.decodeFromString(BlockDto.serializer(), s).toBlock()

fun AppSettings.toDto() = AppSettingsDto(
    lang = lang.name,
    place = place?.let { PlaceDto(it.name, it.coordinates.latitude, it.coordinates.longitude, it.zone.id, it.names.mapKeys { n -> n.key.name }) },
    nudges = nudges.mapKeys { it.key.name },
    reminderMinutes = reminderMinutes,
    highLat = highLat.name,
    lock = NightLockSettingsDto(lock.bedtime.toString(), lock.wake.toString(), lock.lockedPackages.toList(), lock.enabled),
    week = week.entries.associate { it.key.name to it.value.name },
    setupDone = setupDone,
    goals = goals.map { it.name },
    level = level?.name,
    pathPick = pathPick?.let { PathPickDto(it.pathId, it.since.toString()) },
    adhanName = adhanName,
    adhanSlots = adhanSlots.map { it.name },
    things = things.map { t -> ThingDto(t.id, t.name, t.time?.toString(), t.days.map { it.name }, t.minutes, t.focus?.toDto()) },
    gamingMinutes = gamingMinutes,
    gamingWaits = gamingWaits,
    gamingClosed = gamingClosed,
    gamingApps = gamingApps.toList(),
    hidden = hidden.map { it.name },
)

fun AppSettingsDto.toSettings() = AppSettings(
    lang = Lang.valueOf(lang),
    place = place?.let { Place(it.name, Coordinates(it.latitude, it.longitude), ZoneId.of(it.zone), it.names.mapKeys { n -> Lang.valueOf(n.key) }) },
    nudges = nudges.mapKeys { PrayerSlot.valueOf(it.key) },
    reminderMinutes = reminderMinutes,
    highLat = HighLatRule.valueOf(highLat),
    lock = NightLockSettings(
        LocalTime.parse(lock.bedtime),
        LocalTime.parse(lock.wake),
        lock.lockedPackages.toSet(),
        lock.enabled,
    ),
    week = week.entries.associate { DayOfWeek.valueOf(it.key) to DayTemplate.valueOf(it.value) },
    setupDone = setupDone,
    // A name this version does not know is dropped rather than losing every other setting.
    goals = goals.mapNotNull { n -> Goal.entries.firstOrNull { it.name == n } },
    level = Level.entries.firstOrNull { it.name == level },
    pathPick = pathPick?.let { PathPick(it.pathId, LocalDate.parse(it.since)) },
    adhanName = adhanName,
    adhanSlots = PrayerSlot.entries.filter { it.name in adhanSlots }.toSet(),
    things = things.map { t -> Thing(t.id, t.name, t.time?.let(LocalTime::parse), DayOfWeek.entries.filter { it.name in t.days }.toSet(), t.minutes, t.focus?.toPlan()) },
    gamingMinutes = gamingMinutes,
    gamingWaits = gamingWaits,
    gamingClosed = gamingClosed,
    gamingApps = gamingApps.toSet(),
    hidden = Feature.entries.filter { it.name in hidden }.toSet(),
)

fun LockState.toDto() = LockStateDto(
    unlocksUsed = unlocksUsed.mapKeys { it.key.toString() },
    active = active?.let { ActiveUnlockDto(it.pkg, it.until.toString()) },
    wait = wait?.let { WaitStateDto(it.pkg, it.since.toString()) },
)

fun LockStateDto.toLockState() = LockState(
    unlocksUsed = unlocksUsed.mapKeys { LocalDate.parse(it.key) },
    active = active?.let { ActiveUnlock(it.pkg, Instant.parse(it.until)) },
    wait = wait?.let { WaitState(it.pkg, Instant.parse(it.since)) },
)

fun TimeLimitSession.toDto() = TimeLimitSessionDto(blockId, startedAt.toString(), limitMinutes, extended)

fun TimeLimitSessionDto.toSession() = TimeLimitSession(blockId, Instant.parse(startedAt), limitMinutes, extended)

internal fun stepsToJson(steps: List<app.dailylife.core.grow.SkillStep>): String =
    json.encodeToString(ListSerializer(SkillStepDto.serializer()), steps.map { SkillStepDto(it.id, it.title, it.done) })

internal fun stepsFromJson(s: String): List<app.dailylife.core.grow.SkillStep> =
    json.decodeFromString(ListSerializer(SkillStepDto.serializer()), s)
        .map { app.dailylife.core.grow.SkillStep(it.id, it.title, it.done) }
