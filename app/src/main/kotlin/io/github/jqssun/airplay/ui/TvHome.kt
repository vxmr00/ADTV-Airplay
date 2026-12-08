package io.github.jqssun.airplay.ui

import android.graphics.Bitmap
import android.os.SystemClock
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Airplay
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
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

// Android TV home, "Pochette" direction: flat colours from the current cover, poster-like
// title type, controls that only show up when the remote is used. No glow, glass or gradients.

private val LocalSleeve = staticCompositionLocalOf { SleevePalette.Default }

private enum class TvPage { HOME, SETTINGS, LOGS }

private enum class TvMode { IDLE, CONNECTING, NOW_PLAYING, MIRRORING }

private const val CONTROLS_TIMEOUT_MS = 8_000L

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
    val cover = if (mode == TvMode.NOW_PLAYING && page == TvPage.HOME) track.coverArt else null

    // look for a new build of the fork while the app is open (Updater throttles to every 6 h)
    val ctx = LocalContext.current
    LaunchedEffect(Unit) {
        while (true) {
            Updater.check(ctx)
            delay(30 * 60 * 1000L)
        }
    }
    var showUpdate by rememberSaveable { mutableStateOf(false) }

    // controls fade out while music plays; the first key press only brings them back
    var lastKeyAt by remember { mutableLongStateOf(0L) }
    var controlsVisible by remember { mutableStateOf(true) }
    val autoHide = mode == TvMode.NOW_PLAYING && page == TvPage.HOME
    LaunchedEffect(lastKeyAt, autoHide) {
        controlsVisible = true
        if (autoHide) {
            delay(CONTROLS_TIMEOUT_MS)
            controlsVisible = false
        }
    }

    val target = remember(cover) { sleevePaletteOf(cover) }
    val ground by animateColorAsState(target.ground, tween(700), label = "ground")
    val ink by animateColorAsState(target.ink, tween(700), label = "ink")
    val hot by animateColorAsState(target.hot, tween(700), label = "hot")
    val palette = SleevePalette(ground, ink, hot)

    CompositionLocalProvider(LocalSleeve provides palette) {
        Box(
            Modifier
                .fillMaxSize()
                .background(palette.ground)
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val reveal = autoHide && !controlsVisible && e.key in RevealKeys
                    lastKeyAt = SystemClock.uptimeMillis()
                    reveal
                }
        ) {
            when (page) {
                TvPage.HOME -> {
                    val topBar: @Composable () -> Unit = {
                        TvTopBar(
                            viewModel = viewModel,
                            mode = mode,
                            actionsVisible = controlsVisible,
                            onLogs = { page = TvPage.LOGS },
                            onSettings = { page = TvPage.SETTINGS },
                            onUpdate = { showUpdate = true },
                        )
                    }
                    when (mode) {
                        TvMode.NOW_PLAYING -> TvNowPlaying(viewModel, controlsVisible, topBar)
                        TvMode.MIRRORING -> TvMirroring(video, onFullscreen, topBar)
                        TvMode.IDLE, TvMode.CONNECTING -> TvIdle(viewModel, mode, onLocalNetwork, topBar)
                    }
                    val debugEnabled by viewModel.pref(Prefs.DEBUG_ENABLED).collectAsState()
                    val debugInfo by viewModel.debugInfo.collectAsState()
                    if (debugEnabled && connections > 0) {
                        DebugOverlay(debugInfo, Modifier.align(Alignment.BottomStart).padding(16.dp))
                    }
                    TvVolumeOverlay(viewModel, Modifier.align(Alignment.TopCenter))
                }
                TvPage.SETTINGS -> TvSubPage(stringResource(R.string.tab_settings), onBack = { page = TvPage.HOME }) {
                    SettingsScreen(viewModel)
                }
                TvPage.LOGS -> TvSubPage(stringResource(R.string.tab_logs), onBack = { page = TvPage.HOME }) {
                    LogsScreen(viewModel, showTitle = false)
                }
            }
        }
        if (showUpdate) UpdateDialog(onDismiss = { showUpdate = false })
    }
}

