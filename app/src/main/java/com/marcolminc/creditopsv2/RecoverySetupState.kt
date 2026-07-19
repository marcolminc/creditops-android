package com.marcolminc.creditopsv2

import android.content.Context

object RecoverySetupState {
    private const val PREFS = "creditops_recovery_setup_state"
    private const val KEY_PREFIX = "recovery_questions_completed_user_"

    fun isCompleted(context: Context, userId: Int): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_PREFIX + userId, false)
    }

    fun markCompleted(context: Context, userId: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PREFIX + userId, true)
            .apply()
    }
}