package com.profpay.wallet.workers

import android.content.Context
import android.util.Log
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.AutomaticAmlJob
import com.profpay.core.database.entities.wallet.NotificationTransferHint
import com.profpay.core.database.entities.wallet.ShownNotification
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.aml.exception.AmlError
import com.profpay.domain.aml.model.AmlRequestAuthorization
import com.profpay.domain.aml.model.AmlStatus
import com.profpay.domain.aml.usecase.AmlPaymentOutcome
import com.profpay.domain.aml.usecase.GetAmlReportUseCase
import com.profpay.domain.aml.usecase.PayAmlReport
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.wallet.PrefKeys
import com.profpay.wallet.R
import com.profpay.wallet.notification.NoticeKind
import com.profpay.wallet.notification.NotificationUtils
import com.profpay.wallet.security.EmergencyPrivacy
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class AutomaticAmlQueue @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val wallets: ActiveWalletManager,
    private val lock: AppLockManager,
    private val auth: WalletAuthProvider,
    private val reports: GetAmlReportUseCase,
    private val payments: PayAmlReport,
) {
    private val processing = Mutex()
    private val jobs get() = database.getAutomaticAmlJobDao()
    private val preferences by lazy {
        context.getSharedPreferences(context.getString(R.string.preference_file_key), Context.MODE_PRIVATE)
    }

    private enum class Outcome { Complete, NeedsAttention, Retry }

    internal suspend fun drain(): Boolean = processing.withLock {
        if (!enabled()) jobs.removeUnsubmitted()
        if (EmergencyPrivacy.active(context)) return@withLock false

        val session = lock.unlockedSession.value ?: return@withLock false
        val wallet = wallets.activeWalletSelection.value
        if (wallet.walletId <= 0) return@withLock false

        val batch = jobs.jobs(wallet.walletId, BATCH_SIZE)
        if (batch.isEmpty()) return@withLock false

        val userId = database.getProfileDao().getProfile()?.userId ?: return@withLock false
        val root = auth.awaitWalletAddress(wallet.walletId) ?: return@withLock true
        val isCurrent = {
            lock.unlockedSession.value === session &&
                wallets.activeWalletSelection.value === wallet &&
                auth.getWalletAddress() == root &&
                !EmergencyPrivacy.active(context)
        }

        val authorization = AmlRequestAuthorization(userId, root, isCurrent)
        var shouldRetry = batch.size == BATCH_SIZE
        for (job in batch) {
            if (!isCurrent()) return@withLock false

            val recipient = database.getAddressDao().getAddressEntityByAddress(job.address)
            if (job.userId != userId || recipient?.walletId != job.walletId) {
                jobs.remove(job.txId)
                continue
            }

            val outcome = process(job, authorization)
            when (outcome) {
                Outcome.Complete -> jobs.remove(job.txId)
                Outcome.NeedsAttention -> {
                    jobs.remove(job.txId)
                    if (isCurrent()) notifyFailure(job)
                }
                Outcome.Retry -> shouldRetry = true
            }
        }

        shouldRetry
    }

    private suspend fun process(job: AutomaticAmlJob, authorization: AmlRequestAuthorization): Outcome {
        val pending = database.getPendingAmlTransactionDao()
        val known = try {
            reports(job.userId, job.address, job.txId, job.token, authorization).getOrThrow()
        } catch (_: AmlError.ReportNotFound) {
            null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.w(TAG, "Статус автоматической проверки недоступен (${failure.javaClass.simpleName})")
            return retryOrNotify(job)
        }

        if (!authorization.isCurrent()) return Outcome.Retry

        if (known != null) {
            if (known.status == AmlStatus.ERROR) return Outcome.NeedsAttention

            if (known.status == AmlStatus.SUCCESS && known.amlId.isNotBlank() && known.riskScore in 0.0..100.0) {
                pending.markAsSuccessful(job.txId)
            }

            return Outcome.Complete
        }

        // После отметки отправки 404 может означать, что сервер ещё не зарегистрировал запрос.
        if (job.submissionStarted) return retryOrNotify(job)
        if (!enabled()) return Outcome.Complete
        if (expired(job)) return Outcome.NeedsAttention

        val payment = try {
            payments.pay(
                job.address,
                job.txId,
                job.token,
                automatic = true,
                authorization = authorization,
            ) {
                authorization.isCurrent() && enabled() && !expired(job)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.w(TAG, "Автоматическая проверка отложена (${failure.javaClass.simpleName})")
            return retryOrNotify(job)
        }

        return when (payment) {
            AmlPaymentOutcome.Accepted -> Outcome.Complete
            AmlPaymentOutcome.Pending, AmlPaymentOutcome.Unavailable, AmlPaymentOutcome.PayerChanged -> retryOrNotify(job)
            is AmlPaymentOutcome.InsufficientBalance, is AmlPaymentOutcome.Rejected -> Outcome.NeedsAttention
        }
    }

    private fun enabled(): Boolean = preferences.getBoolean(PrefKeys.AUTO_CHECK_AML, true)

    private fun expired(job: AutomaticAmlJob): Boolean =
        System.currentTimeMillis() - job.createdAt >= 24.hours.inWholeMilliseconds

    private fun retryOrNotify(job: AutomaticAmlJob): Outcome =
        if (expired(job)) Outcome.NeedsAttention else Outcome.Retry

    private suspend fun notifyFailure(job: AutomaticAmlJob) {
        val key = "aml-auto:${job.txId}"
        val notifications = database.getWalletSyncDao()
        val transfer = NotificationTransferHint(walletId = job.walletId, recipient = job.address, token = job.token)
        if (notifications.claim(ShownNotification(key, transfer)) == -1L) return

        val posted = try {
            NotificationUtils.showNotification(
                context,
                "Автопроверка AML не завершена",
                "Проверьте статус в деталях перевода, прежде чем оплачивать отчёт.",
                NoticeKind.Attention,
                key,
            )
        } catch (failure: RuntimeException) {
            Log.w(TAG, "Уведомление об AML недоступно (${failure.javaClass.simpleName})")
            false
        }

        if (!posted) notifications.release(key)
    }

    private companion object {
        const val BATCH_SIZE = 20
        const val TAG = "AutomaticAml"
    }
}
