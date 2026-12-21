package com.vangeaux.lagrange

import okhttp3.OkHttpClient

internal fun newRedirectDisabledOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .followRedirects(false)
    .followSslRedirects(false)
    .build()
