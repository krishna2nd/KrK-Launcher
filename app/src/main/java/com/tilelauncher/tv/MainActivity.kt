package com.tilelauncher.tv

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.tilelauncher.tv.ui.HomeScreen
import com.tilelauncher.tv.ui.TileTvTheme

/** Acts as the device home screen (category HOME + LEANBACK_LAUNCHER). */
class MainActivity : ComponentActivity() {

    private lateinit var launcherState: LauncherState

    /** Android 12+ needs this grant to report Bluetooth state; denial just hides it. */
    private val bluetoothPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { bluetoothPermission.launch(Manifest.permission.BLUETOOTH_CONNECT) }
        }
        launcherState = LauncherState(applicationContext)
        setContent {
            val config by launcherState.store.state.collectAsState()
            TileTvTheme(mode = config.theme) {
                HomeScreen(state = launcherState)
            }
        }
    }
}
