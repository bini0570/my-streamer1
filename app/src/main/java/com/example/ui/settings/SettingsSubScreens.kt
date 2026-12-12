package com.example.ui.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.view.SoundEffectConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.R
import com.example.data.preferences.AppPreferences
import com.example.ui.components.LocalHasFixedTopBanner
import com.example.ui.theme.BroadcastBannerTop
import com.example.ui.theme.BroadcastBrightEmerald
import com.example.ui.theme.BroadcastCoral
import com.example.ui.theme.BroadcastCyan
import com.example.ui.theme.BroadcastDeepEmerald
import com.example.ui.theme.BroadcastElevated
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastHairline
import com.example.ui.theme.BroadcastObsidian
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.ui.theme.BroadcastTextTertiary
import com.example.ui.theme.PremiumGlassCard
import com.example.ui.theme.glassSpecularBorder

@Composable
fun NotificationsSettingsScreen(
    preferences: AppPreferences,
    onToggleAll: (Boolean) -> Unit,
    onToggleMatchStarting: (Boolean) -> Unit,
    onToggleGoalAlerts: (Boolean) -> Unit,
    onToggleMatchResults: (Boolean) -> Unit,
    onToggleFavoriteTeams: (Boolean) -> Unit,
    onToggleFavoriteLeagues: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val requiresRuntimePermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    var hasNotificationPermission by remember {
        mutableStateOf(
            if (requiresRuntimePermission) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
        if (granted) {
            onToggleAll(true)
        }
    }

    val categoriesEnabled = preferences.notificationsEnabled && hasNotificationPermission

    SettingsSubPageScaffold(
        title = stringResource(R.string.settings_notifications_title),
        onBack = onBack,
        screenTag = "settings_notifications_screen",
        modifier = modifier
    ) {
        if (requiresRuntimePermission && !hasNotificationPermission) {
            item(key = "notif_permission_banner") {
                PremiumGlassCard(accentColor = BroadcastCoral.copy(alpha = 0.4f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsOff,
                            contentDescription = null,
                            tint = BroadcastCoral,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_notif_perm_title),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = BroadcastTextPrimary
                                )
                            )
                            Text(
                                text = stringResource(R.string.settings_notif_perm_desc),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = BroadcastTextSecondary
                                )
                            )
                        }
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BroadcastEmerald,
                                contentColor = com.example.ui.theme.BroadcastOnAccent
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("notif_request_permission_btn")
                        ) {
                            Text(stringResource(R.string.settings_notif_allow))
                        }
                    }
                }
            }
        }

        // Master switch card
        item(key = "notif_master_card") {
            PremiumGlassCard(accentColor = BroadcastEmerald.copy(alpha = 0.25f)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_notif_all),
                    subtitle = stringResource(R.string.settings_notif_all_desc),
                    checked = preferences.notificationsEnabled && hasNotificationPermission,
                    enabled = true,
                    onCheckedChange = { checked ->
                        if (checked && requiresRuntimePermission && !hasNotificationPermission) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onToggleAll(checked)
                        }
                    },
                    testTag = "switch_notifications_all"
                )
            }
        }

        // Independent notification category toggles
        item(key = "notif_categories_card") {
            PremiumGlassCard {
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_notif_match_starting),
                    subtitle = stringResource(R.string.settings_notif_match_starting_desc),
                    checked = preferences.notifyMatchStarting,
                    enabled = categoriesEnabled,
                    onCheckedChange = onToggleMatchStarting,
                    testTag = "switch_notify_match_starting"
                )
                SettingsRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_notif_goal_alerts),
                    subtitle = stringResource(R.string.settings_notif_goal_alerts_desc),
                    checked = preferences.notifyGoalAlerts,
                    enabled = categoriesEnabled,
                    onCheckedChange = onToggleGoalAlerts,
                    testTag = "switch_notify_goal_alerts"
                )
                SettingsRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_notif_match_results),
                    subtitle = stringResource(R.string.settings_notif_match_results_desc),
                    checked = preferences.notifyMatchResults,
                    enabled = categoriesEnabled,
                    onCheckedChange = onToggleMatchResults,
                    testTag = "switch_notify_match_results"
                )
                SettingsRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_notif_fav_teams),
                    subtitle = stringResource(R.string.settings_notif_fav_teams_desc),
                    checked = preferences.notifyFavoriteTeams,
                    enabled = categoriesEnabled,
                    onCheckedChange = onToggleFavoriteTeams,
                    testTag = "switch_notify_favorite_teams"
                )
                SettingsRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_notif_fav_leagues),
                    subtitle = stringResource(R.string.settings_notif_fav_leagues_desc),
                    checked = preferences.notifyFavoriteLeagues,
                    enabled = categoriesEnabled,
                    onCheckedChange = onToggleFavoriteLeagues,
                    testTag = "switch_notify_favorite_leagues"
                )
            }
        }
    }
}

