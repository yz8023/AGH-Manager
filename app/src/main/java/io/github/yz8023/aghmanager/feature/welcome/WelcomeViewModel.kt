package io.github.yz8023.aghmanager.feature.welcome

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.yz8023.aghmanager.R
import io.github.yz8023.aghmanager.data.AghApi
import io.github.yz8023.aghmanager.data.Prefs
import io.github.yz8023.aghmanager.data.SettingsRepository
import io.github.yz8023.aghmanager.data.Shell
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Progress of a setup check. */
enum class CheckStatus { Idle, Checking, Success, Failed }

/** Rows of the setup status page. */
// 只有 root 是硬门槛：没有 root 什么都做不了。
// 模块 / 端口 / 接口都设为非必需 —— AGH 临时没起来时不该把人堵在引导页外面，
// 先进应用再从「设置」里重启 AGH 才是能自救的路径。
enum class SetupItemId(@StringRes val labelRes: Int, val required: Boolean) {
    Root(R.string.welcome_item_root, required = true),
    Module(R.string.welcome_item_module, required = false),
    Port(R.string.welcome_item_port, required = false),
    Api(R.string.welcome_item_api, required = false),
}

/** Result of one setup row. */
@Immutable
data class SetupItem(val id: SetupItemId, val status: CheckStatus)

/** State of the welcome flow. */
@Immutable
data class WelcomeUiState(
    val accessStatus: CheckStatus = CheckStatus.Idle,
    val items: List<SetupItem> = emptyList(),
) {
    val setupReady: Boolean
        get() = items.isNotEmpty() && items.all { !it.id.required || it.status == CheckStatus.Success }

    /** Last page the user can reach. */
    val lastOpenPage: Int
        get() = when {
            accessStatus != CheckStatus.Success -> PAGE_ACCESS
            !setupReady -> PAGE_STATUS
            else -> PAGE_DONE
        }
}

/** App-specific requirements of the welcome flow. */
interface SetupChecks {
    /** Runs the blocking check of the access page. */
    suspend fun checkAccess(): Boolean

    /** Returns whether [id] is currently satisfied. */
    suspend fun isSatisfied(id: SetupItemId): Boolean
}

/** Default checks using platform capabilities. */
class AndroidSetupChecks(
    private val context: Context,
    private val minimumSdk: Int,
) : SetupChecks {
    override suspend fun checkAccess(): Boolean = withContext(Dispatchers.IO) {
        Build.VERSION.SDK_INT >= minimumSdk
    }

    override suspend fun isSatisfied(id: SetupItemId): Boolean = withContext(Dispatchers.IO) {
        when (id) {
            SetupItemId.Root -> Shell.hasRoot()
            SetupItemId.Module -> Shell.moduleInstalled()
            SetupItemId.Port -> Shell.detectWebPort() > 0
            SetupItemId.Api -> {
                val port = Shell.detectWebPort()
                if (port <= 0) return@withContext false
                AghApi.port = port
                AghApi.user = Prefs.user
                AghApi.pass = Prefs.pass
                runCatching { AghApi.obj("/control/status"); true }.getOrDefault(false)
            }
        }
    }
}

/** Runs the setup checks and records completion. */
class WelcomeViewModel(
    private val checks: SetupChecks,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val state = MutableStateFlow(WelcomeUiState())

    val uiState: StateFlow<WelcomeUiState> = state.asStateFlow()

    /** Starts the access check when it is not already running. */
    fun runAccessCheck() {
        if (state.value.accessStatus == CheckStatus.Checking) return
        state.update { it.copy(accessStatus = CheckStatus.Checking) }
        viewModelScope.launch {
            val granted = checks.checkAccess()
            // The default check returns at once, and a spinner that flashes for one
            // frame reads as a glitch. Give it time to be seen.
            delay(MinimumCheckMillis)
            state.update {
                it.copy(accessStatus = if (granted) CheckStatus.Success else CheckStatus.Failed)
            }
        }
    }

    /** Re-reads every setup row. */
    fun refreshItems() {
        viewModelScope.launch {
            val items = SetupItemId.entries.map { id ->
                SetupItem(id, if (checks.isSatisfied(id)) CheckStatus.Success else CheckStatus.Failed)
            }
            state.update { current -> current.copy(items = items) }
        }
    }

    /** Marks the flow as completed and clears its state. */
    fun complete() {
        state.value = WelcomeUiState()
        settings.update { it.copy(welcomeCompleted = true) }
    }

    private companion object {
        const val MinimumCheckMillis = 700L
    }
}
