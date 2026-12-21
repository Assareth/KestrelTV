package com.nuvio.tv.updater

import java.io.IOException
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterNetworkPolicyTest {

    @Test
    fun `allows HTTPS allowlisted GitHub hosts`() {
        assertTrue(UpdaterNetworkPolicy.isAllowedUrl("https://api.github.com/repos/Assareth/KestrelTV/releases/latest"))
        assertTrue(UpdaterNetworkPolicy.isAllowedUrl("https://github.com/Assareth/KestrelTV/releases/download/1.2.0/KestrelTV.apk"))
        assertTrue(UpdaterNetworkPolicy.isAllowedUrl("https://objects.githubusercontent.com/github-production-release-asset/123"))
        assertTrue(UpdaterNetworkPolicy.isAllowedUrl("https://release-assets.githubusercontent.com/github-production-release-asset/123"))
    }

    @Test
    fun `rejects HTTP userInfo spoofing trailing dot and non-allowlisted hosts`() {
        val disallowed = listOf(
            "http://github.com/Assareth/KestrelTV/releases/download/1.2.0/KestrelTV.apk",
            "https://user:pass@github.com/Assareth/KestrelTV/releases/download/1.2.0/KestrelTV.apk",
            "https://user@api.github.com/repos/Assareth/KestrelTV/releases/latest",
            "https://github.com.evil.com/KestrelTV.apk",
            "https://evil-github.com/KestrelTV.apk",
            "https://github.com./Assareth/KestrelTV/releases/download/1.2.0/KestrelTV.apk",
            "https://raw.githubusercontent.com/Assareth/KestrelTV/main/KestrelTV.apk",
            "https://evil.example.com/KestrelTV.apk",
            "",
            "not-a-url"
        )
        disallowed.forEach { url ->
            assertFalse("expected disallowed: $url", UpdaterNetworkPolicy.isAllowedUrl(url))
            assertFalse("expected disallowed download: $url", UpdaterNetworkPolicy.isAllowedDownloadUrl(url))
        }
    }

    @Test
    fun `executeWithValidatedRedirects follows allowed HTTPS redirect`() {
        val client = clientWithInterceptor { chain ->
            val request = chain.request()
            if (request.url.host == "github.com") {
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(302)
                    .message("Found")
                    .header("Location", "https://objects.githubusercontent.com/asset/KestrelTV.apk")
                    .body("".toResponseBody(null))
                    .build()
            } else {
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("ok-body".toResponseBody(null))
                    .build()
            }
        }

        UpdaterNetworkPolicy.executeWithValidatedRedirects(
            client = client,
            initialUrl = "https://github.com/Assareth/KestrelTV/releases/download/1.2.0/KestrelTV.apk"
        ).use { response ->
            assertEquals(200, response.code)
            assertEquals("ok-body", response.body?.string())
        }
    }

    @Test(expected = SecurityException::class)
    fun `executeWithValidatedRedirects rejects initial disallowed url`() {
        val client = clientWithInterceptor {
            throw AssertionError("Network must not be called for disallowed initial URL")
        }

        UpdaterNetworkPolicy.executeWithValidatedRedirects(
            client = client,
            initialUrl = "https://evil.example.com/KestrelTV.apk"
        )
    }

    @Test(expected = SecurityException::class)
    fun `executeWithValidatedRedirects rejects redirect to disallowed host`() {
        val client = clientWithInterceptor { chain ->
            val request = chain.request()
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(302)
                .message("Found")
                .header("Location", "https://evil.example.com/KestrelTV.apk")
                .body("".toResponseBody(null))
                .build()
        }

        UpdaterNetworkPolicy.executeWithValidatedRedirects(
            client = client,
            initialUrl = "https://github.com/Assareth/KestrelTV/releases/download/1.2.0/KestrelTV.apk"
        )
    }

    @Test(expected = SecurityException::class)
    fun `executeWithValidatedRedirects enforces maxRedirects`() {
        var hop = 0
        val client = clientWithInterceptor { chain ->
            hop++
            val request = chain.request()
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(302)
                .message("Found")
                .header("Location", "https://objects.githubusercontent.com/hop/$hop")
                .body("".toResponseBody(null))
                .build()
        }

        UpdaterNetworkPolicy.executeWithValidatedRedirects(
            client = client,
            initialUrl = "https://github.com/Assareth/KestrelTV/releases/download/1.2.0/KestrelTV.apk",
            maxRedirects = 2
        )
    }

    @Test(expected = IOException::class)
    fun `executeWithValidatedRedirects rejects redirect missing Location header`() {
        val client = clientWithInterceptor { chain ->
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(302)
                .message("Found")
                .body("".toResponseBody(null))
                .build()
        }

        UpdaterNetworkPolicy.executeWithValidatedRedirects(
            client = client,
            initialUrl = "https://github.com/Assareth/KestrelTV/releases/download/1.2.0/KestrelTV.apk"
        )
    }

    @Test(expected = IOException::class)
    fun `fetchTextSafely rejects response exceeding maxBytes`() {
        val client = clientWithInterceptor { chain ->
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("x".repeat(1024).toResponseBody(null))
                .build()
        }

        UpdaterNetworkPolicy.fetchTextSafely(
            client = client,
            url = "https://github.com/Assareth/KestrelTV/releases/download/1.2.0/SHA256SUMS.txt",
            maxBytes = 128L
        )
    }

    private fun clientWithInterceptor(interceptor: Interceptor): OkHttpClient =
        OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor(interceptor)
            .build()
}
