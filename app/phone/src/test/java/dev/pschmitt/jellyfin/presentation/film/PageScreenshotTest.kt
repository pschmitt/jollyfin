package dev.pschmitt.jellyfin.presentation.film

import android.app.Application
import android.app.DownloadManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.SuccessResult
import dev.pschmitt.jellyfin.core.R as CoreR
import dev.pschmitt.jellyfin.core.presentation.dummy.dummyEpisode
import dev.pschmitt.jellyfin.core.presentation.dummy.dummyMovie
import dev.pschmitt.jellyfin.film.presentation.calendar.CalendarState
import dev.pschmitt.jellyfin.film.presentation.downloads.DownloadShowGroup
import dev.pschmitt.jellyfin.film.presentation.downloads.DownloadsState
import dev.pschmitt.jellyfin.film.presentation.home.HomeState
import dev.pschmitt.jellyfin.film.presentation.search.SearchState
import dev.pschmitt.jellyfin.models.CollectionType
import dev.pschmitt.jellyfin.models.HomeItem
import dev.pschmitt.jellyfin.models.HomeSection
import dev.pschmitt.jellyfin.models.JollyfinImages
import dev.pschmitt.jellyfin.models.JollyfinItem
import dev.pschmitt.jellyfin.models.JollyfinPerson
import dev.pschmitt.jellyfin.models.JollyfinSourceType
import dev.pschmitt.jellyfin.models.PvrFailure
import dev.pschmitt.jellyfin.models.PvrFetchError
import dev.pschmitt.jellyfin.models.PvrSource
import dev.pschmitt.jellyfin.models.UiText
import dev.pschmitt.jellyfin.models.View
import dev.pschmitt.jellyfin.presentation.film.components.HeroDownload
import dev.pschmitt.jellyfin.presentation.settings.pvr.PvrServiceSection
import dev.pschmitt.jellyfin.presentation.settings.pvr.PvrTestState
import dev.pschmitt.jellyfin.presentation.theme.JollyfinTheme
import dev.pschmitt.jellyfin.presentation.utils.LocalOfflineMode
import dev.pschmitt.jellyfin.utils.DeviceStorageStats
import dev.pschmitt.jellyfin.utils.DownloadProgress
import dev.pschmitt.jellyfin.utils.HomeSectionKeys
import java.io.File
import java.time.LocalDateTime
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the main pages in their different states to build/outputs/page-screenshots, light and
 * dark. Only open movies and drawn pictures: nothing here comes from a real server.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = PHONE)
class PageScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private var dark = androidx.compose.runtime.mutableStateOf(true)

    private val sintel = film("Sintel", minutes = 15, watched = 6)
    private val tears = film("Tears of Steel", minutes = 12, watched = 4)
    private val spring = film("Spring", minutes = 8)
    private val bunny = film("Big Buck Bunny", minutes = 10)
    private val elephants = film("Elephants Dream", minutes = 11)
    private val caminandes =
        (1..4).map { number ->
            dummyEpisode.copy(
                id = UUID(2, number.toLong()),
                name = listOf("Llama Drama", "Gran Dillama", "Llamigos", "Cierzo")[number - 1],
                indexNumber = number,
                seriesId = UUID(3, 1),
                seriesName = "Caminandes",
                runtimeTicks = 3 * MINUTE,
                playbackPositionTicks = 0,
                played = false,
                images = art("Caminandes"),
            )
        }

    @OptIn(DelicateCoilApi::class)
    @Before
    fun drawPicturesInsteadOfLoadingThem() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(context)
                .coroutineContext(Dispatchers.Unconfined)
                .components {
                    add(
                        Interceptor { chain ->
                            SuccessResult(
                                image = drawing(chain.request.data.toString()).asImage(),
                                request = chain.request,
                                dataSource = DataSource.MEMORY,
                            )
                        }
                    )
                }
                .build()
        )
    }

    // region Watch

    private val watch =
        HomeState(
            resumeSection = section("Continue watching", listOf(sintel, tears)),
            nextUpSection = section("Next up", caminandes.take(2)),
            views =
                listOf(
                    HomeItem.ViewItem(
                        View(
                            id = UUID(4, 1),
                            name = "Films",
                            items = listOf(spring, bunny, elephants),
                            type = CollectionType.Movies,
                        )
                    )
                ),
            sectionOrder =
                listOf(
                    HomeSectionKeys.CONTINUE_WATCHING,
                    HomeSectionKeys.NEXT_UP,
                    HomeSectionKeys.view(UUID(4, 1)),
                ),
        )

    @Test fun watch() = shoot("watch") { Watch(watch) }

    @Test
    fun watchStaysAtTheTopWhileLoading() {
        var state by
            androidx.compose.runtime.mutableStateOf(
                HomeState(isLoading = true, sectionOrder = watch.sectionOrder)
            )
        compose.setContent {
            CompositionLocalProvider(LocalOfflineMode provides false) {
                JollyfinTheme(darkTheme = true) { Watch(state) }
            }
        }
        compose.waitForIdle()
        state = watch.copy(resumeSection = null, nextUpSection = null, isLoading = true)
        compose.waitForIdle()
        state = watch
        compose.onNodeWithText("Sintel").assertIsDisplayed()
    }

    @Test
    fun watchEpisode() =
        shoot("watch-episode") {
            Watch(
                watch.copy(
                    resumeSection = null,
                    nextUpSection = section("Next up", caminandes),
                )
            )
        }

    @Test
    fun watchEmpty() =
        shoot("watch-empty") {
            Watch(HomeState(views = watch.views, sectionOrder = watch.sectionOrder))
        }

    @Test
    fun watchNoConnection() =
        shoot("watch-no-connection") {
            Watch(watch.copy(error = Exception("The server did not answer in time")))
        }

    @Test
    fun watchOffline() =
        shoot("watch-offline", offline = true) {
            Watch(watch.copy(views = emptyList()), HeroDownload.DONE, links = emptyList())
        }

    @Test @Config(qualifiers = TABLET) fun watchTablet() = shoot("watch-tablet") { Watch(watch) }

    @Composable
    private fun Watch(
        state: HomeState,
        download: HeroDownload = HeroDownload.AVAILABLE,
        links: List<HomeLink> =
            listOf(
                HomeLink("Media", CoreR.drawable.ic_library) {},
                HomeLink("Calendar", CoreR.drawable.ic_calendar) {},
            ),
    ) =
        HomeScreenLayout(
            state = state,
            onAction = {},
            profileName = "Demo",
            heroDownload = download,
            links = links,
        )

    // endregion
    // region Find

    private val library = listOf(spring, sintel, bunny, tears, elephants)

    @Test fun find() = shoot("find") { Find(SearchState(query = "e", items = library)) }

    @Test
    fun findTime() =
        shoot("find-time") {
            Find(SearchState(maxMinutes = 30, items = library + film("Cosmos Laundromat", 95)))
        }

    @Test
    fun findPeople() =
        shoot("find-people") {
            Find(
                SearchState(
                    query = "sin",
                    items = listOf(sintel),
                    people =
                        listOf(JollyfinPerson(UUID(5, 1), "Sample Person", "", JollyfinImages())),
                )
            )
        }

    @Test fun findEmpty() = shoot("find-empty") { Find(SearchState()) }

    @Test
    fun findNothingFits() =
        shoot("find-nothing-fits") { Find(SearchState(query = "zebra", maxMinutes = 30)) }

    @Test fun findOffline() = shoot("find-offline", offline = true) { Find(SearchState()) }

    @Test
    fun findFailed() = shoot("find-failed") { Find(SearchState(query = "spring", failed = true)) }

    @Test
    @Config(qualifiers = TABLET)
    fun findTablet() = shoot("find-tablet") { Find(SearchState(query = "e", items = library)) }

    @Composable
    private fun Find(state: SearchState) =
        FindScreenLayout(state = state, onPlayClick = {}, onAction = {})

    // endregion
    // region On this phone

    private val storage = listOf(DeviceStorageStats("/internal", 64 * GB, 18 * GB, false))

    private val downloads =
        DownloadsState(
            movies =
                listOf(
                    downloaded(sintel, 1_400),
                    downloaded(tears, 1_300),
                    downloaded(spring, 700),
                    downloaded(elephants, 900),
                ),
            showGroups =
                listOf(
                    DownloadShowGroup(
                        UUID(3, 1),
                        "Caminandes",
                        caminandes.map { it.copy(sources = localSource(it.name, 200)) },
                    ),
                    DownloadShowGroup(
                        UUID(3, 2),
                        "Pioneer One",
                        listOf(
                            caminandes[0].copy(
                                id = UUID(2, 9),
                                name = "Earthfall",
                                seriesId = UUID(3, 2),
                                seriesName = "Pioneer One",
                                played = true,
                                lastPlayedDate = LocalDateTime.now(),
                                sources = localSource("Earthfall", 300),
                                images = art("Pioneer One"),
                            )
                        ),
                    ),
                ),
            downloadProgress =
                mapOf(
                    elephants.id to waiting(900),
                    caminandes[3].id to waiting(1_000),
                    spring.id to
                        DownloadProgress(
                            status = DownloadManager.STATUS_PAUSED,
                            percent = 62,
                            downloadedBytes = 434 * MB,
                            totalBytes = 700 * MB,
                        ),
                ),
            deviceStorages = storage,
            autoDeleteWatchedEnabled = true,
            autoDeleteWatchedHours = 24,
        )

    @Test fun downloads() = shoot("on-this-phone") { DownloadsScreenLayout(state = downloads) }

    @Test
    fun downloadsRunning() =
        shoot("on-this-phone-running") {
            DownloadsScreenLayout(
                state =
                    downloads.copy(
                        downloadProgress =
                            mapOf(
                                spring.id to
                                    DownloadProgress(
                                        status = DownloadManager.STATUS_RUNNING,
                                        percent = 40,
                                        downloadedBytes = 280 * MB,
                                        totalBytes = 700 * MB,
                                        speedBytesPerSecond = 6 * MB,
                                        etaSeconds = 70,
                                    ),
                                elephants.id to DownloadProgress(DownloadManager.STATUS_PENDING),
                            )
                    )
            )
        }

    @Test
    fun downloadsSelection() =
        shoot("on-this-phone-selection") {
            DownloadsScreenLayout(state = downloads.copy(selectedIds = setOf(sintel.id)))
        }

    @Test
    fun downloadsEmpty() =
        shoot("on-this-phone-empty") {
            DownloadsScreenLayout(state = DownloadsState(deviceStorages = storage))
        }

    @Test
    fun downloadsOffline() =
        shoot("on-this-phone-offline", offline = true) {
            DownloadsScreenLayout(state = downloads, hasConnection = false)
        }

    @Test
    @Config(qualifiers = TABLET)
    fun downloadsTablet() =
        shoot("on-this-phone-tablet") {
            DownloadsScreenLayout(
                state =
                    downloads.copy(
                        deviceStorages =
                            storage + DeviceStorageStats("/card", 128 * GB, 90 * GB, true)
                    )
            )
        }

    // endregion
    // region Sonarr and Radarr can't be read

    private fun pvrErrors(vararg failures: Pair<PvrSource, PvrFailure>) =
        failures.map { (source, failure) ->
            PvrFetchError(source, failure.message(listOf(source.label)).orEmpty(), failure)
        }

    private val bothBehindSignIn =
        pvrErrors(
            PvrSource.SONARR to PvrFailure.SIGN_IN_PAGE,
            PvrSource.RADARR to PvrFailure.SIGN_IN_PAGE,
        )

    @Test
    fun downloadsSignInPage() {
        shoot("on-this-phone-sign-in-page") {
            DownloadsScreenLayout(
                state = DownloadsState(deviceStorages = storage, pvrErrors = bothBehindSignIn),
                onRefresh = { retries++ },
            )
        }
        compose
            .onNodeWithText(
                "Sonarr and Radarr are behind a sign-in page, so Jollyfin can't read them."
            )
            .assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        assertEquals(1, retries)
    }

    private var retries = 0

    @Test
    fun downloadsTwoReasons() =
        shoot("on-this-phone-two-reasons") {
            DownloadsScreenLayout(
                state =
                    DownloadsState(
                        deviceStorages = storage,
                        pvrErrors =
                            pvrErrors(
                                PvrSource.SONARR to PvrFailure.SIGN_IN_PAGE,
                                PvrSource.RADARR to PvrFailure.UNREACHABLE,
                            ),
                    )
            )
        }

    @Test
    fun calendarSignInPage() =
        shoot("calendar-sign-in-page") {
            CalendarScreenLayout(state = CalendarState(serviceErrors = bothBehindSignIn))
        }

    @Test
    fun findSeerrSignInPage() =
        shoot("find-sign-in-page") {
            Find(
                SearchState(
                    query = "spring",
                    items = listOf(spring),
                    seerrError = PvrFailure.SIGN_IN_PAGE.message(listOf("Seerr")),
                )
            )
        }

    @Test
    fun testConnectionSignInPage() =
        shoot("test-connection-sign-in-page") {
            PvrServiceSection(
                nameRes = CoreR.string.integrations_sonarr,
                logoRes = CoreR.drawable.ic_sonarr,
                apiKeySettingsPath = "/settings/general",
                enabled = true,
                baseUrl = "https://sonarr.example.com",
                apiKey = "",
                storedApiKey = "",
                httpHeaders = "",
                basicAuthUsername = "",
                basicAuthPassword = "",
                testState =
                    PvrTestState.Error(PvrFailure.SIGN_IN_PAGE.message(listOf("Sonarr")).orEmpty()),
                onEnabledChanged = {},
                onBaseUrlChanged = {},
                onApiKeyChanged = {},
                onTestConnectionClick = {},
                onAdvancedSettingsChanged = { _, _, _ -> },
            )
        }

    // endregion

    private fun shoot(name: String, offline: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalOfflineMode provides offline) {
                JollyfinTheme(darkTheme = dark.value) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        content()
                    }
                }
            }
        }
        val directory = File("build/outputs/page-screenshots").apply { mkdirs() }
        listOf(true to "dark", false to "light").forEach { (isDark, suffix) ->
            dark.value = isDark
            compose.waitForIdle()
            val picture = compose.onRoot().captureToImage().asAndroidBitmap()
            File(directory, "$name-$suffix.png").outputStream().use {
                picture.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }

    private fun section(name: String, items: List<JollyfinItem>) =
        HomeItem.Section(
            HomeSection(
                UUID.nameUUIDFromBytes(name.toByteArray()),
                UiText.DynamicString(name),
                items,
            )
        )

    private fun film(name: String, minutes: Int, watched: Int = 0) =
        dummyMovie.copy(
            id = UUID.nameUUIDFromBytes(name.toByteArray()),
            name = name,
            runtimeTicks = minutes * MINUTE,
            playbackPositionTicks = watched * MINUTE,
            images = art(name),
        )

    private fun art(name: String): JollyfinImages {
        val uri = Uri.parse("drawing://${Uri.encode(name)}")
        return JollyfinImages(primary = uri, backdrop = uri, showPrimary = uri, showBackdrop = uri)
    }

    private fun downloaded(film: dev.pschmitt.jellyfin.models.JollyfinMovie, megabytes: Long) =
        film.copy(sources = localSource(film.name, megabytes))

    private fun localSource(name: String, megabytes: Long) =
        listOf(
            dummyMovie.sources
                .single()
                .copy(
                    id = name,
                    type = JollyfinSourceType.LOCAL,
                    path = "/internal/$name",
                    size = megabytes * MB,
                )
        )

    private fun waiting(megabytes: Long) =
        DownloadProgress(
            status = DownloadProgress.STATUS_AWAITING_NETWORK,
            totalBytes = megabytes * MB,
        )

    /** Hills and a sun in colors picked by name, so every title keeps its own picture. */
    private fun drawing(name: String): Bitmap {
        val bitmap = Bitmap.createBitmap(800, 480, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val palettes =
            listOf(
                intArrayOf(0xFF27506B.toInt(), 0xFF142B3C.toInt(), 0xFFF4C95D.toInt()),
                intArrayOf(0xFFC75F2B.toInt(), 0xFF4A1F14.toInt(), 0xFFFFE1B8.toInt()),
                intArrayOf(0xFFD98BA6.toInt(), 0xFF5B2E52.toInt(), 0xFFFFF0D8.toInt()),
                intArrayOf(0xFF8CC4E8.toInt(), 0xFF5E9A3C.toInt(), 0xFFFFFFFF.toInt()),
                intArrayOf(0xFF4B3F72.toInt(), 0xFF241B45.toInt(), 0xFFE8B04A.toInt()),
            )
        val palette = palettes[(name.hashCode() and Int.MAX_VALUE) % palettes.size]
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawColor(palette[0])
        paint.color = palette[2]
        canvas.drawCircle(580f, 150f, 80f, paint)
        paint.color = palette[1]
        val hills =
            Path().apply {
                moveTo(0f, 480f)
                lineTo(200f, 250f)
                lineTo(330f, 380f)
                lineTo(480f, 180f)
                lineTo(800f, 480f)
                close()
            }
        canvas.drawPath(hills, paint)
        return bitmap
    }

    private companion object {
        const val MINUTE = 600_000_000L
        const val MB = 1_000_000L
        const val GB = 1_000_000_000L
    }
}

private const val PHONE = "w390dp-h844dp-xhdpi"
private const val TABLET = "w800dp-h1280dp-xhdpi"
