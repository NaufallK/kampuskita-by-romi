package dev.ellis.kampuzzz.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import dev.ellis.kampuzzz.R
import dev.ellis.kampuzzz.data.Api
import dev.ellis.kampuzzz.data.ApiException
import dev.ellis.kampuzzz.data.AuthExpired
import dev.ellis.kampuzzz.data.Session
import dev.ellis.kampuzzz.databinding.FragmentPresensiBinding
import kotlinx.coroutines.launch

class PresensiFragment : Fragment(R.layout.fragment_presensi) {
    private var bindingRef: FragmentPresensiBinding? = null
    private val binding get() = bindingRef!!
    private val adapter = PresensiAdapter()

    private val scanLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) fetch()
        }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        bindingRef = FragmentPresensiBinding.bind(view)
        binding.rvPresensi.layoutManager = LinearLayoutManager(requireContext())
        binding.rvPresensi.adapter = adapter
        adapter.onItemClick = { item ->
            startActivity(PresensiDetailActivity.intent(requireContext(), item.code, item.name))
        }
        binding.swipeRefresh.setOnRefreshListener { fetch() }
        binding.fabScan.setOnClickListener {
            scanLauncher.launch(Intent(requireContext(), ScanActivity::class.java))
        }
        fetch()
    }

    /** MainActivity calls this function after the scanner opens from the tab shortcut. */
    fun refresh() {
        if (isAdded && bindingRef != null) fetch()
    }

    private fun fetch() {
        val token = Session.token(requireContext()) ?: return
        binding.swipeRefresh.isRefreshing = true
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val items = io { Api.presensiSummary(token) }
                adapter.submit(items)
                binding.tvEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
            } catch (_: AuthExpired) {
            } catch (e: ApiException) {
                toast(e.message)
            } finally {
                binding.swipeRefresh.isRefreshing = false
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        bindingRef = null
    }
}
