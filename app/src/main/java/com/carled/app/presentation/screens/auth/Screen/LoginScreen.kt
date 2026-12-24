package com.carled.app.presentation.screens.auth.Screen

import com.carled.app.core.common.userMessage
import com.carled.app.core.common.userError
import com.carled.app.core.common.userText
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.carled.app.R
import com.carled.app.core.di.ServiceLocator
import com.carled.app.presentation.components.HardButton
import com.carled.app.presentation.components.HardCheckbox
import com.carled.app.presentation.components.HardTextField
import com.carled.app.presentation.components.KeyGlyph
import com.carled.app.presentation.components.PersonGlyph
import com.carled.app.presentation.components.SocialLoginBar
import com.carled.app.presentation.screens.auth.Model.ForgotPasswordViewModel
import com.carled.app.presentation.screens.auth.Model.LoginViewModel
import com.carled.app.presentation.screens.auth.Screen.ForgotPasswordScreen
import com.carled.app.presentation.screens.auth.Screen.LoginHero
import com.carled.app.presentation.screens.auth.State.LoginUiState
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.ErrorRed
import com.carled.app.presentation.theme.GreenDark
import com.carled.app.presentation.theme.Ink
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private val SocialProviders = listOf("Google")

@SuppressLint("LocalContextGetResourceValueCall")
@Composable
fun LoginScreen(
    viewModel: LoginViewModel,
    onLoginSuccess: () -> Unit,
    modifier: Modifier = Modifier,
    forgotPasswordViewModel: ForgotPasswordViewModel = remember {
        ForgotPasswordViewModel(
            forgotPasswordUseCase = ServiceLocator.forgotPasswordUseCase,
            resetPasswordUseCase = ServiceLocator.resetPasswordUseCase
        )
    }
) {
    val uiState by viewModel.uiState.collectAsState()
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val signInScope = rememberCoroutineScope()
    var showForgotPassword by remember { mutableStateOf(false) }

    val submit: () -> Unit = {
        focusManager.clearFocus()
        viewModel.submit(onSuccess = onLoginSuccess)
    }

    LoginScreenContent(
        state = uiState,
        onEmailChange = viewModel::onEmailChange,
        onPasswordChange = viewModel::onPasswordChange,
        onConfirmPasswordChange = viewModel::onConfirmPasswordChange,
        onRememberMeChange = viewModel::onRememberMeChange,
        onAcceptTermsChange = viewModel::onAcceptTermsChange,
        onSubmit = submit,
        onForgotPasswordClick = {
            forgotPasswordViewModel.reset()
            showForgotPassword = true
        },
        onToggleMode = viewModel::toggleMode,
        onSocialClick = { provider ->
            if (provider == "Google") {
                handleGoogleSignIn(
                    scope = signInScope,
                    context = context,
                    webClientId = context.getString(R.string.default_web_client_id),
                    onTokenReceived = { idToken, email ->
                        viewModel.loginWithGoogle(idToken, email, onSuccess = onLoginSuccess)
                    },
                    onError = { errorMessage ->
                        android.widget.Toast.makeText(
                            context,
                            userText(errorMessage, "Lỗi đăng nhập: $errorMessage"),
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                )
            }
        },
        onClose = {
            focusManager.clearFocus()
            context.findActivity()?.finish()
        },
        onAuthCodeChange = viewModel::onAuthCodeChange,
        onResendCode = viewModel::resendVerificationCode,
        onVerifySubmit = viewModel::submitVerifyEmail,
        onDismissVerifyDialog = viewModel::dismissVerifyDialog,
        modifier = modifier
    )

    if (showForgotPassword) {
        ForgotPasswordScreen(
            viewModel = forgotPasswordViewModel,
            onDismiss = { showForgotPassword = false },
            onPasswordResetSuccess = { email ->
                viewModel.notifyPasswordResetSuccess(email)
                showForgotPassword = false
            }
        )
    }
}

@Composable
private fun LoginScreenContent(
    state: LoginUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onRememberMeChange: (Boolean) -> Unit,
    onAcceptTermsChange: (Boolean) -> Unit,
    onSubmit: () -> Unit,
    onForgotPasswordClick: () -> Unit,
    onToggleMode: () -> Unit,
    onSocialClick: (String) -> Unit,
    onClose: () -> Unit,
    onAuthCodeChange: (String) -> Unit,
    onResendCode: () -> Unit,
    onVerifySubmit: () -> Unit,
    onDismissVerifyDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val moveFocusDown: () -> Unit = { focusManager.moveFocus(FocusDirection.Down) }
    val passwordIsLastField = !state.isRegisterMode

    _root_ide_package_.com.carled.app.presentation.screens.auth.AuthScaffold(
        heroTitle = "",
        windowTitle = if (state.isRegisterMode) "Đăng ký tài khoản" else "Đăng nhập",
        modifier = modifier,
        onClose = onClose,
        hero = { LoginHero() },
        footer = {
            SocialLoginBar(
                onProviderClick = onSocialClick,
                providers = SocialProviders,
                enabled = !state.isLoading
            )
        }
    ) {
        HardTextField(
            value = state.email,
            onValueChange = onEmailChange,
            label = "Email:",
            enabled = !state.isLoading,
            keyboardType = KeyboardType.Email,
            onImeAction = moveFocusDown,
            leadingIcon = { PersonGlyph() },
            modifier = Modifier.fillMaxWidth()
        )

        HardTextField(
            value = state.password,
            onValueChange = onPasswordChange,
            label = "Mật khẩu:",
            enabled = !state.isLoading,
            isPassword = true,
            imeAction = if (passwordIsLastField) ImeAction.Done else ImeAction.Next,
            onImeAction = if (passwordIsLastField) onSubmit else moveFocusDown,
            leadingIcon = { KeyGlyph(color = Ink) },
            modifier = Modifier.fillMaxWidth()
        )

        if (state.isRegisterMode) {
            HardTextField(
                value = state.confirmPassword,
                onValueChange = onConfirmPasswordChange,
                label = "Xác nhận mật khẩu:",
                enabled = !state.isLoading,
                isPassword = true,
                imeAction = ImeAction.Done,
                onImeAction = onSubmit,
                leadingIcon = { KeyGlyph(color = Ink) },
                modifier = Modifier.fillMaxWidth()
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HardCheckbox(
                    checked = state.rememberMe,
                    onCheckedChange = onRememberMeChange,
                    label = "Lưu thông tin đăng nhập",
                    enabled = !state.isLoading
                )
                HardCheckbox(
                    checked = state.acceptTerms,
                    onCheckedChange = onAcceptTermsChange,
                    label = "Chấp nhận điều khoản sử dụng",
                    enabled = !state.isLoading
                )
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                HardCheckbox(
                    checked = state.rememberMe,
                    onCheckedChange = onRememberMeChange,
                    label = "Ghi nhớ thông tin đăng nhập",
                    enabled = !state.isLoading
                )
                Text(
                    "Quên mật khẩu?",
                    color = GreenDark,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier.clickable(onClick = onForgotPasswordClick)
                )
            }
        }

        state.errorMessage?.let { Text(it, color = ErrorRed, fontSize = 13.sp) }
        state.successMessage?.let {
            Text(it, color = GreenDark, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }

        HardButton(
            text = if (state.isRegisterMode) "Đăng ký" else "Đăng nhập",
            onClick = onSubmit,
            loading = state.isLoading,
            textColor = Cream,
            shadowOffset = 0.dp,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .fillMaxWidth(0.5f)
                .widthIn(max = 160.dp)
        )

        Text(
            text = if (state.isRegisterMode) {
                "Đã có tài khoản? Đăng nhập ngay!"
            } else {
                "Không có tài khoản? Đăng ký ngay!"
            },
            color = GreenDark,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .clickable(onClick = onToggleMode)
        )
    }

    if (state.showVerifyDialog) {
        _root_ide_package_.com.carled.app.presentation.screens.auth.AuthCodeDialog(
            code = state.verificationCode,
            onCodeChange = onAuthCodeChange,
            onResend = onResendCode,
            onSignUp = onVerifySubmit,
            onDismiss = onDismissVerifyDialog,
            loading = state.isVerifying,
            error = state.verifyError
        )
    }
}

@Composable
private fun BoxScope.LoginHero() {
    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        Image(
            painter = painterResource(id = R.drawable.bg_image3),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun LoginScreenPreview() {
    LoginScreenContent(
        state = LoginUiState(
            errorMessage = "Sai email hoặc mật khẩu"
        ),
        onEmailChange = {}, onPasswordChange = {}, onConfirmPasswordChange = {},
        onRememberMeChange = {}, onAcceptTermsChange = {}, onSubmit = {},
        onForgotPasswordClick = {}, onToggleMode = {}, onSocialClick = {}, onClose = {},
        onAuthCodeChange = {}, onResendCode = {}, onVerifySubmit = {}, onDismissVerifyDialog = {}
    )
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun RegisterScreenPreview() {
    LoginScreenContent(
        state = LoginUiState(
            isRegisterMode = true
        ),
        onEmailChange = {}, onPasswordChange = {}, onConfirmPasswordChange = {},
        onRememberMeChange = {}, onAcceptTermsChange = {}, onSubmit = {},
        onForgotPasswordClick = {}, onToggleMode = {}, onSocialClick = {}, onClose = {},
        onAuthCodeChange = {}, onResendCode = {}, onVerifySubmit = {}, onDismissVerifyDialog = {}
    )
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun VerifyDialogPreview() {
    LoginScreenContent(
        state = LoginUiState(
            isRegisterMode = true,
            showVerifyDialog = true,
            verificationEmail = "demo@carled.vn"
        ),
        onEmailChange = {}, onPasswordChange = {}, onConfirmPasswordChange = {},
        onRememberMeChange = {}, onAcceptTermsChange = {}, onSubmit = {},
        onForgotPasswordClick = {}, onToggleMode = {}, onSocialClick = {}, onClose = {},
        onAuthCodeChange = {}, onResendCode = {}, onVerifySubmit = {}, onDismissVerifyDialog = {}
    )
}

private const val GOOGLE_SIGN_IN_FAILED = "Chưa đăng nhập được bằng Google. Hãy thử lại."

private fun handleGoogleSignIn(
    scope: CoroutineScope,
    context: Context,
    webClientId: String,
    onTokenReceived: (idToken: String, email: String) -> Unit,
    onError: (String) -> Unit
) {
    val credentialManager = CredentialManager.create(context)

    val googleIdOption = GetSignInWithGoogleOption.Builder(webClientId).build()

    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val result: GetCredentialResponse = credentialManager.getCredential(
                context = context,
                request = request
            )

            val credential = result.credential
            if (credential is androidx.credentials.CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                // .id is the Google account's email. We need it (not just the idToken) so
                // that if the backend reports this account as unverified, the resulting
                // AuthCodeDialog knows which address to show/resend the code to — the
                // login form's email field is typically blank during a Google sign-in.
                onTokenReceived(googleIdTokenCredential.idToken, googleIdTokenCredential.id)
            } else {
                onError(userError(GOOGLE_SIGN_IN_FAILED, "Unexpected credential type received."))
            }
        } catch (_: GetCredentialCancellationException) {
            // The system picker closed without returning a credential (user backed out,
            // dismissed it, or found no eligible account). This used to exit silently
            // with no log and no toast, which is indistinguishable from "the button did
            // nothing" when watching logcat.
            android.util.Log.w("GoogleSignIn", "Credential Manager returned no credential (cancelled or no account)")
            return@launch
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Any other failure (bad webClientId / audience mismatch, network error,
            // GoogleIdTokenCredential parsing failure, etc). Logged with the full
            // exception so the real cause shows up in logcat instead of only as a
            // brief toast that's easy to miss.
            android.util.Log.e("GoogleSignIn", "Google sign-in failed", e)
            onError(e.userMessage(GOOGLE_SIGN_IN_FAILED))
        }
    }
}