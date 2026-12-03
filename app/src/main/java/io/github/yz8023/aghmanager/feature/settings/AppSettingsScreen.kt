package io.github.yz8023.aghmanager.feature.settings

import android.app.Activity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.shapes.Capsule
import com.zeroui.kit.components.ArrowPreference
import com.zeroui.kit.components.Card
import com.zeroui.kit.components.ConfirmDialog
import com.zeroui.kit.components.DropdownPreference
import com.zeroui.kit.components.Icon
import com.zeroui.kit.components.ListCard
import com.zeroui.kit.components.PreferenceIcon
import com.zeroui.kit.components.SectionTitle
import com.zeroui.kit.components.SettingIcons
import com.zeroui.kit.components.SwitchPreference
import com.zeroui.kit.components.Text
import com.zeroui.kit.effect.BgEffectBackground
import com.zeroui.kit.glass.LiquidSlider
import com.zeroui.kit.glass.liquidGlass
import com.zeroui.kit.glass.liquidSource
import com.zeroui.kit.glass.rememberLiquidBackdrop
import io.github.yz8023.aghmanager.BuildConfig
import io.github.yz8023.aghmanager.R
import io.github.yz8023.aghmanager.data.CrashLogger
import io.github.yz8023.aghmanager.data.LauncherIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.icon.extended.Sort
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.zeroui.kit.components.PressFeedback
import kotlin.math.roundToInt

/** Repository used for update checks and the source link. */
const val AppRepository = "yz8023/adg-vpn"

private val GlassIntensityRange = 0.25f..2f

private val RowCardModifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)

/** Application settings list. */
@Composable
fun AppSettingsPage(
    pad: PaddingValues,
    onTheme: () -> Unit,
    onAbout: () -> Unit,
) {
    val context = LocalContext.current
    val controller = LocalAppController.current
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = pad) {
        item { SectionTitle(stringResource(R.string.appearance)) }
        item {
            ListCard(RowCardModifier) {
                ArrowPreference(
                    title = stringResource(R.string.theme_settings),
                    startAction = { PreferenceIcon(SettingIcons.theme) },
                    summary = stringResource(R.string.theme_settings_sub),
                    onClick = onTheme,
                )
            }
        }

        item { SectionTitle(stringResource(R.string.language)) }
        item {
            ListCard(RowCardModifier) {
                DropdownPreference(
                    title = stringResource(R.string.language),
                    startAction = { PreferenceIcon(SettingIcons.translate) },
                    summary = stringResource(R.string.language_sub),
                    items = listOf(
                        stringResource(R.string.lang_system),
                        stringResource(R.string.lang_zh),
                        stringResource(R.string.lang_en),
                        stringResource(R.string.lang_ru),
                    ),
                    selectedIndex = controller.settings.language.coerceIn(0, 3),
                    onSelectedIndexChange = { index ->
                        if (index != controller.settings.language) {
                            controller.setLanguage(index)
                            (context as? Activity)?.recreate()
                        }
                    },
                )
            }
        }

        item { SectionTitle(stringResource(R.string.log_section)) }
        item {
            ListCard(RowCardModifier) {
                SwitchPreference(
                    title = stringResource(R.string.app_log),
                    startAction = { PreferenceIcon(SettingIcons.appLog) },
                    summary = stringResource(R.string.app_log_sub),
                    checked = controller.settings.crashLog,
                    onCheckedChange = {
                        controller.setCrashLog(it)
                        CrashLogger.setEnabled(it)
                    },
                )
            }
        }

        item { SectionTitle(stringResource(R.string.privacy_section)) }
        item {
            var iconVisible by remember { mutableStateOf(LauncherIcon.isVisible(context)) }
            var showHideConfirm by remember { mutableStateOf(false) }
            ListCard(RowCardModifier) {
                SwitchPreference(
                    title = stringResource(R.string.hide_launcher_icon),
                    startAction = { PreferenceIcon(SettingIcons.hideLauncher) },
                    summary = stringResource(R.string.hide_launcher_icon_sub),
                    checked = !iconVisible,
                    onCheckedChange = { hide ->
                        if (hide) {
                            showHideConfirm = true
                        } else {
                            iconVisible = true
                            LauncherIcon.setVisible(context, true)
                        }
                    },
                )
            }
            if (showHideConfirm) {
                ConfirmDialog(
                    title = stringResource(R.string.hide_launcher_icon),
                    message = stringResource(R.string.hide_launcher_icon_confirm_msg),
                    confirmText = stringResource(R.string.hide_launcher_icon_do),
                    onDismiss = { showHideConfirm = false },
                    onConfirm = {
                        showHideConfirm = false
                        iconVisible = false
                        LauncherIcon.setVisible(context, false)
                    },
                )
            }
        }

        item { SectionTitle(stringResource(R.string.others)) }
        item {
            ListCard(RowCardModifier) {
                ArrowPreference(
                    title = stringResource(R.string.about),
                    startAction = { PreferenceIcon(SettingIcons.about) },
                    summary = stringResource(R.string.about_sub),
                    onClick = onAbout,
                )
            }
        }
    }
}

