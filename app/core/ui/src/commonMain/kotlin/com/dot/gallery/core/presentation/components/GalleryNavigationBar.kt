/*
 * SPDX-FileCopyrightText: 2023-2026 IacobIacob01
 * SPDX-License-Identifier: Apache-2.0
 */

package com.dot.gallery.core.presentation.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.dot.gallery.core.presentation.util.LocalHazeState
import com.dot.gallery.core.presentation.util.NavigationItem
import com.dot.gallery.core.presentation.util.hazeEffectScaled
import com.dot.gallery.core.presentation.util.sharedSearchBounds
import com.dot.gallery.core.ui.settings.rememberPreference
import com.dot.gallery.core.ui.util.supportsBlur
import com.dot.gallery.domain.settings.SettingsKeys
import com.dot.gallery.ui.theme.ComponentSize
import com.dot.gallery.ui.theme.GalleryChrome
import com.dot.gallery.ui.theme.Spacing
import dev.chrisbanes.haze.blur.LocalHazeBlurStyle
import com.dot.gallery.core.ui.generated.resources.Res
import com.dot.gallery.core.ui.generated.resources.search_media
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

const val GalleryNavigationDockTag = "Gallery.NavigationDock"
const val GalleryNavigationSearchTag = "Gallery.NavigationSearch"
private const val GalleryNavigationItemTagPrefix = "Gallery.NavigationItem."

fun galleryNavigationItemTag(route: String): String = GalleryNavigationItemTagPrefix + route

/** Spring shared by the dock and rail indicators so both feel identical while switching tabs. */
internal val GalleryIndicatorSpring = spring<Float>(
    dampingRatio = 0.72f,
    stiffness = Spring.StiffnessMediumLow,
)

/** Blurred floating surface shared by the dock, its search action and the wide-window rail. */
@Composable
fun galleryFloatingSurface(shape: Shape = CircleShape): Modifier {
    val allowBlur by rememberPreference(SettingsKeys.allowBlur.withDefault(supportsBlur))
    // High-contrast Monet frosted surface aligned with Material 3 Expressive floating toolbars.
    val backgroundModifier = if (allowBlur) {
        Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f))
    } else {
        Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)
    }
    return Modifier
        .shadow(elevation = 4.dp, shape = shape, clip = false)
        .clip(shape)
        .then(backgroundModifier)
        .hazeEffectScaled(
            state = LocalHazeState.current,
            style = LocalHazeBlurStyle.current,
        )
}

/**
 * Google Photos & Material 3 Expressive floating toolbar dock with labeled capsule tabs and a
 * detached vibrant circular search button.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun GalleryNavigationBarContent(
    modifier: Modifier = Modifier,
    selectedRoute: String?,
    navigationItems: List<NavigationItem>,
    onClick: (route: String) -> Unit,
    onSearchClick: (() -> Unit)? = null,
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val surfaceModifier = galleryFloatingSurface()
    val selectedIndex = navigationItems.indexOfFirst { it.route == selectedRoute }
    val target = selectedIndex.coerceAtLeast(0).toFloat()
    val position by animateFloatAsState(target, GalleryIndicatorSpring, label = "dockIndicator")
    val indicatorAlpha by animateFloatAsState(
        if (selectedIndex >= 0) 1f else 0f,
        label = "dockIndicatorAlpha",
    )
    val indicatorColor = MaterialTheme.colorScheme.secondaryContainer
    val itemPadding = 7.dp
    Box(
        modifier = modifier
            .padding(horizontal = Spacing.ScreenHorizontal, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .wrapContentWidth()
                .widthIn(max = GalleryChrome.DockMaxWidth)
                .testTag(GalleryNavigationDockTag),
            horizontalArrangement = Arrangement.spacedBy(GalleryChrome.DockGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .height(ComponentSize.NavigationBarHeight)
                    .then(surfaceModifier)
                    .drawBehind {
                        if (navigationItems.isEmpty() || indicatorAlpha <= 0f) return@drawBehind
                        val pad = itemPadding.toPx()
                        val itemWidth = (size.width - pad * 2) / navigationItems.size
                        // Expressive pill stretches smoothly along travel direction while switching.
                        val travel = abs(position - target).coerceAtMost(1f)
                        val width = (itemWidth - 2.dp.toPx()).coerceAtLeast(GalleryChrome.DockIndicatorWidth.toPx()) +
                            10.dp.toPx() * travel
                        val height = size.height - 14.dp.toPx()
                        val centre = pad + (position + 0.5f) * itemWidth
                        val x = if (layoutDirection == LayoutDirection.Rtl) size.width - centre else centre
                        drawRoundRect(
                            color = indicatorColor,
                            topLeft = Offset(x - width / 2, (size.height - height) / 2),
                            size = Size(width, height),
                            cornerRadius = CornerRadius(height / 2f),
                            alpha = indicatorAlpha,
                        )
                    }
                    .selectableGroup()
                    .padding(horizontal = itemPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                navigationItems.forEach { item ->
                    GalleryNavBarItem(
                        navItem = item,
                        isSelected = item.route == selectedRoute,
                        onClick = onClick,
                    )
                }
            }
            if (onSearchClick != null) {
                val searchBoundsModifier =
                    if (sharedTransitionScope != null && animatedVisibilityScope != null) {
                        Modifier.sharedSearchBounds(sharedTransitionScope, animatedVisibilityScope)
                    } else Modifier
                IconButton(
                    onClick = onSearchClick,
                    modifier = Modifier
                        .then(searchBoundsModifier)
                        .size(56.dp)
                        .shadow(elevation = 3.dp, shape = CircleShape, clip = false)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .testTag(GalleryNavigationSearchTag),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = stringResource(Res.string.search_media),
                        modifier = Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
fun RowScope.GalleryNavBarItem(
    navItem: NavigationItem,
    isSelected: Boolean,
    onClick: (route: String) -> Unit,
) {
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "selectedNavItemColor"
    )
    Row(
        modifier = Modifier
            .height(ComponentSize.NavigationBarHeight - 14.dp)
            .width(104.dp)
            .clip(CircleShape)
            .testTag(galleryNavigationItemTag(navItem.route))
            .selectable(
                selected = isSelected,
                role = Role.Tab,
                onClick = { onClick(navItem.route) },
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        Icon(
            modifier = Modifier.size(20.dp),
            imageVector = navItem.icon,
            contentDescription = navItem.name,
            tint = contentColor,
        )
        Text(
            text = navItem.name,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
