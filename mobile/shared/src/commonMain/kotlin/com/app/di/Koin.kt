package com.app.di

import com.app.data.network.ApiService
import com.app.data.network.KtorApiService
import com.app.data.network.SecureStorage
import com.app.data.network.TokenStorage
import com.app.data.network.appJson
import com.app.data.network.createHttpClient
import com.app.data.network.createSecureStorage
import com.app.presentation.viewmodels.AuthViewModel
import com.app.presentation.viewmodels.CartViewModel
import com.app.presentation.viewmodels.CheckoutViewModel
import com.app.presentation.viewmodels.GalleryViewModel
import com.app.presentation.viewmodels.HomeViewModel
import com.app.presentation.viewmodels.NotificationsViewModel
import com.app.presentation.viewmodels.OnboardingViewModel
import com.app.presentation.viewmodels.OrderHistoryViewModel
import com.app.presentation.viewmodels.PhotoUploadViewModel
import com.app.presentation.viewmodels.PresetDetailsViewModel
import com.app.presentation.viewmodels.PresetSelectionViewModel
import com.app.presentation.viewmodels.ProcessingViewModel
import com.app.presentation.viewmodels.ProductViewModel
import com.app.presentation.viewmodels.ProfileEditViewModel
import com.app.presentation.viewmodels.ProfileViewModel
import com.app.presentation.viewmodels.RefineSettingsViewModel
import com.app.presentation.viewmodels.ResultViewModel
import com.app.presentation.viewmodels.SplashViewModel
import com.app.presentation.viewmodels.SubscriptionsViewModel
import com.app.data.repository.AuthRepositoryImpl
import com.app.data.repository.BillingRepositoryImpl
import com.app.data.repository.DesignRepositoryImpl
import com.app.data.repository.NotificationRepositoryImpl
import com.app.data.repository.OrderRepositoryImpl
import com.app.data.repository.PresetRepositoryImpl
import com.app.data.repository.ProductRepositoryImpl
import com.app.data.cache.ProductCache
import com.app.data.cache.db.DesignGenDatabase
import com.app.data.cache.db.SqlDriverFactory
import com.app.domain.repository.AuthRepository
import com.app.domain.repository.BillingRepository
import com.app.domain.repository.DesignRepository
import com.app.domain.repository.NotificationRepository
import com.app.domain.repository.OrderRepository
import com.app.domain.repository.PresetRepository
import com.app.domain.repository.ProductRepository
import io.ktor.client.HttpClient
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.module

/** Сетевой слой + токены + JSON + WebSocket + SQLDelight. */
val networkModule = module {
    single<SecureStorage> { createSecureStorage() }
    single { TokenStorage(get()) }
    single { com.app.data.network.TaskStorage() }
    single { appJson }
    single { createHttpClient(get(), get()) }
    single<ApiService> { KtorApiService(get(), get()) }
    single { com.app.data.network.ProgressWebSocket(get(), get(), get()) }
    single<com.app.presentation.analytics.AnalyticsService> { com.app.presentation.analytics.NoOpAnalyticsService() }
    single<com.app.utils.ImageCompressor> { com.app.utils.createImageCompressor() }
    single<com.app.presentation.push.PushNotificationService> { com.app.presentation.push.createPushNotificationService() }
    single<com.app.presentation.purchase.PurchaseService> { com.app.presentation.purchase.createPurchaseService() }
    single { DesignGenDatabase(SqlDriverFactory().createDriver()) }
    single { ProductCache(get()) }
}

/** Репозитории (domain-интерфейсы → data-реализации). */
val repositoryModule = module {
    single<AuthRepository> { AuthRepositoryImpl(get(), get(), get()) }
    single<BillingRepository> { BillingRepositoryImpl(get()) }
    single<DesignRepository> { DesignRepositoryImpl(get()) }
    single<OrderRepository> { OrderRepositoryImpl(get()) }
    single<PresetRepository> { PresetRepositoryImpl(get()) }
    single<ProductRepository> { ProductRepositoryImpl(get(), get()) }
    single<NotificationRepository> { NotificationRepositoryImpl(get()) }
}

/**
 * ViewModel-модуль. ViewModels регистрируются через [factoryOf] — конструкторы резолвятся автоматически.
 * @see com.app.presentation.viewmodels
 */
val viewModelModule = module {
    factoryOf(::SplashViewModel)
    factoryOf(::OnboardingViewModel)
    factoryOf(::AuthViewModel)
    factoryOf(::HomeViewModel)
    factoryOf(::PresetSelectionViewModel)
    factoryOf(::PhotoUploadViewModel)
    factoryOf(::RefineSettingsViewModel)
    factoryOf(::ProcessingViewModel)
    factoryOf(::ResultViewModel)
    factoryOf(::GalleryViewModel)
    factoryOf(::CartViewModel)
    factoryOf(::CheckoutViewModel)
    factoryOf(::ProfileViewModel)
    factoryOf(::ProfileEditViewModel)
    factoryOf(::SubscriptionsViewModel)
    factoryOf(::NotificationsViewModel)
    factoryOf(::ProductViewModel)
    factoryOf(::OrderHistoryViewModel)
    factoryOf(::PresetDetailsViewModel)
}

/** Инициализация Koin для платформ. */
fun initKoin() {
    startKoin {
        modules(networkModule, repositoryModule, viewModelModule)
    }
}
