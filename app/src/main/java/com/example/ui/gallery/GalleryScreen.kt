package com.example.ui.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.db.PhotoEntity
import com.example.ui.components.BalyaEmptyState
import com.example.ui.components.BalyaTopBar
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.TopBarActionButton
import com.example.ui.components.WatermarkCustomizerSheet
import com.example.util.Formatters
import com.example.util.WatermarkConfig
import com.example.viewmodel.BalyaViewModel
import java.io.File

enum class GalleryGroupMode(val label: String) {
    DATE("Date"),
    MONTH("Month"),
    YEAR("Year")
}

@Composable
fun GalleryScreen(
    viewModel: BalyaViewModel,
    onOpenProfile: () -> Unit,
    onOpenCamera: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val profile by viewModel.babyProfile.collectAsStateWithLifecycle()
    val photos by viewModel.photos.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val photoRenderVersion by viewModel.photoRenderVersion.collectAsStateWithLifecycle()

    var groupMode by remember { mutableStateOf(GalleryGroupMode.MONTH) }
    var selectedPhoto by remember { mutableStateOf<PhotoEntity?>(null) }
    var deletingPhoto by remember { mutableStateOf<PhotoEntity?>(null) }
    var showDefaultWatermarkSheet by remember { mutableStateOf(false) }

    val groupedPhotos = remember(photos, groupMode) {
        photos.groupBy { photo ->
            when (groupMode) {
                GalleryGroupMode.DATE -> Formatters.formatDayHeader(photo.capturedAtMillis)
                GalleryGroupMode.MONTH -> Formatters.formatMonthYear(photo.capturedAtMillis)
                GalleryGroupMode.YEAR -> Formatters.formatYear(photo.capturedAtMillis)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            BalyaTopBar(
                profilePhotoPath = profile.profilePhotoPath,
                profileName = profile.name,
                onOpenProfile = onOpenProfile,
                onOpenSettings = onOpenSettings,
                extraActions = {
                    TopBarActionButton(
                        icon = Icons.Rounded.AutoFixHigh,
                        contentDescription = stringResource(R.string.cd_watermark_settings),
                        onClick = { showDefaultWatermarkSheet = true },
                        modifier = Modifier.testTag("gallery_watermark_settings_button")
                    )
                }
            )

            // Group By Selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Group by:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                GalleryGroupMode.entries.forEach { mode ->
                    FilterChip(
                        selected = groupMode == mode,
                        onClick = { groupMode = mode },
                        label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }

            if (photos.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 20.dp)
                ) {
                    BalyaEmptyState(
                        title = "Your private gallery is empty",
                        description = "Photos captured using the in-app camera appear here with customizable date & time watermarks—kept separate from your phone's gallery.",
                        showIllustration = true,
                        actionLabel = "Open Camera",
                        onAction = onOpenCamera
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 112.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    groupedPhotos.forEach { (header, groupList) ->
                        item(key = "header_$header") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = header,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${groupList.size}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                // 3-column grid inside each group
                                groupList.chunked(3).forEach { rowPhotos ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowPhotos.forEach { photo ->
                                            val file = remember(photo.fileName) { viewModel.resolvePhotoFile(photo.fileName) }
                                            val imageRequest = remember(file.absolutePath, photoRenderVersion) {
                                                ImageRequest.Builder(context)
                                                    .data(file)
                                                    .memoryCacheKey("${file.name}_$photoRenderVersion")
                                                    .diskCacheKey("${file.name}_$photoRenderVersion")
                                                    .build()
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(1f)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                                    .clickable { selectedPhoto = photo }
                                                    .testTag("gallery_photo_${photo.id}")
                                            ) {
                                                AsyncImage(
                                                    model = imageRequest,
                                                    contentDescription = photo.caption.ifBlank { "Captured baby photo" },
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                if (photo.caption.isNotBlank()) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .align(Alignment.BottomCenter)
                                                            .background(Color.Black.copy(alpha = 0.45f))
                                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                                    ) {
                                                        Text(
                                                            text = photo.caption,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = Color.White,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        repeat(3 - rowPhotos.size) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = onOpenCamera,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 100.dp)
                .testTag("gallery_camera_fab")
        ) {
            Icon(Icons.Rounded.PhotoCamera, contentDescription = "Capture new photo")
        }

        // Full-Screen Photo Viewer
        selectedPhoto?.let { activePhoto ->
            val currentLive = photos.find { it.id == activePhoto.id } ?: activePhoto
            FullScreenPhotoViewer(
                photo = currentLive,
                file = viewModel.resolvePhotoFile(currentLive.fileName),
                renderVersion = photoRenderVersion,
                watermarkConfig = settings.watermarkConfig,
                onClose = { selectedPhoto = null },
                onSaveDetails = { updated ->
                    viewModel.updatePhoto(updated)
                    selectedPhoto = updated
                },
                onUpdateWatermark = { cfg ->
                    viewModel.reapplyWatermarkToPhoto(currentLive, cfg)
                },
                onShare = { viewModel.sharePhoto(currentLive) },
                onSaveToDeviceGallery = { viewModel.savePhotoToDeviceGallery(currentLive) },
                onDelete = { deletingPhoto = currentLive }
            )
        }

        if (showDefaultWatermarkSheet) {
            WatermarkCustomizerSheet(
                initialConfig = settings.watermarkConfig,
                actionLabel = "Save Default Style",
                onDismiss = { showDefaultWatermarkSheet = false },
                onApply = { cfg ->
                    viewModel.setWatermarkConfig(cfg)
                    viewModel.emitMessage("Default photo watermark saved")
                    showDefaultWatermarkSheet = false
                }
            )
        }

        deletingPhoto?.let { target ->
            ConfirmDeleteDialog(
                title = "Delete photograph?",
                message = "This photograph will be permanently deleted from your private collection.",
                onConfirm = {
                    viewModel.deletePhoto(target)
                    if (selectedPhoto?.id == target.id) selectedPhoto = null
                    deletingPhoto = null
                },
                onDismiss = { deletingPhoto = null }
            )
        }
    }
}

@Composable
private fun FullScreenPhotoViewer(
    photo: PhotoEntity,
    file: File,
    renderVersion: Long,
    watermarkConfig: WatermarkConfig,
    onClose: () -> Unit,
    onSaveDetails: (PhotoEntity) -> Unit,
    onUpdateWatermark: (WatermarkConfig) -> Unit,
    onShare: () -> Unit,
    onSaveToDeviceGallery: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    var scale by remember(photo.id) { mutableFloatStateOf(1f) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showWatermarkSheet by remember { mutableStateOf(false) }

    val imageRequest = remember(file.absolutePath, renderVersion) {
        ImageRequest.Builder(context)
            .data(file)
            .memoryCacheKey("${file.name}_$renderVersion")
            .diskCacheKey("${file.name}_$renderVersion")
            .build()
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color.Black
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = imageRequest,
                contentDescription = photo.caption.ifBlank { "Full-screen baby photo" },
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(photo.id) {
                        detectTransformGestures { _, _, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 4f)
                        }
                    }
                    .graphicsLayer(scaleX = scale, scaleY = scale)
            )

            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(16.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close photo", tint = Color.White)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = { showEditDialog = true },
                        modifier = Modifier.size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit caption and notes", tint = Color.White)
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete photo", tint = Color(0xFFEB9B95))
                    }
                }
            }

            // Bottom Metadata & Actions Panel
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(16.dp),
                shape = RoundedCornerShape(22.dp),
                color = Color.Black.copy(alpha = 0.78f)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (photo.caption.isNotBlank()) {
                            Text(photo.caption, style = MaterialTheme.typography.titleMedium, color = Color.White)
                        }
                        if (photo.notes.isNotBlank()) {
                            Text(photo.notes, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = Color.White.copy(alpha = 0.75f), modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = Formatters.formatDateTime(photo.capturedAtMillis),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                        photo.locationLabel?.let { loc ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = Color(0xFF9AC5AF), modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(loc, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
                            }
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.14f))

                    // Watermark Style, Share, and Save to Gallery Actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ViewerActionPill(
                            icon = Icons.Rounded.AutoFixHigh,
                            label = "Watermark",
                            onClick = { showWatermarkSheet = true },
                            modifier = Modifier.weight(1f).testTag("photo_watermark_button")
                        )
                        ViewerActionPill(
                            icon = Icons.Rounded.Share,
                            label = "Share",
                            onClick = onShare,
                            modifier = Modifier.weight(1f).testTag("photo_share_button")
                        )
                        ViewerActionPill(
                            icon = Icons.Rounded.Download,
                            label = "Save",
                            onClick = onSaveToDeviceGallery,
                            modifier = Modifier.weight(1f).testTag("photo_save_gallery_button")
                        )
                    }
                }
            }
        }
    }

    if (showWatermarkSheet) {
        WatermarkCustomizerSheet(
            initialConfig = watermarkConfig,
            sampleTimestamp = photo.capturedAtMillis,
            sampleLocation = photo.locationLabel,
            actionLabel = "Update Photo Watermark",
            onDismiss = { showWatermarkSheet = false },
            onApply = { cfg ->
                onUpdateWatermark(cfg)
                showWatermarkSheet = false
            }
        )
    }

    if (showEditDialog) {
        var caption by remember(photo) { mutableStateOf(photo.caption) }
        var notes by remember(photo) { mutableStateOf(photo.notes) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Photo Details", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = caption,
                        onValueChange = { caption = it },
                        label = { Text("Caption") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Memory Notes") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveDetails(photo.copy(caption = caption.trim(), notes = notes.trim()))
                    showEditDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ViewerActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.14f),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
