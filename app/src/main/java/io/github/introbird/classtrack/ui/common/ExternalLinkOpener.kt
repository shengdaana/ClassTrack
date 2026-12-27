package io.github.introbird.classtrack.ui.common

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import io.github.introbird.classtrack.domain.attachments.AttachmentLinkClassifier
import java.io.File

object ExternalLinkOpener {

    const val COULD_NOT_OPEN_NOTICE = "Couldn't open the link. Copied to clipboard."
    const val COULD_NOT_OPEN_FILE_NOTICE = AttachmentLinkClassifier.ERROR_NO_APP_FOR_FILE

    fun openWebLink(
        context: Context,
        rawUrl: String,
        onNotice: (String) -> Unit
    ): Boolean {
        val cleanUrl = rawUrl.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true) &&
            !cleanUrl.startsWith("http://", ignoreCase = true)
        ) {
            if (cleanUrl.isNotEmpty()) {
                copyToClipboard(context, cleanUrl)
            }
            onNotice(COULD_NOT_OPEN_NOTICE)
            return false
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            copyToClipboard(context, cleanUrl)
            onNotice(COULD_NOT_OPEN_NOTICE)
            false
        } catch (_: SecurityException) {
            copyToClipboard(context, cleanUrl)
            onNotice(COULD_NOT_OPEN_NOTICE)
            false
        }
    }

    fun openLocalFile(
        context: Context,
        file: File,
        onNotice: (String) -> Unit
    ): Boolean {
        if (!file.exists() || !file.isFile) {
            onNotice(COULD_NOT_OPEN_FILE_NOTICE)
            return false
        }
        return try {
            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, file)
            val mimeType = AttachmentLinkClassifier.mimeTypeForFileName(file.name)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            onNotice(COULD_NOT_OPEN_FILE_NOTICE)
            false
        } catch (_: SecurityException) {
            onNotice(COULD_NOT_OPEN_FILE_NOTICE)
            false
        } catch (_: Exception) {
            onNotice(COULD_NOT_OPEN_FILE_NOTICE)
            false
        }
    }

    fun copyToClipboard(context: Context, text: String) {
        runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("Link", text))
        }
    }
}
