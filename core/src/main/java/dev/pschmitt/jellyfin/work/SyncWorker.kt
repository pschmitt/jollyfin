package dev.pschmitt.jellyfin.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dev.pschmitt.jellyfin.api.JellyfinApi
import dev.pschmitt.jellyfin.database.ServerDatabaseDao
import dev.pschmitt.jellyfin.models.JollyfinItem
import dev.pschmitt.jellyfin.models.User
import dev.pschmitt.jellyfin.models.toJollyfinEpisode
import dev.pschmitt.jellyfin.models.toJollyfinMovie
import dev.pschmitt.jellyfin.repository.isTemporaryHttpError
import dev.pschmitt.jellyfin.repository.serverPlayedLater
import dev.pschmitt.jellyfin.repository.toUpdate
import dev.pschmitt.jellyfin.settings.domain.AppPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import timber.log.Timber

@HiltWorker
class SyncWorker
@AssistedInject
constructor(
    @Assisted private val context: Context,
    @Assisted private val workerParams: WorkerParameters,
    val database: ServerDatabaseDao,
    val appPreferences: AppPreferences,
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val jellyfinApi =
            JellyfinApi(
                androidContext = context.applicationContext,
                requestTimeout = appPreferences.getValue(appPreferences.requestTimeout),
                connectTimeout = appPreferences.getValue(appPreferences.connectTimeout),
                socketTimeout = appPreferences.getValue(appPreferences.socketTimeout),
            )

        return withContext(Dispatchers.IO) {
            val servers = database.getAllServersSync()

            var allSent = true
            for (server in servers) {
                val serverWithAddressesAndUsers =
                    database.getServerWithAddressesAndUsers(server.id) ?: continue
                val serverAddress =
                    serverWithAddressesAndUsers.addresses.firstOrNull {
                        it.id == server.currentServerAddressId
                    } ?: continue
                for (user in serverWithAddressesAndUsers.users) {
                    jellyfinApi.apply {
                        api.update(baseUrl = serverAddress.address, accessToken = user.accessToken)
                        userId = user.id
                    }
                    val movies =
                        database.getMoviesByServerId(server.id).map {
                            it.toJollyfinMovie(database, user.id)
                        }
                    val episodes =
                        database.getEpisodesByServerId(server.id).map {
                            it.toJollyfinEpisode(database, user.id)
                        }

                    if (!syncUserData(jellyfinApi, user, movies + episodes)) allSent = false
                }
            }

            if (allSent) Result.success() else Result.retry()
        }
    }

    /** Returns false if something could not be sent now but may be later. */
    private suspend fun syncUserData(
        jellyfinApi: JellyfinApi,
        user: User,
        items: List<JollyfinItem>,
    ): Boolean {
        var allSent = true
        for (item in items) {
            val userData = database.getUserDataToBeSynced(user.id, item.id) ?: continue

            try {
                val serverData =
                    jellyfinApi.userDataApi
                        .getItemUserData(itemId = item.id, userId = user.id)
                        .content
                val keepServerProgress =
                    serverPlayedLater(userData.changedAt, serverData.lastPlayedDate)
                jellyfinApi.userDataApi.updateItemUserData(
                    itemId = item.id,
                    userId = user.id,
                    data = userData.toUpdate(keepServerProgress),
                )
                if (keepServerProgress) {
                    database.setPlaybackPositionTicks(
                        item.id,
                        user.id,
                        serverData.playbackPositionTicks,
                    )
                    database.setPlayed(user.id, item.id, serverData.played)
                    database.setLastPlayedDate(
                        user.id,
                        item.id,
                        serverData.lastPlayedDate.takeIf { serverData.played },
                    )
                }
                database.clearUserDataToBeSynced(user.id, item.id, userData.changedAt)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Failed to sync user data of item ${item.id}")
                // A request the server refuses (e.g. the item is gone) is not worth repeating.
                if (e !is InvalidStatusException || isTemporaryHttpError(e.status)) allSent = false
            }
        }
        return allSent
    }
}
