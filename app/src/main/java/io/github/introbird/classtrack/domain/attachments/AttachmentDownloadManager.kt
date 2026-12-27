package io.github.introbird.classtrack.domain.attachments

import android.content.Context
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed class AttachmentDownloadState {
    data object NotDownloaded : AttachmentDownloadState()
    data class Downloading(
        val bytesRead: Long = 0L,
        val totalBytes: Long? = null
    ) : AttachmentDownloadState()

    data class Downloaded(
        val file: File,
        val sizeBytes: Long
    ) : AttachmentDownloadState()

    data class Failed(
        val message: String
    ) : AttachmentDownloadState()
}

data class DownloadedStorageStats(
    val fileCount: Int = 0,
    val totalBytes: Long = 0L
)

object AttachmentDownloadManager {

    const val ATTACHMENTS_FOLDER_NAME = "attachments"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val downloader = AttachmentFileDownloader()
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _states = MutableStateFlow<Map<String, AttachmentDownloadState>>(emptyMap())
    val states: StateFlow<Map<String, AttachmentDownloadState>> = _states.asStateFlow()

    private val _storageStats = MutableStateFlow(DownloadedStorageStats())
    val storageStats: StateFlow<DownloadedStorageStats> = _storageStats.asStateFlow()

    fun attachmentsDir(context: Context): File? {
        val base = context.getExternalFilesDir(null) ?: return null
        val dir = File(base, ATTACHMENTS_FOLDER_NAME)
        if (!dir.exists()) {
            runCatching { dir.mkdirs() }
        }
        return dir
    }

    fun cleanupPartialFilesAndRefresh(context: Context) {
        scope.launch {
            val dir = attachmentsDir(context) ?: return@launch
            val files = dir.listFiles().orEmpty()
            files.forEach { file ->
                if (file.isFile && file.name.endsWith(".part", ignoreCase = true)) {
                    val hashKey = file.name.removePrefix("dl_").removeSuffix(".part")
                    val hasActiveForHash = activeJobs.keys.any {
                        AttachmentLinkClassifier.shortUrlHash(it) == hashKey
                    }
                    if (!hasActiveForHash) {
                        runCatching { file.delete() }
                    }
                }
            }
            refreshStorageStatsInternal(dir)
        }
    }

    fun refreshStorageStats(context: Context) {
        scope.launch {
            val dir = attachmentsDir(context) ?: return@launch
            refreshStorageStatsInternal(dir)
        }
    }

    fun findDownloadedFile(context: Context, downloadUrl: String): File? {
        val dir = attachmentsDir(context) ?: return null
        return dir.listFiles()
            ?.firstOrNull { file ->
                file.isFile &&
                    file.length() > 0L &&
                    AttachmentLinkClassifier.isHashMatchFileName(file.name, downloadUrl)
            }
    }

    fun stateFor(
        context: Context,
        classification: AttachmentLinkClassification.Downloadable,
        currentMap: Map<String, AttachmentDownloadState>
    ): AttachmentDownloadState {
        val tracked = currentMap[classification.downloadUrl]
        if (tracked != null) {
            if (tracked is AttachmentDownloadState.Downloaded && !tracked.file.exists()) {
                return AttachmentDownloadState.NotDownloaded
            }
            return tracked
        }
        val existing = findDownloadedFile(context, classification.downloadUrl)
        return if (existing != null) {
            AttachmentDownloadState.Downloaded(existing, existing.length())
        } else {
            AttachmentDownloadState.NotDownloaded
        }
    }

