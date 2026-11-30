package dev.ellis.kampuzzz.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import dev.ellis.kampuzzz.data.Api
import dev.ellis.kampuzzz.data.ApiException
import dev.ellis.kampuzzz.data.Session
import dev.ellis.kampuzzz.databinding.ActivityLoginBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LoginActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_REASON = "reason"
    }

    private lateinit var binding: ActivityLoginBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarInsets()

        binding.etEmail.setText(Session.lastEmail(this))
        intent.getStringExtra(EXTRA_REASON)?.takeIf { it.isNotBlank() }?.let(::showError)

        binding.etPassword.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submit()
                true
            } else {
                false
            }
        }
        binding.btnLogin.setOnClickListener { submit() }

        Session.token(this)?.let { token ->
            setBusy(true)
            lifecycleScope.launch {
                val valid = withContext(Dispatchers.IO) { Api.isTokenValid(token) }
                if (valid) {
                    startMain()
                } else {
                    Session.clear(this@LoginActivity)
                    setBusy(false)
                }
            }
        }
    }

    private fun submit() {
        val email =
            binding.etEmail.text
                ?.toString()
                ?.trim()
                .orEmpty()
        val password =
            binding.etPassword.text
                ?.toString()
                .orEmpty()

        if (!email.contains('@')) {
            showError("Gunakan email UNAIR (nama@unair.ac.id)")
            return
        }
        if (password.length < 3) {
            showError("Password tidak boleh kosong")
            return
        }

        binding.tvError.visibility = View.GONE
        setBusy(true)
        lifecycleScope.launch {
            try {
                val data = withContext(Dispatchers.IO) { Api.login(email, password) }
                Session.save(this@LoginActivity, data, email, binding.cbRemember.isChecked)
                Session.password = password
                startMain()
            } catch (e: ApiException) {
                showError(e.message.orEmpty())
            } finally {
                setBusy(false)
            }
        }
    }

    private fun setBusy(busy: Boolean) {
        binding.progress.visibility = if (busy) View.VISIBLE else View.GONE
        binding.btnLogin.isEnabled = !busy
        binding.etEmail.isEnabled = !busy
        binding.etPassword.isEnabled = !busy
        if (busy) binding.tvError.visibility = View.GONE
    }

    private fun showError(message: String) {
        binding.tvError.text = message
        binding.tvError.visibility = View.VISIBLE
    }

    private fun startMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
