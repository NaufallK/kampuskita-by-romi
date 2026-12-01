package dev.ellis.kampuzzz.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import dev.ellis.kampuzzz.R
import dev.ellis.kampuzzz.data.AttendanceMeeting
import dev.ellis.kampuzzz.data.CourseAttendance
import dev.ellis.kampuzzz.data.Dates
import dev.ellis.kampuzzz.data.ExamEntry
import dev.ellis.kampuzzz.data.KhsRow
import dev.ellis.kampuzzz.data.ScheduleItem
import dev.ellis.kampuzzz.data.SkpActivity
import dev.ellis.kampuzzz.databinding.ItemExamBinding
import dev.ellis.kampuzzz.databinding.ItemKhsBinding
import dev.ellis.kampuzzz.databinding.ItemMeetingBinding
import dev.ellis.kampuzzz.databinding.ItemPresensiBinding
import dev.ellis.kampuzzz.databinding.ItemScheduleBinding
import dev.ellis.kampuzzz.databinding.ItemSkpBinding
import kotlin.math.roundToInt

/**
 * The pager shows one day on each page. The day strip above the pager gives the day name. As a
 * result, each row is a course, and there are no day header rows.
 */
class ScheduleAdapter : RecyclerView.Adapter<ScheduleAdapter.Holder>() {
    private val items = ArrayList<ScheduleItem>()

    fun submit(data: List<ScheduleItem>) {
        items.clear()
        items += data
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ) = Holder(
        ItemScheduleBinding.inflate(LayoutInflater.from(parent.context), parent, false),
    )

    override fun onBindViewHolder(
        holder: Holder,
        position: Int,
    ) = holder.bind(items[position])

    class Holder(
        private val binding: ItemScheduleBinding,
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: ScheduleItem) {
            binding.tvName.text = item.name
            binding.tvTime.text = item.time
            row(binding.rowClass, binding.tvClass, item.className)
            row(binding.rowBuilding, binding.tvBuilding, item.building)
            row(binding.rowRoom, binding.tvRoom, item.room)
            row(binding.rowLecturer, binding.tvLecturer, item.lecturer)
        }

        /** An empty field also hides its icon. The row then does not show a bullet with no text. */
        private fun row(
            container: View,
            text: TextView,
            value: String,
        ) {
            text.text = value.trim()
            container.visibility = if (value.isBlank()) View.GONE else View.VISIBLE
        }
    }
}

class PresensiAdapter : RecyclerView.Adapter<PresensiAdapter.Holder>() {
    private val items = ArrayList<CourseAttendance>()
    var onItemClick: ((CourseAttendance) -> Unit)? = null

    fun submit(data: List<CourseAttendance>) {
        items.clear()
        items += data
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ) = Holder(
        ItemPresensiBinding.inflate(LayoutInflater.from(parent.context), parent, false),
    )

    override fun onBindViewHolder(
        holder: Holder,
        position: Int,
    ) = holder.bind(items[position], onItemClick)

    class Holder(
        private val binding: ItemPresensiBinding,
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(
            item: CourseAttendance,
            onClick: ((CourseAttendance) -> Unit)?,
        ) {
            binding.root.setOnClickListener { onClick?.invoke(item) }
            binding.tvName.text = item.name
            binding.tvCode.text = item.code
            binding.tvHadir.text =
                binding.root.context.getString(R.string.presensi_pertemuan, item.present, item.total)
            binding.tvPercent.text = "${(item.ratio * 100).roundToInt()}%"
            binding.progress.setProgressCompat((item.ratio * 100).toInt(), true)
        }
    }
}

class KhsAdapter : RecyclerView.Adapter<KhsAdapter.Holder>() {
    private val items = ArrayList<KhsRow>()

    fun submit(data: List<KhsRow>) {
        items.clear()
        items += data
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ) = Holder(
        ItemKhsBinding.inflate(LayoutInflater.from(parent.context), parent, false),
    )

    override fun onBindViewHolder(
        holder: Holder,
        position: Int,
    ) = holder.bind(items[position])

