package com.vangeaux.lagrange

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderSavedLocatorTest {
    @Test
    fun `a valid saved locator wins when the app's page is this device's own`() {
        assertTrue(opensAtSavedLocator(followInitialPage = false, savedLocatorIsValid = true))
    }

    @Test
    fun `the app's page wins when it came from elsewhere`() {
        assertFalse(opensAtSavedLocator(followInitialPage = true, savedLocatorIsValid = true))
    }

    @Test
    fun `a saved locator from another publication is never used`() {
        assertFalse(opensAtSavedLocator(followInitialPage = false, savedLocatorIsValid = false))
    }

    @Test
    fun `a newly created reader follows the app's page when the intent asks`() {
        assertTrue(readerFollowsInitialPageOnCreate(requestedByIntent = true, savedState = null))
        assertFalse(readerFollowsInitialPageOnCreate(requestedByIntent = false, savedState = null))
    }

    @Test
    fun `a recreated reader that already opened does not jump back to the app's page`() {
        assertFalse(readerFollowsInitialPageOnCreate(requestedByIntent = true, savedState = false))
    }

    @Test
    fun `a reader recreated before it opened still follows the app's page`() {
        assertTrue(readerFollowsInitialPageOnCreate(requestedByIntent = true, savedState = true))
    }

    @Test
    fun `a reader that follows the app's page drops its saved locator before opening`() {
        assertTrue(forgetsSavedLocatorOnCreate(followInitialPage = true, isPreview = false))
    }

    @Test
    fun `a reader that keeps its own place keeps its saved locator`() {
        assertFalse(forgetsSavedLocatorOnCreate(followInitialPage = false, isPreview = false))
    }

    @Test
    fun `a preview never touches the saved locator`() {
        assertFalse(forgetsSavedLocatorOnCreate(followInitialPage = true, isPreview = true))
        assertFalse(forgetsSavedLocatorOnCreate(followInitialPage = false, isPreview = true))
    }
}
