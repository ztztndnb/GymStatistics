package com.gymstatistics

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.gymstatistics.ui.GymApp

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val viewModel = (application as GymStatisticsApplication).gymViewModel

        val seedDemo = intent.getBooleanExtra("extra_seed_demo", false)
        val autoSync = intent.getBooleanExtra("extra_sync", false)
        viewModel.onLaunch(seedDemo, autoSync)

        setContent {
            GymApp(viewModel)
        }
    }

    override fun onStart() {
        super.onStart()
        WorkoutOverlay.onActivityStarted(this)
    }

    override fun onStop() {
        super.onStop()
        WorkoutOverlay.onActivityStopped(this)
    }
}
