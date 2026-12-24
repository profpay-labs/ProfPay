package com.profpay.core.tron.impl

import com.google.protobuf.Any as ProtoAny
import com.google.protobuf.ByteString
import com.profpay.core.tron.network.TronNode
import com.profpay.core.tron.network.TronNodeManager
import io.grpc.InsecureServerCredentials
import io.grpc.okhttp.OkHttpServerBuilder
import io.grpc.stub.StreamObserver
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import java.math.BigInteger
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tron.trident.api.GrpcAPI
import org.tron.trident.api.WalletGrpc
import org.tron.trident.core.ApiWrapper
import org.tron.trident.core.ApiWrapperBuilder
import org.tron.trident.core.key.KeyPair
import org.tron.trident.crypto.SECP256K1
import org.tron.trident.crypto.tuwenitypes.Bytes
import org.tron.trident.proto.Chain
import org.tron.trident.proto.Contract
import org.tron.trident.proto.Response

class UsdtTransactionsTest {
    @Test
    fun usdtTransferPreservesTheSimulatedBodySignatureAndBandwidth() {
        val key = KeyPair.generate()
        val privateKey = ApiWrapper.parseHex(key.toPrivateKey()).toByteArray()
        val sender = key.toBase58CheckAddress()
        val recipient = "41" + "22".repeat(20)
        val amount = BigInteger.valueOf(1_234_567)
        val requests = CopyOnWriteArrayList<Contract.TriggerSmartContract>()
        val header = Chain.BlockHeader.newBuilder().setRawData(
            Chain.BlockHeader.raw.newBuilder().setNumber(0x1234).setTimestamp(1_700_000_000_000),
        )
        val head = Chain.Block.newBuilder().setBlockHeader(header).build()

        val server = OkHttpServerBuilder.forPort(InetSocketAddress("127.0.0.1", 0), InsecureServerCredentials.create())
            .addService(object : WalletGrpc.WalletImplBase() {
                override fun getNowBlock(request: GrpcAPI.EmptyMessage, observer: StreamObserver<Chain.Block>) {
                    observer.onNext(head)
                    observer.onCompleted()
                }

                override fun triggerConstantContract(
                    request: Contract.TriggerSmartContract,
                    observer: StreamObserver<Response.TransactionExtention>,
                ) {
                    requests.add(request)
                    observer.onNext(simulateTransfer(request))
                    observer.onCompleted()
                }
            })
            .build().start()

        mockkObject(TronNodeManager)
        try {
            val node = mockk<TronNode> {
                every { client(any(), any()) } answers {
                    ApiWrapperBuilder("127.0.0.1:${server.port}").withPrivateKey(firstArg()).withTimeout(2_000).build()
                }
            }
            every { TronNodeManager.executeWithFailover<Any>(any()) } answers { firstArg<(TronNode) -> Any>()(node) }
            val transactions = TransactionsImpl()

            val result = transactions.getSignedUsdtTransaction(sender, recipient, privateKey, amount)
            val bandwidth = transactions.estimateBandwidth(sender, recipient, privateKey, amount)
            val signed = Chain.Transaction.parseFrom(checkNotNull(result.signedTxn))

            val callData = "a9059cbb" + recipient.removePrefix("41").padStart(64, '0') + amount.toString(16).padStart(64, '0')
            val call = Contract.TriggerSmartContract.newBuilder()
                .setOwnerAddress(ApiWrapper.parseAddress(sender))
                .setContractAddress(ApiWrapper.parseAddress("TR7NHqjeKQxGTCi8q8ZY4pL8otSzgjLj6t"))
                .setData(ByteString.fromHex(callData))
                .build()
            assertEquals(listOf(call, call), requests)

            val expected = simulateTransfer(call).transaction.rawData.toBuilder()
                .setFeeLimit(45_000_000)
                .clearData()
                .build()
            assertTrue(expected == signed.rawData)
            assertEquals(expected.expiration, result.expiresAtMillis)
            assertEquals(0, signed.retCount)
            assertEquals(1, signed.signatureCount)

            val hash = ApiWrapper.calculateTransactionHash(signed)
            val signature = SECP256K1.Signature.decode(Bytes.wrap(signed.getSignature(0).toByteArray()))
            assertEquals(ApiWrapper.toHex(hash), result.txid)
            assertTrue(SECP256K1.verify(Bytes.wrap(hash), signature, key.rawPair.publicKey))

            // Trident прибавляет 64 байта к сериализованной транзакции. Клиент добавляет запас 50.
            assertEquals(signed.serializedSize.toLong() + 64 + 50, bandwidth.bandwidth)
        } finally {
            privateKey.fill(0)
            unmockkObject(TronNodeManager)
            server.shutdownNow()
            server.awaitTermination(5, TimeUnit.SECONDS)
        }
    }

    private fun simulateTransfer(request: Contract.TriggerSmartContract): Response.TransactionExtention {
        val contract = Chain.Transaction.Contract.newBuilder()
            .setType(Chain.Transaction.Contract.ContractType.TriggerSmartContract)
            .setParameter(ProtoAny.pack(request))
        val raw = Chain.Transaction.raw.newBuilder()
            .addContract(contract)
            .setRefBlockBytes(ByteString.fromHex("1234"))
            .setRefBlockHash(ByteString.fromHex("0102030405060708"))
            .setTimestamp(1_700_000_000_000)
            .setExpiration(1_700_001_800_000)
            .setFeeLimit(1)
            .setData(ByteString.copyFromUtf8("simulation"))
        val transaction = Chain.Transaction.newBuilder()
            .setRawData(raw)
            .addRet(Chain.Transaction.Result.newBuilder().setContractRet(Chain.Transaction.Result.contractResult.SUCCESS))

        return Response.TransactionExtention.newBuilder().setTransaction(transaction).build()
    }
}
