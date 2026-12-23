package com.profpay.domain.wallet.usecase

import com.profpay.domain.user.model.local.UserProfile
import com.profpay.domain.wallet.model.GeneratedWalletData
import com.profpay.domain.wallet.model.RecoveredAddressData
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.domain.wallet.model.WalletAddressesData
import com.profpay.domain.wallet.repository.WalletCreationRepository
import com.profpay.domain.wallet.repository.WalletEnrollment
import javax.inject.Inject
import kotlinx.coroutines.CancellationException

class WalletLocalSaveFailed(cause: Exception) : Exception(cause)

class SaveOnboardingWallet @Inject constructor(
    private val enrollment: WalletEnrollment,
    private val storage: WalletCreationRepository,
) {
    // В пределах экрана после ошибки Room можно повторить запись с уже подтверждённым профилем.
    // После перезапуска подтверждённое слияние подхватывает журнал ProfileMergeAttempts.
    private var verified: VerifiedProfile? = null

    suspend fun create(wallet: GeneratedWalletData): Long =
        save(wallet.toWalletAddressesData(), importing = false, owner = null)

    suspend fun restore(
        recovery: RecoveryResult.Success,
        mergeToken: String? = null,
        recoveryCode: String? = null,
    ): Long = when (recovery) {
        is RecoveryResult.Success.Local -> {
            // Локальное восстановление возвращает прежний walletId и его историю.
            storage.restoreDeletedWallet(recovery)
            recovery.walletId
        }

        is RecoveryResult.Success.Import -> {
            save(
                recovery.addressData.toWalletAddressesData(),
                importing = true,
                owner = recovery.userId,
                recoveryCode = recoveryCode,
                mergeToken = mergeToken,
            )
        }
    }

    fun discardVerification() {
        verified = null
    }

    private suspend fun save(
        data: WalletAddressesData,
        importing: Boolean,
        owner: Long?,
        recoveryCode: String? = null,
        mergeToken: String? = null,
    ): Long {
        val address = data.addresses.single { it.derivationIndex == 0 }.address
        val approved = verified?.takeIf { it.address == address && it.importing == importing }?.profile
        val profile = approved ?: when {
            mergeToken != null -> enrollment.merge(data, mergeToken, recoveryCode)
            recoveryCode != null -> enrollment.recover(data, owner, recoveryCode)
            else -> enrollment.enroll(data, importing, owner)
        }
        verified = VerifiedProfile(address, importing, profile)

        val id = try {
            storage.insertNewCryptoAddresses(data, profile)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            throw WalletLocalSaveFailed(failure)
        }

        // Если процесс прервётся до фиксации Room, идентификатор слияния должен остаться в журнале.
        profile.mergeAttemptId?.let(enrollment::completeMerge)
        discardVerification()
        return id
    }

    private fun GeneratedWalletData.toWalletAddressesData() = WalletAddressesData(
        entropy = entropy,
        addresses = addresses.map {
            WalletAddressesData.AddressData(it.address, it.publicKey, it.sotIndex, it.derivationIndex)
        },
    )

    private fun RecoveredAddressData.toWalletAddressesData() = WalletAddressesData(
        entropy = entropy,
        addresses = addresses.map {
            WalletAddressesData.AddressData(it.address, it.publicKey, it.sotIndex, it.derivationIndex)
        },
    )

    private data class VerifiedProfile(val address: String, val importing: Boolean, val profile: UserProfile)
}
