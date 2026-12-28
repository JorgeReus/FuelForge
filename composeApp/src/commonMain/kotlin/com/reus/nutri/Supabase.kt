package com.reus.nutri

import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.from
import kotlinx.serialization.Serializable

@Serializable
data class PatientCheckInDto(
    val id: String,
    val user_id: String,
    val recorded_on: String,
    val weight_grams: Int? = null,
    val heart_rate_bpm: Int? = null,
    val height_millimeters: Int? = null,
    val body_fat_percentage: Double? = null,
    val body_water_grams: Int? = null,
    val bone_mass_grams: Int? = null,
    val lean_body_mass_grams: Int? = null,
    val basal_metabolic_rate_kcal_per_day: Int? = null,
    val soreness: Int? = null,
    val performance: Int? = null,
    val motivation: Int? = null,
    val hunger: Int? = null,
    val fatigue: Int? = null,
    val stress: Int? = null,
    val sleep_minutes: Int? = null,
    val sleep_quality: Int? = null,
    val neat_minutes: Int? = null,
    val comments: String = "",
)
@Serializable
data class PatientCheckInScheduleDto(
    val patient_id: String,
    val name: String = "Daily check-in",
    val frequency: String = "daily",
    val interval_weeks: Int = 1,
    val weekday: Int? = null,
    val local_time: String = "09:00:00",
    val timezone: String = "UTC",
    val anchor_date: String = "",
)
@Serializable
data class CoachCheckInScheduleDto(
    val coach_id: String,
    val name: String = "Default check-in schedule",
    val frequency: String = "daily",
    val interval_weeks: Int = 1,
    val weekday: Int? = null,
    val local_time: String = "09:00:00",
    val timezone: String = "UTC",
    val anchor_date: String,
)

@Serializable
data class PatientCheckInScheduleOverrideDto(
    val coach_id: String,
    val patient_id: String,
    val frequency_override: String? = null,
    val interval_weeks_override: Int? = null,
    val weekday_override: Int? = null,
    val local_time_override: String? = null,
    val timezone_override: String? = null,
    val anchor_date_override: String? = null,
)

data class EffectiveCheckInSchedule(
    val coachId: String,
    val patientId: String,
    val name: String,
    val frequency: String,
    val intervalWeeks: Int,
    val weekday: Int?,
    val localTime: String,
    val timezone: String,
    val anchorDate: String,
)
@Serializable
private data class ProfileDto(
    val display_name: String = "",
    val role: String? = null,
)

enum class ProfileRole(val databaseValue: String) {
    Patient("patient"),
    Trainer("trainer");

    companion object {
        fun fromDatabase(value: String?): ProfileRole? = entries.firstOrNull { it.databaseValue == value }
    }
}

data class CurrentUserProfile(val displayName: String, val role: ProfileRole?)

suspend fun fetchPatientCheckInSchedule(): PatientCheckInScheduleDto? {
    val userId = supabase.auth.currentUserOrNull()?.id ?: return null
    return runCatching {
        supabase.from("patient_check_in_schedules").select {
            filter { eq("patient_id", userId) }
        }.decodeList<PatientCheckInScheduleDto>().firstOrNull()
    }.getOrNull()
}

suspend fun fetchCoachCheckInSchedule(): CoachCheckInScheduleDto? {
    val coachId = supabase.auth.currentUserOrNull()?.id ?: return null
    return runCatching {
        supabase.from("coach_check_in_schedules").select {
            filter { eq("coach_id", coachId) }
        }.decodeList<CoachCheckInScheduleDto>().firstOrNull()
    }.getOrNull()
}

suspend fun upsertCoachCheckInSchedule(schedule: CoachCheckInScheduleDto): Boolean {
    val userId = supabase.auth.currentUserOrNull()?.id ?: return false
    if (schedule.coach_id != userId || !validSchedule(schedule.frequency, schedule.interval_weeks, schedule.weekday, schedule.local_time, schedule.timezone, schedule.anchor_date)) return false
    return runCatching {
        supabase.from("coach_check_in_schedules").upsert(schedule) { onConflict = "coach_id" }
        true
    }.getOrDefault(false)
}

