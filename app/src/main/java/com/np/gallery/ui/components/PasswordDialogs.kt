package com.np.gallery.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.CancellationSignal
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.np.gallery.R
import java.security.MessageDigest

fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

object SecurityUtils {
    private const val PREFIX = "pbkdf2"
    private const val ITERATIONS = 100_000

    /**
     * PIN 해시: 무작위 salt + PBKDF2. 형식 "pbkdf2$알고리즘$반복$salt(hex)$hash(hex)".
     * 예전 형식(salt 없는 SHA-256 hex)은 [verifyPassword]가 계속 받아 주고, 확인에 성공하면 호출 측이 새 형식으로 다시 저장한다.
     */
    fun hashPassword(password: String): String {
        val salt = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
        val algorithm = pbkdf2Algorithm()
        val hash = pbkdf2(password, salt, ITERATIONS, algorithm)
        return listOf(PREFIX, algorithm, ITERATIONS.toString(), salt.toHex(), hash.toHex()).joinToString("$")
    }

    fun verifyPassword(password: String, stored: String?): Boolean {
        if (stored.isNullOrBlank()) return false
        val parts = stored.split('$')
        if (parts.size == 5 && parts[0] == PREFIX) {
            val iterations = parts[2].toIntOrNull() ?: return false
            val expected = parts[4].hexToBytes() ?: return false
            val salt = parts[3].hexToBytes() ?: return false
            val actual = try { pbkdf2(password, salt, iterations, parts[1]) } catch (_: Exception) { return false }
            return MessageDigest.isEqual(actual, expected)
        }
        return MessageDigest.isEqual(legacySha256(password).toByteArray(), stored.toByteArray())
    }

    /** 예전 형식이면 true — 확인에 성공한 뒤 새 형식으로 다시 저장해야 한다. */
    fun isLegacyHash(stored: String?): Boolean = !stored.isNullOrBlank() && !stored.startsWith("$PREFIX$")

    private fun legacySha256(password: String): String =
        MessageDigest.getInstance("SHA-256").digest(password.toByteArray(Charsets.UTF_8)).toHex()

    // PBKDF2WithHmacSHA256은 Android 8.0(API 26)부터. 그 이전 기기는 SHA1 변형을 쓴다(형식에 알고리즘을 기록).
    private fun pbkdf2Algorithm(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) "PBKDF2WithHmacSHA256" else "PBKDF2WithHmacSHA1"

    private fun pbkdf2(password: String, salt: ByteArray, iterations: Int, algorithm: String): ByteArray {
        val spec = javax.crypto.spec.PBEKeySpec(password.toCharArray(), salt, iterations, 256)
        return try {
            javax.crypto.SecretKeyFactory.getInstance(algorithm).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.hexToBytes(): ByteArray? {
        if (length % 2 != 0) return null
        return try { ByteArray(length / 2) { i -> substring(i * 2, i * 2 + 2).toInt(16).toByte() } } catch (_: Exception) { null }
    }
}

/**
 * 안드로이드 표준 프레임워크 기반 지문(생체) 인증 헬퍼
 */
object BiometricHelper {
    fun isBiometricAvailable(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bm = context.getSystemService(android.hardware.biometrics.BiometricManager::class.java) ?: return false
                val authenticators = android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK
                bm.canAuthenticate(authenticators) == android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val bm = context.getSystemService(android.hardware.biometrics.BiometricManager::class.java) ?: return false
                @Suppress("DEPRECATION")
                bm.canAuthenticate() == android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                @Suppress("DEPRECATION")
                val fp = context.getSystemService(android.hardware.fingerprint.FingerprintManager::class.java)
                @Suppress("DEPRECATION")
                fp?.isHardwareDetected == true && fp.hasEnrolledFingerprints()
            } else {
                false
            }
        } catch (e: Throwable) {
            e.printStackTrace()
            false
        }
    }

