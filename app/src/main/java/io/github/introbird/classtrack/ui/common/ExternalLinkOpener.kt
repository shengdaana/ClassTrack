package io.github.introbird.classtrack.ui.common

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri

object ExternalLinkOpener {

    const val COULD_NOT_OPEN_NOTICE = "Couldn't open the link. Copied to clipboard."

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

    fun copyToClipboard(context: Context, text: String) {
        runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("Link", text))
        }
    }
}