suspend fun fetchEffectiveCheckInSchedule(): EffectiveCheckInSchedule? {
    val patientId = supabase.auth.currentUserOrNull()?.id ?: return null
    return runCatching {
        val links = supabase.from("coach_patients").select {
            filter { eq("patient_id", patientId); eq("status", "active") }
        }.decodeList<CoachPatientLinkDto>()
        for (link in links) {
            val base = supabase.from("coach_check_in_schedules").select {
                filter { eq("coach_id", link.coach_id) }
            }.decodeList<CoachCheckInScheduleDto>().firstOrNull() ?: continue
            val override = supabase.from("patient_check_in_schedule_settings").select {
                filter { eq("coach_id", link.coach_id); eq("patient_id", patientId) }
            }.decodeList<PatientCheckInScheduleOverrideDto>().firstOrNull()
            return@runCatching EffectiveCheckInSchedule(
                link.coach_id, patientId, base.name,
                override?.frequency_override ?: base.frequency,
                override?.interval_weeks_override ?: base.interval_weeks,
                override?.weekday_override ?: base.weekday,
                override?.local_time_override ?: base.local_time,
                override?.timezone_override ?: base.timezone,
                override?.anchor_date_override ?: base.anchor_date,
            )
        }
        null
    }.getOrNull()
}

private fun validSchedule(frequency: String, intervalWeeks: Int, weekday: Int?, time: String, timezone: String, anchorDate: String): Boolean =
    frequency in setOf("daily", "weekly", "every_n_weeks") && intervalWeeks > 0 &&
        (if (frequency == "daily") weekday == null else weekday in 1..7) &&
        time.matches(Regex("([01]\\d|2[0-3]):[0-5]\\d(:[0-5]\\d)?")) && timezone.isNotBlank() &&
        anchorDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))

@Serializable
private data class CoachPatientLinkDto(val coach_id: String, val patient_id: String)

/** Loads the display name for the currently authenticated user. */
suspend fun fetchCurrentProfile(): CurrentUserProfile? {
    val userId = supabase.auth.currentUserOrNull()?.id ?: return null
    return runCatching {
        supabase.from("profiles").select {
            filter { eq("id", userId) }
        }.decodeList<ProfileDto>().firstOrNull()?.let {
            CurrentUserProfile(it.display_name.trim(), ProfileRole.fromDatabase(it.role))
        }
    }.getOrNull()
}

@Serializable
data class MealDto(
    val id: String,
    val name: String,
    val description: String = "",
    val meal_type: String,
    val weekday: Int,
    val scheduled_at: String? = null,
    val calories: Int = 0,
    val protein_grams: Int = 0,
    val carbs_grams: Int = 0,
    val fats_grams: Int = 0,
)

@Serializable
data class MealIngredientDto(
    val id: String,
    val meal_id: String,
    val ingredient_name: String,
    val category: String,
    val quantity: Double,
    val unit: String,
    val grams_quantity: Double? = null,
    val household_portion: String = "",
    val sort_order: Int = 0,
)
fun isoWeekday(isoDate: String): Int {
    val parts = isoDate.split('-').map(String::toInt)
    var year = parts[0]
    val month = parts[1]
    val day = parts[2]
    var adjustedYear = year
    var adjustedMonth = month
    if (adjustedMonth < 3) {
        adjustedYear--
        adjustedMonth += 12
    }
    val century = adjustedYear / 100
    val yearOfCentury = adjustedYear % 100
    val sundayBased = (day + (13 * (adjustedMonth + 1)) / 5 + yearOfCentury +
        yearOfCentury / 4 + century / 4 + 5 * century) % 7
    return ((sundayBased + 5) % 7) + 1
}

suspend fun fetchMealsForWeekday(weekday: Int): List<MealDto> {
    val userId = supabase.auth.currentUserOrNull()?.id ?: return emptyList()
    return runCatching {
        supabase.from("meals").select {
            filter {
                eq("user_id", userId)
                eq("weekday", weekday)
            }
        }.decodeList<MealDto>().sortedBy { it.scheduled_at.orEmpty() }
    }.getOrDefault(emptyList())
}


