package com.dailybabel.android.devtools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.dailybabel.android.BuildConfig
import com.dailybabel.android.ui.components.primitives.BabelBadge
import com.dailybabel.android.ui.components.primitives.BabelBadgeTone
import com.dailybabel.android.ui.components.primitives.BabelButton
import com.dailybabel.android.ui.components.primitives.BabelButtonTone
import com.dailybabel.android.ui.theme.BabelTheme

/**
 * Dev Tools update panel (devtools flavor only; registered through
 * com.dailybabel.android.ui.library.DevToolsBridge). All chrome text is
 * English per AGENTS §3; no learned Japanese content lives here.
 */
@Composable
fun DevToolsPanel() {
    val context = LocalContext.current
    val manager = remember { GitHubUpdateManager(context) }
    DisposableEffect(manager) { onDispose { manager.destroy() } }

    val state by manager.state.collectAsState()
    var channel by remember { mutableStateOf(UpdateChannel.DEV_LATEST) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = BabelTheme.shapes.card,
        color = BabelTheme.colors.paperSubtle,
    ) {
        Column(
            modifier = Modifier.padding(BabelTheme.spacing.md),
            verticalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BabelBadge(text = "DEV TOOLS", tone = BabelBadgeTone.Section)
                Text(
                    text = "GitHub updater",
                    style = BabelTheme.typography.uiLabel,
                    color = BabelTheme.colors.inkSecondary,
                )
            }
            Text(
                text = "Installed: ${BuildConfig.VERSION_NAME} · vc ${BuildConfig.VERSION_CODE}" +
                    " · ${BuildConfig.GIT_COMMIT_SHA.take(7)}",
                style = BabelTheme.typography.microDiagnostic,
                color = BabelTheme.colors.inkMuted,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(BabelTheme.spacing.xs)) {
                UpdateChannel.entries.forEach { candidate ->
                    BabelButton(
                        label = candidate.label,
                        onClick = { channel = candidate },
                        tone = if (channel == candidate) {
                            BabelButtonTone.Ink
                        } else {
                            BabelButtonTone.Outline
                        },
                    )
                }
            }

            Spacer(Modifier.height(BabelTheme.spacing.xs))

            when (val current = state) {
                UpdateCheckState.Idle -> BabelButton(
                    label = "Check for Updates",
                    onClick = { manager.checkForUpdate(channel) },
                    modifier = Modifier.fillMaxWidth(),
                )

                UpdateCheckState.Checking -> StatusLine("Checking ${channel.label}…")
                UpdateCheckState.UpToDate -> StatusLine("Up to date.")
                UpdateCheckState.Verifying -> StatusLine("Verifying SHA-256…")

                is UpdateCheckState.Error -> StatusLine("Error: ${current.message}", isError = true)

                is UpdateCheckState.Downloading -> {
                    StatusLine("Downloading ${current.progress * 100f}%.")
                    LinearProgressIndicator(
                        progress = { current.progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = BabelTheme.colors.inkPrimary,
                        trackColor = BabelTheme.colors.paperRecessed,
                    )
                }

                is UpdateCheckState.UpdateAvailable -> {
                    StatusLine(
                        "Update available: ${current.info.tag} · ${current.info.shortSha} · " +
                            "vc ${current.info.versionCode}",
                    )
                    BabelButton(
                        label = "Download & Install",
                        onClick = { manager.downloadAndVerify(current.info) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                is UpdateCheckState.ReadyToInstall -> {
                    StatusLine("Verified. Launching installer…")
                    BabelButton(
                        label = "Install Update",
                        onClick = { manager.launchInstaller(current.info, current.apkFile) },
                        modifier = Modifier.fillMaxWidth(),
                        tone = BabelButtonTone.Ink,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusLine(text: String, isError: Boolean = false) {
    Text(
        text = text,
        style = BabelTheme.typography.microDiagnostic,
        color = if (isError) {
            BabelTheme.colors.redPenAccent
        } else {
            BabelTheme.colors.inkSecondary
        },
    )
}
