package com.profpay.domain.transfer.usecase

interface ActivateSots {
    // Без списка планируется активация всех сот, доступных в текущем пространстве.
    suspend fun activate(targets: List<String>? = null)
}
