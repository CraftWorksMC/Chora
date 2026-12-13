package com.craftworks.music.player

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.ui.util.fastFilter
import androidx.core.content.ContextCompat
import androidx.core.math.MathUtils.clamp
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Rating
import androidx.media3.common.StarRating
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.ExperimentalApi
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.craftworks.music.MainActivity
import com.craftworks.music.R
import com.craftworks.music.data.model.AlbumArtistListSort
import com.craftworks.music.data.model.AlbumListSort
import com.craftworks.music.data.model.LibraryType
import com.craftworks.music.data.model.MediaQuery
import com.craftworks.music.data.model.PlaylistListSort
import com.craftworks.music.data.model.ProviderFeature
import com.craftworks.music.data.model.Screen
import com.craftworks.music.data.model.ScrobbleEvent
import com.craftworks.music.data.model.SongListSort
import com.craftworks.music.data.model.SortOrder
import com.craftworks.music.data.model.favorite
import com.craftworks.music.data.model.id
import com.craftworks.music.data.model.setFavorite
import com.craftworks.music.data.model.setRating
import com.craftworks.music.data.repository.AlbumRepository
import com.craftworks.music.data.repository.ArtistRepository
import com.craftworks.music.data.repository.LyricsRepository
import com.craftworks.music.data.repository.PlaylistRepository
import com.craftworks.music.data.repository.RadioRepository
import com.craftworks.music.data.repository.SongRepository
import com.craftworks.music.data.repository.StarredRepository
import com.craftworks.music.managers.DataRefreshManager
import com.craftworks.music.managers.MediaProviderManager
import com.craftworks.music.managers.TranscodeManager
import com.craftworks.music.managers.settings.AppearanceSettingsManager
import com.craftworks.music.managers.settings.LocalDataSettingsManager
import com.craftworks.music.managers.settings.PlaybackSettingsManager
import com.craftworks.music.player.FavoriteCommands.ACTION_FAVORITE
import com.craftworks.music.player.FavoriteCommands.ACTION_UNFAVORITE
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.inject.Inject
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import kotlin.math.pow
import kotlin.time.Duration.Companion.seconds

/*
    Thanks to Yurowitz on StackOverflow for this! Used it as a template.
    https://stackoverflow.com/questions/76838126/can-i-define-a-medialibraryservice-without-an-app
*/

@UnstableApi
@AndroidEntryPoint
class ChoraMediaLibraryService : MediaLibraryService() {
    //region Vars
    lateinit var player: Player
    private var screenOffReceiver: BroadcastReceiver? = null
    var session: MediaLibrarySession? = null

    private var scrobbleJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var _sleepTimerRemainingTime = MutableStateFlow(0)
    val sleepTimerRemainingTime: StateFlow<Int> = _sleepTimerRemainingTime.asStateFlow()

    @Inject lateinit var appearanceSettingsManager: AppearanceSettingsManager
    @Inject lateinit var playbackSettingsManager: PlaybackSettingsManager
    @Inject lateinit var transcodeManager: TranscodeManager

    @Inject lateinit var albumRepository: AlbumRepository
    @Inject lateinit var artistRepository: ArtistRepository
    @Inject lateinit var songRepository: SongRepository
    @Inject lateinit var radioRepository: RadioRepository
    @Inject lateinit var playlistRepository: PlaylistRepository
    @Inject lateinit var lyricsRepository: LyricsRepository
    @Inject lateinit var starredRepository: StarredRepository

    companion object {
        private var instance: ChoraMediaLibraryService? = null

        fun getInstance(): ChoraMediaLibraryService? {
            return instance
        }
    }

