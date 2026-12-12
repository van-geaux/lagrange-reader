package com.vangeaux.lagrange

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * True while server loss-friendly mode shows the offline library with its notice. The account is
 * kept then, so the profile menu also offers a deliberate sign-out next to "Sign in".
 */
internal fun BrowserState.offersSignOutWhileOffline(): Boolean =
    isOfflineSnapshot && offlineSessionNotice != null

/**
 * Persistent notice for server loss-friendly mode. It sits under the browser top bar so it
 * pushes content down instead of covering the first shelf, and it avoids animation so it is a
 * single clean refresh on e-ink panels.
 */
@Composable
internal fun OfflineSessionBanner(
    notice: OfflineSessionNotice,
    onSignIn: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val title = stringResource(
        when (notice) {
            OfflineSessionNotice.SIGNED_OUT -> R.string.offline_session_signed_out_title
            OfflineSessionNotice.SERVER_UNREACHABLE -> R.string.offline_session_server_unreachable_title
        }
    )
    val body = stringResource(
        when (notice) {
            OfflineSessionNotice.SIGNED_OUT -> R.string.offline_session_signed_out_body
            OfflineSessionNotice.SERVER_UNREACHABLE -> R.string.offline_session_server_unreachable_body
        }
    )
    val bannerDescription = stringResource(R.string.offline_session_banner_description)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("offline-session-banner")
            .semantics {
                contentDescription = bannerDescription
                liveRegion = LiveRegionMode.Polite
            },
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            when (notice) {
                OfflineSessionNotice.SIGNED_OUT -> OutlinedButton(
                    onClick = onSignIn,
                    modifier = Modifier.testTag("offline-session-sign-in")
                ) {
                    Text(stringResource(R.string.common_sign_in))
                }
                OfflineSessionNotice.SERVER_UNREACHABLE -> OutlinedButton(
                    onClick = onRetry,
                    modifier = Modifier.testTag("offline-session-retry")
                ) {
                    Text(stringResource(R.string.common_retry))
                }
            }
        }
    }
}

/**
 * Sign-in screen escape hatch for a profile whose account was synced on this device: lets the
 * user turn server loss-friendly mode on and open the offline library without a server.
 */
@Composable
internal fun OfflineLibraryLoginCard(
    serverLossFriendlyMode: Boolean,
    enabled: Boolean,
    onServerLossFriendlyModeChange: (Boolean) -> Unit,
    onOpenOfflineLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("login-offline-library"),
        shape = MaterialTheme.shapes.large,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.login_offline_library_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(R.string.login_offline_library_summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_server_loss_friendly_mode),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = serverLossFriendlyMode,
                    onCheckedChange = onServerLossFriendlyModeChange,
                    enabled = enabled,
                    modifier = Modifier.testTag("login-server-loss-friendly-mode")
                )
            }
            if (serverLossFriendlyMode) {
                OutlinedButton(
                    onClick = onOpenOfflineLibrary,
                    enabled = enabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("login-open-offline-library")
                ) {
                    Text(stringResource(R.string.login_open_offline_library))
                }
            }
        }
    }
}
