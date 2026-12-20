package com.profpay.data.user.repository

import android.os.Build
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
import com.profpay.domain.user.repository.ProfileAccessRequired
import com.profpay.domain.user.repository.ProfileMergeOffer
import com.profpay.domain.user.repository.ProfileMergeRequired
import com.profpay.domain.user.repository.ProfileRestoreRepository
import com.profpay.domain.user.repository.RestoreAdmission
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import javax.inject.Inject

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
                deviceModel = deviceDisplayName(Build.MANUFACTURER, Build.MODEL),
                installationSecret = profile.installationSecret,
                recoveryCode = profile.recoveryCode,
                mergeToken = profile.mergeToken,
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
        check(!profile.appId.startsWith("profile:"))
        val local = profile.appId.startsWith("local:")

        val result = safeApiCall(json) {
            if (local) {
                if (profile.enrollment) api.enrollLocal(request) else api.restoreLocal(request)
            } else {
                if (profile.enrollment) api.enroll(request) else api.restoreProfile(request)
            }
        }.getOrThrow()

        result.merge?.let { offer ->
            check(result.admission == "MergeRequired")
            check(!local && profile.enrollment && profile.wallets.size == 2 && profile.expectedUserId != null)
            check(offer.token.isNotBlank() && offer.walletCount > 0 && result.userId == null)

            throw ProfileMergeRequired(
                ProfileMergeOffer(
                    token = offer.token,
                    walletCount = offer.walletCount,
                    requiresApproval = offer.requiresApproval,
                    hasRecoveryFile = offer.hasRecoveryFile,
                    protectedAfterMerge = offer.protectedAfterMerge,
                    keepsRecoveryFile = offer.keepsRecoveryFile,
                ),
            )
        }

        val admission = RestoreAdmission.valueOf(result.admission)
        if (admission != RestoreAdmission.Allowed) throw ProfileAccessRequired(admission)

        val userId = requireNotNull(result.userId)
        val replaced = result.replacedUserId
        if (replaced != null) {
            check(!local && replaced == profile.expectedUserId && result.appId == profile.appId)
        } else {
            check(profile.expectedUserId == null || profile.expectedUserId == userId)
        }

        if (profile.mergeToken != null) {
            check(userId == profile.expectedUserId && result.appId == profile.appId && replaced == null)
        }

        if (local) check(result.appId == profile.appId)
        check(local || result.appId?.let { it.startsWith("local:") || it.startsWith("profile:") } != true)

        return UserProfile(
            userId = userId,
            appId = result.appId ?: profile.appId,
            deviceToken = profile.deviceToken,
            isActive = false,
            replacedUserId = replaced,
        )
    }
}
