package com.dot.gallery.feature.timeline

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.dot.gallery.core.ui.util.rememberedDerivedState
import com.dot.gallery.data.entity.MediaMetadata
import com.dot.gallery.domain.date.epochSecToLocalDate
import com.dot.gallery.domain.model.Album
import com.dot.gallery.domain.model.MediaSourceFilter
import com.dot.gallery.domain.model.MediaState
import com.dot.gallery.domain.model.MediaTypeFilter
import com.dot.gallery.domain.model.TimelineFilter
import com.dot.gallery.domain.model.UriMedia
import com.dot.gallery.domain.model.timestampFor
import com.dot.gallery.domain.util.MediaGroupType
import com.dot.gallery.domain.util.isFavorite
import com.dot.gallery.domain.util.isImage
import com.dot.gallery.domain.util.isVideo
import com.dot.gallery.domain.util.mapMediaToItem

private val NON_CAMERA_PATH_SEGMENTS = setOf(
    "screenshots", "screenshot", "screenrecorder", "screen_recorder", "screenrecord",
    "screencapture", "screen_capture", "screenrecords",
    "weixin", "wechat", "micromsg", "qq", "qq_images", "qq_favorite", "qqfile_recv", "tim",
    "download", "downloads", "telegram", "whatsapp", "weibo", "rednote", "xhs", "xiaohongshu",
    "bilibili", "douyin", "tiktok", "kuaishou", "instagram", "twitter", "x", "facebook",
    "browser", "quark", "ucdownloads", "coolapk", "zhihu", "tieba", "reddit", "pinterest",
    "line", "discord", "messenger", "snapchat", "saved",
)

private val CAMERA_FOLDER_PREFIXES = listOf(
    "dcim/camera",
    "dcim/100andro",
    "dcim/100media",
    "dcim/opencamera",
    "dcim/gcam",
    "dcim/proshot",
    "dcim/dji",
    "dcim/gopro",
    "dcim/insta360",
    "dcim/motion",
    "dcim/edited",
    "dcim/restored",
    "dcim/vivo",
    "movies/camera",
)

private val CAMERA_FILENAME_REGEX = Regex(
    """^(img|vid|mvimg|pxl|dsc|mov|cimg|dji|gopr|gx\d|v_\d{6}|p_\d{6}|img\d{8}|vid\d{8}|vivo_|\d{8}_\d{6})""",
    RegexOption.IGNORE_CASE,
)

/**
 * Classifies whether a photo or video originated from a camera (including edited camera exports)
 * using embedded [MediaMetadata] first, with safe fallbacks for camera videos and EXIF-stripped
 * edited camera outputs while keeping screenshots, screen recordings, and social/web downloads
 * in [MediaSourceFilter.WEB].
 */
fun isCameraCaptured(
    isVideo: Boolean,
    relativePath: String,
    path: String,
    label: String,
    metadata: MediaMetadata?,
): Boolean {
    val normRel = relativePath.replace('\\', '/').trim('/').lowercase()
    val normPath = path.replace('\\', '/').lowercase()
    val segments = (normRel.split('/') + normPath.split('/')).filter { it.isNotEmpty() }.toSet()
    val inNonCameraFolder = segments.any { it in NON_CAMERA_PATH_SEGMENTS }

    // 1. Authoritative camera EXIF / capture metadata (covers original & edited photos and tagged videos)
    if (metadata != null) {
        val hasCameraHardwareMetadata =
            !metadata.manufacturerName.isNullOrBlank() ||
                !metadata.modelName.isNullOrBlank() ||
                !metadata.lensModel.isNullOrBlank() ||
                !metadata.aperture.isNullOrBlank() ||
                !metadata.exposureTime.isNullOrBlank() ||
                !metadata.iso.isNullOrBlank() ||
                ((metadata.focalLength ?: 0.0) > 0.0) ||
                metadata.isMotionPhoto ||
                metadata.isNightMode ||
                metadata.isPanorama ||
                metadata.isPhotosphere ||
                metadata.isLongExposure
        if (hasCameraHardwareMetadata) return true

        // Videos with embedded original capture date or GPS coordinates outside non-camera folders
        if (isVideo && !inNonCameraFolder && (
                !metadata.dateTimeOriginal.isNullOrBlank() ||
                    (metadata.gpsLatitude != null && metadata.gpsLongitude != null)
                )
        ) {
            return true
        }
    }

    if (inNonCameraFolder) return false

    // 2. Camera capture & editor directories (handles existing un-reindexed camera videos and
    //    edited photos/videos whose editor stripped EXIF tags).
    val inCameraFolder = CAMERA_FOLDER_PREFIXES.any { prefix ->
        normRel == prefix || normRel.startsWith("$prefix/") || normPath.contains("/$prefix/")
    }
    if (inCameraFolder) return true

    // 3. Camera-named videos/edited exports under DCIM/ or editor export folders
    val fileName = label.substringAfterLast('/').lowercase()
    val hasCameraStem = CAMERA_FILENAME_REGEX.containsMatchIn(fileName)
    val inDcim = normRel == "dcim" || normRel.startsWith("dcim/") || normPath.contains("/dcim/")
    if (hasCameraStem && (inDcim || isVideo || metadata == null || fileName.contains("edit"))) {
        return true
    }

    return false
}

