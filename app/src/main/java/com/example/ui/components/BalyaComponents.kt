package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.util.Formatters
import com.example.util.WatermarkConfig
import com.example.util.WatermarkPlacement
import com.example.util.WatermarkSize
import com.example.util.WatermarkStyle
import java.io.File
import java.util.Calendar

@Composable
fun BalyaCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
    cornerRadius: Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            tonalElevation = 1.dp
        ) {
            Column(content = content)
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            tonalElevation = 1.dp
        ) {
            Column(content = content)
        }
    }
}

/**
 * Minimal, compact Top Bar with zero top-left page titles or subtitles:
 * - Primary screens: Baby Profile avatar pill at top-left + action buttons & Settings at top-right.
 * - Secondary screens: Circular Back button at top-left + optional action buttons & Settings at top-right.
 */
@Composable
fun BalyaTopBar(
    profilePhotoPath: String? = null,
    profileName: String? = null,
    onOpenProfile: (() -> Unit)? = null,
    onOpenSettings: (() -> Unit)? = null,
    onNavigateBack: (() -> Unit)? = null,
    extraActions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onOpenProfile != null && onNavigateBack == null) {
            Surface(
                onClick = onOpenProfile,
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("top_left_profile_button")
            ) {
                Row(
                    modifier = Modifier.padding(start = 6.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BabyAvatarImage(photoPath = profilePhotoPath, size = 34.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = profileName?.takeIf { it.isNotBlank() } ?: "Profile",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else if (onNavigateBack != null) {
            TopBarActionButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
                onClick = onNavigateBack,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("back_button")
            )
        } else {
            Spacer(Modifier.size(48.dp))
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            extraActions()
            if (onOpenSettings != null) {
                TopBarActionButton(
                    icon = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.cd_settings),
                    onClick = onOpenSettings,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("settings_button")
                )
            }
        }
    }
}

@Composable
fun TopBarActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = modifier.size(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@Composable
fun BalyaSectionHeader(
    title: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (actionLabel != null && onActionClick != null) {
            TextButton(onClick = onActionClick) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun BabyAvatarImage(
    photoPath: String?,
    size: Dp = 64.dp,
    modifier: Modifier = Modifier
) {
    val file = remember(photoPath) { photoPath?.let { File(it) }?.takeIf { it.exists() } }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
            .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (file != null) {
            AsyncImage(
                model = file,
                contentDescription = stringResource(R.string.cd_baby_profile),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.img_baby_avatar),
                contentDescription = stringResource(R.string.cd_baby_profile),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun BalyaEmptyState(
    title: String,
    description: String,
    icon: ImageVector? = null,
    showIllustration: Boolean = false,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    BalyaCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (showIllustration) {
                Image(
                    painter = painterResource(id = R.drawable.img_empty_journal),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
                Spacer(Modifier.height(16.dp))
            } else if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun ConfirmDeleteDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BalyaDateField(
    label: String,
    selectedMillis: Long?,
    onDateSelected: (Long) -> Unit,
    onClear: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showDialog by remember { mutableStateOf(false) }

    OutlinedCard(
        modifier = modifier
            .fillMaxWidth()
            .clickable { showDialog = true },
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.CalendarToday,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = selectedMillis?.let { Formatters.formatDate(it) } ?: "Not set",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (onClear != null && selectedMillis != null) {
                TextButton(onClick = onClear) {
                    Text("Clear", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }

    if (showDialog) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = selectedMillis ?: System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { pickedUtc ->
                            val targetCal = Calendar.getInstance().apply { timeInMillis = pickedUtc }
                            val resultCal = Calendar.getInstance().apply {
                                if (selectedMillis != null) timeInMillis = selectedMillis
                                set(Calendar.YEAR, targetCal.get(Calendar.YEAR))
                                set(Calendar.MONTH, targetCal.get(Calendar.MONTH))
                                set(Calendar.DAY_OF_MONTH, targetCal.get(Calendar.DAY_OF_MONTH))
                            }
                            onDateSelected(resultCal.timeInMillis)
                        }
                        showDialog = false
                    }
                ) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BalyaTimeField(
    label: String,
    timeMillis: Long,
    onTimeSelected: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var showDialog by remember { mutableStateOf(false) }
    val cal = remember(timeMillis) { Calendar.getInstance().apply { timeInMillis = timeMillis } }

    OutlinedCard(
        modifier = modifier
            .fillMaxWidth()
            .clickable { showDialog = true },
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = Formatters.formatTime(timeMillis),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }

    if (showDialog) {
        val timeState = rememberTimePickerState(
            initialHour = cal.get(Calendar.HOUR_OF_DAY),
            initialMinute = cal.get(Calendar.MINUTE),
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(label, style = MaterialTheme.typography.titleLarge) },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onTimeSelected(timeState.hour, timeState.minute)
                        showDialog = false
                    }
                ) { Text("Set Time") }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatermarkCustomizerSheet(
    initialConfig: WatermarkConfig,
    sampleTimestamp: Long = System.currentTimeMillis(),
    sampleLocation: String? = "Bengaluru, KA",
    actionLabel: String = "Apply Watermark",
    onDismiss: () -> Unit,
    onApply: (WatermarkConfig) -> Unit
) {
    var config by remember(initialConfig) { mutableStateOf(initialConfig) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Date & Time Watermark", style = MaterialTheme.typography.headlineMedium)

            // Live Mini Preview Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(116.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF394B43))
                    .padding(12.dp)
            ) {
                if (config.enabled) {
                    val alignment = when (config.placement) {
                        WatermarkPlacement.TOP_LEFT -> Alignment.TopStart
                        WatermarkPlacement.TOP_RIGHT -> Alignment.TopEnd
                        WatermarkPlacement.BOTTOM_LEFT -> Alignment.BottomStart
                        WatermarkPlacement.BOTTOM_RIGHT -> Alignment.BottomEnd
                        WatermarkPlacement.BOTTOM_CENTER -> Alignment.BottomCenter
                    }
                    val dateText = Formatters.formatDateTime(sampleTimestamp)
                    val displayDate = if (config.style == WatermarkStyle.FILM_DATE) dateText.uppercase() else dateText
                    val textColor = when (config.style) {
                        WatermarkStyle.FILM_DATE -> Color(0xFFFFB84D)
                        WatermarkStyle.EDITORIAL_SERIF -> Color(0xFFFBF9F5)
                        else -> Color.White
                    }
                    val fontFamily = when (config.style) {
                        WatermarkStyle.FILM_DATE -> FontFamily.Monospace
                        WatermarkStyle.EDITORIAL_SERIF -> FontFamily.Serif
                        else -> FontFamily.SansSerif
                    }
                    val fontStyle = if (config.style == WatermarkStyle.EDITORIAL_SERIF) FontStyle.Italic else FontStyle.Normal
                    val fontWeight = when (config.style) {
                        WatermarkStyle.MINIMAL_FROST, WatermarkStyle.FILM_DATE -> FontWeight.Bold
                        else -> FontWeight.Medium
                    }

                    Box(
                        modifier = Modifier
                            .align(alignment)
                            .then(
                                if (config.style == WatermarkStyle.MINIMAL_FROST) {
                                    Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .border(0.8.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                } else Modifier
                            )
                    ) {
                        Column(
                            horizontalAlignment = when (config.placement) {
                                WatermarkPlacement.BOTTOM_CENTER -> Alignment.CenterHorizontally
                                WatermarkPlacement.BOTTOM_RIGHT, WatermarkPlacement.TOP_RIGHT -> Alignment.End
                                else -> Alignment.Start
                            }
                        ) {
                            Text(
                                text = displayDate,
                                color = textColor,
                                fontFamily = fontFamily,
                                fontStyle = fontStyle,
                                fontWeight = fontWeight,
                                style = when (config.size) {
                                    WatermarkSize.SMALL -> MaterialTheme.typography.labelSmall
                                    WatermarkSize.MEDIUM -> MaterialTheme.typography.labelMedium
                                    WatermarkSize.LARGE -> MaterialTheme.typography.titleSmall
                                }
                            )
                            if (config.includeLocation && !sampleLocation.isNullOrBlank()) {
                                Text(
                                    text = sampleLocation,
                                    color = textColor.copy(alpha = 0.85f),
                                    fontFamily = fontFamily,
                                    fontStyle = fontStyle,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Watermark Off",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Stamp Date & Time on Photo", style = MaterialTheme.typography.titleSmall)
                Switch(
                    checked = config.enabled,
                    onCheckedChange = { config = config.copy(enabled = it) }
                )
            }

            if (config.enabled) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Style", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WatermarkStyle.entries.forEach { style ->
                            FilterChip(
                                selected = config.style == style,
                                onClick = { config = config.copy(style = style) },
                                label = { Text(style.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Placement", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WatermarkPlacement.entries.forEach { placement ->
                            FilterChip(
                                selected = config.placement == placement,
                                onClick = { config = config.copy(placement = placement) },
                                label = { Text(placement.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Text Size", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WatermarkSize.entries.forEach { sz ->
                            FilterChip(
                                selected = config.size == sz,
                                onClick = { config = config.copy(size = sz) },
                                label = { Text(sz.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Include Location in Watermark", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = config.includeLocation,
                        onCheckedChange = { config = config.copy(includeLocation = it) }
                    )
                }
            }

            Button(
                onClick = { onApply(config) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("apply_watermark_button")
            ) {
                Text(actionLabel)
            }
        }
    }
}