    fun startDownload(
        context: Context,
        classification: AttachmentLinkClassification.Downloadable,
        linkText: String? = null,
        onError: (String) -> Unit = {}
    ) {
        val key = classification.downloadUrl
        if (activeJobs.containsKey(key)) return

        val appContext = context.applicationContext
        val dir = attachmentsDir(appContext)
        if (dir == null) {
            val msg = AttachmentLinkClassifier.ERROR_GENERIC
            _states.update { it + (key to AttachmentDownloadState.Failed(msg)) }
            onError(msg)
            return
        }

        _states.update { it + (key to AttachmentDownloadState.Downloading(0L, null)) }
        val job = scope.launch {
            try {
                val result = downloader.download(
                    downloadUrl = key,
                    targetDir = dir,
                    linkText = linkText,
                    fileTypeHint = classification.fileTypeHint,
                    isCancelled = { !isActive },
                    onProgress = { bytesRead, totalBytes ->
                        _states.update { map ->
                            if (activeJobs.containsKey(key)) {
                                map + (key to AttachmentDownloadState.Downloading(bytesRead, totalBytes))
                            } else {
                                map
                            }
                        }
                    }
                )
                when (result) {
                    is AttachmentDownloadResult.Success -> {
                        _states.update { it + (key to AttachmentDownloadState.Downloaded(result.file, result.sizeBytes)) }
                        refreshStorageStatsInternal(dir)
                    }
                    is AttachmentDownloadResult.Failure -> {
                        if (result.isCancelled) {
                            val existing = findDownloadedFile(appContext, key)
                            _states.update {
                                it + (key to if (existing != null) {
                                    AttachmentDownloadState.Downloaded(existing, existing.length())
                                } else {
                                    AttachmentDownloadState.NotDownloaded
                                })
                            }
                        } else {
                            _states.update { it + (key to AttachmentDownloadState.Failed(result.message)) }
                            kotlinx.coroutines.withContext(Dispatchers.Main) {
                                onError(result.message)
                            }
                        }
                        refreshStorageStatsInternal(dir)
                    }
                }
            } finally {
                activeJobs.remove(key)
            }
        }
        val previous = activeJobs.putIfAbsent(key, job)
        if (previous != null) {
            job.cancel()
        }
    }

    fun cancelDownload(context: Context, downloadUrl: String) {
        val job = activeJobs.remove(downloadUrl)
        job?.cancel()
        val appContext = context.applicationContext
        val existing = findDownloadedFile(appContext, downloadUrl)
        _states.update {
            it + (downloadUrl to if (existing != null) {
                AttachmentDownloadState.Downloaded(existing, existing.length())
            } else {
                AttachmentDownloadState.NotDownloaded
            })
        }
        scope.launch {
            val dir = attachmentsDir(appContext) ?: return@launch
            val partFile = File(dir, "dl_${AttachmentLinkClassifier.shortUrlHash(downloadUrl)}.part")
            runCatching { if (partFile.exists()) partFile.delete() }
            refreshStorageStatsInternal(dir)
        }
    }

    fun removeDownload(context: Context, downloadUrl: String): Boolean {
        val appContext = context.applicationContext
        val dir = attachmentsDir(appContext) ?: return false
        var deletedAny = false
        dir.listFiles()?.forEach { file ->
            if (file.isFile && AttachmentLinkClassifier.isHashMatchFileName(file.name, downloadUrl)) {
                if (runCatching { file.delete() }.getOrDefault(false)) {
                    deletedAny = true
                }
            }
        }
        _states.update { it + (downloadUrl to AttachmentDownloadState.NotDownloaded) }
        scope.launch { refreshStorageStatsInternal(dir) }
        return deletedAny
    }

    fun deleteAllDownloads(context: Context): Int {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        val appContext = context.applicationContext
        val dir = attachmentsDir(appContext) ?: return 0
        var deletedCount = 0
        dir.listFiles()?.forEach { file ->
            if (file.isFile) {
                val ok = runCatching { file.delete() }.getOrDefault(false)
                if (ok && !file.name.endsWith(".part", ignoreCase = true)) {
                    deletedCount++
                }
            }
        }
        _states.value = emptyMap()
        _storageStats.value = DownloadedStorageStats(fileCount = 0, totalBytes = 0L)
        return deletedCount
    }

    private fun refreshStorageStatsInternal(dir: File) {
        val files = dir.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".part", ignoreCase = true) }
            .orEmpty()
        val total = files.sumOf { it.length() }
        _storageStats.value = DownloadedStorageStats(
            fileCount = files.size,
            totalBytes = total
        )
    }
}
