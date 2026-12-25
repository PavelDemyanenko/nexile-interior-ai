package com.app.presentation.screens.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.presentation.components.UiState
import com.app.presentation.theme.AppColors
import com.app.presentation.theme.AppRadius
import com.app.presentation.theme.AppTypeSizes
import com.app.presentation.validation.InputValidator
import com.app.presentation.validation.ValidationError
import com.app.presentation.viewmodels.AuthEvent
import com.app.presentation.viewmodels.AuthViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SignUpScreen(
    onSuccess: () -> Unit,
    onBack: () -> Unit,
    onOpenTerms: () -> Unit,
    onOpenPrivacy: () -> Unit,
) {
    val viewModel: AuthViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(state) { if (state is UiState.Content) onSuccess() }

    // rememberSaveable, не remember: пользователь может уйти на Пользовательское соглашение/
    // Политику конфиденциальности (отдельный экран в навигации) и вернуться назад - обычный
    // remember этого не переживает (composable выходит из композиции), rememberSaveable переживает.
    var email by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var emailError by rememberSaveable { mutableStateOf<String?>(null) }
    var usernameError by rememberSaveable { mutableStateOf<String?>(null) }
    var passwordError by rememberSaveable { mutableStateOf<String?>(null) }
    var submitError by rememberSaveable { mutableStateOf<String?>(null) }
    var agreedToTerms by rememberSaveable { mutableStateOf(false) }
    var agreementError by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(state) {
        if (state is UiState.Error) submitError = (state as UiState.Error).message
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF1D1011), Color(0xFF170B0C))
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top App Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Назад",
                        tint = Color.White,
                    )
                }
            }

            // Glassmorphic Card Container
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(24.dp))
                    .padding(horizontal = 24.dp, vertical = 28.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Logo Icon Box
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF141313))
                            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = null,
                                tint = AppColors.AccentPrimary,
                                modifier = Modifier.size(24.dp),
                            )
                            Text(
                                text = "Interior AI",
                                color = Color.White,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Text(
                        text = "Создать аккаунт",
                        color = Color.White,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                    )

                    Spacer(Modifier.height(6.dp))

                    Text(
                        text = "Начните преображать своё пространство с ИИ.",
                        color = AppColors.TextSecondary,
                        fontSize = AppTypeSizes.bodySm,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(Modifier.height(24.dp))

                    // Full Name Field
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "ИМЯ",
                            color = AppColors.TextSecondary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 1.sp,
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it; usernameError = null },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Иван Иванов", color = AppColors.TextSecondary) },
                            singleLine = true,
                            isError = usernameError != null,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Person,
                                    contentDescription = null,
                                    tint = AppColors.TextSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            shape = RoundedCornerShape(AppRadius.lg),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.White.copy(alpha = 0.05f),
                                unfocusedContainerColor = Color.White.copy(alpha = 0.05f),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedIndicatorColor = AppColors.AccentPrimary,
                                unfocusedIndicatorColor = Color.White.copy(alpha = 0.1f),
                                errorIndicatorColor = AppColors.StatusError,
                            ),
                        )
                        if (usernameError != null) {
                            Text(usernameError!!, color = AppColors.StatusError, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    // Email Field
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "EMAIL",
                            color = AppColors.TextSecondary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 1.sp,
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it; emailError = null },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("email", color = AppColors.TextSecondary) },
                            singleLine = true,
                            isError = emailError != null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Mail,
                                    contentDescription = null,
                                    tint = AppColors.TextSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            shape = RoundedCornerShape(AppRadius.lg),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.White.copy(alpha = 0.05f),
                                unfocusedContainerColor = Color.White.copy(alpha = 0.05f),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedIndicatorColor = AppColors.AccentPrimary,
                                unfocusedIndicatorColor = Color.White.copy(alpha = 0.1f),
                                errorIndicatorColor = AppColors.StatusError,
                            ),
                        )
                        if (emailError != null) {
                            Text(emailError!!, color = AppColors.StatusError, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    // Password Field
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "ПАРОЛЬ",
                            color = AppColors.TextSecondary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 1.sp,
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it; passwordError = null },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("••••••••", color = AppColors.TextSecondary) },
                            singleLine = true,
                            isError = passwordError != null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            visualTransformation = PasswordVisualTransformation(),
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = AppColors.TextSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            shape = RoundedCornerShape(AppRadius.lg),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.White.copy(alpha = 0.05f),
                                unfocusedContainerColor = Color.White.copy(alpha = 0.05f),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedIndicatorColor = AppColors.AccentPrimary,
                                unfocusedIndicatorColor = Color.White.copy(alpha = 0.1f),
                                errorIndicatorColor = AppColors.StatusError,
                            ),
                        )
                        if (passwordError != null) {
                            Text(passwordError!!, color = AppColors.StatusError, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    ConsentCheckboxRow(
                        checked = agreedToTerms,
                        onCheckedChange = { agreedToTerms = it; agreementError = null },
                        onOpenTerms = onOpenTerms,
                        onOpenPrivacy = onOpenPrivacy,
                    )
                    if (agreementError != null) {
                        Text(agreementError!!, color = AppColors.StatusError, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    }

                    submitError?.let {
                        Spacer(Modifier.height(10.dp))
                        Text(it, color = AppColors.StatusError, fontSize = 13.sp)
                    }

                    Spacer(Modifier.height(24.dp))

                    // Sign Up Button
                    Button(
                        onClick = {
                            val errors = InputValidator.validateSignUp(email, username, password)
                            emailError = errors.firstOrNull { it == ValidationError.EMAIL_INVALID }?.message
                            usernameError = errors.firstOrNull { it == ValidationError.USERNAME_INVALID }?.message
                            passwordError = errors.firstOrNull { it == ValidationError.PASSWORD_WEAK }?.message
                            agreementError = if (!agreedToTerms) {
                                "Необходимо принять условия использования и политику конфиденциальности"
                            } else null
                            if (errors.isEmpty() && agreedToTerms) {
                                viewModel.onEvent(AuthEvent.SignUp(email, username, password))
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(AppRadius.lg),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    brush = Brush.linearGradient(
                                        listOf(AppColors.AccentPrimary, AppColors.AccentSecondary)
                                    ),
                                    shape = RoundedCornerShape(AppRadius.lg),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (state is UiState.Loading) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Text(
                                        text = "Регистрация",
                                        color = Color.White,
                                        fontSize = AppTypeSizes.bodyMd,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(20.dp))

                    // Вход через Google/Apple скрыт — кнопки ничего не делали (пустой clickable,
                    // OAuth не реализован), а показывать нерабочую кнопку хуже, чем не показывать
                    // её вовсе. Верните разделитель "ИЛИ ВОЙТИ ЧЕРЕЗ" и Row с двумя Box (Google/
                    // Apple, .clickable {}), когда появится реальный вход через провайдера.

                    Spacer(Modifier.height(20.dp))

                    // Bottom Login Switch
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Уже есть аккаунт? ",
                            color = AppColors.TextSecondary,
                            fontSize = 13.sp,
                        )
                        Text(
                            text = "Войти",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            modifier = Modifier.clickable(onClick = onBack),
                        )
                    }
                }
            }
        }
    }
}