private val RevealKeys = setOf(
    Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight,
    Key.DirectionCenter, Key.Enter, Key.NumPadEnter,
)

// ---------------------------------------------------------------- shared layout

/** Square artwork flush to the left edge, text column on the right: the sleeve layout. */
@Composable
private fun SleeveLayout(
    art: @Composable (Modifier) -> Unit,
    topBar: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    Row(Modifier.fillMaxSize()) {
        art(
            Modifier
                .fillMaxHeight()
                .aspectRatio(1f, matchHeightConstraintsFirst = true)
        )
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(start = 44.dp, end = 40.dp, top = 30.dp, bottom = 30.dp)
        ) {
            topBar()
            Spacer(Modifier.weight(1f))
            content()
        }
    }
}

// poster title: the biggest size at which it fits in maxLines without cutting a word in two
private val PosterSizes = listOf(92.sp, 80.sp, 70.sp, 62.sp, 54.sp, 46.sp, 40.sp, 34.sp)

private fun posterStyle(size: TextUnit) = TextStyle(
    fontFamily = SleeveDisplay,
    fontWeight = FontWeight.ExtraBold,
    fontSize = size,
    lineHeight = 0.88.em,
)

private fun TextLayoutResult.breaksWords(text: String): Boolean {
    for (i in 0 until lineCount - 1) {
        val end = getLineEnd(i, visibleEnd = false)
        if (end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit()) return true
    }
    return false
}

@Composable
private fun PosterTitle(text: String, maxLines: Int = 2) {
    val p = LocalSleeve.current
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val maxWidth = constraints.maxWidth
        val style = remember(text, maxWidth, maxLines) {
            PosterSizes.map(::posterStyle).firstOrNull { st ->
                val r = measurer.measure(
                    text = AnnotatedString(text),
                    style = st,
                    maxLines = maxLines,
                    constraints = Constraints(maxWidth = maxWidth),
                )
                !r.hasVisualOverflow && !r.breaksWords(text)
            } ?: posterStyle(PosterSizes.last())
        }
        Text(text, color = p.ink, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BodyText(
    text: String,
    size: TextUnit,
    color: Color,
    weight: FontWeight = FontWeight.Normal,
    maxLines: Int = Int.MAX_VALUE,
    modifier: Modifier = Modifier,
    softWrap: Boolean = true,
) {
    Text(
        text,
        modifier = modifier,
        softWrap = softWrap,
        color = color,
        fontFamily = SleeveText,
        fontWeight = weight,
        fontSize = size,
        lineHeight = 1.3.em,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

// ---------------------------------------------------------------- controls

/** Round outlined control; focused = filled with ink. */
@Composable
private fun SleeveRoundButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    iconSize: Dp = 20.dp,
) {
    val p = LocalSleeve.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (focused) p.ink else Color.Transparent)
            .border(1.5.dp, if (focused) p.ink else p.ink.copy(alpha = 0.35f), CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = if (focused) p.onFill(p.ink) else p.ink, modifier = Modifier.size(iconSize))
    }
}

/** Text action: plain text at rest, ink block when focused. */
@Composable
private fun SleeveTextButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasis: Boolean = false,
    outlined: Boolean = false,
    size: TextUnit = 15.sp,
) {
    val p = LocalSleeve.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(3.dp)
    val rest = when {
        emphasis -> p.hot
        outlined -> p.ink
        else -> p.inkSoft
    }
    Box(
        modifier
            .clip(shape)
            .background(if (focused) p.ink else Color.Transparent)
            .then(if (outlined && !focused) Modifier.border(1.5.dp, p.ink.copy(alpha = 0.35f), shape) else Modifier)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = if (outlined) 22.dp else 10.dp, vertical = if (outlined) 12.dp else 6.dp),
    ) {
        Text(
            label,
            color = if (focused) p.onFill(p.ink) else rest,
            fontFamily = SleeveText,
            fontWeight = if (outlined || emphasis) FontWeight.SemiBold else FontWeight.Medium,
            fontSize = size,
            maxLines = 1,
            softWrap = false,
        )
    }
}

