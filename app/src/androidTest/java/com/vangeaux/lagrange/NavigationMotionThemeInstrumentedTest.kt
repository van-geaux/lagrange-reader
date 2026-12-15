package com.vangeaux.lagrange

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class NavigationMotionThemeInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun colourEinkDisablesNavigationMotionUntilThemeAndReduceMotionAreBothOff() {
        val themeMode = mutableStateOf(AppThemeMode.COLOR_EINK)
        val reduceMotion = mutableStateOf(false)
        var disabled = false
        compose.setContent {
            CompositionLocalProvider(LocalReduceMotion provides reduceMotion.value) {
                BookOrbitTheme(themeMode = themeMode.value) {
                    val navigationDisabled = LocalNavigationMotionDisabled.current
                    SideEffect {
                        disabled = navigationDisabled
                    }
                }
            }
        }
        compose.waitForIdle()
        assertTrue(disabled)

        compose.runOnIdle {
            themeMode.value = AppThemeMode.OLED_BLACK
            reduceMotion.value = false
        }
        compose.waitForIdle()
        assertFalse(disabled)

        compose.runOnIdle {
            themeMode.value = AppThemeMode.COLOR_EINK
            reduceMotion.value = true
        }
        compose.waitForIdle()
        assertTrue(disabled)
    }
}
