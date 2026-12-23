/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.ui.screens.online

import android.content.Context
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import dev.asfakul.yumeiro.R
import dev.asfakul.yumeiro.l10n.tr
import dev.asfakul.yumeiro.online.meta.TitleFacts
import dev.asfakul.yumeiro.player.VideoPrefs
import dev.asfakul.yumeiro.stream.StreamRequest
import dev.asfakul.yumeiro.ui.components.Icon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * 22-Dec item 11: the title page's background trailer, the way Netflix, Prime Video and Nuvio do it. The real
 * backdrop shows first; after [DELAY_MS] the title's YouTube trailer (login-free extractor, 480p at most) starts
 * muted behind the gradient and fades in on its first frame. It never takes audio focus while muted (music keeps
 * playing), pauses when the app leaves the screen, is released with the page, and follows Settings → Quality and
 * audio → Trailers on title pages (Wi-Fi only by default).
 */
object HeroTrailers {
    const val DELAY_MS = 1_000L
    const val MAX_HEIGHT = 480
    private const val FADE_MS = 600

    fun allowed(mode: VideoPrefs.HeroTrailer, unmetered: Boolean): Boolean = when (mode) {
        VideoPrefs.HeroTrailer.OFF -> false
        VideoPrefs.HeroTrailer.ALWAYS -> true
        VideoPrefs.HeroTrailer.WIFI -> unmetered
    }

    /** The trailer to play: a YouTube one, an official "Trailer" before teasers and clips. */
    fun pick(trailers: List<TitleFacts.Trailer>): TitleFacts.Trailer? {
        val yt = trailers.filter { TitleFacts.youTubeId(it.url) != null }
        return yt.firstOrNull { it.name.contains("trailer", ignoreCase = true) } ?: yt.firstOrNull()
    }

    /** Tests: the stream for a trailer without YouTube; and the network kind. */
    @androidx.annotation.VisibleForTesting @Volatile var resolveForTest: (suspend (TitleFacts.Trailer) -> StreamRequest?)? = null
    @androidx.annotation.VisibleForTesting @Volatile var unmeteredForTest: Boolean? = null

    /** Tests: when the last trailer was asked for, ms after its page's hero appeared (-1 = none yet). */
    @Volatile var lastStartAfterMs: Long = -1L; internal set

    internal fun unmetered(context: Context): Boolean = unmeteredForTest ?: run {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        cm?.activeNetwork != null && cm?.isActiveNetworkMetered == false
    }

    internal suspend fun resolve(context: Context, t: TitleFacts.Trailer): StreamRequest? {
        val test = resolveForTest
        val id = TitleFacts.youTubeId(t.url)
        return when {
            test != null -> test(t)
            id == null -> null
            else -> runCatching { dev.asfakul.yumeiro.youtube.YouTubeStreams.videoRequest(context, id, MAX_HEIGHT) }.getOrNull()
        }
    }

    /** A muted, looping player for [req] (no audio focus: the user's music keeps playing). */
    internal fun player(context: Context, req: StreamRequest, name: String, onFrame: (Boolean) -> Unit): ExoPlayer {
        dev.asfakul.yumeiro.stream.StreamRepository.register(req)
        val p = dev.asfakul.yumeiro.stream.StreamMediaFactory.createPlayer(context, req.url)
        p.setAudioAttributes(muteAttributes, false)
        p.volume = 0f
        p.repeatMode = Player.REPEAT_MODE_ONE
        p.addListener(object : Player.Listener {
            override fun onRenderedFirstFrame() = onFrame(true)
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) = onFrame(false)
        })
        dev.asfakul.yumeiro.stream.StreamMediaFactory.setMedia(p, req.url, title = name)
        p.prepare()
        p.playWhenReady = true
        return p
    }

    /** Sound on: a video like any other (takes audio focus); muted: none. */
    internal fun setMuted(p: ExoPlayer, muted: Boolean) {
        p.setAudioAttributes(muteAttributes, !muted)
        p.volume = if (muted) 0f else 1f
    }

    internal val fade = tween<Float>(FADE_MS)
}

private val muteAttributes = androidx.media3.common.AudioAttributes.Builder()
    .setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()

/** The trailer layer of the backdrop (tag "hero_trailer", state "playing" once its first frame is drawn). */
@Composable
internal fun HeroTrailer(trailers: List<TitleFacts.Trailer>, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    remember(context) { VideoPrefs.init(context); VideoPrefs }
    val mode by VideoPrefs.heroTrailer.collectAsState()
    val trailer = remember(trailers) { HeroTrailers.pick(trailers) } ?: return
    if (mode == VideoPrefs.HeroTrailer.OFF) return
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    var framed by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(true) }
    val shownAt = remember { android.os.SystemClock.elapsedRealtime() }
    LaunchedEffect(trailer.url, mode) {
        // The real poster / backdrop first; a wall-clock second (not the frame clock, which a test may fast-forward).
        withContext(Dispatchers.Default) { delay(HeroTrailers.DELAY_MS) }
        if (HeroTrailers.allowed(mode, HeroTrailers.unmetered(context))) {
            HeroTrailers.lastStartAfterMs = android.os.SystemClock.elapsedRealtime() - shownAt
            val req = withContext(Dispatchers.IO) { HeroTrailers.resolve(context, trailer) }
            // ExoPlayer lives on the main thread; never build it on whatever thread the effect resumed on.
            if (req != null) withContext(Dispatchers.Main.immediate) { player = HeroTrailers.player(context, req, trailer.name) { framed = it } }
        }
    }
    DisposableEffect(Unit) { onDispose { player?.release(); player = null } }
    PauseWhenStopped(player)
    player?.let { p ->
        TrailerSurface(p, framed, modifier)
        if (framed) HeroTrailerSound(muted) { muted = !muted; HeroTrailers.setMuted(p, muted) }
    }
}

/** Pauses [player] while the app is off screen, plays it again on return. */
@Composable
private fun PauseWhenStopped(player: ExoPlayer?) {
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, player) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_STOP) player?.pause() else if (e == Lifecycle.Event.ON_START) player?.play()
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
}

/** The video (TextureView, so it follows the hero's scale and clip), faded in on its first frame. */
@Composable
private fun TrailerSurface(p: ExoPlayer, framed: Boolean, modifier: Modifier) {
    val alpha by animateFloatAsState(if (framed) 1f else 0f, HeroTrailers.fade, label = "hero_trailer")
    Box(modifier.semantics { stateDescription = if (framed) "playing" else "loading" }.testTag("hero_trailer")) {
        AndroidView(
            factory = { ctx ->
                (android.view.LayoutInflater.from(ctx).inflate(R.layout.yumeiro_player_view, null) as PlayerView).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                }
            },
            update = { v -> if (v.player !== p) v.player = p },
            onRelease = { v -> v.player = null },
            modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha },
        )
    }
}

/** The trailer's sound toggle (tag "hero_trailer_sound"); placed by the hero. */
@Composable
private fun HeroTrailerSound(muted: Boolean, onToggle: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        IconButton(
            onClick = onToggle,
            // Under the top-right buttons (My List, tracking), clear of the logo and the title below.
            modifier = Modifier.align(androidx.compose.ui.Alignment.TopEnd).statusBarsPadding().padding(top = 60.dp, end = 8.dp).size(36.dp).clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.45f)).testTag("hero_trailer_sound"),
        ) {
            Icon(
                if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                if (muted) tr(R.string.r70_trailer_sound_on, "Turn the trailer sound on") else tr(R.string.r70_trailer_sound_off, "Mute the trailer"),
                tint = Color.White,
            )
        }
    }
}
