package com.example.anc

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.example.anc.audio.*

class MainActivity : ComponentActivity() {
  private val engine = AncEngine()
  override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { AncApp(engine) } }
  override fun onDestroy() { engine.release(); super.onDestroy() }
}

@Composable private fun AncApp(engine: AncEngine) {
  val telemetry by engine.telemetry.collectAsState()
  var gain by remember { mutableFloatStateOf(.18f) }
  val context = LocalContext.current
  val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) engine.calibrate() }
  MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF38BDF8), surface = Color(0xFF101820), background = Color(0xFF071018))) {
    Surface(Modifier.fillMaxSize()) { Column(Modifier.padding(20.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
      Text("ANC LAB", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
      Text("Low-frequency experimental control • wired output only", color = Color.LightGray)
      StatusCard(telemetry)
      Spectrum(telemetry.spectrum)
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = { if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) engine.calibrate() else permission.launch(Manifest.permission.RECORD_AUDIO) }, modifier = Modifier.weight(1f)) { Text("Calibrate") }
        Button(onClick = { engine.start() }, enabled = ((telemetry.state == EngineState.READY) || (telemetry.state == EngineState.PAUSED)), modifier = Modifier.weight(1f)) { Text("Start") }
        OutlinedButton(onClick = { engine.pause() }, modifier = Modifier.weight(1f)) { Text("Pause") }
        OutlinedButton(onClick = { engine.stop() }, modifier = Modifier.weight(1f)) { Text("Stop") }
      }
      Text("ANC gain  ${(gain * 100).toInt()}%")
      Slider(value = gain, onValueChange = { gain = it; engine.updateGain(it) }, valueRange = 0f..0.5f)
      Card { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Mode", fontWeight = FontWeight.Bold); Text("ANC only  •  50–500 Hz  •  48 kHz / 192 frames")
        Text("Music mixing and error-mic routing are reserved for validated hardware integrations.", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
      } }
      Text("Safety: limiter enabled. The app will not report dB reduction without a calibrated error microphone.", color = Color(0xFFFBBF24), style = MaterialTheme.typography.bodySmall)
    } }
  }
}
@Composable private fun StatusCard(t: Telemetry) = Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
  Text(t.state.name, color = if(t.state == EngineState.RUNNING) Color(0xFF4ADE80) else Color(0xFF38BDF8), fontWeight = FontWeight.Bold)
  Text(t.message, style = MaterialTheme.typography.bodySmall)
  Spacer(Modifier.height(10.dp)); Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Metric("INPUT", "%.1f dBFS".format(t.inputDb)); Metric("RESIDUAL", t.residualDb?.let { "%.1f dBFS".format(it) } ?: "—"); Metric("REDUCTION", t.reductionDb?.let { "%.1f dB".format(it) } ?: "not measured")
  }
}}
@Composable private fun Metric(label:String, value:String) = Column { Text(label, style=MaterialTheme.typography.labelSmall, color=Color.LightGray); Text(value, fontWeight=FontWeight.Bold) }
@Composable private fun Spectrum(values: List<Float>) { Card(Modifier.fillMaxWidth().height(135.dp)) { Column(Modifier.padding(12.dp)) { Text("REFERENCE SPECTRUM", style=MaterialTheme.typography.labelSmall); Canvas(Modifier.fillMaxSize()) { val path=Path(); values.forEachIndexed { i,v -> val x=size.width*i/(values.size-1); val y=size.height-(v.coerceIn(0f,1f)*size.height); if(i==0)path.moveTo(x,y) else path.lineTo(x,y) }; drawPath(path,Color(0xFF38BDF8),style=Stroke(3f,cap=StrokeCap.Round)) } } } }
