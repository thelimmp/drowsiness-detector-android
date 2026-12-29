package com.example.somnolencia

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Envuelve modelo_ojos.tflite.
 * Entrada: gris 64x64, pixeles 0-255 (la normalizacion esta DENTRO del modelo).
 * Salida: probabilidad de OJO ABIERTO (0 = cerrado, 1 = abierto).
 * Se adapta solo al tipo del modelo (uint8 cuantizado o float32/float16).
 */
class EyeClassifier(context: Context) {

    companion object {
        const val IMG_SIZE = 64
        const val MODEL_FILE = "modelo_ojos.tflite"
    }

    private val interpreter: Interpreter
    private val inputType: DataType
    private val inputScale: Float
    private val inputZero: Int
    private val outputType: DataType
    private val outputScale: Float
    private val outputZero: Int

    private val inputBuffer: ByteBuffer
    private val pixels = IntArray(IMG_SIZE * IMG_SIZE)

    val descripcion: String
    @Volatile var lastRaw: String = ""

    init {
        val bytes = context.assets.open(MODEL_FILE).use { it.readBytes() }
        val model = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        model.put(bytes)
        model.rewind()

        interpreter = Interpreter(model, Interpreter.Options().setNumThreads(2))

        val inT = interpreter.getInputTensor(0)
        val outT = interpreter.getOutputTensor(0)
        inputType = inT.dataType()
        inputScale = inT.quantizationParams().scale
        inputZero = inT.quantizationParams().zeroPoint
        outputType = outT.dataType()
        outputScale = outT.quantizationParams().scale
        outputZero = outT.quantizationParams().zeroPoint

        val bytesPerValue = if (inputType == DataType.FLOAT32) 4 else 1
        inputBuffer = ByteBuffer.allocateDirect(IMG_SIZE * IMG_SIZE * bytesPerValue)
            .order(ByteOrder.nativeOrder())

        descripcion = "in=$inputType(s=$inputScale,z=$inputZero) out=$outputType(s=$outputScale,z=$outputZero)"
    }

    /**
     * @param eye recorte del ojo (cualquier tamano, color)
     * @param autoContrast estira el histograma a 0-255 (util si la imagen sale apagada)
     * @return Pair(probabilidadAbierto, bitmapGris64x64 para depurar)
     */
    fun predict(eye: Bitmap, autoContrast: Boolean, clipHighlights: Boolean = false): Pair<Float, Bitmap> {
        val small = Bitmap.createScaledBitmap(eye, IMG_SIZE, IMG_SIZE, true)
        small.getPixels(pixels, 0, IMG_SIZE, 0, 0, IMG_SIZE, IMG_SIZE)

        val gray = FloatArray(pixels.size)
        var mn = 255f
        var mx = 0f
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            val v = 0.299f * r + 0.587f * g + 0.114f * b
            gray[i] = v
            if (v < mn) mn = v
            if (v > mx) mx = v
        }
        if (clipHighlights) {
            // Recorta los brillos (reflejos/destellos): todo lo mas claro que el percentil 85 se iguala a el
            val sorted = gray.sortedArray()
            val cap = sorted[(sorted.size * 0.85f).toInt()]
            mx = 0f
            for (i in gray.indices) {
                if (gray[i] > cap) gray[i] = cap
                if (gray[i] > mx) mx = gray[i]
            }
        }
        if (autoContrast) {
            // Igual que el notebook v2: estirar percentil 2-98 a 0-255 (despues de redimensionar)
            val sorted = gray.sortedArray()
            val lo = sorted[(sorted.size * 2 / 100)]
            val hi = sorted[(sorted.size * 98 / 100)]
            val range = maxOf(hi - lo, 10f)
            for (i in gray.indices) gray[i] = ((gray[i] - lo) / range * 255f).coerceIn(0f, 255f)
        }

        // Bitmap de depuracion + buffer de entrada
        val debug = Bitmap.createBitmap(IMG_SIZE, IMG_SIZE, Bitmap.Config.ARGB_8888)
        val debugPixels = IntArray(pixels.size)
        inputBuffer.rewind()
        for (i in gray.indices) {
            val v = gray[i].coerceIn(0f, 255f)
            val iv = v.roundToInt()
            debugPixels[i] = (0xFF shl 24) or (iv shl 16) or (iv shl 8) or iv
            if (inputType == DataType.FLOAT32) {
                inputBuffer.putFloat(v)
            } else {
                // cuantizar igual que en Python: q = round(x / scale + zero)
                val q = if (inputScale > 0f) (v / inputScale + inputZero).roundToInt() else iv
                inputBuffer.put(q.coerceIn(0, 255).toByte())
            }
        }
        inputBuffer.rewind()
        debug.setPixels(debugPixels, 0, IMG_SIZE, 0, 0, IMG_SIZE, IMG_SIZE)
        if (small !== eye) small.recycle()

        val prob: Float
        if (outputType == DataType.FLOAT32) {
            val out = Array(1) { FloatArray(1) }
            interpreter.run(inputBuffer, out)
            prob = out[0][0]
            lastRaw = "raw=%.4f".format(prob)
        } else {
            val out = Array(1) { ByteArray(1) }
            interpreter.run(inputBuffer, out)
            val q = out[0][0].toInt() and 0xFF
            // descuantizar: p = (q - zero) * scale
            prob = (q - outputZero) * outputScale
            lastRaw = "raw=byte $q"
        }
        return Pair(prob.coerceIn(0f, 1f), debug)
    }

    fun close() = interpreter.close()
}
