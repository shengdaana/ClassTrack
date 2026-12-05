package io.github.introbird.classtrack.domain.feed

enum class FirstSetupStep {
    CHECKING_LINK,
    DOWNLOADING_FEEDS,
    BUILDING_SCHEDULE,
    DONE,
    FAILED
}

enum class FirstSetupRetrySource {
    MANIFEST_VERIFY,
    PROGRAM_LOAD,
    OFFLINE_CSV_BUNDLE
}

data class FirstSetupProgressEvent(
    val step: FirstSetupStep,
    val completedFeeds: Int = 0,
    val totalFeeds: Int = 0,
    val currentFeedName: String = ""
)

data class FirstSetupUiState(
    val isVisible: Boolean = false,
    val currentStep: FirstSetupStep = FirstSetupStep.CHECKING_LINK,
    val downloadedCount: Int = 0,
    val totalFeedsCount: Int = 0,
    val currentFeedName: String = "",
    val errorMessage: String? = null,
    val errorReport: String? = null,
    val retrySource: FirstSetupRetrySource? = null,
    val isOfflineImportMode: Boolean = false
)
