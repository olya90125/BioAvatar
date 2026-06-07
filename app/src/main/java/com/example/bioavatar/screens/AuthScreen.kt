package com.example.bioavatar.screens

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Log
import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.bioavatar.R
import com.example.bioavatar.auth.FirebaseAuthManager
import com.example.bioavatar.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    onLoginSuccess: () -> Unit,
    authManager: FirebaseAuthManager = FirebaseAuthManager()
) {
    val context = LocalContext.current
    var isLoginMode by remember { mutableStateOf(true) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var passwordVisible by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()

    // Проверка интернета
    fun isNetworkAvailable(): Boolean {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val network = connectivityManager.activeNetwork ?: return false
            val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
            return when {
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> true
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> true
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> true
                else -> false
            }
        } else {
            @Suppress("DEPRECATION")
            val networkInfo = connectivityManager.activeNetworkInfo ?: return false
            @Suppress("DEPRECATION")
            return networkInfo.isConnected
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(DeepSpace, CardDark)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Анимированный логотип
            AnimatedContent(
                targetState = isLoginMode,
                transitionSpec = {
                    fadeIn() + slideInVertically() togetherWith
                            fadeOut() + slideOutVertically()
                }
            ) { isLogin ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(modifier = Modifier.height(60.dp))

                    Box(
                        modifier = Modifier
                            .size(120.dp)
                            .clip(CircleShape)
                            .background(
                                brush = Brush.radialGradient(
                                    colors = listOf(AccentPurple.copy(alpha = 0.3f), Color.Transparent)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.my_avatar),
                            contentDescription = "Logo",
                            modifier = Modifier
                                .size(80.dp)
                                .clip(CircleShape)
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Text(
                        text = if (isLogin) "С возвращением!" else "Создать аккаунт",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextWhite
                    )

                    Text(
                        text = if (isLogin) "Войди, чтобы продолжить" else "Начни свой путь к здоровью",
                        fontSize = 14.sp,
                        color = TextDim,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(48.dp))

            // Форма ввода
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = CardGray.copy(alpha = 0.8f)),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Поле Email
                    OutlinedTextField(
                        value = email,
                        onValueChange = {
                            email = it
                            errorMessage = null
                        },
                        label = { Text("Email") },
                        leadingIcon = { Icon(Icons.Default.Email, null, tint = AccentPurple) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentPurple,
                            focusedLabelColor = AccentPurple
                        ),
                        isError = errorMessage != null,
                        enabled = !isLoading
                    )

                    // Поле Пароль
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            errorMessage = null
                        },
                        label = { Text("Пароль") },
                        leadingIcon = { Icon(Icons.Default.Lock, null, tint = AccentPurple) },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    null,
                                    tint = TextDim
                                )
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentPurple,
                            focusedLabelColor = AccentPurple
                        ),
                        isError = errorMessage != null,
                        enabled = !isLoading
                    )

                    // Поле Имя (только для регистрации)
                    AnimatedVisibility(
                        visible = !isLoginMode,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = {
                                name = it
                                errorMessage = null
                            },
                            label = { Text("Имя") },
                            leadingIcon = { Icon(Icons.Default.Person, null, tint = AccentPurple) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AccentPurple,
                                focusedLabelColor = AccentPurple
                            ),
                            enabled = !isLoading
                        )
                    }

                    // Ошибка
                    if (errorMessage != null) {
                        Text(
                            text = errorMessage!!,
                            color = AccentPink,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Кнопка действия
                    Button(
                        onClick = {
                            scope.launch {
                                Log.d("AuthScreen", "==========================================")
                                Log.d("AuthScreen", "=== КНОПКА НАЖАТА ===")
                                Log.d("AuthScreen", "Режим: ${if (isLoginMode) "ВХОД" else "РЕГИСТРАЦИЯ"}")
                                Log.d("AuthScreen", "Email: $email")
                                Log.d("AuthScreen", "Пароль: ${if (password.isNotEmpty()) "заполнен (${password.length} симв.)" else "пустой"}")

                                isLoading = true
                                errorMessage = null

                                // Проверка интернета
                                if (!isNetworkAvailable()) {
                                    Log.e("AuthScreen", "❌ НЕТ ИНТЕРНЕТА!")
                                    errorMessage = "Нет подключения к интернету"
                                    isLoading = false
                                    return@launch
                                }
                                Log.d("AuthScreen", "✅ Интернет есть")

                                val result = if (isLoginMode) {
                                    if (email.isBlank() || password.isBlank()) {
                                        Log.e("AuthScreen", "❌ Пустые поля")
                                        errorMessage = "Заполните все поля"
                                        isLoading = false
                                        return@launch
                                    }
                                    Log.d("AuthScreen", "⏳ Вызываем authManager.login...")
                                    authManager.login(email, password, context)
                                } else {
                                    if (email.isBlank() || password.isBlank() || name.isBlank()) {
                                        Log.e("AuthScreen", "❌ Пустые поля")
                                        errorMessage = "Заполните все поля"
                                        isLoading = false
                                        return@launch
                                    }
                                    if (password.length < 6) {
                                        Log.e("AuthScreen", "❌ Пароль слишком короткий")
                                        errorMessage = "Пароль должен быть не менее 6 символов"
                                        isLoading = false
                                        return@launch
                                    }
                                    Log.d("AuthScreen", "⏳ Вызываем authManager.register...")
                                    authManager.register(email, password, name, context)
                                }

                                result.onSuccess { user ->
                                    Log.d("AuthScreen", "✅ УСПЕХ! Пользователь: ${user.email}")
                                    isLoading = false
                                    onLoginSuccess()
                                }.onFailure { exception ->
                                    Log.e("AuthScreen", "❌ ОШИБКА: ${exception.message}")
                                    isLoading = false
                                    errorMessage = when {
                                        exception.message?.contains("email") == true -> "Неверный email"
                                        exception.message?.contains("password") == true -> "Неверный пароль"
                                        exception.message?.contains("already in use") == true -> "Email уже используется"
                                        exception.message?.contains("internet") == true -> "Нет подключения к интернету"
                                        exception.message?.contains("таймаут") == true -> "Превышено время ожидания. Проверьте интернет."
                                        exception.message?.contains("network") == true -> "Сетевая ошибка. Проверьте интернет."
                                        else -> "Ошибка: ${exception.message}"
                                    }
                                }
                                Log.d("AuthScreen", "==========================================")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentPurple,
                            disabledContainerColor = CardGray
                        ),
                        enabled = !isLoading
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = TextWhite,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(
                                if (isLoginMode) "Войти" else "Зарегистрироваться",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Переключение режима
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isLoginMode) "Нет аккаунта?" else "Уже есть аккаунт?",
                    color = TextDim,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isLoginMode) "Создать" else "Войти",
                    color = AccentPurple,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable {
                        isLoginMode = !isLoginMode
                        errorMessage = null
                        email = ""
                        password = ""
                        name = ""
                    }
                )
            }
        }
    }
}