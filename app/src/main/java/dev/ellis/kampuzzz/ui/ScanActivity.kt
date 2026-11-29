package dev.ellis.kampuzzz.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.ZoomState
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import dev.ellis.kampuzzz.R
import dev.ellis.kampuzzz.data.Api
import dev.ellis.kampuzzz.data.ApiException
import dev.ellis.kampuzzz.data.AuthExpired
import dev.ellis.kampuzzz.data.PresensiPayload
import dev.ellis.kampuzzz.data.Session
import dev.ellis.kampuzzz.databinding.ActivityScanBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@androidx.annotation.OptIn(
    markerClass = [ExperimentalGetImage::class, ExperimentalCamera2Interop::class],
)
class ScanActivity : AppCompatActivity() {
    private data class Cam(
        val id: String,
        val label: String,
    )

    private lateinit var binding: ActivityScanBinding
    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var cameras: List<Cam> = emptyList()
    private var selectedCameraId: String? = null
    private var torchOn = false

    private val executor = Executors.newSingleThreadExecutor()
    private val scanner =
        BarcodeScanning.getClient(
            BarcodeScannerOptions
                .Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .build(),
        )
    private val handled = AtomicBoolean(false)
    private val hideHint =
        Runnable {
            safeBinding()?.tvHint?.visibility = View.GONE
        }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startCamera() else fail("Izin kamera dibutuhkan untuk scan QR")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityScanBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.previewView.keepScreenOn = true
        binding.bottomBar.applySystemBarInsets(applyTop = false, applyBottom = true)

        binding.btnCam.setOnClickListener { pickCamera() }
        binding.btnTorch.setOnClickListener { toggleTorch() }
        binding.btnTorch.alpha = 0.5f
        binding.btnInfo.setOnClickListener { showInfo() }

        val granted =
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        if (granted) startCamera() else permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    private fun safeBinding() = if (isFinishing || isDestroyed) null else binding

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val cameraProvider =
                try {
                    future.get()
                } catch (e: Exception) {
                    fail("Kamera tidak tersedia")
                    return@addListener
                }
            provider = cameraProvider
            cameras =
                cameraProvider.availableCameraInfos.mapNotNull { info ->
                    val id =
                        runCatching { Camera2CameraInfo.from(info).cameraId }.getOrNull()
                            ?: return@mapNotNull null
                    val facing =
                        when (info.lensFacing) {
                            CameraSelector.LENS_FACING_FRONT -> "Kamera depan"
                            CameraSelector.LENS_FACING_BACK -> "Kamera belakang"
                            else -> "Kamera eksternal"
                        }
                    Cam(id, "$facing ($id)")
                }

            val preview =
                Preview.Builder().build().also {
                    it.surfaceProvider = binding.previewView.surfaceProvider
                }
            val analysis =
                ImageAnalysis
                    .Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
            analysis.setAnalyzer(executor) { proxy -> analyze(proxy) }

            cameraProvider.unbindAll()
            camera = cameraProvider.bindToLifecycle(this, selector(), preview, analysis)