private const val TERMS_TAG = "terms"
private const val PRIVACY_TAG = "privacy"

@Composable
private fun ConsentCheckboxRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onOpenTerms: () -> Unit,
    onOpenPrivacy: () -> Unit,
) {
    Row(verticalAlignment = Alignment.Top) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(
                checkedColor = AppColors.AccentPrimary,
                uncheckedColor = Color.White.copy(alpha = 0.4f),
            ),
        )
        val annotatedText = buildAnnotatedString {
            append("Принимаю ")
            pushStringAnnotation(tag = TERMS_TAG, annotation = TERMS_TAG)
            withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.SemiBold)) {
                append("Пользовательское соглашение")
            }
            pop()
            append(" и ")
            pushStringAnnotation(tag = PRIVACY_TAG, annotation = PRIVACY_TAG)
            withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.SemiBold)) {
                append("Политику конфиденциальности")
            }
            pop()
        }
        ClickableText(
            text = annotatedText,
            style = androidx.compose.ui.text.TextStyle(color = AppColors.TextSecondary, fontSize = 13.sp, lineHeight = 18.sp),
            modifier = Modifier.padding(top = 12.dp),
            onClick = { offset ->
                annotatedText.getStringAnnotations(TERMS_TAG, offset, offset).firstOrNull()?.let { onOpenTerms() }
                annotatedText.getStringAnnotations(PRIVACY_TAG, offset, offset).firstOrNull()?.let { onOpenPrivacy() }
            },
        )
    }
}