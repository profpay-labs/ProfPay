package com.profpay.core.tron.network

import com.google.protobuf.ByteString
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.core.tron.impl.ConfirmedTransferVerifier
import com.profpay.core.tron.impl.TransactionsImpl
import com.profpay.core.tron.impl.TransferClaim
import com.profpay.core.tron.impl.TransferVerification
import io.grpc.ChannelCredentials
import io.grpc.InsecureServerCredentials
import io.grpc.Server
import io.grpc.ServerCredentials
import io.grpc.Status
import io.grpc.StatusRuntimeException
import io.grpc.TlsChannelCredentials
import io.grpc.TlsServerCredentials
import io.grpc.okhttp.OkHttpServerBuilder
import io.grpc.stub.StreamObserver
import io.mockk.every
import io.mockk.mockk
import java.io.ByteArrayInputStream
import java.net.InetSocketAddress
import java.nio.file.Files
import java.nio.file.Path
import java.security.KeyStore
import java.util.Base64
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.tron.trident.api.GrpcAPI
import org.tron.trident.api.WalletGrpc
import org.tron.trident.api.WalletSolidityGrpc
import org.tron.trident.proto.Chain
import org.tron.trident.proto.Response

class TrustedSolidityRpcTest {
    @get:Rule
    val temporary = TemporaryFolder()

    @Test
    fun onlyAValidatedTlsPeerCanReturnAReceipt() {
        val (credentials, trusted) = localCredentials()
        val server = OkHttpServerBuilder.forPort(InetSocketAddress("127.0.0.1", 0), credentials)
            .addService(object : WalletSolidityGrpc.WalletSolidityImplBase() {
                override fun getTransactionInfoById(
                    request: GrpcAPI.BytesMessage,
                    observer: StreamObserver<Response.TransactionInfo>,
                ) {
                    observer.onNext(Response.TransactionInfo.newBuilder().setId(request.value).setBlockNumber(5).build())
                    observer.onCompleted()
                }
            })
            .build().start()

        try {
            val localName = "localhost:${server.port}"
            val wrongName = "127.0.0.1:${server.port}"
            val standard = TlsChannelCredentials.create()
            val id = ByteString.copyFromUtf8("sample")

            fun receipt(rpc: TrustedSolidityRpc) =
                rpc.read { it.getTransactionInfoById(GrpcAPI.BytesMessage.newBuilder().setValue(id).build()).id }

            assertEquals(id, receipt(TrustedSolidityRpc(listOf(localName), trusted)))
            assertNull(receipt(TrustedSolidityRpc(listOf(localName), standard)))
            assertNull(receipt(TrustedSolidityRpc(listOf(wrongName), trusted)))
            assertNull(receipt(TrustedSolidityRpc(emptyList(), trusted)))
            assertEquals(id, receipt(TrustedSolidityRpc(listOf(wrongName, localName), trusted)))
        } finally {
            server.shutdownNow()
            server.awaitTermination(5, TimeUnit.SECONDS)
        }
    }

    @Test
    fun fullAndSolidityClientsRejectPlaintext() {
        val request = GrpcAPI.EmptyMessage.getDefaultInstance()
        val calls = AtomicInteger()

        fun reply(observer: StreamObserver<Response.BlockExtention>) {
            calls.incrementAndGet()
            observer.onNext(Response.BlockExtention.getDefaultInstance())
            observer.onCompleted()
        }

        val server = OkHttpServerBuilder
            .forPort(InetSocketAddress("127.0.0.1", 0), InsecureServerCredentials.create())
            .addService(object : WalletGrpc.WalletImplBase() {
                override fun getNowBlock2(
                    request: GrpcAPI.EmptyMessage,
                    observer: StreamObserver<Response.BlockExtention>,
                ) = reply(observer)
            })
            .addService(object : WalletSolidityGrpc.WalletSolidityImplBase() {
                override fun getNowBlock2(
                    request: GrpcAPI.EmptyMessage,
                    observer: StreamObserver<Response.BlockExtention>,
                ) = reply(observer)
            })
            .build().start()

        try {
            val address = "127.0.0.1:${server.port}"
            val client = TronNode(address, address).client(timeoutMillis = 2_000)

            try {
                assertThrows(StatusRuntimeException::class.java) { client.blockingStub.getNowBlock2(request) }
                assertThrows(StatusRuntimeException::class.java) { client.blockingStubSolidity.getNowBlock2(request) }
                assertEquals(0, calls.get())
            } finally {
                client.close()
            }
        } finally {
            server.shutdownNow()
            server.awaitTermination(5, TimeUnit.SECONDS)
        }
    }

