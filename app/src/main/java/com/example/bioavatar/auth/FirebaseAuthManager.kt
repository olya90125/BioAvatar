package com.example.bioavatar.auth

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException

class FirebaseAuthManager {
    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()

    // Таймаут для операций (15 секунд)
    private val OPERATION_TIMEOUT = 15000L

    val currentUser: FirebaseUser?
        get() = auth.currentUser

    val isUserLoggedIn: Boolean
        get() = auth.currentUser != null

    // Проверка интернета
    fun isNetworkAvailable(context: Context): Boolean {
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

    // Регистрация с таймаутом
    suspend fun register(email: String, password: String, name: String, context: Context): Result<FirebaseUser> {
        Log.d("FirebaseAuth", "==========================================")
        Log.d("FirebaseAuth", "=== НАЧАЛО РЕГИСТРАЦИИ ===")
        Log.d("FirebaseAuth", "Email: $email")
        Log.d("FirebaseAuth", "Name: $name")
        Log.d("FirebaseAuth", "Password length: ${password.length}")

        return try {
            // Проверка интернета
            if (!isNetworkAvailable(context)) {
                Log.e("FirebaseAuth", "❌ Нет подключения к интернету!")
                return Result.failure(Exception("Нет подключения к интернету"))
            }
            Log.d("FirebaseAuth", "✅ Интернет есть")

            // Регистрация с таймаутом
            Log.d("FirebaseAuth", "⏳ Вызываем createUserWithEmailAndPassword...")
            val result = withTimeout(OPERATION_TIMEOUT) {
                auth.createUserWithEmailAndPassword(email, password).await()
            }

            val user = result.user ?: throw Exception("Ошибка создания пользователя")
            Log.d("FirebaseAuth", "✅ Пользователь создан: ${user.uid}")

            // Обновляем имя профиля
            Log.d("FirebaseAuth", "⏳ Обновляем имя профиля...")
            withTimeout(OPERATION_TIMEOUT) {
                val profileUpdates = UserProfileChangeRequest.Builder()
                    .setDisplayName(name)
                    .build()
                user.updateProfile(profileUpdates).await()
            }
            Log.d("FirebaseAuth", "✅ Имя обновлено: $name")

            // Создаём документ пользователя в Firestore
            Log.d("FirebaseAuth", "⏳ Создаём документ в Firestore...")
            val userData = hashMapOf(
                "userId" to user.uid,
                "name" to name,
                "email" to email,
                "totalXP" to 0,
                "level" to 1,
                "createdAt" to com.google.firebase.Timestamp.now(),
                "lastLogin" to com.google.firebase.Timestamp.now(),
                "bestStreak" to 0
            )

            withTimeout(OPERATION_TIMEOUT) {
                firestore.collection("users")
                    .document(user.uid)
                    .set(userData)
                    .await()
            }

            Log.d("FirebaseAuth", "✅ Документ создан")
            Log.d("FirebaseAuth", "=== РЕГИСТРАЦИЯ УСПЕШНА! ===")
            Log.d("FirebaseAuth", "==========================================")
            Result.success(user)
        } catch (e: TimeoutCancellationException) {
            Log.e("FirebaseAuth", "❌ ТАЙМАУТ РЕГИСТРАЦИИ (${OPERATION_TIMEOUT}ms)")
            Result.failure(Exception("Превышено время ожидания. Проверьте интернет-соединение."))
        } catch (e: Exception) {
            Log.e("FirebaseAuth", "❌ ОШИБКА РЕГИСТРАЦИИ: ${e.message}", e)
            Result.failure(e)
        }
    }

    // Вход с таймаутом
    suspend fun login(email: String, password: String, context: Context): Result<FirebaseUser> {
        Log.d("FirebaseAuth", "==========================================")
        Log.d("FirebaseAuth", "=== НАЧАЛО ВХОДА ===")
        Log.d("FirebaseAuth", "Email: $email")
        Log.d("FirebaseAuth", "Password length: ${password.length}")

        return try {
            // Проверка интернета
            if (!isNetworkAvailable(context)) {
                Log.e("FirebaseAuth", "❌ Нет подключения к интернету!")
                return Result.failure(Exception("Нет подключения к интернету"))
            }
            Log.d("FirebaseAuth", "✅ Интернет есть")

            Log.d("FirebaseAuth", "⏳ Вызываем signInWithEmailAndPassword...")
            val result = withTimeout(OPERATION_TIMEOUT) {
                auth.signInWithEmailAndPassword(email, password).await()
            }

            val user = result.user ?: throw Exception("Ошибка входа")
            Log.d("FirebaseAuth", "✅ Вход выполнен: ${user.uid}")

            // Обновляем время последнего входа (не критично, если не обновится)
            try {
                withTimeout(OPERATION_TIMEOUT) {
                    firestore.collection("users")
                        .document(user.uid)
                        .update("lastLogin", com.google.firebase.Timestamp.now())
                        .await()
                }
                Log.d("FirebaseAuth", "✅ lastLogin обновлён")
            } catch (e: Exception) {
                Log.w("FirebaseAuth", "⚠️ Не удалось обновить lastLogin", e)
            }

            Log.d("FirebaseAuth", "=== ВХОД УСПЕШЕН! ===")
            Log.d("FirebaseAuth", "==========================================")
            Result.success(user)
        } catch (e: TimeoutCancellationException) {
            Log.e("FirebaseAuth", "❌ ТАЙМАУТ ВХОДА (${OPERATION_TIMEOUT}ms)")
            Result.failure(Exception("Превышено время ожидания. Проверьте интернет-соединение."))
        } catch (e: Exception) {
            Log.e("FirebaseAuth", "❌ ОШИБКА ВХОДА: ${e.message}", e)
            Result.failure(e)
        }
    }

    // Выход
    fun logout(): Result<Unit> {
        return try {
            auth.signOut()
            Log.d("FirebaseAuth", "👋 Выход выполнен")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("FirebaseAuth", "Logout error", e)
            Result.failure(e)
        }
    }

    // Обновление профиля
    suspend fun updateProfile(name: String, avatarUrl: String?): Result<Unit> {
        return try {
            val user = currentUser ?: throw Exception("Пользователь не авторизован")

            val profileUpdates = UserProfileChangeRequest.Builder()
                .setDisplayName(name)
                .build()
            user.updateProfile(profileUpdates).await()

            val updates = mutableMapOf<String, Any>("name" to name)
            avatarUrl?.let { updates["avatarUrl"] = it }

            firestore.collection("users")
                .document(user.uid)
                .update(updates)
                .await()

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Получение данных пользователя из Firestore
    suspend fun getUserData(): Result<Map<String, Any>> {
        return try {
            val user = currentUser ?: throw Exception("Пользователь не авторизован")
            Log.d("FirebaseAuth", "📥 Загружаем данные пользователя")

            val document = firestore.collection("users")
                .document(user.uid)
                .get()
                .await()

            val data = document.data ?: emptyMap()
            Log.d("FirebaseAuth", "✅ Данные загружены: ${data.size} полей")
            Result.success(data)
        } catch (e: Exception) {
            Log.e("FirebaseAuth", "Get user data error", e)
            Result.failure(e)
        }
    }
}