package com.airplay.streamer.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.airplay.streamer.discovery.AirPlayDevice
import com.airplay.streamer.discovery.DiscoveryRepository
import com.airplay.streamer.engine.SessionState
import com.airplay.streamer.engine.SpeakerState
import com.airplay.streamer.engine.SinkFactory
import com.airplay.streamer.engine.SpeakerStatus
import com.airplay.streamer.engine.Transport
import com.airplay.streamer.service.AudioCaptureService
import com.airplay.streamer.service.MediaInfoTracker
import com.airplay.streamer.service.StreamController
import com.airplay.streamer.util.Prefs
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MainUiState(
    val rows: List<SpeakerRow> = emptyList(),
    val session: SessionState = SessionState(),
    val searching: Boolean = true,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = DiscoveryRepository.getInstance(application)
    private val prefs = Prefs(application)
    private val manualDevices = MutableStateFlow<List<AirPlayDevice>>(emptyList())

    private val tracker = MediaInfoTracker(application)

    /** Play/pause shown right after a tap, until the player reports its own state. */
    private val playingOverride = MutableStateFlow<Boolean?>(null)
    private var playingOverrideJob: Job? = null

    val mediaInfo: StateFlow<MediaInfoTracker.MediaInfo> = combine(tracker.mediaInfo, playingOverride) { info, playing ->
        if (playing == null) info else info.copy(isPlaying = playing)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, tracker.mediaInfo.value)

    private val overridesVersion = MutableStateFlow(0)

    private enum class Want { CONNECT, DISCONNECT }

    /**
     * What the user just asked for, shown at once instead of waiting for the streaming service to
     * report it (starting capture and the speaker handshake take seconds). Dropped as soon as the
     * service state catches up, or after [PENDING_TIMEOUT_MS] if it never does.
     */
    private val pending = MutableStateFlow<Map<String, Want>>(emptyMap())

    val uiState: StateFlow<MainUiState> = combine(
        repository.devices, manualDevices, AudioCaptureService.state, overridesVersion, pending
    ) { discovered, manual, session, _, intents ->
        val all = (discovered + manual.filter { m -> discovered.none { it.identity == m.identity } })
        val rows = all.map { d ->
            val transport = SinkFactory.transportFor(d, prefs.preferAirPlay2, prefs.transportOverride(d.identity))
            val real = session.speaker(d.identity)
            val shown = when (intents[d.identity]) {
                Want.CONNECT ->
                    if (real == null || real.status in RETRYABLE)
                        SpeakerState(d.identity, d.displayName, SpeakerStatus.CONNECTING, prefs.speakerVolume(d.identity), transport)
                    else real
                Want.DISCONNECT -> null
                null -> real
            }
            SpeakerRow(d, shown, transport)
        }.sortedWith(
            compareByDescending<SpeakerRow> { it.active }
                .thenByDescending { it.supported }
                .thenBy { it.device.displayName.lowercase() }
        )
        MainUiState(rows = rows, session = session, searching = all.isEmpty())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, MainUiState())

    init {
        repository.startDiscovery()
        tracker.start()
        viewModelScope.launch {
            AudioCaptureService.state.collect { session ->
                pending.update { m ->
                    m.filter { (id, intent) ->
                        val real = session.speaker(id)
                        when (intent) {
                            Want.CONNECT -> real == null || real.status in RETRYABLE
                            Want.DISCONNECT -> real != null
                        }
                    }
                }
            }
        }
        manualDevices.value = prefs.manualSpeakers.mapNotNull { manualDevice(it) }
    }

    /** "host:port" → a RAOP device (manual entries are AirPlay 1 unless the port is 7000). */
    private fun manualDevice(spec: String): AirPlayDevice? {
        val host = spec.substringBefore(":").trim().ifEmpty { return null }
        val port = spec.substringAfter(":", "5000").toIntOrNull() ?: 5000
        return AirPlayDevice(
            name = host, host = host, port = port, deviceId = "manual_$host",
            protocolVersion = 1, raopPort = port, identity = "manual_$host:$port",
        )
    }

    fun addManualSpeaker(spec: String) {
        prefs.manualSpeakers = prefs.manualSpeakers + spec
        manualDevice(spec)?.let { addManualDevice(it) }
    }

    fun removeManualSpeaker(identity: String) {
        prefs.manualSpeakers = prefs.manualSpeakers.filterNot { "manual_$it" == identity }.toSet()
        manualDevices.value = manualDevices.value.filterNot { it.identity == identity }
    }

    fun refreshTracker() = tracker.tryRegister()

    fun onForeground() = repository.ensureFresh()

    fun addManualDevice(device: AirPlayDevice) {
        manualDevices.value = manualDevices.value.filterNot { it.identity == device.identity } + device
    }

    fun refreshDiscovery() = repository.refresh()

    /** Pin a speaker to AirPlay 1 / AirPlay 2 (null = automatic); reconnects it if it's playing. */
    fun setTransportOverride(device: AirPlayDevice, transport: Transport?) {
        if (prefs.transportOverride(device.identity) == transport) return
        prefs.setTransportOverride(device.identity, transport)
        overridesVersion.value++
        val app = getApplication<Application>()
        if (StreamController.isConnected(device.identity)) {
            StreamController.disconnect(app, device.identity)
            StreamController.connect(app, device)
        }
    }

    /** Track progress 0..1, or null when the duration is unknown. */
    fun trackProgress(): Float? {
        val duration = tracker.mediaInfo.value.duration
        if (duration <= 0) return null
        return (tracker.currentPosition().toFloat() / duration).coerceIn(0f, 1f)
    }

    fun markConnecting(identity: String) = markPending(mapOf(identity to Want.CONNECT))

    fun markDisconnecting(identity: String) = markPending(mapOf(identity to Want.DISCONNECT))

    fun markStopping() =
        markPending(AudioCaptureService.state.value.speakers.associate { it.identity to Want.DISCONNECT })

    private fun markPending(changes: Map<String, Want>) {
        if (changes.isEmpty()) return
        pending.update { it + changes }
        viewModelScope.launch {
            delay(PENDING_TIMEOUT_MS)
            pending.update { m -> m.filterNot { (id, intent) -> changes[id] == intent } }
        }
    }

    /** Flips the icon at once and sends an explicit play or pause, so a quick double tap cannot desync. */
    fun togglePlayback() {
        if (tracker.activeController == null) return
        val target = !mediaInfo.value.isPlaying
        playingOverride.value = target
        if (target) tracker.play() else tracker.pause()
        playingOverrideJob?.cancel()
        playingOverrideJob = viewModelScope.launch {
            delay(PLAYING_OVERRIDE_MS)
            playingOverride.value = null
        }
    }

    fun next() = tracker.next()
    fun previous() = tracker.previous()

    fun playingNames(): String = uiState.value.session.speakers
        .filter { it.status == SpeakerStatus.PLAYING }.joinToString(" + ") { it.name.lowercase() }

    override fun onCleared() {
        repository.stopDiscovery()
        tracker.stop()
        super.onCleared()
    }

    companion object {
        fun isSupported(transport: Transport) = transport != Transport.UNSUPPORTED

        private val RETRYABLE = setOf(SpeakerStatus.FAILED, SpeakerStatus.NEEDS_ACCEPT)
        private const val PENDING_TIMEOUT_MS = 6_000L
        private const val PLAYING_OVERRIDE_MS = 2_000L
    }
}
