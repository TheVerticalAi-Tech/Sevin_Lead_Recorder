package org.fossify.voicerecorder.helpers

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

data class ProfileCard(
    val name: String,
    val title: String,
    val company: String,
    val phone: String,
    val email: String
) {
    val isSet: Boolean get() = name.isNotBlank()

    fun toVCard(): String {
        val lines = mutableListOf("BEGIN:VCARD", "VERSION:3.0")
        lines += "FN:${escape(name)}"
        lines += "N:${escape(name)};;;;"
        if (company.isNotBlank()) lines += "ORG:${escape(company)}"
        if (title.isNotBlank()) lines += "TITLE:${escape(title)}"
        if (phone.isNotBlank()) lines += "TEL;TYPE=CELL:${escape(phone)}"
        if (email.isNotBlank()) lines += "EMAIL:${escape(email)}"
        lines += "END:VCARD"
        return lines.joinToString("\r\n")
    }

    private fun escape(value: String) = value
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace("\n", "\\n")

    companion object {
        private const val QR_QUIET_ZONE = 1

        fun createQrBitmap(content: String, size: Int): Bitmap {
            val hints = mapOf(EncodeHintType.MARGIN to QR_QUIET_ZONE)
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
            val pixels = IntArray(size * size)
            for (y in 0 until size) {
                for (x in 0 until size) {
                    pixels[y * size + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
                }
            }

            return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
        }
    }
}