    @Test
    fun fullAndSolidityClientsUseSystemTrustAndKeepTheirOwnRoutes() {
        val identity = createLocalIdentity(temporary.root.toPath().resolve("test.p12"))
        val (credentials, _) = localCredentials(identity)
        val trustStore = temporary.root.toPath().resolve("trust.p12")
        val trustProperties = mapOf(
            "javax.net.ssl.trustStore" to trustStore.toString(),
            "javax.net.ssl.trustStorePassword" to String(PASSWORD),
        )
        val previousTrust = trustProperties.keys.associateWith(System::getProperty)
        val request = GrpcAPI.EmptyMessage.getDefaultInstance()

        KeyStore.getInstance("PKCS12").apply {
            load(null, null)
            setCertificateEntry("test", identity.getCertificate("test"))
            Files.newOutputStream(trustStore).use { store(it, PASSWORD) }
        }

        val full = OkHttpServerBuilder.forPort(InetSocketAddress("127.0.0.1", 0), credentials)
            .addService(object : WalletGrpc.WalletImplBase() {
                override fun getNowBlock2(
                    request: GrpcAPI.EmptyMessage,
                    observer: StreamObserver<Response.BlockExtention>,
                ) {
                    observer.onNext(Response.BlockExtention.newBuilder().setBlockid(ByteString.copyFromUtf8("head")).build())
                    observer.onCompleted()
                }

                override fun getNowBlock(
                    request: GrpcAPI.EmptyMessage,
                    observer: StreamObserver<Chain.Block>,
                ) {
                    // Держим вызов открытым, чтобы проверить дедлайн фабрики.
                }
            })
            .build().start()

        try {
            serve(credentials, object : WalletSolidityGrpc.WalletSolidityImplBase() {
                override fun getNowBlock2(
                    request: GrpcAPI.EmptyMessage,
                    observer: StreamObserver<Response.BlockExtention>,
                ) {
                    observer.onNext(Response.BlockExtention.newBuilder().setBlockid(ByteString.copyFromUtf8("solid")).build())
                    observer.onCompleted()
                }
            }).use { solid ->
                val node = TronNode("localhost:${full.port}", solid.target)

                val untrusted = node.client(timeoutMillis = 2_000)
                try {
                    assertEquals(Status.Code.UNAVAILABLE, assertThrows(StatusRuntimeException::class.java) {
                        untrusted.blockingStub.getNowBlock2(request)
                    }.status.code)
                    assertEquals(Status.Code.UNAVAILABLE, assertThrows(StatusRuntimeException::class.java) {
                        untrusted.blockingStubSolidity.getNowBlock2(request)
                    }.status.code)
                } finally {
                    untrusted.close()
                }

                trustProperties.forEach(System::setProperty)
                val trusted = node.client(timeoutMillis = 1_500)
                try {
                    assertEquals("head", trusted.blockingStub.getNowBlock2(request).blockid.toStringUtf8())
                    assertEquals("solid", trusted.blockingStubSolidity.getNowBlock2(request).blockid.toStringUtf8())
                    assertEquals(Status.Code.DEADLINE_EXCEEDED, assertThrows(StatusRuntimeException::class.java) {
                        trusted.blockingStub.getNowBlock(request)
                    }.status.code)
                } finally {
                    trusted.close()
                }

                val wrongRoute = node.copy(grpc = solid.target, solidityGrpc = "127.0.0.1:${solid.server.port}").client()
                try {
                    assertEquals(Status.Code.UNIMPLEMENTED, assertThrows(StatusRuntimeException::class.java) {
                        wrongRoute.blockingStub.getNowBlock2(request)
                    }.status.code)
                    assertEquals(Status.Code.UNAVAILABLE, assertThrows(StatusRuntimeException::class.java) {
                        wrongRoute.blockingStubSolidity.getNowBlock2(request)
                    }.status.code)
                } finally {
                    wrongRoute.close()
                }
            }
        } finally {
            for ((property, previous) in previousTrust) {
                if (previous == null) System.clearProperty(property) else System.setProperty(property, previous)
            }

            full.shutdownNow()
            full.awaitTermination(5, TimeUnit.SECONDS)
        }
    }

