package com.profpay.wallet.wallet

import android.content.ContentResolver
import android.database.sqlite.SQLiteException
import android.net.Uri
import com.profpay.domain.user.model.local.UserProfile
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.GeneratedWalletData
import com.profpay.domain.wallet.model.RecoveredAddressData
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.domain.wallet.model.WalletAddressesData
import com.profpay.domain.wallet.repository.WalletCreationRepository
import com.profpay.domain.wallet.repository.WalletEnrollment
import com.profpay.wallet.security.ProfileRecoveryFile
import com.profpay.wallet.security.WalletDocumentAccess
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException

internal class WalletLocalSaveFailed(cause: Exception) : Exception(cause)

class WalletOnboarding @Inject internal constructor(
    private val enrollment: WalletEnrollment,
    private val storage: WalletCreationRepository,
    private val wallets: ActiveWalletManager,
    private val recoveryFile: ProfileRecoveryFile,
    private val documentAccess: WalletDocumentAccess,
) {
    internal enum class NextStep { Ready, ChooseWallet }

    internal class RecoveryDocument(
        val access: WalletDocumentAccess.Session,
        val resolver: ContentResolver,
        val uri: Uri,
        val password: CharArray,
    ) {
        fun clearPassword() = password.fill('\u0000')
    }

    // В пределах экрана после ошибки Room можно повторить запись с уже подтверждённым профилем.
    // После перезапуска подтверждённое слияние подхватывает журнал ProfileMergeAttempts.
    private var verified: VerifiedProfile? = null

    internal suspend fun create(wallet: GeneratedWalletData): NextStep {
        val id = save(wallet.toWalletAddressesData(), importing = false, owner = null)
        return selectIfNeeded(id)
    }

    internal suspend fun restore(
        recovery: RecoveryResult.Success,
        mergeToken: String? = null,
        document: RecoveryDocument? = null,
    ): NextStep = try {
        val id = when (recovery) {
            is RecoveryResult.Success.Local -> {
                // Локальное восстановление возвращает прежний walletId и его историю.
                storage.restoreDeletedWallet(recovery)
                recovery.walletId
            }

            is RecoveryResult.Success.Import -> {
                val data = recovery.addressData.toWalletAddressesData()
                if (document == null) {
                    save(data, importing = true, owner = recovery.userId, mergeToken = mergeToken)
                } else {
                    documentAccess.whileCurrent(document.access) {
                        val code = recoveryFile.open(document.resolver, document.uri, document.password)
                        documentAccess.requireCurrent(document.access)

                        save(data, importing = true, owner = recovery.userId, recoveryCode = code, mergeToken = mergeToken)
                    }
                }
            }
        }

        selectIfNeeded(id)
    } finally {
        document?.clearPassword()
    }

    internal fun discardVerification() {
        verified = null
    }

    private suspend fun selectIfNeeded(id: Long): NextStep {
        if (wallets.hasActiveWallet()) return NextStep.Ready

        return try {
            wallets.setActiveWallet(id)

            NextStep.Ready
        } catch (_: IOException) {
            NextStep.ChooseWallet
        } catch (_: SQLiteException) {
            NextStep.ChooseWallet
        }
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
