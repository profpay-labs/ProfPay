package com.profpay.core.tron.network

import android.util.Log
import com.profpay.core.tron.BuildConfig
import io.grpc.Status
import io.grpc.StatusRuntimeException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.tron.trident.core.ApiWrapperBuilder

class TronUnavailableException(cause: Throwable) : Exception("TRON unavailable", cause)

data class TronNode(
    val grpc: String,
    val solidityGrpc: String,
) {
    internal fun client(key: String? = null, timeoutMillis: Int = 8_000) =
        ApiWrapperBuilder(grpc)
            .withGrpcEndpointSolidity(solidityGrpc)
            .withTLS()
            .withTimeout(timeoutMillis.toLong())
            .apply { if (key != null) withPrivateKey(key) }
            .build()
}

/**
 * Менеджер TRON нод с failover логикой.
 * При ошибке переключается на следующую ноду.
 */
object TronNodeManager {

    private val nodes = buildList {
        add(TronNode("tron-grpc.profpay.me:443", BuildConfig.TRON_TRUSTED_SOLIDITY_GRPC))
        if (BuildConfig.TRON_BACKUP_GRPC.isNotBlank()) {
            add(TronNode(BuildConfig.TRON_BACKUP_GRPC, BuildConfig.TRON_BACKUP_SOLIDITY_GRPC))
        }
    }

    fun <T> executeOnce(block: (TronNode) -> T): T = try {
        block(nodes[currentIndex])
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        throw classify(error)
    }

    @Volatile private var currentIndex = 0

    fun <T> executeWithFailover(block: (TronNode) -> T): T {
        var lastException: Exception? = null
        val start = currentIndex

        repeat(nodes.size) { attempt ->
            val node = nodes[(start + attempt) % nodes.size]
            try {
                val result = block(node)
                currentIndex = (start + attempt) % nodes.size
                return result
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "TRON request failed (" + e.javaClass.simpleName + ")")
                val failure = classify(e)
                if (failure !is TronUnavailableException) throw failure
                lastException = failure
            }
        }

        throw checkNotNull(lastException)
    }

    suspend fun <T> executeWithFailoverSuspend(block: suspend (TronNode) -> T): T {
        return withContext(Dispatchers.IO) {
            var lastException: Exception? = null
            val start = currentIndex

            repeat(nodes.size) { attempt ->
                val node = nodes[(start + attempt) % nodes.size]
                try {
                    val result = block(node)
                    currentIndex = (start + attempt) % nodes.size
                    return@withContext result
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Blocking stub оборачивает прерывание потока в статус CANCELLED.
                    ensureActive()

                    val failure = if (e is StatusRuntimeException && e.status.code == Status.Code.CANCELLED) {
                        TronUnavailableException(e)
                    } else {
                        classify(e)
                    }
                    if (failure !is TronUnavailableException) throw failure

                    Log.w(TAG, "TRON read failed (" + e.javaClass.simpleName + ")")
                    lastException = failure
                }
            }

            throw checkNotNull(lastException)
        }
    }

    private fun classify(error: Exception): Exception {
        val unavailable = generateSequence<Throwable>(error) { it.cause }.take(8).any {
            it is java.io.IOException || (it is StatusRuntimeException &&
                it.status.code in setOf(Status.Code.UNAVAILABLE, Status.Code.DEADLINE_EXCEEDED, Status.Code.RESOURCE_EXHAUSTED))
        }
        return if (unavailable) TronUnavailableException(error) else error
    }

    private const val TAG = "TronNodeManager"
}
