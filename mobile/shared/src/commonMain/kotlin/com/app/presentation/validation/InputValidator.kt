package com.app.presentation.validation

/**
 * Клиентская валидация ввода (email, пароль, обязательные поля).
 * Снижает нагрузку на сервер и улучшает UX.
 */
object InputValidator {

    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun isValidEmail(email: String): Boolean {
        if (email.isBlank()) return false
        if (email.length > 254) return false
        return EMAIL_REGEX.matches(email.trim())
    }

    fun isValidPassword(password: String): Boolean {
        if (password.length < 8) return false
        if (password.length > 128) return false
        val hasLetter = password.any { it.isLetter() }
        val hasDigit = password.any { it.isDigit() }
        return hasLetter && hasDigit
    }

    fun passwordStrength(password: String): PasswordStrength {
        var score = 0
        if (password.length >= 8) score++
        if (password.length >= 12) score++
        if (password.any { it.isUpperCase() }) score++
        if (password.any { it.isDigit() }) score++
        if (password.any { !it.isLetterOrDigit() }) score++
        return when {
            score <= 1 -> PasswordStrength.WEAK
            score <= 3 -> PasswordStrength.MEDIUM
            else -> PasswordStrength.STRONG
        }
    }

    fun isValidUsername(username: String): Boolean {
        if (username.length < 3 || username.length > 32) return false
        return username.all { it.isLetterOrDigit() || it == '_' || it == '-' }
    }

    fun isNotBlank(value: String): Boolean = value.trim().isNotEmpty()

    fun validateLogin(email: String, password: String): List<ValidationError> {
        val errors = mutableListOf<ValidationError>()
        if (!isValidEmail(email)) errors.add(ValidationError.EMAIL_INVALID)
        if (password.isBlank()) errors.add(ValidationError.PASSWORD_EMPTY)
        return errors
    }

    fun validateSignUp(email: String, username: String, password: String): List<ValidationError> {
        val errors = mutableListOf<ValidationError>()
        if (!isValidEmail(email)) errors.add(ValidationError.EMAIL_INVALID)
        if (!isValidUsername(username)) errors.add(ValidationError.USERNAME_INVALID)
        if (!isValidPassword(password)) errors.add(ValidationError.PASSWORD_WEAK)
        return errors
    }

    fun validatePasswordReset(email: String): List<ValidationError> {
        val errors = mutableListOf<ValidationError>()
        if (!isValidEmail(email)) errors.add(ValidationError.EMAIL_INVALID)
        return errors
    }
}

enum class PasswordStrength(val label: String, val color: Long) {
    WEAK("Слабый", 0xFFE94560),
    MEDIUM("Средний", 0xFFFFA500),
    STRONG("Надёжный", 0xFF4CAF50),
}

enum class ValidationError(val message: String) {
    EMAIL_INVALID("Некорректный email"),
    PASSWORD_EMPTY("Введите пароль"),
    PASSWORD_WEAK("Пароль: мин. 8 символов, буквы и цифры"),
    USERNAME_INVALID("Имя: 3-32 символа, буквы/цифры/_/-"),
    FIELD_REQUIRED("Обязательное поле"),
}