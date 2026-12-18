package com.profpay.wallet.presentation.viewmodel.smartcontract

import com.profpay.core.common.converter.toTokenAmount
import com.profpay.domain.contract.model.Deal
import com.profpay.domain.contract.model.DealParticipant
import com.profpay.wallet.presentation.viewmodel.smartcontract.usecases.getOppositeUserId
import com.profpay.wallet.presentation.viewmodel.smartcontract.usecases.isBuyerNotDeposited
import com.profpay.wallet.presentation.viewmodel.smartcontract.usecases.isBuyerRequestInitialized
import com.profpay.wallet.presentation.viewmodel.smartcontract.usecases.isContractAwaitingUserConfirmation
import com.profpay.wallet.presentation.viewmodel.smartcontract.usecases.isDisputeNotAgreed
import com.profpay.wallet.presentation.viewmodel.smartcontract.usecases.isDisputeNotDeclined
import com.profpay.wallet.presentation.viewmodel.smartcontract.usecases.isExpertNotDecision
import com.profpay.wallet.presentation.viewmodel.smartcontract.usecases.isSellerNotPayedExpertFee
import java.math.BigDecimal

internal data class DealCardState(
    val deal: Deal,
    val counterparty: DealParticipant,
    val status: String,
    val accept: String? = null,
    val reject: String? = null,
    val showFeeNotice: Boolean = false,
) {
    val feeShare: BigDecimal? = deal.blockchainData?.let {
        (it.totalExpertCommissions / 2).toBigInteger().toTokenAmount()
    }
}

internal fun Deal.toCardState(userId: Long): DealCardState {
    val other = if (buyer.userId == userId) seller else buyer
    val data = blockchainData

    // До регистрации сделки в блокчейне сервер может вернуть её без данных TRON.
    if (blockchainDealId == 0L) {
        return if (isBuyerRequestInitialized(this, userId)) {
            DealCardState(this, other, "Ожидание создания сделки в контракте", "Создать", "Отменить")
        } else {
            DealCardState(this, other, "Ожидание создания сделки в контракте")
        }
    }

    if (data?.ended == true) return DealCardState(this, other, "Сделка завершена")

    if (data == null || (data.agreementStatus.disputed && disputeStatus == null)) {
        return DealCardState(this, other, "Данные сделки пока недоступны")
    }

    val oppositeId = getOppositeUserId(this, userId)
    return when {
        isBuyerNotDeposited(this, userId) ->
            DealCardState(this, other, "Ожидание депозита на смарт-контракт", "Пополнить", "Отменить", showFeeNotice = true)
        isSellerNotPayedExpertFee(this, userId) ->
            DealCardState(this, other, "Ожидание подтверждения от продавца", "Оплатить", "Отменить", showFeeNotice = true)
        isContractAwaitingUserConfirmation(this, userId) ->
            DealCardState(this, other, "Выполните условия договора и нажмите «Отправить»", "Отправить", "Открыть спор")
        isExpertNotDecision(this, userId) ->
            DealCardState(this, other, "Требуется решение по спору", "Подтвердить")
        isDisputeNotAgreed(this, userId) || isDisputeNotDeclined(this, userId) ->
            DealCardState(
                this, other, "Рассмотрите условия разрешения спора",
                accept = "Подтвердить".takeIf { isDisputeNotAgreed(this, userId) },
                reject = "Отклонить".takeIf { isDisputeNotDeclined(this, userId) },
            )
        data.agreementStatus.disputed -> DealCardState(this, other, "Ожидание решения по спору")
        isBuyerNotDeposited(this, oppositeId) ->
            DealCardState(this, other, "Ожидание депозита на смарт-контракт")
        isSellerNotPayedExpertFee(this, oppositeId) ->
            DealCardState(this, other, "Ожидание подтверждения от продавца")
        isContractAwaitingUserConfirmation(this, oppositeId) ->
            DealCardState(this, other, "Ожидание подтверждения от контрагента")
        else -> DealCardState(this, other, "Неизвестный статус контракта")
    }
}