/** Liquid Glass strength page with a live preview. */
@Composable
fun GlassIntensityPage(pad: PaddingValues) {
    val controller = LocalAppController.current
    var draft by remember(controller.glassIntensity) { mutableIntStateOf(controller.glassIntensity) }
    val draftPercent by rememberUpdatedState(draft)
    val intensityProvider = remember { { draftPercent / 100f } }
    val intensity = draft / 100f
    val previewBackdrop = rememberLiquidBackdrop()
    val iconTint = MiuixTheme.colorScheme.onSurfaceVariantSummary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(pad)
            .padding(horizontal = 12.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .clip(RoundedCornerShape(28.dp)),
        ) {
            // 原来这里是一张 42KB 的 glass_preview.webp；改成现场绘制的渐变场景，
            // 视觉效果等价（玻璃只需要底色和形状来折射），APK 直接省下 42KB。
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .liquidSource(previewBackdrop)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                Color(0xFF4E7DF0),
                                Color(0xFF8A5BEF),
                                Color(0xFFE85B8A),
                            ),
                        ),
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 26.dp, top = 20.dp)
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFFD66B).copy(alpha = 0.92f)),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 24.dp, top = 52.dp)
                        .size(110.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF63E6C3).copy(alpha = 0.55f)),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 64.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.35f)),
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .liquidGlass(backdrop = previewBackdrop, shape = { Capsule() }, intensity = intensity)
                        .size(44.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(imageVector = MiuixIcons.Sort, contentDescription = null, tint = Color.White)
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .liquidGlass(backdrop = previewBackdrop, shape = { Capsule() }, intensity = intensity)
                        .height(44.dp)
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = MiuixIcons.Search,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                    )
                    Text(
                        text = stringResource(R.string.glass_preview_search),
                        color = Color.White.copy(alpha = 0.85f),
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        Card(
            cornerRadius = 26.dp,
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                GlassScaleIcon(filled = false, tint = iconTint)
                LiquidSlider(
                    value = intensityProvider,
                    onValueChange = { draft = (it * 100f).roundToInt() },
                    onValueChangeFinished = { controller.setGlassIntensity(draft) },
                    modifier = Modifier.weight(1f),
                    valueRange = GlassIntensityRange,
                    trackHeight = 8.dp,
                    knobWidth = 40.dp,
                    knobHeight = 28.dp,
                    tickCount = 3,
                    intensity = intensity,
                )
                GlassScaleIcon(filled = true, tint = iconTint)
            }
        }

        Spacer(Modifier.height(12.dp))

        Text(
            text = stringResource(R.string.glass_intensity_desc),
            modifier = Modifier.padding(horizontal = 12.dp),
            fontSize = 13.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun GlassScaleIcon(filled: Boolean, tint: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val stroke = 1.6f.dp.toPx()
        val box = size.minDimension * 0.66f
        val radius = CornerRadius(4f.dp.toPx())
        drawRoundRect(
            color = tint,
            topLeft = Offset(size.width - box, 0f),
            size = Size(box, box),
            cornerRadius = radius,
            style = Stroke(stroke),
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(0f, size.height - box),
            size = Size(box, box),
            cornerRadius = radius,
            style = if (filled) Fill else Stroke(stroke),
        )
    }
}

/** Opens a URL in the browser; returns false when no browser is available. */
private fun openUrl(context: android.content.Context, url: String): Boolean {
    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
        .addCategory(android.content.Intent.CATEGORY_BROWSABLE)
    return runCatching { context.startActivity(intent); true }.getOrDefault(false)
}

