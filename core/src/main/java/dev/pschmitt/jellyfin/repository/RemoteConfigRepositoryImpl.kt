package dev.pschmitt.jellyfin.repository

import android.os.Build
import dev.pschmitt.jellyfin.database.ServerDatabaseDao
import dev.pschmitt.jellyfin.models.AutoDownloadRuleDto
import dev.pschmitt.jellyfin.models.RemoteActiveRuleSummary
import dev.pschmitt.jellyfin.models.RemoteConfigCommand
import dev.pschmitt.jellyfin.models.RemoteDeviceInfo
import dev.pschmitt.jellyfin.models.toJollyfinEpisode
import dev.pschmitt.jellyfin.settings.domain.AppPreferences
import dev.pschmitt.jellyfin.utils.AutoDownloadRuleEvaluator
import dev.pschmitt.jellyfin.utils.Downloader
import dev.pschmitt.jellyfin.utils.clearDownloads
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.model.api.DisplayPreferencesDto
import timber.log.Timber

/**
 * Constructed via [dev.pschmitt.jellyfin.di.RemoteConfigModule] (a Hilt `@Provides`, mirroring
 * `AutoDownloadRuleModule`) rather than an `@Inject` constructor, since `data` has no Hilt plugin.
 * Lives in `core` rather than alongside every other `*RepositoryImpl` in `data` because applying an
 * [RemoteConfigCommand.EvaluateNow]/[RemoteConfigCommand.DownloadItem] command needs
 * [AutoDownloadRuleEvaluator]/[Downloader], both `core`-only - `data` has no dependency on `core`
 * (it's the other way around), so this class can't live there. The pure queue/expiry/pruning logic
 * it delegates to ([planRemoteConfigSync]) has no such dependency and stays in `data`, unit-tested
 * there without needing to fake any of this class's dependencies.
 *
 * [writeMutex] only serializes this process's own read-modify-writes; two different devices can
 * still race at the HTTP level (no ETag/CAS against the server). That's an accepted tradeoff for
 * this low-frequency, manual, personal-use feature - the pending queue (keyed by command id) and
 * the device registry (keyed by device id) are idempotent to replay, so a lost race just means a
 * change is picked up again on the next periodic sync rather than silently dropped.
 */
