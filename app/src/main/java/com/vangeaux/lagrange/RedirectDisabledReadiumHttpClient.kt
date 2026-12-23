package com.vangeaux.lagrange

import java.io.ByteArrayInputStream
import java.io.FilterInputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import org.readium.r2.shared.util.ThrowableError
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.util.http.HttpClient
import org.readium.r2.shared.util.http.HttpError
import org.readium.r2.shared.util.http.HttpRequest
import org.readium.r2.shared.util.http.HttpResponse
import org.readium.r2.shared.util.http.HttpStatus
import org.readium.r2.shared.util.http.HttpStreamResponse
import org.readium.r2.shared.util.mediatype.MediaType
import java.util.concurrent.TimeUnit

/** Readium transport that rejects redirects before credentials can escape their source URL. */
internal class RedirectDisabledReadiumHttpClient : HttpClient {
    private val baseClient = newRedirectDisabledOkHttpClient()

    override suspend fun stream(request: HttpRequest): Try<HttpStreamResponse, HttpError> = withContext(Dispatchers.IO) {
        try {
            val client = baseClient.newBuilder().apply {
                request.connectTimeout?.let {
                    connectTimeout(it.inWholeMilliseconds, TimeUnit.MILLISECONDS)
                }
                request.readTimeout?.let {
                    readTimeout(it.inWholeMilliseconds, TimeUnit.MILLISECONDS)
                }
            }.build()
            val response = client.newCall(request.toOkHttpRequest()).execute()
            val code = response.code
            if (code in 300..399) {
                response.close()
                return@withContext Try.failure(
                    HttpError.Redirection(ThrowableError(IOException("HTTP redirects are disabled for authenticated media.")))
                )
            }

            val body = response.body
            val mediaType = body?.contentType()?.toString()?.let { MediaType(it) }
            val httpResponse = HttpResponse(
                request = request,
                url = request.url,
                statusCode = HttpStatus(code),
                headers = response.headers.toMultimap(),
                mediaType = mediaType
            )
            if (code !in 200..299) {
                val errorBody = body?.bytes()
                response.close()
                return@withContext Try.failure(
                    HttpError.ErrorResponse(HttpStatus(code), mediaType, errorBody)
                )
            }

            val stream = body?.byteStream()?.let { input ->
                object : FilterInputStream(input) {
                    override fun close() {
                        try {
                            super.close()
                        } finally {
                            response.close()
                        }
                    }
                }
            } ?: ByteArrayInputStream(ByteArray(0)).also { response.close() }
            Try.success(HttpStreamResponse(httpResponse, stream))
        } catch (error: IOException) {
            Try.failure(HttpError.IO(error))
        } catch (error: IllegalArgumentException) {
            Try.failure(HttpError.IO(error))
        }
    }

    private fun HttpRequest.toOkHttpRequest(): Request {
        val contentType = headers.entries
            .firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }
            ?.value?.firstOrNull()?.toMediaTypeOrNull()
        val requestBody = when (val requestBody = body) {
            is HttpRequest.Body.Bytes -> requestBody.bytes.toRequestBody(contentType)
            is HttpRequest.Body.File -> requestBody.file.asRequestBody(contentType)
            null -> when (method) {
                HttpRequest.Method.POST, HttpRequest.Method.PUT, HttpRequest.Method.PATCH ->
                    ByteArray(0).toRequestBody(contentType)
                else -> null
            }
        }
        return Request.Builder()
            .url(url.toString())
            .apply {
                headers.forEach { (name, values) -> values.forEach { addHeader(name, it) } }
            }
            .method(method.name, requestBody)
            .build()
    }
}
