package com.app.presentation.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.domain.repository.BillingRepository
import com.app.presentation.components.NestedTopAppBar
import com.app.presentation.theme.AppColors
import org.koin.compose.koinInject

private data class Step(val number: Int, val title: String, val description: String)

private val steps = listOf(
    Step(1, "Загрузите фото", "Выберите фото комнаты из галереи или сделайте новый снимок. Убедитесь, что комната хорошо освещена."),
    Step(2, "Выберите стиль", "Просмотрите каталог пресетов и выберите подходящий стиль интерьера — от минимализма до лофта."),
    Step(3, "Уточните настройки", "Настройте параметры генерации: разрешение, режим (Быстро/Эконом), кастомный промпт для точного результата."),
    Step(4, "Дождитесь результата", "Генерация занимает 10–30 секунд в режиме FAST. Следите за прогрессом в реальном времени через WebSocket."),
    Step(5, "Сравните ДО/ПОСЛЕ", "Используйте интерактивный слайдер для сравнения исходного фото и сгенерированного дизайна."),
    Step(6, "Получите список товаров", "Нажмите «Список на почту», чтобы получить письмо с подобранными товарами и ссылками на маркетплейсы."),
)

@Composable
fun HowToScreen(onBack: () -> Unit, onCreditsClick: () -> Unit = {}) {
    val billingRepository: BillingRepository = koinInject()
    val credits by billingRepository.balance.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize().background(AppColors.Background)) {
        NestedTopAppBar(title = "Как пользоваться", onBack = onBack, credits = credits ?: 0, onCreditsClick = onCreditsClick)
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            steps.forEach { step ->
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(AppColors.AccentPrimary, AppColors.AccentSecondary))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            step.number.toString(),
                            color = androidx.compose.ui.graphics.Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.size(12.dp))
                    Column {
                        Text(step.title, color = AppColors.OnSurface, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.size(4.dp))
                        Text(step.description, color = AppColors.TextSecondary)
                    }
                }
            }
        }
    }
}
