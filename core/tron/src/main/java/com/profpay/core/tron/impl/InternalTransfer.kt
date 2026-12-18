package com.profpay.core.tron.impl

import com.google.protobuf.ByteString
import com.profpay.core.tron.model.InternalTransferKey
import org.tron.trident.core.ApiWrapper
import org.tron.trident.proto.Response
import java.math.BigInteger

private val transferNotes = setOf("call", "create", "suicide")

internal fun matchesInternalTransfer(
    calls: List<Response.InternalTransaction>,
    key: String,
    from: ByteString,
    to: ByteString,
    amount: BigInteger,
): Boolean {
    if (!InternalTransferKey.isValid(key) || amount.signum() <= 0) return false
    val hash = ApiWrapper.parseHex(key.removePrefix(InternalTransferKey.PREFIX))
    // Порядок внутренних вызовов зависит от настроек ноды. Повтор с другим содержимым недостоверен.
    var matched = false
    for (call in calls) {
        if (call.hash != hash) continue
        if (call.rejected || call.note.toStringUtf8() !in transferNotes ||
            call.callerAddress != from || call.transferToAddress != to
        ) return false
        val trx = call.callValueInfoList.singleOrNull { it.tokenId.isEmpty() && it.callValue > 0 } ?: return false
        if (trx.callValue.toBigInteger() != amount) return false
        matched = true
    }
    return matched
}
