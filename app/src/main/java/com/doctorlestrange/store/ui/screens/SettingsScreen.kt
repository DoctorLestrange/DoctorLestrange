package com.doctorlestrange.store.ui.screens

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.doctorlestrange.store.BuildConfig
import com.doctorlestrange.store.R
import com.doctorlestrange.store.data.remote.GitHubClient
import com.doctorlestrange.store.ui.components.SectionHeader
import com.doctorlestrange.store.ui.components.StatusPill
import com.doctorlestrange.store.ui.components.StudioCard
import com.doctorlestrange.store.ui.theme.AmoledBackground
import com.doctorlestrange.store.ui.theme.AppAccentPreset
import com.doctorlestrange.store.ui.theme.AppThemeMode
import com.doctorlestrange.store.ui.theme.CardDensity
import com.doctorlestrange.store.ui.theme.DaylightBackground
import com.doctorlestrange.store.ui.theme.GraphiteBackground
import com.doctorlestrange.store.ui.theme.JetBrainsMonoFontFamily
import com.doctorlestrange.store.ui.theme.LocalStudioColors
import com.doctorlestrange.store.ui.theme.StudioMotion
import com.doctorlestrange.store.ui.theme.TerminalBackground
import com.doctorlestrange.store.ui.theme.contrastingOnColor
import com.doctorlestrange.store.ui.theme.rememberStudioHaptics
import com.doctorlestrange.store.ui.viewmodel.SettingsUiState
import com.doctorlestrange.store.util.Formatters

