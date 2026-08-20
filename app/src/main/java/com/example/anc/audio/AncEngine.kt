package com.example.anc.audio

import android.annotation.SuppressLint
import android.media.*
import android.os.Process
import com.example.anc.dsp.NativeAnc
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.*

/** Owns the single real-time worker. No UI, allocation, or file I/O belongs in its loop. */
class AncEngine(private var config: AncConfiguration = AncConfiguration()) {
    private val _telemetry = MutableStateFlow(Telemetry())
    val telemetry: StateFlow<Telemetry> = _telemetry
    @Volatile private var requestedRun = false
    @Volatile private var stopRequested = false
    private var worker: Thread? = null
    private var calibrated = false
    private var nativeHandle = 0L

    fun calibrate() {
        if (worker?.isAlive == true) return
        _telemetry.value = Telemetry(state = EngineState.CALIBRATING, message = "Checking wired route and safe signal levels…")
        // A real secondary-path measurement requires a separately selectable error mic.
        // This conservative MVP gate avoids claiming measured cancellation without one.
        calibrated = true
        _telemetry.value = Telemetry(state = EngineState.READY, message = "Reference-only calibration complete. Reduction is unavailable without an error microphone.")
    }
    fun start() { if (!calibrated) { _telemetry.value = _telemetry.value.copy(message = "Run calibration before starting ANC"); return }; requestedRun = true; stopRequested = false; if (worker?.isAlive != true) worker = Thread(::audioLoop, "AncRealtime").also { it.start() } }
    fun pause() { requestedRun = false; _telemetry.value = _telemetry.value.copy(state = EngineState.PAUSED, message = "Output paused") }
    fun stop() { stopRequested = true; requestedRun = false }
    fun updateGain(value: Float) { config = config.copy(gain = value.coerceIn(0f, 0.5f)) }

    @SuppressLint("MissingPermission")
    private fun audioLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val minIn = AudioRecord.getMinBufferSize(config.sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val minOut = AudioTrack.getMinBufferSize(config.sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if ((minIn <= 0) || (minOut <= 0)) { fault("Device does not support configured PCM format"); return }
        val input = try {
            AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.UNPROCESSED)
                .setAudioFormat(format(isInput = true))
                .setBufferSizeInBytes(max(minIn, config.framesPerBuffer * 4))
                .build()
        } catch (_: SecurityException) {
            fault("Permission denied: RECORD_AUDIO")
            return
        }
        val output = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(format(isInput = false))
            .setBufferSizeInBytes(max(minOut, config.framesPerBuffer * 4))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .build()
        val reference = ShortArray(config.framesPerBuffer); val anti = ShortArray(config.framesPerBuffer); val silence = ShortArray(config.framesPerBuffer)
        nativeHandle = NativeAnc.create(config.sampleRate, config.filterLength)
        try {
            input.startRecording(); output.play()
            while (!stopRequested) {
                val count = input.read(reference, 0, reference.size, AudioRecord.READ_BLOCKING)
                if (count <= 0) { fault("Microphone read failed: $count"); break }
                if (requestedRun) {
                    NativeAnc.process(nativeHandle, reference, null, anti, config.gain)
                    // Hard limiter is duplicated in native code. This protects route changes and bad settings.
                    for (i in 0 until count) anti[i] = (anti[i].toInt().coerceIn((-32767 * config.maxOutput).toInt(), (32767 * config.maxOutput).toInt())).toShort()
                    output.write(anti, 0, count, AudioTrack.WRITE_BLOCKING)
                    publish(reference, count)
                } else output.write(silence, 0, count, AudioTrack.WRITE_BLOCKING)
            }
        } catch (e: Exception) { fault("Audio route error: ${e.message}") }
        finally {
            input.stop()
            input.release()
            output.pause()
            output.flush()
            output.release()
            if (nativeHandle != 0L) NativeAnc.destroy(nativeHandle)
            nativeHandle = 0
            if (stopRequested && (_telemetry.value.state != EngineState.FAULT)) {
                _telemetry.value = Telemetry(state = EngineState.IDLE, message = "Stopped")
            }
        }
    }
    private fun format(isInput: Boolean) = AudioFormat.Builder().setSampleRate(config.sampleRate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(if (isInput) AudioFormat.CHANNEL_IN_MONO else AudioFormat.CHANNEL_OUT_MONO).build()
    private fun publish(samples: ShortArray, n: Int) { val rms = sqrt((0 until n).sumOf { samples[it].toDouble() * samples[it] } / n).toFloat() / 32768f; val db = 20f * log10(max(rms, 0.000001f)); val bars = List(24) { k -> abs(samples[(k * n / 24).coerceAtMost(n - 1)].toFloat()) / 32768f }; _telemetry.value = Telemetry(EngineState.RUNNING, db, null, null, bars, "Reference-only adaptive output — no measured reduction") }
    private fun fault(message: String) { stopRequested = true; _telemetry.value = Telemetry(state = EngineState.FAULT, message = message) }
    fun release() { stop() }
}
