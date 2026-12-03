package io.github.jqssun.airplay.update

import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(val versionCode: Long, val versionName: String, val apkUrl: String)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Float?) : UpdateState
    data class Installing(val info: UpdateInfo) : UpdateState
    data class Failed(val info: UpdateInfo?, val message: String) : UpdateState
}

/**
 * Self-update from the fork's GitHub release: CI publishes `version.json` next to the APK under
 * the `latest` tag. Updates are signed with the same (fork) key, so they install in place.
 */
object Updater {
    private const val TAG = "Updater"
    private const val REPO = "vxmr00/ADTV-Airplay"
    private const val MANIFEST_URL = "https://github.com/$REPO/releases/download/latest/version.json"
    private const val CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private var lastCheckAt = 0L

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    fun currentVersionName(ctx: Context): String =
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?"

    private fun currentVersionCode(ctx: Context): Long =
        PackageInfoCompat.getLongVersionCode(ctx.packageManager.getPackageInfo(ctx.packageName, 0))

    /** Cheap periodic check; [force] ignores the interval (settings "check now"). */
    fun check(ctx: Context, force: Boolean = false) {
        val app = ctx.applicationContext
        val busy = _state.value is UpdateState.Downloading || _state.value is UpdateState.Installing
        if (busy || job?.isActive == true) return
        val now = System.currentTimeMillis()
        if (!force && now - lastCheckAt < CHECK_INTERVAL_MS && _state.value !is UpdateState.Failed) return
        lastCheckAt = now
        job = scope.launch {
            if (force) _state.value = UpdateState.Checking
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = JSONObject(_get(MANIFEST_URL))
                    UpdateInfo(
                        versionCode = json.getLong("versionCode"),
                        versionName = json.getString("versionName"),
                        apkUrl = json.getString("apkUrl"),
                    )
                }
            }
            _state.value = result.fold(
                onSuccess = { if (it.versionCode > currentVersionCode(app)) UpdateState.Available(it) else UpdateState.UpToDate },
                onFailure = {
                    Log.w(TAG, "update check failed", it)
                    if (force) UpdateState.Failed(null, it.message ?: it.javaClass.simpleName) else UpdateState.Idle
                },
            )
        }
    }

    fun canInstall(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ctx.packageManager.canRequestPackageInstalls()

    /** "Install unknown apps" for this app; TV builds often lack the per-app screen. */
    fun openInstallPermissionSettings(ctx: Context) {
        val intents = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                add(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")))
            }
            add(Intent(Settings.ACTION_SECURITY_SETTINGS))
            add(Intent(Settings.ACTION_SETTINGS))
        }
        for (intent in intents) {
            try {
                ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
    }

    fun downloadAndInstall(ctx: Context, info: UpdateInfo) {
        val app = ctx.applicationContext
        if (job?.isActive == true) return
        job = scope.launch {
            _state.value = UpdateState.Downloading(info, null)
            val apk = withContext(Dispatchers.IO) {
                runCatching { _download(app, info) { p -> _state.value = UpdateState.Downloading(info, p) } }
            }.getOrElse {
                Log.w(TAG, "download failed", it)
                _state.value = UpdateState.Failed(info, it.message ?: it.javaClass.simpleName)
                return@launch
            }
            _state.value = UpdateState.Installing(info)
            withContext(Dispatchers.IO) { runCatching { _install(app, apk) } }.onFailure {
                Log.w(TAG, "install failed", it)
                _state.value = UpdateState.Failed(info, it.message ?: it.javaClass.simpleName)
            }
        }
    }

    internal fun onInstallResult(ctx: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val info = (_state.value as? UpdateState.Installing)?.info
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                ctx.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            // on success the process is replaced; nothing to do
            PackageInstaller.STATUS_SUCCESS -> Unit
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "status $status"
                Log.w(TAG, "install result: $msg")
                _state.value = if (status == PackageInstaller.STATUS_FAILURE_ABORTED && info != null) {
                    UpdateState.Available(info)
                } else {
                    UpdateState.Failed(info, msg)
                }
            }
        }
    }

    fun dismissError() {
        val s = _state.value
        if (s is UpdateState.Failed) _state.value = s.info?.let { UpdateState.Available(it) } ?: UpdateState.Idle
    }

    private fun _open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "ADTV-Airplay-updater")
            setRequestProperty("Cache-Control", "no-cache")
        }

    private fun _get(url: String): String {
        val conn = _open(url)
        try {
            if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun _download(ctx: Context, info: UpdateInfo, onProgress: (Float?) -> Unit): File {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "update.apk")
        val conn = _open(info.apkUrl)
        try {
            if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong.takeIf { it > 0 }
            var done = 0L
            var lastReport = 0L
            conn.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (done - lastReport > 256 * 1024) {
                            lastReport = done
                            val p = total?.let { (done.toFloat() / it).coerceIn(0f, 1f) }
                            scope.launch { onProgress(p) }
                        }
                    }
                }
            }
            if (total != null && done != total) error("incomplete download")
        } finally {
            conn.disconnect()
        }
        return file
    }

    private fun _install(ctx: Context, apk: File) {
        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
            val pending = PendingIntent.getBroadcast(
                ctx, sessionId, Intent(ctx, UpdateReceiver::class.java), flags
            )
            session.commit(pending.intentSender)
        }
    }
}

class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Updater.onInstallResult(context, intent)
    }
}
