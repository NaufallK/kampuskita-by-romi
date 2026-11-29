package dev.ellis.kampuzzz.ui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import dev.ellis.kampuzzz.data.QrCode
import dev.ellis.kampuzzz.data.Session
import dev.ellis.kampuzzz.databinding.ActivityQrBinding
import kotlinx.coroutines.launch

/** Shows the library counter QR code. The payload is the student NIM from the campus e-KTM. */
class QrActivity : AppCompatActivity() {
    private lateinit var binding: ActivityQrBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityQrBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarInsets()
        binding.toolbar.setNavigationOnClickListener { finish() }

        val nim = Session.data(this)?.nim.orEmpty()
        if (nim.isBlank()) {
            finish()
            return
        }
        lifecycleScope.launch {
            binding.ivQr.setImageBitmap(io { QrCode.of(nim, 900) })
        }
    }
}
