package com.geckotap.seeker

import com.geckotap.seeker.data.SolanaTxBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class SolanaTxBuilderTest {

    private val sender = "Ho5vmods3ZvjAegHJ8mZTnDa1zbp2Rw4HDNy8Ni2bjfU"
    private val recipient = "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v"
    private val blockhash = "9e468tu8g7ahB7bQ6E48z1f8bG1q4z8q4z8q4z8q4z8q"

    @Test
    fun buildsValidSolTransferLegacyTransaction() {
        val lamports = SolanaTxBuilder.solToLamports(0.05)
        assertEquals(50_000_000L, lamports)

        val tx = SolanaTxBuilder.buildSolTransferTransaction(
            fromPubkeyBase58 = sender,
            toPubkeyBase58 = recipient,
            lamports = lamports,
            recentBlockhashBase58 = blockhash,
        )

        // 1 byte sig count + 64 zero sig bytes
        assertEquals(1.toByte(), tx[0])
        // Message header starts at byte 65: [1 signer, 0 readonly signed, 1 readonly unsigned (SystemProgram)]
        assertEquals(1.toByte(), tx[65])
        assertEquals(0.toByte(), tx[66])
        assertEquals(1.toByte(), tx[67])
        // 3 account keys (from, to, SystemProgram)
        assertEquals(3.toByte(), tx[68])

        // Verify SystemProgram Transfer instruction data at the end (12 bytes: u32=2 + u64=lamports)
        val dataStart = tx.size - 12
        val buf = ByteBuffer.wrap(tx, dataStart, 12).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(2, buf.int)
        assertEquals(50_000_000L, buf.long)
    }

    @Test
    fun includesOptionalSplMemoInstruction() {
        val tx = SolanaTxBuilder.buildSolTransferTransaction(
            fromPubkeyBase58 = sender,
            toPubkeyBase58 = recipient,
            lamports = 10_000_000L,
            recentBlockhashBase58 = blockhash,
            memo = "GeckoTap-Verified",
        )
        // Header: 2 readonly unsigned accounts (SystemProgram + MemoProgram)
        assertEquals(2.toByte(), tx[67])
        // 4 account keys total
        assertEquals(4.toByte(), tx[68])
        val txString = String(tx, Charsets.UTF_8)
        assertTrue(txString.contains("GeckoTap-Verified"))
    }
}
