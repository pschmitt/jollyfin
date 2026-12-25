package dev.pschmitt.jellyfin.repository

import android.content.Context
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import dev.pschmitt.jellyfin.api.JellyfinApi
import dev.pschmitt.jellyfin.api.ServerFeatureDetector
import dev.pschmitt.jellyfin.database.ServerDatabaseDao
import dev.pschmitt.jellyfin.models.JollyfinCollection
import dev.pschmitt.jellyfin.models.JollyfinEpisode
import dev.pschmitt.jellyfin.models.JollyfinItem
import dev.pschmitt.jellyfin.models.JollyfinMovie
import dev.pschmitt.jellyfin.models.JollyfinPerson
import dev.pschmitt.jellyfin.models.JollyfinSeason
import dev.pschmitt.jellyfin.models.JollyfinSegment
import dev.pschmitt.jellyfin.models.JollyfinShow
import dev.pschmitt.jellyfin.models.JollyfinSource
import dev.pschmitt.jellyfin.models.PlaySession
import dev.pschmitt.jellyfin.models.SortBy
import dev.pschmitt.jellyfin.models.SortOrder
import dev.pschmitt.jellyfin.models.toJollyfinCollection
import dev.pschmitt.jellyfin.models.toJollyfinEpisode
import dev.pschmitt.jellyfin.models.toJollyfinItem
import dev.pschmitt.jellyfin.models.toJollyfinMovie
import dev.pschmitt.jellyfin.models.toJollyfinPerson
import dev.pschmitt.jellyfin.models.toJollyfinSeason
import dev.pschmitt.jellyfin.models.toJollyfinSegment
import dev.pschmitt.jellyfin.models.toJollyfinShow
import dev.pschmitt.jellyfin.models.toJollyfinSource
import dev.pschmitt.jellyfin.settings.domain.AppPreferences
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.DateTime
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.DeviceOptionsDto
import org.jellyfin.sdk.model.api.DeviceProfile
import org.jellyfin.sdk.model.api.DisplayPreferencesDto
import org.jellyfin.sdk.model.api.GeneralCommandType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemFilter
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.MediaType
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaybackInfoDto
import org.jellyfin.sdk.model.api.PlaybackOrder
import org.jellyfin.sdk.model.api.PlaybackProgressInfo
import org.jellyfin.sdk.model.api.PlaybackStartInfo
import org.jellyfin.sdk.model.api.PlaybackStopInfo
import org.jellyfin.sdk.model.api.PublicSystemInfo
import org.jellyfin.sdk.model.api.RepeatMode
import org.jellyfin.sdk.model.api.SortOrder as ItemSortOrder
import org.jellyfin.sdk.model.api.SubtitleDeliveryMethod
import org.jellyfin.sdk.model.api.SubtitleProfile
import org.jellyfin.sdk.model.api.UpdateUserItemDataDto
import org.jellyfin.sdk.model.api.UserConfiguration
import timber.log.Timber

