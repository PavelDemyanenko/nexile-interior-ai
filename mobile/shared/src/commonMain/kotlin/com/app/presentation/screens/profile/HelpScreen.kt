package com.app.presentation.screens.profile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.domain.repository.BillingRepository
import com.app.presentation.components.NestedTopAppBar
import com.app.presentation.theme.AppColors
import org.koin.compose.koinInject

private data class FaqItem(val question: String, val answer: String)

private val faqItems = listOf(
    FaqItem(
        "Как загрузить фото комнаты?",
        "Нажмите на область загрузки на экране «Студия». Выберите фото из галереи или сделайте снимок камерой. Рекомендуется загружать фото в портретной ориентации с хорошим освещением.",
    ),
    FaqItem(
        "Сколько кредитов стоит одна генерация?",
        "Стоимость зависит от разрешения и режима. В режиме «Быстро»: 1K — 6 кредитов, 2K — 8 кредитов, 4K — 10 кредитов. В режиме «Эконом» (вручную) дешевле: 1K — 4 кредита, 2K — 5 кредитов, 4K — 6 кредитов. Для премиальных пресетов действует коэффициент ×1.5.",
    ),
    FaqItem(
        "Что такое режим «Эконом»?",
        "«Эконом» — более дешёвый вариант генерации: результат вручную собирает дизайнер, а не AI. Это дольше, чем обычная генерация, зато дешевле. Вы можете закрыть приложение — результат сохранится и будет доступен в галерее.",
    ),
    FaqItem(
        "Как приобрести подписку?",
        "Перейдите в раздел «Тарифы и кредиты» в профиле. Выберите подходящий план (START, PROFI, STUDIO) и оплатите. Кредиты начисляются автоматически после оплаты.",
    ),
    FaqItem(
        "Как вернуть кредиты за неудачную генерацию?",
        "Если генерация завершилась ошибкой, кредиты возвращаются автоматически в течение нескольких минут. Если этого не произошло, обратитесь в поддержку.",
    ),
    FaqItem(
        "Можно ли заказать товары с изображения?",
        "На экране результата генерации нажмите «Список на почту» — мы пришлём вам список подобранных товаров со ссылками на маркетплейсы, где их можно купить. Покупка происходит на сайте партнёра.",
    ),
    FaqItem(
        "Как изменить пароль?",
        "На экране входа нажмите «Восстановление пароля» и следуйте инструкциям в письме. Сменить пароль внутри приложения, будучи уже авторизованным, пока нельзя — только через этот сброс.",
    ),
)

@Composable
fun HelpScreen(onBack: () -> Unit, onCreditsClick: () -> Unit = {}) {
    val billingRepository: BillingRepository = koinInject()
    val credits by billingRepository.balance.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize().background(AppColors.Background)) {
        NestedTopAppBar(title = "Помощь", onBack = onBack, credits = credits ?: 0, onCreditsClick = onCreditsClick)
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            faqItems.forEach { item ->
                FaqRow(item)
            }
        }
    }
}

@Composable
private fun FaqRow(item: FaqItem) {
    var expanded by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColors.SurfaceContainerLow)
            .clickable { expanded = !expanded },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                item.question,
                color = AppColors.OnSurface,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "Свернуть" else "Развернуть",
                tint = AppColors.TextSecondary,
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(),
            exit = shrinkVertically(),
        ) {
            Text(
                item.answer,
                color = AppColors.TextSecondary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            )
        }
    }
}
