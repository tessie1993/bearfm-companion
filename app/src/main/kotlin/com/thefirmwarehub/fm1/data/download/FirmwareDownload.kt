package com.thefirmwarehub.fm1.data.download

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.thefirmwarehub.fm1.data.firmware.FirmwareFileStore
import com.thefirmwarehub.fm1.data.firmware.FirmwareRepository
import com.thefirmwarehub.fm1.data.market.CatalogRepository
import com.thefirmwarehub.fm1.data.market.MarketplaceClient
import com.thefirmwarehub.fm1.domain.model.Firmware
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.util.UUID

/** Download state for the UI. */
data class DownloadState(
    val id: UUID,
    val firmwareId: String,
    val state: WorkInfo.State = WorkInfo.State.ENQUEUED,
    val fraction: Float = -1f,
    val bytes: Long = 0,
    val totalBytes: Long = -1,
    val error: String? = null,
) {
    val running: Boolean get() = state == WorkInfo.State.RUNNING
    val done: Boolean get() = state == WorkInfo.State.SUCCEEDED
    val failed: Boolean get() = state == WorkInfo.State.FAILED
}

/**
 * Marketplace downloads run as WorkManager jobs: they survive leaving the app,
 * retry on a bad connection and report progress.
 */
class FirmwareDownloadManager(private val context: Context) {

    private val workManager = WorkManager.getInstance(context)

    fun enqueue(fw: Firmware): UUID {
        val request = OneTimeWorkRequestBuilder<DownloadFirmwareWorker>()
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            )
            .setInputData(
                workDataOf(
                    KEY_URL to fw.url,
                    KEY_FIRMWARE_ID to fw.id,
                )
            )
            .build()
        workManager.enqueue(request)
        return request.id
    }

    /** Progress for one job, polled (WorkManager has no cold flow on every version). */
    fun progress(id: UUID, firmwareId: String): Flow<DownloadState> = flow {
        while (true) {
            val info = workManager.getWorkInfoById(id).get()
            if (info == null) {
                emit(DownloadState(id, firmwareId, WorkInfo.State.FAILED, error = "the download was forgotten"))
                return@flow
            }
            val progress = info.progress
            emit(
                DownloadState(
                    id = id,
                    firmwareId = firmwareId,
                    state = info.state,
                    fraction = progress.getFloat(KEY_FRACTION, -1f),
                    bytes = progress.getLong(KEY_BYTES, 0),
                    totalBytes = progress.getLong(KEY_TOTAL, -1),
                    error = info.outputData.getString(KEY_ERROR),
                )
            )
            if (info.state.isFinished) return@flow
            delay(400)
        }
    }

    companion object {
        const val KEY_URL = "url"
        const val KEY_FIRMWARE_ID = "firmwareId"
        const val KEY_FRACTION = "fraction"
        const val KEY_BYTES = "bytes"
        const val KEY_TOTAL = "total"
        const val KEY_ERROR = "error"
    }
}

/**
 * Downloads one firmware package to private storage and adds it to the library.
 * A partial file is never kept.
 */
class DownloadFirmwareWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val client: MarketplaceClient,
    private val repository: FirmwareRepository,
    private val catalog: CatalogRepository,
    private val fileStore: FirmwareFileStore,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val url = inputData.getString(FirmwareDownloadManager.KEY_URL)
            ?: return@withContext fail("no url")
        val firmwareId = inputData.getString(FirmwareDownloadManager.KEY_FIRMWARE_ID)
            ?: return@withContext fail("no firmware id")
        catalog.ensureLoaded()
        val fw = catalog.firmwares.value.firstOrNull { it.id == firmwareId }
            ?: return@withContext fail("the firmware is no longer on the marketplace")
        val target = fileStore.tempFile("dl-$firmwareId-${UUID.randomUUID()}")
        try {
            val bytes = client.download(url, target) { done, total ->
                val fraction = if (total > 0) done.toFloat() / total else -1f
                setProgress(
                    workDataOf(
                        FirmwareDownloadManager.KEY_FRACTION to fraction,
                        FirmwareDownloadManager.KEY_BYTES to done,
                        FirmwareDownloadManager.KEY_TOTAL to total,
                    )
                )
            }
            if (bytes <= 0) error("empty download")
            repository.addDownloaded(fw, target)
            Result.success()
        } catch (e: Exception) {
            target.delete()
            if (runAttemptCount < 3) Result.retry()
            else fail(e.message ?: "download failed")
        }
    }

    private fun fail(message: String): Result =
        Result.failure(workDataOf(FirmwareDownloadManager.KEY_ERROR to message))
}