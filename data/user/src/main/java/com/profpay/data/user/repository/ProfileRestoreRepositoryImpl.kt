package com.profpay.data.user.repository

import com.profpay.core.network.exception.safeApiCall
import com.profpay.data.user.api.PublicUserApi
import com.profpay.data.user.dto.ProfileChallengeRequest
import com.profpay.data.user.dto.ProfileRestorePayload
import com.profpay.data.user.dto.ProfileRestoreRequest
import com.profpay.data.user.dto.RestoreAddressDto
import com.profpay.data.user.dto.RestoreSotDto
import com.profpay.data.user.dto.RestoreWalletDto
import com.profpay.domain.user.model.local.UserProfile
import com.profpay.domain.user.repository.LocalProfileForRestore
import com.profpay.domain.user.repository.ProfileRestoreRepository
import java.security.MessageDigest
import javax.inject.Inject
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ProfileRestoreRepositoryImpl @Inject constructor(
    private val api: PublicUserApi,
    private val json: Json,
) : ProfileRestoreRepository {
    override suspend fun restore(
        profile: LocalProfileForRestore,
        sign: suspend (address: String, message: ByteArray) -> String,
    ): UserProfile {
        val payload = json.encodeToString(
            ProfileRestorePayload(
                appId = profile.appId,
                deviceToken = profile.deviceToken,
                enrollment = profile.enrollment,
                consentAccepted = profile.consentAccepted,
                expectedUserId = profile.expectedUserId,
                wallets = profile.wallets.map { wallet ->
                    RestoreWalletDto(
                        general = RestoreAddressDto(wallet.general.address, wallet.general.pubKey),
                        sots = wallet.sots.map { sot ->
                            RestoreSotDto(sot.address, sot.pubKey, sot.index, sot.derivationIndex)
                        },
                    )
                },
                central = profile.central?.let { RestoreAddressDto(it.address, it.pubKey) },
            )
        )

        val challenge = safeApiCall(json) {
            api.requestProfileChallenge(
                ProfileChallengeRequest(
                    profile.wallets
                        .first()
                        .general.address
                )
            )
        }.getOrThrow()

        val hash = MessageDigest
            .getInstance("SHA-256")
            .digest(payload.encodeToByteArray())
            .joinToString("") { "%02x".format(it) }
        val message = "ProfPay profile restore v1\n${challenge.id}\n${challenge.nonce}\n$hash".encodeToByteArray()

        val addresses = buildList {
            profile.wallets.forEach { wallet ->
                add(wallet.general.address)
                addAll(wallet.sots.map { it.address })
            }

            profile.central?.let { add(it.address) }
        }

        val signatures = addresses.associateWith { sign(it, message) }

        val request = ProfileRestoreRequest(challenge.id, payload, signatures)
        val result = safeApiCall(json) {
            if (profile.enrollment) api.enroll(request) else api.restoreProfile(request)
        }.getOrThrow()

        check(profile.expectedUserId == null || profile.expectedUserId == result.userId)

        return UserProfile(
            userId = result.userId,
            appId = result.appId ?: profile.appId,
            deviceToken = profile.deviceToken,
            isActive = false,
        )
    }
}
