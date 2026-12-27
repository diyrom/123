package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.railPrefsDataStore by preferencesDataStore(name = "rail_grab_prefs")

data class UserPrefs(
    val lastFromName: String = "北京南",
    val lastFromCode: String = "VNP",
    val lastToName: String = "上海虹桥",
    val lastToCode: String = "AOH",
    val defaultIntervalSeconds: Int = 10,
    val enableSoundAlert: Boolean = true,
    val enableVibrateAlert: Boolean = true,
    val enableCallAlert: Boolean = true,
    val lastUsername: String = "",
    val lastLoginTime: Long = 0L,
    val lastLoginMethod: String = "",
)

class UserPrefsRepository(private val context: Context) {
    private object Keys {
        val LAST_FROM_NAME = stringPreferencesKey("last_from_name")
        val LAST_FROM_CODE = stringPreferencesKey("last_from_code")
        val LAST_TO_NAME = stringPreferencesKey("last_to_name")
        val LAST_TO_CODE = stringPreferencesKey("last_to_code")
        val DEFAULT_INTERVAL = intPreferencesKey("default_interval")
        val ENABLE_SOUND = booleanPreferencesKey("enable_sound")
        val ENABLE_VIBRATE = booleanPreferencesKey("enable_vibrate")
        val ENABLE_CALL_ALERT = booleanPreferencesKey("enable_call_alert")
        val LAST_USERNAME = stringPreferencesKey("last_username")
        val LAST_LOGIN_TIME = longPreferencesKey("last_login_time")
        val LAST_LOGIN_METHOD = stringPreferencesKey("last_login_method")
    }

    val prefsFlow: Flow<UserPrefs> = context.railPrefsDataStore.data.map { p ->
        UserPrefs(
            lastFromName = p[Keys.LAST_FROM_NAME] ?: "北京南",
            lastFromCode = p[Keys.LAST_FROM_CODE] ?: "VNP",
            lastToName = p[Keys.LAST_TO_NAME] ?: "上海虹桥",
            lastToCode = p[Keys.LAST_TO_CODE] ?: "AOH",
            defaultIntervalSeconds = p[Keys.DEFAULT_INTERVAL] ?: 10,
            enableSoundAlert = p[Keys.ENABLE_SOUND] ?: true,
            enableVibrateAlert = p[Keys.ENABLE_VIBRATE] ?: true,
            enableCallAlert = p[Keys.ENABLE_CALL_ALERT] ?: true,
            lastUsername = p[Keys.LAST_USERNAME].orEmpty(),
            lastLoginTime = p[Keys.LAST_LOGIN_TIME] ?: 0L,
            lastLoginMethod = p[Keys.LAST_LOGIN_METHOD].orEmpty(),
        )
    }

    suspend fun saveLastRoute(fromName: String, fromCode: String, toName: String, toCode: String) {
        context.railPrefsDataStore.edit { p ->
            p[Keys.LAST_FROM_NAME] = fromName
            p[Keys.LAST_FROM_CODE] = fromCode
            p[Keys.LAST_TO_NAME] = toName
            p[Keys.LAST_TO_CODE] = toCode
        }
    }

    suspend fun savePollingInterval(seconds: Int) {
        context.railPrefsDataStore.edit { it[Keys.DEFAULT_INTERVAL] = seconds.coerceIn(3, 120) }
    }

    suspend fun saveAlertSettings(sound: Boolean, vibrate: Boolean) {
        context.railPrefsDataStore.edit { p ->
            p[Keys.ENABLE_SOUND] = sound
            p[Keys.ENABLE_VIBRATE] = vibrate
        }
    }

    suspend fun saveCallAlertSetting(enabled: Boolean) {
        context.railPrefsDataStore.edit { p ->
            p[Keys.ENABLE_CALL_ALERT] = enabled
        }
    }

    suspend fun saveSessionMeta(username: String, method: String) {
        context.railPrefsDataStore.edit { p ->
            p[Keys.LAST_USERNAME] = username
            p[Keys.LAST_LOGIN_TIME] = System.currentTimeMillis()
            p[Keys.LAST_LOGIN_METHOD] = method
        }
    }

    suspend fun clearSessionMeta() {
        context.railPrefsDataStore.edit { p ->
            p[Keys.LAST_USERNAME] = ""
            p[Keys.LAST_LOGIN_TIME] = 0L
            p[Keys.LAST_LOGIN_METHOD] = ""
        }
    }
}