    private val rootItem = MediaItem.Builder()
        .setMediaId("nodeROOT")
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .build()
        )
        .build()

    private val homeItem = MediaItem.Builder()
        .setMediaId("nodeHOME")
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS)
                .setTitle("Home")
                .setExtras(Bundle().apply {
                    putInt(
                        MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE,
                        MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM
                    )
                })
                .build()
        )
        .build()

    private val albumsItem = MediaItem.Builder()
        .setMediaId("nodeALBUMS")
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS)
                .setTitle("Albums")
                .build()
        )
        .build()

    private val artistsItem = MediaItem.Builder()
        .setMediaId("nodeARTISTS")
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS)
                .setTitle("Artists")
                .build()
        )
        .build()

    private val radiosItem = MediaItem.Builder()
        .setMediaId("nodeRADIOS")
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS)
                .setTitle("Radios")
                .build()
        )
        .build()

    private val playlistsItem = MediaItem.Builder()
        .setMediaId("nodePLAYLISTS")
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS)
                .setTitle("Playlists")
                .build()
        )
        .build()

    private var rootHierarchy = mutableListOf<MediaItem>()

    private val serviceMainScope = CoroutineScope(Dispatchers.Main)
    private val serviceIOScope = CoroutineScope(Dispatchers.IO)

    var aHomeScreenItems = mutableListOf<MediaItem>()
    var aAlbumScreenItems = mutableListOf<MediaItem>()
    var aArtistsScreenItems = mutableListOf<MediaItem>()
    var aRadioScreenItems = mutableListOf<MediaItem>()
    var aPlaylistScreenItems = mutableListOf<MediaItem>()
    var aSearchResults = mutableListOf<MediaItem>()

    var aFolderSongs = mutableListOf<MediaItem>()
    //endregion

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()

        instance = this

        Log.d("AA", "onCreate Android Auto")

        if (session == null)
            initializePlayer()
        else
            Log.d("AA", "MediaSession already initialized, not recreating")
    }

    @OptIn(ExperimentalApi::class)
    fun initializePlayer() {
        serviceIOScope.launch {
            appearanceSettingsManager.bottomNavItemsFlow.collect { items ->
                val routeToItem = mapOf(
                    Screen.Home to homeItem,
                    Screen.Albums to albumsItem,
                    Screen.Artists to artistsItem,
                    Screen.Radios to radiosItem,
                    Screen.Playlists to playlistsItem
                )

                rootHierarchy = items
                    .filter { it.enabled }
                    .mapNotNull { routeToItem[it.screenRoute] }
                    .toMutableList()

                session?.notifyChildrenChanged("nodeROOT", 0, null)
            }
        }

        val trustAllCerts = arrayOf<TrustManager>(
            object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
            }
        )

        val sslContext = SSLContext.getInstance("SSL").apply {
            init(null, trustAllCerts, SecureRandom())
        }

        val okHttpDataSourceFactory = OkHttpDataSource.Factory(
            OkHttpClient.Builder()
                .sslSocketFactory(sslContext.socketFactory, trustAllCerts[0] as X509TrustManager)
                .hostnameVerifier(HostnameVerifier { _, _ -> true })
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
        )

        val resolvingDataSourceFactory = ResolvingDataSource.Factory(
            DefaultDataSource.Factory(this@ChoraMediaLibraryService, okHttpDataSourceFactory),
            object : ResolvingDataSource.Resolver {
                override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
                    val uri = dataSpec.uri
                    val scheme = dataSpec.uri.scheme

                    if (scheme != "media")
                        return dataSpec

                    val providerId = uri.authority ?: throw Exception("No provider for MediaItem")
                    val songId = uri.lastPathSegment ?: throw Exception("No ID for MediaItem")

                    val provider = MediaProviderManager.getProvider(providerId)
                    var actualStreamUrl = provider?.getStreamUrl(songId, false)
                        ?: throw Exception("Can't get streamUrl for mediaitem $songId")

                    val bitrate = runBlocking { transcodeManager.currentBitrateFlow.first() }
                    if (bitrate != "No Transcoding") {
                        val format = runBlocking { transcodeManager.currentFormatFlow.first() }
                        actualStreamUrl = provider.getStreamUrl(songId, true, bitrate.toInt(), format)
                    }

                    return dataSpec.withUri(actualStreamUrl.toUri())
                }
            }
        )

        player = ExoPlayer.Builder(this)
            .setSeekParameters(SeekParameters.EXACT)
            .setMediaSourceFactory(DefaultMediaSourceFactory(resolvingDataSourceFactory))
            .setWakeMode(
                if (MediaProviderManager.currentProvider.value?.featureFlags?.contains(
                        ProviderFeature.OFFLINE_PLAYBACK
                    ) ?: false)
                    C.WAKE_MODE_NETWORK
                else
                    C.WAKE_MODE_LOCAL
            )
            .setHandleAudioBecomingNoisy(true)
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .experimentalSetDynamicSchedulingEnabled(false) // Temporary fix for lyrics. refer to https://github.com/androidx/media/issues/3286
            .build()

        val audioOffloadPreferences =
            TrackSelectionParameters.AudioOffloadPreferences.Builder()
                .setAudioOffloadMode(TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED).build()
        player.trackSelectionParameters =
            player.trackSelectionParameters
                .buildUpon()
                .setAudioOffloadPreferences(audioOffloadPreferences)
                .build()

        player.repeatMode = Player.REPEAT_MODE_OFF
        player.shuffleModeEnabled = false

        if (ScreenOffPolicy.pausesOnScreenOff(resources.configuration.uiMode)) {
            // pause() unconditionally: while buffering, isPlaying is false but playback is about to start
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = player.pause()
            }
            ContextCompat.registerReceiver(
                this, receiver, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            screenOffReceiver = receiver
        }

        var playerScrobbled = false

        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // Apply ReplayGain
                player.volume = clamp(
                    (10f.pow(((mediaItem?.mediaMetadata?.extras?.getFloat("replayGain") ?: 0f) / 20f))),
                    0f,
                    1f
                )
                Log.d("REPLAY GAIN", "Setting ReplayGain to ${player.volume}")

                playerScrobbled = false

                super.onMediaItemTransition(mediaItem, reason)

                serviceIOScope.launch {
                    lyricsRepository.getLyrics(mediaItem?.mediaMetadata)
                    val mediaId = mediaItem?.mediaMetadata?.id ?: return@launch
                    songRepository.scrobbleSong(mediaId, 0, 1f, ScrobbleEvent.START, false)
                }

                updateFavoriteButtonForCurrentTrack()

                /*
                serviceMainScope.launch {
                    playbackSettingsManager.autoPlayFlow.collect {
                        if (it && player.currentMediaItemIndex == player.mediaItemCount - 1)
                            player.addMediaItems(songRepository.getSimilarSongs(mediaItem?.mediaMetadata?.extras?.getString("navidromeID")!!, 1))
                    }
                }
                */
            }

            override fun onPlayerError(error: PlaybackException) {
                error.printStackTrace()
                Log.e("PLAYER", error.stackTraceToString())

                Toast.makeText(
                    this@ChoraMediaLibraryService,
                    PlaybackException.getErrorCodeName(error.errorCode),
                    Toast.LENGTH_SHORT
                ).show()
            }

