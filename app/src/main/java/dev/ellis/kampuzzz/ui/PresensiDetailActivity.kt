package dev.ellis.kampuzzz.ui

import android.content.Context
import android.content.Intent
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
import dev.ellis.kampuzzz.databinding.ActivityPresensiDetailBinding
import kotlinx.coroutines.launch

class PresensiDetailActivity : AppCompatActivity() {
    private lateinit var binding: ActivityPresensiDetailBinding
    private val adapter = MeetingAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPresensiDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarInsets()
        binding.toolbar.setNavigationOnClickListener { finish() }

        val code = intent.getStringExtra(EXTRA_CODE).orEmpty()
        val name = intent.getStringExtra(EXTRA_NAME).orEmpty()
        binding.toolbar.title = name.ifBlank { getString(R.string.tab_presensi) }

        binding.rvMeetings.layoutManager = LinearLayoutManager(this)
        binding.rvMeetings.adapter = adapter

        val token = Session.token(this)
        if (token == null || code.isBlank()) {
            finish()
            return
        }

        lifecycleScope.launch {
            try {
                val meetings = io { Api.presensiDetail(token, code) }
                adapter.submit(meetings)
                val present = meetings.count { it.presence.trim() == "1" }
                binding.tvRatio.text = "$present / ${meetings.size}"
                binding.progress.setProgressCompat(
                    if (meetings.isEmpty()) 0 else present * 100 / meetings.size,
                    true,
                )
                binding.tvEmpty.visibility = if (meetings.isEmpty()) View.VISIBLE else View.GONE
            } catch (_: AuthExpired) {
                finish()
            } catch (e: ApiException) {
                binding.tvEmpty.visibility = View.VISIBLE
                binding.tvEmpty.text = e.message
            }
        }
    }

    companion object {
        private const val EXTRA_CODE = "code"
        private const val EXTRA_NAME = "name"

        fun intent(
            context: Context,
            code: String,
            name: String,
        ): Intent =
            Intent(context, PresensiDetailActivity::class.java)
                .putExtra(EXTRA_CODE, code)
                .putExtra(EXTRA_NAME, name)
    }
}
