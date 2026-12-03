package io.github.jqssun.airplay.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.jqssun.airplay.R
import io.github.jqssun.airplay.update.UpdateInfo
import io.github.jqssun.airplay.update.UpdateState
import io.github.jqssun.airplay.update.Updater

/** The update an [UpdateState] refers to, if any (drives the TV pill and the dialog). */
fun UpdateState.pendingInfo(): UpdateInfo? = when (this) {
    is UpdateState.Available -> info
    is UpdateState.Downloading -> info
    is UpdateState.Installing -> info
    is UpdateState.Failed -> info
    else -> null
}

@Composable
fun UpdateDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val state by Updater.state.collectAsState()
    val info = state.pendingInfo()
    var needsPermission by remember { mutableStateOf(false) }

    // back from "install unknown apps": continue on our own once it is granted
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, info) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && needsPermission && Updater.canInstall(ctx) && info != null) {
                needsPermission = false
                Updater.downloadAndInstall(ctx, info)
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    if (info == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    val confirmFocus = remember { FocusRequester() }
    val actionable = needsPermission || state is UpdateState.Available || state is UpdateState.Failed
    LaunchedEffect(actionable, needsPermission) {
        if (actionable) confirmFocus.requestFocusUntilLanded(attempts = 20)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.SystemUpdate, contentDescription = null) },
        title = {
            Text(stringResource(if (needsPermission) R.string.update_permission_title else R.string.update_available))
        },
        text = {
            Column {
                if (needsPermission) {
                    Text(stringResource(R.string.update_permission_desc))
                } else when (val s = state) {
                    is UpdateState.Downloading -> {
                        val p = s.progress
                        Text(
                            if (p != null) stringResource(R.string.update_downloading, (p * 100).toInt())
                            else stringResource(R.string.update_downloading_indeterminate)
                        )
                        Spacer(Modifier.height(16.dp))
                        if (p != null) {
                            LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                    is UpdateState.Installing -> Text(stringResource(R.string.update_installing))
                    is UpdateState.Failed -> Text(stringResource(R.string.update_failed, s.message))
                    else -> Text(stringResource(R.string.update_available_desc, info.versionName))
                }
            }
        },
        confirmButton = {
            when {
                needsPermission -> TextButton(
                    onClick = { Updater.openInstallPermissionSettings(ctx) },
                    modifier = Modifier.focusRequester(confirmFocus),
                ) { Text(stringResource(R.string.btn_open_settings)) }
                state is UpdateState.Available || state is UpdateState.Failed -> TextButton(
                    onClick = {
                        if (Updater.canInstall(ctx)) {
                            Updater.dismissError()
                            Updater.downloadAndInstall(ctx, info)
                        } else {
                            needsPermission = true
                        }
                    },
                    modifier = Modifier.focusRequester(confirmFocus),
                ) {
                    Text(stringResource(if (state is UpdateState.Failed) R.string.update_retry else R.string.update_install))
                }
                else -> Unit
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.update_later)) }
        },
    )
}