//            override fun onPositionDiscontinuity(
//                oldPosition: Player.PositionInfo,
//                newPosition: Player.PositionInfo,
//                reason: Int
//            ) {
//                if (reason == Player.DISCONTINUITY_REASON_SEEK) {
//                    seekPosMs = newPosition.positionMs
//                }
//                super.onPositionDiscontinuity(oldPosition, newPosition, reason)
//            }
        })

        val mainActivityIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            mainActivityIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        session = MediaLibrarySession.Builder(this, player, LibrarySessionCallback())
            .setId("AutoSession")
            .setSessionActivity(sessionActivityPendingIntent)
            .setMediaButtonPreferences(listOf(buildLikeButton(isLiked = false)))
            .build()

        scrobbleJob = serviceMainScope.launch {
            while (isActive) {
                val duration = player.duration
                val mediaItem = player.currentMediaItem

                if (duration > 0 && !playerScrobbled) {
                    val currentPosition = player.currentPosition
                    val progress = (currentPosition * 100 / duration).toInt()
                    val scrobblePercentage = playbackSettingsManager.scrobblePercentFlow.first() * 10

                    if (progress >= scrobblePercentage) {
                        playerScrobbled = true
                        if (mediaItem?.mediaMetadata?.mediaType != MediaMetadata.MEDIA_TYPE_RADIO_STATION) {
                            serviceIOScope.launch {
                                songRepository.scrobbleSong(mediaItem?.mediaMetadata?.id ?: "", currentPosition.toInt(), 1f,
                                    ScrobbleEvent.START , true)
                            }
                        }
                    }
                }
                delay(1000)
            }
        }

        serviceMainScope.launch {
            launch {
                transcodeManager.transcodingConfigChangesFlow
                    .distinctUntilChanged()
                    .collect {
                        if (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING) {
                            if (player.currentTimeline.isEmpty.not()) {
                                updateTranscodingDuringPlayback()
                            }
                        }
                    }
            }

            launch {
                playbackSettingsManager.audioOffloadEnabled
                    .distinctUntilChanged()
                    .collect { enabled ->
                        updateAudioOffload(enabled)
                        Log.d("PLAYER", "Audio offload updated to: $enabled")
                    }
            }

            launch {
                DataRefreshManager.favoriteChanges.collect { (id, isFavorite) ->
                    updateFavorite(id, isFavorite)
                }
            }

            launch {
                DataRefreshManager.ratingChanges.collect { (id, rating) ->
                    for (i in 0 until player.mediaItemCount) {
                        val item = player.getMediaItemAt(i)
                        if (item.mediaMetadata.id == id) {
                            player.replaceMediaItem(i, item.setRating(rating))
                        }
                    }
                }
            }
        }

        Log.d("AA", "Initialized MediaLibraryService.")
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return session
    }

    private inner class LibrarySessionCallback : MediaLibrarySession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                .buildUpon()
                .add(FavoriteCommands.favorite)
                .add(FavoriteCommands.unfavorite)
                .build()
            return MediaSession.ConnectionResult.accept(
                sessionCommands,
                MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS
            )
        }

        override fun onPostConnect(session: MediaSession, controller: MediaSession.ControllerInfo) {
            serviceIOScope.launch {
                println("ONPOSTCONNTECT MUSIC SERVICE!")

                if (session.isAutoCompanionController(controller))
                    getHomeScreenItems()

                this@ChoraMediaLibraryService.session?.notifyChildrenChanged(
                    "nodeHOME",
                    aHomeScreenItems.size,
                    null
                )
            }
            super.onPostConnect(session, controller)
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long
        ): ListenableFuture<MediaItemsWithStartPosition> {
            if (mediaItems.size == 1) {
                val requestedId = mediaItems[0].mediaId

                for (list in listOf(aFolderSongs, aHomeScreenItems, aSearchResults)) {
                    val index = list.indexOfFirst { it.mediaId == requestedId }
                    if (index >= 0) {
                        return Futures.immediateFuture(
                            MediaItemsWithStartPosition(list.toList(), index, C.TIME_UNSET)
                        )
                    }
                }
            }
            return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>
        ): ListenableFuture<List<MediaItem>> {
            // Android Auto uses the legacy MediaController, so we need to do some very weird hacks to make it work nicely.

            // If only one item is requested, check if it belongs to a folder we've already loaded
            if (mediaItems.size == 1) {
                val requestedId = mediaItems[0].mediaId

                val cachedItem = aHomeScreenItems.find { it.mediaId == requestedId }
                    ?: aPlaylistScreenItems.find { it.mediaId == requestedId }
                    ?: aRadioScreenItems.find { it.mediaId == requestedId }
                    ?: aAlbumScreenItems.find { it.mediaId == requestedId }
                    ?: aArtistsScreenItems.find { it.mediaId == requestedId }

                if (cachedItem != null) {
                    return Futures.immediateFuture(listOf(cachedItem))
                }
            }

            return Futures.immediateFuture(mediaItems)
        }

        override fun onSetRating(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            rating: Rating
        ): ListenableFuture<SessionResult> {
            val currentItem = player.currentMediaItem
                ?: return Futures.immediateFuture(SessionResult(SessionError.ERROR_INVALID_STATE))

            val id = currentItem.mediaMetadata.id ?: ""
            val newRating = (rating as StarRating).starRating.toInt()

            runBlocking {
                songRepository.setSongRating(id, newRating)
            }

            return super.onSetRating(session, controller, rating)
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            val currentMediaItem = session.player.currentMediaItem
            val currentMediaId = currentMediaItem?.mediaMetadata?.id
                ?: return Futures.immediateFuture(SessionResult(SessionError.ERROR_INVALID_STATE))

            when (customCommand.customAction) {
                ACTION_FAVORITE -> {
                    serviceIOScope.launch {
                        starredRepository.starItem(listOf(currentMediaId), LibraryType.SONG)
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_UNFAVORITE -> {
                    serviceIOScope.launch {
                        starredRepository.unStarItem(listOf(currentMediaId), LibraryType.SONG)
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            }

            return super.onCustomCommand(session, controller, customCommand, args)
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            return Futures.immediateFuture(LibraryResult.ofItem(rootItem, params))
        }

        @OptIn(UnstableApi::class)
        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            return Futures.immediateFuture(
                try {
                    LibraryResult.ofItemList(
                        when (parentId) {
                            "nodeROOT" -> rootHierarchy
                            "nodeHOME" -> getHomeScreenItems()
                            "nodeALBUMS" -> getAlbumScreenItems()
                            "nodeARTISTS" -> getArtistScreenItems()
                            "nodeRADIOS" -> getRadioItems()
                            "nodePLAYLISTS" -> getPlaylistItems()
                            else -> {
                                val mediaItem = aHomeScreenItems.find { it.mediaId == parentId }
                                        ?: aPlaylistScreenItems.find { it.mediaId == parentId }
                                        ?: aAlbumScreenItems.find { it.mediaId == parentId }
                                        ?: aArtistsScreenItems.find { it.mediaId == parentId }
                                        ?: aSearchResults.find { it.mediaId == parentId }
                                getFolderItems(
                                    parentId,
                                    mediaItem?.mediaMetadata?.mediaType
                                        ?: MediaMetadata.MEDIA_TYPE_ALBUM
                                )
                            }
                        }, params)
                } catch (_: Exception) {
                    LibraryResult.ofError(SessionError.ERROR_UNKNOWN)
                }
            )
        }


        @OptIn(UnstableApi::class)
        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val mediaItem = aHomeScreenItems.find { it.mediaId == mediaId }
                ?: aFolderSongs.find { it.mediaId == mediaId }
                ?: aPlaylistScreenItems.find { it.mediaId == mediaId }
                ?: aRadioScreenItems.find { it.mediaId == mediaId }
                ?: aSearchResults.find { it.mediaId == mediaId }
                ?: return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_BAD_VALUE))

            return Futures.immediateFuture(
                LibraryResult.ofItem(
                    mediaItem,
                    LibraryParams.Builder().build()
                )
            )
        }

        override fun onSubscribe(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> {
            session.notifyChildrenChanged(
                parentId,
                when (parentId) {
                    "nodeROOT" -> 2
                    "nodeHOME" -> aHomeScreenItems.size
                    "nodeALBUMS" -> aAlbumScreenItems.size
                    "nodeARTISTS" -> aArtistsScreenItems.size
                    "nodeRADIOS" -> aRadioScreenItems.size
                    "nodePLAYLISTS" -> aPlaylistScreenItems.size
                    else -> 0
                },
                params
            )

            return Futures.immediateFuture(LibraryResult.ofVoid())
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isToStream: Boolean
        ): ListenableFuture<MediaItemsWithStartPosition> {
            val settable = SettableFuture.create<MediaItemsWithStartPosition>()
            serviceMainScope.launch {
                try {
                    val playbackResumptionList = withTimeout(2.seconds) {
                        LocalDataSettingsManager(applicationContext)
                            .playbackResumptionPlaylistWithStartPosition
                            .first()
                    }
                    withContext(Dispatchers.Main) {
                        player.setMediaItems(playbackResumptionList.mediaItems)
                        player.prepare()
                        player.playWhenReady = true
                        player.seekTo(playbackResumptionList.startIndex, playbackResumptionList.startPositionMs)
                    }
                    settable.set(playbackResumptionList)
                } catch (e: Exception) {
                    Log.e("RESUMPTION", "Failed/timed out getting resumption state", e)
                    settable.setException(e)
                }
            }
            return settable
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            return Futures.immediateFuture(
                LibraryResult.ofItemList(
                    runBlocking {
                        songRepository.getSongs(MediaQuery.SongListQuery(sortBy = SongListSort.NAME, sortOrder = SortOrder.ASC, searchTerm = query, startIndex = 0)).toMutableList()
                    },
                    LibraryParams.Builder().build()
                )
            )
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> {
            println("onSearch!!!")

            val results = runBlocking {
                songRepository.getSongs(MediaQuery.SongListQuery(sortBy = SongListSort.NAME, sortOrder = SortOrder.ASC, searchTerm = query, startIndex = 0)) +
                        albumRepository.getAlbums(MediaQuery.AlbumListQuery(sortBy = AlbumListSort.NAME, sortOrder = SortOrder.ASC, searchTerm = query, startIndex = 0)) +
                        radioRepository.getRadios().fastFilter {
                            it.name.contains(query)
                        }.map { it.toMediaItem() } +
                        playlistRepository.getPlaylists(MediaQuery.PlaylistListQuery(sortBy = PlaylistListSort.NAME, sortOrder = SortOrder.ASC, searchTerm = query, startIndex = 0)).fastFilter {
                            it.mediaMetadata.title?.contains(
                                query
                            ) == true
                        }
            }
            aSearchResults.clear()
            aSearchResults.addAll(results)

            session.notifySearchResultChanged(
                browser,
                query,
                results.size,
                LibraryParams.Builder().build()
            )

            return Futures.immediateFuture(LibraryResult.ofVoid())
        }
    }

    fun setSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel() // Cancel any previously running timer

        if (minutes <= 0) {
            Log.d("SLEEPTIMER", "Sleep timer cancelled.")
            _sleepTimerRemainingTime.value = 0
            return
        }

        Log.d("SLEEPTIMER", "Sleep timer set for $minutes minutes.")

        sleepTimerJob = serviceMainScope.launch {
            var timeRemaining = minutes
            _sleepTimerRemainingTime.value = timeRemaining

            while (timeRemaining > 0) {
                delay(60 * 1000L)
                timeRemaining--
                _sleepTimerRemainingTime.value = timeRemaining
            }

            if (::player.isInitialized && player.isPlaying) {
                player.stop()
                Log.d("SLEEPTIMER", "Timer finished. Playback stopped.")
            }
        }
    }

    private fun updateTranscodingDuringPlayback() {
        val currentWindowIndex = player.currentMediaItemIndex
        val currentPlaybackPosition = player.currentPosition
        val wasPlaying = player.isPlaying

        val currentQueue = mutableListOf<MediaItem>()
        for (i in 0 until player.mediaItemCount) {
            currentQueue.add(player.getMediaItemAt(i))
        }

        player.setMediaItems(currentQueue, currentWindowIndex, currentPlaybackPosition)

        player.prepare()

        if (wasPlaying) {
            player.play()
        }
    }

    private fun updateAudioOffload(enabled: Boolean) {
        val audioOffloadPreferences = TrackSelectionParameters.AudioOffloadPreferences.Builder()
            .setAudioOffloadMode(
                if (enabled)
                    TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
                else
                    TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
            )
            .build()

        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setAudioOffloadPreferences(audioOffloadPreferences)
            .build()
    }

    override fun onDestroy() {
        screenOffReceiver?.let { unregisterReceiver(it) }
        screenOffReceiver = null
        saveState()
        session?.release()
        scrobbleJob?.cancel()
        sleepTimerJob?.cancel()
        instance = null
        super.onDestroy()
    }

    fun saveState() {
        runBlocking {
            Log.d(
                "AA",
                "Saving state! Playlist: ${List(player.mediaItemCount) { i -> player.getMediaItemAt(i) }.map { it.mediaMetadata.title }}, current index: ${player.currentMediaItemIndex}, current position: ${player.currentPosition}"
            )

            LocalDataSettingsManager(applicationContext).setPlaybackResumption(
                List(player.mediaItemCount) { i ->
                    player.getMediaItemAt(i)
                },
                player.currentMediaItemIndex,
                player.currentPosition
            )
        }
    }

    //region getChildren
    private fun getHomeScreenItems(): MutableList<MediaItem> {
        println("GETTING ANDROID AUTO SCREEN ITEMS")
        runBlocking {
            if (aHomeScreenItems.isEmpty()) {
                val randomSongs = async {
                    songRepository.getSongs(MediaQuery.SongListQuery(sortBy = SongListSort.RANDOM, sortOrder = SortOrder.ASC, startIndex = 0, limit = 6))
                }.await()
                val newSongs = async {
                    songRepository.getSongs(MediaQuery.SongListQuery(sortBy = SongListSort.RECENTLY_ADDED, sortOrder = SortOrder.DESC, startIndex = 0, limit = 6))
                }.await()

                randomSongs.forEach { song ->
                    aHomeScreenItems.add(
                        song.apply {
                            this.mediaMetadata.extras?.putString(
                                MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE,
                                this@ChoraMediaLibraryService.getString(R.string.home_explore_library)
                            )
                            this.mediaMetadata.extras?.putInt(
                                MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE,
                                MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM
                            )
                        }
                    )
                }
                newSongs.forEach { song ->
                    aHomeScreenItems.add(
                        song.apply {
                            this.mediaMetadata.extras?.putString(
                                MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE,
                                this@ChoraMediaLibraryService.getString(R.string.home_recently_added)
                            )
                            this.mediaMetadata.extras?.putInt(
                                MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE,
                                MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM
                            )
                        }
                    )
                }
            }
        }
        return aHomeScreenItems
    }

    private fun getAlbumScreenItems() : MutableList<MediaItem> {
        println("GETTING ANDROID AUTO ALBUM SCREEN ITEMS")
        runBlocking {
            if (aAlbumScreenItems.isEmpty()) {
                while (true) {
                    val albums = async { albumRepository.getAlbums(MediaQuery.AlbumListQuery(sortBy = AlbumListSort.NAME, sortOrder = SortOrder.ASC, limit = 250, startIndex = aAlbumScreenItems.size)) }.await()
                    aAlbumScreenItems.addAll(albums)
                    if (albums.isEmpty()) {
                        break
                    }
                }
            }
        }
        return aAlbumScreenItems
    }

    private fun getArtistScreenItems() : MutableList<MediaItem> {
        println("GETTING ANDROID AUTO ARTIST SCREEN ITEMS")
        runBlocking {
            if (aArtistsScreenItems.isEmpty()) {
                val albums = async { artistRepository.getArtists(MediaQuery.AlbumArtistListQuery(sortBy = AlbumArtistListSort.NAME, sortOrder = SortOrder.ASC, startIndex = aArtistsScreenItems.size)) }.await()

                albums.forEach {
                    aArtistsScreenItems.add(it.toMediaItem())
                }
            }
        }
        return aArtistsScreenItems
    }

    private fun getRadioItems(): MutableList<MediaItem> {
        runBlocking {
            if (aRadioScreenItems.isEmpty()) {
                aRadioScreenItems.addAll(
                    radioRepository.getRadios().map { radio ->
                        Log.d("MediaItemTransition", radio.toString())
                        radio.toMediaItem()
                    }
                )
                Log.d("MediaItemTransition", "aRadioScreenItems: ${aRadioScreenItems.map { it.mediaMetadata }}")
            }
        }
        return aRadioScreenItems
    }

    private fun getPlaylistItems(): MutableList<MediaItem> {
        runBlocking {
            if (aPlaylistScreenItems.isEmpty()) {
                aPlaylistScreenItems.addAll(playlistRepository.getPlaylists(MediaQuery.PlaylistListQuery(sortBy = PlaylistListSort.NAME, sortOrder = SortOrder.ASC, startIndex = aPlaylistScreenItems.size)))
            }
        }
        return aPlaylistScreenItems
    }

    private fun getFolderItems(parentId: String, type: Int): MutableList<MediaItem> {
        runBlocking {
            aFolderSongs.clear()
            when (type) {
                MediaMetadata.MEDIA_TYPE_ALBUM -> {
                    val albumSongs = async { albumRepository.getAlbum(parentId) }.await()
                    aFolderSongs.addAll(
                        albumSongs?.subList(1, albumSongs.size) ?: emptyList()
                    )
                }

                MediaMetadata.MEDIA_TYPE_PLAYLIST -> {
                    aFolderSongs.addAll(
                        playlistRepository.getPlaylistSongs(parentId)
                    )
                }

                MediaMetadata.MEDIA_TYPE_ARTIST -> {
                    aFolderSongs.addAll(
                        artistRepository.getArtistAlbums(parentId)
                    )
                }

                else -> aFolderSongs.clear()
            }
        }

        return aFolderSongs
    }
    //endregion

    //region custom buttons
    private fun updateFavorite(id: String, isFavorite: Boolean) {
        listOf(
            aHomeScreenItems,
            aFolderSongs,
            aSearchResults
        ).forEach { list ->
            for (i in list.indices) {
                if (list[i].mediaMetadata.id == id) list[i] = list[i].setFavorite(isFavorite)
            }
        }

        for (i in 0 until player.mediaItemCount) {
            val item = player.getMediaItemAt(i)
            if (item.mediaMetadata.id == id) {
                player.replaceMediaItem(i, item.setFavorite(isFavorite))
            }
        }

        updateFavoriteButtonForCurrentTrack()
    }

    private fun buildLikeButton(isLiked: Boolean): CommandButton {
        return if (isLiked) {
            CommandButton.Builder(CommandButton.ICON_HEART_FILLED)
                .setDisplayName(getString(R.string.action_remove_from_favorites))
                .setSessionCommand(FavoriteCommands.unfavorite)
                .build()
        } else {
            CommandButton.Builder(CommandButton.ICON_HEART_UNFILLED)
                .setDisplayName(getString(R.string.action_add_to_favorites))
                .setSessionCommand(FavoriteCommands.favorite)
                .build()
        }
    }

    private fun updateFavoriteButtonForCurrentTrack() {
        if (session == null) return

        val isLiked = player.currentMediaItem?.mediaMetadata?.favorite == true
        session?.setMediaButtonPreferences(
            listOf(buildLikeButton(isLiked = isLiked))
        )
    }

    //endregion
}