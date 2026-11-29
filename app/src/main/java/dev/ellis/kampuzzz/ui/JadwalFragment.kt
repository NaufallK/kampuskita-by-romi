package dev.ellis.kampuzzz.ui

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import dev.ellis.kampuzzz.R
import dev.ellis.kampuzzz.data.Api
import dev.ellis.kampuzzz.data.ApiException
import dev.ellis.kampuzzz.data.AuthExpired
import dev.ellis.kampuzzz.data.ScheduleItem
import dev.ellis.kampuzzz.data.Session
import dev.ellis.kampuzzz.databinding.FragmentJadwalBinding
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * The pager shows one teaching day on each page. After the last day, it starts again at the
 * first day. The code gives the illusion of a loop. It maps an unlimited page index to the day
 * list with a modulo. As a result, the pager can scroll in both directions without duplicate
 * pages.
 */
class JadwalFragment : Fragment(R.layout.fragment_jadwal) {
    private var bindingRef: FragmentJadwalBinding? = null
    private val binding get() = bindingRef!!
    private val pagerAdapter = DayPagerAdapter()
    private val chips = ArrayList<TextView>()
    private var dayCount = 0
    private var dayNames: List<String> = emptyList()

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        bindingRef = FragmentJadwalBinding.bind(view)
        binding.pagerDays.adapter = pagerAdapter
        binding.pagerDays.offscreenPageLimit = 2
        binding.pagerDays.registerOnPageChangeCallback(
            object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    if (dayCount > 0) updateWindow(position % dayCount)
                }
            },
        )
        // This screen has no pull-to-refresh. The pager controls the gesture and took the pull
        // actions. Data refreshes when the tab becomes visible.
        fetch()
    }

    private fun fetch() {
        val token = Session.token(requireContext()) ?: return
        binding.progress.visibility = View.VISIBLE
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val items = io { Api.jadwal(token) }
                val days = items.groupBy { it.day }.toList()
                pagerAdapter.submit(days)
                renderStrip(days.map { it.first })
                binding.tvEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE

                val start =
                    if (days.isEmpty()) {
                        0
                    } else {
                        val index = days.indexOfFirst { it.first == todayName() }.coerceAtLeast(0)
                        // Any exact multiple of the day count maps to index 0. As a result, the
                        // pager opens on index, whatever the first day in the list is.
                        (LOOP_MIDDLE / days.size) * days.size + index
                    }
                binding.pagerDays.setCurrentItem(start, false)
            } catch (_: AuthExpired) {
            } catch (e: ApiException) {
                toast(e.message)
            } finally {
                binding.progress.visibility = View.GONE
            }
        }
    }

    /**
     * The bar shows only five day chips. If the week has more teaching days, the window moves and
     * does not shrink. The window ends on the selected day. As a result, a Saturday selection
     * removes Senin and starts at Selasa. A Sunday selection starts at Rabu.
     */
    private fun renderStrip(days: List<String>) {
        dayNames = days
        dayCount = days.size
        chips.clear()
        binding.dayStrip.removeAllViews()
        repeat(minOf(WINDOW, days.size)) {
            val chip =
                TextView(requireContext()).apply {
                    textSize = 12f
                    gravity = Gravity.CENTER
                    setPadding(dp(4), dp(6), dp(4), dp(6))
                }
            val params = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            params.marginEnd = dp(4)
            binding.dayStrip.addView(chip, params)
            chips += chip
        }
        updateWindow(0)
    }

    private fun updateWindow(selected: Int) {
        if (dayNames.isEmpty() || chips.isEmpty()) return
        val maxStart = (dayNames.size - chips.size).coerceAtLeast(0)
        val start = (selected - (chips.size - 1)).coerceIn(0, maxStart)
        val base = (LOOP_MIDDLE / dayNames.size) * dayNames.size

        chips.forEachIndexed { slot, chip ->
            val dayIndex = start + slot
            val active = dayIndex == selected
            chip.text = dayNames.getOrNull(dayIndex).orEmpty()
            chip.setOnClickListener {
                if (dayIndex < dayNames.size) binding.pagerDays.setCurrentItem(base + dayIndex, false)
            }
            chip.setTextColor(
                ContextCompat.getColor(
                    requireContext(),
                    if (active) R.color.brand else R.color.on_surface_variant,
                ),
            )
            chip.setTypeface(
                null,
                if (active) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL,
            )
            chip.setBackgroundResource(if (active) R.drawable.bg_chip else 0)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun todayName(): String =
        when (Calendar.getInstance().get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> "Senin"
            Calendar.TUESDAY -> "Selasa"
            Calendar.WEDNESDAY -> "Rabu"
            Calendar.THURSDAY -> "Kamis"
            Calendar.FRIDAY -> "Jumat"
            Calendar.SATURDAY -> "Sabtu"
            else -> "Minggu"
        }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden && isAdded && bindingRef != null) fetch()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding.pagerDays.adapter = null
        bindingRef = null
    }

    private class DayPagerAdapter : RecyclerView.Adapter<DayPagerAdapter.Holder>() {
        private var days: List<Pair<String, List<ScheduleItem>>> = emptyList()

        fun submit(data: List<Pair<String, List<ScheduleItem>>>) {
            days = data
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = if (days.isEmpty()) 0 else days.size * LOOP_SPAN

        override fun onCreateViewHolder(
            parent: ViewGroup,
            viewType: Int,
        ): Holder {
            val density = parent.resources.displayMetrics.density
            val padding = (16 * density).toInt()
            val list =
                RecyclerView(parent.context).apply {
                    layoutParams =
                        ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                    layoutManager = LinearLayoutManager(context)
                    clipToPadding = false
                    setPadding(padding, padding, padding, padding)
                    adapter = ScheduleAdapter()
                }
            return Holder(list)
        }

        override fun onBindViewHolder(
            holder: Holder,
            position: Int,
        ) {
            val day = days[position % days.size]
            holder.bind(day.first, day.second)
        }

        class Holder(
            private val list: RecyclerView,
        ) : RecyclerView.ViewHolder(list) {
            fun bind(
                day: String,
                items: List<ScheduleItem>,
            ) {
                (list.adapter as ScheduleAdapter).submit(items)
                list.contentDescription = day
            }
        }
    }

    private companion object {
        /** This value is a multiple of each day count from 1 to 7. As a result, LOOP_MIDDLE + index stays on the same day. */
        const val LOOP_MIDDLE = 7000
        const val LOOP_SPAN = 2000
        const val WINDOW = 5
    }
}
