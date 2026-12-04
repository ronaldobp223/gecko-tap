package com.geckotap.seeker.data

import com.funkatronics.encoders.Base58
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure-Kotlin Solana Legacy Transaction wire serializer for Mobile Wallet Adapter (MWA)
 * & Seeker Connect `signAndSendTransactions`.
 *
 * Builds standard Solana SystemProgram Transfer transactions (+ optional Memo v2) with exact
 * compact-u16 framing and little-endian instruction payloads.
 */
object SolanaTxBuilder {
    const val SYSTEM_PROGRAM_ID = "11111111111111111111111111111111"
    const val MEMO_PROGRAM_ID = "MemoSq4gqABAXKb96qnH8TysNcWxMyWCqXgDLGmfcHr"
    const val LAMPORTS_PER_SOL = 1_000_000_000L

    fun solToLamports(sol: Double): Long {
        require(sol.isFinite() && sol > 0.0) { "SOL amount must be positive" }
        return (sol * LAMPORTS_PER_SOL).toLong().coerceAtLeast(1L)
    }

    /**
     * Serializes an unsigned Solana legacy transaction ready for MWA / Seeker Connect signing.
     */
    fun buildSolTransferTransaction(
        fromPubkeyBase58: String,
        toPubkeyBase58: String,
        lamports: Long,
        recentBlockhashBase58: String,
        memo: String? = null,
    ): ByteArray {
        require(lamports > 0L) { "Transfer lamports must be > 0" }

        val fromBytes = decodePubkey32(fromPubkeyBase58, "sender")
        val toBytes = decodePubkey32(toPubkeyBase58, "recipient")
        val systemBytes = decodePubkey32(SYSTEM_PROGRAM_ID, "system program")
        val blockhashBytes = decodePubkey32(recentBlockhashBase58, "recent blockhash")

        val sameAccount = fromPubkeyBase58 == toPubkeyBase58
        val cleanMemo = memo?.trim()?.take(180)?.takeIf { it.isNotEmpty() }
        val memoBytes = cleanMemo?.let { decodePubkey32(MEMO_PROGRAM_ID, "memo program") }

        val accountKeys = mutableListOf<ByteArray>()
        accountKeys.add(fromBytes) // index 0: fee payer & signer (writable)
        val toIndex = if (sameAccount) {
            0
        } else {
            accountKeys.add(toBytes)
            1
        }
        val systemIndex = accountKeys.size
        accountKeys.add(systemBytes)

        val memoIndex = if (memoBytes != null) {
            val idx = accountKeys.size
            accountKeys.add(memoBytes)
            idx
        } else {
            -1
        }

        val numReadonlyUnsigned = if (memoBytes != null) 2 else 1

        val out = ByteArrayOutputStream()

        // 1. Signatures section: 1 empty 64-byte placeholder for the fee payer (filled by wallet)
        writeCompactU16(out, 1)
        out.write(ByteArray(64))

        // 2. Message header: [numRequiredSignatures, numReadonlySigned, numReadonlyUnsigned]
        out.write(1)
        out.write(0)
        out.write(numReadonlyUnsigned)

        // 3. Account addresses
        writeCompactU16(out, accountKeys.size)
        for (key in accountKeys) {
            out.write(key)
        }

        // 4. Recent blockhash (32 bytes)
        out.write(blockhashBytes)

        // 5. Instructions
        val instructionCount = if (cleanMemo != null) 2 else 1
        writeCompactU16(out, instructionCount)

        // Instruction 1: SystemProgram::Transfer (instruction index = 2u32 LE, lamports = u64 LE)
        val transferData = ByteBuffer.allocate(12)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(2)
            .putLong(lamports)
            .array()

        out.write(systemIndex)
        writeCompactU16(out, 2)
        out.write(0) // from
        out.write(toIndex) // to
        writeCompactU16(out, transferData.size)
        out.write(transferData)

        // Instruction 2 (optional): SPL Memo v2
        if (cleanMemo != null && memoIndex >= 0) {
            val memoPayload = cleanMemo.toByteArray(Charsets.UTF_8)
            out.write(memoIndex)
            writeCompactU16(out, 1)
            out.write(0) // signer
            writeCompactU16(out, memoPayload.size)
            out.write(memoPayload)
        }

        return out.toByteArray()
    }

    internal fun writeCompactU16(out: ByteArrayOutputStream, value: Int) {
        var rem = value
        while (true) {
            var elem = rem and 0x7f
            rem = rem ushr 7
            if (rem == 0) {
                out.write(elem)
                break
            } else {
                elem = elem or 0x80
                out.write(elem)
            }
        }
    }

    private fun decodePubkey32(base58: String, label: String): ByteArray {
        val bytes = Base58.decode(base58.trim())
        require(bytes.size == 32) { "Invalid $label pubkey length (${bytes.size} bytes)" }
        return bytes
    }
}
