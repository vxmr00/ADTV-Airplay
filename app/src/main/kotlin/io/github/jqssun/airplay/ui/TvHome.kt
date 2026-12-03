package io.github.jqssun.airplay.ui

import android.graphics.Bitmap
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Airplay
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import io.github.jqssun.airplay.Prefs
import io.github.jqssun.airplay.R
import io.github.jqssun.airplay.service.AirPlayService.ServerState
import io.github.jqssun.airplay.update.Updater
import io.github.jqssun.airplay.viewmodel.LocalNetworkAccess
import io.github.jqssun.airplay.viewmodel.MainViewModel
import kotlinx.coroutines.delay
import java.util.Date
import kotlin.math.abs
import kotlin.math.roundToInt

// 10-foot UI for Android TV: deep navy, cover-tinted glow, glass cards, round blue controls
object TvColors {
    val Background = Color(0xFF060A18)
    val Accent = Color(0xFF3D7BFF)
    val AccentBright = Color(0xFF7AA7FF)
    val Glass = Color.White.copy(alpha = 0.06f)
    val GlassStrong = Color.White.copy(alpha = 0.12f)
    val GlassBorder = Color.White.copy(alpha = 0.13f)
    val TextPrimary = Color.White
    val TextSecondary = Color.White.copy(alpha = 0.70f)
    val TextTertiary = Color.White.copy(alpha = 0.45f)
    val Success = Color(0xFF34D399)
    val Warning = Color(0xFFFBBF24)
    val Error = Color(0xFFF87171)
}

private enum class TvPage { HOME, SETTINGS, LOGS }

private enum class TvMode { IDLE, CONNECTING, NOW_PLAYING, MIRRORING }

@Composable
fun TvHome(
    viewModel: MainViewModel,
    video: @Composable () -> Unit,
    onFullscreen: () -> Unit,
    onLocalNetwork: () -> Unit,
) {
    var page by rememberSaveable { mutableStateOf(TvPage.HOME) }
    val track by viewModel.trackInfo.collectAsState()
    val state by viewModel.serverState.collectAsState()
    val connections by viewModel.connectionCount.collectAsState()
    val audioOnly by viewModel.audioOnly.collectAsState()
    val mirroringActive by viewModel.mirroringActive.collectAsState()

    val mode = when {
        state != ServerState.RUNNING || connections == 0 -> TvMode.IDLE
        audioOnly -> TvMode.NOW_PLAYING
        mirroringActive -> TvMode.MIRRORING
        else -> TvMode.CONNECTING
    }
    val cover = if (mode == TvMode.NOW_PLAYING) track.coverArt else null

    // look for a new build of the fork while the app is open (Updater throttles to every 6 h)
    val ctx = LocalContext.current
    LaunchedEffect(Unit) {
        while (true) {
            Updater.check(ctx)
            delay(30 * 60 * 1000L)
        }
    }
    var showUpdate by rememberSaveable { mutableStateOf(false) }
    if (showUpdate) UpdateDialog(onDismiss = { showUpdate = false })

    TvBackground(cover = cover) {
        Column(Modifier.fillMaxSize()) {
            when (page) {
                TvPage.HOME -> {
                    TvTopBar(
                        viewModel = viewModel,
                        onLogs = { page = TvPage.LOGS },
                        onSettings = { page = TvPage.SETTINGS },
                        onUpdate = { showUpdate = true },
                    )
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        if (mode == TvMode.MIRRORING) {
                            // keep the SurfaceView out of AnimatedContent: it must not be composed twice
                            TvMirroring(video, onFullscreen)
                        } else {
                            AnimatedContent(
                                targetState = mode,
                                transitionSpec = { fadeIn(tween(400)) togetherWith fadeOut(tween(250)) },
                                label = "tvMode",
                            ) { m ->
                                if (m == TvMode.NOW_PLAYING) TvNowPlaying(viewModel)
                                else TvIdle(viewModel, m, onLocalNetwork)
                            }
                        }
                        val debugEnabled by viewModel.pref(Prefs.DEBUG_ENABLED).collectAsState()
                        val debugInfo by viewModel.debugInfo.collectAsState()
                        if (debugEnabled && connections > 0) {
                            DebugOverlay(debugInfo, Modifier.align(Alignment.TopStart).padding(16.dp))
                        }
                        TvVolumeOverlay(viewModel, Modifier.align(Alignment.TopCenter))
                    }
                }
                TvPage.SETTINGS -> TvSubPage(stringResource(R.string.tab_settings), onBack = { page = TvPage.HOME }) {
                    SettingsScreen(viewModel)
                }
                TvPage.LOGS -> TvSubPage(stringResource(R.string.tab_logs), onBack = { page = TvPage.HOME }) {
                    LogsScreen(viewModel, showTitle = false)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- background

@Composable
private fun TvBackground(cover: Bitmap?, content: @Composable BoxScope.() -> Unit) {
    val tint = remember(cover) { dominantColor(cover) }
    val glow by animateColorAsState(tint, tween(1200), label = "glow")
    Box(
        Modifier
            .fillMaxSize()
            .background(TvColors.Background)
    ) {
        // blurred cover wash (RenderEffect blur needs API 31; older TVs keep the gradient only)
        if (cover != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val image = remember(cover) { cover.asImageBitmap() }
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(100.dp).alpha(0.30f)
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        Brush.radialGradient(
                            colors = listOf(glow.copy(alpha = 0.55f), Color.Transparent),
                            center = Offset(size.width * 0.22f, -size.height * 0.15f),
                            radius = size.width * 0.75f,
                        )
                    )
                    drawRect(
                        Brush.radialGradient(
                            colors = listOf(TvColors.Accent.copy(alpha = 0.18f), Color.Transparent),
                            center = Offset(size.width * 1.0f, size.height * 1.1f),
                            radius = size.width * 0.55f,
                        )
                    )
                    drawRect(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, TvColors.Background.copy(alpha = 0.75f)),
                            startY = size.height * 0.45f,
                            endY = size.height,
                        )
                    )
                }
        )
        content()
    }
}

