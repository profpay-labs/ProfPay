package com.profpay.data.wallet.security

import android.util.Log
import com.profpay.core.crypto.EcdsaSigner
import com.profpay.core.crypto.util.ByteUtils
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.domain.security.PrivateKeyProvider
import com.profpay.domain.user.repository.AddressForRestore
import com.profpay.domain.wallet.model.local.CentralAddressLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.usecase.ProfileOwnership
import javax.inject.Inject

class WalletOwnershipProofs @Inject constructor(
    private val tron: TronAddressApi,
    private val privateKeys: PrivateKeyProvider,
) : ProfileOwnership {
    override fun generateReserve(): CentralAddressLocal {
        val generated = tron.generateSingleAddress()

        return CentralAddressLocal(
            address = generated.address,
            publicKey = generated.publicKey,
            privateKey = generated.privateKey,
        )
    }

    override suspend fun walletAddress(row: WalletAddressLocal): AddressForRestore =
        prepareAddress(row.address, privateKeys.resolve(row), "wallet")

    override fun reserveAddress(reserve: CentralAddressLocal): AddressForRestore =
        prepareAddress(reserve.address, ByteUtils.parseHex(reserve.privateKey), "central")

    override suspend fun signWallet(row: WalletAddressLocal, message: ByteArray): String =
        EcdsaSigner.sign(message, privateKeys.resolveHex(row)).toHex()

    override fun signReserve(reserve: CentralAddressLocal, message: ByteArray): String =
        EcdsaSigner.sign(message, reserve.privateKey).toHex()

    override fun signIncoming(entropy: ByteArray, index: Int, message: ByteArray): String =
        EcdsaSigner.sign(message, tron.deriveHexPrivateKeyFromEntropy(entropy, index)).toHex()

    private fun prepareAddress(storedAddress: String, privateKey: ByteArray, kind: String): AddressForRestore {
        val publicKey = try {
            EcdsaSigner.derivePublicKey(privateKey)
        } finally {
            privateKey.fill(0)
        }

        val derivedAddress = checkNotNull(tron.publicKeyToAddress(publicKey))

        val savedAddress = storedAddress.trim()
        val hexAddress = if (savedAddress.startsWith("0x", ignoreCase = true)) savedAddress.drop(2) else savedAddress

        val matches = savedAddress == derivedAddress ||
            (TRON_HEX_ADDRESS.matches(hexAddress) && tron.hexToBase58CheckAddress(hexAddress) == derivedAddress)

        if (!matches) {
            Log.w("ProfileRestore", "Saved $kind address does not match its signing key")
            error("Address ownership check failed")
        }
        return AddressForRestore(derivedAddress, ByteUtils.toHex(publicKey))
    }

    private companion object {
        val TRON_HEX_ADDRESS = Regex("41[0-9a-fA-F]{40}")
    }
}