class RemoteConfigRepositoryImpl(
    private val currentRepository: () -> JellyfinRepository,
    private val ruleRepository: AutoDownloadRuleRepository,
    private val appPreferences: AppPreferences,
    private val database: ServerDatabaseDao,
    private val downloader: Downloader,
) : RemoteConfigRepository {
    // Asked for every time: it changes when offline mode is switched, this class stays.
    private val jellyfinRepository
        get() = currentRepository()

    private val json = Json { ignoreUnknownKeys = true }
    private val writeMutex = Mutex()

    override suspend fun listOtherDevices(): List<RemoteDeviceInfo> =
        withContext(Dispatchers.IO) {
            val thisId = appPreferences.getOrCreateThisDeviceId()
            decodeDevices(fetchBucket().customPrefs[KEY_DEVICES]).filter { it.id != thisId }
        }

    override suspend fun pushRuleUpdate(
        targetDeviceId: String,
        serverId: String,
        userId: UUID,
        seriesId: UUID,
        seasonIds: Set<UUID>,
        alsoFutureSeasons: Boolean,
        onlyNewEpisodes: Boolean,
        onlyUnwatched: Boolean,
        alsoDeleteDownloads: Boolean,
    ) {
        val showName = resolveShowName(seriesId)
        val originId = appPreferences.getOrCreateThisDeviceId()
        enqueue(
            RemoteConfigCommand.ReconcileRules(
                id = UUID.randomUUID().toString(),
                targetDeviceId = targetDeviceId,
                originDeviceId = originId,
                createdAt = System.currentTimeMillis(),
                serverId = serverId,
                displayName = showName,
                userId = userId.toString(),
                seriesId = seriesId.toString(),
                seasonIds = seasonIds.map { it.toString() },
                alsoFutureSeasons = alsoFutureSeasons,
                onlyNewEpisodes = onlyNewEpisodes,
                onlyUnwatched = onlyUnwatched,
                alsoDeleteDownloads = alsoDeleteDownloads,
            )
        )
    }

    override suspend fun pushRemoveRule(
        targetDeviceId: String,
        serverId: String,
        userId: UUID,
        seriesId: UUID,
        alsoDeleteDownloads: Boolean,
    ) {
        pushRuleUpdate(
            targetDeviceId = targetDeviceId,
            serverId = serverId,
            userId = userId,
            seriesId = seriesId,
            seasonIds = emptySet(),
            alsoFutureSeasons = false,
            onlyNewEpisodes = false,
            onlyUnwatched = false,
            alsoDeleteDownloads = alsoDeleteDownloads,
        )
    }

    override suspend fun pushDownloadWithScope(
        targetDeviceId: String,
        serverId: String,
        userId: UUID,
        seriesId: UUID,
        seasonIds: Set<UUID>,
        alsoFollowNew: Boolean,
        alsoFutureSeasons: Boolean,
        onlyUnwatched: Boolean,
    ) {
        // Mirrors ShowViewModel/SeasonViewModel/EpisodeViewModel's local downloadWithScope: the
        // immediate "evaluate what matches right now" part and the persistent-rule part are
        // independent of each other, not alternatives - see those ViewModels' own kdoc.
        val showName = resolveShowName(seriesId)
        val originId = appPreferences.getOrCreateThisDeviceId()
        val now = System.currentTimeMillis()
        if (seasonIds.isNotEmpty()) {
            enqueue(
                RemoteConfigCommand.EvaluateNow(
                    id = UUID.randomUUID().toString(),
                    targetDeviceId = targetDeviceId,
                    originDeviceId = originId,
                    createdAt = now,
                    serverId = serverId,
                    displayName = showName,
                    userId = userId.toString(),
                    seriesId = seriesId.toString(),
                    seasonIds = seasonIds.map { it.toString() },
                    onlyUnwatched = onlyUnwatched,
                )
            )
        }
        if (alsoFollowNew || alsoFutureSeasons) {
            enqueue(
                RemoteConfigCommand.ReconcileRules(
                    id = UUID.randomUUID().toString(),
                    targetDeviceId = targetDeviceId,
                    originDeviceId = originId,
                    createdAt = now,
                    serverId = serverId,
                    displayName = showName,
                    userId = userId.toString(),
                    seriesId = seriesId.toString(),
                    seasonIds = if (alsoFollowNew) seasonIds.map { it.toString() } else emptyList(),
                    alsoFutureSeasons = alsoFutureSeasons,
                    onlyNewEpisodes = false,
                    onlyUnwatched = onlyUnwatched,
                )
            )
        }
    }

    override suspend fun pushItemDownload(
        targetDeviceId: String,
        serverId: String,
        itemId: UUID,
        sourceId: String,
    ) {
        val itemName =
            try {
                jellyfinRepository.getItem(itemId)?.name ?: itemId.toString()
            } catch (e: Exception) {
                Timber.w(e, "Failed to resolve item name for remote download push")
                itemId.toString()
            }
        enqueue(
            RemoteConfigCommand.DownloadItem(
                id = UUID.randomUUID().toString(),
                targetDeviceId = targetDeviceId,
                originDeviceId = appPreferences.getOrCreateThisDeviceId(),
                createdAt = System.currentTimeMillis(),
                serverId = serverId,
                displayName = itemName,
                itemId = itemId.toString(),
                sourceId = sourceId,
            )
        )
    }

    override suspend fun pushSetRuleEnabled(
        targetDeviceId: String,
        serverId: String,
        userId: UUID,
        seriesId: UUID,
        enabled: Boolean,
    ) {
        val showName = resolveShowName(seriesId)
        enqueue(
            RemoteConfigCommand.SetRuleEnabled(
                id = UUID.randomUUID().toString(),
                targetDeviceId = targetDeviceId,
                originDeviceId = appPreferences.getOrCreateThisDeviceId(),
                createdAt = System.currentTimeMillis(),
                serverId = serverId,
                displayName = showName,
                userId = userId.toString(),
                seriesId = seriesId.toString(),
                enabled = enabled,
            )
        )
    }

    override suspend fun listPendingCommandsFromThisDevice(): List<RemoteConfigCommand> =
        withContext(Dispatchers.IO) {
            val thisId = appPreferences.getOrCreateThisDeviceId()
            decodeCommands(fetchBucket().customPrefs[KEY_PENDING]).filter {
                it.originDeviceId == thisId
            }
        }

    override suspend fun cancelPendingCommand(commandId: String) {
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                val bucket = fetchBucket()
                val pending =
                    decodeCommands(bucket.customPrefs[KEY_PENDING]).filterNot { it.id == commandId }
                writeBucket(bucket, KEY_PENDING to json.encodeToString(pending))
            }
        }
    }

    override fun isRemoteManagementEnabled(): Boolean =
        appPreferences.getValue(appPreferences.remoteManagementEnabled)

    override suspend fun setRemoteManagementEnabled(enabled: Boolean) {
        appPreferences.setValue(appPreferences.remoteManagementEnabled, enabled)
        if (!enabled) removeDeviceEntry(appPreferences.getOrCreateThisDeviceId())
    }

    override suspend fun removeDevice(deviceId: String) {
        removeDeviceEntry(deviceId)
    }

    private suspend fun removeDeviceEntry(deviceId: String) {
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                val bucket = fetchBucket()
                val devices =
                    decodeDevices(bucket.customPrefs[KEY_DEVICES]).filterNot { it.id == deviceId }
                val pending =
                    decodeCommands(bucket.customPrefs[KEY_PENDING]).filterNot {
                        it.targetDeviceId == deviceId
                    }
                writeBucket(
                    bucket,
                    KEY_DEVICES to json.encodeToString(devices),
                    KEY_PENDING to json.encodeToString(pending),
                )
            }
        }
    }

    private suspend fun resolveShowName(seriesId: UUID): String =
        try {
            jellyfinRepository.getShow(seriesId).name
        } catch (e: Exception) {
            Timber.w(e, "Failed to resolve show name for remote push")
            seriesId.toString()
        }

    private suspend fun enqueue(command: RemoteConfigCommand) {
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                // Re-fetch immediately before merging so this write is based on the freshest
                // state available, rather than whatever was last read by a different call.
                val bucket = fetchBucket()
                val pending = decodeCommands(bucket.customPrefs[KEY_PENDING]) + command
                writeBucket(bucket, KEY_PENDING to json.encodeToString(pending))
            }
        }
    }

    override suspend fun syncNow() {
        if (!isRemoteManagementEnabled()) return
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                val thisId = appPreferences.getOrCreateThisDeviceId()
                val now = System.currentTimeMillis()
                val bucket = fetchBucket()
                val allCommands = decodeCommands(bucket.customPrefs[KEY_PENDING])
                val devices = decodeDevices(bucket.customPrefs[KEY_DEVICES])

                val plan =
                    planRemoteConfigSync(
                        thisDeviceId = thisId,
                        thisDeviceName = Build.MODEL,
                        now = now,
                        allCommands = allCommands,
                        devices = devices,
                        hasServer = { serverId -> database.get(serverId) != null },
                        thisDeviceActiveRules = currentActiveRuleSummaries(),
                    )

                val failed = applyRemoteCommands(plan.commandsToApply, ::applyCommand)
                val done = plan.commandsToApply - failed.toSet()
                val pending = allCommands.filter { it in plan.remainingCommands || it in failed }

                if (
                    done.isEmpty() &&
                        pending.size == allCommands.size &&
                        !deviceRegistryNeedsUpdate(thisId, now, devices, plan.newDevices)
                ) {
                    return@withLock
                }
                writeBucket(
                    bucket,
                    KEY_PENDING to json.encodeToString(pending),
                    KEY_DEVICES to json.encodeToString(plan.newDevices),
                )
            }
        }
    }

    /**
     * This device's own currently-active auto-download rules, summarized per show - published on
     * every sync so a "remote devices" management screen elsewhere can see (and remotely clear)
     * what's live here, without needing its own query channel into this device's Room database.
     */
    private suspend fun currentActiveRuleSummaries(): List<RemoteActiveRuleSummary> {
        val serverId = appPreferences.getValue(appPreferences.currentServer) ?: return emptyList()
        val userId =
            try {
                jellyfinRepository.getUserId()
            } catch (e: Exception) {
                return emptyList()
            }
        return ruleRepository
            .getRules(serverId, userId)
            .groupBy { it.seriesId }
            .mapNotNull { (seriesId, rules) ->
                try {
                    RemoteActiveRuleSummary(
                        serverId = serverId,
                        seriesId = seriesId.toString(),
                        showName = jellyfinRepository.getShow(seriesId).name,
                        seasonCount = rules.count { it.seasonId != null && it.enabled },
                        alsoFutureSeasons = rules.any { it.seasonId == null && it.enabled },
                        enabled = rules.any { it.enabled },
                    )
                } catch (e: Exception) {
                    Timber.w(e, "Failed to resolve show name while publishing active-rule summary")
                    null
                }
            }
    }

    /** Returns false if the command should stay queued for the next sync. */
    private suspend fun applyCommand(command: RemoteConfigCommand): Boolean =
        try {
            when (command) {
                is RemoteConfigCommand.ReconcileRules -> {
                    applyReconcileRules(command)
                    true
                }
                is RemoteConfigCommand.EvaluateNow -> applyEvaluateNow(command)
                is RemoteConfigCommand.DownloadItem -> applyDownloadItem(command)
                is RemoteConfigCommand.SetRuleEnabled -> {
                    applySetRuleEnabled(command)
                    true
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalArgumentException) {
            // A malformed id stays malformed.
            Timber.e(e, "Dropping invalid remote command ${command.id}")
            true
        } catch (e: InvalidStatusException) {
            Timber.e(e, "Server refused what remote command ${command.id} needs")
            !isTemporaryHttpError(e.status)
        } catch (e: Exception) {
            Timber.e(e, "Failed to apply remote command ${command.id}, keeping it")
            false
        }

    private suspend fun applyReconcileRules(command: RemoteConfigCommand.ReconcileRules) {
        val userId = UUID.fromString(command.userId)
        val seriesId = UUID.fromString(command.seriesId)
        ruleRepository.reconcileRules(
            serverId = command.serverId,
            userId = userId,
            seriesId = seriesId,
            seasonIds = command.seasonIds.map { UUID.fromString(it) }.toSet(),
            alsoFutureSeasons = command.alsoFutureSeasons,
            onlyNewEpisodes = command.onlyNewEpisodes,
            onlyUnwatched = command.onlyUnwatched,
        )
        // Only makes sense once the rule is actually gone entirely (empty seasonIds and no
        // "future seasons" catch-all left active) - a ReconcileRules that still leaves part of
        // the show's scope active isn't a removal, so it shouldn't delete anything even if the
        // pushing device happened to set this flag. Mirrors AutoDownloadRulesViewModel
        // .deleteShowRule's exact local pattern, just applied here on the receiving device.
        if (
            command.alsoDeleteDownloads && command.seasonIds.isEmpty() && !command.alsoFutureSeasons
        ) {
            val episodes =
                database.getEpisodesByShowId(seriesId).map {
                    it.toJollyfinEpisode(database, userId)
                }
            clearDownloads(episodes, database, downloader)
        }
    }

    private suspend fun applyEvaluateNow(command: RemoteConfigCommand.EvaluateNow): Boolean {
        var complete = true
        val userId = UUID.fromString(command.userId)
        val seriesId = UUID.fromString(command.seriesId)
        val evaluator = AutoDownloadRuleEvaluator()
        for (seasonIdString in command.seasonIds) {
            // Transient (never persisted) - same as
            // ShowViewModel/SeasonViewModel/EpisodeViewModel's
            // local one-time "download what matches now" path, just evaluated here instead.
            val transientRule =
                AutoDownloadRuleDto(
                    serverId = command.serverId,
                    userId = userId,
                    seriesId = seriesId,
                    seasonId = UUID.fromString(seasonIdString),
                    enabled = true,
                    createdAt = command.createdAt,
                    onlyNewEpisodes = false,
                )
            val evaluated =
                evaluator.evaluate(
                    transientRule,
                    database,
                    jellyfinRepository,
                    downloader,
                    appPreferences,
                    command.onlyUnwatched,
                )
            if (!evaluated) complete = false
        }
        return complete
    }

    private suspend fun applySetRuleEnabled(command: RemoteConfigCommand.SetRuleEnabled) {
        ruleRepository.setRulesEnabledForShow(
            serverId = command.serverId,
            userId = UUID.fromString(command.userId),
            seriesId = UUID.fromString(command.seriesId),
            enabled = command.enabled,
        )
    }

    private suspend fun applyDownloadItem(command: RemoteConfigCommand.DownloadItem): Boolean {
        val itemId = UUID.fromString(command.itemId)
        // Already here or on its way, e.g. from an attempt whose result could not be written back.
        if (database.getSources(itemId).isNotEmpty()) return true
        val item = jellyfinRepository.getItem(itemId) ?: return true
        val (downloadId, _) =
            downloader.downloadItem(
                item,
                command.sourceId,
                downloader.resolvePreferredStorageIndex(),
            )
        return downloadId != -1L
    }

    private suspend fun fetchBucket(): DisplayPreferencesDto =
        jellyfinRepository.getDisplayPreferences(BUCKET_ID, CLIENT)

    private suspend fun writeBucket(
        bucket: DisplayPreferencesDto,
        vararg entries: Pair<String, String>,
    ) {
        jellyfinRepository.updateDisplayPreferences(
            BUCKET_ID,
            CLIENT,
            bucket.copy(customPrefs = bucket.customPrefs + entries),
        )
    }

    private fun decodeCommands(raw: String?): List<RemoteConfigCommand> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString(raw)
        } catch (e: Exception) {
            Timber.w(e, "Failed to decode pending remote commands, dropping")
            emptyList()
        }
    }

    private fun decodeDevices(raw: String?): List<RemoteDeviceInfo> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString(raw)
        } catch (e: Exception) {
            Timber.w(e, "Failed to decode remote device registry, dropping")
            emptyList()
        }
    }

    private companion object {
        const val BUCKET_ID = "jollyfin-remoteconfig"
        const val CLIENT = "JollyFinRemoteConfig"
        const val KEY_PENDING = "pending"
        const val KEY_DEVICES = "devices"
    }
}
