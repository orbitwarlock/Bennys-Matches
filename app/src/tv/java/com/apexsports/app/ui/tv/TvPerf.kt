package com.apexsports.app.ui.tv

import android.view.Choreographer
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import com.apexsports.app.BuildConfig

/**
 * Developer-only timing and frame sampler. Release builds do no measurement.
 * Filter logcat by "BennysTVPerf"; frame-gap counts are approximate, not GPU metrics.
 */
internal object TvPerf {
    inline fun <T> measure(name: String, block: () -> T): T {
        if (!BuildConfig.DEBUG) return block()
        val start = SystemClock.elapsedRealtimeNanos()
        try {
            return block()
        } finally {
            val milliseconds = (SystemClock.elapsedRealtimeNanos() - start) / 1_000_000.0
            Log.d("BennysTVPerf", "$name: %.1f ms".format(milliseconds))
        }
    }
}

@Composable
fun TvPerformanceMonitor() {
    if (!BuildConfig.DEBUG) return
    DisposableEffect(Unit) {
        val choreographer = Choreographer.getInstance()
        var lastFrameNs = 0L
        var startNs = 0L
        var frames = 0
        var slowFrames = 0
        val callback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (startNs == 0L) startNs = frameTimeNanos
                if (lastFrameNs > 0L && frameTimeNanos - lastFrameNs >= 32_000_000L) slowFrames++
                lastFrameNs = frameTimeNanos
                frames++
                if (frames >= 300) {
                    val elapsed = ((frameTimeNanos - startNs) / 1_000_000_000.0).coerceAtLeast(0.001)
                    val runtime = Runtime.getRuntime()
                    val heapMb = (runtime.totalMemory() - runtime.freeMemory()) / 1_048_576
                    Log.d("BennysTVPerf",
                        "frames=$frames fps=%.1f slowFrameGaps=$slowFrames heapMb=$heapMb".format(frames / elapsed))
                    frames = 0
                    slowFrames = 0
                    startNs = frameTimeNanos
                }
                choreographer.postFrameCallback(this)
            }
        }
        choreographer.postFrameCallback(callback)
        onDispose { choreographer.removeFrameCallback(callback) }
    }
}
