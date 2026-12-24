package com.profpay.core.tron.network

import com.profpay.core.tron.BuildConfig
import io.grpc.ChannelCredentials
import io.grpc.StatusRuntimeException
import io.grpc.TlsChannelCredentials
import io.grpc.okhttp.OkHttpChannelBuilder
import org.tron.trident.api.WalletSolidityGrpc
import java.util.concurrent.TimeUnit

internal class TrustedSolidityRpc(
    private val targets: List<String>,
    private val credentials: ChannelCredentials,
    private val timeoutMillis: Long = 5_000,
) {
    fun <T> read(request: (WalletSolidityGrpc.WalletSolidityBlockingStub) -> T): T? {
        for (target in targets) {
            val channel = OkHttpChannelBuilder.forTarget(target, credentials).build()

            try {
                val stub = WalletSolidityGrpc.newBlockingStub(channel).withDeadlineAfter(timeoutMillis, TimeUnit.MILLISECONDS)
                return request(stub)
            } catch (failure: StatusRuntimeException) {
                if (Thread.currentThread().isInterrupted) throw failure
            } finally {
                channel.shutdownNow()
            }
        }

        return null
    }

    companion object {
        val configured = TrustedSolidityRpc(
            listOf(BuildConfig.TRON_TRUSTED_SOLIDITY_GRPC, BuildConfig.TRON_TRUSTED_BACKUP_SOLIDITY_GRPC)
                .filter(String::isNotEmpty).distinct(),
            TlsChannelCredentials.create(),
        )
    }
}