    @Test
    fun aDifferentTransactionCannotReleaseAnActivationReservation() {
        val (credentials, trusted) = localCredentials()
        val timestamp = 42L
        val unrelated = Chain.Transaction.newBuilder()
            .setRawData(Chain.Transaction.raw.newBuilder().setTimestamp(timestamp))
            .build()
        val wrongReplies = AtomicInteger()

        serve(credentials, object : WalletSolidityGrpc.WalletSolidityImplBase() {
            override fun getTransactionById(
                request: GrpcAPI.BytesMessage,
                observer: StreamObserver<Chain.Transaction>,
            ) {
                val transaction = if (wrongReplies.getAndIncrement() == 0) unrelated else Chain.Transaction.getDefaultInstance()
                observer.onNext(transaction)
                observer.onCompleted()
            }

            override fun getNowBlock2(
                request: GrpcAPI.EmptyMessage,
                observer: StreamObserver<Response.BlockExtention>,
            ) {
                val header = Chain.BlockHeader.newBuilder()
                    .setRawData(Chain.BlockHeader.raw.newBuilder().setTimestamp(timestamp + 1))
                observer.onNext(Response.BlockExtention.newBuilder().setBlockHeader(header).build())
                observer.onCompleted()
            }
        }).use { peer ->
            val rpc = TrustedSolidityRpc(listOf(peer.target), trusted)
            val requestedId = "00".repeat(32)
            val transactions = TransactionsImpl(rpc)

            assertFalse(transactions.activationCanBeReleased(requestedId, timestamp))
            assertTrue(transactions.activationCanBeReleased(requestedId, timestamp))
        }
    }

    @Test
    fun usdtDepositsRequireTheExactFinalReceiptAndTransferLog() = runBlocking {
        val (credentials, trusted) = localCredentials()
        val claim = TransferClaim(
            txId = "ab".repeat(32),
            eventKey = "log:0",
            sender = "41" + "11".repeat(20),
            recipient = "41" + "22".repeat(20),
            token = "USDT",
            amount = 5_000_000.toBigInteger(),
            timestamp = 42L,
        )
        val addresses = mockk<TronAddressApi> { every { isValidTronAddress(any()) } returns true }
        val receipt = Response.TransactionInfo.newBuilder()
            .setId(ByteString.fromHex(claim.txId))
            .setBlockNumber(5)
            .setBlockTimeStamp(42)
            .setReceipt(Response.ResourceReceipt.newBuilder().setResult(Chain.Transaction.Result.contractResult.SUCCESS))
            .addLog(
                Response.TransactionInfo.Log.newBuilder()
                    .setAddress(ByteString.fromHex("a614f803b6fd780986a42c78ec9c7f77e6ded13c"))
                    .addTopics(ByteString.fromHex("ddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef"))
                    .addTopics(ByteString.fromHex("00".repeat(12) + "11".repeat(20)))
                    .addTopics(ByteString.fromHex("00".repeat(12) + "22".repeat(20)))
                    .setData(ByteString.fromHex("00".repeat(29) + "4c4b40")),
            )
            .build()
        val reply = AtomicReference(receipt)

        serve(credentials, object : WalletSolidityGrpc.WalletSolidityImplBase() {
            override fun getTransactionInfoById(
                request: GrpcAPI.BytesMessage,
                observer: StreamObserver<Response.TransactionInfo>,
            ) {
                observer.onNext(reply.get())
                observer.onCompleted()
            }
        }).use { peer ->
            val verifier = ConfirmedTransferVerifier(addresses, TrustedSolidityRpc(listOf(peer.target), trusted))
            assertEquals(TransferVerification.Confirmed("log:0"), verifier.verify(claim))
            assertEquals(TransferVerification.Rejected, verifier.verify(claim.copy(amount = 1.toBigInteger())))

            val foreignContract = receipt.getLog(0).toBuilder().setAddress(ByteString.copyFrom(ByteArray(20)))
            for (invalid in listOf(
                receipt.toBuilder().setLog(0, foreignContract).build(),
                receipt.toBuilder().setBlockTimeStamp(41).build(),
                receipt.toBuilder().setResultValue(1).build(),
            )) {
                reply.set(invalid)
                assertEquals(TransferVerification.Rejected, verifier.verify(claim))
            }

            reply.set(Response.TransactionInfo.getDefaultInstance())
            assertEquals(TransferVerification.AwaitingReceipt, verifier.verify(claim))

            reply.set(receipt.toBuilder().setId(ByteString.copyFrom(ByteArray(32))).build())
            assertEquals(TransferVerification.Unavailable, verifier.verify(claim))

            reply.set(receipt)
            assertEquals(TransferVerification.Confirmed("log:0"), verifier.verify(claim))
        }
    }

