package com.example.data.call

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Base64
import com.example.data.lan.LanPeerTransport
import com.example.data.local.AppSettings
import com.example.data.network.MessengerNetworkClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class CallState(
    val active: Boolean = false,
    val mode: String = "idle", // "idle" | "outgoing" | "incoming" | "connected"
    val peer: String = "",
    val chatId: String = "",
    val callId: String = "",
    val startedAtMs: Long = 0L,
    val muted: Boolean = false
)

class HttpCallManager(
    private val network: MessengerNetworkClient,
    private val lanTransport: LanPeerTransport
) {
    companion object {
        const val SAMPLE_RATE = 16000
        const val FRAME_SAMPLES = 1024
        const val FRAME_BYTES = FRAME_SAMPLES * 2
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val playbackExecutor = Executors.newSingleThreadExecutor()

    private val _callState = MutableStateFlow(CallState())
    val callState: StateFlow<CallState> = _callState.asStateFlow()

    private val _micMuted = MutableStateFlow(false)
    val micMuted: StateFlow<Boolean> = _micMuted.asStateFlow()

    private val streaming = AtomicBoolean(false)
    private var micJob: Job? = null
    @Volatile
    private var audioTrack: AudioTrack? = null
    @Volatile
    private var activeSettingsProvider: () -> AppSettings = { AppSettings() }

    fun bindSettingsProvider(provider: () -> AppSettings) {
        activeSettingsProvider = provider
    }

    fun setMuted(muted: Boolean) {
        _micMuted.value = muted
        _callState.value = _callState.value.copy(muted = muted)
    }

    fun toggleMuted(): Boolean {
        val next = !_micMuted.value
        setMuted(next)
        return next
    }

    fun startOutgoing(peerNick: String, chatId: String, callId: String, settings: AppSettings) {
        if (_callState.value.active) return
        val cleanPeer = peerNick.trim().removePrefix("@")
        _callState.value = CallState(
            active = true,
            mode = "outgoing",
            peer = cleanPeer,
            chatId = chatId,
            callId = callId,
            startedAtMs = System.currentTimeMillis(),
            muted = _micMuted.value
        )
        sendSignal(cleanPeer, "invite", callId, settings)
    }

    fun handleIncomingInvite(sender: String, chatId: String, callId: String) {
        if (_callState.value.active) return
        val cleanSender = sender.trim().removePrefix("@")
        _callState.value = CallState(
            active = true,
            mode = "incoming",
            peer = cleanSender,
            chatId = chatId,
            callId = callId,
            startedAtMs = System.currentTimeMillis(),
            muted = _micMuted.value
        )
    }

    fun acceptIncoming(settings: AppSettings) {
        val current = _callState.value
        if (!current.active || current.mode != "incoming") return
        _callState.value = current.copy(
            mode = "connected",
            startedAtMs = System.currentTimeMillis()
        )
        sendSignal(current.peer, "accept", current.callId, settings)
        startAudioStream(current.peer, current.callId)
    }

    fun handleRemoteAccept(sender: String, callId: String) {
        val current = _callState.value
        if (!current.active || current.callId != callId) return
        _callState.value = current.copy(
            mode = "connected",
            startedAtMs = System.currentTimeMillis()
        )
        startAudioStream(sender.trim().removePrefix("@"), callId)
    }

    fun hangupOrReject(settings: AppSettings) {
        val current = _callState.value
        if (!current.active) return
        val action = if (current.mode == "incoming") "reject" else "hangup"
        sendSignal(current.peer, action, current.callId, settings)
        stopAudioStream()
        _callState.value = CallState(muted = _micMuted.value)
    }

    fun handleRemoteEnd(callId: String) {
        val current = _callState.value
        if (!current.active || current.callId != callId) return
        stopAudioStream()
        _callState.value = CallState(muted = _micMuted.value)
    }

    fun sendSignal(toNick: String, action: String, callId: String, settings: AppSettings) {
        val cleanTo = toNick.trim().removePrefix("@")
        val pkt = JSONObject().apply {
            put("kind", "call_signal")
            put("action", action)
            put("call_id", callId)
            put("from", settings.networkId)
            put("to", cleanTo)
            put("ts", System.currentTimeMillis() / 1000.0)
        }
        scope.launch {
            val lanSent = if (lanTransport.getPeerEndpoint(cleanTo) != null) {
                lanTransport.sendPacket(cleanTo, pkt)
            } else {
                false
            }
            if (!lanSent && settings.netMode && settings.token.isNotBlank()) {
                network.postAuthorizedJson(
                    serverAddr = settings.serverAddr,
                    path = "/call/signal",
                    jsonBody = pkt.toString(),
                    token = settings.token,
                    timeoutSeconds = 4L
                )
            }
        }
    }

    fun startAudioStream(peerNick: String, callId: String) {
        stopAudioStream()
        streaming.set(true)
        initAudioTrack()
        micJob = scope.launch {
            micLoop(peerNick, callId)
        }
    }

    fun stopAudioStream() {
        streaming.set(false)
        micJob?.cancel()
        micJob = null
        val track = audioTrack
        audioTrack = null
        if (track != null) {
            playbackExecutor.execute {
                try {
                    track.stop()
                } catch (_: Exception) {
                }
                try {
                    track.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun playAudioBase64(b64Pcm: String) {
        val current = _callState.value
        if (!current.active || current.mode != "connected" || b64Pcm.isBlank()) return
        val track = audioTrack ?: return
        playbackExecutor.execute {
            try {
                val raw = Base64.decode(b64Pcm, Base64.DEFAULT)
                if (raw.isNotEmpty()) {
                    track.write(raw, 0, raw.size)
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun initAudioTrack() {
        try {
            val minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(FRAME_BYTES * 2)
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(minBuf)
                .build()
            track.play()
            audioTrack = track
        } catch (_: Exception) {
            audioTrack = null
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun micLoop(peerNick: String, callId: String) {
        var recorder: AudioRecord? = null
        try {
            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(FRAME_BYTES * 2)

            val candidate = try {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
            } catch (_: Exception) {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
            }
            if (candidate.state == AudioRecord.STATE_INITIALIZED) {
                candidate.startRecording()
                recorder = candidate
            } else {
                candidate.release()
            }
        } catch (_: SecurityException) {
            recorder = null
        } catch (_: Exception) {
            recorder = null
        }

        val buffer = ByteArray(FRAME_BYTES)
        try {
            while (scope.isActive && streaming.get()) {
                val state = _callState.value
                if (!state.active || state.callId != callId) break
                if (_micMuted.value) {
                    delay(100L)
                    continue
                }

                val pcm: ByteArray = if (recorder != null) {
                    val read = try {
                        recorder.read(buffer, 0, FRAME_BYTES)
                    } catch (_: Exception) {
                        -1
                    }
                    if (read > 0) buffer.copyOf(read) else ByteArray(FRAME_BYTES)
                } else {
                    ByteArray(FRAME_BYTES)
                }

                val settings = activeSettingsProvider()
                val pkt = JSONObject().apply {
                    put("kind", "call_audio")
                    put("call_id", callId)
                    put("from", settings.networkId)
                    put("to", peerNick)
                    put("pcm", Base64.encodeToString(pcm, Base64.NO_WRAP))
                }

                val lanSent = if (lanTransport.getPeerEndpoint(peerNick) != null) {
                    lanTransport.sendPacket(peerNick, pkt)
                } else {
                    false
                }
                if (!lanSent && settings.netMode && settings.token.isNotBlank()) {
                    network.postAuthorizedJson(
                        serverAddr = settings.serverAddr,
                        path = "/call/audio",
                        jsonBody = pkt.toString(),
                        token = settings.token,
                        timeoutSeconds = 2L
                    )
                }
                delay(60L)
            }
        } finally {
            try {
                recorder?.stop()
            } catch (_: Exception) {
            }
            try {
                recorder?.release()
            } catch (_: Exception) {
            }
        }
    }
}
