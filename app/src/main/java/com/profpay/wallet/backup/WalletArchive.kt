package com.profpay.wallet.backup

import com.profpay.core.crypto.WalletFile
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.UUID

internal data class BackupItem(val address: String, val name: String, val addressCount: Int)

internal class WalletEntry(
    val name: String,
    val address: String,
    val entropy: ByteArray,
    val active: List<Int>,
    val archived: List<Int>,
) {
    fun validate() {
        require(name.length <= 256 && address.length == 34)
        require(entropy.size in 16..32 && entropy.size % 4 == 0)
        require(active.size == 6)

        val cells = active + archived
        require(cells.all { it in 1..998 } && cells.distinct().size == cells.size)
    }

    fun validateCurrentCells(indices: List<Int>) {
        require(indices.size == 6 && indices.distinct().size == 6 && indices.all { it in 1..998 })
        val maximum = (active + archived).max()

        // Перевыпуск может только назначить новый индекс, сохранив позиции остальных сот.
        require(indices.withIndex().all { (slot, index) -> index == active[slot] || index > maximum })
        require(indices.max() >= maximum)
    }

    val item get() = BackupItem(address, name, 1 + active.size + archived.size)
}

internal class ReserveEntry(val address: String, val key: ByteArray)

internal class WalletArchive(
    val owner: Long,
    val entries: List<WalletEntry>,
    val reserve: ReserveEntry?,
    val id: String = UUID.randomUUID().toString(),
    val signingSeed: ByteArray = WalletFile.signingSeed(),
) : Closeable {
    init {
        require(owner > 0 && entries.size in 1..100)
        require(entries.distinctBy { it.address }.size == entries.size)
        require(entries.sumOf { it.item.addressCount } + (if (reserve == null) 0 else 1) <= 1000)
        require(reserve == null || (reserve.address.length == 34 && reserve.key.size == 32))
        require(signingSeed.size == 32 && UUID.fromString(id).toString() == id)
        entries.forEach(WalletEntry::validate)
    }

    fun seal(key: WalletFile): ByteArray {
        val buffer = SecretBuffer()
        try {
            val out = DataOutputStream(buffer)
            out.writeUTF(id)
            out.writeLong(owner)
            out.write(signingSeed)
            out.writeByte(entries.size)

            for (wallet in entries) {
                out.writeUTF(wallet.address)
                out.writeUTF(wallet.name)
                out.writeByte(wallet.entropy.size)
                out.write(wallet.entropy)
                wallet.active.forEach(out::writeShort)
                out.writeShort(wallet.archived.size)
                wallet.archived.forEach(out::writeShort)
            }

            out.writeBoolean(reserve != null)
            if (reserve != null) {
                out.writeUTF(reserve.address)
                out.write(reserve.key)
            }

            val payload = buffer.toByteArray()
            return try {
                key.encrypt(payload)
            } finally {
                payload.fill(0)
            }
        } finally {
            buffer.close()
        }
    }

    override fun close() {
        signingSeed.fill(0)
        entries.forEach { it.entropy.fill(0) }
        reserve?.key?.fill(0)
    }

    companion object {
        fun open(file: ByteArray, password: CharArray): WalletArchive {
            val raw = WalletFile.open(file, password)
            val secrets = mutableListOf<ByteArray>()
            val input = DataInputStream(ByteArrayInputStream(raw))

            fun secret(size: Int): ByteArray {
                val value = ByteArray(size)
                secrets.add(value)
                input.readFully(value)

                return value
            }

            try {
                val id = input.readUTF()
                val owner = input.readLong()
                val seed = secret(32)
                val count = input.readUnsignedByte()
                require(count in 1..100)

                val wallets = List(count) {
                    val address = input.readUTF()
                    val name = input.readUTF()
                    val entropy = secret(input.readUnsignedByte())
                    val active = List(6) { input.readUnsignedShort() }
                    val archivedCount = input.readUnsignedShort()
                    require(archivedCount <= 992)
                    val archived = List(archivedCount) { input.readUnsignedShort() }

                    WalletEntry(name, address, entropy, active, archived)
                }
                val reserve = if (input.readBoolean()) ReserveEntry(input.readUTF(), secret(32)) else null
                require(input.read() == -1)

                val archive = WalletArchive(owner, wallets, reserve, id, seed)
                secrets.clear()

                return archive
            } finally {
                secrets.forEach { it.fill(0) }
                raw.fill(0)
            }
        }
    }
}

private class SecretBuffer : ByteArrayOutputStream(WalletFile.MAX_PAYLOAD) {
    override fun close() {
        buf.fill(0)
        super.close()
    }
}
