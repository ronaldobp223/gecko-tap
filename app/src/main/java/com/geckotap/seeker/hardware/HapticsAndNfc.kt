package com.geckotap.seeker.hardware

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.geckotap.seeker.data.RiskLevel
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

object HapticsAndNfc {

    /**
     * Detects Solana Mobile Seeker / Saga hardware for bonus Seeker UX polish.
     */
    fun isSeekerHardware(): Boolean {
        val m = "${Build.MANUFACTURER} ${Build.MODEL} ${Build.PRODUCT}".lowercase()
        return m.contains("seeker") || m.contains("solana") || m.contains("saga")
    }

    fun deviceHardwareLabel(): String {
        return "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
    }

    /**
     * Phone-native tactile Shield feedback:
     * - SAFE: crisp 35ms confirmation tick
     * - CAUTION: distinct double pulse
     * - HIGH_RISK: urgent triple buzz warning before wallet signing!
     */
    fun triggerShieldHaptic(context: Context, level: RiskLevel) {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            mgr?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator == null || !vibrator.hasVibrator()) return

        val effect = when (level) {
            RiskLevel.SAFE -> VibrationEffect.createOneShot(38L, VibrationEffect.DEFAULT_AMPLITUDE)
            RiskLevel.CAUTION -> VibrationEffect.createWaveform(
                longArrayOf(0L, 70L, 65L, 70L),
                intArrayOf(0, 180, 0, 180),
                -1
            )
            RiskLevel.HIGH_RISK -> VibrationEffect.createWaveform(
                longArrayOf(0L, 120L, 60L, 120L, 60L, 180L),
                intArrayOf(0, 255, 0, 255, 0, 255),
                -1
            )
        }
        vibrator.vibrate(effect)
    }

    /**
     * Extracts a Solana Pay URI or Solana address from an incoming Android NFC NDEF intent.
     */
    fun extractNfcPayload(intent: Intent?): String? {
        if (intent == null) return null
        // Check direct VIEW deep link (solana:...)
        val dataUri = intent.dataString
        if (!dataUri.isNullOrBlank() && dataUri.startsWith("solana:", ignoreCase = true)) {
            return dataUri
        }

        // Check NFC NDEF records
        @Suppress("DEPRECATION")
        val isNfcAction = intent.action == NfcAdapter.ACTION_NDEF_DISCOVERED ||
            intent.action == NfcAdapter.ACTION_TAG_DISCOVERED ||
            intent.action == NfcAdapter.ACTION_TECH_DISCOVERED
        if (isNfcAction) {
            val rawMsgs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES, NdefMessage::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES)
            }
            if (rawMsgs != null) {
                for (raw in rawMsgs) {
                    val msg = raw as? NdefMessage ?: continue
                    for (rec in msg.records) {
                        val uri = rec.toUri()?.toString()
                        if (!uri.isNullOrBlank()) return uri
                        if (rec.tnf == NdefRecord.TNF_WELL_KNOWN && rec.type.contentEquals(NdefRecord.RTD_TEXT)) {
                            val payload = rec.payload
                            if (payload.isNotEmpty()) {
                                val langLen = payload[0].toInt() and 0x3F
                                if (payload.size > 1 + langLen) {
                                    return String(payload, 1 + langLen, payload.size - 1 - langLen, Charsets.UTF_8)
                                }
                            }
                        }
                    }
                }
            }
        }
        return null
    }

    /**
     * Writes a Solana Pay URI onto a physical NFC tag (NTAG213/215/216) for tap-to-pay demos!
     */
    fun writeSolanaPayNfcTag(tag: Tag, solanaPayUri: String): Result<String> {
        return runCatching {
            val record = NdefRecord.createUri(solanaPayUri)
            val message = NdefMessage(arrayOf(record))
            val ndef = Ndef.get(tag)
            if (ndef != null) {
                ndef.connect()
                try {
                    require(ndef.isWritable) { "NFC tag is read-only" }
                    require(ndef.maxSize >= message.toByteArray().size) {
                        "NFC tag capacity (${ndef.maxSize}B) too small"
                    }
                    ndef.writeNdefMessage(message)
                } finally {
                    ndef.close()
                }
                "Written Solana Pay URI to NFC tag!"
            } else {
                val formatable = NdefFormatable.get(tag)
                    ?: error("NFC tag does not support NDEF")
                formatable.connect()
                try {
                    formatable.format(message)
                } finally {
                    formatable.close()
                }
                "Formatted & wrote Solana Pay URI to NFC tag!"
            }
        }
    }

    /**
     * Generates a high-contrast QR Code Bitmap for the Receive / Merchant Solana Pay screen.
     */
    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        return try {
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
            val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            for (x in 0 until sizePx) {
                for (y in 0 until sizePx) {
                    bmp.setPixel(x, y, if (matrix.get(x, y)) Color.BLACK else Color.WHITE)
                }
            }
            bmp
        } catch (_: Exception) {
            null
        }
    }
}
