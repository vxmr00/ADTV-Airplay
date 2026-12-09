package io.github.jqssun.airplay.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import io.github.jqssun.airplay.Prefs
import io.github.jqssun.airplay.get

/**
 * Brings the server back after the TV kills the app in standby. Waking from standby is not a
 * boot, so BOOT_COMPLETED never comes: instead a non-waking alarm is re-armed every few minutes
 * while the server should run. It cannot fire during standby (it does not wake the device), so
 * it fires right when the TV wakes up, and starts the service if its process was killed.
 * (An exact alarm is also what Android 12+ accepts to start a foreground service from.)
 */
object KeepAlive {
    private const val REQUEST = 4242
    private const val INTERVAL_MS = 3 * 60_000L

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val at = SystemClock.elapsedRealtime() + INTERVAL_MS
        val pi = _pending(ctx)
        runCatching {
            val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
            if (exact) am.setExact(AlarmManager.ELAPSED_REALTIME, at, pi)
            else am.set(AlarmManager.ELAPSED_REALTIME, at, pi)
        }.onFailure { AirPlayService.backgroundLog(ctx, "Watchdog: alarm refused (${it.javaClass.simpleName})") }
    }

    fun cancel(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java)?.cancel(_pending(ctx))
    }

    private fun _pending(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, REQUEST, Intent(ctx, KeepAliveReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

class KeepAliveReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = context.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
        if (!prefs[Prefs.BOOT_AUTO_START] || !prefs[Prefs.KEEP_ALIVE_WANTED]) return
        KeepAlive.schedule(context)
        if (AirPlayService.alive) return
        AirPlayService.backgroundLog(context, "Watchdog: app was closed by the system, restarting the server")
        val start = Intent(context, AirPlayService::class.java).setAction(AirPlayService.ACTION_START_SERVER)
        runCatching { ContextCompat.startForegroundService(context, start) }
            .onFailure { AirPlayService.backgroundLog(context, "Watchdog: restart refused (${it.javaClass.simpleName})") }
    }
}