    @Test
    fun aTimedOutPeerCanUseOnlyAnotherTrustedPeerAndTotalsRemainUnknownWithoutIt() = runBlocking {
        val (credentials, trusted) = localCredentials()
        val id = "11".repeat(32)
        val sender = "synthetic-sender"
        val recipient = "synthetic-recipient"
        val addresses = mockk<TronAddressApi> {
            every { isValidTronAddress(sender) } returns true
            every { isValidTronAddress(recipient) } returns true
        }
        val claim = TransferClaim(id, "trx", sender, recipient, "TRX", 1.toBigInteger(), 42L)
        val requests = AtomicInteger()
        val backupRequests = AtomicInteger()

        serve(credentials, object : WalletSolidityGrpc.WalletSolidityImplBase() {
            override fun getTransactionInfoById(
                request: GrpcAPI.BytesMessage,
                observer: StreamObserver<Response.TransactionInfo>,
            ) {
                requests.incrementAndGet()
                // Локальный имитатор оставляет запрос открытым до дедлайна клиента.
            }
        }).use { slow ->
            serve(credentials, object : WalletSolidityGrpc.WalletSolidityImplBase() {
                override fun getTransactionInfoById(
                    request: GrpcAPI.BytesMessage,
                    observer: StreamObserver<Response.TransactionInfo>,
                ) {
                    backupRequests.incrementAndGet()
                    observer.onNext(
                        Response.TransactionInfo.newBuilder()
                            .setBlockNumber(5)
                            .setBlockTimeStamp(42)
                            .setId(ByteString.copyFromUtf8("unrelated"))
                            .build(),
                    )
                    observer.onCompleted()
                }
            }).use { backup ->
                val rpc = TrustedSolidityRpc(listOf(slow.target, backup.target), trusted, timeoutMillis = 1_200)
                assertEquals(TransferVerification.Unavailable, ConfirmedTransferVerifier(addresses, rpc).verify(claim))
                assertEquals(1, backupRequests.get())
            }

            val rpc = TrustedSolidityRpc(listOf(slow.target, "127.0.0.1:${slow.server.port}"), trusted, timeoutMillis = 1_200)
            assertEquals(TransferVerification.Unavailable, ConfirmedTransferVerifier(addresses, rpc).verify(claim))
            assertEquals(2, requests.get())
        }
    }

    private fun serve(credentials: ServerCredentials, service: WalletSolidityGrpc.WalletSolidityImplBase): TestPeer {
        val server = OkHttpServerBuilder.forPort(InetSocketAddress("127.0.0.1", 0), credentials)
            .addService(service)
            .build()
            .start()

        return TestPeer(server)
    }

    private class TestPeer(val server: Server) : AutoCloseable {
        val target get() = "localhost:${server.port}"

        override fun close() {
            server.shutdownNow()
            server.awaitTermination(5, TimeUnit.SECONDS)
        }
    }

    private fun localCredentials(
        store: KeyStore = createLocalIdentity(temporary.root.toPath().resolve("test.p12")),
    ): Pair<ServerCredentials, ChannelCredentials> {
        val certificate = pem("CERTIFICATE", store.getCertificate("test").encoded)
        val privateKey = pem("PRIVATE KEY", store.getKey("test", PASSWORD).encoded)
        val credentials = certificate().use { cert ->
            privateKey().use { key ->
                TlsServerCredentials.newBuilder().keyManager(cert, key).build()
            }
        }
        val trusted = certificate().use { TlsChannelCredentials.newBuilder().trustManager(it).build() }

        return credentials to trusted
    }

    private fun createLocalIdentity(path: Path): KeyStore {
        val executable = Path.of(System.getProperty("java.home"), "bin", "keytool")
        val process = ProcessBuilder(
            executable.toString(), "-genkeypair", "-alias", "test", "-keyalg", "EC",
            "-keystore", path.toString(), "-storepass", String(PASSWORD), "-storetype", "PKCS12",
            "-dname", "CN=localhost", "-ext", "SAN=DNS:localhost", "-validity", "1",
        ).redirectErrorStream(true).start()
        check(process.waitFor(20, TimeUnit.SECONDS) && process.exitValue() == 0) {
            process.destroyForcibly()
            "Could not generate the local TLS fixture"
        }

        return KeyStore.getInstance("PKCS12").apply {
            Files.newInputStream(path).use { load(it, PASSWORD) }
        }
    }

    private fun pem(type: String, data: ByteArray): () -> ByteArrayInputStream {
        val encoded = Base64.getMimeEncoder().encodeToString(data)
        val bytes = "-----BEGIN $type-----\n$encoded\n-----END $type-----\n".toByteArray()

        return { bytes.inputStream() }
    }

    private companion object {
        val PASSWORD = "local-test".toCharArray()
    }
}
