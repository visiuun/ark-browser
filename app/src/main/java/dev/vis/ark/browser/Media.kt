package dev.vis.ark.browser

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import org.json.JSONObject
import org.mozilla.geckoview.GeckoSession
import java.util.Locale
import org.mozilla.geckoview.MediaSession as GeckoMedia

/**
 * Web media (the Media Session API, plus any playing <audio>/<video>) on Android's media controls:
 * the notification, the lock screen, Bluetooth headset buttons, Android Auto and smart watches.
 * While something plays, a foreground service keeps it going with the screen off or Ark in the background.
 */
object Media {
    private const val TAG = "ArkMedia"
    const val CHANNEL = "media"
    const val NOTIFICATION_ID = 7_007

    private lateinit var ctx: Context
    private var session: android.media.session.MediaSession? = null

    private var tab: Tab? = null
    private var gecko: GeckoMedia? = null
    private var features = 0L
    private var title = ""
    private var artist = ""
    private var album = ""
    private var art: Bitmap? = null
    private var playing = false
    private var position = PlaybackState.PLAYBACK_POSITION_UNKNOWN
    private var duration = -1L
    private var rate = 1f
    /** The foreground service is up (started once per playback, then only its notification is updated). */
    private var serviceUp = false

    // ---- Read aloud (reading mode + Android TextToSpeech)
    private var reading = false
    private var readPaused = false
    private var readFinished = false
    private var ttsTab: Tab? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsChunks: List<String> = emptyList()
    private var speechIndex = 0
    private var readTitle = ""
    private var readHost = ""
    /** Bumped on every (re)start so callbacks from a stopped queue are ignored. */
    private var ttsGen = 0

