package dev.ellis.kampuzzz.ui
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.TextViewCompat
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
 * The pager shows one day of the week on each page. After Minggu, it starts again at Senin.
 * A modulo maps each page to one of the seven days. As a result, the pager can scroll in both
 * directions without duplicate pages.
 */
class JadwalFragment : Fragment(R.layout.fragment_jadwal) {
    private var bindingRef: FragmentJadwalBinding? = null
    private val binding get() = bindingRef!!
    private val pagerAdapter = DayPagerAdapter()
    private val chips = ArrayList<TextView>()
    private var dayCount = 0
    private var dayNames: List<String> = emptyList()
    private var selectedDay = -1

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
                    if (dayCount > 0) {
                        selectedDay = position % dayCount
                        updateChips(selectedDay)
                    }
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
                val grouped = items.groupBy { it.day }
                val days = Api.DAYS.map { day -> day to grouped[day].orEmpty() }
                val index =
                    if (selectedDay in days.indices) {
                        selectedDay
                    } else {
                        Api.DAYS.indexOf(todayName()).coerceAtLeast(0)
                    }
                selectedDay = index
                pagerAdapter.submit(days)
                renderStrip(Api.DAYS)

                // Any exact multiple of the day count maps to index 0. As a result, the pager
                // opens on the selected index for any first day in the list.
                val start = (LOOP_MIDDLE / days.size) * days.size + index
                binding.pagerDays.setCurrentItem(start, false)
            } catch (_: AuthExpired) {
            } catch (e: ApiException) {
                toast(e.message)
            } finally {
                binding.progress.visibility = View.GONE
            }
        }
    }

    /** The strip shows all seven days, including days without classes. */
    private fun renderStrip(days: List<String>) {
        dayNames = days
        dayCount = days.size
        chips.clear()
        binding.dayStrip.removeAllViews()
        days.forEach { day ->
            val chip =
                TextView(requireContext()).apply {
                    text = day
                    gravity = Gravity.CENTER
                    setPadding(dp(2), 0, dp(2), 0)
                    setBackgroundResource(R.drawable.bg_day_chip)
                    TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                        this,
                        9,
                        12,
                        1,
                        TypedValue.COMPLEX_UNIT_SP,
                    )
                }
            val params = LinearLayout.LayoutParams(0, dp(36), 1f)
            params.marginEnd = dp(6)
            binding.dayStrip.addView(chip, params)
            chips += chip
        }
        updateChips(selectedDay.coerceAtLeast(0))
    }

    private fun updateChips(selected: Int) {
        if (dayNames.isEmpty() || chips.isEmpty()) return
        val base = (LOOP_MIDDLE / dayNames.size) * dayNames.size
        chips.forEachIndexed { dayIndex, chip ->
            val active = dayIndex == selected
            chip.text = dayNames.getOrNull(dayIndex).orEmpty()
            chip.isSelected = active
            chip.setOnClickListener {
                if (dayIndex < dayNames.size) {
                    binding.pagerDays.setCurrentItem(base + dayIndex, false)
                }
            }
            chip.setTextColor(
                ContextCompat.getColor(
                    requireContext(),
                    if (active) R.color.chip_text else R.color.on_surface_variant,
                ),
            )
            chip.typeface =
                Typeface.create(
                    "sans-serif-medium",
                    if (active) Typeface.BOLD else Typeface.NORMAL,
                )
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
            val frame =
                FrameLayout(parent.context).apply {
                    layoutParams =
                        ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                }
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
            val emptyParams =
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
            emptyParams.gravity = Gravity.CENTER
            val empty =
                TextView(parent.context).apply {
                    layoutParams = emptyParams
                    text = context.getString(R.string.empty_kelas_day)
                    setTextColor(ContextCompat.getColor(context, R.color.on_surface_variant))
                    textSize = 13f
                    gravity = Gravity.CENTER
                    setPadding(padding, padding, padding, padding)
                    visibility = View.GONE
                }
            frame.addView(list)
            frame.addView(empty)
            return Holder(frame, list, empty)
        }

        override fun onBindViewHolder(
            holder: Holder,
            position: Int,
        ) {
            val day = days[position % days.size]
            holder.bind(day.first, day.second)
        }

        class Holder(
            root: FrameLayout,
            private val list: RecyclerView,
            private val empty: TextView,
        ) : RecyclerView.ViewHolder(root) {
            fun bind(
                day: String,
                items: List<ScheduleItem>,
            ) {
                (list.adapter as ScheduleAdapter).submit(items)
                empty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
                list.contentDescription = day
            }
        }
    }

    private companion object {
        /** This value is a multiple of seven. As a result, LOOP_MIDDLE + index stays on the same day. */
        const val LOOP_MIDDLE = 7000
        const val LOOP_SPAN = 2000
    }
}
