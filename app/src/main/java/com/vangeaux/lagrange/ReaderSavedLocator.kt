package com.vangeaux.lagrange

/**
 * Whether a PDF or comic reader opens at the locator it saved on this device instead of the page
 * the app asked for.
 *
 * The saved locator is the exact spot last read here, so it wins whenever it belongs to the
 * publication, unless the app's page came from elsewhere ([ReaderState.followInitialPage]). Then
 * the saved locator is out of date, whether the book moved on or back on another device.
 */
internal fun opensAtSavedLocator(followInitialPage: Boolean, savedLocatorIsValid: Boolean): Boolean =
    !followInitialPage && savedLocatorIsValid

/**
 * Whether a PDF or comic reader being created still has to open at the app's page.
 *
 * Only the first open of the reader's intent does. A reader recreated after rotation or process
 * death gets its intent back with the flag still set, so it goes by its saved state instead,
 * which clears the flag once the reader has opened. Otherwise it would jump back to the app's
 * page after the reader had moved on.
 */
internal fun readerFollowsInitialPageOnCreate(requestedByIntent: Boolean, savedState: Boolean?): Boolean =
    savedState ?: requestedByIntent
