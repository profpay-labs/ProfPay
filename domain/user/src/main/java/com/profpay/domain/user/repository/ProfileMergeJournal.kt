package com.profpay.domain.user.repository

interface ProfileMergeJournal {
    fun attach(profile: LocalProfileForRestore): LocalProfileForRestore
    fun complete(attempt: String)
}
