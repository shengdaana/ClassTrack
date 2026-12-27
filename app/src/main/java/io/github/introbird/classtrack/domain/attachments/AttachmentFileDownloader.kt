package io.github.introbird.classtrack.domain.attachments

import io.github.introbird.classtrack.domain.feed.FeedConfig
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

sealed class AttachmentDownloadResult {
    data class Success(val file: File, val sizeBytes: Long) : AttachmentDownloadResult()
    data class Failure(val message: String, val isCancelled: Boolean = false) : AttachmentDownloadResult()
}

class AttachmentFileDownloader(
    private val connectTimeoutMs: Int = FeedConfig.CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = FeedConfig.READ_TIMEOUT_MS,
    private val maxBytes: Long = AttachmentLinkClassifier.MAX_DOWNLOAD_BYTES,
    private val maxRedirects: Int = AttachmentLinkClassifier.MAX_REDIRECTS,
    private val connectionFactory: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }
) {

    fun download(
        downloadUrl: String,
        targetDir: File,
        linkText: String? = null,
        fileTypeHint: String? = null,
        isCancelled: () -> Boolean = { false },
        onProgress: (bytesRead: Long, totalBytes: Long?) -> Unit = { _, _ -> }
    ): AttachmentDownloadResult {
        val cleanUrl = downloadUrl.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true)) {
            return AttachmentDownloadResult.Failure(AttachmentLinkClassifier.ERROR_UNSAFE_REDIRECT)
        }

        val initialUrl = try {
            URL(cleanUrl)
        } catch (_: Exception) {
            return AttachmentDownloadResult.Failure(AttachmentLinkClassifier.ERROR_GENERIC)
        }

        if (!initialUrl.protocol.equals("https", ignoreCase = true)) {
            return AttachmentDownloadResult.Failure(AttachmentLinkClassifier.ERROR_UNSAFE_REDIRECT)
        }

        val originHost = initialUrl.host.orEmpty().lowercase(Locale.ENGLISH)
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            return AttachmentDownloadResult.Failure(AttachmentLinkClassifier.ERROR_GENERIC)
        }

        val hash = AttachmentLinkClassifier.shortUrlHash(cleanUrl)
        val partFile = File(targetDir, "dl_$hash.part")
        var currentUrl = initialUrl
        var redirects = 0
        var activeConnection: HttpURLConnection? = null

        return try {
            while (true) {
                if (isCancelled()) {
                    safeDelete(partFile)
                    return AttachmentDownloadResult.Failure("Cancelled", isCancelled = true)
                }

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
                if (status in REDIRECT_STATUS_CODES) {
                    val location = connection.getHeaderField("Location")?.trim()
                    connection.disconnect()
                    activeConnection = null

                    if (location.isNullOrBlank()) {
                        return AttachmentDownloadResult.Failure(AttachmentLinkClassifier.ERROR_GENERIC)
                    }

                    redirects++
                    if (redirects > maxRedirects) {
                        return AttachmentDownloadResult.Failure(AttachmentLinkClassifier.ERROR_UNSAFE_REDIRECT)
                    }

                    val nextUrl = try {
                        URL(currentUrl, location)
                    } catch (_: Exception) {
                        return AttachmentDownloadResult.Failure(AttachmentLinkClassifier.ERROR_UNSAFE_REDIRECT)
                    }

                    if (!AttachmentLinkClassifier.isAllowedRedirectTarget(nextUrl.toString(), originHost)) {
                        return AttachmentDownloadResult.Failure(AttachmentLinkClassifier.ERROR_UNSAFE_REDIRECT)
                    }

                    currentUrl = nextUrl
                    continue
                }

                if (status !in 200..299) {
                    return if (status == 401 || status == 403) {
                        AttachmentDownloadResult.Failure(AttachmentLinkClassifier.ERROR_HTML_RESPONSE)
                    } else {
                        AttachmentDownloadResult.Failure(AttachmentLinkClassifier.ERROR_GENERIC)
                    }
                }

                val contentType = connection.contentType
                if (AttachmentLinkClassifier.isHtmlContentType(contentType)) {
                    return AttachmentDownloadResult.Failure(AttachmentLinkClassifier.ERROR_HTML_RESPONSE)
                }

                val declaredLength = connection.contentLengthLong
                if (declaredLength > 0L && !AttachmentLinkClassifier.isWithinSizeLimit(declaredLength, maxBytes)) {
                    return AttachmentDownloadResult.Failure(AttachmentLinkClassifier.ERROR_TOO_LARGE)
                }
                val totalOrNull = declaredLength.takeIf { it > 0L }

                val contentDisposition = connection.getHeaderField("Content-Disposition")
                var bytesWritten = 0L

                onProgress(0L, totalOrNull)
                connection.inputStream.use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            if (isCancelled()) {
                                throw CancelledDownloadException()
                            }
                            val read = input.read(buffer)
                            if (read == -1) break
                            bytesWritten += read
                            if (!AttachmentLinkClassifier.isWithinSizeLimit(bytesWritten, maxBytes)) {
                                throw TooLargeDownloadException()
                            }
                            output.write(buffer, 0, read)
                            onProgress(bytesWritten, totalOrNull)
                        }
                        output.flush()
                    }
                }

                if (isCancelled()) {
                    safeDelete(partFile)
                    return AttachmentDownloadResult.Failure("Cancelled", isCancelled = true)
                }

                val finalName = AttachmentLinkClassifier.buildDeterministicFileName(
                    downloadUrl = cleanUrl,
                    contentDisposition = contentDisposition,
                    linkText = linkText,
                    extensionHint = fileTypeHint,
                    contentType = contentType
                )
                val finalFile = File(targetDir, finalName)

                // Delete any older file sharing this URL hash before moving the fresh download in place
                deleteExistingForUrl(targetDir, cleanUrl)

                val moved = if (partFile.renameTo(finalFile)) {
                    true
                } else {
                    try {
                        partFile.copyTo(finalFile, overwrite = true)
                        safeDelete(partFile)
                        true
                    } catch (_: Exception) {
                        false
                    }
                }
                if (!moved) {
                    safeDelete(partFile)
                    return AttachmentDownloadResult.Failure(AttachmentLinkClassifier.ERROR_GENERIC)
                }

                return AttachmentDownloadResult.Success(file = finalFile, sizeBytes = bytesWritten)
            }
            @Suppress("UNREACHABLE_CODE")
            AttachmentDownloadResult.Failure(AttachmentLinkClassifier.ERROR_GENERIC)
        } catch (_: CancelledDownloadException) {
            safeDelete(partFile)
            AttachmentDownloadResult.Failure("Cancelled", isCancelled = true)
        } catch (_: TooLargeDownloadException) {
            safeDelete(partFile)
            AttachmentDownloadResult.Failure(AttachmentLinkClassifier.ERROR_TOO_LARGE)
        } catch (_: IOException) {
            safeDelete(partFile)
            AttachmentDownloadResult.Failure(AttachmentLinkClassifier.ERROR_NETWORK)
        } catch (_: Exception) {
            safeDelete(partFile)
            AttachmentDownloadResult.Failure(AttachmentLinkClassifier.ERROR_GENERIC)
        } finally {
            activeConnection?.disconnect()
        }
    }

    private fun deleteExistingForUrl(targetDir: File, downloadUrl: String) {
        val children = targetDir.listFiles() ?: return
        children.forEach { file ->
            if (file.isFile && AttachmentLinkClassifier.isHashMatchFileName(file.name, downloadUrl)) {
                safeDelete(file)
            }
        }
    }

    private fun safeDelete(file: File) {
        runCatching {
            if (file.exists()) {
                file.delete()
            }
        }
    }

    private class CancelledDownloadException : IOException()
    private class TooLargeDownloadException : IOException()

    companion object {
        private val REDIRECT_STATUS_CODES = setOf(301, 302, 303, 307, 308)
    }
}
