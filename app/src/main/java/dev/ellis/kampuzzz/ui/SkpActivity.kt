package dev.ellis.kampuzzz.ui

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import dev.ellis.kampuzzz.R
import dev.ellis.kampuzzz.data.Api
import dev.ellis.kampuzzz.data.ApiException
import dev.ellis.kampuzzz.data.AuthExpired
import dev.ellis.kampuzzz.data.Session
import dev.ellis.kampuzzz.databinding.ActivitySkpBinding
import kotlinx.coroutines.launch

class SkpActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySkpBinding
    private val adapter = SkpAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySkpBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarInsets()

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.rvSkp.layoutManager = LinearLayoutManager(this)
        binding.rvSkp.adapter = adapter

        val token = Session.token(this)
        if (token == null) {
            finish()
            return
        }

        binding.progress.visibility = View.VISIBLE
        lifecycleScope.launch {
            try {
                val total = optional { io { Api.skorSkp(token) } } ?: 0
                val items = io { Api.skpActivities(token) }
                binding.tvTotal.text = getString(R.string.skp_total, total)
                binding.tvCount.text = getString(R.string.skp_count, items.size)
                adapter.submit(items)
                binding.tvEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
            } catch (_: AuthExpired) {
                finish()
            } catch (e: ApiException) {
                binding.tvTotal.text = e.message
            } finally {
                binding.progress.visibility = View.GONE
            }
        }
    }
}
