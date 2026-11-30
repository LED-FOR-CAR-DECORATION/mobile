package com.carled.app.presentation.screens.auth.Screen

import androidx.compose.runtime.Composable
import com.carled.app.presentation.screens.auth.Model.LoginViewModel

@Composable
fun MirageLoginScreen(vm: LoginViewModel, success: () -> Unit) {
    LoginScreen(viewModel = vm, onLoginSuccess = success)
}