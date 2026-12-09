package io.github.jqssun.airplay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import io.github.jqssun.airplay.service.AirPlayService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != "android.intent.action.QUICKBOOT_POWERON" &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        val prefs = context.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
        AirPlayService.backgroundLog(context, "System event: ${intent.action?.substringAfterLast('.')}")
        if (!prefs[Prefs.BOOT_AUTO_START]) return

        val serviceIntent = Intent(context, AirPlayService::class.java)
            .setAction(AirPlayService.ACTION_START_SERVER)
        // some OS versions refuse FGS starts from these broadcasts: never crash the receiver
        runCatching { ContextCompat.startForegroundService(context, serviceIntent) }
            .onFailure { AirPlayService.backgroundLog(context, "Start at boot refused (${it.javaClass.simpleName})") }
    }
}
