package com.vangeaux.lagrange

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import kotlin.math.max
import kotlin.math.min

/**
 * Window aspect ratios up to 17:10 are treated as tablet-like. Modern phones are normally wider
 * than 17:10, while common 16:10 and 4:3 tablets remain below the threshold.
 */
internal const val TABLET_AUTO_MAX_ASPECT_RATIO = 1.7f

@Immutable
internal data class TabletLayoutState(
    val enabled: Boolean,
    val preference: TabletLayoutMode
)

internal fun resolveTabletLayoutEnabled(
    preference: TabletLayoutMode,
    widthDp: Int,
    heightDp: Int
): Boolean {
    if (widthDp <= 0 || heightDp <= 0) return false
    return when (preference) {
        TabletLayoutMode.AUTO -> {
            val shortSide = min(widthDp, heightDp).toFloat()
            val longSide = max(widthDp, heightDp).toFloat()
            shortSide > 0f && (longSide / shortSide) <= TABLET_AUTO_MAX_ASPECT_RATIO
        }
        TabletLayoutMode.ALWAYS -> true
        TabletLayoutMode.LANDSCAPE_ONLY -> widthDp > heightDp
        TabletLayoutMode.NEVER -> false
    }
}

private val LocalTabletLayoutState = staticCompositionLocalOf {
    TabletLayoutState(enabled = false, preference = TabletLayoutMode.AUTO)
}

internal object TabletLayout {
    val state: TabletLayoutState
        @Composable
        get() = LocalTabletLayoutState.current
}

@Composable
internal fun ProvideTabletLayout(
    preference: TabletLayoutMode,
    content: @Composable () -> Unit
) {
    val configuration = LocalConfiguration.current
    val state = remember(
        preference,
        configuration.screenWidthDp,
        configuration.screenHeightDp
    ) {
        TabletLayoutState(
            enabled = resolveTabletLayoutEnabled(
                preference = preference,
                widthDp = configuration.screenWidthDp,
                heightDp = configuration.screenHeightDp
            ),
            preference = preference
        )
    }
    CompositionLocalProvider(LocalTabletLayoutState provides state, content = content)
}
