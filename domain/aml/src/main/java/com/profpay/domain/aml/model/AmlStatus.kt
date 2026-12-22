package com.profpay.domain.aml.model

/**
 * Статус AML проверки
 */
enum class AmlStatus {
    SUCCESS,
    PENDING,
    ERROR,
    REVIEW_REQUIRED;

    companion object {
        // Неизвестный ответ не подтверждает окончательную ошибку.
        fun fromString(value: String): AmlStatus =
            entries.find { it.name.equals(value, ignoreCase = true) } ?: PENDING
    }
}
