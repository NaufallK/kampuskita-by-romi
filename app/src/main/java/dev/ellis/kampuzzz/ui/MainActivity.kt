package dev.ellis.kampuzzz.ui

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.os.SystemClock
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.commit
import dev.ellis.kampuzzz.R
import dev.ellis.kampuzzz.data.Session
import dev.ellis.kampuzzz.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private var lastPresensiTap = 0L

    private val scanLauncher =
        registerForActivityResult(
            ActivityResultContracts.StartActivityForResult(),
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                (supportFragmentManager.findFragmentByTag(TAG_PRESENSI) as? PresensiFragment)?.refresh()
            }
        }

    /**
     * The app uses three custom tabs and not BottomNavigationView. A Material bar has an 80dp
     * minimum container height, so the bar is a BottomAppBar and each tab is a horizontal row of
     * icon plus label. The tab geometry is in activity_main.xml: 4dp inset + 22dp icon + 8dp gap +
     * label + 4dp inset.
     */
    private class Tab(
        val tag: String,
        val container: View,
        val icon: ImageView,
        val label: TextView,
        val title: Int,
        val create: () -> Fragment,
    )

    private val tabs: List<Tab> by lazy {
        listOf(
            Tab(TAG_HOME, binding.tabHome, binding.iconHome, binding.labelHome, R.string.tab_home) {
                HomeFragment()
            },
            Tab(TAG_PRESENSI, binding.tabPresensi, binding.iconPresensi, binding.labelPresensi, R.string.tab_presensi) {
                PresensiFragment()
            },
            Tab("jadwal", binding.tabJadwal, binding.iconJadwal, binding.labelJadwal, R.string.tab_jadwal) {
                JadwalFragment()
            },
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Session.token(this) == null) {
            AuthRouter.logout(this)
            return
        }

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarInsets()
        setSupportActionBar(binding.toolbar)

        tabs.forEach { tab -> tab.container.setOnClickListener { onTabClicked(tab) } }
        // Use firstOrNull and not first{}. A cold start has no saved tag, and first{} throws an
        // exception.
        val restored = savedInstanceState?.getString(KEY_TAB)
        select(tabs.firstOrNull { it.tag == restored } ?: tabs.first())
    }

    /**
     * A second tap on Presensi within DOUBLE_TAP_MS opens the scanner. The code times the taps
     * directly and does not use GestureDetector. As a result, a normal tab switch does not wait
     * for a single-tap confirmation.
     */
    private fun onTabClicked(tab: Tab) {
        val now = SystemClock.elapsedRealtime()
        if (tab.tag == TAG_PRESENSI && currentTag == TAG_PRESENSI && now - lastPresensiTap < DOUBLE_TAP_MS) {
            lastPresensiTap = 0L
            openScanner()
            return
        }
        lastPresensiTap = if (tab.tag == TAG_PRESENSI) now else 0L
        select(tab)
    }

    private fun openScanner() {
        scanLauncher.launch(Intent(this, ScanActivity::class.java))
    }

    private fun select(tab: Tab) {
        currentTag = tab.tag
        val active = ContextCompat.getColor(this, R.color.brand)
        val idle = ContextCompat.getColor(this, R.color.on_surface_variant)
        tabs.forEach {
            val selected = it === tab
            val color = if (selected) active else idle
            it.container.isSelected = selected
            it.icon.imageTintList = ColorStateList.valueOf(color)
            it.label.setTextColor(color)
        }
        binding.toolbar.title = getString(tab.title)
        show(tab)
    }

    private fun show(tab: Tab) {
        val fm = supportFragmentManager
        fm.commit {
            setReorderingAllowed(true)
            fm.fragments.forEach { hide(it) }
            val existing = fm.findFragmentByTag(tab.tag)
            if (existing == null) add(R.id.container, tab.create(), tab.tag) else show(existing)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_TAB, currentTag)
    }

    private var currentTag: String = TAG_HOME

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_credits) {
            com.google.android.material.dialog
                .MaterialAlertDialogBuilder(this)
                .setTitle(R.string.credits)
                .setMessage(R.string.credits_body)
                .setPositiveButton(android.R.string.ok, null)
                .show()
            return true
        }
        if (item.itemId == R.id.action_logout) {
            com.google.android.material.dialog
                .MaterialAlertDialogBuilder(this)
                .setTitle(R.string.logout_confirm_title)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.logout) { _, _ -> AuthRouter.logout(this) }
                .show()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    private companion object {
        const val KEY_TAB = "tab"
        const val TAG_HOME = "home"
        const val TAG_PRESENSI = "presensi"
        const val DOUBLE_TAP_MS = 400L
    }
}
