package com.divyalokk.gitstack

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

data class GitCredentials(
    val username: String = "",
    val token: String = "",
    val authorName: String = "",
    val authorEmail: String = ""
)

/** Stores the GitHub token and author details in encrypted preferences, and the theme choice. */
class AppSettings(private val context: Context) {

    private val prefs: SharedPreferences = openSecurePrefs()

    /** Theme is not secret, so it lives in plain preferences and survives even if the keystore resets. */
    private val plain: SharedPreferences = context.getSharedPreferences("gitstack_ui", Context.MODE_PRIVATE)

    private fun openSecurePrefs(): SharedPreferences {
        fun create() = EncryptedSharedPreferences.create(
            context,
            "gitstack_secure",
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
        return try {
            create()
        } catch (e: Exception) {
            // Keystore key lost/corrupted: wipe the unreadable file once and start fresh instead of crashing.
            context.deleteSharedPreferences("gitstack_secure")
            create()
        }
    }

    fun load() = GitCredentials(
        username = prefs.getString("user", "") ?: "",
        token = prefs.getString("token", "") ?: "",
        authorName = prefs.getString("name", "") ?: "",
        authorEmail = prefs.getString("email", "") ?: ""
    )

    fun save(c: GitCredentials) {
        // commit() writes synchronously so the data is on disk even if the app is closed right after saving.
        prefs.edit()
            .putString("user", c.username)
            .putString("token", c.token)
            .putString("name", c.authorName)
            .putString("email", c.authorEmail)
            .commit()
    }

    fun loadTheme(): ThemeMode = ThemeMode.from(plain.getString("theme", null))

    fun saveTheme(mode: ThemeMode) {
        plain.edit().putString("theme", mode.name).commit()
    }
}
