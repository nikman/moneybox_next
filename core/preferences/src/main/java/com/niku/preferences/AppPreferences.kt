package com.niku.preferences

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest

/**
 * Хранилище настроек приложения (SharedPreferences + StateFlow для реактивности).
 *
 * Отвечает за:
 * 1. Основную валюту приложения (RUB, USD, EUR и т.д.).
 * 2. Офлайн-кэш актуальных курсов валют для мгновенного пересчета при холодном запуске.
 * 3. Тему оформления (Светлая, Тёмная, Системная).
 * 4. Параметры системы безопасности (PIN-код, биометрия, флаг завершения настройки).
 */
class AppPreferences private constructor(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    private val _defaultCurrency = MutableStateFlow(
        prefs.getString(KEY_DEFAULT_CURRENCY, DEFAULT_CURRENCY_VALUE) ?: DEFAULT_CURRENCY_VALUE
    )
    val defaultCurrency: StateFlow<String> = _defaultCurrency.asStateFlow()

    private val _cachedRates = MutableStateFlow<Map<String, Double>>(loadCachedRates())
    val cachedRates: StateFlow<Map<String, Double>> = _cachedRates.asStateFlow()

    private val _themeMode = MutableStateFlow(
        try {
            val savedName = prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.name)
            AppThemeMode.valueOf(savedName ?: AppThemeMode.SYSTEM.name)
        } catch (e: Exception) {
            AppThemeMode.SYSTEM
        }
    )
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    // НАСТРОЙКИ БЕЗОПАСНОСТИ:
    private val _isSecuritySetupCompleted = MutableStateFlow(
        prefs.getBoolean(KEY_IS_SECURITY_SETUP_COMPLETED, false)
    )
    val isSecuritySetupCompleted: StateFlow<Boolean> = _isSecuritySetupCompleted.asStateFlow()

    private val _pinHash = MutableStateFlow(
        prefs.getString(KEY_PIN_HASH, null)
    )
    val pinHash: StateFlow<String?> = _pinHash.asStateFlow()

    private val _isBiometricEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_IS_BIOMETRIC_ENABLED, false)
    )
    val isBiometricEnabled: StateFlow<Boolean> = _isBiometricEnabled.asStateFlow()

    /**
     * Хэширование строки PIN-кода через алгоритм SHA-256.
     */
    fun hashPin(pin: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(pin.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /**
     * Сохранить 4-значный PIN-код (хэширует перед записью в SharedPreferences).
     */
    fun setPinCode(pin: String) {
        val hash = hashPin(pin)
        prefs.edit().putString(KEY_PIN_HASH, hash).apply()
        _pinHash.value = hash
    }

    /**
     * Сравнить хэш введенного кода с сохраненным в настройках.
     */
    fun verifyPinCode(pin: String): Boolean {
        val currentHash = _pinHash.value ?: return false
        return hashPin(pin) == currentHash
    }

    /**
     * Отключить защиту приложения (очищает хэш PIN-кода и выключает биометрию).
     */
    fun disableSecurity() {
        prefs.edit()
            .remove(KEY_PIN_HASH)
            .putBoolean(KEY_IS_BIOMETRIC_ENABLED, false)
            .apply()
        _pinHash.value = null
        _isBiometricEnabled.value = false
    }

    /**
     * Включить или выключить биометрическую аутентификацию (отпечаток/лицо).
     */
    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_IS_BIOMETRIC_ENABLED, enabled).apply()
        _isBiometricEnabled.value = enabled
    }

    /**
     * Отметить прохождение первичного экрана настройки безопасности при первом запуске.
     */
    fun completeSecuritySetup() {
        prefs.edit().putBoolean(KEY_IS_SECURITY_SETUP_COMPLETED, true).apply()
        _isSecuritySetupCompleted.value = true
    }

    /**
     * Установить режим темы оформления приложения.
     */
    fun setThemeMode(mode: AppThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _themeMode.value = mode
    }

    /**
     * Установить основную базовую валюту приложения.
     */
    fun setDefaultCurrency(currencyCode: String) {
        prefs.edit().putString(KEY_DEFAULT_CURRENCY, currencyCode).apply()
        _defaultCurrency.value = currencyCode
    }

    /**
     * Сохранить загруженные из сети курсы валют в кэш.
     */
    fun saveCachedRates(rates: Map<String, Double>) {
        val json = gson.toJson(rates)
        prefs.edit().putString(KEY_CACHED_RATES, json).apply()
        _cachedRates.value = rates
    }

    private fun loadCachedRates(): Map<String, Double> {
        val json = prefs.getString(KEY_CACHED_RATES, null) ?: return emptyMap()
        return try {
            val type = object : TypeToken<Map<String, Double>>() {}.type
            gson.fromJson(json, type) ?: emptyMap()
        } catch (e: Exception) {
            emptyMap()
        }
    }

    companion object {
        private const val PREFS_NAME = "moneybox_preferences"
        private const val KEY_DEFAULT_CURRENCY = "key_default_currency"
        private const val KEY_CACHED_RATES = "key_cached_rates"
        private const val KEY_THEME_MODE = "key_theme_mode"

        private const val KEY_IS_SECURITY_SETUP_COMPLETED = "key_is_security_setup_completed"
        private const val KEY_PIN_HASH = "key_pin_hash"
        private const val KEY_IS_BIOMETRIC_ENABLED = "key_is_biometric_enabled"

        private const val DEFAULT_CURRENCY_VALUE = "RUB"

        @Volatile
        private var instance: AppPreferences? = null

        fun getInstance(context: Context): AppPreferences {
            return instance ?: synchronized(this) {
                instance ?: AppPreferences(context.applicationContext).also { instance = it }
            }
        }
    }
}