fun isCameraCapturedMedia(media: UriMedia, metadata: MediaMetadata?): Boolean =
    isCameraCaptured(
        isVideo = media.isVideo,
        relativePath = media.relativePath,
        path = media.path,
        label = media.label,
        metadata = metadata,
    )

fun resolveTimelineAlbumSourceIds(
    selectedAlbumIds: Set<Long>,
    sourceIdsByAlbumId: Map<Long, Set<Long>>,
): Set<Long> = selectedAlbumIds.flatMapTo(hashSetOf()) { albumId ->
    sourceIdsByAlbumId[albumId].orEmpty()
}

fun <T> filterTimelineItems(
    items: List<T>,
    filter: TimelineFilter,
    selectedAlbumSourceIds: Set<Long>,
    isImage: (T) -> Boolean,
    isVideo: (T) -> Boolean,
    isFavorite: (T) -> Boolean,
    timestampSeconds: (T) -> Long,
    albumId: (T) -> Long,
    isCamera: (T) -> Boolean = { false },
): List<T> = items.filter { item ->
    val typeMatch = when (filter.mediaType) {
        MediaTypeFilter.ALL -> true
        MediaTypeFilter.PHOTOS -> isImage(item)
        MediaTypeFilter.VIDEOS -> isVideo(item)
    }
    val sourceMatch = when (filter.sourceFilter) {
        MediaSourceFilter.ALL -> true
        MediaSourceFilter.CAMERA -> isCamera(item)
        MediaSourceFilter.WEB -> !isCamera(item)
    }
    val favoriteMatch = !filter.favoritesOnly || isFavorite(item)
    val yearMatch = filter.selectedYears.isEmpty() ||
        timestampSeconds(item).epochSecToLocalDate().year in filter.selectedYears
    val albumMatch = filter.selectedAlbumIds.isEmpty() ||
        selectedAlbumSourceIds.isEmpty() || albumId(item) in selectedAlbumSourceIds
    typeMatch && sourceMatch && favoriteMatch && yearMatch && albumMatch
}

fun List<Album>.filterableOnTimeline(): List<Album> = filterNot { album ->
    album.isLocked || album.relativePath.startsWith("cloud/")
}

/** Sorted distinct capture years for the media set — feeds the filter sheet's year chips. */
@Composable
fun rememberAvailableTimelineYears(
    mediaState: State<MediaState<UriMedia>>,
): List<Int> {
    val years by rememberedDerivedState(mediaState.value) {
        mediaState.value.media.mapTo(mutableSetOf()) { media ->
            media.timestampFor(mediaState.value.dateSource).epochSecToLocalDate().year
        }.sortedDescending()
    }
    return years
}

/**
 * Applies the active [TimelineFilter] and regroups the media list into [MediaState] items.
 * When no filter is active the source state passes through untouched.
 */
@Composable
fun rememberFilteredTimelineState(
    mediaState: State<MediaState<UriMedia>>,
    timelineFilter: TimelineFilter,
    albumSourceIdsById: Map<Long, Set<Long>>,
    dateFormats: Triple<String, String, String>,
    groupByMonth: Boolean,
    groupByYear: Boolean,
    groupSimilarMedia: Boolean,
    enabledGroupTypes: Set<MediaGroupType>,
    albumId: Long = -1L,
    metadataMap: Map<Long, MediaMetadata> = emptyMap(),
): State<MediaState<UriMedia>> = produceState(
    initialValue = if (timelineFilter.isActive) {
        MediaState(
            error = mediaState.value.error,
            isLoading = mediaState.value.error.isEmpty(),
        )
    } else mediaState.value,
    mediaState.value,
    timelineFilter,
    albumSourceIdsById,
    dateFormats,
    groupByMonth,
    groupByYear,
    groupSimilarMedia,
    enabledGroupTypes,
    albumId,
    metadataMap,
) {
    val source = mediaState.value
    if (!timelineFilter.isActive) {
        value = source
        return@produceState
    }
    val selectedAlbumSourceIds = resolveTimelineAlbumSourceIds(
        selectedAlbumIds = timelineFilter.selectedAlbumIds,
        sourceIdsByAlbumId = albumSourceIdsById,
    )
    val filtered = filterTimelineItems(
        items = source.media,
        filter = timelineFilter,
        selectedAlbumSourceIds = selectedAlbumSourceIds,
        isImage = { it.isImage },
        isVideo = { it.isVideo },
        isFavorite = { it.isFavorite },
        timestampSeconds = { it.timestampFor(source.dateSource) },
        albumId = { it.albumID },
        isCamera = { media -> isCameraCapturedMedia(media, metadataMap[media.id]) },
    )
    val filteredIds = filtered.mapTo(HashSet(filtered.size)) { it.id }
    value = mapMediaToItem(
        data = filtered,
        error = source.error,
        albumId = albumId,
        groupByMonth = groupByMonth,
        groupByYear = groupByYear,
        groupSimilarMedia = groupSimilarMedia,
        enabledGroupTypes = enabledGroupTypes,
        cloudBackups = source.cloudBackups.filterKeys { it in filteredIds },
        defaultDateFormat = dateFormats.first,
        extendedDateFormat = dateFormats.second,
        weeklyDateFormat = dateFormats.third,
        dateSource = source.dateSource,
    ).copy(isLoading = source.isLoading)
}