@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onBack: (() -> Unit)? = null,
    onSelectTheme: (AppThemeMode) -> Unit,
    onSelectAccent: (AppAccentPreset) -> Unit,
    onSelectDensity: (CardDensity) -> Unit,
    onSelectStartTab: (String) -> Unit,
    onToggleShowForks: (Boolean) -> Unit,
    onToggleShowArchived: (Boolean) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onToggleShowHandle: (Boolean) -> Unit,
    onToggleForceDark: (Boolean) -> Unit,
    onToggleVerifyApkHash: (Boolean) -> Unit,
    onToggleRequireApkHash: (Boolean) -> Unit,
    onSelectCacheTtl: (Int) -> Unit,
    onSaveToken: (String) -> Unit,
    onClearToken: () -> Unit,
    onClearCache: () -> Unit,
    onClearApks: () -> Unit,
    onOpenExternal: (String) -> Unit
) {
    val settings = uiState.settings
    val studio = LocalStudioColors.current
    val haptics = rememberStudioHaptics()
    val rate = uiState.rateLimit

    var tokenDraft by remember(settings.githubToken) { mutableStateOf(settings.githubToken) }
    var tokenVisible by remember { mutableStateOf(false) }
    var confirmClearCache by remember { mutableStateOf(false) }
    var confirmClearApks by remember { mutableStateOf(false) }
    var showTokenGuide by remember { mutableStateOf(false) }

    if (showTokenGuide) {
        AlertDialog(
            onDismissRequest = { showTokenGuide = false },
            title = { Text("Get a GitHub Token") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TokenGuideStep(
                        number = "1",
                        text = "Open GitHub → Settings → Developer settings → Personal access tokens → Fine-grained tokens."
                    )
                    TokenGuideStep(
                        number = "2",
                        text = "Select Generate new token, name it (e.g. DoctorLestrange), and choose an expiration."
                    )
                    TokenGuideStep(
                        number = "3",
                        text = "Keep Repository access on Public repositories (read-only) — no extra scopes are needed."
                    )
                    TokenGuideStep(
                        number = "4",
                        text = "Click Generate token, copy the github_pat_… string, and paste it here."
                    )
                    Text(
                        text = "Stored only on this device. You can revoke it anytime in GitHub settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                onOpenExternal("https://docs.github.com/en/authentication/keeping-your-account-and-data-secure/managing-your-personal-access-tokens")
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Read GitHub Docs guide",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showTokenGuide = false
                    onOpenExternal("https://github.com/settings/personal-access-tokens/new")
                }) {
                    Text("Open GitHub")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTokenGuide = false }) {
                    Text("Close")
                }
            }
        )
    }

    if (confirmClearCache) {
        AlertDialog(
            onDismissRequest = { confirmClearCache = false },
            title = { Text("Clear GitHub Cache?") },
            text = { Text("Removes cached profile, repositories, releases, and READMEs, then fetches fresh data from GitHub.") },
            confirmButton = {
                Button(onClick = {
                    confirmClearCache = false
                    onClearCache()
                }) { Text("Clear & Sync") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearCache = false }) { Text("Cancel") }
            }
        )
    }

    if (confirmClearApks) {
        AlertDialog(
            onDismissRequest = { confirmClearApks = false },
            title = { Text("Delete Downloaded APKs?") },
            text = { Text("Frees ${Formatters.formatBytes(uiState.downloadedCacheBytes)} of downloaded installer files. Installed apps remain untouched.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmClearApks = false
                        onClearApks()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = studio.statusError,
                        contentColor = studio.onStatusError
                    )
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearApks = false }) { Text("Cancel") }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = if (onBack != null) 4.dp else 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = 4.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.content_desc_back),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Column {
                Text(
                    text = "Settings",
                    style = if (onBack != null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (onBack == null) {
                    Text(
                        text = "Themes, GitHub API & local cache",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Appearance
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SectionHeader(title = "Appearance", subtitle = "Choose a studio theme & accent")
                    StudioCard(contentPadding = PaddingValues(vertical = 8.dp, horizontal = 12.dp)) {
                        AppThemeMode.entries.forEachIndexed { idx, mode ->
                            val selected = settings.themeMode == mode
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (!selected) haptics.confirm() else haptics.tick()
                                        onSelectTheme(mode)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 12.dp)
                                    .testTag("theme_option_${mode.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ThemeMiniSwatch(mode = mode, accentPreset = settings.accentPreset)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (mode == AppThemeMode.MATERIAL_YOU && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                                            "Follows system light/dark mode (Android 11 & below)"
                                        } else {
                                            mode.subtitle
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected theme",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            if (idx < AppThemeMode.entries.lastIndex) {
                                HorizontalDivider(color = studio.hairline, thickness = 0.75.dp)
                            }
                        }
                    }

                    // Accent color swatches
                    StudioCard {
                        Text(
                            text = "Accent Color",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val isMaterialYouDynamic =
                            settings.themeMode == AppThemeMode.MATERIAL_YOU && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                        if (isMaterialYouDynamic) {
                            Text(
                                text = "Overridden by Material You wallpaper colors — switch theme above to customize",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer { alpha = if (isMaterialYouDynamic) 0.42f else 1f },
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            AppAccentPreset.entries.forEach { preset ->
                                val selected = settings.accentPreset == preset
                                val color = preset.colorFor(studio.isDark)
                                val swatchScale by animateFloatAsState(
                                    targetValue = if (selected) 1.12f else 1f,
                                    animationSpec = StudioMotion.PressSpring,
                                    label = "accent_scale_${preset.id}"
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            haptics.confirm()
                                            onSelectAccent(preset)
                                        }
                                        .testTag("accent_${preset.id}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .graphicsLayer {
                                                scaleX = swatchScale
                                                scaleY = swatchScale
                                            }
                                            .clip(CircleShape)
                                            .background(color)
                                            .then(
                                                if (selected) Modifier.border(
                                                    2.5.dp,
                                                    MaterialTheme.colorScheme.onSurface,
                                                    CircleShape
                                                ) else Modifier
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = preset.label,
                                                tint = contrastingOnColor(color),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = studio.hairline, thickness = 0.75.dp)
                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "Card Density",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CardDensity.entries.forEach { density ->
                                FilterChip(
                                    selected = settings.cardDensity == density,
                                    onClick = {
                                        haptics.tick()
                                        onSelectDensity(density)
                                    },
                                    label = { Text(density.label) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Start Screen",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("home" to "Home", "store" to "Apps", "web" to "Web", "repos" to "Repos").forEach { (id, label) ->
                                FilterChip(
                                    selected = settings.startTab == id,
                                    onClick = {
                                        haptics.tick()
                                        onSelectStartTab(id)
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            }

            // Web App Launcher Preferences
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SectionHeader(title = "Web App Launcher")
                    StudioCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                        SettingSwitchRow(
                            title = "Keep screen awake",
                            subtitle = "Prevent sleep during games or tools",
                            checked = settings.webViewKeepScreenOn,
                            onCheckedChange = onToggleKeepScreenOn
                        )
                        HorizontalDivider(color = studio.hairline, thickness = 0.75.dp)
                        SettingSwitchRow(
                            title = "Corner quick-menu button",
                            subtitle = "Draggable dot for reload, browser handoff & exit",
                            checked = settings.webViewShowHandle,
                            onCheckedChange = onToggleShowHandle
                        )
                        HorizontalDivider(color = studio.hairline, thickness = 0.75.dp)
                        SettingSwitchRow(
                            title = "Force web dark mode",
                            subtitle = "Algorithmic darkening on Android 13+ sites",
                            checked = settings.webViewForceDark,
                            onCheckedChange = onToggleForceDark
                        )
                    }
                }
            }

            // APK Download Security
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SectionHeader(
                        title = "APK Security",
                        subtitle = "Verify release downloads before install"
                    )
                    StudioCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                        SettingSwitchRow(
                            title = "Verify APK checksum (SHA-256)",
                            subtitle = "Checks GitHub API digests or release .sha256 files during download and re-verifies before install",
                            checked = settings.verifyApkHash,
                            onCheckedChange = onToggleVerifyApkHash,
                            switchTestTag = "settings_verify_hash_switch"
                        )
                        HorizontalDivider(color = studio.hairline, thickness = 0.75.dp)
                        SettingSwitchRow(
                            title = "Require checksum to install",
                            subtitle = "Block downloads if a release does not publish a SHA-256 hash",
                            checked = settings.requireApkHash,
                            enabled = settings.verifyApkHash,
                            onCheckedChange = onToggleRequireApkHash,
                            switchTestTag = "settings_require_hash_switch"
                        )
                    }
                }
            }

            // Repository Visibility
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SectionHeader(title = "Repositories")
                    StudioCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                        SettingSwitchRow(
                            title = "Show forked repositories",
                            subtitle = "Include forks across Dashboard & Explorer",
                            checked = settings.showForks,
                            onCheckedChange = onToggleShowForks
                        )
                        HorizontalDivider(color = studio.hairline, thickness = 0.75.dp)
                        SettingSwitchRow(
                            title = "Show archived repositories",
                            subtitle = "Include read-only archived projects",
                            checked = settings.showArchived,
                            onCheckedChange = onToggleShowArchived
                        )
                    }
                }
            }

            // GitHub API & Token
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SectionHeader(title = "GitHub API & Cache")
                    StudioCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Rate Limit Quota",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            StatusPill(
                                text = if (rate.isAuthenticated) "AUTH · 5000/HR" else "PUBLIC · ${rate.limit}/HR",
                                color = if (rate.isAuthenticated) studio.statusLive else MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        val frac = if (rate.limit > 0) (rate.remaining.toFloat() / rate.limit.toFloat()).coerceIn(0f, 1f) else 0f
                        LinearProgressIndicator(
                            progress = { frac },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(100.dp)),
                            color = if (frac < 0.15f) studio.statusUpdate else MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${rate.remaining} of ${rate.limit} requests remaining" +
                                if (rate.resetEpochSeconds > 0L) " · Resets in ${Formatters.formatResetCountdown(rate.resetEpochSeconds)}" else "",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = studio.hairline, thickness = 0.75.dp)
                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "Optional Personal Access Token",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Stored privately on device only. Raises GitHub API limit from 60 to 5,000 req/hr for scanning all releases.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    haptics.tap()
                                    showTokenGuide = true
                                }
                                .padding(vertical = 4.dp, horizontal = 2.dp)
                                .testTag("settings_token_guide_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "How to get a token",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = tokenDraft,
                            onValueChange = { tokenDraft = it },
                            placeholder = { Text("ghp_… or github_pat_…") },
                            leadingIcon = { Icon(Icons.Rounded.Key, null, modifier = Modifier.size(18.dp)) },
                            trailingIcon = {
                                IconButton(onClick = { tokenVisible = !tokenVisible }) {
                                    Icon(
                                        imageVector = if (tokenVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = "Toggle token visibility",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            },
                            visualTransformation = if (tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                autoCorrectEnabled = false,
                                keyboardType = KeyboardType.Password
                            ),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_token_input")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            val trimmedDraft = tokenDraft.trim()
                            Button(
                                onClick = { onSaveToken(trimmedDraft) },
                                enabled = !uiState.isVerifyingToken && trimmedDraft.isNotEmpty() && trimmedDraft != settings.githubToken,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (uiState.isVerifyingToken) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Verifying…")
                                } else {
                                    Text("Verify & Save")
                                }
                            }
                            if (settings.githubToken.isNotBlank()) {
                                OutlinedButton(onClick = {
                                    tokenDraft = ""
                                    onClearToken()
                                }) {
                                    Text("Clear")
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = studio.hairline, thickness = 0.75.dp)
                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "Auto-refresh cache interval",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(15 to "15m", 30 to "30m", 60 to "1h", 360 to "6h").forEach { (mins, label) ->
                                FilterChip(
                                    selected = settings.cacheTtlMinutes == mins,
                                    onClick = { onSelectCacheTtl(mins) },
                                    label = { Text(label) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { confirmClearCache = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Clear Cache")
                            }
                            OutlinedButton(
                                onClick = { confirmClearApks = true },
                                enabled = uiState.downloadedCacheBytes > 0L,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("APKs (${Formatters.formatBytes(uiState.downloadedCacheBytes)})")
                            }
                        }
                    }
                }
            }

            // About
            item {
                StudioCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp)
                ) {
                    Text(
                        text = "DoctorLestrange",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "v${BuildConfig.VERSION_NAME} · Offline-first GitHub companion",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { onOpenExternal(GitHubClient.GITHUB_PROFILE_URL) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("GitHub")
                        }
                        OutlinedButton(
                            onClick = { onOpenExternal(GitHubClient.PORTFOLIO_URL) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Portfolio")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeMiniSwatch(mode: AppThemeMode, accentPreset: AppAccentPreset) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val (bg, accent) = remember(mode, accentPreset, systemDark, context) {
        when (mode) {
            AppThemeMode.DARK_GRAPHITE -> GraphiteBackground to accentPreset.darkColor
            AppThemeMode.AMOLED_OBSIDIAN -> AmoledBackground to accentPreset.darkColor
            AppThemeMode.EDITORIAL_DAYLIGHT -> DaylightBackground to accentPreset.lightColor
            AppThemeMode.TERMINAL_PHOSPHOR -> TerminalBackground to accentPreset.darkColor
            AppThemeMode.MATERIAL_YOU -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val dyn = if (systemDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                    dyn.background to dyn.primary
                } else if (systemDark) {
                    GraphiteBackground to accentPreset.darkColor
                } else {
                    DaylightBackground to accentPreset.lightColor
                }
            }
        }
    }
    Surface(
        modifier = Modifier.size(34.dp),
        shape = RoundedCornerShape(10.dp),
        color = bg,
        border = BorderStroke(1.dp, LocalStudioColors.current.hairline)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
        }
    }
}

@Composable
private fun TokenGuideStep(number: String, text: String) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "$number.",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    switchTestTag: String? = null
) {
    val haptics = rememberStudioHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = { next ->
                haptics.toggle(next)
                onCheckedChange(next)
            },
            modifier = if (switchTestTag != null) Modifier.testTag(switchTestTag) else Modifier
        )
    }
}
