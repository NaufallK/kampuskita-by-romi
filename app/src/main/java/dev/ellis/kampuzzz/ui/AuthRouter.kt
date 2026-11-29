package dev.ellis.kampuzzz.ui

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import dev.ellis.kampuzzz.data.Session

/**
 * This object is the only path for a dead token. OkHttp worker threads call it, so it moves the
 * work to the main thread. The debounce prevents a screen with many parallel requests from
 * opening many login screens.
 */
object AuthRouter {
    private const val DEBOUNCE_MS = 2_000L
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    private var lastNavigated = 0L

    fun toLogin(
        context: Context,
        reason: String? = null,
    ) {
        main.post {
            val now = SystemClock.elapsedRealtime()
            if (now - lastNavigated < DEBOUNCE_MS) return@post
            lastNavigated = now

            Session.clear(context.applicationContext)
            val intent =
                Intent(context, LoginActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    .putExtra(LoginActivity.EXTRA_REASON, reason)
            context.applicationContext.startActivity(intent)
        }
    }

    fun logout(context: Context) {
        Session.clear(context.applicationContext)
        main.post {
            lastNavigated = SystemClock.elapsedRealtime()
            context.applicationContext.startActivity(
                Intent(context, LoginActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            )
        }
    }
}