// average colour of the cover, pushed towards a vivid, mid-bright tone for the glow
private fun dominantColor(bmp: Bitmap?): Color {
    if (bmp == null) return TvColors.Accent
    return runCatching {
        val px = Bitmap.createScaledBitmap(bmp, 1, 1, true).getPixel(0, 0)
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(px, hsv)
        hsv[1] = (hsv[1] * 1.4f).coerceIn(0.35f, 1f)
        hsv[2] = hsv[2].coerceIn(0.55f, 0.95f)
        Color(android.graphics.Color.HSVToColor(hsv))
    }.getOrDefault(TvColors.Accent)
}

// ---------------------------------------------------------------- building blocks

private fun Modifier.glass(shape: Shape = RoundedCornerShape(28.dp), strong: Boolean = false): Modifier =
    this
        .clip(shape)
        .background(if (strong) TvColors.GlassStrong else TvColors.Glass)
        .border(1.dp, TvColors.GlassBorder, shape)

@Composable
private fun TvRoundButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    iconSize: Dp = 26.dp,
    primary: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.12f else 1f, label = "scale")
    val bg = when {
        primary -> TvColors.Accent
        focused -> Color.White
        else -> TvColors.GlassStrong
    }
    val fg = if (!primary && focused) TvColors.Background else Color.White
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(
                if (primary) Modifier.shadow(
                    elevation = if (focused) 28.dp else 12.dp,
                    shape = CircleShape,
                    ambientColor = TvColors.Accent,
                    spotColor = TvColors.Accent,
                ) else Modifier
            )
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .border(
                width = if (primary && focused) 3.dp else 1.dp,
                color = if (primary && focused) Color.White else TvColors.GlassBorder,
                shape = CircleShape,
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = fg, modifier = Modifier.size(iconSize))
    }
}

