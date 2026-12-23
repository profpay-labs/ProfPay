package com.profpay.feature.onboarding.operation

import android.content.ContentResolver
import android.database.sqlite.SQLiteException
import android.net.Uri
import com.profpay.core.security.lock.WalletDocumentAccess
import com.profpay.core.security.profile.ProfileRecoveryFile
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.GeneratedWalletData
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.domain.wallet.usecase.SaveOnboardingWallet
import java.io.IOException
import javax.inject.Inject

class WalletOnboarding @Inject constructor(
    private val saveWallet: SaveOnboardingWallet,
    private val wallets: ActiveWalletManager,
    private val recoveryFile: ProfileRecoveryFile,
    private val documentAccess: WalletDocumentAccess,
) {
    enum class NextStep { Ready, ChooseWallet }

    class RecoveryDocument internal constructor(
        val access: WalletDocumentAccess.Session,
        val resolver: ContentResolver,
        val uri: Uri,
        val password: CharArray,
    ) {
        internal fun clearPassword() = password.fill('\u0000')
    }

    suspend fun create(wallet: GeneratedWalletData): NextStep =
        selectIfNeeded(saveWallet.create(wallet))

    suspend fun restore(
        recovery: RecoveryResult.Success,
        mergeToken: String? = null,
        document: RecoveryDocument? = null,
    ): NextStep = try {
        val id = if (recovery is RecoveryResult.Success.Import && document != null) {
            documentAccess.whileCurrent(document.access) {
                val code = recoveryFile.open(document.resolver, document.uri, document.password)
                documentAccess.requireCurrent(document.access)

                saveWallet.restore(recovery, mergeToken, recoveryCode = code)
            }
        } else {
            saveWallet.restore(recovery, mergeToken)
        }

        selectIfNeeded(id)
    } finally {
        document?.clearPassword()
    }

    internal fun discardVerification() = saveWallet.discardVerification()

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
}
