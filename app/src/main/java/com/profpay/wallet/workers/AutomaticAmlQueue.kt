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
import com.profpay.wallet.notification.PushEvent
import com.profpay.wallet.notification.WalletNotice
import com.profpay.wallet.notification.notice
import com.profpay.wallet.notification.NotificationUtils
import com.profpay.wallet.security.EmergencyPrivacy
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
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

    private enum class Outcome { Complete, ReportReady, NeedsAttention, Retry }

    internal suspend fun drain(nowMillis: () -> Long = System::currentTimeMillis): Boolean = processing.withLock {
        if (!enabled()) jobs.removeUnsubmitted()
        if (EmergencyPrivacy.active(context)) return@withLock false

        val session = lock.unlockedSession.value ?: return@withLock false
        val wallet = wallets.activeWalletSelection.value
        if (wallet.walletId <= 0) return@withLock false

        val batch = jobs.ready(wallet.walletId, nowMillis(), BATCH_SIZE)
        if (batch.isEmpty()) return@withLock jobs.hasPending(wallet.walletId)

        val userId = database.getProfileDao().getProfile()?.userId ?: return@withLock false
        val root = auth.awaitWalletAddress(wallet.walletId) ?: return@withLock true
        val isCurrent = {
            lock.unlockedSession.value === session &&
                wallets.activeWalletSelection.value === wallet &&
                auth.getWalletAddress() == root &&
                !EmergencyPrivacy.active(context)
        }

        val authorization = AmlRequestAuthorization(userId, root, isCurrent)
        for (job in batch) {
            if (!isCurrent()) return@withLock true

            val recipient = database.getAddressDao().getAddressEntityByAddress(job.address)
            if (job.userId != userId || recipient?.walletId != job.walletId) {
                jobs.remove(job.txId)
                continue
            }

            val outcome = process(job, authorization, nowMillis)
            // Пока этот worker выполняется, новый запрос запуска может быть пропущен политикой KEEP.
            if (!isCurrent()) return@withLock true

            when (outcome) {
                Outcome.Complete -> jobs.remove(job.txId)
                Outcome.ReportReady -> {
                    notify(job, PushEvent.AmlPaymentSuccess(job.txId).notice())
                    jobs.remove(job.txId)
                }
                Outcome.NeedsAttention -> {
                    notify(job, failureNotice(job))
                    jobs.remove(job.txId)
                }
                Outcome.Retry -> jobs.defer(job.txId, nowMillis() + RETRY_DELAY)
            }
        }

        jobs.hasPending(wallet.walletId)
    }

    private suspend fun process(
        job: AutomaticAmlJob,
        authorization: AmlRequestAuthorization,
        nowMillis: () -> Long,
    ): Outcome {
        val pending = database.getPendingAmlTransactionDao()
        val awaitingReport = job.submissionStarted || pending.blockingPaymentId(job.txId) != null
        if (awaitingReport && !job.submissionStarted) pending.markAutomaticSubmissionStarted(job.txId)

        val report = try {
            reports(job.userId, job.address, job.txId, job.token, authorization).getOrThrow()
        } catch (_: AmlError.ReportNotFound) {
            null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.w(TAG, "Статус автоматической проверки недоступен (${failure.javaClass.simpleName})")
            return if (!awaitingReport && expired(job, nowMillis())) Outcome.NeedsAttention else Outcome.Retry
        }

        if (!authorization.isCurrent()) return Outcome.Retry

        if (report != null) {
            if (report.status == AmlStatus.ERROR) return Outcome.NeedsAttention

            if (report.status == AmlStatus.SUCCESS && report.amlId.isNotBlank() && report.riskScore in 0.0..100.0) {
                pending.markAsSuccessful(job.txId)
                return if (awaitingReport) Outcome.ReportReady else Outcome.Complete
            }

            // PENDING от сервера переводит задачу в режим сверки, даже если платило другое устройство.
            pending.markAutomaticSubmissionStarted(job.txId)
            return Outcome.Retry
        }

        // После отметки отправки 404 может означать, что сервер ещё не зарегистрировал запрос.
        if (awaitingReport) return Outcome.Retry
        if (!enabled()) return Outcome.Complete
        if (expired(job, nowMillis())) return Outcome.NeedsAttention

        val payment = try {
            payments.pay(
                job.address,
                job.txId,
                job.token,
                automatic = true,
                authorization = authorization,
            ) {
                authorization.isCurrent() && enabled() && !expired(job, nowMillis())
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.w(TAG, "Автоматическая проверка отложена (${failure.javaClass.simpleName})")
            return Outcome.Retry
        }

        return when (payment) {
            AmlPaymentOutcome.Accepted, AmlPaymentOutcome.Pending -> {
                pending.markAutomaticSubmissionStarted(job.txId)
                Outcome.Retry
            }
            AmlPaymentOutcome.Unavailable, AmlPaymentOutcome.PayerChanged -> Outcome.Retry
            is AmlPaymentOutcome.InsufficientBalance, is AmlPaymentOutcome.Rejected -> Outcome.NeedsAttention
        }
    }

    private fun enabled(): Boolean = preferences.getBoolean(PrefKeys.AUTO_CHECK_AML, true)

    private fun expired(job: AutomaticAmlJob, now: Long): Boolean = now - job.createdAt >= 24.hours.inWholeMilliseconds

    private suspend fun notify(job: AutomaticAmlJob, notice: WalletNotice) {
        val notifications = database.getWalletSyncDao()
        val transfer = NotificationTransferHint(walletId = job.walletId, recipient = job.address, token = job.token)
        if (notifications.claim(ShownNotification(notice.key, transfer)) == -1L) return

        val posted = try {
            NotificationUtils.showNotification(context, notice.title, notice.text, notice.kind, notice.key)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: RuntimeException) {
            Log.w(TAG, "Уведомление об AML недоступно (${failure.javaClass.simpleName})")
            false
        }

        if (!posted) notifications.release(notice.key)
    }

    private fun failureNotice(job: AutomaticAmlJob) = WalletNotice(
        "aml-auto:${job.txId}",
        "Автопроверка AML не завершена",
        "Проверьте статус в деталях перевода, прежде чем оплачивать отчёт.",
        NoticeKind.Attention,
    )

    private companion object {
        const val BATCH_SIZE = 20
        const val TAG = "AutomaticAml"
        val RETRY_DELAY = 1.minutes.inWholeMilliseconds
    }
}