@Composable
private fun TvPillButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, label = "scale")
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(if (focused) Color.White else TvColors.Accent)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = if (compact) 18.dp else 28.dp, vertical = if (compact) 10.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fg = if (focused) TvColors.Background else Color.White
        Icon(icon, null, tint = fg, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, color = fg, fontSize = if (compact) 15.sp else 18.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ---------------------------------------------------------------- top bar

@Composable
private fun TvTopBar(
    viewModel: MainViewModel,
    onLogs: () -> Unit,
    onSettings: () -> Unit,
    onUpdate: () -> Unit,
) {
    val update by Updater.state.collectAsState()
    val serverName by viewModel.pref(Prefs.SERVER_NAME).collectAsState()
    val state by viewModel.serverState.collectAsState()
    val connections by viewModel.connectionCount.collectAsState()
    val localNetwork by viewModel.localNetwork.collectAsState()
    val grant = state != ServerState.RUNNING && localNetwork != LocalNetworkAccess.GRANTED

    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 48.dp, end = 48.dp, top = 28.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(TvColors.AccentBright, TvColors.Accent))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Airplay, null, tint = Color.White, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column {
            Text("AirPlay", color = TvColors.TextTertiary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(
                serverName.ifBlank { Prefs.SERVER_NAME.def },
                color = TvColors.TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.weight(1f))

        TvClock()
        Spacer(Modifier.width(24.dp))

        val (dot, label) = when {
            grant -> TvColors.Warning to stringResource(R.string.local_network_label)
            state == ServerState.ERROR -> TvColors.Error to stringResource(R.string.tv_status_error)
            state == ServerState.STOPPED -> TvColors.TextTertiary to stringResource(R.string.tv_status_stopped)
            connections > 0 -> TvColors.AccentBright to stringResource(R.string.tv_status_connected)
            else -> TvColors.Success to stringResource(R.string.tv_status_ready)
        }
        Row(
            Modifier
                .glass(RoundedCornerShape(50))
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(10.dp))
            Text(label, color = TvColors.TextSecondary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
        if (update.pendingInfo() != null) {
            Spacer(Modifier.width(14.dp))
            TvPillButton(
                Icons.Default.SystemUpdate,
                stringResource(R.string.update_available_short),
                onUpdate,
                compact = true,
            )
        }
        Spacer(Modifier.width(20.dp))
        TvRoundButton(Icons.AutoMirrored.Filled.Article, stringResource(R.string.tab_logs), onLogs, size = 52.dp, iconSize = 24.dp)
        Spacer(Modifier.width(14.dp))
        TvRoundButton(Icons.Default.Settings, stringResource(R.string.tab_settings), onSettings, size = 52.dp, iconSize = 24.dp)
    }
}

// system time format (12/24 h follows the TV setting), refreshed on the minute
@Composable
private fun TvClock() {
    val ctx = LocalContext.current
    val format = remember(ctx) { DateFormat.getTimeFormat(ctx) }
    var now by remember { mutableStateOf(format.format(Date())) }
    LaunchedEffect(format) {
        while (true) {
            now = format.format(Date())
            delay(60_000L - System.currentTimeMillis() % 60_000L + 50)
        }
    }
    Text(now, color = TvColors.TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
}

// ---------------------------------------------------------------- volume overlay

// shows the sender's volume for a moment whenever the iPhone changes it
@Composable
private fun TvVolumeOverlay(viewModel: MainViewModel, modifier: Modifier = Modifier) {
    val volume by viewModel.clientVolume.collectAsState()
    val connections by viewModel.connectionCount.collectAsState()
    var shown by remember { mutableStateOf<Float?>(null) }
    var last by remember { mutableStateOf<Float?>(null) }
    var lastConnections by remember { mutableStateOf(connections) }
    LaunchedEffect(volume, connections) {
        val previous = last
        val connectionChanged = connections != lastConnections
        last = volume
        lastConnections = connections
        // the first value of a session is a baseline, not a change made by the user
        if (connections == 0 || connectionChanged || previous == null || abs(previous - volume) < 0.005f) return@LaunchedEffect
        shown = volume
        delay(2500)
        shown = null
    }
    AnimatedVisibility(
        visible = shown != null,
        enter = fadeIn(tween(150)) + slideInVertically(tween(200)) { -it / 2 },
        exit = fadeOut(tween(300)),
        modifier = modifier,
    ) {
        val v = (shown ?: last ?: 0f).coerceIn(0f, 1f)
        Row(
            Modifier
                .padding(top = 4.dp)
                .width(440.dp)
                .clip(RoundedCornerShape(50))
                .background(TvColors.Background.copy(alpha = 0.75f))
                .border(1.dp, TvColors.GlassBorder, RoundedCornerShape(50))
                .padding(horizontal = 22.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                when {
                    v <= 0.001f -> Icons.AutoMirrored.Filled.VolumeOff
                    v < 0.5f -> Icons.AutoMirrored.Filled.VolumeDown
                    else -> Icons.AutoMirrored.Filled.VolumeUp
                },
                contentDescription = stringResource(R.string.volume_client),
                tint = Color.White,
                modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.width(16.dp))
            Box(
                Modifier
                    .weight(1f)
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.15f))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(v)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(TvColors.Accent, TvColors.AccentBright)))
                )
            }
            Spacer(Modifier.width(16.dp))
            Text(
                "${(v * 100).roundToInt()} %",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.width(64.dp),
                textAlign = TextAlign.End,
            )
        }
    }
}

// ---------------------------------------------------------------- now playing

private data class PlayerSnapshot(val positionMs: Long = 0, val durationMs: Long = 0, val playing: Boolean = false)

