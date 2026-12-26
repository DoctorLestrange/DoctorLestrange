package com.doctorlestrange.store

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.doctorlestrange.store.ui.navigation.DoctorLestrangeApp
import com.doctorlestrange.store.ui.theme.DoctorLestrangeTheme
import com.doctorlestrange.store.ui.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {

    private lateinit var mainViewModel: MainViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = AppContainer.getInstance(applicationContext)
        val repository = container.repository

        mainViewModel = ViewModelProvider(
            this,
            MainViewModel.Factory(repository, container.apkStoreManager, container.settingsStore)
        )[MainViewModel::class.java]

        setContent {
            val settings by mainViewModel.settings.collectAsStateWithLifecycle()
            val lifecycleOwner = LocalLifecycleOwner.current

            // Refresh installed APK states when returning from background/installer (skip initial cold launch)
            DisposableEffect(lifecycleOwner) {
                var wasPaused = false
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_PAUSE -> wasPaused = true
                        Lifecycle.Event.ON_RESUME -> {
                            if (wasPaused) {
                                wasPaused = false
                                mainViewModel.onAppResumed()
                            }
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            DoctorLestrangeTheme(
                themeMode = settings.themeMode,
                accentPreset = settings.accentPreset
            ) {
                DoctorLestrangeApp(
                    mainViewModel = mainViewModel,
                    repository = repository
                )
            }
        }
    }
}