/** About page with the version, project links and the open source list. */
@Composable
fun AboutPage(
    pad: PaddingValues,
    onLicenses: () -> Unit,
    onContributors: () -> Unit,
) {
    val context = LocalContext.current
    val controller = LocalAppController.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = pad,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(28.dp))
                Image(
                    painter = painterResource(R.drawable.ic_logo),
                    contentDescription = stringResource(R.string.app_icon),
                    modifier = Modifier
                        .size(88.dp)
                        .clip(RoundedCornerShape(22.dp)),
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                    fontSize = 14.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(28.dp))
            }
        }
        item {
            ListCard(RowCardModifier) {
                ArrowPreference(
                    title = stringResource(R.string.github_repo),
                    startAction = { PreferenceIcon(SettingIcons.github) },
                    summary = "github.com/$AppRepository",
                    onClick = { openUrl(context, "https://github.com/$AppRepository") },
                )
                ArrowPreference(
                    title = stringResource(R.string.agh_project),
                    startAction = { PreferenceIcon(SettingIcons.layers) },
                    summary = stringResource(R.string.agh_project_sub),
                    onClick = { openUrl(context, "https://github.com/AdguardTeam/AdGuardHome") },
                )
            }
        }
        item { SectionTitle(stringResource(R.string.others)) }
        item {
            ListCard(RowCardModifier) {
                ArrowPreference(
                    title = stringResource(R.string.open_source_licenses),
                    startAction = { PreferenceIcon(SettingIcons.licenses) },
                    summary = stringResource(R.string.open_source_licenses_sub),
                    onClick = onLicenses,
                )
                ArrowPreference(
                    title = stringResource(R.string.contributors_title),
                    startAction = { PreferenceIcon(SettingIcons.contributors) },
                    summary = stringResource(R.string.contributors_sub),
                    onClick = onContributors,
                )
                ArrowPreference(
                    title = stringResource(R.string.replay_welcome),
                    startAction = { PreferenceIcon(SettingIcons.refreshRate) },
                    summary = stringResource(R.string.replay_welcome_sub),
                    onClick = { controller.replayWelcome() },
                )
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun LicenseChip(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.12f))
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.primary,
        )
    }
}

/** Third-party libraries used by this app. */
@Composable
fun LicensesPage(pad: PaddingValues) {
    val context = LocalContext.current
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = pad) {
        item { SectionTitle(stringResource(R.string.dependencies_title)) }
        items(Licenses, key = { it.name }) { library ->
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
                pressFeedbackType = PressFeedback.Sink,
                showIndication = true,
                onClick = { openUrl(context, library.homepage) },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = library.name,
                        modifier = Modifier.weight(1f),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = library.homepage.removePrefix("https://"),
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(14.dp))
                LicenseChip(library.license)
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

/** An open source project this app builds on. */
private data class License(val name: String, val license: String, val homepage: String)

/** name, license, homepage. */
private val Licenses = listOf(
    License("AdGuard Home", "GPL-3.0", "https://github.com/AdguardTeam/AdGuardHome"),
    License("ZeroUI", "Apache-2.0", "https://github.com/Xocio/ZeroUI"),
    License("Miuix", "Apache-2.0", "https://github.com/miuix-kotlin-multiplatform/miuix"),
    License("Jetpack Compose", "Apache-2.0", "https://developer.android.com/jetpack/compose"),
    License("Material Kolor", "MIT", "https://github.com/jordond/materialkolor"),
    License("Kyant Backdrop", "Apache-2.0", "https://github.com/kyant0/kyant-backdrop"),
    License("Kyant Shapes", "Apache-2.0", "https://github.com/kyant0/kyant-shapes"),
)

/** Credits for the upstream projects. */
@Composable
fun ContributorsPage(pad: PaddingValues) {
    val context = LocalContext.current
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = pad) {
        item { SectionTitle(stringResource(R.string.contributors_title)) }
        items(Contributors, key = { it.name }) { person ->
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
                pressFeedbackType = PressFeedback.Sink,
                showIndication = true,
                onClick = { openUrl(context, person.homepage) },
            ) {
                Text(
                    text = person.name,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = person.role,
                    fontSize = 14.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

/** A project or person this app builds on. */
private data class Contributor(val name: String, val role: String, val homepage: String)

/** name, role, homepage. */
private val Contributors = listOf(
    Contributor("AdGuard Team", "AdGuard Home 原项目", "https://github.com/AdguardTeam"),
    Contributor("Xocio", "ZeroUI 应用壳", "https://github.com/Xocio"),
    Contributor("Miuix", "Compose 组件库", "https://github.com/miuix-kotlin-multiplatform"),
)
