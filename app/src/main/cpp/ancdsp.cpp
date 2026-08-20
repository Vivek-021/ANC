#include <jni.h>
#include <vector>
#include <cmath>
#include <algorithm>

// Compact FxLMS core. The secondary-path estimate is intentionally conservative
// until a calibration sweep replaces these delay-dominant default taps.
struct Processor {
  int n, pos = 0; float mu = 0.00002f;
  std::vector<float> w, x, sx, secondary;
  Processor(int length): n(length), w(n), x(n), sx(n), secondary(16) { secondary[8] = 0.35f; }
  void process(const jshort* ref, const jshort* error, jshort* out, int frames, float gain) {
    for (int t=0; t<frames; ++t) {
      x[pos] = static_cast<float>(ref[t]) / 32768.f;
      float y=0, filtered=0;
      for(int k=0;k<n;k++) { int p=(pos-k+n)%n; y += w[k]*x[p]; filtered += secondary[k % secondary.size()]*x[p]; sx[k]=filtered; }
      // Error input is optional. Without it, output is limited experimental synthesis and no adaptation claim is made.
      float e = error ? static_cast<float>(error[t]) / 32768.f : 0.f;
      if (error) for(int k=0;k<n;k++) w[k] = std::clamp(w[k] + mu*e*sx[k], -0.7f, 0.7f);
      float v = std::clamp(-gain*y, -0.5f, 0.5f); // output sign follows secondary-path model, not raw microphone inversion
      out[t] = (jshort)std::lrint(v * 32767.f);
      pos=(pos+1)%n;
    }
  }
};
extern "C" JNIEXPORT jlong JNICALL Java_com_example_anc_dsp_NativeAnc_create(JNIEnv*, jobject, jint sampleRate, jint n) { return reinterpret_cast<jlong>(new Processor(std::clamp((int)n, 16, 512))); }
extern "C" JNIEXPORT void JNICALL Java_com_example_anc_dsp_NativeAnc_destroy(JNIEnv*, jobject, jlong h) { delete reinterpret_cast<Processor*>(h); }
extern "C" JNIEXPORT void JNICALL Java_com_example_anc_dsp_NativeAnc_reset(JNIEnv*, jobject, jlong h) { auto*p=reinterpret_cast<Processor*>(h); std::fill(p->w.begin(),p->w.end(),0); std::fill(p->x.begin(),p->x.end(),0); }
extern "C" JNIEXPORT void JNICALL Java_com_example_anc_dsp_NativeAnc_setSecondaryPath(JNIEnv* e,jobject,jlong h,jfloatArray a) { auto*p=reinterpret_cast<Processor*>(h); jsize n=e->GetArrayLength(a); p->secondary.resize(n); e->GetFloatArrayRegion(a,0,n,p->secondary.data()); }
extern "C" JNIEXPORT void JNICALL Java_com_example_anc_dsp_NativeAnc_process(JNIEnv* e,jobject,jlong h,jshortArray r,jshortArray err,jshortArray o,jfloat gain) { auto*p=reinterpret_cast<Processor*>(h); const jsize n=e->GetArrayLength(r); auto* rp=e->GetShortArrayElements(r,nullptr); auto* op=e->GetShortArrayElements(o,nullptr); jshort* ep=err?e->GetShortArrayElements(err,nullptr):nullptr; p->process(rp,ep,op,n,gain); e->ReleaseShortArrayElements(r,rp,JNI_ABORT); if(err)e->ReleaseShortArrayElements(err,ep,JNI_ABORT); e->ReleaseShortArrayElements(o,op,0); }
