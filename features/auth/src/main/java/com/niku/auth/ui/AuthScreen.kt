package com.niku.auth.ui

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.niku.auth.biometric.BiometricAuthResult
import com.niku.auth.biometric.BiometricAuthenticator
import com.niku.auth.biometric.BiometricStatus
import com.niku.auth.ui.components.PinPadScreen
import com.niku.preferences.AppPreferences

/**
 * Вспомогательное расширение для поиска [FragmentActivity] из контекста Compose.
 */
private fun Context.findFragmentActivity(): FragmentActivity? {
    var currentContext = this
    while (currentContext is ContextWrapper) {
        if (currentContext is FragmentActivity) {
            return currentContext
        }
        currentContext = currentContext.baseContext
    }
    return null
}

/**
 * UI-экран авторизации / первичной настройки защиты (AuthScreen).
 *
 * Поддерживает два сценария:
 * 1. Первичный запуск (!isSecuritySetupCompleted):
 *    - Экраны приветствия («Хотите установить 4-значный код?»).
 *    - Создание и повтор PIN-кода.
 *    - Настройка биометрии (если поддерживается устройством).
 * 2. Обычный запуск (isSecuritySetupCompleted):
 *    - Если PIN запущен и установлен -> ввод PIN-кода с автозапуском биометрии.
 *    - Если защита отключена -> мгновенный переход на главный экран.
 */
@Composable
fun AuthScreen(
    appPreferences: AppPreferences,
    onAuthSuccess: () -> Unit,
    modifier: Modifier = Modifier,
    authenticator: BiometricAuthenticator = remember { BiometricAuthenticator() },
) {
    val context = LocalContext.current

    val viewModelFactory = remember(appPreferences) {
        AuthViewModelFactory(appPreferences)
    }
    val viewModel: AuthViewModel = viewModel(factory = viewModelFactory)

    val step by viewModel.step.collectAsState()
    val pinInput by viewModel.pinInput.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()

    // Реакция на переход в состояние Authenticated
    LaunchedEffect(step) {
        if (step == AuthStep.Authenticated) {
            onAuthSuccess()
        }
    }

    // Запуск системного диалога биометрии
    val triggerBiometricAuth = {
        val activity = context.findFragmentActivity()
        if (activity != null) {
            authenticator.authenticate(
                activity = activity,
                title = "Вход в MoneyBox",
                subtitle = "Подтвердите личность для доступа к финансах",
                negativeButtonText = "Отмена",
            ) { result ->
                when (result) {
                    is BiometricAuthResult.Success -> {
                        viewModel.onBiometricAuthSuccess()
                    }
                    is BiometricAuthResult.Error -> {
                        viewModel.onBiometricAuthError(result.errorMessage)
                    }
                    is BiometricAuthResult.Unavailable -> {
                        viewModel.onBiometricAuthError(result.reason)
                    }
                    is BiometricAuthResult.Cancelled -> {
                        viewModel.clearError()
                    }
                }
            }
        }
    }

    // Ввод PIN-кода при обычном входе
    LaunchedEffect(step) {
        if (step == AuthStep.LoginPin && viewModel.isBiometricEnabled) {
            val status = authenticator.checkBiometricStatus(context)
            if (status == BiometricStatus.Available) {
                triggerBiometricAuth()
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        when (step) {
            AuthStep.SetupWelcome -> {
                // Шаг 1: Приветственный экран первичной настройки
                SetupWelcomeContent(
                    onSetupPin = { viewModel.startPinCreation() },
                    onSkip = { viewModel.skipSecuritySetup() }
                )
            }

            AuthStep.SetupCreatePin -> {
                // Шаг 2a: Ввод нового PIN-кода
                PinPadScreen(
                    title = "Придумайте PIN-код",
                    subtitle = "4-значный код для входа в приложение",
                    errorMessage = errorMessage,
                    currentPin = pinInput,
                    onPinChange = { viewModel.onPinInputChanged(it) }
                )
            }

            is AuthStep.SetupConfirmPin -> {
                // Шаг 2b: Подтверждение PIN-кода
                PinPadScreen(
                    title = "Повторите PIN-код",
                    subtitle = "Введите тот же код для подтверждения",
                    errorMessage = errorMessage,
                    currentPin = pinInput,
                    onPinChange = { viewModel.onPinInputChanged(it) }
                )
            }

            AuthStep.SetupBiometricQuery -> {
                // Шаг 3: Настройка биометрии
                val status = authenticator.checkBiometricStatus(context)
                if (status == BiometricStatus.Available) {
                    SetupBiometricContent(
                        onEnable = { viewModel.setBiometricPreference(true) },
                        onSkip = { viewModel.setBiometricPreference(false) }
                    )
                } else {
                    // Если биометрия недоступна на устройстве, сразу завершаем настройку
                    LaunchedEffect(Unit) {
                        viewModel.setBiometricPreference(false)
                    }
                }
            }

            AuthStep.LoginPin -> {
                // Обычный вход по PIN-коду
                PinPadScreen(
                    title = "Введите PIN-код",
                    subtitle = "Для доступа к личным финансам",
                    errorMessage = errorMessage,
                    currentPin = pinInput,
                    onPinChange = { viewModel.onPinInputChanged(it) },
                    isBiometricIconVisible = viewModel.isBiometricEnabled,
                    onBiometricClick = { triggerBiometricAuth() }
                )
            }

            AuthStep.Authenticated -> {
                // Вход выполнен
                Box(modifier = Modifier.fillMaxSize())
            }
        }
    }
}

/**
 * Экран шага 1: Приветствие первичной настройки безопасности.
 */
@Composable
private fun SetupWelcomeContent(
    onSetupPin: () -> Unit,
    onSkip: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                modifier = Modifier.size(96.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(44.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = "Защита приложения",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Хотите установить 4-значный PIN-код для надежной защиты ваших финансов?",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onSetupPin,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = "Установить PIN-код",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }

            OutlinedButton(
                onClick = onSkip,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = "Пропустить",
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }
}

/**
 * Экран шага 3: Вопрос о включении биометрии.
 */
@Composable
private fun SetupBiometricContent(
    onEnable: () -> Unit,
    onSkip: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                modifier = Modifier.size(96.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Icon(
                        imageVector = Icons.Default.Fingerprint,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = "Вход по биометрии",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Использовать отпечаток пальца или Face ID для быстрого и удобного входа?",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onEnable,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = "Включить биометрию",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            }

            OutlinedButton(
                onClick = onSkip,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = "Не сейчас",
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }
}
