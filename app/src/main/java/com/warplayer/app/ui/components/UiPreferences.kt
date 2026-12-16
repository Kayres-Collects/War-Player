package com.warplayer.app.ui.components

import android.content.Context

/**
 * Persists user layout preferences (List = 1, Grid = 2, 3, or 4 columns)
 * independently for Public Videos and Private Vault Videos.
 */
object UiPreferences {
    private const val PREFS_NAME = "war_player_ui_prefs"
    private const val KEY_PUBLIC_VIDEO_COLUMNS = "public_video_columns"
    private const val KEY_VAULT_VIDEO_COLUMNS = "vault_video_columns"
    private const val KEY_PUBLIC_IMAGE_COLUMNS = "public_image_columns"
    private const val KEY_VAULT_IMAGE_COLUMNS = "vault_image_columns"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getPublicVideoColumns(context: Context): Int =
        prefs(context).getInt(KEY_PUBLIC_VIDEO_COLUMNS, 1).coerceIn(1, 4)

    fun setPublicVideoColumns(context: Context, columns: Int) {
        prefs(context).edit().putInt(KEY_PUBLIC_VIDEO_COLUMNS, columns.coerceIn(1, 4)).apply()
    }

    fun getVaultVideoColumns(context: Context): Int =
        prefs(context).getInt(KEY_VAULT_VIDEO_COLUMNS, 1).coerceIn(1, 4)

    fun setVaultVideoColumns(context: Context, columns: Int) {
        prefs(context).edit().putInt(KEY_VAULT_VIDEO_COLUMNS, columns.coerceIn(1, 4)).apply()
    }

    fun getPublicImageColumns(context: Context): Int =
        prefs(context).getInt(KEY_PUBLIC_IMAGE_COLUMNS, 3).coerceIn(1, 4)

    fun setPublicImageColumns(context: Context, columns: Int) {
        prefs(context).edit().putInt(KEY_PUBLIC_IMAGE_COLUMNS, columns.coerceIn(1, 4)).apply()
    }

    fun getVaultImageColumns(context: Context): Int =
        prefs(context).getInt(KEY_VAULT_IMAGE_COLUMNS, 3).coerceIn(1, 4)

    fun setVaultImageColumns(context: Context, columns: Int) {
        prefs(context).edit().putInt(KEY_VAULT_IMAGE_COLUMNS, columns.coerceIn(1, 4)).apply()
    }
}
