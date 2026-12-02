package com.gymstatistics.data

import android.content.Context

enum class WorkoutMode { MANUAL, PLAN }

internal fun parseWorkoutMode(raw: String?): WorkoutMode = when (raw?.trim()?.uppercase()) {
    WorkoutMode.PLAN.name -> WorkoutMode.PLAN
    else -> WorkoutMode.MANUAL
}

internal fun serializeWorkoutMode(mode: WorkoutMode): String = mode.name

class WorkoutPreferencesRepository(context: Context) {

    companion object {
        private const val PREFS = "workout_preferences"
        private const val KEY_WORKOUT_MODE = "workout_mode"
    }

    private val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getWorkoutMode(): WorkoutMode =
        parseWorkoutMode(preferences.getString(KEY_WORKOUT_MODE, null))

    fun setWorkoutMode(mode: WorkoutMode) {
        preferences.edit().putString(KEY_WORKOUT_MODE, serializeWorkoutMode(mode)).apply()
    }
}
