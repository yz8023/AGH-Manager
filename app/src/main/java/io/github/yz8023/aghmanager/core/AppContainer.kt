package io.github.yz8023.aghmanager.core

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.yz8023.aghmanager.ZeroApp
import io.github.yz8023.aghmanager.data.AndroidDeviceInfoProvider
import io.github.yz8023.aghmanager.data.DeviceInfoProvider
import io.github.yz8023.aghmanager.data.SettingsRepository
import io.github.yz8023.aghmanager.data.SharedPreferencesSettingsStorage
import io.github.yz8023.aghmanager.feature.welcome.AndroidSetupChecks
import io.github.yz8023.aghmanager.feature.welcome.SetupChecks

/** Application-wide dependencies. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val settings: SettingsRepository by lazy {
        SettingsRepository(SharedPreferencesSettingsStorage(appContext)) {
            Log.w("Settings", "Stored settings were unreadable; defaults loaded", it)
        }
    }
    val deviceInfo: DeviceInfoProvider by lazy { AndroidDeviceInfoProvider() }
    val setupChecks: SetupChecks by lazy { AndroidSetupChecks(appContext, minimumSdk = Build.VERSION_CODES.N) }
}

/**
 * 从 Context 往上找宿主 Activity。
 *
 * 必须 public：`appViewModel` 是 public inline 函数，Kotlin 不允许 public inline
 * 函数访问非 public 的函数（NON_PUBLIC_CALL_FROM_PUBLIC_INLINE）。
 */
tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

/**
 * Returns the [VM] of the activity, creating it from the [AppContainer].
 *
 * ⚠️ 这里刻意把 ViewModel 钉在 **Activity** 作用域上，不用 `LocalViewModelStoreOwner`
 * 的默认值。导航框架会给每个页面单独一个 ViewModelStoreOwner，跟着它走的话
 * MainActivity 和四个标签页会各自拿到一份新的 AghVm：
 * MainActivity 里 `startOnce()` 探测完的那份，跟标签页显示的那份不是同一个对象，
 * 结果就是首页连上了、过滤页和日志页还是空的（过滤页甚至会一直挂一张「连接失败」卡）。
 * 统一钉在 Activity 上之后，全 App 只有一份 AghVm，探测一次到处可用。
 */
@Composable
inline fun <reified VM : ViewModel> appViewModel(crossinline create: AppContainer.() -> VM): VM {
    val context = LocalContext.current
    val container = (context.applicationContext as ZeroApp).container
    val store = remember(context) { context.findHostActivity() as? ViewModelStoreOwner }
        ?: checkNotNull(LocalViewModelStoreOwner.current) { "No ViewModelStoreOwner was provided" }
    return viewModel<VM>(
        viewModelStoreOwner = store,
        factory = viewModelFactory {
            initializer { container.create() }
        },
    )
}
