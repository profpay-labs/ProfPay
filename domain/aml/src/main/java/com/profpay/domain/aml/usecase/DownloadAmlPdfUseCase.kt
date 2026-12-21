package com.profpay.domain.aml.usecase

import com.profpay.domain.aml.model.AmlRequestAuthorization
import com.profpay.domain.aml.repository.AmlRepository
import javax.inject.Inject

class DownloadAmlPdfUseCase @Inject constructor(
    private val amlRepository: AmlRepository,
) {
    suspend operator fun invoke(authorization: AmlRequestAuthorization, txHash: String): Result<ByteArray> =
        amlRepository.downloadAmlPdf(authorization.userId, txHash, authorization)
}
