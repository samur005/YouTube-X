package com.samur005.youtubex

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.samur005.youtubex.core.player.PlayerController
import com.samur005.youtubex.core.ui.theme.YouTubeXTheme
import com.samur005.youtubex.core.ui.theme.resolveIsDark
import com.samur005.youtubex.ui.MainViewModel
import com.samur005.youtubex.ui.YouTubeXRoot
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var playerController: PlayerController

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()

        setContent {
            val viewModel: MainViewModel = hiltViewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val isDark = resolveIsDark(settings.themeMode, isSystemInDarkTheme())

            LaunchedEffect(isDark) {
                viewModel.setWebTheme(isDark)
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                )
            }

            YouTubeXTheme(
                themeMode = settings.themeMode,
                colorStyle = settings.colorStyle
            ) {
                YouTubeXRoot(viewModel = viewModel)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        runCatching { com.samur005.youtubex.web.WebPlayerRegistry.current?.onAppForegrounded() }
    }

    override fun onStop() {
        super.onStop()
        // Веб-плеер не умеет играть в фоне: ставим на паузу при сворачивании приложения.
        if (!isChangingConfigurations) runCatching { com.samur005.youtubex.web.WebPlayerRegistry.current?.onAppBackgrounded() }
        if (!isChangingConfigurations) {
            playerController.onAppBackgrounded()
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