    // Audio focus, as every other browser and media app does: pause for calls and other players, duck for
    // navigation prompts, and resume after a short interruption that paused us.
    private var focus: AudioFocusRequest? = null
    private var pausedForFocus = false
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                pausedForFocus = false
                if (reading) pauseReading() else if (playing) gecko?.pause()
                abandonFocus()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ->
                if (reading && !readPaused) { pausedForFocus = true; pauseReading() }
                else if (!reading && playing) { pausedForFocus = true; gecko?.pause() }
            AudioManager.AUDIOFOCUS_GAIN ->
                if (pausedForFocus) {
                    pausedForFocus = false
                    if (reading) resumeReading() else gecko?.play()
                }
        }
    }

    private fun requestFocus() {
        if (focus != null) return
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener(focusListener)
            .build()
        if (runCatching { am.requestAudioFocus(req) }.getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_FAILED) != AudioManager.AUDIOFOCUS_REQUEST_FAILED) focus = req
    }

    private fun abandonFocus() {
        val f = focus ?: return
        focus = null
        runCatching { ctx.getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(f) }
    }

    fun init(c: Context) {
        if (::ctx.isInitialized) return
        ctx = c.applicationContext
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Playing media", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        }
    }

    private fun androidSession(): android.media.session.MediaSession {
        session?.let { return it }
        val s = android.media.session.MediaSession(ctx, "Ark")
        s.setCallback(object : android.media.session.MediaSession.Callback() {
            override fun onPlay() { play() }
            override fun onPause() { pause() }
            override fun onStop() { stop() }
            override fun onSkipToNext() { if (reading) skipReading(1) else gecko?.nextTrack() }
            override fun onSkipToPrevious() { if (reading) skipReading(-1) else gecko?.previousTrack() }
            override fun onFastForward() { if (reading) skipReading(1) else gecko?.seekForward() }
            override fun onRewind() { if (reading) skipReading(-1) else gecko?.seekBackward() }
            override fun onSeekTo(pos: Long) {
                if (reading) speakFrom(pos.toInt()) else gecko?.seekTo(pos / 1000.0, true)
            }
        })
        val open = Intent(ctx, dev.vis.ark.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        s.setSessionActivity(PendingIntent.getActivity(ctx, 1, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        session = s
        return s
    }

    fun delegate(t: Tab) = object : GeckoMedia.Delegate {
        override fun onActivated(s: GeckoSession, m: GeckoMedia) {
            tab = t; gecko = m
            title = t.title; artist = hostOf(t.url); album = ""; art = null
        }

        override fun onDeactivated(s: GeckoSession, m: GeckoMedia) {
            if (gecko === m) {
                if (reading) { gecko = null; pausedForFocus = false } else release()
            }
        }

        override fun onMetadata(s: GeckoSession, m: GeckoMedia, meta: GeckoMedia.Metadata) {
            if (gecko !== m) { tab = t; gecko = m }
            title = meta.title?.takeIf { it.isNotBlank() } ?: t.title
            artist = meta.artist?.takeIf { it.isNotBlank() } ?: hostOf(t.url)
            album = meta.album.orEmpty()
            art = null
            update()
            meta.artwork?.getBitmap(512)?.accept({ bmp -> if (gecko === m) { art = bmp; update() } }, { })
        }

        override fun onFeatures(s: GeckoSession, m: GeckoMedia, f: Long) { features = f; update() }

        override fun onPlay(s: GeckoSession, m: GeckoMedia) {
            if (reading) stopReading()
            tab = t; gecko = m; playing = true; pausedForFocus = false
            requestFocus()
            if (title.isBlank()) title = t.title
            if (artist.isBlank()) artist = hostOf(t.url)
            update()
        }

        override fun onPause(s: GeckoSession, m: GeckoMedia) {
            if (gecko !== m) return
            playing = false
            if (!pausedForFocus) abandonFocus()
            update()
        }
        override fun onStop(s: GeckoSession, m: GeckoMedia) {
            if (gecko === m) { if (reading) gecko = null else release() }
        }

        override fun onPositionState(s: GeckoSession, m: GeckoMedia, st: GeckoMedia.PositionState) {
            if (gecko !== m) return
            position = (st.position * 1000).toLong()
            duration = if (st.duration.isFinite() && st.duration > 0) (st.duration * 1000).toLong() else -1L
            rate = st.playbackRate.toFloat()
            update()
        }
    }

    /** A tab is closing: drop its controls. */
    fun tabClosed(t: Tab) {
        if (tab === t) release()
        if (ttsTab === t) stopReading()
    }

    /**
     * Whether [t] must stay alive for its media: always while it plays and (unless memory is short,
     * [pressure]) while it's paused with something still loaded to resume. A page being read aloud
     * stays awake too.
     */
    fun holds(t: Tab, pressure: Boolean): Boolean =
        (ttsTab === t && reading) || (tab === t && (playing || pausedForFocus || (!pressure && gecko != null)))

    // ---------------------------------------------------------------- read aloud

    fun isReading(t: Tab? = null): Boolean = reading && (t == null || ttsTab === t)

    /**
     * Reads [text] aloud through Android's TextToSpeech, using the same MediaSession and foreground
     * service as web media: the lock screen, headset buttons and the notification control it.
     */
    fun readAloud(c: Context, t: Tab, title: String, host: String, text: String): Boolean {
        init(c)
        val chunks = sentenceChunks(text)
        if (chunks.isEmpty()) return false
        if (reading) stopReading()
        // One sound source at a time: a video or music player keeps its position and pauses.
        if (playing) gecko?.pause()
        ttsTab = t
        readTitle = title.ifBlank { t.displayTitle }
        readHost = host
        art = null
        ttsChunks = chunks
        speechIndex = 0
        readPaused = false
        readFinished = false
        reading = true
        requestFocus()
        if (tts == null) {
            tts = TextToSpeech(ctx) { status ->
                if (!::ctx.isInitialized) return@TextToSpeech
                if (status != TextToSpeech.SUCCESS) { failRead("Text-to-speech isn't available"); return@TextToSpeech }
                val engine = tts ?: return@TextToSpeech
                var lang = runCatching { engine.setLanguage(Locale.getDefault()) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
                if (lang == TextToSpeech.LANG_MISSING_DATA || lang == TextToSpeech.LANG_NOT_SUPPORTED) {
                    lang = runCatching { engine.setLanguage(Locale.US) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
                }
                if (lang == TextToSpeech.LANG_MISSING_DATA || lang == TextToSpeech.LANG_NOT_SUPPORTED) {
                    failRead("No voice is installed for this language")
                    return@TextToSpeech
                }
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        if (!reading) return
                        val p = utteranceId?.removePrefix("ark-")?.split('-') ?: return
                        if (p.size != 2 || p[0].toIntOrNull() != ttsGen) return
                        val i = p[1].toIntOrNull() ?: return
                        speechIndex = i.coerceIn(0, ttsChunks.lastIndex.coerceAtLeast(0))
                        readFinished = false
                        update()
                    }

                    override fun onDone(utteranceId: String?) {
                        if (!reading) return
                        val p = utteranceId?.removePrefix("ark-")?.split('-') ?: return
                        if (p.size != 2 || p[0].toIntOrNull() != ttsGen) return
                        val i = p[1].toIntOrNull() ?: return
                        if (i >= ttsChunks.lastIndex) {
                            readFinished = true
                            readPaused = true
                            speechIndex = 0
                            abandonFocus()
                            update()
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { if (reading) failRead("Text-to-speech stopped") }
                })
                ttsReady = true
                if (reading && !readPaused) speakFrom(0) else update()
            }
            update()
        } else {
            ttsReady = true
            speakFrom(0)
        }
        if (reading) t.send(JSONObject().put("type", "tts").put("on", true))
        return true
    }

    private fun sentenceChunks(text: String): List<String> {
        val clean = text.replace(Regex("\\s+"), " ").trim()
        if (clean.isEmpty()) return emptyList()
        val out = ArrayList<String>()
        val sb = StringBuilder()
        for (sentence in Regex("(?<=[.!?…])\\s+").split(clean)) {
            if (sentence.isBlank()) continue
            if (sb.isNotEmpty() && sb.length + sentence.length > 320) {
                out += sb.toString().trim()
                sb.clear()
            }
            if (sentence.length > 900) {
                // A wall of text with no punctuation: split it so pause/seek still works.
                if (sb.isNotBlank()) { out += sb.toString().trim(); sb.clear() }
                sentence.chunked(600).forEach { part -> if (part.isNotBlank()) out += part.trim() }
            } else {
                if (sb.isNotEmpty()) sb.append(' ')
                sb.append(sentence)
            }
        }
        if (sb.isNotBlank()) out += sb.toString().trim()
        return out.filter { it.isNotBlank() }
    }

    private fun speakFrom(index: Int) {
        if (!reading) return
        readFinished = false
        if (!ttsReady) { speechIndex = index.coerceAtLeast(0); update(); return }
        val engine = tts ?: return
        if (ttsChunks.isEmpty()) return
        speechIndex = index.coerceIn(0, ttsChunks.lastIndex)
        readPaused = false
        val gen = ++ttsGen
        val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1f) }
        runCatching { engine.stop() }
        runCatching {
            engine.speak(ttsChunks[speechIndex], TextToSpeech.QUEUE_FLUSH, params, "ark-$gen-$speechIndex")
            for (i in speechIndex + 1 until ttsChunks.size) {
                engine.speak(ttsChunks[i], TextToSpeech.QUEUE_ADD, params, "ark-$gen-$i")
            }
        }.onFailure { failRead("Text-to-speech stopped") }
        requestFocus()
        update()
    }

    private fun pauseReading() {
        if (!reading) return
        readPaused = true
        runCatching { tts?.stop() }
        if (!pausedForFocus) abandonFocus()
        update()
    }

    private fun resumeReading() {
        if (!reading) return
        readPaused = false
        readFinished = false
        requestFocus()
        if (ttsReady) speakFrom(speechIndex) else update()
    }

    private fun skipReading(delta: Int) {
        if (!reading || ttsChunks.isEmpty()) return
        speakFrom((speechIndex + delta).coerceIn(0, ttsChunks.lastIndex))
    }

    /** Stops reading aloud. With [only] set, does nothing when another tab is being read. */
    fun stopReading(only: Tab? = null) {
        if (only != null && ttsTab !== only) return
        val wasReading = reading
        val t = ttsTab
        reading = false
        readPaused = false
        readFinished = false
        ttsReady = false
        ttsGen++
        runCatching { tts?.stop() }
        ttsChunks = emptyList()
        speechIndex = 0
        readTitle = ""
        readHost = ""
        ttsTab = null
        if (!pausedForFocus) abandonFocus()
        pausedForFocus = false
        t?.send(JSONObject().put("type", "tts").put("on", false))
        if (wasReading) update()
    }

    private fun failRead(message: String) {
        reading = false; readPaused = false; readFinished = false; ttsReady = false
        ttsChunks = emptyList(); speechIndex = 0; ttsGen++
        runCatching { tts?.stop() }
        val t = ttsTab
        ttsTab = null
        abandonFocus()
        t?.send(JSONObject().put("type", "tts").put("on", false))
        dev.vis.ark.browser.Browser.host?.snack(message)
        update()
    }

    private fun play() { if (reading) resumeReading() else gecko?.play() }
    private fun pause() { if (reading) pauseReading() else gecko?.pause() }
    private fun stop() { if (reading) stopReading() else { gecko?.pause(); release() } }

    private fun hostOf(u: String) = runCatching { android.net.Uri.parse(u).host?.removePrefix("www.") }.getOrNull().orEmpty()

    private fun has(f: Long) = features and f != 0L

    private fun update() {
        if (!::ctx.isInitialized) return
        if (reading) { updateReading(); return }
        if (gecko == null) { release(); return }
        val s = androidSession()
        var actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP
        if (has(GeckoMedia.Feature.NEXT_TRACK)) actions = actions or PlaybackState.ACTION_SKIP_TO_NEXT
        if (has(GeckoMedia.Feature.PREVIOUS_TRACK)) actions = actions or PlaybackState.ACTION_SKIP_TO_PREVIOUS
        if (has(GeckoMedia.Feature.SEEK_TO) || duration > 0) actions = actions or PlaybackState.ACTION_SEEK_TO
        if (has(GeckoMedia.Feature.SEEK_FORWARD)) actions = actions or PlaybackState.ACTION_FAST_FORWARD
        if (has(GeckoMedia.Feature.SEEK_BACKWARD)) actions = actions or PlaybackState.ACTION_REWIND
        s.setPlaybackState(
            PlaybackState.Builder().setActions(actions)
                .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, position, if (playing) rate else 0f)
                .build(),
        )
        val md = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, album)
        if (duration > 0) md.putLong(MediaMetadata.METADATA_KEY_DURATION, duration)
        art?.let { md.putBitmap(MediaMetadata.METADATA_KEY_ART, it) }
        s.setMetadata(md.build())
        s.isActive = true

        // Start the service once when playback begins; after that (position ticks, pause, metadata) just update
        // its notification. Starting a foreground service on every tick risked Android killing Ark when one
        // start came while Ark was in the background.
        if (playing && !serviceUp) {
            runCatching { ctx.startForegroundService(Intent(ctx, MediaService::class.java)) }
                .onSuccess { serviceUp = true }
                .onFailure { Log.w(TAG, "couldn't start media service", it); notifyOnly() }
        } else if (!playing && serviceUp) {
            // Paused: let the service leave the foreground (the notification stays, and can be swiped away).
            runCatching { ctx.startService(Intent(ctx, MediaService::class.java)) }.onFailure { notifyOnly() }
        } else notifyOnly()
    }

    private fun updateReading() {
        val s = androidSession()
        val actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_STOP or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or
            PlaybackState.ACTION_SEEK_TO
        s.setPlaybackState(
            PlaybackState.Builder().setActions(actions)
                .setState(if (readPaused) PlaybackState.STATE_PAUSED else PlaybackState.STATE_PLAYING, speechIndex.toLong(), if (readPaused) 0f else 1f)
                .build(),
        )
        val md = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, readTitle)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, readHost)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, if (readFinished) "Finished" else "Read aloud")
            .putLong(MediaMetadata.METADATA_KEY_DURATION, ttsChunks.size.toLong())
        s.setMetadata(md.build())
        s.isActive = true
        if (!readPaused && !serviceUp) {
            runCatching { ctx.startForegroundService(Intent(ctx, MediaService::class.java)) }
                .onSuccess { serviceUp = true }
                .onFailure { Log.w(TAG, "couldn't start read-aloud service", it); notifyOnly() }
        } else if (readPaused && serviceUp) {
            runCatching { ctx.startService(Intent(ctx, MediaService::class.java)) }.onFailure { notifyOnly() }
        } else notifyOnly()
    }

    private fun notifyOnly() {
        if (!::ctx.isInitialized) return
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification()) }
    }

    private fun action(icon: Int, label: String, code: String): Notification.Action {
        val i = Intent(ctx, MediaService::class.java).setAction(code)
        val pi = PendingIntent.getService(ctx, code.hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(ctx, icon), label, pi).build()
    }

    fun notification(): Notification {
        val s = androidSession()
        if (reading) return readingNotification(s)
        val acts = mutableListOf<Notification.Action>()
        if (has(GeckoMedia.Feature.PREVIOUS_TRACK)) acts += action(android.R.drawable.ic_media_previous, "Previous", "prev")
        acts += if (playing) action(android.R.drawable.ic_media_pause, "Pause", "pause") else action(android.R.drawable.ic_media_play, "Play", "play")
        if (has(GeckoMedia.Feature.NEXT_TRACK)) acts += action(android.R.drawable.ic_media_next, "Next", "next")
        val compact = IntArray(acts.size) { it }.take(3).toIntArray()
        val b = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(dev.vis.ark.R.drawable.ic_stat_ark)
            .setContentTitle(title)
            .setContentText(artist)
            .setLargeIcon(art)
            .setOngoing(playing)
            .setVisibility(if (tab?.private == true) Notification.VISIBILITY_PRIVATE else Notification.VISIBILITY_PUBLIC)
            .setContentIntent(s.controller.sessionActivity)
            .setDeleteIntent(PendingIntent.getService(ctx, 9, Intent(ctx, MediaService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE))
            .setStyle(Notification.MediaStyle().setMediaSession(s.sessionToken).setShowActionsInCompactView(*compact))
        acts.forEach { b.addAction(it) }
        return b.build()
    }

    private fun readingNotification(s: android.media.session.MediaSession): Notification {
        val acts = mutableListOf<Notification.Action>()
        acts += action(android.R.drawable.ic_media_previous, "Previous sentence", "prev")
        acts += if (readPaused) action(android.R.drawable.ic_media_play, "Play", "play")
        else action(android.R.drawable.ic_media_pause, "Pause", "pause")
        acts += action(android.R.drawable.ic_media_next, "Next sentence", "next")
        val compact = IntArray(acts.size) { it }.take(3).toIntArray()
        val position = when {
            readFinished -> "Finished · tap Play to listen again"
            ttsChunks.isEmpty() -> "Read aloud"
            else -> "${speechIndex + 1} of ${ttsChunks.size} · Read aloud"
        }
        val b = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(dev.vis.ark.R.drawable.ic_stat_ark)
            .setContentTitle(readTitle)
            .setContentText(if (readHost.isBlank()) position else "$position · $readHost")
            .setOngoing(!readPaused)
            .setVisibility(if (ttsTab?.private == true) Notification.VISIBILITY_PRIVATE else Notification.VISIBILITY_PUBLIC)
            .setContentIntent(s.controller.sessionActivity)
            .setDeleteIntent(PendingIntent.getService(ctx, 9, Intent(ctx, MediaService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE))
            .setStyle(Notification.MediaStyle().setMediaSession(s.sessionToken).setShowActionsInCompactView(*compact))
        acts.forEach { b.addAction(it) }
        return b.build()
    }

    fun handle(action: String?) {
        if (reading) {
            when (action) {
                "play" -> resumeReading()
                "pause" -> pauseReading()
                "next" -> skipReading(1)
                "prev" -> skipReading(-1)
                "stop" -> stopReading()
            }
            return
        }
        when (action) {
            "play" -> gecko?.play()
            "pause" -> gecko?.pause()
            "next" -> gecko?.nextTrack()
            "prev" -> gecko?.previousTrack()
            "stop" -> { gecko?.pause(); release() }
        }
    }

    val isPlaying get() = (reading && !readPaused) || (playing && gecko != null)

    /** The service stopped being in the foreground (paused) or was stopped. */
    fun serviceStopped() { serviceUp = false }

    private fun release() {
        // Web media went away while a page is being read aloud: keep the session for the speech.
        if (reading) {
            playing = false; gecko = null; tab = null
            return
        }
        abandonFocus(); pausedForFocus = false; serviceUp = false
        playing = false; gecko = null; tab = null; features = 0; art = null; position = PlaybackState.PLAYBACK_POSITION_UNKNOWN; duration = -1
        session?.run { isActive = false; release() }
        session = null
        if (::ctx.isInitialized) {
            runCatching { ctx.stopService(Intent(ctx, MediaService::class.java)) }
            runCatching { ctx.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID) }
        }
    }
}

/** Keeps web audio/video playing while Ark is in the background, with the media notification on top. */
class MediaService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Media.init(this)
        val n = Media.notification()
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) startForeground(Media.NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            else startForeground(Media.NOTIFICATION_ID, n)
        }
        intent?.action?.let { Media.handle(it) }
        if (!Media.isPlaying) {
            stopForeground(STOP_FOREGROUND_DETACH)
            Media.serviceStopped()
            if (intent?.action == "stop") stopSelf()
        }
        return START_NOT_STICKY
    }
}
