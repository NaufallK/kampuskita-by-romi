package dev.ellis.kampuzzz.ui

import android.view.View
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import dev.ellis.kampuzzz.data.ApiException
import dev.ellis.kampuzzz.data.AuthExpired
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun Fragment.toast(message: CharSequence?) {
    if (!message.isNullOrBlank()) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
    }
}

suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }

/** This function runs a secondary call. The call can fail without closing the screen. An auth failure still goes to the caller. */
suspend fun <T> optional(block: suspend () -> T): T? =
    try {
        block()
    } catch (e: AuthExpired) {
        throw e
    } catch (e: ApiException) {
        null
    }

/**
 * This function runs one screen load. It ignores AuthExpired on purpose. AuthRouter already
 * opened the login screen, so the fragment must not also show a toast or crash.
 */
fun Fragment.load(block: suspend () -> Unit) {
    viewLifecycleOwner.lifecycleScope.launch {
        try {
            block()
        } catch (_: AuthExpired) {
        } catch (e: ApiException) {
            toast(e.message)
        }
    }
}

/**
 * targetSdk 35 and later force edge-to-edge display. Each window must apply its own insets. If
 * not, the toolbar goes below the status bar, and the bottom navigation goes below the gesture
 * bar.
 */
fun View.applySystemBarInsets(
    applyTop: Boolean = true,
    applyBottom: Boolean = true,
) {
    val baseLeft = paddingLeft
    val baseTop = paddingTop
    val baseRight = paddingRight
    val baseBottom = paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
        val bars =
            insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
        view.setPadding(
            baseLeft + bars.left,
            baseTop + if (applyTop) bars.top else 0,
            baseRight + bars.right,
            baseBottom + if (applyBottom) bars.bottom else 0,
        )
        insets
    }
    requestApplyInsets()
}
