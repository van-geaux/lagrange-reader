package com.vangeaux.lagrange.provider.librarysource

import android.content.Context
import com.vangeaux.lagrange.ProfileSessionStore
import org.json.JSONObject
import java.util.Base64

internal data class LibrarySourceCredentials(val username: String, val password: String)

internal fun librarySourceBasicAuthorization(username: String, password: String): String? =
    username.takeIf(String::isNotBlank)?.takeIf { password.isNotBlank() }?.let {
        "Basic " + Base64.getEncoder().encodeToString("$it:$password".toByteArray(Charsets.UTF_8))
    }

internal class LibrarySourceCredentialsStore(context: Context) {
    private val sessions = ProfileSessionStore(context.applicationContext)

    fun read(sourceId: String): LibrarySourceCredentials? = runCatching {
        val json = sessions.read(sourceId)?.let(::JSONObject) ?: return null
        val username = json.optString("username").takeIf(String::isNotBlank) ?: return null
        LibrarySourceCredentials(username, json.optString("password"))
    }.getOrNull()

    fun write(sourceId: String, username: String, password: String) {
        sessions.write(
            sourceId,
            JSONObject().put("username", username).put("password", password).toString()
        )
    }

    fun clear(sourceId: String) = sessions.clear(sourceId)

    fun authorization(sourceId: String): String? = read(sourceId)?.let { (username, password) ->
        librarySourceBasicAuthorization(username, password)
    }
}