suspend fun fetchMealIngredients(mealId: String): List<MealIngredientDto> =
    runCatching {
        supabase.from("meal_ingredients").select {
            filter { eq("meal_id", mealId) }
        }.decodeList<MealIngredientDto>().sortedWith(compareBy({ it.category }, { it.sort_order }, { it.ingredient_name }))
    }.getOrDefault(emptyList())

val supabase = createSupabaseClient(
    supabaseUrl = GeneratedSupabaseConfig.url,
    supabaseKey = GeneratedSupabaseConfig.publishableKey,
) {
    install(Auth)
    install(Postgrest)
}

suspend fun fetchCheckIn(day: String): RemoteFetchResult {
    val userId = supabase.auth.currentUserOrNull()?.id ?: return RemoteFetchResult.SignedOut
    return try {
        val dto = supabase.from("patient_check_ins").select {
            filter {
                eq("user_id", userId)
                eq("recorded_on", day)
            }
        }.decodeList<PatientCheckInDto>().firstOrNull()
        dto?.let { RemoteFetchResult.Found(it.toDomain()) } ?: RemoteFetchResult.NotFound
    } catch (_: Exception) {
        RemoteFetchResult.Offline
    }
}

suspend fun fetchRecentCheckIns(days: Int = 7): List<DailyCheckIn>? {
    val userId = supabase.auth.currentUserOrNull()?.id ?: return null
    return runCatching {
        supabase.from("patient_check_ins").select {
            filter {
                eq("user_id", userId)
                and {
                    gte("recorded_on", localDateDaysAgo((days - 1).coerceAtLeast(0)))
                    lte("recorded_on", currentLocalDate())
                }
            }
        }.decodeList<PatientCheckInDto>().map { it.toDomain() }.sortedBy { it.recordedOn }
    }.getOrNull()
}

suspend fun upsertCheckIn(dto: PatientCheckInDto): SyncResult {
    val userId = supabase.auth.currentUserOrNull()?.id ?: return SyncResult.SignedOut
    if (dto.user_id != userId) return SyncResult.SignedOut
    supabase.from("patient_check_ins").upsert(dto) {
        onConflict = "user_id,recorded_on"
    }
    return SyncResult.Synced
}

fun PatientCheckInDto.toDomain(): DailyCheckIn = DailyCheckIn(
    id = id,
    recordedOn = recorded_on,
    weightGrams = weight_grams,
    heartRateBpm = heart_rate_bpm,
    heightMillimeters = height_millimeters,
    bodyFatPercentage = body_fat_percentage,
    bodyWaterGrams = body_water_grams,
    boneMassGrams = bone_mass_grams,
    leanBodyMassGrams = lean_body_mass_grams,
    basalMetabolicRateKcalPerDay = basal_metabolic_rate_kcal_per_day,
    soreness = soreness,
    performance = performance,
    motivation = motivation,
    hunger = hunger,
    fatigue = fatigue,
    stress = stress,
    sleepMinutes = sleep_minutes,
    sleepQuality = sleep_quality,
    neatMinutes = neat_minutes,
    comments = comments,
)

fun DailyCheckIn.toDto(userId: String): PatientCheckInDto = PatientCheckInDto(
    id = id,
    user_id = userId,
    recorded_on = recordedOn,
    weight_grams = weightGrams,
    heart_rate_bpm = heartRateBpm,
    height_millimeters = heightMillimeters,
    body_fat_percentage = bodyFatPercentage,
    body_water_grams = bodyWaterGrams,
    bone_mass_grams = boneMassGrams,
    lean_body_mass_grams = leanBodyMassGrams,
    basal_metabolic_rate_kcal_per_day = basalMetabolicRateKcalPerDay,
    soreness = soreness,
    performance = performance,
    motivation = motivation,
    hunger = hunger,
    fatigue = fatigue,
    stress = stress,
    sleep_minutes = sleepMinutes,
    sleep_quality = sleepQuality,
    neat_minutes = neatMinutes,
    comments = comments,
)
