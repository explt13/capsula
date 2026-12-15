package com.capsula.app.data.remote

import com.capsula.app.data.model.AuthUser
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

// Вход по почте и паролю через Firebase Authentication.
class FirebaseAuthDataSource(
    private val auth: FirebaseAuth,
) : AuthDataSource {

    override val isAvailable: Boolean = true

    private val _currentUser = MutableStateFlow(auth.currentUser?.toAuthUser())
    override val currentUser: StateFlow<AuthUser?> = _currentUser.asStateFlow()

    init {
        // Слушатель вызывается при входе, выходе и когда сессия становится недействительной.
        auth.addAuthStateListener { firebaseAuth ->
            _currentUser.value = firebaseAuth.currentUser?.toAuthUser()
        }
    }

    override suspend fun signUp(email: String, password: String): AuthUser = call {
        val result = auth.createUserWithEmailAndPassword(email, password).await()
        checkNotNull(result.user).toAuthUser()
    }

    override suspend fun signIn(email: String, password: String): AuthUser = call {
        val result = auth.signInWithEmailAndPassword(email, password).await()
        checkNotNull(result.user).toAuthUser()
    }

    override fun signOut() {
        auth.signOut()
    }

    // Переводит исключения Firebase в сообщения для пользователя.
    private suspend fun call(block: suspend () -> AuthUser): AuthUser =
        try {
            block().also { _currentUser.value = it }
        } catch (e: FirebaseAuthWeakPasswordException) {
            throw AuthException("The password is too weak. Use at least 6 characters.", e)
        } catch (e: FirebaseAuthUserCollisionException) {
            throw AuthException("An account with this email already exists. Try signing in.", e)
        } catch (e: FirebaseAuthInvalidUserException) {
            throw AuthException("No account found for this email, or it was disabled.", e)
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            throw AuthException("Wrong email or password.", e)
        } catch (e: FirebaseNetworkException) {
            throw AuthException("No internet connection. Check your network and try again.", e)
        } catch (e: FirebaseTooManyRequestsException) {
            throw AuthException("Too many attempts. Please wait a minute and try again.", e)
        } catch (e: FirebaseAuthException) {
            throw AuthException("Authentication failed (${e.errorCode}). Please try again.", e)
        }
}

private fun FirebaseUser.toAuthUser(): AuthUser = AuthUser(id = uid, email = email.orEmpty())

// Используется, если Firebase не настроен (нет google-services.json): вход недоступен, гостевой режим работает.
class UnavailableAuthDataSource : AuthDataSource {
    override val isAvailable: Boolean = false
    override val currentUser: StateFlow<AuthUser?> = MutableStateFlow(null)

    override suspend fun signUp(email: String, password: String): AuthUser = throw notConfigured()

    override suspend fun signIn(email: String, password: String): AuthUser = throw notConfigured()

    override fun signOut() = Unit

    private fun notConfigured() =
        AuthException("Accounts are not set up in this build: google-services.json is missing (see README).")
}
