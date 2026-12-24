package com.profpay.data.aml.service

import android.util.Log
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.AutomaticAmlJob
import com.profpay.core.database.entities.wallet.NotificationTransferHint
import com.profpay.core.database.entities.wallet.PendingAmlTransactionEntity
import com.profpay.core.database.entities.wallet.TransactionStatusCode
import com.profpay.core.tron.impl.TransferReceiptVerifier
import com.profpay.core.tron.impl.TransferClaim
import com.profpay.core.tron.impl.TransferVerification
import com.profpay.core.database.notification.NotificationDelivery
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.aml.exception.AmlError
import com.profpay.domain.aml.model.AmlReport
import com.profpay.domain.aml.model.AmlRequestAuthorization
import com.profpay.domain.aml.model.AmlStatus
import com.profpay.domain.aml.usecase.AmlPaymentOutcome
import com.profpay.domain.aml.usecase.GetAmlReportUseCase
import com.profpay.domain.aml.usecase.PayAmlReport
import com.profpay.domain.aml.usecase.ProcessAutomaticAml
import com.profpay.domain.config.repository.AutoAmlSettingsRepository
import com.profpay.domain.security.repository.WalletPrivacy
import com.profpay.domain.wallet.ActiveWalletManager
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class AutomaticAmlQueue @Inject constructor(
    private val database: AppDatabase,
    private val wallets: ActiveWalletManager,
    private val lock: AppLockManager,
    private val auth: WalletAuthProvider,
    private val reports: GetAmlReportUseCase,
    private val payments: PayAmlReport,
    private val receipts: TransferReceiptVerifier,
    private val privacy: WalletPrivacy,
    private val settings: AutoAmlSettingsRepository,
    private val delivery: NotificationDelivery,
    private val notifications: Notifications,
) : ProcessAutomaticAml.Queue {
    private val processing = Mutex()
    private val jobs get() = database.getAutomaticAmlJobDao()
    private val pending get() = database.getPendingAmlTransactionDao()

    fun interface Notifications {
        fun show(notice: AutomaticAmlNotice, deliveryId: String): Boolean
    }

    private enum class Outcome(val notificationReady: Boolean? = null, val retryAfter: Duration? = null) {
        Complete,
        ReportReady(notificationReady = true),
        NeedsAttention(notificationReady = false),
        ReviewRequired(notificationReady = false, retryAfter = 1.hours),
        Retry(retryAfter = 1.minutes),
    }

    override suspend fun drain(): Boolean = drain(System::currentTimeMillis)

    suspend fun drain(nowMillis: () -> Long): Boolean = processing.withLock {
        drainReadyJobs(nowMillis)
    }

    private suspend fun drainReadyJobs(nowMillis: () -> Long): Boolean {
        if (!enabled()) jobs.removeUnsubmitted()
        if (privacy.isPrivate()) return false

        val session = lock.unlockedSession.value ?: return false
        val wallet = wallets.activeWalletSelection.value
        if (wallet.walletId <= 0) return false

        val batch = jobs.ready(wallet.walletId, nowMillis(), BATCH_SIZE)
        if (batch.isEmpty()) return jobs.hasPending(wallet.walletId)

        val userId = database.getProfileDao().getProfile()?.userId ?: return false
        val root = auth.awaitWalletAddress(wallet.walletId) ?: return true
        val isCurrent = {
            lock.unlockedSession.value === session &&
                wallets.activeWalletSelection.value === wallet &&
                auth.getWalletAddress() == root &&
                !privacy.isPrivate()
        }

        val authorization = AmlRequestAuthorization(userId, root, isCurrent)
        for (job in batch) {
            if (!isCurrent()) return true

            val recipient = database.getAddressDao().getAddressEntityByAddress(job.address)
            if (job.userId != userId || recipient?.walletId != job.walletId) {
                jobs.remove(job.txId, job.address, job.token)
                continue
            }

            val outcome = process(job, authorization, nowMillis)
            // Пока этот worker выполняется, новый запрос запуска может быть пропущен политикой KEEP.
            if (!isCurrent()) return true

            finishJob(job, outcome, nowMillis)
        }

        return jobs.hasPending(wallet.walletId)
    }

    private suspend fun finishJob(job: AutomaticAmlJob, outcome: Outcome, nowMillis: () -> Long) {
        outcome.notificationReady?.let { notify(job, ready = it) }
        val retryAfter = outcome.retryAfter
        if (retryAfter == null) {
            jobs.remove(job.txId, job.address, job.token)
        } else {
            jobs.defer(job.txId, job.address, job.token, nowMillis() + retryAfter.inWholeMilliseconds)
        }
    }

    private suspend fun process(
        job: AutomaticAmlJob,
        authorization: AmlRequestAuthorization,
        nowMillis: () -> Long,
    ): Outcome {
        val attempt = pending.blockingPayment(job.txId, job.address, job.token)
        val awaitingReport = job.submissionStarted || attempt != null
        if (awaitingReport && !job.submissionStarted) {
            markAwaitingReport(job)
        }

        val report = try {
            reports(
                job.userId, job.address, job.txId, job.token, authorization,
                attempt?.paymentTxId, attempt?.paymentExpiresAtMillis,
            ).getOrThrow()
        } catch (_: AmlError.ReportNotFound) {
            null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.w(TAG, "Статус автоматической проверки недоступен (${failure.javaClass.simpleName})")
            return if (!awaitingReport && expired(job, nowMillis())) Outcome.NeedsAttention else Outcome.Retry
        }

        if (!authorization.isCurrent()) return Outcome.Retry
        if (report != null) return reconcileReport(job, report, attempt, awaitingReport)

        // После отметки отправки 404 может означать, что сервер ещё не зарегистрировал запрос.
        if (awaitingReport) return Outcome.Retry

        return startPayment(job, authorization, nowMillis)
    }

    private suspend fun reconcileReport(
        job: AutomaticAmlJob,
        report: AmlReport,
        attempt: PendingAmlTransactionEntity?,
        awaitingReport: Boolean,
    ): Outcome {
        when (report.status) {
            AmlStatus.REVIEW_REQUIRED -> {
                markAwaitingReport(job)
                return Outcome.ReviewRequired
            }

            AmlStatus.ERROR -> {
                if (attempt != null && (attempt.paymentTxId == null || attempt.paymentTxId != report.paymentTxId)) {
                    return Outcome.Retry
                }

                attempt?.id?.let { pending.markAsError(it) }
                return Outcome.NeedsAttention
            }

            AmlStatus.SUCCESS -> {
                if (report.amlId.isNotBlank() && report.riskScore in 0.0..100.0) {
                    pending.markAsSuccessful(job.txId, job.address, job.token)
                    return if (awaitingReport) Outcome.ReportReady else Outcome.Complete
                }
            }

            AmlStatus.PENDING -> Unit
        }

        // Даже неполный отчёт или оплата на другом устройстве переводят задачу в режим сверки.
        markAwaitingReport(job)
        return Outcome.Retry
    }

    private suspend fun markAwaitingReport(job: AutomaticAmlJob) {
        pending.markAutomaticSubmissionStarted(job.txId, job.address, job.token)
    }

    private suspend fun startPayment(
        job: AutomaticAmlJob,
        authorization: AmlRequestAuthorization,
        nowMillis: () -> Long,
    ): Outcome {
        if (!enabled()) return Outcome.Complete
        if (expired(job, nowMillis())) return Outcome.NeedsAttention
        if (!eligibleSinceEnabled(job)) return Outcome.Complete

        // Старые push-задания могли быть сохранены до перехода на доверенный транспорт.
        // Для истории допуск уже получен через авторизованный Wallet API.
        if (!job.fromHistory) {
            when (verifyDeposit(job, authorization)) {
                is TransferVerification.Confirmed -> Unit
                TransferVerification.AwaitingReceipt, TransferVerification.Unavailable -> return Outcome.Retry
                TransferVerification.Rejected -> return Outcome.NeedsAttention
            }
        }
        if (!authorization.isCurrent() || !enabled()) return Outcome.Retry

        val payment = try {
            payments.pay(
                job.address,
                job.txId,
                job.token,
                automatic = true,
                authorization = authorization,
            ) {
                authorization.isCurrent() && enabled() && !expired(job, nowMillis()) && eligibleSinceEnabled(job)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.w(TAG, "Автоматическая проверка отложена (${failure.javaClass.simpleName})")
            return Outcome.Retry
        }

        return when (payment) {
            AmlPaymentOutcome.Accepted, AmlPaymentOutcome.Pending -> {
                markAwaitingReport(job)
                Outcome.Retry
            }
            AmlPaymentOutcome.Unavailable, AmlPaymentOutcome.PayerChanged -> Outcome.Retry
            is AmlPaymentOutcome.Rejected -> when (payment.error) {
                AmlError.PayerBusy, AmlError.ChainUnavailable -> Outcome.Retry
                else -> Outcome.NeedsAttention
            }
            is AmlPaymentOutcome.InsufficientBalance -> Outcome.NeedsAttention
        }
    }

    private suspend fun verifyDeposit(
        job: AutomaticAmlJob,
        authorization: AmlRequestAuthorization,
    ): TransferVerification {
        val rows = database.getTransactionsDao().events(job.txId, job.walletId)
        val deposits = rows.filter {
            it.receiverAddress == job.address && it.tokenName == job.token &&
                it.statusCode == TransactionStatusCode.SUCCESS.index && it.amount.signum() > 0
        }

        var retry = false
        for (row in deposits) {
            if (!authorization.isCurrent()) return TransferVerification.Unavailable

            val claim = TransferClaim(
                row.txId, row.eventKey.ifBlank { "legacy" }, row.senderAddress,
                row.receiverAddress, row.tokenName, row.amount, row.timestamp,
            )
            when (val proof = receipts.verify(claim)) {
                is TransferVerification.Confirmed -> return proof
                TransferVerification.AwaitingReceipt, TransferVerification.Unavailable -> retry = true
                TransferVerification.Rejected -> Unit
            }
        }

        return if (retry) TransferVerification.Unavailable else TransferVerification.Rejected
    }

    private fun eligibleSinceEnabled(job: AutomaticAmlJob): Boolean =
        !job.fromHistory || (!privacy.isPrivate() && settings.enabledSince()?.let { job.createdAt >= it } == true)

    private fun enabled(): Boolean = settings.isEnabled()

    private fun expired(job: AutomaticAmlJob, now: Long): Boolean = now - job.createdAt >= 24.hours.inWholeMilliseconds

    private suspend fun notify(job: AutomaticAmlJob, ready: Boolean) {
        val key = if (ready) "aml-ok:${job.txId}:${job.address}:${job.token}" else "aml-auto:${job.txId}"
        val transfer = NotificationTransferHint(walletId = job.walletId, recipient = job.address, token = job.token)
        val notice = AutomaticAmlNotice(key, job.txId, job.address, job.token, ready)

        delivery.postOnce(key, transfer) { id ->
            try {
                notifications.show(notice, id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: RuntimeException) {
                Log.w(TAG, "Уведомление об AML недоступно (${failure.javaClass.simpleName})")
                false
            }
        }
    }

    private companion object {
        const val BATCH_SIZE = 20
        const val TAG = "AutomaticAml"
    }
}
