package com.nuvio.tv.updater

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

internal object UpdaterNetworkPolicy {
    private val ALLOWED_HOSTS = setOf(
        "api.github.com",
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com"
    )

    private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)

    fun isAllowedUrl(url: String): Boolean {
        val parsed = url.toHttpUrlOrNull() ?: return false
        if (parsed.scheme != "https") return false
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return false
        val host = parsed.host.lowercase()
        return host.isNotBlank() && !host.endsWith(".") && host in ALLOWED_HOSTS
    }

    fun isAllowedDownloadUrl(url: String): Boolean = isAllowedUrl(url)

    fun buildIsolatedClient(
        connectTimeoutSeconds: Long = 15,
        readTimeoutSeconds: Long = 60
    ): OkHttpClient =
        OkHttpClient.Builder()
            .cache(null)
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(connectTimeoutSeconds, TimeUnit.SECONDS)
            .readTimeout(readTimeoutSeconds, TimeUnit.SECONDS)
            .build()

    fun executeWithValidatedRedirects(
        client: OkHttpClient,
        initialUrl: String,
        maxRedirects: Int = 5,
        onCallCreated: (Call) -> Unit = {}
    ): Response {
        if (!isAllowedUrl(initialUrl)) {
            throw SecurityException("Disallowed updater URL: $initialUrl")
        }

        var currentUrl = initialUrl
        var redirects = 0

        while (true) {
            val request = Request.Builder()
                .url(currentUrl)
                .get()
                .build()
            val call = client.newCall(request)
            onCallCreated(call)
            val response = call.execute()

            if (response.code !in REDIRECT_CODES) {
                return response
            }

            val location = response.header("Location")
            val resolvedUrl = if (!location.isNullOrBlank()) {
                response.request.url.resolve(location)?.toString()
            } else {
                null
            }
            response.close()

            if (location.isNullOrBlank()) {
                throw IOException("Redirect response missing Location header")
            }
            if (resolvedUrl == null) {
                throw SecurityException("Invalid redirect target URL")
            }
            if (redirects >= maxRedirects) {
                throw SecurityException("Too many redirects (max $maxRedirects)")
            }
            if (!isAllowedUrl(resolvedUrl)) {
                throw SecurityException("Disallowed redirect URL: $resolvedUrl")
            }

            currentUrl = resolvedUrl
            redirects++
        }
    }

    fun fetchTextSafely(
        client: OkHttpClient,
        url: String,
        maxBytes: Long = 64L * 1024L
    ): String {
        executeWithValidatedRedirects(client = client, initialUrl = url).use { response ->
            if (!response.isSuccessful) {
                throw IOException("Failed to fetch text: HTTP ${response.code}")
            }
            val body = response.body ?: throw IOException("Empty response body")
            val contentLength = body.contentLength()
            if (contentLength > maxBytes) {
                throw IOException("Response exceeds maximum allowed size ($maxBytes bytes)")
            }

            val out = ByteArrayOutputStream()
            val buffer = ByteArray(minOf(DEFAULT_BUFFER_SIZE, maxBytes.toInt().coerceAtLeast(1)))
            var totalRead = 0L
            body.byteStream().use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    totalRead += read
                    if (totalRead > maxBytes) {
                        throw IOException("Response exceeds maximum allowed size ($maxBytes bytes)")
                    }
                    out.write(buffer, 0, read)
                }
            }
            return out.toString(Charsets.UTF_8.name())
        }
    }
}
