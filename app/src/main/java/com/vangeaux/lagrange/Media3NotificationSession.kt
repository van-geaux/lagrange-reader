package com.vangeaux.lagrange

import android.support.v4.media.session.MediaSessionCompat
import androidx.media.app.NotificationCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession

// The platform token is supported by both the compile-time and packaged Media3 versions.
@androidx.annotation.OptIn(UnstableApi::class)
internal fun NotificationCompat.MediaStyle.setMedia3Session(
    session: MediaSession
): NotificationCompat.MediaStyle = setMediaSession(MediaSessionCompat.Token.fromToken(session.platformToken))
