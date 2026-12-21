package com.craftworks.music.ui.screens.tv.settings

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Tab
import androidx.tv.material3.TabRow
import androidx.tv.material3.Text
import com.craftworks.music.R
import com.craftworks.music.managers.MediaProviderManager
import com.craftworks.music.managers.settings.MediaProviderSettingsManager
import com.craftworks.music.ui.elements.dialogs.tv.provider.ModifyLrcLibProviderDialog
import com.craftworks.music.ui.elements.dialogs.tv.provider.TvCreateMediaProviderDialog
import com.craftworks.music.ui.elements.tv.TvLyricsProviderCard
import com.craftworks.music.ui.elements.tv.TvProviderCard
import kotlinx.coroutines.launch

@Composable
fun TvS_ProviderScreen() {
    val context = LocalContext.current.applicationContext
    val coroutineScope = rememberCoroutineScope()
    val settingsManager = MediaProviderSettingsManager(context)

    val providers by MediaProviderManager.allProviders.collectAsStateWithLifecycle()
    val lyricProviders by settingsManager.lyricProvidersFlow.collectAsStateWithLifecycle(emptyList())
    val lrclibUrl by settingsManager.lrcLibEndpointFlow.collectAsStateWithLifecycle("")

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        "Media",
        "Lyrics"
    )

    var showAddProviderDialog by remember { mutableStateOf(false) }
    var showLrcLibEditDialog by remember { mutableStateOf(false) }


    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 48.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        TabRow(
            modifier = Modifier.fillMaxWidth().focusGroup().focusRestorer(),
            selectedTabIndex = selectedTab
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onFocus = { selectedTab = index },
                    onClick = { selectedTab = index },
                ) {
                    Text(
                        text = title,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }
        }

        when (selectedTab) {
            0 -> LazyColumn(
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(providers, key = { it.id }) { provider ->
                    TvProviderCard(provider)
                }

                item {
                    ListItem(
                        selected = false,
                        onClick = {
                            showAddProviderDialog = true
                        },
                        leadingContent = {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                        },
                        headlineContent = {
                            Text(stringResource(R.string.action_add))
                        }
                    )
                }
            }

            1 -> LazyColumn(
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = lyricProviders,
                    key = { it.source }
                ) { provider ->
                    TvLyricsProviderCard(
                        provider = provider,
                        onCheckedChange = { checked ->
                            coroutineScope.launch {
                                settingsManager.setLyricProviders(
                                    lyricProviders.map { p ->
                                        if (p == provider) p.copy(enabled = checked) else p
                                    }
                                )
                            }
                        },
                        onMoveUp = {
                            val thisIndex = lyricProviders.indexOf(provider)
                            coroutineScope.launch {
                                settingsManager.setLyricProviders(lyricProviders.toMutableList().apply {
                                    add((thisIndex - 1 ).coerceAtLeast(0), removeAt(thisIndex))
                                })
                            }
                        },
                        onMoveDown = {
                            val thisIndex = lyricProviders.indexOf(provider)
                            coroutineScope.launch {
                                settingsManager.setLyricProviders(lyricProviders.toMutableList().apply {
                                    add((thisIndex + 1 ).coerceAtMost(lyricProviders.lastIndex), removeAt(thisIndex))
                                })
                            }
                        },
                        onEditClick = { showLrcLibEditDialog = true }
                    )
                }
                item {
                    val filterAi by settingsManager.filterAiSyncFlow.collectAsState(true)
                    SettingsSwitchItem(
                        title = stringResource(R.string.lyrics_filter_ai_sync),
                        icon = ImageVector.vectorResource(R.drawable.rounded_robot_2_24),
                        checked = filterAi,
                        onCheckedChange = {
                            coroutineScope.launch {
                                settingsManager.setFilterAiSync(it)
                            }
                        }
                    )
                }
            }
        }
    }

    if(showAddProviderDialog)
        TvCreateMediaProviderDialog(setShowDialog = { showAddProviderDialog = it })

    if(showLrcLibEditDialog)
        ModifyLrcLibProviderDialog(
            initialUrl = lrclibUrl,
            setShowDialog = { showLrcLibEditDialog = it }
        )
}