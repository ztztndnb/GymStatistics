package com.gymstatistics.data

import android.content.Context

enum class WorkoutMode { MANUAL, PLAN }

internal const val DEFAULT_WORKOUT_UNIT = "kg"

internal fun parseWorkoutMode(raw: String?): WorkoutMode = when (raw?.trim()?.uppercase()) {
    WorkoutMode.PLAN.name -> WorkoutMode.PLAN
    else -> WorkoutMode.MANUAL
}

internal fun serializeWorkoutMode(mode: WorkoutMode): String = mode.name

internal fun parseStoredWorkoutUnit(raw: String?, hasStoredValue: Boolean): String =
    if (!hasStoredValue) DEFAULT_WORKOUT_UNIT else (raw?.trim() ?: "")

internal fun serializeWorkoutUnit(unit: String): String = unit.trim()

class WorkoutPreferencesRepository(context: Context) {

    companion object {
        private const val PREFS = "workout_preferences"
        private const val KEY_WORKOUT_MODE = "workout_mode"
        private const val KEY_LAST_UNIT = "last_workout_unit"
    }

    private val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getWorkoutMode(): WorkoutMode =
        parseWorkoutMode(preferences.getString(KEY_WORKOUT_MODE, null))

    fun setWorkoutMode(mode: WorkoutMode) {
        preferences.edit().putString(KEY_WORKOUT_MODE, serializeWorkoutMode(mode)).apply()
    }

    fun getLastUnit(): String =
        parseStoredWorkoutUnit(
            raw = preferences.getString(KEY_LAST_UNIT, null),
            hasStoredValue = preferences.contains(KEY_LAST_UNIT),
        )

    fun setLastUnit(unit: String) {
        preferences.edit().putString(KEY_LAST_UNIT, serializeWorkoutUnit(unit)).apply()
    }
}
