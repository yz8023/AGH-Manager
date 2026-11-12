package io.github.yz8023.aghmanager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.yz8023.aghmanager.data.AghVm
import io.github.yz8023.aghmanager.data.Prefs
import io.github.yz8023.aghmanager.ui.AghApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        enableEdgeToEdge()
        setContent {
            val vm: AghVm = viewModel()
            LaunchedEffect(Unit) { vm.startOnce() }
            AghApp(vm)
        }
    }
}