    fun authenticate(
        activity: Activity,
        onSuccess: () -> Unit,
        onError: (String) -> Unit = {}
    ): CancellationSignal? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signal = CancellationSignal()
            try {
                val prompt = android.hardware.biometrics.BiometricPrompt.Builder(activity)
                    .setTitle(activity.getString(R.string.settings_biometric_prompt_title))
                    .setSubtitle(activity.getString(R.string.settings_biometric_prompt_subtitle))
                    .setNegativeButton(activity.getString(R.string.settings_biometric_prompt_use_pin), activity.mainExecutor) { _, _ ->
                        // Fallback to PIN in UI
                    }
                    .build()

                prompt.authenticate(
                    signal,
                    activity.mainExecutor,
                    object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: android.hardware.biometrics.BiometricPrompt.AuthenticationResult?) {
                            onSuccess()
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                            if (errorCode != android.hardware.biometrics.BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED &&
                                errorCode != android.hardware.biometrics.BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                            ) {
                                onError(errString?.toString() ?: activity.getString(R.string.settings_biometric_error_generic))
                            }
                        }

                        override fun onAuthenticationFailed() {
                            onError(activity.getString(R.string.settings_biometric_error_mismatch))
                        }
                    }
                )
                return signal
            } catch (e: Throwable) {
                e.printStackTrace()
                onError(activity.getString(R.string.settings_biometric_error_start))
            }
        }
        return null
    }
}

/**
 * 1. 숨김 모드 최초 비밀번호(숫자 PIN) 생성 다이얼로그
 */
