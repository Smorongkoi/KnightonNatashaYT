package com.knightonnatasha.yt

import android.app.Activity
import android.os.Bundle
import android.view.WindowManager

/** เปิดเว็บบนมือถือ */
class BrowserActivity : Activity() {
    private lateinit var stage: Stage

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        stage = Stage(this, Store(this))
        val frame = StageFrame(this, stage, { stage }, ::back)
        stage.onModeChanged = frame::refresh
        setContentView(frame)
        intent.getStringExtra(EXTRA_URL)?.let(Links::normalize)?.let(stage::open)
    }

    private fun back() { if (!stage.back()) finish() }

    override fun onStop() {
        stage.pause()
        super.onStop()
    }

    override fun onDestroy() {
        stage.destroy()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = back()

    companion object { const val EXTRA_URL = "url" }
}
