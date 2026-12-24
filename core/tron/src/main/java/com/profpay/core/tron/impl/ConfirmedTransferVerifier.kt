package com.profpay.core.tron.impl

import com.google.protobuf.ByteString
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.core.tron.network.TrustedSolidityRpc
import io.grpc.Status
import io.grpc.StatusRuntimeException
import java.math.BigInteger
import java.security.MessageDigest
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import org.tron.trident.api.GrpcAPI
import org.tron.trident.api.WalletSolidityGrpc
import org.tron.trident.core.ApiWrapper
import org.tron.trident.proto.Chain
import org.tron.trident.proto.Contract
import org.tron.trident.proto.Response

data class TransferClaim(
    val txId: String,
    val eventKey: String,
    val sender: String,
    val recipient: String,
    val token: String,
    val amount: BigInteger,
    val timestamp: Long,
)

sealed interface TransferVerification {
    data class Confirmed(val eventKey: String) : TransferVerification
    data object AwaitingReceipt : TransferVerification
    data object Unavailable : TransferVerification
    data object Rejected : TransferVerification
}

interface TransferReceiptVerifier {
    suspend fun verify(claim: TransferClaim): TransferVerification
    suspend fun confirmedTrxBalance(address: String): BigInteger?
}

class ConfirmedTransferVerifier internal constructor(
    private val addresses: TronAddressApi,
    private val rpc: TrustedSolidityRpc,
) : TransferReceiptVerifier {
    @Inject
    constructor(addresses: TronAddressApi) : this(addresses, TrustedSolidityRpc.configured)

    // Проверка через solidity RPC не требует ключа кошелька.
    override suspend fun verify(claim: TransferClaim): TransferVerification = runInterruptible(Dispatchers.IO) {
        if (claim.amount.signum() <= 0 || !TX_ID.matches(claim.txId) ||
            !addresses.isValidTronAddress(claim.sender) || !addresses.isValidTronAddress(claim.recipient)
        ) return@runInterruptible TransferVerification.Rejected

        val request = GrpcAPI.BytesMessage
            .newBuilder()
            .setValue(ApiWrapper.parseHex(claim.txId))
            .build()

        rpc.read { stub ->
            try {
                verifyReceipt(stub, request, claim)
            } catch (error: StatusRuntimeException) {
                if (error.status.code != Status.Code.NOT_FOUND) throw error

                TransferVerification.AwaitingReceipt
            }
        } ?: TransferVerification.Unavailable
    }

    override suspend fun confirmedTrxBalance(address: String): BigInteger? = runInterruptible(Dispatchers.IO) {
        val request = GrpcAPI.AccountAddressMessage.newBuilder()
            .setAddress(ApiWrapper.parseAddress(address))
            .build()

        rpc.read { stub ->
            val account = stub.getAccount(request)
            account.balance.toBigInteger().takeIf { account.address == request.address }
        }
    }

    private fun verifyReceipt(
        stub: WalletSolidityGrpc.WalletSolidityBlockingStub,
        request: GrpcAPI.BytesMessage,
        claim: TransferClaim,
    ): TransferVerification {
        val info = stub.getTransactionInfoById(request)

        if (info.id.isEmpty || info.blockNumber <= 0) {
            return TransferVerification.AwaitingReceipt
        }

        if (info.id != request.value) throw Status.DATA_LOSS.asRuntimeException()
        if (info.blockTimeStamp != claim.timestamp || info.resultValue != 0) {
            return TransferVerification.Rejected
        }

        val key = when (claim.token) {
            "USDT" -> verifyUsdt(claim, info)
            "TRX" -> return verifyTrxReceipt(stub, request, claim, info)
            else -> null
        }

        return key?.let { TransferVerification.Confirmed(it) } ?: TransferVerification.Rejected
    }

    private fun verifyTrxReceipt(
        stub: WalletSolidityGrpc.WalletSolidityBlockingStub,
        request: GrpcAPI.BytesMessage,
        claim: TransferClaim,
        info: Response.TransactionInfo,
    ): TransferVerification {
        val tx = stub.getTransactionById(request)
        if (!tx.hasRawData()) return TransferVerification.AwaitingReceipt
        if (!verifyTrx(claim, info, tx)) return TransferVerification.Rejected

        val key = if (claim.eventKey == "legacy") "trx" else claim.eventKey

        return TransferVerification.Confirmed(key)
    }

    private fun verifyUsdt(claim: TransferClaim, info: Response.TransactionInfo): String? {
        if (info.receipt.result.name != "SUCCESS") return null

        val from = topic(claim.sender)
        val to = topic(claim.recipient)

        return info.logList
            .withIndex()
            .firstOrNull { (index, log) ->
                (claim.eventKey == "legacy" || claim.eventKey == "log:$index") &&
                    log.address == USDT &&
                    log.topicsCount == 3 &&
                    log.getTopics(0) == TRANSFER &&
                    log.getTopics(1) == from &&
                    log.getTopics(2) == to &&
                    log.data.size() == 32 &&
                    BigInteger(1, log.data.toByteArray()) == claim.amount
            }?.let { "log:" + it.index }
    }

    private fun verifyTrx(claim: TransferClaim, info: Response.TransactionInfo, tx: Chain.Transaction): Boolean {
        val hash = MessageDigest.getInstance("SHA-256").digest(tx.rawData.toByteArray())
        if (!hash.contentEquals(info.id.toByteArray())) throw Status.DATA_LOSS.asRuntimeException()
        if (tx.retList.singleOrNull()?.contractRet?.name != "SUCCESS") return false

        val from = ApiWrapper.parseAddress(claim.sender)
        val to = ApiWrapper.parseAddress(claim.recipient)
        val contract = tx.rawData.contractList.singleOrNull() ?: return false

        if (contract.type.name == "TransferContract") {
            val value = Contract.TransferContract.parseFrom(contract.parameter.value)

            return claim.eventKey in setOf("legacy", "trx") &&
                value.ownerAddress == from &&
                value.toAddress == to &&
                value.amount.toBigInteger() == claim.amount
        }

        if (info.receipt.result.name != "SUCCESS") return false

        if (claim.eventKey == "attached") {
            return when (contract.type.name) {
                "TriggerSmartContract" -> Contract.TriggerSmartContract.parseFrom(contract.parameter.value).let {
                    it.ownerAddress == from && it.contractAddress == to && it.callValue.toBigInteger() == claim.amount
                }
                "CreateSmartContract" -> Contract.CreateSmartContract.parseFrom(contract.parameter.value).let {
                    it.ownerAddress == from && info.contractAddress == to && it.newContract.callValue.toBigInteger() == claim.amount
                }
                else -> false
            }
        }

        return matchesInternalTransfer(info.internalTransactionsList, claim.eventKey, from, to, claim.amount)
    }

    private fun topic(address: String): ByteString =
        ByteString.copyFrom(ByteArray(12)).concat(ApiWrapper.parseAddress(address).substring(1))

    private companion object {
        val TX_ID = Regex("[0-9a-f]{64}")
        val USDT: ByteString = ApiWrapper.parseAddress("TR7NHqjeKQxGTCi8q8ZY4pL8otSzgjLj6t").substring(1)
        val TRANSFER: ByteString = ApiWrapper.parseHex("ddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef")
    }
}
