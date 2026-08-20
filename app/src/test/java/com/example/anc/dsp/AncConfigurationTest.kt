package com.example.anc.dsp
import com.example.anc.audio.AncConfiguration
import org.junit.Assert.assertTrue
import org.junit.Test
class AncConfigurationTest { @Test fun gain_has_safe_default() { assertTrue((AncConfiguration().gain in 0f..0.5f)) } }