    class Holder(
        private val binding: ItemKhsBinding,
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: KhsRow) {
            binding.tvName.text = item.name
            binding.tvMeta.text =
                listOf(item.className, "${item.sks} SKS")
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
            binding.tvLetter.text =
                if (item.letter.isBlank() || item.letter == "-") {
                    binding.root.context.getString(R.string.dash)
                } else {
                    item.letter
                }
            binding.tvScore.text = if (item.weight > 0) item.weight.toString().removeSuffix(".0") else ""
        }
    }
}

class SkpAdapter : RecyclerView.Adapter<SkpAdapter.Holder>() {
    private val items = ArrayList<SkpActivity>()

    fun submit(data: List<SkpActivity>) {
        items.clear()
        items += data
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ) = Holder(
        ItemSkpBinding.inflate(LayoutInflater.from(parent.context), parent, false),
    )

    override fun onBindViewHolder(
        holder: Holder,
        position: Int,
    ) = holder.bind(items[position])

    class Holder(
        private val binding: ItemSkpBinding,
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: SkpActivity) {
            binding.tvName.text = item.name
            binding.tvMeta.text =
                listOf(item.semester, Dates.display(item.date))
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
            binding.tvScore.text = "+${item.score}"
        }
    }
}

class ExamAdapter : RecyclerView.Adapter<ExamAdapter.Holder>() {
    private val items = ArrayList<ExamEntry>()

    fun submit(data: List<ExamEntry>) {
        items.clear()
        items += data
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ) = Holder(
        ItemExamBinding.inflate(LayoutInflater.from(parent.context), parent, false),
    )

    override fun onBindViewHolder(
        holder: Holder,
        position: Int,
    ) = holder.bind(items[position])

    class Holder(
        private val binding: ItemExamBinding,
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: ExamEntry) {
            binding.tvName.text = item.name
            binding.tvTime.text = item.time
            binding.tvTime.visibility = if (item.time.isBlank()) View.GONE else View.VISIBLE
            binding.tvKind.text = item.kind
            binding.rowKind.visibility = if (item.kind.isBlank()) View.GONE else View.VISIBLE
            val dateText =
                listOf(Dates.weekdayFullOf(item.rawDate), item.date)
                    .filter { it.isNotBlank() }
                    .joinToString(", ")
            binding.tvDate.text = dateText
            binding.rowDate.visibility = if (dateText.isBlank()) View.GONE else View.VISIBLE
            binding.tvRoom.text = item.room
            binding.rowRoom.visibility = if (item.room.isBlank()) View.GONE else View.VISIBLE
            binding.tvExaminer.text =
                if (item.examiner.isBlank()) {
                    ""
                } else {
                    binding.root.context.getString(R.string.exam_examiner, item.examiner)
                }
            binding.rowExaminer.visibility = if (item.examiner.isBlank()) View.GONE else View.VISIBLE
        }
    }
}

class MeetingAdapter : RecyclerView.Adapter<MeetingAdapter.Holder>() {
    private val items = ArrayList<AttendanceMeeting>()

    fun submit(data: List<AttendanceMeeting>) {
        items.clear()
        items += data
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ) = Holder(
        ItemMeetingBinding.inflate(LayoutInflater.from(parent.context), parent, false),
    )

    override fun onBindViewHolder(
        holder: Holder,
        position: Int,
    ) = holder.bind(items[position])

    class Holder(
        private val binding: ItemMeetingBinding,
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: AttendanceMeeting) {
            val context = binding.root.context
            binding.tvDayNumber.text = Dates.dayOfMonth(item.date)
            binding.tvWeekday.text = Dates.weekday(item.date)
            binding.tvDate.text = Dates.display(item.date)
            binding.tvMeta.text =
                listOf(
                    "${item.start} - ${item.end}",
                    item.room,
                ).filter { it.isNotBlank() && it != "-" }.joinToString(" · ")

            val present = item.presence.trim() == "1"
            binding.tvStatus.text =
                context.getString(
                    if (present) R.string.label_hadir else R.string.label_alpha,
                )
            binding.tvStatus.setTextColor(
                ContextCompat.getColor(
                    context,
                    if (present) R.color.good else R.color.danger,
                ),
            )
        }
    }
}
