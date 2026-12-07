package com.niku.auth.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.niku.preferences.AppPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Состояния процесса аутентификации и первичной настройки защиты.
 */
sealed interface AuthStep {
    /** Шаг 1: Приветствие настройки («Хотите установить код?») */
    data object SetupWelcome : AuthStep

    /** Шаг 2a: Ввод нового 4-значного PIN-кода */
    data object SetupCreatePin : AuthStep

    /** Шаг 2b: Повторный ввод PIN-кода для подтверждения */
    data class SetupConfirmPin(val firstPin: String) : AuthStep

    /** Шаг 3: Запрос на использование биометрии (отпечаток/лицо) */
    data object SetupBiometricQuery : AuthStep

    /** Обычный вход по PIN-коду */
    data object LoginPin : AuthStep

    /** Успешный вход или автоматический пропуск защиты */
    data object Authenticated : AuthStep
}

/**
 * ViewModel для управления состоянием безопасности, PIN-кода и биометрии.
 */
class AuthViewModel(
    private val appPreferences: AppPreferences
) : ViewModel() {

    private val _step = MutableStateFlow<AuthStep>(determineInitialStep())
    val step: StateFlow<AuthStep> = _step.asStateFlow()

    private val _pinInput = MutableStateFlow("")
    val pinInput: StateFlow<String> = _pinInput.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    val isBiometricEnabled: Boolean
        get() = appPreferences.isBiometricEnabled.value

    val isSecuritySetupCompleted: Boolean
        get() = appPreferences.isSecuritySetupCompleted.value

    val isPinSet: Boolean
        get() = !appPreferences.pinHash.value.isNullOrEmpty()

    private fun determineInitialStep(): AuthStep {
        return if (!appPreferences.isSecuritySetupCompleted.value) {
            AuthStep.SetupWelcome
        } else if (appPreferences.pinHash.value.isNullOrEmpty()) {
            AuthStep.Authenticated
        } else {
            AuthStep.LoginPin
        }
    }

    /**
     * Пользователь нажал "Пропустить" на первичном экране настройки.
     */
    fun skipSecuritySetup() {
        appPreferences.completeSecuritySetup()
        _step.value = AuthStep.Authenticated
    }

    /**
     * Пользователь выбрал "Установить код" на первичном экране настройки.
     */
    fun startPinCreation() {
        _pinInput.value = ""
        _errorMessage.value = null
        _step.value = AuthStep.SetupCreatePin
    }

    /**
     * Изменение текста PIN-кода на клавиатуре.
     */
    fun onPinInputChanged(newPin: String) {
        _pinInput.value = newPin
        _errorMessage.value = null

        if (newPin.length == 4) {
            handlePinCompletion(newPin)
        }
    }

    private fun handlePinCompletion(pin: String) {
        when (val currentStep = _step.value) {
            AuthStep.SetupCreatePin -> {
                _pinInput.value = ""
                _errorMessage.value = null
                _step.value = AuthStep.SetupConfirmPin(firstPin = pin)
            }

            is AuthStep.SetupConfirmPin -> {
                if (pin == currentStep.firstPin) {
                    appPreferences.setPinCode(pin)
                    _pinInput.value = ""
                    _errorMessage.value = null
                    _step.value = AuthStep.SetupBiometricQuery
                } else {
                    _errorMessage.value = "PIN-коды не совпадают. Попробуйте снова"
                    _pinInput.value = ""
                }
            }

            AuthStep.LoginPin -> {
                if (appPreferences.verifyPinCode(pin)) {
                    _errorMessage.value = null
                    _step.value = AuthStep.Authenticated
                } else {
                    _errorMessage.value = "Неверный PIN-код"
                    _pinInput.value = ""
                }
            }

            else -> {}
        }
    }

    /**
     * Настройка биометрии на шаге 3 первичной настройки.
     */
    fun setBiometricPreference(enabled: Boolean) {
        appPreferences.setBiometricEnabled(enabled)
        appPreferences.completeSecuritySetup()
        _step.value = AuthStep.Authenticated
    }

    /**
     * Успешная авторизация по биометрии.
     */
    fun onBiometricAuthSuccess() {
        _errorMessage.value = null
        _step.value = AuthStep.Authenticated
    }

    /**
     * Ошибка при биометрической авторизации.
     */
    fun onBiometricAuthError(message: String) {
        _errorMessage.value = message
    }

    /**
     * Сброс ошибки при повторном вводе.
     */
    fun clearError() {
        _errorMessage.value = null
    }
}

/**
 * Фабрика ViewModel аутентификации.
 */
class AuthViewModelFactory(
    private val appPreferences: AppPreferences
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AuthViewModel::class.java)) {
            return AuthViewModel(appPreferences) as T
        }
        throw IllegalArgumentException("Неизвестный класс ViewModel: ${modelClass.name}")
    }
}
