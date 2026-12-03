package com.example.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.who.GrowthMetric
import com.example.data.who.WhoGrowthReference
import com.example.ui.components.BabyAvatarImage
import com.example.ui.components.BalyaCard
import com.example.ui.components.BalyaEmptyState
import com.example.ui.components.BalyaSectionHeader
import com.example.ui.components.BalyaTopBar
import com.example.ui.theme.*
import com.example.util.Formatters
import com.example.viewmodel.BalyaViewModel
import com.example.viewmodel.TimelineCategory
import com.example.viewmodel.TimelineEntry

/**
 * Baby Profile Dashboard — holds baby's overview, growth snapshot, quick actions,
 * upcoming vaccinations, active medications, and chronological activity timeline.
 * Accessible from the top-left Profile pill on all primary tabs.
 * Contains zero app settings (all settings live strictly in the Settings page).
 */
@Composable
fun ProfileDashboardScreen(
    viewModel: BalyaViewModel,
    onNavigateBack: () -> Unit,
    onEditBabyProfile: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenMeasure: () -> Unit,
    onOpenTrackVaccines: () -> Unit,
    onOpenTrackMedicines: () -> Unit,
    onOpenCalendar: () -> Unit
) {
    val context = LocalContext.current
    val profile by viewModel.babyProfile.collectAsStateWithLifecycle()
    val measurements by viewModel.measurements.collectAsStateWithLifecycle()
    val customMetricTypes by viewModel.customMetricTypes.collectAsStateWithLifecycle()
    val customMetricEntries by viewModel.customMetricEntries.collectAsStateWithLifecycle()
    val vaccinations by viewModel.vaccinations.collectAsStateWithLifecycle()
    val medicines by viewModel.medicines.collectAsStateWithLifecycle()
    val photos by viewModel.photos.collectAsStateWithLifecycle()
    val photoRenderVersion by viewModel.photoRenderVersion.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val timeline by viewModel.recentTimeline.collectAsStateWithLifecycle()

    val latestWeight = remember(measurements) { measurements.firstOrNull { it.weightKg != null } }
    val prevWeight = remember(measurements) { measurements.filter { it.weightKg != null }.getOrNull(1) }
    val latestHeight = remember(measurements) { measurements.firstOrNull { it.heightCm != null } }
    val prevHeight = remember(measurements) { measurements.filter { it.heightCm != null }.getOrNull(1) }

    val upcomingVaccines = remember(vaccinations) {
        vaccinations
            .filter { !it.isCompleted && it.nextDueDateMillis != null }
            .sortedBy { it.nextDueDateMillis }
            .take(3)
    }

    val activeMedicines = remember(medicines) {
        medicines.filter { it.isActive }.take(3)
    }

    val ageText = remember(profile.dateOfBirthMillis) {
        Formatters.formatAgeFromDob(profile.dateOfBirthMillis)
    }

    val latestPhotoFile = remember(photos) {
        photos.firstOrNull()?.let { viewModel.resolvePhotoFile(it.fileName) }?.takeIf { it.exists() }
    }
    val latestPhotoRequest = remember(latestPhotoFile?.absolutePath, photoRenderVersion) {
        latestPhotoFile?.let { f ->
            ImageRequest.Builder(context)
                .data(f)
                .memoryCacheKey("${f.name}_$photoRenderVersion")
                .diskCacheKey("${f.name}_$photoRenderVersion")
                .build()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 44.dp)
    ) {
        // Editorial Top Header & Baby Profile Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                                MaterialTheme.colorScheme.background
                            )
                        )
                    )
            ) {
                BalyaTopBar(
                    onNavigateBack = onNavigateBack
                )

                BalyaCard(
                    onClick = onEditBabyProfile,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 14.dp)
                        .testTag("profile_summary_card"),
                    cornerRadius = 24.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BabyAvatarImage(
                            photoPath = profile.profilePhotoPath,
                            size = 68.dp
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile.name.ifBlank { "Set Up Baby Profile" },
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = if (profile.dateOfBirthMillis != null) ageText else "Tap to add baby's name & birth details",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (profile.dateOfBirthMillis != null) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Born ${Formatters.formatDate(profile.dateOfBirthMillis!!)}" +
                                        (profile.bloodGroup.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit baby profile",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Edit",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Latest Growth Metrics Snapshot
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                BalyaSectionHeader(
                    title = "Growth Snapshot",
                    actionLabel = "Charts",
                    onActionClick = onOpenMeasure
                )
                Spacer(Modifier.height(8.dp))

                val ageMonths = Formatters.ageInMonths(profile.dateOfBirthMillis)
                val weightVal = latestWeight?.weightKg ?: profile.birthWeightKg
                val heightVal = latestHeight?.heightCm ?: profile.birthHeightCm

                val weightDelta = if (latestWeight?.weightKg != null && prevWeight?.weightKg != null) {
                    Formatters.formatWeightDelta(latestWeight.weightKg - prevWeight.weightKg)
                } else if (profile.dateOfBirthMillis != null && weightVal != null) {
                    WhoGrowthReference.assessPercentile(GrowthMetric.WEIGHT, profile.gender, ageMonths, weightVal).percentile.let { "${it}th %ile" }
                } else "No log yet"

                val heightDelta = if (latestHeight?.heightCm != null && prevHeight?.heightCm != null) {
                    Formatters.formatLengthDelta(latestHeight.heightCm - prevHeight.heightCm)
                } else if (profile.dateOfBirthMillis != null && heightVal != null) {
                    WhoGrowthReference.assessPercentile(GrowthMetric.HEIGHT, profile.gender, ageMonths, heightVal).percentile.let { "${it}th %ile" }
                } else "No log yet"

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GrowthStatCard(
                        label = "Weight",
                        value = Formatters.formatWeight(weightVal),
                        badge = weightDelta,
                        accentColor = AccentSage,
                        onClick = onOpenMeasure,
                        modifier = Modifier.weight(1f)
                    )
                    GrowthStatCard(
                        label = "Height",
                        value = Formatters.formatLength(heightVal),
                        badge = heightDelta,
                        accentColor = AccentTerracotta,
                        onClick = onOpenMeasure,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Custom user-added measurements
                val customCards = remember(customMetricTypes, customMetricEntries) {
                    customMetricTypes.mapNotNull { type ->
                        val entries = customMetricEntries.filter { it.metricTypeId == type.id }
                        val latest = entries.firstOrNull() ?: return@mapNotNull null
                        val prev = entries.getOrNull(1)
                        val badge = if (prev != null) {
                            Formatters.formatCustomDelta(latest.value - prev.value, type.unit)
                        } else {
                            Formatters.formatShortDate(latest.timestamp)
                        }
                        Triple(type, latest.value, badge)
                    }
                }
                if (customCards.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    customCards.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            rowItems.forEach { (type, value, badge) ->
                                GrowthStatCard(
                                    label = type.name,
                                    value = Formatters.formatCustomValue(value, type.unit),
                                    badge = badge,
                                    accentColor = AccentSlateBlue,
                                    onClick = onOpenMeasure,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowItems.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        // Private Gallery & Notes Hub Cards
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BalyaCard(
                    onClick = onOpenGallery,
                    modifier = Modifier.weight(1f).testTag("profile_gallery_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                if (latestPhotoRequest != null) {
                                    AsyncImage(
                                        model = latestPhotoRequest,
                                        contentDescription = "Latest captured memory",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.PhotoLibrary,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Gallery",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${photos.size} private ${if (photos.size == 1) "photo" else "photos"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                BalyaCard(
                    onClick = onOpenNotes,
                    modifier = Modifier.weight(1f).testTag("profile_notes_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.tertiaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MenuBook,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Notes",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${notes.size} journal ${if (notes.size == 1) "entry" else "entries"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        // Upcoming Vaccinations
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                BalyaSectionHeader(
                    title = "Upcoming Vaccinations",
                    actionLabel = "All",
                    onActionClick = onOpenTrackVaccines
                )
                Spacer(Modifier.height(6.dp))
                if (upcomingVaccines.isEmpty()) {
                    BalyaCard(
                        onClick = onOpenTrackVaccines,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Vaccines,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "No pending vaccinations",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Open Track to add vaccines or load the Indian IAP schedule",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    BalyaCard {
                        upcomingVaccines.forEachIndexed { index, vac ->
                            val dueMillis = vac.nextDueDateMillis ?: 0L
                            val daysLeft = Formatters.daysUntil(dueMillis)
                            val dueTag = when {
                                daysLeft < 0 -> "${-daysLeft}d overdue"
                                daysLeft == 0 -> "Due today"
                                daysLeft == 1 -> "Tomorrow"
                                else -> "In $daysLeft days"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenTrackVaccines() }
                                    .padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.tertiaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Vaccines,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = vac.vaccineName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${vac.doseNumber} · ${Formatters.formatDate(dueMillis)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    color = if (daysLeft <= 0) MaterialTheme.colorScheme.errorContainer
                                    else MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = dueTag,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (daysLeft <= 0) MaterialTheme.colorScheme.onErrorContainer
                                        else MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (index < upcomingVaccines.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }

        // Active Medications
        if (activeMedicines.isNotEmpty()) {
            item {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    BalyaSectionHeader(
                        title = "Active Medications",
                        actionLabel = "Manage",
                        onActionClick = onOpenTrackMedicines
                    )
                    Spacer(Modifier.height(6.dp))
                    BalyaCard {
                        activeMedicines.forEachIndexed { idx, med ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.secondaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Medication,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = med.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val timeStr = med.reminderTimeMinutes?.let { " · ${Formatters.formatReminderTime(it)}" }.orEmpty()
                                    Text(
                                        text = "${med.dosage} · ${med.frequency}$timeStr",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { viewModel.logMedicineDose(med) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.heightIn(min = 40.dp)
                                ) {
                                    Text("Give", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            if (idx < activeMedicines.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }

        // Chronological Activity Timeline
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                BalyaSectionHeader(
                    title = "Recent Activity",
                    actionLabel = "Calendar",
                    onActionClick = onOpenCalendar
                )
                Spacer(Modifier.height(6.dp))
            }
        }

        if (timeline.isEmpty()) {
            item {
                Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                    BalyaEmptyState(
                        title = "Your baby's story begins here",
                        description = "Record a growth measurement, log a feed or diaper, or capture your first private photo.",
                        showIllustration = true,
                        actionLabel = "Add First Measurement",
                        onAction = onOpenMeasure
                    )
                }
            }
        } else {
            items(timeline, key = { it.id }) { entry ->
                TimelineRowItem(
                    entry = entry,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun GrowthStatCard(
    label: String,
    value: String,
    badge: String,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BalyaCard(
        onClick = onClick,
        modifier = modifier,
        cornerRadius = 18.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TimelineRowItem(
    entry: TimelineEntry,
    modifier: Modifier = Modifier
) {
    val (icon, tint) = when (entry.category) {
        TimelineCategory.MEASUREMENT -> Icons.Rounded.Straighten to AccentSage
        TimelineCategory.VACCINATION -> Icons.Rounded.Vaccines to AccentSlateBlue
        TimelineCategory.MEDICINE -> Icons.Rounded.Medication to AccentTerracotta
        TimelineCategory.DIAPER -> Icons.Rounded.WaterDrop to AccentOliveSoft
        TimelineCategory.FEEDING -> Icons.Rounded.Restaurant to AccentAmberOchre
        TimelineCategory.SLEEP -> Icons.Rounded.Bedtime to AccentPlumDust
        TimelineCategory.SYMPTOM -> Icons.Rounded.Thermostat to MaterialTheme.colorScheme.error
        TimelineCategory.DOCTOR -> Icons.Rounded.LocalHospital to AccentSlateBlue
        TimelineCategory.PHOTO -> Icons.Rounded.PhotoCamera to AccentTerracotta
        TimelineCategory.NOTE -> Icons.Rounded.StickyNote2 to AccentSage
    }

    BalyaCard(modifier = modifier.fillMaxWidth(), cornerRadius = 16.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (entry.subtitle.isNotBlank()) {
                    Text(
                        text = entry.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (entry.category != TimelineCategory.NOTE) {
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = Formatters.formatRelativeTime(entry.timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Formatters.formatTime(entry.timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}
