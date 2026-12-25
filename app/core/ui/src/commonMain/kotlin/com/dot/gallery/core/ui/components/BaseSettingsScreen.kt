/*
 * SPDX-FileCopyrightText: 2023-2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.core.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dot.gallery.core.PreferenceType
import com.dot.gallery.core.SettingsEntity
import com.dot.gallery.core.presentation.components.NavigationBackButton
import com.dot.gallery.ui.theme.isDarkTheme


/**
 * Shared settings-screen scaffold modeled directly on Android 16 / FlashMemory M3E:
 * collapsible [MediumFlexibleTopAppBar] with clean Monet tonal transition (no backdrop blur),
 * grouped preference cards on a tonal canvas, and initial focus for the first actionable row.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BaseSettingsScreen(
    title: String,
    settingsList: SnapshotStateList<SettingsEntity>,
    settingsBuilder: @Composable (SettingsEntity, Int, Modifier) -> Unit = { item, _, modifier ->
        SettingsItem(item = item, modifier = modifier)
    },
    topContent: @Composable (() -> Unit)? = null,
    bottomContent: @Composable (() -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
    searchRoute: String? = null,
    searchSink: ((String, List<String>) -> Unit)? = null,
    /** Overrides the app-navigation back action — for hosts outside the nav graph (the editors). */
    onBack: (() -> Unit)? = null,
    /** Top-bar actions, built from `GalleryPageTopBarAction`. */
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    if (searchRoute != null && searchSink != null) {
        val toggleTitles = settingsList
            .filter { !it.isHeader && it.title.isNotBlank() }
            .map { it.title }
        LaunchedEffect(searchRoute, toggleTitles) {
            searchSink(searchRoute, toggleTitles)
        }
    }
    val initialFocusRequester = remember { FocusRequester() }
    val firstActionableIndex = settingsList.indexOfFirst { item ->
        item.enabled && !item.isHeader && when (item.type) {
            PreferenceType.Seek -> item.onSeek != null
            PreferenceType.Switch -> item.onCheck != null || item.onClick != null
            else -> item.onClick != null || item.onLongClick != null
        }
    }
    RequestInitialSettingsFocus(
        focusRequester = initialFocusRequester,
        enabled = firstActionableIndex >= 0,
        prepareFocus = {
            if (firstActionableIndex >= 0) {
                listState.scrollToItem(firstActionableIndex + if (topContent != null) 1 else 0)
            }
        },
    )
    val dark = isDarkTheme()
    val colors = MaterialTheme.colorScheme
    val canvasColor = if (dark) colors.surface else colors.surfaceContainer
    val scrolledTopBarColor = if (dark) colors.surfaceContainer else colors.surfaceContainerHigh
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .semantics { paneTitle = title },
        containerColor = canvasColor,
        topBar = {
            MediumFlexibleTopAppBar(
                scrollBehavior = scrollBehavior,
                expandedHeight = 128.dp,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = canvasColor,
                    scrolledContainerColor = scrolledTopBarColor,
                    titleContentColor = colors.onSurface,
                    navigationIconContentColor = colors.onSurface,
                    actionIconContentColor = colors.onSurfaceVariant,
                ),
                navigationIcon = {
                    NavigationBackButton(
                        paddingModifier = Modifier.padding(start = 4.dp),
                        containerColor = Color.Transparent,
                        forcedAction = onBack,
                    )
                },
                title = {
                    Text(
                        text = title,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.4).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    actions?.invoke(this)
                },
            )
        }
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .settingsFocusGroup(),
            contentPadding = PaddingValues(
                start = padding.calculateStartPadding(LocalLayoutDirection.current),
                end = padding.calculateEndPadding(LocalLayoutDirection.current),
                top = 4.dp + padding.calculateTopPadding(),
                bottom = 24.dp + padding.calculateBottomPadding()
            ),
        ) {
            if (topContent != null) {
                item {
                    topContent()
                }
            }
            itemsIndexed(
                items = settingsList,
                key = { index, it -> "$index-${it.title}-${it.type}" }
            ) { index, item ->
                val itemModifier = if (index == firstActionableIndex) {
                    Modifier.focusRequester(initialFocusRequester)
                } else {
                    Modifier
                }
                settingsBuilder(item, index, itemModifier)
            }
            if (bottomContent != null) {
                item {
                    bottomContent()
                }
            }
        }
    }
}
