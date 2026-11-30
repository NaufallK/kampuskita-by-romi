package dev.ellis.kampuzzz.ui

import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import dev.ellis.kampuzzz.R
import dev.ellis.kampuzzz.data.Api
import dev.ellis.kampuzzz.data.ApiException
import dev.ellis.kampuzzz.data.AuthExpired
import dev.ellis.kampuzzz.data.Semester
import dev.ellis.kampuzzz.data.Session
import dev.ellis.kampuzzz.databinding.ActivityKhsBinding
import kotlinx.coroutines.launch

class KhsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityKhsBinding
    private val adapter = KhsAdapter()
    private var semesters: List<Semester> = emptyList()
    private var ips: Map<Int, String> = emptyMap()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityKhsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarInsets()

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.rvKhs.layoutManager = LinearLayoutManager(this)
        binding.rvKhs.adapter = adapter

        val token = Session.token(this)
        if (token == null) {
            finish()
            return
        }

        binding.progress.visibility = View.VISIBLE
        lifecycleScope.launch {
            try {
                semesters = io { Api.semesterKhs(token) }
                ips = optional { io { Api.ipsBySemester(token) } } ?: emptyMap()
                val entryYear =
                    optional { io { Api.profile(token) } }
                        ?.optString("THN_ANGKATAN_MHS")
                        ?.toIntOrNull() ?: 0

                val labels =
                    semesters.map { semester ->
                        semester.ordinal(entryYear)?.let { "Semester $it · ${semester.label}" }
                            ?: semester.label
                    }
                binding.actSemester.setAdapter(
                    ArrayAdapter(this@KhsActivity, android.R.layout.simple_list_item_1, labels),
                )
                binding.actSemester.setOnItemClickListener { _, _, position, _ ->
                    load(semesters[position])
                }
                semesters.firstOrNull()?.let { first ->
                    binding.actSemester.setText(labels[0], false)
                    load(first)
                } ?: run {
                    binding.tvHeader.text = getString(R.string.empty_semester)
                    binding.progress.visibility = View.GONE
                }
            } catch (_: AuthExpired) {
                finish()
            } catch (e: ApiException) {
                binding.progress.visibility = View.GONE
                binding.tvHeader.text = e.message
            }
        }
    }

    private fun load(semester: Semester) {
        val token = Session.token(this) ?: return
        binding.progress.visibility = View.VISIBLE
        lifecycleScope.launch {
            try {
                val rows = io { Api.khs(token, semester.id) }
                adapter.submit(rows)
                binding.tvEmpty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
                renderHeader(semester, rows)
            } catch (_: AuthExpired) {
                finish()
            } catch (e: ApiException) {
                binding.tvHeader.text = e.message
            } finally {
                binding.progress.visibility = View.GONE
            }
        }
    }

    private fun renderHeader(
        semester: Semester,
        rows: List<dev.ellis.kampuzzz.data.KhsRow>,
    ) {
        val sks = rows.sumOf { it.sks }
        val weighted = rows.sumOf { it.weight }
        val computed = if (sks > 0) weighted / sks else 0.0
        val ipsText = ips[semester.id] ?: String.format(java.util.Locale.US, "%.2f", computed)
        // The dropdown above already shows the semester. A second copy of the semester name uses
        // space without a benefit.
        binding.tvHeader.text = getString(R.string.khs_summary, sks, rows.size, ipsText)
    }
}
