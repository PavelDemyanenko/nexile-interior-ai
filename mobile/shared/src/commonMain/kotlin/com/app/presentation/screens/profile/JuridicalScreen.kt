package com.app.presentation.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.domain.repository.BillingRepository
import com.app.presentation.components.NestedTopAppBar
import com.app.presentation.theme.AppColors
import org.koin.compose.koinInject

@Composable
fun JuridicalScreen(
    onBack: () -> Unit,
    onOpenTerms: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onCreditsClick: () -> Unit = {},
) {
    val billingRepository: BillingRepository = koinInject()
    val credits by billingRepository.balance.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize().background(AppColors.Background)) {
        NestedTopAppBar(title = "Юридическая информация", onBack = onBack, credits = credits ?: 0, onCreditsClick = onCreditsClick)
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            JuridicalLinkRow(label = "Пользовательское соглашение", onClick = onOpenTerms)
            JuridicalLinkRow(label = "Политика конфиденциальности", onClick = onOpenPrivacy)
            JuridicalSection(
                title = "Контакты",
                body = "Индивидуальный предприниматель Демьяненко П.И.\n" +
                    "ИНН 366104598784, ОГРНИП 326784700355850\n" +
                    "Место нахождения: г. Санкт-Петербург\n" +
                    "Электронная почта: mail@paveldemyanenko.com",
            )
        }
    }
}

@Composable
private fun JuridicalLinkRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AppColors.SurfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = AppColors.OnSurface, fontWeight = FontWeight.SemiBold)
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
            contentDescription = null,
            tint = AppColors.TextSecondary,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun JuridicalSection(title: String, body: String) {
    Column {
        Text(title, color = AppColors.OnSurface, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.padding(4.dp))
        Text(body, color = AppColors.TextSecondary)
    }
}