// ---------------------------------------------------------------- top bar

@Composable
private fun TvTopBar(
    viewModel: MainViewModel,
    mode: TvMode,
    actionsVisible: Boolean,
    onLogs: () -> Unit,
    onSettings: () -> Unit,
    onUpdate: () -> Unit,
) {
    val p = LocalSleeve.current
    val serverName by viewModel.pref(Prefs.SERVER_NAME).collectAsState()
    val update by Updater.state.collectAsState()
    val actionsAlpha by animateFloatAsState(if (actionsVisible) 1f else 0f, tween(300), label = "actions")

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // while playing the TV name sits here at rest and gives way to the actions on a key
        // press; on the idle screen the name is the big title instead
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (mode == TvMode.NOW_PLAYING || mode == TvMode.MIRRORING) {
                BodyText(
                    serverName.ifBlank { Prefs.SERVER_NAME.def },
                    15.sp,
                    p.inkSoft,
                    maxLines = 1,
                    modifier = Modifier.graphicsLayer { alpha = 1f - actionsAlpha },
                )
            }
            Row(
                Modifier
                    .align(Alignment.CenterEnd)
                    .graphicsLayer { alpha = actionsAlpha },
                verticalAlignment = Alignment.CenterVertically,
            ) {
            if (update.pendingInfo() != null) {
                SleeveTextButton(stringResource(R.string.update_available_short), onUpdate, emphasis = true)
                Spacer(Modifier.width(6.dp))
            }
            SleeveTextButton(stringResource(R.string.tab_logs), onLogs)
            Spacer(Modifier.width(6.dp))
            SleeveTextButton(stringResource(R.string.tab_settings), onSettings)
            }
        }
        Spacer(Modifier.width(18.dp))
        TvClock()
    }
}

// system time format (12/24 h follows the TV setting), refreshed on the minute
@Composable
private fun TvClock() {
    val p = LocalSleeve.current
    val ctx = LocalContext.current
    val format = remember(ctx) { DateFormat.getTimeFormat(ctx) }
    var now by remember { mutableStateOf(format.format(Date())) }
    LaunchedEffect(format) {
        while (true) {
            now = format.format(Date())
            delay(60_000L - System.currentTimeMillis() % 60_000L + 50)
        }
    }
    BodyText(now, 15.sp, p.inkSoft, maxLines = 1, softWrap = false)
}

// ---------------------------------------------------------------- now playing

private data class PlayerSnapshot(val positionMs: Long = 0, val durationMs: Long = 0, val playing: Boolean = false)

@Composable
private fun TvNowPlaying(viewModel: MainViewModel, controlsVisible: Boolean, topBar: @Composable () -> Unit) {
    val p = LocalSleeve.current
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
    val controlsAlpha by animateFloatAsState(if (controlsVisible) 1f else 0f, tween(300), label = "controls")

    SleeveLayout(
        art = { m -> SleeveArt(track.coverArt, m) },
        topBar = topBar,
    ) {
        PosterTitle(track.title.ifEmpty { stringResource(R.string.unknown_track) })
        if (track.artist.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            BodyText(track.artist, 24.sp, p.hot, FontWeight.SemiBold, maxLines = 1)
        }
        if (track.album.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            BodyText(track.album, 17.sp, p.inkSoft, maxLines = 1)
        }
        Spacer(Modifier.height(30.dp))
        if (player != null) {
            Row(
                Modifier.graphicsLayer { alpha = controlsAlpha },
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SleeveTransport(player, snap.playing, playFocus)
            }
        }
        Spacer(Modifier.height(24.dp))
        SleeveProgress(snap.positionMs, snap.durationMs)
    }
}

