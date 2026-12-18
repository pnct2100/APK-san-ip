package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.PlayUpdateController
import com.example.ui.TechNetApp
import com.example.ui.TechNetViewModel

class MainActivity : ComponentActivity() {

    private lateinit var playUpdateController: PlayUpdateController

    private val updateLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode != RESULT_OK) {
            playUpdateController.onActivityResultCancelled()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        playUpdateController = PlayUpdateController(applicationContext)
        playUpdateController.attachLauncher(updateLauncher)
        playUpdateController.checkForUpdates(autoTriggerFlexible = true)

        setContent {
            val viewModel: TechNetViewModel = viewModel()
            val updateState by playUpdateController.state.collectAsStateWithLifecycle()
            TechNetApp(
                viewModel = viewModel,
                updateState = updateState,
                onCheckForUpdates = { playUpdateController.checkForUpdates(autoTriggerFlexible = true) },
                onStartAvailableUpdate = { playUpdateController.startAvailableUpdate() },
                onCompleteDownloadedUpdate = { playUpdateController.completeDownloadedUpdate() }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        if (::playUpdateController.isInitialized) {
            playUpdateController.checkForUpdates(autoTriggerFlexible = false)
        }
    }

    override fun onDestroy() {
        if (::playUpdateController.isInitialized) {
            playUpdateController.detach()
        }
        super.onDestroy()
    }
}
