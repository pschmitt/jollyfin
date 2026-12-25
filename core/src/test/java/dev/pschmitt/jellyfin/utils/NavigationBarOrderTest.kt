package dev.pschmitt.jellyfin.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class NavigationBarOrderTest {
    @Test
    fun emptyPreferenceKeepsNaturalOrderAndHidesOptionalItems() {
        assertEquals(
            listOf("home", "downloads"),
            resolveNavigationBarOrder(
                natural = listOf("home", "downloads", "favorites"),
                persisted = emptyList(),
                hidden = setOf("favorites"),
            ),
        )
    }

    @Test
    fun persistedOrderDropsMissingItemsAndAppendsNewItems() {
        assertEquals(
            listOf("downloads", "home", "calendar"),
            resolveNavigationBarOrder(
                natural = listOf("home", "downloads", "calendar"),
                persisted = listOf("downloads", "removed", "home"),
                hidden = emptySet(),
            ),
        )
    }

    @Test
    fun webUiTabsAreHiddenUntilOptedIn() {
        val natural = listOf("home", "webui:sonarr", "webui:radarr")
        assertEquals(
            setOf("webui:sonarr", "webui:radarr"),
            effectiveNavigationBarHidden(natural, hidden = emptyList(), optedIn = emptyList()),
        )
        assertEquals(
            setOf("webui:radarr"),
            effectiveNavigationBarHidden(
                natural,
                hidden = emptyList(),
                optedIn = listOf("webui:sonarr"),
            ),
        )
        assertEquals(
            setOf("favorites", "webui:radarr"),
            effectiveNavigationBarHidden(
                natural,
                hidden = listOf("favorites"),
                optedIn = listOf("webui:sonarr"),
            ),
        )
    }

    @Test
    fun browseTabsAreHiddenUnlessChosenOrArranged() {
        val natural = listOf("home", "find", "media", "library:1", "downloads", "calendar")
        assertEquals(
            setOf("media", "library:1", "calendar"),
            effectiveNavigationBarHidden(natural, hidden = emptyList(), optedIn = emptyList()),
        )
        assertEquals(
            setOf("library:1"),
            effectiveNavigationBarHidden(
                natural,
                hidden = emptyList(),
                optedIn = listOf("media"),
                arranged = listOf("home", "downloads", "calendar"),
            ),
        )
    }

    @Test
    fun arrangingDoesNotBringBackWhatTheUserHid() {
        assertEquals(
            setOf("media", "webui:sonarr"),
            effectiveNavigationBarHidden(
                natural = listOf("home", "media", "webui:sonarr"),
                hidden = listOf("media"),
                optedIn = emptyList(),
                arranged = listOf("media", "webui:sonarr", "home"),
            ),
        )
    }
}
