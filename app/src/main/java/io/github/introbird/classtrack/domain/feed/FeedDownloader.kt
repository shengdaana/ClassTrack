package io.github.introbird.classtrack.domain.feed

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets

data class FeedDownloadMetadata(
    val hostOnly: String = "",
    val httpStatus: Int? = null,
    val redirectCount: Int = 0,
    val bytesDownloaded: Int = 0
)

sealed class FeedDownloadResult {
    abstract val metadata: FeedDownloadMetadata

    data class Success(
        val content: String,
        override val metadata: FeedDownloadMetadata = FeedDownloadMetadata()
    ) : FeedDownloadResult()

    data class Failure(
        val reason: String,
        val isNetworkError: Boolean = false,
        override val metadata: FeedDownloadMetadata = FeedDownloadMetadata()
    ) : FeedDownloadResult()
}

class FeedDownloader(
    private val connectTimeoutMs: Int = FeedConfig.CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = FeedConfig.READ_TIMEOUT_MS,
    private val maxBytes: Int = FeedConfig.MAX_DOWNLOAD_BYTES,
    private val maxRedirects: Int = MAX_REDIRECTS,
    private val connectionFactory: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }
) {

    fun downloadAndValidate(
        urlString: String,
        validate: (String) -> Boolean = { it.isNotBlank() }
    ): FeedDownloadResult {
        return downloadAndCheck(urlString) { content ->
            if (validate(content)) null else "Downloaded file failed validation."
        }
    }

    fun downloadAndCheck(
        urlString: String,
        validateError: (String) -> String?
    ): FeedDownloadResult {
        val cleanUrl = urlString.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true)) {
            return FeedDownloadResult.Failure(
                reason = "Only HTTPS feed URLs are supported.",
                metadata = FeedDownloadMetadata(hostOnly = extractHostOnly(cleanUrl))
            )
        }

        var currentUrl: URL = try {
            URL(cleanUrl)
        } catch (_: Exception) {
            return FeedDownloadResult.Failure("Invalid feed URL.")
        }

        if (!currentUrl.protocol.equals("https", ignoreCase = true)) {
            return FeedDownloadResult.Failure(
                reason = "Only HTTPS connections are allowed.",
                metadata = FeedDownloadMetadata(hostOnly = extractHostOnly(currentUrl))
            )
        }

        var redirects = 0
        var activeConnection: HttpURLConnection? = null
        return try {
            while (true) {
                val connection = connectionFactory(currentUrl)
                activeConnection = connection
                connection.apply {
                    requestMethod = "GET"
                    connectTimeout = connectTimeoutMs
                    readTimeout = readTimeoutMs
                    useCaches = false
                    instanceFollowRedirects = false
                }

                val status = connection.responseCode
                val hostOnly = extractHostOnly(currentUrl)

                if (status in REDIRECT_STATUS_CODES) {
                    val location = connection.getHeaderField("Location")?.trim()
                    connection.disconnect()
                    activeConnection = null

                    if (location.isNullOrBlank()) {
                        return FeedDownloadResult.Failure(
                            reason = "Server returned redirect HTTP $status without Location.",
                            metadata = FeedDownloadMetadata(
                                hostOnly = hostOnly,
                                httpStatus = status,
                                redirectCount = redirects
                            )
                        )
                    }

                    redirects++
                    if (redirects > maxRedirects) {
                        return FeedDownloadResult.Failure(
                            reason = "Too many redirects (more than $maxRedirects).",
                            metadata = FeedDownloadMetadata(
                                hostOnly = hostOnly,
                                httpStatus = status,
                                redirectCount = redirects
                            )
                        )
                    }

                    val nextUrl = try {
                        URL(currentUrl, location)
                    } catch (_: Exception) {
                        return FeedDownloadResult.Failure(
                            reason = "Invalid redirect destination.",
                            metadata = FeedDownloadMetadata(
                                hostOnly = hostOnly,
                                httpStatus = status,
                                redirectCount = redirects
                            )
                        )
                    }

                    if (!nextUrl.protocol.equals("https", ignoreCase = true)) {
                        return FeedDownloadResult.Failure(
                            reason = "Redirect to non-HTTPS destination rejected.",
                            metadata = FeedDownloadMetadata(
                                hostOnly = extractHostOnly(nextUrl),
                                httpStatus = status,
                                redirectCount = redirects
                            )
                        )
                    }

                    currentUrl = nextUrl
                    continue
                }

                if (status !in 200..299) {
                    return FeedDownloadResult.Failure(
                        reason = FeedFailureReasonFormatter.serverError(status),
                        metadata = FeedDownloadMetadata(
                            hostOnly = hostOnly,
                            httpStatus = status,
                            redirectCount = redirects
                        )
                    )
                }

                val contentLength = connection.contentLength
                if (contentLength > maxBytes) {
                    return FeedDownloadResult.Failure(
                        reason = "Feed exceeds 2 MB size limit.",
                        metadata = FeedDownloadMetadata(
                            hostOnly = hostOnly,
                            httpStatus = status,
                            redirectCount = redirects
                        )
                    )
                }

                val contentType = connection.contentType
                val bytes = connection.inputStream.use { input ->
                    readCappedBytes(input, maxBytes)
                }
                val rawText = String(bytes, StandardCharsets.UTF_8)
                val cleanText = ManifestParser.stripBom(rawText)
                val meta = FeedDownloadMetadata(
                    hostOnly = hostOnly,
                    httpStatus = status,
                    redirectCount = redirects,
                    bytesDownloaded = bytes.size
                )

                if (looksLikeHtmlResponse(cleanText, contentType)) {
                    return FeedDownloadResult.Failure(
                        reason = FeedFailureReasonFormatter.REASON_NOT_A_CSV,
                        metadata = meta
                    )
                }

                val validationError = validateError(cleanText)
                if (validationError != null) {
                    return FeedDownloadResult.Failure(
                        reason = validationError,
                        metadata = meta
                    )
                }

                return FeedDownloadResult.Success(content = cleanText, metadata = meta)
            }
            @Suppress("UNREACHABLE_CODE")
            FeedDownloadResult.Failure("Could not download feed.")
        } catch (e: SizeLimitExceededException) {
            FeedDownloadResult.Failure(
                reason = e.message ?: "Feed exceeds 2 MB size limit.",
                metadata = FeedDownloadMetadata(
                    hostOnly = extractHostOnly(currentUrl),
                    redirectCount = redirects
                )
            )
        } catch (_: SocketTimeoutException) {
            FeedDownloadResult.Failure(
                reason = FeedFailureReasonFormatter.REASON_TIMED_OUT,
                isNetworkError = true,
                metadata = FeedDownloadMetadata(
                    hostOnly = extractHostOnly(currentUrl),
                    redirectCount = redirects
                )
            )
        } catch (_: InterruptedIOException) {
            FeedDownloadResult.Failure(
                reason = FeedFailureReasonFormatter.REASON_TIMED_OUT,
                isNetworkError = true,
                metadata = FeedDownloadMetadata(
                    hostOnly = extractHostOnly(currentUrl),
                    redirectCount = redirects
                )
            )
        } catch (_: UnknownHostException) {
            FeedDownloadResult.Failure(
                reason = FeedFailureReasonFormatter.REASON_NO_INTERNET,
                isNetworkError = true,
                metadata = FeedDownloadMetadata(
                    hostOnly = extractHostOnly(currentUrl),
                    redirectCount = redirects
                )
            )
        } catch (_: ConnectException) {
            FeedDownloadResult.Failure(
                reason = FeedFailureReasonFormatter.REASON_NO_INTERNET,
                isNetworkError = true,
                metadata = FeedDownloadMetadata(
                    hostOnly = extractHostOnly(currentUrl),
                    redirectCount = redirects
                )
            )
        } catch (_: NoRouteToHostException) {
            FeedDownloadResult.Failure(
                reason = FeedFailureReasonFormatter.REASON_NO_INTERNET,
                isNetworkError = true,
                metadata = FeedDownloadMetadata(
                    hostOnly = extractHostOnly(currentUrl),
                    redirectCount = redirects
                )
            )
        } catch (_: IOException) {
            FeedDownloadResult.Failure(
                reason = FeedFailureReasonFormatter.REASON_NO_INTERNET,
                isNetworkError = true,
                metadata = FeedDownloadMetadata(
                    hostOnly = extractHostOnly(currentUrl),
                    redirectCount = redirects
                )
            )
        } catch (_: Exception) {
            FeedDownloadResult.Failure(
                reason = "Could not download feed.",
                metadata = FeedDownloadMetadata(
                    hostOnly = extractHostOnly(currentUrl),
                    redirectCount = redirects
                )
            )
        } finally {
            activeConnection?.disconnect()
        }
    }

    private fun readCappedBytes(input: java.io.InputStream, limit: Int): ByteArray {
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > limit) {
                throw SizeLimitExceededException("Feed exceeds 2 MB size limit.")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private class SizeLimitExceededException(message: String) : IOException(message)

    companion object {
        const val MAX_REDIRECTS = 5
        private val REDIRECT_STATUS_CODES = setOf(301, 302, 303, 307, 308)

        fun extractHostOnly(url: URL?): String = url?.host.orEmpty()

        fun extractHostOnly(rawUrl: String?): String {
            if (rawUrl.isNullOrBlank()) return ""
            return try {
                URL(rawUrl.trim()).host.orEmpty()
            } catch (_: Exception) {
                ""
            }
        }

        fun looksLikeHtmlResponse(content: String, contentType: String? = null): Boolean {
            if (contentType != null && contentType.contains("text/html", ignoreCase = true)) {
                return true
            }
            val head = content.trimStart().take(256).lowercase()
            return head.startsWith("<!doctype html") ||
                head.startsWith("<html") ||
                head.startsWith("<head") ||
                head.startsWith("<meta") ||
                (head.contains("<html") && head.contains("<body"))
        }
    }
}
