package com.example.somnolencia

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.PointF
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.SystemClock
import android.util.Size
import android.view.View
import android.widget.SeekBar
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import com.example.somnolencia.databinding.ActivityMainBinding
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    companion object {
        const val DEFAULT_THRESHOLD = 0.50f
        const val EYE_CROP_RATIO = 0.35f
        const val NO_FACE_RESET_MS = 1500L

        const val COLOR_OK = 0xFF10B981.toInt()       // Verde esmeralda
        const val COLOR_CLOSED = 0xFFF59E0B.toInt()   // Ambar / Naranja
        const val COLOR_ALARM = 0xFFEF4444.toInt()    // Rojo vibrante
    }

    private lateinit var binding: ActivityMainBinding
    private lateinit var cameraExecutor: ExecutorService
    private lateinit var faceDetector: com.google.mlkit.vision.face.FaceDetector
    private var classifier: EyeClassifier? = null
    private lateinit var alarm: AlarmPlayer
    private val drowsiness = DrowsinessDetector()

    @Volatile private var autoContrast = true
    @Volatile private var muted = false
    @Volatile private var useMlKit = false
    @Volatile private var clipHighlights = false
    @Volatile private var threshold = DEFAULT_THRESHOLD
    private var lastFaceMs = 0L

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startCamera() else setStatus("Sin permiso cámara", COLOR_ALARM)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        cameraExecutor = Executors.newSingleThreadExecutor()
        alarm = AlarmPlayer(this)

        faceDetector = FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                .build()
        )

        try {
            classifier = EyeClassifier(this)
        } catch (e: Exception) {
            setStatus("Error modelo", COLOR_ALARM)
            binding.tvDetalle.text =
                "Copia el modelo en app/src/main/assets/\n${e.message}"
            return
        }

        binding.tvDetalle.text = classifier!!.descripcion

        // Configuraciones UI
        binding.swContraste.setOnCheckedChangeListener { _, checked -> autoContrast = checked }
        binding.swBrillos.setOnCheckedChangeListener { _, checked -> clipHighlights = checked }
        binding.swMlkit.setOnCheckedChangeListener { _, checked ->
            useMlKit = checked
            drowsiness.reset()
        }

        // Slider de Umbral
        binding.sbUmbral.progress = (threshold * 100).toInt().coerceIn(10, 90)
        binding.tvUmbralValor.text = String.format(Locale.US, "%.2f", threshold)
        binding.sbUmbral.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val p = progress.coerceIn(10, 90)
                threshold = p / 100f
                binding.tvUmbralValor.text = String.format(Locale.US, "%.2f", threshold)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        binding.btnSilenciar.setOnClickListener {
            muted = true
            alarm.stop()
            binding.btnSilenciar.visibility = View.GONE
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) startCamera() else permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            val provider = providerFuture.get()

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(binding.previewView.surfaceProvider)
            }

            @Suppress("DEPRECATION")
            val analysis = ImageAnalysis.Builder()
                .setTargetResolution(Size(640, 480))
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()
                .also { it.setAnalyzer(cameraExecutor) { image -> analyze(image) } }

            val selector = if (provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA))
                CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA

            provider.unbindAll()
            provider.bindToLifecycle(this, selector, preview, analysis)
        }, ContextCompat.getMainExecutor(this))
    }

    // ---------------------------------------------------------------- analisis

    private fun analyze(image: ImageProxy) {
        val t0 = SystemClock.elapsedRealtime()
        try {
            val clf = classifier ?: return
            val upright = rotate(image.toBitmap(), image.imageInfo.rotationDegrees)

            val faces = Tasks.await(
                faceDetector.process(InputImage.fromBitmap(upright, 0))
            )
            val face = faces.maxByOrNull { it.boundingBox.width() }
            val now = SystemClock.elapsedRealtime()

            if (face == null) {
                if (now - lastFaceMs > NO_FACE_RESET_MS) {
                    drowsiness.reset()
                    alarm.stop()
                    muted = false
                }
                runOnUiThread {
                    setStatus("Sin rostro", COLOR_CLOSED)
                    binding.barraCierre.progress = 0
                    binding.tvCierrePorcentaje.text = "0%"
                    binding.btnSilenciar.visibility = View.GONE
                }
                return
            }
            lastFaceMs = now

            val side = (face.boundingBox.width() * EYE_CROP_RATIO).toInt().coerceAtLeast(24)
            val left = face.getLandmark(FaceLandmark.LEFT_EYE)?.position
            val right = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position

            val ac = autoContrast
            val clip = clipHighlights
            val leftCrop = left?.let { crop(upright, it, side) }
            val rightCrop = right?.let { crop(upright, it, side) }
            val leftRes = leftCrop?.let { clf.predict(it, ac, clip) }
            val rightRes = rightCrop?.let { clf.predict(it, ac, clip) }

            val modelProbs = listOfNotNull(leftRes?.first, rightRes?.first)
            val mlkitProbs = listOfNotNull(face.leftEyeOpenProbability, face.rightEyeOpenProbability)
            val probs = if (useMlKit) mlkitProbs else modelProbs

            if (probs.isEmpty()) {
                runOnUiThread { setStatus("Ojos no localizados", COLOR_CLOSED) }
                return
            }

            val pOpen = probs.average().toFloat()
            val currentThreshold = threshold
            val closed = pOpen < currentThreshold

            val alarmOn = drowsiness.update(now, closed)
            if (alarmOn && !muted) alarm.start() else alarm.stop()
            if (!alarmOn) muted = false

            val ms = SystemClock.elapsedRealtime() - t0
            val ratio = (drowsiness.closedRatio * 100).toInt()
            val detail = buildDetail(face, leftRes?.first, rightRes?.first, ms)

            runOnUiThread {
                leftRes?.let { binding.ivOjoIzq.setImageBitmap(it.second) }
                rightRes?.let { binding.ivOjoDer.setImageBitmap(it.second) }
                binding.barraCierre.progress = ratio
                binding.tvCierrePorcentaje.text = "$ratio%"
                binding.tvDetalle.text = detail
                binding.btnSilenciar.visibility =
                    if (alarmOn && !muted) View.VISIBLE else View.GONE

                when {
                    alarmOn -> setStatus("🚨 SOMNOLENCIA", COLOR_ALARM)
                    closed -> setStatus("👁️ Ojos cerrados", COLOR_CLOSED)
                    else -> setStatus("✅ Ojos abiertos", COLOR_OK)
                }
            }
        } catch (e: Exception) {
            runOnUiThread { binding.tvDetalle.text = "Error: ${e.message}" }
        } finally {
            image.close()
        }
    }

    private fun buildDetail(
        face: Face, pl: Float?, pr: Float?, ms: Long
    ): String {
        fun f(v: Float?) = if (v == null) "--" else "%.2f".format(Locale.US, v)
        val modo = if (useMlKit) "ML Kit" else "Mi Modelo"
        return "Modo: $modo | Frame: $ms ms\n" +
            "P(abierto) Izq=${f(pl)} Der=${f(pr)}\n" +
            "Ref MLKit: Izq=${f(face.leftEyeOpenProbability)} Der=${f(face.rightEyeOpenProbability)}"
    }

    // ---------------------------------------------------------------- utilidades

    private fun rotate(src: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return src
        val m = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    private fun crop(bmp: Bitmap, center: PointF, sideWanted: Int): Bitmap? {
        val side = minOf(sideWanted, bmp.width, bmp.height)
        if (side < 16) return null
        val x = (center.x - side / 2f).toInt().coerceIn(0, bmp.width - side)
        val y = (center.y - side / 2f).toInt().coerceIn(0, bmp.height - side)
        return Bitmap.createBitmap(bmp, x, y, side, side)
    }

    private fun setStatus(text: String, color: Int) {
        binding.tvEstado.text = text
        val drawable = GradientDrawable().apply {
            cornerRadius = 40f
            setColor(color)
        }
        binding.tvEstado.background = drawable
    }

    override fun onDestroy() {
        super.onDestroy()
        alarm.stop()
        if (::cameraExecutor.isInitialized) cameraExecutor.shutdown()
        if (::faceDetector.isInitialized) faceDetector.close()
        classifier?.close()
    }
}
