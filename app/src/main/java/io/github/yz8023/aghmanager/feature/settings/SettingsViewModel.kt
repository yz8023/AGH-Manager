package io.github.yz8023.aghmanager.feature.settings

import androidx.lifecycle.ViewModel
import io.github.yz8023.aghmanager.data.AppSettings
import io.github.yz8023.aghmanager.data.SettingsRepository
import kotlinx.coroutines.flow.StateFlow

/** Reads and writes [AppSettings] for the settings pages. */
class SettingsViewModel(private val repository: SettingsRepository) : ViewModel() {
    val settings: StateFlow<AppSettings> = repository.settings

    fun update(transform: (AppSettings) -> AppSettings) = repository.update(transform)

    fun resetAppearance() = repository.resetAppearance()

    fun replayWelcome() = repository.update { it.copy(welcomeCompleted = false) }
}
