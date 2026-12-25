package com.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.koinInject
import com.app.domain.repository.NotificationRepository
import androidx.navigation.NavHostController
import androidx.navigation.NavUri
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navDeepLink
import com.app.presentation.screens.error.UpdateAvailableScreen
import androidx.navigation.toRoute
import com.app.presentation.components.BottomTabBar
import com.app.presentation.components.TabItem
import com.app.presentation.screens.auth.LoginScreen
import com.app.presentation.screens.auth.PasswordResetScreen
import com.app.presentation.screens.auth.SignUpScreen
import com.app.presentation.screens.cart.CartScreen
import com.app.presentation.screens.cart.ProductScreen
import com.app.presentation.screens.checkout.CheckoutScreen
import com.app.presentation.screens.checkout.OrderConfirmedScreen
import com.app.presentation.screens.checkout.PaymentProcessingScreen
import com.app.presentation.screens.error.NoConnectionScreen
import com.app.presentation.screens.error.NotFoundScreen
import com.app.presentation.screens.gallery.GalleryScreen
import com.app.presentation.screens.generation.PhotoUploadScreen
import com.app.presentation.screens.generation.ProcessingScreen
import com.app.presentation.screens.generation.RefineSettingsScreen
import com.app.presentation.screens.generation.ResultScreen
import com.app.presentation.screens.home.HomeScreen
import com.app.presentation.screens.notifications.NotificationsScreen
import com.app.presentation.screens.onboarding.OnboardingScreen
import com.app.presentation.screens.presets.InspirationGalleryScreen
import com.app.presentation.screens.presets.PresetDetailsScreen
import com.app.presentation.screens.presets.PresetSelectionScreen
import com.app.presentation.screens.legal.PrivacyPolicyScreen
import com.app.presentation.screens.legal.TermsOfServiceScreen
import com.app.presentation.screens.profile.HelpScreen
import com.app.presentation.screens.profile.HowToScreen
import com.app.presentation.screens.profile.JuridicalScreen
import com.app.presentation.screens.profile.ProfileEditScreen
import com.app.presentation.screens.profile.ProfileScreen
import com.app.presentation.screens.profile.OrderHistoryScreen
import com.app.presentation.push.PushNotificationService
import com.app.presentation.screens.splash.SplashScreen
import com.app.presentation.screens.subscriptions.SubscriptionActiveScreen
import com.app.presentation.screens.subscriptions.SubscriptionPaymentScreen
import com.app.presentation.screens.subscriptions.SubscriptionsScreen
import com.app.presentation.theme.AppTheme
import kotlinx.serialization.Serializable

// Type-safe navigation destinations
@Serializable object SplashDest
@Serializable object OnboardingDest
@Serializable object LoginDest
@Serializable object SignUpDest
@Serializable object PasswordResetDest
@Serializable object HomeDest
@Serializable object PresetSelectionDest
@Serializable data class PresetDetailsDest(val slug: String)
@Serializable data class InspirationGalleryDest(val slug: String)
@Serializable data class PhotoUploadDest(val presetSlug: String?)
@Serializable data class RefineSettingsDest(val imagePath: String, val presetSlug: String? = null)
@Serializable data class ProcessingDest(val taskId: String)
@Serializable data class ResultDest(val taskId: String)
@Serializable object GalleryDest
@Serializable data class ProductDest(val productId: String)
@Serializable object CartDest
@Serializable data class CheckoutDest(val orderId: String)
@Serializable data class PaymentProcessingDest(val orderId: String)
@Serializable data class OrderConfirmedDest(val orderId: String)
@Serializable object OrderHistoryDest
@Serializable object ProfileDest
@Serializable object ProfileEditDest
@Serializable object SubscriptionsDest
@Serializable data class SubscriptionPaymentDest(val plan: String)
@Serializable object SubscriptionActiveDest
@Serializable object NotificationsDest
@Serializable object HelpDest
@Serializable object HowtoDest
@Serializable object JuridicalDest
@Serializable object TermsOfServiceDest
@Serializable object PrivacyPolicyDest
@Serializable object NoConnectionDest
@Serializable object NotFoundDest
@Serializable object UpdateAvailableDest

private val bottomBarRoutes = setOf(
    HomeDest::class, PresetSelectionDest::class, GalleryDest::class, ProfileDest::class,
)

private fun routeOf(dest: Any): String = dest::class.qualifiedName ?: ""