            torchOn = false
            binding.btnTorch.alpha = if (camera?.cameraInfo?.hasFlashUnit() == true) 1f else 0.25f
            setupPinchZoom()
        }, ContextCompat.getMainExecutor(this))
    }

    private fun selector(): CameraSelector {
        val id = selectedCameraId ?: return CameraSelector.DEFAULT_BACK_CAMERA
        return CameraSelector
            .Builder()
            .addCameraFilter { infos ->
                infos.filter { info ->
                    runCatching { Camera2CameraInfo.from(info).cameraId == id }.getOrDefault(false)
                }
            }.build()
    }

    private fun pickCamera() {
        if (cameras.isEmpty()) {
            fail("Tidak ada kamera yang bisa dipakai")
            return
        }
        val labels = cameras.map { it.label }.toTypedArray()
        val current = cameras.indexOfFirst { it.id == selectedCameraId }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.scan_camera)
            .setSingleChoiceItems(labels, current) { dialog, which ->
                selectedCameraId = cameras[which].id
                dialog.dismiss()
                provider?.unbindAll()
                startCamera()
            }.show()
    }

    private fun toggleTorch() {
        val control = camera?.cameraControl ?: return
        if (camera?.cameraInfo?.hasFlashUnit() != true) return
        torchOn = !torchOn
        control.enableTorch(torchOn)
        binding.btnTorch.alpha = if (torchOn) 1f else 0.6f
    }

    private fun showInfo() {
        binding.tvHint.visibility = View.VISIBLE
        binding.tvHint.removeCallbacks(hideHint)
        binding.tvHint.postDelayed(hideHint, 4_000)
    }

    private fun setupPinchZoom() {
        val detector =
            ScaleGestureDetector(
                this,
                object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    override fun onScale(detector: ScaleGestureDetector): Boolean {
                        val cam = camera ?: return false
                        val zoom: ZoomState = cam.cameraInfo.zoomState.value ?: return false
                        val next =
                            (zoom.zoomRatio * detector.scaleFactor)
                                .coerceIn(zoom.minZoomRatio, zoom.maxZoomRatio)
                        cam.cameraControl.setZoomRatio(next)
                        return true
                    }
                },
            )
        binding.previewView.setOnTouchListener { view, event ->
            if (event.actionMasked == MotionEvent.ACTION_UP) view.performClick()
            detector.onTouchEvent(event)
            true
        }
    }

    private fun analyze(proxy: ImageProxy) {
        val mediaImage = proxy.image
        if (mediaImage == null) {
            proxy.close()
            return
        }
        val image = InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees)
        scanner
            .process(image)
            .addOnSuccessListener { barcodes ->
                barcodes.firstOrNull()?.rawValue?.let(::onScanned)
            }.addOnCompleteListener { proxy.close() }
    }

    private fun onScanned(raw: String) {
        if (!handled.compareAndSet(false, true)) return
        torchOn = false
        camera?.cameraControl?.enableTorch(false)
        provider?.unbindAll()

        val payload = raw.trim()
        if (!PresensiPayload.isValid(payload)) {
            showInvalid(payload)
            return
        }

        binding.tvHint.removeCallbacks(hideHint)
        binding.tvHint.text = getString(R.string.scan_sending)
        binding.tvHint.visibility = View.VISIBLE
        submit(payload)
    }

    private fun showInvalid(payload: String) {
        binding.tvHint.visibility = View.GONE
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.scan_invalid_title)
            .setMessage(getString(R.string.scan_invalid_body, payload))
            .setPositiveButton(R.string.scan_retry) { _, _ -> resumeScan() }
            .setCancelable(false)
            .show()
    }

    private fun resumeScan() {
        handled.set(false)
        binding.tvHint.visibility = View.GONE
        startCamera()
    }

    private fun submit(payload: String) {
        val idMhs = Session.idMhs(this).orEmpty()
        if (idMhs.isBlank()) {
            showResult(false, "ID mahasiswa tidak ada. Silakan masuk lagi.", payload)
            return
        }
        lifecycleScope.launch {
            try {
                val message = withContext(Dispatchers.IO) { Api.checkIn(payload, idMhs) }
                showResult(true, message, payload)
            } catch (_: AuthExpired) {
                finish()
            } catch (e: ApiException) {
                showResult(false, e.message.orEmpty(), payload)
            }
        }
    }

    private fun showResult(
        success: Boolean,
        message: String,
        payload: String,
    ) {
        val dialog =
            MaterialAlertDialogBuilder(this)
                .setTitle(if (success) R.string.scan_ok else R.string.scan_failed)
                .setMessage(message.ifBlank { payload })
                .setPositiveButton(R.string.scan_done) { _, _ ->
                    setResult(if (success) RESULT_OK else RESULT_CANCELED)
                    finish()
                }
        if (!success) {
            dialog.setNegativeButton(R.string.scan_retry) { _, _ -> resumeScan() }
        }
        dialog.setCancelable(false)
        dialog.show()
    }

    private fun fail(message: String) {
        showResult(false, message, "")
    }

    override fun onDestroy() {
        super.onDestroy()
        provider?.unbindAll()
        executor.shutdown()
        scanner.close()
    }
}
