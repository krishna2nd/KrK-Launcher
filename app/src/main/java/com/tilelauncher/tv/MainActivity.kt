package com.tilelauncher.tv

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.tilelauncher.tv.ui.HomeScreen
import com.tilelauncher.tv.ui.TileTvTheme

/** Acts as the device home screen (category HOME + LEANBACK_LAUNCHER). */
class MainActivity : ComponentActivity() {

    private lateinit var launcherState: LauncherState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        launcherState = LauncherState(applicationContext)
        setContent {
            val config by launcherState.store.state.collectAsState()
            TileTvTheme(mode = config.theme) {
                HomeScreen(state = launcherState)
            }
        }
    }
}
