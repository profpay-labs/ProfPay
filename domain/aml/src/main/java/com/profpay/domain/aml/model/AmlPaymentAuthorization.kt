package com.profpay.domain.aml.model

class AmlPaymentAuthorization(val walletAddress: String, val isCurrent: () -> Boolean)
