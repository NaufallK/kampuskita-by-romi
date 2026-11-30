package dev.ellis.kampuzzz.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import dev.ellis.kampuzzz.R
import dev.ellis.kampuzzz.data.Api
import dev.ellis.kampuzzz.data.Session
import dev.ellis.kampuzzz.databinding.FragmentHomeBinding

class HomeFragment : Fragment(R.layout.fragment_home) {
    private var bindingRef: FragmentHomeBinding? = null
    private val binding get() = bindingRef!!

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        bindingRef = FragmentHomeBinding.bind(view)
        val token = Session.token(requireContext()) ?: return

        Session.data(requireContext())?.let { cached ->
            binding.tvName.text = cached.name
            binding.tvNim.text = cached.nim
            binding.tvProdi.text = cached.prodi
        }

        binding.btnKhs.setOnClickListener {
            startActivity(Intent(requireContext(), KhsActivity::class.java))
        }
        binding.btnSkp.setOnClickListener {
            startActivity(Intent(requireContext(), SkpActivity::class.java))
        }
        binding.btnQr.setOnClickListener {
            startActivity(Intent(requireContext(), QrActivity::class.java))
        }
        binding.btnUts.setOnClickListener {
            startActivity(UjianActivity.intent(requireContext(), 0))
        }
        binding.btnUas.setOnClickListener {
            startActivity(UjianActivity.intent(requireContext(), 1))
        }
        binding.btnTa.setOnClickListener {
            startActivity(UjianActivity.intent(requireContext(), 2))
        }

        load { refresh(token) }
    }

    private suspend fun refresh(token: String) {
        val profile = io { Api.profile(token) }
        val pengguna = profile.optJSONObject("pengguna")

        binding.tvName.text =
            pengguna
                ?.optString("NM_PENGGUNA")
                .orEmpty()
                .ifBlank { profile.optString("NIM_MHS") }
        binding.tvNim.text = profile.optString("NIM_MHS")
        binding.tvProdi.text = profile.optString("PROGRAM_STUDI")
        binding.tvMeta.text =
            listOf(
                profile.optString("FAKULTAS"),
                profile.optString("NM_JENJANG"),
                profile.optString("THN_ANGKATAN_MHS").let { if (it.isBlank()) "" else getString(R.string.home_angkatan, it) },
            ).filter { it.isNotBlank() }.joinToString(" · ")

        optional { io { Api.ipk(token) } }?.let { binding.tvIpk.text = it.ifBlank { getString(R.string.dash) } }
        optional { io { Api.skorSkp(token) } }?.let { binding.tvSkp.text = it.toString() }

        optional { io { Api.sksLulus(token) } }?.let { (sks, mk) ->
            binding.tvSksLulus.text = sks.toString()
            binding.tvSksLulusSub.text = getString(R.string.home_mk_count, mk)
        }
        optional { io { Api.sksAktif(token) } }?.let { (sks, mk) ->
            binding.tvSksAktif.text = sks.toString()
            binding.tvSksAktifSub.text = getString(R.string.home_mk_count, mk)
        }
        optional { io { Api.statusMhs(token) } }?.let { status ->
            binding.tvStatus.text = status.optString("NM_STATUS_PENGGUNA").ifBlank { getString(R.string.dash) }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        bindingRef = null
    }
}
