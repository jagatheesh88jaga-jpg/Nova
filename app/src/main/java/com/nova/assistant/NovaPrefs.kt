package com.nova.assistant

import android.content.Context

/** Private app storage. Backup is disabled in the manifest, so the token stays on the phone. */
object NovaPrefs {

    private fun prefs(context: Context) = context.getSharedPreferences("nova", Context.MODE_PRIVATE)

    fun token(context: Context): String? = prefs(context).getString("token", null)

    fun tokenAsked(context: Context) = prefs(context).getBoolean("asked", false)

    fun markAsked(context: Context) = prefs(context).edit().putBoolean("asked", true).apply()

    fun saveToken(context: Context, token: String) =
        prefs(context).edit().putString("token", token).putBoolean("asked", true).apply()
}
