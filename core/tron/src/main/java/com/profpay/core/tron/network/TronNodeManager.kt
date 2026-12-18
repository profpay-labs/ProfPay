package com.profpay.core.tron.network

import android.util.Log
import io.grpc.Status
import io.grpc.StatusRuntimeException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.tron.trident.core.ApiWrapper

class TronUnavailableException(cause: Throwable) : Exception("TRON unavailable", cause)

data class TronNode(
    val grpc: String,
    val solidityGrpc: String,
) {
    // Таймаут задаётся на уровне gRPC. Отмена корутины сама по себе не прерывает blocking stub.
    internal fun client(key: String) = ApiWrapper(grpc, solidityGrpc, key, 8_000)
}

/**
 * Менеджер TRON нод с failover логикой.
 * При ошибке переключается на следующую ноду.
 */
object TronNodeManager {

    private val nodes = listOf(
        TronNode("45.137.214.148:59151", "45.137.214.148:50061"),
        // резервные ноды при необходимости
    )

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
                lastException = e
            }
        }

        throw classify(checkNotNull(lastException))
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
                    Log.w(TAG, "TRON request failed (" + e.javaClass.simpleName + ")")
                    lastException = e
                }
            }

            throw classify(checkNotNull(lastException))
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