@Composable
private fun TvNowPlaying(viewModel: MainViewModel) {
    val track by viewModel.trackInfo.collectAsState()
    val player = viewModel.dacpPlayer

    // the dacp player has no listener-friendly progress; a light poll is plenty for a progress bar
    var snap by remember { mutableStateOf(PlayerSnapshot()) }
    LaunchedEffect(player) {
        if (player == null) return@LaunchedEffect
        while (true) {
            snap = PlayerSnapshot(player.currentPosition, player.duration, player.playWhenReady)
            delay(250)
        }
    }

    val playFocus = remember { FocusRequester() }
    LaunchedEffect(player) { playFocus.requestFocusUntilLanded(attempts = 20) }

    Row(
        Modifier
            .fillMaxSize()
            .padding(start = 72.dp, end = 72.dp, top = 8.dp, bottom = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(64.dp),
    ) {
        TvCover(
            cover = track.coverArt,
            modifier = Modifier
                .fillMaxHeight(0.92f)
                .aspectRatio(1f, matchHeightConstraintsFirst = true),
        )
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.tv_now_playing).uppercase(),
                color = TvColors.AccentBright,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 2.sp,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                track.title.ifEmpty { stringResource(R.string.unknown_track) },
                color = TvColors.TextPrimary,
                fontSize = 40.sp,
                lineHeight = 46.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (track.artist.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    track.artist,
                    color = TvColors.TextSecondary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (track.album.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    track.album,
                    color = TvColors.TextTertiary,
                    fontSize = 18.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(32.dp))
            TvProgress(snap.positionMs, snap.durationMs)
            Spacer(Modifier.height(24.dp))
            if (player != null) {
                TvTransport(player, snap.playing, playFocus)
            }
        }
    }
}

@Composable
private fun TvCover(cover: Bitmap?, modifier: Modifier) {
    val shape = RoundedCornerShape(32.dp)
    Box(
        modifier
            .shadow(40.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF22345F), Color(0xFF101A33))))
            .border(1.dp, TvColors.GlassBorder, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (cover != null) {
            val image = remember(cover) { cover.asImageBitmap() }
            Image(
                bitmap = image,
                contentDescription = stringResource(R.string.cd_cover_art),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                Icons.Default.MusicNote,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.35f),
                modifier = Modifier.size(96.dp),
            )
        }
    }
}

@Composable
private fun TvProgress(positionMs: Long, durationMs: Long) {
    val known = durationMs > 0
    val fraction = if (known) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(TvColors.Accent, TvColors.AccentBright)))
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTrackTime(positionMs), color = TvColors.TextTertiary, fontSize = 15.sp)
            Text(if (known) formatTrackTime(durationMs) else "--:--", color = TvColors.TextTertiary, fontSize = 15.sp)
        }
    }
}

@Composable
private fun TvTransport(player: Player, playing: Boolean, playFocus: FocusRequester) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        TvRoundButton(
            Icons.Default.SkipPrevious,
            stringResource(R.string.cd_previous),
            onClick = { player.seekToPrevious() },
            size = 64.dp,
            iconSize = 30.dp,
        )
        TvRoundButton(
            if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
            stringResource(R.string.cd_play_pause),
            onClick = { if (player.playWhenReady) player.pause() else player.play() },
            modifier = Modifier.focusRequester(playFocus),
            size = 88.dp,
            iconSize = 44.dp,
            primary = true,
        )
        TvRoundButton(
            Icons.Default.SkipNext,
            stringResource(R.string.cd_next),
            onClick = { player.seekToNext() },
            size = 64.dp,
            iconSize = 30.dp,
        )
    }
}

private fun formatTrackTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
    else "%d:%02d".format(s / 60, s % 60)
}

// ---------------------------------------------------------------- idle / connecting

