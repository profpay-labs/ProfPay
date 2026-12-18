package com.profpay.core.tron

import com.google.protobuf.ByteString
import com.profpay.core.tron.impl.matchesInternalTransfer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.tron.trident.proto.Response
import java.math.BigInteger

class InternalTransferTest {
    private val from = ByteString.copyFrom(ByteArray(21) { 1 })
    private val to = ByteString.copyFrom(ByteArray(21) { 2 })
    private val key = "internal:" + "ab".repeat(32)
    private val amount = BigInteger.valueOf(28_750_038)
    private val native = Response.InternalTransaction.CallValueInfo.newBuilder()
        .setCallValue(amount.longValueExact()).build()
    private val trc10 = native.toBuilder().setTokenId("10").build()
    private val call = Response.InternalTransaction.newBuilder()
        .setHash(ByteString.copyFrom(ByteArray(32) { 0xab.toByte() }))
        .setCallerAddress(from).setTransferToAddress(to)
        .setNote(ByteString.copyFromUtf8("call"))
        .addCallValueInfo(native).addCallValueInfo(trc10).build()

    private fun matches(vararg calls: Response.InternalTransaction) =
        matchesInternalTransfer(calls.toList(), key, from, to, amount)

    @Test
    fun extraEnergyOperationAndReorderedValuesDoNotChangeTheTransfer() {
        val energy = call.toBuilder().setHash(ByteString.copyFrom(ByteArray(32) { 3 }))
            .setNote(ByteString.copyFromUtf8("unDelegateResourceOfEnergy")).build()
        val reordered = call.toBuilder().clearCallValueInfo().addCallValueInfo(trc10).addCallValueInfo(native).build()
        assertTrue(matches(call))
        assertTrue(matches(energy, reordered))
        assertTrue(matches(call, call))
        assertFalse(matches(energy))
    }

    @Test
    fun rejectsWrongIdentityRejectedCallsAndConflictingPayloads() {
        val wrongAmount = call.toBuilder().setCallValueInfo(0, native.toBuilder().setCallValue(1)).build()
        assertFalse(matches(wrongAmount))
        assertFalse(matches(call, wrongAmount))
        assertFalse(matches(call.toBuilder().setRejected(true).build()))
        assertFalse(matches(call.toBuilder().setCallerAddress(to).build()))
        assertFalse(matches(call.toBuilder().setTransferToAddress(from).build()))
        assertFalse(matches(call.toBuilder().setNote(ByteString.copyFromUtf8("unDelegateResourceOfEnergy")).build()))
        assertFalse(matches(call.toBuilder().clearCallValueInfo().addCallValueInfo(trc10).build()))
        assertFalse(matches(call.toBuilder().addCallValueInfo(native).build()))
        for (bad in listOf("internal:0:0", "internal:" + "cd".repeat(32), key.dropLast(1), key + ":1")) {
            assertFalse(matchesInternalTransfer(listOf(call), bad, from, to, amount))
        }
    }
}