@Composable
fun App() {
    AppTheme {
        val navController: NavHostController = rememberNavController()
        val backStack by navController.currentBackStackEntryAsState()
        val currentDestination = backStack?.destination
        val currentRoute = currentDestination?.route ?: routeOf(SplashDest)
        val showBottomBar = bottomBarRoutes.any { it.qualifiedName == currentRoute }

        // Refresh-токен отозван (выход со всех устройств, сброс пароля, истёк срок) - возвращаем на вход,
        // а не оставляем пользователя на экранах, где каждый запрос падает.
        val tokenStorage: com.app.data.network.TokenStorage = koinInject()
        LaunchedEffect(Unit) {
            tokenStorage.sessionExpired.collect {
                navController.navigate(LoginDest) { popUpTo(navController.graph.id) { inclusive = true } }
            }
        }

        val notificationRepository: NotificationRepository = koinInject()
        val unreadCount by notificationRepository.unreadCount.collectAsStateWithLifecycle()
        LaunchedEffect(Unit) { runCatching { notificationRepository.getUnreadCount() } }

        // A push received while foregrounded doesn't otherwise touch the notification inbox -
        // re-fetch so the unread badge reflects it immediately rather than waiting for the next
        // natural fetch (e.g. reopening the Notifications screen).
        val pushNotificationService: PushNotificationService = koinInject()
        LaunchedEffect(Unit) {
            pushNotificationService.incomingPush.collect { runCatching { notificationRepository.getUnreadCount() } }
        }

        // Android resolves interiorai:// links straight through the navDeepLink declared below
        // via its manifest intent-filter - no code needed here. iOS has no such built-in bridge
        // (see DeepLinkDispatcher's kdoc), so this forwards whatever URL iOSApp.swift's
        // .onOpenURL handed off into the same nav graph, covering both platforms with one path.
        val pendingDeepLink by DeepLinkDispatcher.pending.collectAsStateWithLifecycle()
        LaunchedEffect(pendingDeepLink) {
            pendingDeepLink?.let { url ->
                navController.navigate(NavUri(url))
                DeepLinkDispatcher.consume()
            }
        }

        Scaffold(
            modifier = Modifier.safeDrawingPadding(),
            bottomBar = {
                if (showBottomBar) {
                    BottomTabBar(
                        currentRoute = currentRoute,
                        hasUnreadNotifications = (unreadCount ?: 0) > 0,
                        onSelect = { route ->
                            when (route) {
                                TabItem.HOME.route -> navController.navigate(HomeDest) { launchSingleTop = true }
                                TabItem.STUDIO.route -> navController.navigate(PresetSelectionDest) { launchSingleTop = true }
                                TabItem.GALLERY.route -> navController.navigate(GalleryDest) { launchSingleTop = true }
                                TabItem.PROFILE.route -> navController.navigate(ProfileDest) { launchSingleTop = true }
                            }
                        },
                    )
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                NavHost(navController = navController, startDestination = SplashDest) {
                    composable<SplashDest> {
                        SplashScreen(onContinue = { authorized ->
                            navController.navigate(if (authorized) HomeDest else OnboardingDest) {
                                popUpTo<SplashDest> { inclusive = true }
                            }
                        })
                    }
                    composable<OnboardingDest> {
                        OnboardingScreen(onDone = {
                            navController.navigate(LoginDest) { popUpTo<OnboardingDest> { inclusive = true } }
                        })
                    }
                    composable<LoginDest> {
                        LoginScreen(
                            // Вход из гостевой сессии (профиль/галерея/тарифы) оставляет под экраном входа
                            // старый стек гостя - после успеха чистим весь граф и начинаем с главной.
                            onSuccess = { navController.navigate(HomeDest) { popUpTo(navController.graph.id) { inclusive = true } } },
                            onSignUp = { navController.navigate(SignUpDest) },
                            onReset = { navController.navigate(PasswordResetDest) },
                        )
                    }
                    composable<SignUpDest> {
                        SignUpScreen(
                            onSuccess = { navController.navigate(HomeDest) { popUpTo(navController.graph.id) { inclusive = true } } },
                            onBack = { navController.popBackStack() },
                            onOpenTerms = { navController.navigate(TermsOfServiceDest) },
                            onOpenPrivacy = { navController.navigate(PrivacyPolicyDest) },
                        )
                    }
                    composable<PasswordResetDest> {
                        PasswordResetScreen(onBack = { navController.popBackStack() })
                    }

                    composable<HomeDest> {
                        HomeScreen(
                            onNewDesign = { navController.navigate(PresetSelectionDest) },
                            onDesignClick = { id -> navController.navigate(ResultDest(id)) },
                            onGallery = { navController.navigate(GalleryDest) },
                            onCreditsClick = { navController.navigate(SubscriptionsDest) },
                            onPresetClick = { slug -> navController.navigate(PresetDetailsDest(slug)) },
                        )
                    }
                    composable<PresetSelectionDest> {
                        PresetSelectionScreen(
                            onPresetSelected = { slug -> navController.navigate(PhotoUploadDest(slug)) },
                            onPresetDetails = { slug -> navController.navigate(PresetDetailsDest(slug)) },
                            onCreditsClick = { navController.navigate(SubscriptionsDest) },
                        )
                    }
                    composable<PresetDetailsDest> { entry ->
                        val args = entry.toRoute<PresetDetailsDest>()
                        PresetDetailsScreen(
                            slug = args.slug,
                            onUseStyle = { navController.navigate(PhotoUploadDest(args.slug)) },
                            onBack = { navController.popBackStack() },
                            onCreditsClick = { navController.navigate(SubscriptionsDest) },
                            onSeeAllGallery = { navController.navigate(InspirationGalleryDest(args.slug)) },
                        )
                    }
                    composable<InspirationGalleryDest> { entry ->
                        val args = entry.toRoute<InspirationGalleryDest>()
                        InspirationGalleryScreen(
                            slug = args.slug,
                            onBack = { navController.popBackStack() },
                            onCreditsClick = { navController.navigate(SubscriptionsDest) },
                        )
                    }
                    composable<PhotoUploadDest> { entry ->
                        val args = entry.toRoute<PhotoUploadDest>()
                        val presetSlug = args.presetSlug?.takeIf { it != "none" }
                        PhotoUploadScreen(
                            presetSlug = presetSlug,
                            onGenerate = { taskId -> navController.navigate(ProcessingDest(taskId)) },
                            onRefine = { imagePath -> navController.navigate(RefineSettingsDest(imagePath, presetSlug)) },
                            onBack = { navController.popBackStack() },
                            onCreditsClick = { navController.navigate(SubscriptionsDest) },
                            onRegisterClick = { navController.navigate(SignUpDest) },
                        )
                    }
                    composable<RefineSettingsDest> { entry ->
                        val args = entry.toRoute<RefineSettingsDest>()
                        val photoUploadEntry = remember(entry) {
                            navController.getBackStackEntry<PhotoUploadDest>()
                        }
                        RefineSettingsScreen(
                            imagePath = args.imagePath,
                            presetSlug = args.presetSlug,
                            photoUploadViewModelStoreOwner = photoUploadEntry,
                            onApply = { navController.popBackStack() },
                            onBack = { navController.popBackStack() },
                            onCreditsClick = { navController.navigate(SubscriptionsDest) },
                        )
                    }
                    composable<ProcessingDest> { entry ->
                        val args = entry.toRoute<ProcessingDest>()
                        ProcessingScreen(
                            taskId = args.taskId,
                            onComplete = { navController.navigate(ResultDest(args.taskId)) { popUpTo<ProcessingDest> { inclusive = true } } },
                            onCancel = { navController.popBackStack() },
                            onMinimize = { navController.popBackStack() },
                            onCreditsClick = { navController.navigate(SubscriptionsDest) },
                        )
                    }
                    composable<ResultDest>(
                        deepLinks = listOf(
                            navDeepLink { uriPattern = "interiorai://task/{taskId}/result" },
                        ),
                    ) { entry ->
                        val args = entry.toRoute<ResultDest>()
                        ResultScreen(
                            taskId = args.taskId,
                            onBuyAll = { navController.navigate(CartDest) },
                            onProductClick = { id -> navController.navigate(ProductDest(id)) },
                            onBack = { navController.popBackStack() },
                            onCreditsClick = { navController.navigate(SubscriptionsDest) },
                            onRegisterClick = { navController.navigate(SignUpDest) },
                        )
                    }

                    composable<GalleryDest> {
                        GalleryScreen(
                            onDesignClick = { id -> navController.navigate(ResultDest(id)) },
                            onNewDesign = { navController.navigate(PresetSelectionDest) },
                            onCreditsClick = { navController.navigate(SubscriptionsDest) },
                            onSignIn = { navController.navigate(LoginDest) },
                            onRegister = { navController.navigate(SignUpDest) },
                        )
                    }
                    composable<ProductDest> { entry ->
                        val args = entry.toRoute<ProductDest>()
                        ProductScreen(
                            productId = args.productId,
                            onAddToCart = { navController.navigate(CartDest) },
                            onBack = { navController.popBackStack() },
                            onCreditsClick = { navController.navigate(SubscriptionsDest) },
                        )
                    }

                    composable<CartDest> {
                        CartScreen(
                            onCheckout = { orderId -> navController.navigate(CheckoutDest(orderId)) },
                            onBack = { navController.popBackStack() },
                            onCreditsClick = { navController.navigate(SubscriptionsDest) },
                        )
                    }
                    composable<CheckoutDest> { entry ->
                        val args = entry.toRoute<CheckoutDest>()
                        CheckoutScreen(
                            orderId = args.orderId,
                            onPay = { navController.navigate(PaymentProcessingDest(args.orderId)) },
                            onBack = { navController.popBackStack() },
                            onCreditsClick = { navController.navigate(SubscriptionsDest) },
                        )
                    }
                    composable<PaymentProcessingDest> { entry ->
                        val args = entry.toRoute<PaymentProcessingDest>()
                        PaymentProcessingScreen(
                            onDone = { navController.navigate(OrderConfirmedDest(args.orderId)) { popUpTo<CartDest> { inclusive = true } } },
                        )
                    }
                    composable<OrderConfirmedDest> { entry ->
                        val args = entry.toRoute<OrderConfirmedDest>()
                        OrderConfirmedScreen(
                            orderId = args.orderId,
                            onCreateAnother = { navController.navigate(PresetSelectionDest) { popUpTo<HomeDest>() } },
                            onViewOrder = { navController.navigate(OrderHistoryDest) },
                        )
                    }
                    composable<OrderHistoryDest> {
                        OrderHistoryScreen(
                            onBack = { navController.popBackStack() },
                            onCreditsClick = { navController.navigate(SubscriptionsDest) },
                        )
                    }

                    composable<ProfileDest> {
                        ProfileScreen(
                            onLogout = { navController.navigate(LoginDest) { popUpTo<ProfileDest> { inclusive = true } } },
                            onSubscriptions = { navController.navigate(SubscriptionsDest) },
                            onNotifications = { navController.navigate(NotificationsDest) },
                            onGallery = { navController.navigate(GalleryDest) },
                            onHelp = { navController.navigate(HelpDest) },
                            onAbout = { navController.navigate(JuridicalDest) },
                            onHowto = { navController.navigate(HowtoDest) },
                            onCreditsClick = { navController.navigate(SubscriptionsDest) },
                            onEditProfile = { navController.navigate(ProfileEditDest) },
                            onRegister = { navController.navigate(SignUpDest) },
                            onSignIn = { navController.navigate(LoginDest) },
                        )
                    }
                    composable<ProfileEditDest> {
                        ProfileEditScreen(
                            onBack = { navController.popBackStack() },
                            onSaved = { navController.popBackStack() },
                        )
                    }
                    composable<SubscriptionsDest> {
                        SubscriptionsScreen(
                            onRegister = { navController.navigate(SignUpDest) },
                            onBack = { navController.popBackStack() },
                            onPurchasePlan = { plan -> navController.navigate(SubscriptionPaymentDest(plan)) },
                        )
                    }
                    composable<SubscriptionPaymentDest> { entry ->
                        val args = entry.toRoute<SubscriptionPaymentDest>()
                        SubscriptionPaymentScreen(
                            plan = args.plan,
                            onPay = { navController.navigate(SubscriptionActiveDest) },
                            onBack = { navController.popBackStack() },
                            onCreditsClick = { navController.navigate(SubscriptionsDest) },
                        )
                    }
                    composable<SubscriptionActiveDest> {
                        SubscriptionActiveScreen(
                            onContinue = { navController.popBackStack() },
                            onCreditsClick = { navController.navigate(SubscriptionsDest) },
                        )
                    }
                    composable<NotificationsDest> {
                        NotificationsScreen(
                            onBack = { navController.popBackStack() },
                            onCreditsClick = { navController.navigate(SubscriptionsDest) },
                            onDesignClick = { taskId -> navController.navigate(ResultDest(taskId)) },
                            onOfferClick = { navController.navigate(PresetSelectionDest) },
                        )
                    }
                    composable<HelpDest> {
                        HelpScreen(
                            onBack = { navController.popBackStack() },
                            onCreditsClick = { navController.navigate(SubscriptionsDest) },
                        )
                    }
                    composable<HowtoDest> {
                        HowToScreen(
                            onBack = { navController.popBackStack() },
                            onCreditsClick = { navController.navigate(SubscriptionsDest) },
                        )
                    }
                    composable<JuridicalDest> {
                        JuridicalScreen(
                            onBack = { navController.popBackStack() },
                            onCreditsClick = { navController.navigate(SubscriptionsDest) },
                            onOpenTerms = { navController.navigate(TermsOfServiceDest) },
                            onOpenPrivacy = { navController.navigate(PrivacyPolicyDest) },
                        )
                    }
                    composable<TermsOfServiceDest> {
                        TermsOfServiceScreen(onBack = { navController.popBackStack() })
                    }
                    composable<PrivacyPolicyDest> {
                        PrivacyPolicyScreen(onBack = { navController.popBackStack() })
                    }

                    composable<NoConnectionDest> { NoConnectionScreen(onRetry = { navController.popBackStack() }) }
                    composable<NotFoundDest> { NotFoundScreen(onHome = { navController.navigate(HomeDest) { popUpTo(0) } }) }
                    composable<UpdateAvailableDest> { UpdateAvailableScreen(onUpdate = {}) }
                }
            }
        }
    }
}