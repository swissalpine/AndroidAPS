package app.aaps.ui.compose.careDialog

import androidx.compose.runtime.Immutable
import app.aaps.core.data.model.GlucoseUnit
import app.aaps.core.data.model.TE

@Immutable
data class CareDialogUiState(
    val eventType: CareportalEventType = CareportalEventType.BGCHECK,

    // BG section (visible for BGCHECK, QUESTION, ANNOUNCEMENT)
    val meterType: TE.MeterType = TE.MeterType.FINGER,
    val bgValue: Double = 0.0,

    // Duration section (visible for NOTE, EXERCISE)
    val duration: Double = 0.0,

    // Notes section
    val notes: String = "",

    // Date/Time (always visible). The time the dialog opened, and the offset from it in minutes.
    val eventTime: Long = 0L,
    val eventTimeOriginal: Long = 0L,
    val timeOffsetMinutes: Int = 0,

    // Profile adjustment for an exercise (off by default). The start is an offset in minutes from the time the dialog opened.
    val profileSwitchEnabled: Boolean = false,
    val profilePercentage: Int = DEFAULT_PROFILE_PERCENTAGE,
    val profileDurationHours: Int = DEFAULT_PROFILE_DURATION_HOURS,
    val profileStartOffsetMinutes: Int = DEFAULT_PROFILE_START_OFFSET_MINUTES,

    // Config values
    val glucoseUnits: GlucoseUnit = GlucoseUnit.MGDL,
    val showNotesFromPreferences: Boolean = false,
    val siteRotationManageCgm: Boolean = false,

    // Site rotation (visible for SENSOR_INSERT when siteRotationManageCgm enabled)
    val siteLocation: TE.Location = TE.Location.NONE,
    val siteArrow: TE.Arrow = TE.Arrow.NONE,
    val lastSiteLocationString: String? = null,
    val selectedSiteLocationString: String? = null,
    val siteRotationEntries: List<TE> = emptyList()
)

val CareDialogUiState.eventTimeChanged: Boolean
    get() = eventTime != eventTimeOriginal

internal const val DEFAULT_PROFILE_PERCENTAGE = 80
internal const val DEFAULT_PROFILE_DURATION_HOURS = 8
internal const val DEFAULT_PROFILE_START_OFFSET_MINUTES = 2 * 60

/** The profile starts from now up to 23 hours later: the master refuses a start more than 24 hours away. */
internal val PROFILE_START_OFFSET_RANGE_MINUTES: IntRange = 0..23 * 60

/** From one hour up to the 7 days a timed action may last. 0 would mean "until the next switch", which is not offered here. */
internal val PROFILE_DURATION_RANGE_HOURS = 1.0..(7 * 24).toDouble()

/** The profile adjustment is offered for an exercise only */
val CareDialogUiState.showProfileSwitchSection: Boolean
    get() = eventType == CareportalEventType.EXERCISE

/** When the profile adjustment starts */
val CareDialogUiState.profileStartTime: Long
    get() = eventTimeOriginal + profileStartOffsetMinutes.toLong() * 60 * 1000

/** The profile adjustment is made: offered, and switched on */
val CareDialogUiState.profileSwitchActive: Boolean
    get() = showProfileSwitchSection && profileSwitchEnabled

/** BG section visible for BGCHECK, QUESTION, ANNOUNCEMENT */
val CareDialogUiState.showBgSection: Boolean
    get() = eventType in setOf(
        CareportalEventType.BGCHECK,
        CareportalEventType.QUESTION,
        CareportalEventType.ANNOUNCEMENT
    )

/** A BG check is about the BG. With a question or an announcement the BG only comes along. */
val CareDialogUiState.bgIsPrimary: Boolean
    get() = eventType == CareportalEventType.BGCHECK

/** Duration section visible for NOTE, EXERCISE */
val CareDialogUiState.showDurationSection: Boolean
    get() = eventType in setOf(
        CareportalEventType.NOTE,
        CareportalEventType.EXERCISE
    )

/** Site rotation section visible for SENSOR_INSERT when CGM site rotation is enabled */
val CareDialogUiState.showSiteRotationSection: Boolean
    get() = eventType == CareportalEventType.SENSOR_INSERT && siteRotationManageCgm

/** Notes always visible for NOTE, QUESTION, ANNOUNCEMENT, EXERCISE (independent of prefs) */
val CareDialogUiState.showNotesSection: Boolean
    get() = eventType in setOf(
        CareportalEventType.NOTE,
        CareportalEventType.QUESTION,
        CareportalEventType.ANNOUNCEMENT,
        CareportalEventType.EXERCISE
    ) || showNotesFromPreferences
