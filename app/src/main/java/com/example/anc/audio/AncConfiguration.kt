package com.example.anc.audio

data class AncConfiguration(
    val sampleRate: Int = 48_000,
    val framesPerBuffer: Int = 192,
    val filterLength: Int = 128,
    val gain: Float = 0.18f,
    val lowHz: Int = 50,
    val highHz: Int = 500,
    val maxOutput: Float = 0.35f,
)

enum class EngineState { IDLE, CALIBRATING, READY, RUNNING, PAUSED, FAULT }
data class Telemetry(
    val state: EngineState = EngineState.IDLE, val inputDb: Float = -120f,
    val residualDb: Float? = null, val reductionDb: Float? = null,
    val spectrum: List<Float> = List(24) { 0f }, val message: String = "Connect wired output, then calibrate"
)