class JellyfinRepositoryImpl(
    private val context: Context,
    private val jellyfinApi: JellyfinApi,
    private val database: ServerDatabaseDao,
    private val appPreferences: AppPreferences,
) : JellyfinRepository {
    private val serverFeatures = ServerFeatureDetector(appPreferences) { jellyfinApi.api.baseUrl }

    override suspend fun getPublicSystemInfo(): PublicSystemInfo =
        withContext(Dispatchers.IO) { jellyfinApi.systemApi.getPublicSystemInfo().content }

    override suspend fun getUserViews(): List<BaseItemDto> =
        withContext(Dispatchers.IO) {
            // One of the first things the app wants to know.
            serverFeatures.prepare()
            jellyfinApi.viewsApi.getUserViews(userId = jellyfinApi.userId!!).content.items
        }

    override suspend fun getEpisode(itemId: UUID): JollyfinEpisode =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItem(itemId = itemId, userId = jellyfinApi.userId!!)
                .content
                .toJollyfinEpisode(this@JellyfinRepositoryImpl, database)!!
        }

    override suspend fun getMovie(itemId: UUID): JollyfinMovie =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItem(itemId = itemId, userId = jellyfinApi.userId!!)
                .content
                .toJollyfinMovie(this@JellyfinRepositoryImpl, database)
        }

    override suspend fun getShow(itemId: UUID): JollyfinShow =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItem(itemId = itemId, userId = jellyfinApi.userId!!)
                .content
                .toJollyfinShow(this@JellyfinRepositoryImpl, database)
        }

    override suspend fun getSeason(itemId: UUID): JollyfinSeason =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItem(itemId = itemId, userId = jellyfinApi.userId!!)
                .content
                .toJollyfinSeason(this@JellyfinRepositoryImpl)
        }

    override suspend fun getLibraries(): List<JollyfinCollection> =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItems(userId = jellyfinApi.userId!!)
                .content
                .items
                .mapNotNull { it.toJollyfinCollection(this@JellyfinRepositoryImpl) }
        }

    override suspend fun getItem(itemId: UUID): JollyfinItem? =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItem(itemId = itemId, userId = jellyfinApi.userId!!)
                .content
                .toJollyfinItem(this@JellyfinRepositoryImpl)
        }

    override suspend fun getItems(
        parentId: UUID?,
        includeTypes: List<BaseItemKind>?,
        recursive: Boolean,
        sortBy: SortBy,
        sortOrder: SortOrder,
        startIndex: Int?,
        limit: Int?,
        searchTerm: String?,
    ): List<JollyfinItem> =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItems(
                    userId = jellyfinApi.userId!!,
                    parentId = parentId,
                    includeItemTypes = includeTypes,
                    recursive = recursive,
                    sortBy = listOf(ItemSortBy.fromName(sortBy.sortString)),
                    sortOrder = listOf(ItemSortOrder.fromName(sortOrder.sortString)),
                    startIndex = startIndex,
                    limit = limit,
                    searchTerm = searchTerm,
                    fields = listOf(ItemFields.PROVIDER_IDS),
                )
                .content
                .items
                .mapNotNull { it.toJollyfinItem(this@JellyfinRepositoryImpl, database) }
        }

    override suspend fun getItemsPaging(
        parentId: UUID?,
        includeTypes: List<BaseItemKind>?,
        recursive: Boolean,
        sortBy: SortBy,
        sortOrder: SortOrder,
        searchTerm: String?,
    ): Flow<PagingData<JollyfinItem>> {
        return Pager(
                config = PagingConfig(pageSize = 10, enablePlaceholders = false),
                pagingSourceFactory = {
                    ItemsPagingSource(
                        this,
                        parentId,
                        includeTypes,
                        recursive,
                        sortBy,
                        sortOrder,
                        searchTerm,
                    )
                },
            )
            .flow
    }

    override suspend fun getPerson(personId: UUID): JollyfinPerson =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItem(itemId = personId, userId = jellyfinApi.userId!!)
                .content
                .toJollyfinPerson(this@JellyfinRepositoryImpl)
        }

    override suspend fun getPersonItems(
        personIds: List<UUID>,
        includeTypes: List<BaseItemKind>?,
        recursive: Boolean,
    ): List<JollyfinItem> =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItems(
                    userId = jellyfinApi.userId!!,
                    personIds = personIds,
                    includeItemTypes = includeTypes,
                    recursive = recursive,
                    fields = listOf(ItemFields.PROVIDER_IDS),
                )
                .content
                .items
                .mapNotNull { it.toJollyfinItem(this@JellyfinRepositoryImpl, database) }
        }

    override suspend fun getFavoriteItems(): List<JollyfinItem> =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItems(
                    userId = jellyfinApi.userId!!,
                    filters = listOf(ItemFilter.IS_FAVORITE),
                    includeItemTypes =
                        listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.EPISODE),
                    recursive = true,
                    fields = listOf(ItemFields.PROVIDER_IDS),
                )
                .content
                .items
                .mapNotNull { it.toJollyfinItem(this@JellyfinRepositoryImpl, database) }
        }

    override suspend fun getSearchItems(query: String): List<JollyfinItem> =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getItems(
                    userId = jellyfinApi.userId!!,
                    searchTerm = query,
                    includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                    recursive = true,
                    fields = listOf(ItemFields.PROVIDER_IDS),
                )
                .content
                .items
                .mapNotNull { it.toJollyfinItem(this@JellyfinRepositoryImpl, database) }
        }

    override suspend fun searchPeople(query: String): List<JollyfinPerson> =
        withContext(Dispatchers.IO) {
            jellyfinApi.personApi
                .getPersons(searchTerm = query, limit = 10, userId = jellyfinApi.userId!!)
                .content
                .items
                .map { it.toJollyfinPerson(this@JellyfinRepositoryImpl) }
        }

    override suspend fun getSuggestions(): List<JollyfinItem> =
        withContext(Dispatchers.IO) {
            jellyfinApi.suggestionsApi
                .getSuggestions(
                    jellyfinApi.userId!!,
                    limit = 6,
                    type = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                )
                .content
                .items
                .mapNotNull { it.toJollyfinItem(this@JellyfinRepositoryImpl, database) }
        }

    override suspend fun getResumeItems(): List<JollyfinItem> =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getResumeItems(
                    userId = jellyfinApi.userId!!,
                    limit = 12,
                    includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.EPISODE),
                    fields = DOWNLOADABLE_FIELDS,
                )
                .content
                .items
                .mapNotNull { it.toJollyfinItem(this@JellyfinRepositoryImpl, database) }
        }

    override suspend fun getLatestMedia(parentId: UUID): List<JollyfinItem> =
        withContext(Dispatchers.IO) {
            jellyfinApi.libraryApi
                .getLatestMedia(
                    userId = jellyfinApi.userId!!,
                    parentId = parentId,
                    limit = 16,
                    // DateCreated isn't in the server's default field set - without asking for it
                    // explicitly, every item comes back with a null dateCreated, so
                    // JollyfinItem.isRecentlyAdded() (the Home "NEW" badge) always reads false.
                    fields = listOf(ItemFields.PROVIDER_IDS, ItemFields.DATE_CREATED),
                )
                .content
                .mapNotNull { it.toJollyfinItem(this@JellyfinRepositoryImpl, database) }
        }

    override suspend fun getSeasons(seriesId: UUID, offline: Boolean): List<JollyfinSeason> =
        withContext(Dispatchers.IO) {
            if (!offline) {
                jellyfinApi.showsApi
                    .getSeasons(seriesId = seriesId, userId = jellyfinApi.userId!!)
                    .content
                    .items
                    .map { it.toJollyfinSeason(this@JellyfinRepositoryImpl) }
            } else {
                database.getSeasonsByShowId(seriesId).map {
                    it.toJollyfinSeason(database, jellyfinApi.userId!!)
                }
            }
        }

    override suspend fun getNextUp(seriesId: UUID?): List<JollyfinEpisode> =
        withContext(Dispatchers.IO) {
            jellyfinApi.showsApi
                .getNextUp(
                    userId = jellyfinApi.userId!!,
                    limit = 24,
                    seriesId = seriesId,
                    fields = DOWNLOADABLE_FIELDS,
                    enableResumable = false,
                )
                .content
                .items
                .mapNotNull { it.toJollyfinEpisode(this@JellyfinRepositoryImpl, database) }
        }

    override suspend fun getEpisodes(
        seriesId: UUID,
        seasonId: UUID,
        fields: List<ItemFields>?,
        startItemId: UUID?,
        limit: Int?,
        offline: Boolean,
    ): List<JollyfinEpisode> =
        withContext(Dispatchers.IO) {
            if (!offline) {
                jellyfinApi.showsApi
                    .getEpisodes(
                        seriesId = seriesId,
                        userId = jellyfinApi.userId!!,
                        seasonId = seasonId,
                        fields = fields,
                        startItemId = startItemId,
                        limit = limit,
                    )
                    .content
                    .items
                    .mapNotNull { it.toJollyfinEpisode(this@JellyfinRepositoryImpl, database) }
            } else {
                database.getEpisodesBySeasonId(seasonId).map {
                    it.toJollyfinEpisode(database, jellyfinApi.userId!!)
                }
            }
        }

    override suspend fun getMediaSources(itemId: UUID, includePath: Boolean): List<JollyfinSource> =
        withContext(Dispatchers.IO) {
            val sources = mutableListOf<JollyfinSource>()
            val playbackInfo =
                jellyfinApi.mediaInfoApi
                    .getPostedPlaybackInfo(
                        itemId,
                        PlaybackInfoDto(
                            userId = jellyfinApi.userId!!,
                            deviceProfile =
                                DeviceProfile(
                                    name = "Direct play all",
                                    maxStaticBitrate = 1_000_000_000,
                                    maxStreamingBitrate = 1_000_000_000,
                                    codecProfiles = emptyList(),
                                    containerProfiles = emptyList(),
                                    directPlayProfiles = emptyList(),
                                    transcodingProfiles = emptyList(),
                                    subtitleProfiles =
                                        listOf(
                                            SubtitleProfile("srt", SubtitleDeliveryMethod.EXTERNAL),
                                            SubtitleProfile("ass", SubtitleDeliveryMethod.EXTERNAL),
                                        ),
                                ),
                            maxStreamingBitrate = 1_000_000_000,
                        ),
                    )
                    .content
            val playSessionId =
                playbackInfo.playSessionId.takeIf {
                    serverFeatures.get().reportsNeedPlaySession
                }
            sources.addAll(
                playbackInfo.mediaSources.map {
                    it.toJollyfinSource(
                        this@JellyfinRepositoryImpl,
                        itemId,
                        includePath,
                        playSessionId,
                    )
                }
            )
            sources.addAll(database.getSources(itemId).map { it.toJollyfinSource(database) })
            sources
        }

    override suspend fun getStreamUrl(
        itemId: UUID,
        mediaSourceId: String,
        playSessionId: String?,
    ): String =
        withContext(Dispatchers.IO) {
            try {
                jellyfinApi.videosApi.getVideoStreamUrl(
                    itemId,
                    static = true,
                    mediaSourceId = mediaSourceId,
                    playSessionId = playSessionId,
                )
            } catch (e: Exception) {
                Timber.e(e)
                ""
            }
        }

    override suspend fun getSegments(itemId: UUID): List<JollyfinSegment> =
        withContext(Dispatchers.IO) {
            val databaseSegments = database.getSegments(itemId).map { it.toJollyfinSegment() }

            if (databaseSegments.isNotEmpty()) {
                return@withContext databaseSegments
            }

            try {
                val apiSegments =
                    jellyfinApi.mediaSegmentsApi.getItemSegments(itemId).content.items.map {
                        it.toJollyfinSegment()
                    }

                return@withContext apiSegments
            } catch (e: Exception) {
                Timber.e(e)
                return@withContext emptyList()
            }
        }

    override suspend fun getTrickplayData(itemId: UUID, width: Int, index: Int): ByteArray? =
        withContext(Dispatchers.IO) {
            try {
                try {
                    val sources = File(context.filesDir, "trickplay/$itemId").listFiles()
                    if (sources != null) {
                        return@withContext File(sources.first(), index.toString()).readBytes()
                    }
                } catch (_: Exception) {}

                return@withContext jellyfinApi.trickplayApi
                    .getTrickplayTileImage(itemId, width, index)
                    .content
            } catch (_: Exception) {
                return@withContext null
            }
        }

    override suspend fun postCapabilities() {
        Timber.d("Sending capabilities")
        withContext(Dispatchers.IO) {
            jellyfinApi.sessionApi.postCapabilities(
                playableMediaTypes = listOf(MediaType.VIDEO),
                supportedCommands =
                    listOf(
                        GeneralCommandType.VOLUME_UP,
                        GeneralCommandType.VOLUME_DOWN,
                        GeneralCommandType.TOGGLE_MUTE,
                        GeneralCommandType.SET_AUDIO_STREAM_INDEX,
                        GeneralCommandType.SET_SUBTITLE_STREAM_INDEX,
                        GeneralCommandType.MUTE,
                        GeneralCommandType.UNMUTE,
                        GeneralCommandType.SET_VOLUME,
                        GeneralCommandType.DISPLAY_MESSAGE,
                        GeneralCommandType.PLAY,
                        GeneralCommandType.PLAY_STATE,
                        GeneralCommandType.PLAY_NEXT,
                        GeneralCommandType.PLAY_MEDIA_SOURCE,
                    ),
                supportsMediaControl = true,
            )
        }
    }

    override suspend fun postPlaybackStart(itemId: UUID, playSession: PlaySession?) {
        Timber.d("Sending start $itemId")
        withContext(Dispatchers.IO) {
            jellyfinApi.sessionApi.reportPlaybackStart(
                PlaybackStartInfo(
                    itemId = itemId,
                    playSessionId = playSession?.id,
                    mediaSourceId = playSession?.mediaSourceId,
                    canSeek = true,
                    isPaused = false,
                    isMuted = false,
                    playMethod = PlayMethod.DIRECT_PLAY,
                    repeatMode = RepeatMode.REPEAT_NONE,
                    playbackOrder = PlaybackOrder.DEFAULT,
                )
            )
        }
    }

    override suspend fun postPlaybackStop(
        itemId: UUID,
        positionTicks: Long,
        playedPercentage: Int,
        playSession: PlaySession?,
    ) {
        Timber.d("Sending stop $itemId")
        withContext(Dispatchers.IO) {
            when {
                playedPercentage < 10 -> {
                    database.setPlaybackPositionTicks(itemId, jellyfinApi.userId!!, 0)
                    database.setPlayed(jellyfinApi.userId!!, itemId, false)
                    database.setLastPlayedDate(jellyfinApi.userId!!, itemId, null)
                }
                playedPercentage > 90 -> {
                    database.setPlaybackPositionTicks(itemId, jellyfinApi.userId!!, 0)
                    database.setPlayed(jellyfinApi.userId!!, itemId, true)
                    database.setLastPlayedDate(jellyfinApi.userId!!, itemId, DateTime.now())
                }
                else -> {
                    database.setPlaybackPositionTicks(itemId, jellyfinApi.userId!!, positionTicks)
                    database.setPlayed(jellyfinApi.userId!!, itemId, false)
                    database.setLastPlayedDate(jellyfinApi.userId!!, itemId, null)
                }
            }
            try {
                jellyfinApi.sessionApi.reportPlaybackStopped(
                    PlaybackStopInfo(
                        itemId = itemId,
                        playSessionId = playSession?.id,
                        mediaSourceId = playSession?.mediaSourceId,
                        positionTicks = positionTicks,
                        failed = false,
                    )
                )
                if (playSession == null) {
                    saveUnreportedProgress(
                        itemId,
                        positionTicks,
                        isFinished = playedPercentage > 90,
                    )
                }
                sendUnsyncedUserData(itemId)
            } catch (_: Exception) {
                database.markUserDataToBeSynced(jellyfinApi.userId!!, itemId)
            }
        }
    }

    /**
     * A download plays without the server having handed out a play session. Where reports don't
     * count without one, this saves how far it got.
     */
    private suspend fun saveUnreportedProgress(
        itemId: UUID,
        positionTicks: Long,
        isFinished: Boolean,
    ) {
        if (!serverFeatures.get().reportsNeedPlaySession) return
        jellyfinApi.userDataApi.updateItemUserData(
            itemId = itemId,
            userId = jellyfinApi.userId!!,
            data =
                if (isFinished) UpdateUserItemDataDto(playbackPositionTicks = 0, played = true)
                else UpdateUserItemDataDto(playbackPositionTicks = positionTicks),
        )
    }

    /**
     * The server just took a playback report for [itemId], so it is this device that knows best:
     * settles what earlier failed reports left behind right away. Otherwise SyncWorker would send
     * it at some later time, possibly over newer progress from another device.
     */
    private suspend fun sendUnsyncedUserData(itemId: UUID) {
        val userId = jellyfinApi.userId!!
        val userData = database.getUserDataToBeSynced(userId, itemId) ?: return
        jellyfinApi.userDataApi.updateItemUserData(
            itemId = itemId,
            userId = userId,
            data = userData.toUpdate(),
        )
        database.clearUserDataToBeSynced(userId, itemId, userData.changedAt)
    }

    override suspend fun postPlaybackProgress(
        itemId: UUID,
        positionTicks: Long,
        isPaused: Boolean,
        playSession: PlaySession?,
    ) {
        Timber.d("Posting progress of $itemId, position: $positionTicks")
        withContext(Dispatchers.IO) {
            database.setPlaybackPositionTicks(itemId, jellyfinApi.userId!!, positionTicks)
            try {
                jellyfinApi.sessionApi.reportPlaybackProgress(
                    PlaybackProgressInfo(
                        itemId = itemId,
                        playSessionId = playSession?.id,
                        mediaSourceId = playSession?.mediaSourceId,
                        canSeek = true,
                        isPaused = isPaused,
                        isMuted = false,
                        playMethod = PlayMethod.DIRECT_PLAY,
                        repeatMode = RepeatMode.REPEAT_NONE,
                        playbackOrder = PlaybackOrder.DEFAULT,
                        positionTicks = positionTicks,
                    )
                )
                if (playSession == null) {
                    saveUnreportedProgress(itemId, positionTicks, isFinished = false)
                }
                sendUnsyncedUserData(itemId)
            } catch (_: Exception) {
                database.markUserDataToBeSynced(jellyfinApi.userId!!, itemId)
            }
        }
    }

    override suspend fun markAsFavorite(itemId: UUID) {
        withContext(Dispatchers.IO) {
            database.setFavorite(jellyfinApi.userId!!, itemId, true)
            try {
                jellyfinApi.userDataApi.markFavoriteItem(itemId = itemId)
            } catch (_: Exception) {
                database.markUserDataToBeSynced(jellyfinApi.userId!!, itemId)
            }
        }
    }

    override suspend fun unmarkAsFavorite(itemId: UUID) {
        withContext(Dispatchers.IO) {
            database.setFavorite(jellyfinApi.userId!!, itemId, false)
            try {
                jellyfinApi.userDataApi.unmarkFavoriteItem(itemId = itemId)
            } catch (_: Exception) {
                database.markUserDataToBeSynced(jellyfinApi.userId!!, itemId)
            }
        }
    }

    override suspend fun markAsPlayed(itemId: UUID) {
        withContext(Dispatchers.IO) {
            database.setPlayed(jellyfinApi.userId!!, itemId, true)
            database.setLastPlayedDate(jellyfinApi.userId!!, itemId, DateTime.now())
            try {
                jellyfinApi.userDataApi.markPlayedItem(itemId = itemId)
            } catch (_: Exception) {
                database.markUserDataToBeSynced(jellyfinApi.userId!!, itemId)
            }
        }
    }

    override suspend fun markAsUnplayed(itemId: UUID) {
        withContext(Dispatchers.IO) {
            database.setPlayed(jellyfinApi.userId!!, itemId, false)
            database.setLastPlayedDate(jellyfinApi.userId!!, itemId, null)
            try {
                jellyfinApi.userDataApi.markUnplayedItem(itemId = itemId)
            } catch (_: Exception) {
                database.markUserDataToBeSynced(jellyfinApi.userId!!, itemId)
            }
        }
    }

    override suspend fun deleteItem(itemId: UUID) {
        withContext(Dispatchers.IO) { jellyfinApi.libraryApi.deleteItem(itemId) }
    }

    override suspend fun refreshLibrary() {
        withContext(Dispatchers.IO) {
            // Others notice new files on their own.
            if (serverFeatures.get().libraryScan) jellyfinApi.libraryApi.refreshLibrary()
        }
    }

    override fun getBaseUrl() = jellyfinApi.api.baseUrl.orEmpty()

    override fun getAccessToken() = jellyfinApi.api.accessToken

    override suspend fun updateDeviceName(name: String) {
        withContext(Dispatchers.IO) {
            jellyfinApi.jellyfin.deviceInfo?.id?.let { id ->
                jellyfinApi.devicesApi.updateDeviceOptions(
                    id = id,
                    data = DeviceOptionsDto(0, customName = name),
                )
            }
        }
    }

    override suspend fun getUserConfiguration(): UserConfiguration =
        withContext(Dispatchers.IO) { jellyfinApi.userApi.getCurrentUser().content.configuration!! }

    override suspend fun canDeleteMedia(): Boolean =
        withContext(Dispatchers.IO) {
            jellyfinApi.userApi.getCurrentUser().content.policy?.enableContentDeletion == true
        }

    override suspend fun isCurrentUserAdministrator(): Boolean =
        withContext(Dispatchers.IO) {
            jellyfinApi.userApi.getCurrentUser().content.policy?.isAdministrator == true
        }

    override suspend fun getDownloads(): List<JollyfinItem> =
        withContext(Dispatchers.IO) {
            val items = mutableListOf<JollyfinItem>()
            items.addAll(
                database
                    .getMoviesByServerId(appPreferences.getValue(appPreferences.currentServer)!!)
                    .map { it.toJollyfinMovie(database, jellyfinApi.userId!!) }
            )
            items.addAll(
                database
                    .getShowsByServerId(appPreferences.getValue(appPreferences.currentServer)!!)
                    .map { it.toJollyfinShow(database, jellyfinApi.userId!!) }
            )
            items
        }

    override fun getUserId(): UUID {
        return jellyfinApi.userId!!
    }

    override suspend fun getDisplayPreferences(
        displayPreferencesId: String,
        client: String,
    ): DisplayPreferencesDto =
        withContext(Dispatchers.IO) {
            jellyfinApi.displayPreferencesApi
                .getDisplayPreferences(
                    displayPreferencesId = displayPreferencesId,
                    userId = jellyfinApi.userId!!,
                    client = client,
                )
                .content
        }

    override suspend fun updateDisplayPreferences(
        displayPreferencesId: String,
        client: String,
        data: DisplayPreferencesDto,
    ) {
        withContext(Dispatchers.IO) {
            jellyfinApi.displayPreferencesApi.updateDisplayPreferences(
                displayPreferencesId = displayPreferencesId,
                userId = jellyfinApi.userId!!,
                client = client,
                data = data,
            )
        }
    }

    private companion object {
        /**
         * For lists whose items can be downloaded right away: whether the server allows it, the
         * files, and what is stored with a download. The server leaves all of these out by default.
         */
        val DOWNLOADABLE_FIELDS =
            listOf(
                ItemFields.PROVIDER_IDS,
                ItemFields.CAN_DOWNLOAD,
                ItemFields.MEDIA_SOURCES,
                ItemFields.OVERVIEW,
                ItemFields.CHAPTERS,
                ItemFields.TRICKPLAY,
            )
    }
}
