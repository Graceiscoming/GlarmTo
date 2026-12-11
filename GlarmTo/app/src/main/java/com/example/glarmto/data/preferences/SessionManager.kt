package com.example.glarmto.data.preferences

import android.content.Context
import android.content.SharedPreferences

open class SessionManager(context: Context?) {
    private val prefs: SharedPreferences? = context?.getSharedPreferences("glarmto_prefs", Context.MODE_PRIVATE)

    open fun loginUser(username: String) {
        prefs?.edit()?.putString(KEY_USERNAME, username)?.apply()
    }

    open fun setProfileSetup(setup: Boolean) {
        prefs?.edit()?.putBoolean("${KEY_PROFILE_SETUP}_${getCurrentUser()}", setup)?.apply()
    }

    open fun isProfileSetup(): Boolean {
        return prefs?.getBoolean("${KEY_PROFILE_SETUP}_${getCurrentUser()}", false) ?: false
    }

    open fun logoutUser() {
        val user = getCurrentUser()
        prefs?.edit()?.apply {
            user?.let { remove("${KEY_PROFILE_SETUP}_$it") }
            remove(KEY_USERNAME)
        }?.apply()
    }

    open fun getCurrentUser(): String? {
        return prefs?.getString(KEY_USERNAME, null)
    }

    /**
     * The running rest timer (wall-clock end time and its full length), kept here so it survives
     * Android killing the app while it is in the background. Null when no rest is running.
     */
    open fun saveRestTimer(endsAtMillis: Long, totalSeconds: Int) {
        prefs?.edit()?.putLong(KEY_REST_ENDS_AT, endsAtMillis)?.putInt(KEY_REST_TOTAL, totalSeconds)?.apply()
    }

    open fun clearRestTimer() {
        prefs?.edit()?.remove(KEY_REST_ENDS_AT)?.remove(KEY_REST_TOTAL)?.apply()
    }

    open fun getRestTimer(): Pair<Long, Int>? {
        val p = prefs ?: return null
        if (!p.contains(KEY_REST_ENDS_AT)) return null
        return p.getLong(KEY_REST_ENDS_AT, 0L) to p.getInt(KEY_REST_TOTAL, 60)
    }

    companion object {
        private const val KEY_USERNAME = "current_username"
        private const val KEY_PROFILE_SETUP = "profile_setup"
        private const val KEY_REST_ENDS_AT = "rest_ends_at"
        private const val KEY_REST_TOTAL = "rest_total_seconds"
    }
}