@Composable
fun SoundSettingsScreen(
    preferences: AppPreferences,
    onToggleAppSounds: (Boolean) -> Unit,
    onToggleMatchSound: (Boolean) -> Unit,
    onToggleGoalSound: (Boolean) -> Unit,
    onToggleVibration: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val ringerMode = remember(context) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        am?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
    }
    val isDeviceSilent = ringerMode == AudioManager.RINGER_MODE_SILENT
    val isDeviceVibrateOnly = ringerMode == AudioManager.RINGER_MODE_VIBRATE

    fun playFeedbackIfPermitted(soundEnabled: Boolean) {
        if (soundEnabled && !isDeviceSilent && !isDeviceVibrateOnly) {
            runCatching { view.playSoundEffect(SoundEffectConstants.CLICK) }
        }
    }

    SettingsSubPageScaffold(
        title = stringResource(R.string.settings_sound_title),
        onBack = onBack,
        screenTag = "settings_sound_screen",
        modifier = modifier
    ) {
        if (isDeviceSilent || isDeviceVibrateOnly) {
            item(key = "device_sound_notice") {
                PremiumGlassCard(accentColor = BroadcastEmerald.copy(alpha = 0.35f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (isDeviceSilent) Icons.AutoMirrored.Filled.VolumeOff else Icons.Filled.Vibration,
                            contentDescription = null,
                            tint = BroadcastBrightEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (isDeviceSilent) {
                                stringResource(R.string.settings_device_silent_notice)
                            } else {
                                stringResource(R.string.settings_device_vibrate_notice)
                            },
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = BroadcastTextSecondary
                            )
                        )
                    }
                }
            }
        }

        item(key = "sound_controls_card") {
            PremiumGlassCard {
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_sound_app),
                    subtitle = stringResource(R.string.settings_sound_app_desc),
                    checked = preferences.soundEnabled,
                    enabled = true,
                    onCheckedChange = { enabled ->
                        onToggleAppSounds(enabled)
                        playFeedbackIfPermitted(enabled)
                    },
                    testTag = "switch_sound_app"
                )
                SettingsRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_sound_match),
                    subtitle = stringResource(R.string.settings_sound_match_desc),
                    checked = preferences.matchNotificationSoundEnabled,
                    enabled = true,
                    onCheckedChange = { enabled ->
                        onToggleMatchSound(enabled)
                        playFeedbackIfPermitted(enabled)
                    },
                    testTag = "switch_sound_match"
                )
                SettingsRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_sound_goal),
                    subtitle = stringResource(R.string.settings_sound_goal_desc),
                    checked = preferences.goalAlertSoundEnabled,
                    enabled = true,
                    onCheckedChange = { enabled ->
                        onToggleGoalSound(enabled)
                        playFeedbackIfPermitted(enabled)
                    },
                    testTag = "switch_sound_goal"
                )
                SettingsRowDivider()
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_sound_vibration),
                    subtitle = stringResource(R.string.settings_sound_vibration_desc),
                    checked = preferences.notificationVibrationEnabled,
                    enabled = true,
                    onCheckedChange = { enabled ->
                        onToggleVibration(enabled)
                        if (enabled && !isDeviceSilent) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    },
                    testTag = "switch_sound_vibration"
                )
            }
        }
    }
}

@Composable
fun AboutSettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val installedVersion = remember(context) {
        runCatching {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            pkgInfo.versionName?.takeIf { it.isNotBlank() }
        }.getOrNull() ?: BuildConfig.VERSION_NAME
    }

    SettingsSubPageScaffold(
        title = stringResource(R.string.settings_about_title),
        onBack = onBack,
        screenTag = "settings_about_screen",
        modifier = modifier
    ) {
        item(key = "about_identity_card") {
            PremiumGlassCard(accentColor = BroadcastEmerald.copy(alpha = 0.30f)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = BroadcastDeepEmerald,
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.2.dp, BroadcastEmerald.copy(alpha = 0.65f)),
                        modifier = Modifier.size(76.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.SportsSoccer,
                                contentDescription = stringResource(R.string.app_name),
                                tint = BroadcastBrightEmerald,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = BroadcastTextPrimary
                        ),
                        modifier = Modifier.testTag("about_app_name")
                    )

                    Text(
                        text = stringResource(R.string.about_short_description),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = BroadcastTextSecondary
                        ),
                        textAlign = TextAlign.Center
                    )

                    HorizontalDivider(
                        color = BroadcastHairline,
                        thickness = 0.75.dp,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )

                    Text(
                        text = stringResource(R.string.settings_app_version_format, installedVersion),
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = BroadcastTextTertiary,
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum"
                        ),
                        modifier = Modifier.testTag("about_app_version_text")
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.48f)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = BroadcastTextPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = BroadcastTextSecondary
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = BroadcastEmerald,
                uncheckedThumbColor = BroadcastTextSecondary,
                uncheckedTrackColor = BroadcastElevated,
                uncheckedBorderColor = BroadcastHairline
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(
        color = BroadcastHairline,
        thickness = 0.5.dp,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
private fun SettingsSubPageScaffold(
    title: String,
    onBack: () -> Unit,
    screenTag: String,
    modifier: Modifier = Modifier,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag(screenTag),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val hasFixedBanner = LocalHasFixedTopBanner.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(BroadcastBannerTop, BroadcastObsidian)))
                .then(if (!hasFixedBanner) Modifier.statusBarsPadding() else Modifier)
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("settings_sub_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = BroadcastTextPrimary
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = BroadcastTextPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                BroadcastEmerald.copy(alpha = 0.6f),
                                BroadcastCyan.copy(alpha = 0.7f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            content = content
        )
    }
}