@Composable
private fun TvIdle(viewModel: MainViewModel, mode: TvMode, onLocalNetwork: () -> Unit) {
    val state by viewModel.serverState.collectAsState()
    val localNetwork by viewModel.localNetwork.collectAsState()
    val serverName by viewModel.pref(Prefs.SERVER_NAME).collectAsState()
    val grant = state != ServerState.RUNNING && localNetwork != LocalNetworkAccess.GRANTED
    val name = serverName.ifBlank { Prefs.SERVER_NAME.def }

    val (title, body) = when {
        grant -> stringResource(R.string.local_network_label) to stringResource(R.string.local_network_desc)
        state == ServerState.STOPPED -> stringResource(R.string.server_stopped) to stringResource(R.string.tv_stopped_hint)
        state == ServerState.ERROR -> stringResource(R.string.error_starting_server) to stringResource(R.string.tv_error_hint)
        mode == TvMode.CONNECTING -> stringResource(R.string.tv_connecting) to stringResource(R.string.waiting_for_playback)
        else -> stringResource(R.string.tv_ready_title) to stringResource(R.string.tv_ready_hint, name)
    }

    val buttonFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { buttonFocus.requestFocusUntilLanded(attempts = 20) }

    Box(Modifier.fillMaxSize().padding(bottom = 24.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = 640.dp)
                .glass(RoundedCornerShape(36.dp))
                .padding(horizontal = 56.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TvBeacon(active = state == ServerState.RUNNING)
            Spacer(Modifier.height(16.dp))
            Text(
                title,
                color = TvColors.TextPrimary,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                body,
                color = TvColors.TextSecondary,
                fontSize = 18.sp,
                lineHeight = 26.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))

            val settings = localNetwork == LocalNetworkAccess.SETTINGS
            val (icon, label, action) = when {
                grant -> Triple(
                    if (settings) Icons.Default.Settings else Icons.Default.LockOpen,
                    if (settings) R.string.btn_open_settings else R.string.btn_allow,
                    onLocalNetwork,
                )
                state == ServerState.RUNNING -> Triple(Icons.Default.Stop, R.string.btn_stop, viewModel::stopServer)
                else -> Triple(Icons.Default.PlayArrow, R.string.btn_start, viewModel::startServer)
            }
            TvPillButton(icon, stringResource(label), action, Modifier.focusRequester(buttonFocus))
        }
    }
}

// airplay glyph with a soft pulsing halo while the server is discoverable
@Composable
private fun TvBeacon(active: Boolean) {
    val transition = rememberInfiniteTransition(label = "beacon")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200), RepeatMode.Restart),
        label = "pulse",
    )
    Box(Modifier.size(128.dp), contentAlignment = Alignment.Center) {
        if (active) {
            Box(
                Modifier
                    .size(96.dp)
                    .graphicsLayer {
                        val s = 1f + pulse * 0.32f
                        scaleX = s; scaleY = s
                        alpha = (1f - pulse) * 0.5f
                    }
                    .clip(CircleShape)
                    .background(TvColors.Accent)
            )
        }
        Box(
            Modifier
                .size(96.dp)
                .clip(CircleShape)
                .background(
                    if (active) Brush.linearGradient(listOf(TvColors.AccentBright, TvColors.Accent))
                    else Brush.linearGradient(listOf(TvColors.GlassStrong, TvColors.Glass))
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Airplay, null, tint = Color.White, modifier = Modifier.size(48.dp))
        }
    }
}

// ---------------------------------------------------------------- mirroring (non-fullscreen)

@Composable
private fun TvMirroring(video: @Composable () -> Unit, onFullscreen: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocusUntilLanded(attempts = 20) }
    Box(
        Modifier
            .fillMaxSize()
            .padding(start = 48.dp, end = 48.dp, top = 8.dp, bottom = 40.dp)
            .glass(RoundedCornerShape(28.dp))
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        video()
        TvRoundButton(
            Icons.Default.Fullscreen,
            stringResource(R.string.cd_fullscreen),
            onFullscreen,
            modifier = Modifier.align(Alignment.TopEnd).padding(16.dp).focusRequester(focus),
            size = 52.dp,
            iconSize = 26.dp,
        )
    }
}

// ---------------------------------------------------------------- settings / logs

@Composable
private fun TvSubPage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    BackHandler(onBack = onBack)
    val backFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { backFocus.requestFocusUntilLanded(attempts = 20) }
    Column(
        Modifier
            .fillMaxSize()
            .padding(start = 48.dp, end = 48.dp, top = 28.dp, bottom = 28.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TvRoundButton(
                Icons.AutoMirrored.Filled.ArrowBack,
                stringResource(R.string.cd_back),
                onBack,
                modifier = Modifier.focusRequester(backFocus),
                size = 52.dp,
                iconSize = 24.dp,
            )
            Spacer(Modifier.width(20.dp))
            Text(title, color = TvColors.TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(24.dp))
        Box(
            Modifier
                .fillMaxSize()
                .glass(RoundedCornerShape(28.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // list rows / scaffolds paint surface & background: let the glass card show through
            val scheme = MaterialTheme.colorScheme
            MaterialTheme(
                colorScheme = scheme.copy(surface = Color.Transparent, background = Color.Transparent)
            ) {
                content()
            }
        }
    }
}
