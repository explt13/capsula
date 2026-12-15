package com.capsula.app.di

import android.content.Context
import com.capsula.app.data.local.CapsulaDatabase
import com.capsula.app.data.remote.AuthDataSource
import com.capsula.app.data.remote.CloudDataSource
import com.capsula.app.data.remote.FirebaseAuthDataSource
import com.capsula.app.data.remote.FirestoreDataSource
import com.capsula.app.data.remote.QuotesApiService
import com.capsula.app.data.remote.UnavailableAuthDataSource
import com.capsula.app.data.repository.AccountRepository
import com.capsula.app.data.repository.CapsuleRepository
import com.capsula.app.data.repository.OfflineCapsuleRepository
import com.capsula.app.data.repository.OfflineFirstQuoteRepository
import com.capsula.app.data.repository.QuoteRepository
import com.capsula.app.data.repository.SyncRepository
import com.capsula.app.domain.SystemTimeProvider
import com.capsula.app.domain.TimeProvider
import com.capsula.app.domain.tickerFlow
import com.capsula.app.work.WorkManagerScheduler
import com.capsula.app.work.WorkScheduler
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

// Устанавливает зависимости для всего приложения (ручной DI). Каждый объект создаётся один раз.
//
//   UI → ViewModel → Repository → локальный источник (Room DAO) и удалённые (Retrofit, Firebase Auth, Firestore)
class AppContainer(
    context: Context,
    val timeProvider: TimeProvider = SystemTimeProvider,
) {
    private val appContext = context.applicationContext

    // by lazy: база открывается при первом обращении, а не при старте приложения.
    private val database: CapsulaDatabase by lazy { CapsulaDatabase.build(appContext) }

    // Firebase настроен, только если при сборке был google-services.json (см. README).
    // Без него приложение работает в режиме гостя, а вход показывает понятную ошибку.
    private val isFirebaseConfigured: Boolean = FirebaseApp.getApps(appContext).isNotEmpty()

    val authDataSource: AuthDataSource by lazy {
        if (isFirebaseConfigured) FirebaseAuthDataSource(FirebaseAuth.getInstance()) else UnavailableAuthDataSource()
    }

    // Используется только вошедшим пользователем, а значит, только когда Firebase настроен.
    private val cloudDataSource: CloudDataSource by lazy {
        FirestoreDataSource(FirebaseFirestore.getInstance())
    }

    val workScheduler: WorkScheduler by lazy {
        WorkManagerScheduler(appContext, timeProvider) { authDataSource.currentUser.value != null }
    }

    val capsuleRepository: CapsuleRepository by lazy {
        OfflineCapsuleRepository(dao = database.capsuleDao(), timeProvider = timeProvider, workScheduler = workScheduler)
    }

    val syncRepository: SyncRepository by lazy {
        SyncRepository(
            dao = database.capsuleDao(),
            cloud = cloudDataSource,
            auth = authDataSource,
            workScheduler = workScheduler,
            timeProvider = timeProvider,
        )
    }

    val accountRepository: AccountRepository by lazy {
        AccountRepository(
            auth = authDataSource,
            cloud = cloudDataSource,
            capsuleRepository = capsuleRepository,
            workScheduler = workScheduler,
            timeProvider = timeProvider,
        )
    }

    val ticker: Flow<Long> = tickerFlow(timeProvider)

    // Retrofit для REST API с цитатами. Создаётся один раз на всё приложение.
    private val retrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(QuotesApiService.BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    private val quotesApiService: QuotesApiService by lazy {
        retrofit.create(QuotesApiService::class.java)
    }

    val quoteRepository: QuoteRepository by lazy {
        OfflineFirstQuoteRepository(api = quotesApiService, dao = database.quoteDao(), timeProvider = timeProvider)
    }
}
