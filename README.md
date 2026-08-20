# ANC Lab — safe Android prototype

This is a low-frequency, wired-output Active Noise Control research prototype. It is deliberately conservative: it never presents an estimated reduction as a measured result. Without a separately routed and calibrated error microphone, adaptive updating and reduction reporting remain unavailable.

## Build and run

1. Install Android Studio Ladybug or newer with Android SDK 35, NDK `27.2.12479018`, and CMake `3.22.1`.
2. Open this folder in Android Studio and allow Gradle sync. If the Android Gradle Plugin asks for a different installed NDK version, set `ndkVersion` in `app/build.gradle.kts` to that version.
3. Connect a physical Android 8.0+ device. Emulators cannot provide representative audio latency.
4. Grant Microphone permission, connect the wired USB/AUX audio route, set the amplifier low, then tap **Calibrate** and **Start**.

The app requires `RECORD_AUDIO` and `MODIFY_AUDIO_SETTINGS`. It contains no network permission and does not record audio to storage.

## Hardware layout

```text
noise source ──► reference microphone ──► Android AudioRecord ──► FxLMS DSP
                                                               │
Android wired AUX / USB DAC ◄── limited anti-noise ◄──────────┘
          │
          ▼
 powered amplifier ──► speaker ──► listening/control point ──► error microphone ──► optional input
```

For meaningful closed-loop ANC, use a USB multi-channel interface or a device capable of independently selecting reference and error microphone channels. Phone internal microphones alone are generally unsuitable for validating room ANC.

## DSP architecture

`AudioRecord` captures 16-bit mono reference blocks at 48 kHz (192 frames by default). The real-time worker runs at urgent-audio priority and feeds preallocated arrays through JNI to `ancdsp.cpp`. The native core has a tapped-delay adaptive filter and secondary-path model intended for filtered-x LMS updates when an error channel is supplied. Output is hard limited both natively and in Kotlin. The current safe reference-only route starts with zero adaptive coefficients: it does not invent a phase relationship or claim cancellation.

The production next step is a platform-specific multi-input implementation that supplies the error block to `NativeAnc.process`, identifies the secondary path using a low-level sweep, uses normalized/leaky FxLMS, and validates latency and phase for the exact phone, DAC, amplifier, speaker, microphones, and geometry.

## Calibration procedure

1. Put the error mic at the intended quiet/control point; keep reference mic close to the noise source and isolated from the speaker.
2. Verify a wired route and set amplifier volume to its minimum safe level.
3. Measure ambient and input overload; abort if the microphone clips.
4. Send a level-limited probe and estimate output-to-error impulse response (secondary path).
5. Calculate latency, safe gain, and stable filter length. Reject the run if coherence is poor, feedback rises, clipping occurs, or delay exceeds the target range.
6. Run ANC while measuring residual RMS/spectrum at the error microphone. Reduction is `20 log10(baseline RMS / residual RMS)` only over the configured 50–500 Hz band.

The present UI completes only the conservative reference-route readiness check; it labels results as unmeasured until step 4 can use an independently routed error mic.

## Fan / AC test

Use a steady fan/AC hum, not speech, horns, or sirens. Position the reference mic near the source, speaker close to the target point, and error mic at that point. First record a 30-second baseline with ANC off. Then run a low gain and compare equal-duration, band-limited error-mic recordings. Increase gain only if residual level falls and no clipping or feedback is observed. Stop immediately on oscillation, pulsing, or unexpected loud output.

## Limitations and next improvements

This cannot silence an entire room, cancel arbitrary speech, horns, sirens, or rapidly changing traffic sounds. Acoustic ANC only works in a limited zone and is very sensitive to latency and placement. Android routing often exposes only one microphone stream, and AUX adapters may add unpredictable latency. Bluetooth is intentionally excluded.

Recommended improvements: a USB multi-channel audio interface; calibrated reference/error measurement mics; true secondary-path identification; normalized/leaky FxLMS with coherence gating; band-pass filtering; route-change/underrun diagnostics; a Media3 music decoder mixed before the limiter; and instrumented tests on each supported device/interface combination.
