package dev.ellis.kampuzzz.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.scale
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dev.ellis.kampuzzz.R
import dev.ellis.kampuzzz.data.ExamSchedule
import dev.ellis.kampuzzz.data.Session
import dev.ellis.kampuzzz.data.UjianApi
import dev.ellis.kampuzzz.databinding.ActivityUjianBinding
import dev.ellis.kampuzzz.databinding.DialogUjianLoginBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class UjianActivity : AppCompatActivity() {
    private lateinit var binding: ActivityUjianBinding
    private val adapter = ExamAdapter()
    private lateinit var nim: String
    private var section = 0
    private var schedule: ExamSchedule? = null
    private var challenge: UjianApi.LoginChallenge? = null
    private var loginDialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityUjianBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarInsets()
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.rvExams.layoutManager = LinearLayoutManager(this)
        binding.rvExams.adapter = adapter

        section = intent.getIntExtra(EXTRA_TAB, 0).coerceIn(0, 2)
        binding.toolbar.title =
            when (section) {
                0 -> getString(R.string.title_jadwal_uts)
                1 -> getString(R.string.title_jadwal_uas)
                else -> getString(R.string.title_jadwal_ta)
            }

        nim = Session.data(this)?.nim.orEmpty()
        if (nim.isBlank()) {
            showError(getString(R.string.ujian_nim_missing))
            return
        }
        loadOrLogin()
    }

    private fun loadOrLogin() {
        binding.progress.visibility = View.VISIBLE
        binding.tvEmpty.visibility = View.GONE
        lifecycleScope.launch {
            val existing =
                try {
                    UjianApi.exams()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            binding.progress.visibility = View.GONE
            if (existing != null) {
                schedule = existing
                showTab()
            } else {
                openLogin()
            }
        }
    }

    private fun openLogin() {
        binding.progress.visibility = View.VISIBLE
        binding.tvEmpty.visibility = View.GONE
        lifecycleScope.launch {
            try {
                val next = UjianApi.challenge()
                challenge = next
                showLoginDialog(next.captcha)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showError(e.message ?: getString(R.string.ujian_load_failed))
            } finally {
                binding.progress.visibility = View.GONE
            }
        }
    }

    private fun showLoginDialog(captchaBytes: ByteArray) {
        val bitmap = decodeCaptcha(captchaBytes)
        if (bitmap == null) {
            showError(getString(R.string.ujian_login_failed))
            return
        }
        val form = DialogUjianLoginBinding.inflate(layoutInflater)
        val saved = Session.ujianPassword(this)
        if (saved != null) {
            form.etPassword.setText(saved)
            form.cbRemember.isChecked = true
        } else {
            form.cbRemember.isChecked = false
        }
        form.ivCaptcha.setImageBitmap(bitmap)
        val dialog =
            MaterialAlertDialogBuilder(this)
                .setView(form.root)
                .setNegativeButton(android.R.string.cancel) { _, _ -> finish() }
                .setPositiveButton(R.string.login_button, null)
                .create()
        dialog.setCanceledOnTouchOutside(false)
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                submitLogin(dialog, form)
            }
            if (form.etPassword.text?.isNotBlank() == true) form.etCaptcha.requestFocus()
        }
        dialog.setOnDismissListener {
            if (loginDialog === dialog) loginDialog = null
        }
        loginDialog = dialog
        dialog.show()
    }

    private fun submitLogin(
        dialog: AlertDialog,
        form: DialogUjianLoginBinding,
    ) {
        val current = challenge ?: return
        val password =
            form.etPassword.text
                ?.toString()
                .orEmpty()
        if (password.isBlank()) {
            form.etPassword.error = getString(R.string.login_web_password)
            return
        }
        val captcha =
            form.etCaptcha.text
                ?.toString()
                .orEmpty()
                .trim()
                .uppercase()
        if (captcha.length != 5) {
            form.etCaptcha.error = getString(R.string.captcha_invalid)
            return
        }
        val button = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        button.isEnabled = false
        form.progress.visibility = View.VISIBLE
        form.tvError.visibility = View.GONE
        lifecycleScope.launch {
            try {
                if (UjianApi.login(current, nim, password, captcha)) {
                    if (form.cbRemember.isChecked) {
                        Session.saveUjianPassword(this@UjianActivity, password)
                    } else {
                        Session.clearUjianPassword(this@UjianActivity)
                    }
                    schedule = UjianApi.exams()
                    dialog.dismiss()
                    showTab()
                } else {
                    showLoginError(form, getString(R.string.ujian_login_failed))
                    refreshChallenge(form)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showLoginError(form, e.message ?: getString(R.string.ujian_load_failed))
            } finally {
                button.isEnabled = true
                form.progress.visibility = View.GONE
            }
        }
    }

    private suspend fun refreshChallenge(form: DialogUjianLoginBinding) {
        try {
            val next = UjianApi.challenge()
            challenge = next
            decodeCaptcha(next.captcha)?.let { form.ivCaptcha.setImageBitmap(it) }
            form.etCaptcha.setText("")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            showLoginError(form, e.message ?: getString(R.string.ujian_login_failed))
        }
    }

    private fun showTab() {
        val current = schedule
        if (current == null) {
            adapter.submit(emptyList())
            binding.tvEmpty.visibility = View.GONE
            return
        }
        val list =
            when (section) {
                0 -> current.uts
                1 -> current.uas
                else -> current.ta
            }
        adapter.submit(list)
        binding.tvEmpty.text = getString(R.string.empty_exam)
        binding.tvEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun showLoginError(
        form: DialogUjianLoginBinding,
        message: String,
    ) {
        form.tvError.text = message
        form.tvError.visibility = View.VISIBLE
    }

    private fun showError(message: String) {
        binding.progress.visibility = View.GONE
        binding.tvEmpty.text = message.ifBlank { getString(R.string.ujian_load_failed) }
        binding.tvEmpty.visibility = View.VISIBLE
    }

    private fun decodeCaptcha(bytes: ByteArray): Bitmap? {
        val original = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        return original.scale(original.width * 4, original.height * 4)
    }

    override fun onDestroy() {
        super.onDestroy()
        loginDialog?.dismiss()
        loginDialog = null
    }

    companion object {
        private const val EXTRA_TAB = "tab"

        fun intent(
            context: Context,
            tab: Int,
        ): Intent = Intent(context, UjianActivity::class.java).putExtra(EXTRA_TAB, tab)
    }
}