@Composable
private fun SleeveTransport(player: Player, playing: Boolean, playFocus: FocusRequester) {
    SleeveRoundButton(
        Icons.Default.SkipPrevious,
        stringResource(R.string.cd_previous),
        onClick = { player.seekToPrevious() },
    )
    SleeveRoundButton(
        if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
        stringResource(R.string.cd_play_pause),
        onClick = { if (player.playWhenReady) player.pause() else player.play() },
        modifier = Modifier.focusRequester(playFocus),
        iconSize = 22.dp,
    )
    SleeveRoundButton(
        Icons.Default.SkipNext,
        stringResource(R.string.cd_next),
        onClick = { player.seekToNext() },
    )
}

// the cover, printed edge to edge: no corners, no shadow
@Composable
private fun SleeveArt(cover: Bitmap?, modifier: Modifier) {
    val p = LocalSleeve.current
    Crossfade(targetState = cover, animationSpec = tween(500), modifier = modifier, label = "cover") { bmp ->
        if (bmp != null) {
            val image = remember(bmp) { bmp.asImageBitmap() }
            Image(
                bitmap = image,
                contentDescription = stringResource(R.string.cd_cover_art),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(Modifier.fillMaxSize().background(p.hot), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.MusicNote, null, tint = p.ground, modifier = Modifier.fillMaxSize(0.38f))
            }
        }
    }
}

@Composable
private fun SleeveProgress(positionMs: Long, durationMs: Long) {
    val p = LocalSleeve.current
    val known = durationMs > 0
    val fraction = if (known) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        BodyText(formatTrackTime(positionMs), 14.sp, p.inkSoft)
        BodyText(if (known) formatTrackTime(durationMs) else "–:––", 14.sp, p.inkSoft)
    }
    Spacer(Modifier.height(8.dp))
    Box(Modifier.fillMaxWidth().height(3.dp).background(p.inkFaint)) {
        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(p.hot))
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
private fun TvIdle(viewModel: MainViewModel, mode: TvMode, onLocalNetwork: () -> Unit, topBar: @Composable () -> Unit) {
    val p = LocalSleeve.current
    val state by viewModel.serverState.collectAsState()
    val localNetwork by viewModel.localNetwork.collectAsState()
    val serverName by viewModel.pref(Prefs.SERVER_NAME).collectAsState()
    val grant = state != ServerState.RUNNING && localNetwork != LocalNetworkAccess.GRANTED
    val name = serverName.ifBlank { Prefs.SERVER_NAME.def }
    val ready = !grant && state == ServerState.RUNNING && mode == TvMode.IDLE

    // when ready, the big title is the name to pick on the iPhone
    val (title, body) = when {
        grant -> stringResource(R.string.local_network_label) to stringResource(R.string.local_network_desc)
        state == ServerState.STOPPED -> stringResource(R.string.server_stopped) to stringResource(R.string.tv_stopped_hint)
        state == ServerState.ERROR -> stringResource(R.string.error_starting_server) to stringResource(R.string.tv_error_hint)
        mode == TvMode.CONNECTING -> stringResource(R.string.tv_connecting) to stringResource(R.string.waiting_for_playback)
        else -> name to stringResource(R.string.tv_pick_this_screen)
    }

    val buttonFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { buttonFocus.requestFocusUntilLanded(attempts = 20) }

    SleeveLayout(
        art = { m ->
            Box(
                m.background(if (ready || mode == TvMode.CONNECTING) p.hot else p.inkFaint),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.Airplay,
                    contentDescription = null,
                    tint = if (ready || mode == TvMode.CONNECTING) p.ground else p.inkSoft,
                    modifier = Modifier.fillMaxSize(0.42f),
                )
            }
        },
        topBar = topBar,
    ) {
        val status = when {
            grant -> null
            state == ServerState.RUNNING && mode == TvMode.IDLE -> stringResource(R.string.tv_status_ready)
            else -> null
        }
        if (status != null) {
            BodyText(status, 17.sp, p.hot, FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
        }
        PosterTitle(title)
        Spacer(Modifier.height(18.dp))
        BodyText(body, 20.sp, p.ink.copy(alpha = 0.8f), modifier = Modifier.widthIn(max = 420.dp))
        Spacer(Modifier.height(30.dp))

        val settings = localNetwork == LocalNetworkAccess.SETTINGS
        val (label, action) = when {
            grant -> (if (settings) R.string.btn_open_settings else R.string.btn_allow) to onLocalNetwork
            state == ServerState.RUNNING -> R.string.btn_stop to viewModel::stopServer
            else -> R.string.btn_start to viewModel::startServer
        }
        SleeveTextButton(
            stringResource(label),
            action,
            modifier = Modifier.focusRequester(buttonFocus),
            outlined = true,
            size = 18.sp,
        )
        Spacer(Modifier.height(12.dp))
    }
}

