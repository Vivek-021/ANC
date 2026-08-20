package com.example.anc.dsp

/** JNI bridge. The native processor uses filtered-x LMS, not waveform inversion. */
object NativeAnc {
    init { System.loadLibrary("ancdsp") }
    external fun create(sampleRate: Int, filterLength: Int): Long
    external fun destroy(handle: Long)
    external fun reset(handle: Long)
    external fun process(handle: Long, reference: ShortArray, error: ShortArray?, output: ShortArray, gain: Float)
    external fun setSecondaryPath(handle: Long, taps: FloatArray)
}