@Composable
fun CreatePasswordDialog(
    onDismissRequest: () -> Unit,
    onPasswordCreated: (passwordHash: String) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val errorEnterPin = stringResource(R.string.settings_password_error_enter_pin)
    val errorMismatch = stringResource(R.string.settings_password_error_mismatch)

    AlertDialog(
        onDismissRequest = onDismissRequest,
        icon = {
            Icon(
                Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(stringResource(R.string.settings_password_create_title), fontWeight = FontWeight.Bold)
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.settings_password_create_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = password,
                    onValueChange = { input ->
                        password = input.filter { it.isDigit() }
                        errorMessage = null
                    },
                    label = { Text(stringResource(R.string.settings_password_new_pin)) },
                    placeholder = { Text(stringResource(R.string.settings_password_digits_only)) },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = null
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { input ->
                        confirmPassword = input.filter { it.isDigit() }
                        errorMessage = null
                    },
                    label = { Text(stringResource(R.string.settings_password_confirm_pin)) },
                    placeholder = { Text(stringResource(R.string.settings_password_digits_only)) },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    isError = errorMessage != null,
                    supportingText = {
                        if (errorMessage != null) {
                            Text(errorMessage!!, color = MaterialTheme.colorScheme.error)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (password.isEmpty()) {
                        errorMessage = errorEnterPin
                        return@TextButton
                    }
                    if (password != confirmPassword) {
                        errorMessage = errorMismatch
                        return@TextButton
                    }
                    onPasswordCreated(SecurityUtils.hashPassword(password))
                }
            ) {
                Text(stringResource(R.string.settings_password_create_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

/**
 * 2. 숨김 모드 해제 시 비밀번호 검증 & 지문 인증 다이얼로그
 */
@Composable
fun VerifyPasswordDialog(
    correctHash: String,
    onDismissRequest: () -> Unit,
    onSuccess: () -> Unit,
    onUpgradeHash: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val isBiometricAvailable = remember(context) { BiometricHelper.isBiometricAvailable(context) }
    var cancellationSignal by remember { mutableStateOf<CancellationSignal?>(null) }
    val errorIncorrect = stringResource(R.string.settings_password_error_incorrect)

    fun startBiometricAuth() {
        val act = context.findActivity()
        if (act != null && isBiometricAvailable) {
            cancellationSignal?.cancel()
            cancellationSignal = BiometricHelper.authenticate(
                activity = act,
                onSuccess = onSuccess,
                onError = { err -> errorMessage = err }
            )
        }
    }

    // 사용자가 '지문으로 바로 인증하기' 버튼을 직접 클릭할 때만 지문 인식을 시작함 (자동 팝업 제거)

    DisposableEffect(Unit) {
        onDispose {
            cancellationSignal?.cancel()
        }
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        icon = {
            Icon(
                Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(stringResource(R.string.settings_password_verify_title), fontWeight = FontWeight.Bold)
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (isBiometricAvailable) {
                    FilledTonalButton(
                        onClick = { startBiometricAuth() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp)
                    ) {
                        Icon(Icons.Filled.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_password_verify_fingerprint))
                    }

                    Text(
                        text = stringResource(R.string.settings_password_verify_or_pin),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                } else {
                    Text(
                        text = stringResource(R.string.settings_password_verify_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                }

                OutlinedTextField(
                    value = password,
                    onValueChange = { input ->
                        password = input.filter { it.isDigit() }
                        errorMessage = null
                    },
                    label = { Text(stringResource(R.string.settings_password_pin)) },
                    placeholder = { Text(stringResource(R.string.settings_password_keypad)) },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = null
                            )
                        }
                    },
                    isError = errorMessage != null,
                    supportingText = {
                        if (errorMessage != null) {
                            Text(errorMessage!!, color = MaterialTheme.colorScheme.error)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (SecurityUtils.verifyPassword(password, correctHash)) {
                        // 예전 형식(salt 없는 SHA-256)으로 저장돼 있으면 이번에 새 형식으로 바꿔 저장
                        if (SecurityUtils.isLegacyHash(correctHash)) onUpgradeHash(SecurityUtils.hashPassword(password))
                        onSuccess()
                    } else {
                        errorMessage = errorIncorrect
                    }
                }
            ) {
                Text(stringResource(R.string.confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

/**
 * 3. 설정에서 비밀번호 변경 다이얼로그 (숫자 PIN 전용)
 */
@Composable
fun ChangePasswordDialog(
    correctHash: String?,
    onDismissRequest: () -> Unit,
    onPasswordChanged: (newHash: String) -> Unit
) {
    var oldPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val errorCurrentMismatch = stringResource(R.string.settings_password_error_current_mismatch)
    val errorEnterNewPin = stringResource(R.string.settings_password_error_enter_new_pin)
    val errorNewMismatch = stringResource(R.string.settings_password_error_new_mismatch)

    AlertDialog(
        onDismissRequest = onDismissRequest,
        icon = {
            Icon(
                Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(stringResource(R.string.settings_password_change_title), fontWeight = FontWeight.Bold)
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (!correctHash.isNullOrBlank()) {
                    OutlinedTextField(
                        value = oldPassword,
                        onValueChange = { input ->
                            oldPassword = input.filter { it.isDigit() }
                            errorMessage = null
                        },
                        label = { Text(stringResource(R.string.settings_password_current_pin)) },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                OutlinedTextField(
                    value = newPassword,
                    onValueChange = { input ->
                        newPassword = input.filter { it.isDigit() }
                        errorMessage = null
                    },
                    label = { Text(stringResource(R.string.settings_password_new_pin)) },
                    placeholder = { Text(stringResource(R.string.settings_password_digits_only)) },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = null
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { input ->
                        confirmPassword = input.filter { it.isDigit() }
                        errorMessage = null
                    },
                    label = { Text(stringResource(R.string.settings_password_confirm_new_pin)) },
                    placeholder = { Text(stringResource(R.string.settings_password_digits_only)) },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    isError = errorMessage != null,
                    supportingText = {
                        if (errorMessage != null) {
                            Text(errorMessage!!, color = MaterialTheme.colorScheme.error)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (!correctHash.isNullOrBlank() && !SecurityUtils.verifyPassword(oldPassword, correctHash)) {
                        errorMessage = errorCurrentMismatch
                        return@TextButton
                    }
                    if (newPassword.isEmpty()) {
                        errorMessage = errorEnterNewPin
                        return@TextButton
                    }
                    if (newPassword != confirmPassword) {
                        errorMessage = errorNewMismatch
                        return@TextButton
                    }
                    onPasswordChanged(SecurityUtils.hashPassword(newPassword))
                }
            ) {
                Text(stringResource(R.string.settings_password_change_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
