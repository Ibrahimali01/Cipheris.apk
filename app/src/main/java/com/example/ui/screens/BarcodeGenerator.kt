package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

fun generateQrCodeBitmap(
    text: String,
    size: Int = 512,
    startColorHex: String = "#00FFB2", // SecureGreen
    midColorHex: String = "#7A7DFF",   // SecureCyan
    endColorHex: String = "#FF4D6D",   // DangerRed / Pink
    backgroundHex: String = "#0E131C"  // TitaniumDark
): ImageBitmap {
    val writer = QRCodeWriter()
    val bitMatrix = try {
        writer.encode(text, BarcodeFormat.QR_CODE, size, size)
    } catch (e: Exception) {
        return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    
    val width = bitMatrix.width
    val height = bitMatrix.height
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    
    val startColor = Color.parseColor(startColorHex)
    val midColor = Color.parseColor(midColorHex)
    val endColor = Color.parseColor(endColorHex)
    val backgroundColor = Color.parseColor(backgroundHex)
    
    for (x in 0 until width) {
        for (y in 0 until height) {
            if (bitMatrix.get(x, y)) {
                // Calculate gradient ratio along the diagonal (0.0 to 1.0)
                val ratio = (x + y).toFloat() / (width + height).toFloat()
                
                // Interpolate between startColor -> midColor -> endColor
                val r: Int
                val g: Int
                val b: Int
                if (ratio < 0.5f) {
                    val subRatio = ratio * 2f
                    r = (Color.red(startColor) * (1 - subRatio) + Color.red(midColor) * subRatio).toInt()
                    g = (Color.green(startColor) * (1 - subRatio) + Color.green(midColor) * subRatio).toInt()
                    b = (Color.blue(startColor) * (1 - subRatio) + Color.blue(midColor) * subRatio).toInt()
                } else {
                    val subRatio = (ratio - 0.5f) * 2f
                    r = (Color.red(midColor) * (1 - subRatio) + Color.red(endColor) * subRatio).toInt()
                    g = (Color.green(midColor) * (1 - subRatio) + Color.green(endColor) * subRatio).toInt()
                    b = (Color.blue(midColor) * (1 - subRatio) + Color.blue(endColor) * subRatio).toInt()
                }
                
                bitmap.setPixel(x, y, Color.rgb(r, g, b))
            } else {
                bitmap.setPixel(x, y, backgroundColor)
            }
        }
    }
    return bitmap.asImageBitmap()
}
