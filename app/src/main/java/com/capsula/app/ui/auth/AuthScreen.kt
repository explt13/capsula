package com.capsula.app.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.capsula.app.domain.AuthValidation
import com.capsula.app.ui.AppViewModelProvider
import com.capsula.app.ui.components.ObserveAsEvents
import com.capsula.app.ui.theme.CapsulaTheme

// Экран входа и регистрации. После успешного входа закрывается и возвращает на профиль.
@Composable
fun AuthScreen(
    onBack: () -> Unit,
    onSignedIn: () -> Unit,
    viewModel: AuthViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    ObserveAsEvents(viewModel.signedIn) { onSignedIn() }

    AuthContent(
        uiState = uiState,
        onBack = onBack,
        onNameChange = viewModel::onNameChange,
        onEmailChange = viewModel::onEmailChange,
        onPasswordChange = viewModel::onPasswordChange,
        onConfirmChange = viewModel::onConfirmChange,
        onSubmit = viewModel::submit,
        onToggleMode = viewModel::toggleMode,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthContent(
    uiState: AuthUiState,
    onBack: () -> Unit,
    onNameChange: (String) -> Unit,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onConfirmChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onToggleMode: () -> Unit,
) {
    val isSignUp = uiState.mode == AuthMode.SIGN_UP
    val enabled = !uiState.isLoading

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isSignUp) "Create account" else "Sign in") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (isSignUp) {
                    "Create an account to keep a cloud copy of your capsules and open them on any phone."
                } else {
                    "Welcome back. Your capsules will be restored from the cloud."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (isSignUp) {
                AuthTextField(
                    value = uiState.name,
                    onValueChange = onNameChange,
                    label = "Name",
                    error = uiState.validation.nameError,
                    enabled = enabled,
                )
            }
            AuthTextField(
                value = uiState.email,
                onValueChange = onEmailChange,
                label = "Email",
                error = uiState.validation.emailError,
                enabled = enabled,
                keyboardType = KeyboardType.Email,
            )
            AuthTextField(
                value = uiState.password,
                onValueChange = onPasswordChange,
                label = "Password",
                error = uiState.validation.passwordError,
                enabled = enabled,
                isPassword = true,
                isLast = !isSignUp,
                onDone = onSubmit,
            )
            if (isSignUp) {
                AuthTextField(
                    value = uiState.confirmPassword,
                    onValueChange = onConfirmChange,
                    label = "Repeat password",
                    error = uiState.validation.confirmError,
                    enabled = enabled,
                    isPassword = true,
                    isLast = true,
                    onDone = onSubmit,
                )
            }

            // Ошибка от сервера: неверный пароль, почта уже занята, нет интернета…
            if (uiState.errorMessage != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = uiState.errorMessage,
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Button(onClick = onSubmit, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                if (uiState.isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Text(if (isSignUp) "Create account" else "Sign in")
                }
            }
            TextButton(onClick = onToggleMode, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                Text(if (isSignUp) "Already have an account? Sign in" else "New here? Create an account")
            }
        }
    }
}

// Переиспользуемое поле формы: подпись, текст ошибки под полем, скрытие пароля, кнопка Next/Done на клавиатуре.
@Composable
private fun AuthTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    error: String?,
    enabled: Boolean,
    keyboardType: KeyboardType = KeyboardType.Text,
    isPassword: Boolean = false,
    isLast: Boolean = false,
    onDone: () -> Unit = {},
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        enabled = enabled,
        singleLine = true,
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (isPassword) KeyboardType.Password else keyboardType,
            imeAction = if (isLast) ImeAction.Done else ImeAction.Next,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Preview(showSystemUi = true)
@Composable
private fun SignUpPreview() {
    CapsulaTheme {
        AuthContent(
            uiState = AuthUiState(
                mode = AuthMode.SIGN_UP,
                email = "me@",
                validation = AuthValidation(emailError = "This doesn't look like an email address"),
            ),
            onBack = {},
            onNameChange = {},
            onEmailChange = {},
            onPasswordChange = {},
            onConfirmChange = {},
            onSubmit = {},
            onToggleMode = {},
        )
    }
}
