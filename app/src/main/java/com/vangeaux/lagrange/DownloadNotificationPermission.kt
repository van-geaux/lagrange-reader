package com.vangeaux.lagrange

import android.os.Build

internal fun shouldShowDownloadNotificationPermissionNotice(
    sdkInt: Int,
    notificationPermissionGranted: Boolean,
    noticeEnabled: Boolean
): Boolean =
    sdkInt >= Build.VERSION_CODES.TIRAMISU &&
        !notificationPermissionGranted &&
        noticeEnabled
