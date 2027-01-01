package io.github.introbird.classtrack.domain.feed

object AppOpenCheckThrottle {

    const val SUCCESS_INTERVAL_MS: Long = 60L * 60_000L // 60 minutes
    const val FAILURE_RETRY_INTERVAL_MS: Long = 5L * 60_000L // 5 minutes

    /**
     * Rules for quiet check on app open:
     * - If the most recent check failed (lastFailureMillis >= lastSuccessMillis and > 0),
     *   wait at least 5 minutes before retrying.
     * - Otherwise, check only when more than 60 minutes have passed since the last successful check.
     */
    fun shouldRunAppOpenCheck(
        lastSuccessMillis: Long,
        lastFailureMillis: Long,
        nowMillis: Long
    ): Boolean {
        if (lastFailureMillis > 0L && lastFailureMillis >= lastSuccessMillis) {
            return (nowMillis - lastFailureMillis) >= FAILURE_RETRY_INTERVAL_MS
        }
        if (lastSuccessMillis <= 0L) {
            return true
        }
        return (nowMillis - lastSuccessMillis) > SUCCESS_INTERVAL_MS
    }

    fun shouldRunCheck(
        trigger: CheckTrigger,
        lastSuccessMillis: Long,
        lastFailureMillis: Long,
        nowMillis: Long
    ): Boolean {
        return when (trigger) {
            CheckTrigger.PULL_TO_REFRESH,
            CheckTrigger.SETTINGS_MANUAL,
            CheckTrigger.BACKGROUND -> true
            CheckTrigger.APP_OPENED -> shouldRunAppOpenCheck(
                lastSuccessMillis = lastSuccessMillis,
                lastFailureMillis = lastFailureMillis,
                nowMillis = nowMillis
            )
        }
    }
}

object FeedFailureReasonFormatter {

    const val REASON_NO_INTERNET = "No internet connection"
    const val REASON_TIMED_OUT = "Timed out"
    const val REASON_NOT_A_CSV = "File was not a CSV"

    fun serverError(httpStatus: Int): String = "Server answered with error $httpStatus"

    fun toPlainReason(rawReason: String?, httpStatus: Int? = null): String {
        if (httpStatus != null && httpStatus !in 200..299 && httpStatus != 304) {
            return serverError(httpStatus)
        }
        val clean = rawReason?.trim().orEmpty()
        if (clean.isEmpty()) return REASON_NO_INTERNET
        val lower = clean.lowercase()
        return when {
            lower.contains("timed out") || lower.contains("timeout") -> REASON_TIMED_OUT
            lower.contains("offline") ||
                lower.contains("unreachable") ||
                lower.contains("couldn't reach") ||
                lower.contains("network error") ||
                lower.contains("no internet") ||
                lower.contains("unknownhost") -> REASON_NO_INTERNET
            lower.contains("web page") ||
                lower.contains("html") ||
                lower.contains("not a csv") ||
                lower.contains("unexpected file format") -> REASON_NOT_A_CSV
            lower.startsWith("server returned http ") || lower.startsWith("server answered with error") -> {
                val code = Regex("""\d{3}""").find(clean)?.value?.toIntOrNull()
                if (code != null) serverError(code) else clean
            }
            else -> clean
        }
    }
}
