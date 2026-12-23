package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data object DiscoverRoute

@Serializable
data object LibraryRoute

@Serializable
data object LiveTvRoute

@Serializable
data object SourcesRoute

@Serializable
data object SettingsRoute

@Serializable
data class MediaDetailRoute(
    val mediaId: String,
    val mediaType: String,
    val title: String,
    val posterUrl: String = "",
    val episodeId: String = ""
)

@Serializable
data object PlayerRoute

@Serializable
data class WebPortalRoute(
    val title: String,
    val url: String
)

@Serializable
data class MultiViewRoute(
    val initialChannelKey: String = ""
)