// ---------------------------------------------------------------- mirroring (non-fullscreen)

@Composable
private fun TvMirroring(video: @Composable () -> Unit, onFullscreen: () -> Unit, topBar: @Composable () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocusUntilLanded(attempts = 20) }
    Column(Modifier.fillMaxSize().padding(start = 44.dp, end = 40.dp, top = 30.dp, bottom = 30.dp)) {
        topBar()
        Spacer(Modifier.height(20.dp))
        Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black), contentAlignment = Alignment.Center) {
            video()
        }
        Spacer(Modifier.height(16.dp))
        SleeveTextButton(
            stringResource(R.string.cd_fullscreen),
            onFullscreen,
            modifier = Modifier.focusRequester(focus),
            outlined = true,
        )
    }
}

// ---------------------------------------------------------------- volume overlay

// a flat ink strip with the sender's volume, for a moment, whenever the iPhone changes it
@Composable
private fun TvVolumeOverlay(viewModel: MainViewModel, modifier: Modifier = Modifier) {
    val p = LocalSleeve.current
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
        enter = fadeIn(tween(120)),
        exit = fadeOut(tween(300)),
        modifier = modifier,
    ) {
        val v = (shown ?: last ?: 0f).coerceIn(0f, 1f)
        val onInk = p.onFill(p.ink)
        Row(
            Modifier
                .padding(top = 24.dp)
                .width(400.dp)
                .background(p.ink)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BodyText(stringResource(R.string.volume_label), 16.sp, onInk, FontWeight.SemiBold)
            Spacer(Modifier.width(16.dp))
            Box(Modifier.weight(1f).height(4.dp).background(onInk.copy(alpha = 0.2f))) {
                Box(Modifier.fillMaxWidth(v).fillMaxHeight().background(onInk))
            }
            Spacer(Modifier.width(16.dp))
            BodyText("${(v * 100).roundToInt()}", 18.sp, onInk, FontWeight.SemiBold)
        }
    }
}

// ---------------------------------------------------------------- settings / logs

@Composable
private fun TvSubPage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    val p = LocalSleeve.current
    BackHandler(onBack = onBack)
    val backFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { backFocus.requestFocusUntilLanded(attempts = 20) }
    Column(Modifier.fillMaxSize().padding(start = 44.dp, end = 44.dp, top = 28.dp, bottom = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SleeveRoundButton(
                Icons.AutoMirrored.Filled.ArrowBack,
                stringResource(R.string.cd_back),
                onBack,
                modifier = Modifier.focusRequester(backFocus),
            )
            Spacer(Modifier.width(20.dp))
            Text(
                title,
                color = p.ink,
                style = TextStyle(fontFamily = SleeveDisplay, fontWeight = FontWeight.ExtraBold, fontSize = 52.sp, lineHeight = 1.em),
            )
        }
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxSize()) {
            // list rows / scaffolds paint surface & background: keep the flat sleeve ground
            val scheme = MaterialTheme.colorScheme
            MaterialTheme(
                colorScheme = scheme.copy(surface = Color.Transparent, background = Color.Transparent),
                typography = MaterialTheme.typography,
            ) {
                content()
            }
        }
    }
}
