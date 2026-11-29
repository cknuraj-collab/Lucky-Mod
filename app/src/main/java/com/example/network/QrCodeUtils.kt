package com.example.network

import android.graphics.Bitmap
import android.graphics.Color
import com.example.model.PairingQrPayload
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import org.json.JSONObject

object QrCodeUtils {

  private const val PREFIX = "LUDOCTRL://"

  fun encodePairingPayload(payload: PairingQrPayload): String {
    val json =
      JSONObject().apply {
        put("proto", "ludo-ctrl-v1")
        put("host", payload.host)
        put("port", payload.port)
        put("pin", payload.pin)
        put("name", payload.deviceName)
        put("sid", payload.sessionId)
      }
    return PREFIX + json.toString()
  }

  fun decodePairingPayload(raw: String): PairingQrPayload? {
    val trimmed = raw.trim()
    val jsonBody =
      when {
        trimmed.startsWith(PREFIX) -> trimmed.removePrefix(PREFIX)
        trimmed.startsWith("{") -> trimmed
        else -> return null
      }
    return try {
      val obj = JSONObject(jsonBody)
      val host = obj.optString("host", "")
      val port = obj.optInt("port", 8945)
      val pin = obj.optString("pin", "")
      val name = obj.optString("name", "Paired-Device")
      val sid = obj.optString("sid", "")
      if (host.isBlank() && pin.length != 6) return null
      PairingQrPayload(
        host = host,
        port = port.coerceIn(1024, 65535),
        pin = pin,
        deviceName = name.ifBlank { "Paired-Device" },
        sessionId = sid,
      )
    } catch (_: Exception) {
      null
    }
  }

  fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
    if (content.isBlank()) return null
    return try {
      val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
      val pixels = IntArray(sizePx * sizePx)
      for (y in 0 until sizePx) {
        val offset = y * sizePx
        for (x in 0 until sizePx) {
          pixels[offset + x] = if (matrix[x, y]) Color.parseColor("#0B0B0F") else Color.parseColor("#F5F5F7")
        }
      }
      Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
      }
    } catch (_: Exception) {
      null
    }
  }

  fun decodeQrFromYuv(bytes: ByteArray, width: Int, height: Int): String? {
    return try {
      val source = PlanarYUVLuminanceSource(bytes, width, height, 0, 0, width, height, false)
      val bitmap = BinaryBitmap(HybridBinarizer(source))
      MultiFormatReader().decode(bitmap).text
    } catch (_: Exception) {
      null
    }
  }
}
