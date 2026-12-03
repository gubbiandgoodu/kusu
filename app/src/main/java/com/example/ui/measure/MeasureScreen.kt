package com.example.ui.measure

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.CustomMetricEntryEntity
import com.example.data.db.CustomMetricTypeEntity
import com.example.data.db.MeasurementEntity
import com.example.data.who.GrowthMetric
import com.example.data.who.WhoGrowthReference
import com.example.ui.components.*
import com.example.ui.theme.AccentSage
import com.example.ui.theme.AccentSlateBlue
import com.example.ui.theme.AccentTerracotta
import com.example.util.Formatters
import com.example.viewmodel.BalyaViewModel
import java.util.Calendar
import kotlin.math.ceil
import kotlin.math.floor

private sealed interface SelectedMeasureTab {
    data object Weight : SelectedMeasureTab
    data object Height : SelectedMeasureTab
    data class Custom(val metricId: Long) : SelectedMeasureTab
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeasureModule(
    viewModel: BalyaViewModel
) {
    val profile by viewModel.babyProfile.collectAsStateWithLifecycle()
    val measurements by viewModel.measurements.collectAsStateWithLifecycle()
    val customMetricTypes by viewModel.customMetricTypes.collectAsStateWithLifecycle()
    val customMetricEntries by viewModel.customMetricEntries.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableStateOf<SelectedMeasureTab>(SelectedMeasureTab.Weight) }
    var showWhoBands by remember { mutableStateOf(true) }

    // Editor & confirmation dialog states
    var editingMeasurement by remember { mutableStateOf<MeasurementEntity?>(null) }
    var showMeasurementSheet by remember { mutableStateOf(false) }
    var deletingMeasurement by remember { mutableStateOf<MeasurementEntity?>(null) }

    var showCreateCustomMetricDialog by remember { mutableStateOf(false) }
    var deletingCustomMetricType by remember { mutableStateOf<CustomMetricTypeEntity?>(null) }
    var editingCustomEntry by remember { mutableStateOf<CustomMetricEntryEntity?>(null) }
    var showCustomEntrySheet by remember { mutableStateOf(false) }
    var deletingCustomEntry by remember { mutableStateOf<CustomMetricEntryEntity?>(null) }

    // If the currently selected custom metric was deleted, fall back to Weight
    val activeCustomType: CustomMetricTypeEntity? = remember(selectedTab, customMetricTypes) {
        (selectedTab as? SelectedMeasureTab.Custom)?.let { c ->
            customMetricTypes.find { it.id == c.metricId }
        }
    }
    LaunchedEffect(selectedTab, activeCustomType) {
        if (selectedTab is SelectedMeasureTab.Custom && activeCustomType == null) {
            selectedTab = SelectedMeasureTab.Weight
        }
    }

    // Resolve WHO metric if applicable (Weight, Height, or user-added Head metric in cm)
    val whoMetric: GrowthMetric? = remember(selectedTab, activeCustomType) {
        when (selectedTab) {
            SelectedMeasureTab.Weight -> GrowthMetric.WEIGHT
            SelectedMeasureTab.Height -> GrowthMetric.HEIGHT
            is SelectedMeasureTab.Custom -> {
                val t = activeCustomType
                if (t != null && t.name.contains("head", ignoreCase = true) && t.unit.equals("cm", ignoreCase = true)) {
                    GrowthMetric.HEAD
                } else null
            }
        }
    }

    // Series of (timestampMillis, value) sorted oldest -> newest
    val chartPoints: List<Pair<Long, Double>> = remember(selectedTab, measurements, customMetricEntries) {
        when (selectedTab) {
            SelectedMeasureTab.Weight -> measurements
                .mapNotNull { m -> m.weightKg?.let { m.timestamp to it } }
                .sortedBy { it.first }
            SelectedMeasureTab.Height -> measurements
                .mapNotNull { m -> m.heightCm?.let { m.timestamp to it } }
                .sortedBy { it.first }
            is SelectedMeasureTab.Custom -> {
                val id = (selectedTab as SelectedMeasureTab.Custom).metricId
                customMetricEntries
                    .filter { it.metricTypeId == id }
                    .map { it.timestamp to it.value }
                    .sortedBy { it.first }
            }
        }
    }

    val activeLabel = when (selectedTab) {
        SelectedMeasureTab.Weight -> "Weight"
        SelectedMeasureTab.Height -> "Height"
        is SelectedMeasureTab.Custom -> activeCustomType?.name ?: "Custom"
    }
    val activeUnit = when (selectedTab) {
        SelectedMeasureTab.Weight -> "kg"
        SelectedMeasureTab.Height -> "cm"
        is SelectedMeasureTab.Custom -> activeCustomType?.unit.orEmpty()
    }

    val latestPair = chartPoints.lastOrNull()
    val previousPair = chartPoints.dropLast(1).lastOrNull()

    val activeCustomEntries = remember(activeCustomType, customMetricEntries) {
        activeCustomType?.let { t -> customMetricEntries.filter { it.metricTypeId == t.id } }.orEmpty()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 6.dp, bottom = 112.dp)
        ) {
            // Default Metrics (Weight, Height) + User Custom Metrics + Add Custom Chip
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = selectedTab == SelectedMeasureTab.Weight,
                        onClick = { selectedTab = SelectedMeasureTab.Weight },
                        label = { Text("Weight (kg)", style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("metric_chip_weight")
                    )
                    FilterChip(
                        selected = selectedTab == SelectedMeasureTab.Height,
                        onClick = { selectedTab = SelectedMeasureTab.Height },
                        label = { Text("Height (cm)", style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("metric_chip_height")
                    )

                    customMetricTypes.forEach { custom ->
                        val isSelected = (selectedTab as? SelectedMeasureTab.Custom)?.metricId == custom.id
                        val chipText = if (custom.unit.isNotBlank()) "${custom.name} (${custom.unit})" else custom.name
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedTab = SelectedMeasureTab.Custom(custom.id) },
                            label = { Text(chipText, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.testTag("metric_chip_custom_${custom.id}")
                        )
                    }

                    AssistChip(
                        onClick = { showCreateCustomMetricDialog = true },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("Add Custom", style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("add_custom_metric_chip")
                    )
                }
                Spacer(Modifier.height(14.dp))
            }

            // Latest vs Previous Comparison Card
            item {
                BalyaCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Latest $activeLabel",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(4.dp))
                                val formattedLatest = latestPair?.second?.let {
                                    when (selectedTab) {
                                        SelectedMeasureTab.Weight -> Formatters.formatWeight(it)
                                        SelectedMeasureTab.Height -> Formatters.formatLength(it)
                                        is SelectedMeasureTab.Custom -> Formatters.formatCustomValue(it, activeUnit)
                                    }
                                } ?: "—"
                                Text(
                                    text = formattedLatest,
                                    style = MaterialTheme.typography.displaySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (latestPair != null) {
                                    Text(
                                        text = Formatters.formatDateTime(latestPair.first),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                if (latestPair != null && previousPair != null) {
                                    val delta = latestPair.second - previousPair.second
                                    val deltaStr = when (selectedTab) {
                                        SelectedMeasureTab.Weight -> Formatters.formatWeightDelta(delta)
                                        SelectedMeasureTab.Height -> Formatters.formatLengthDelta(delta)
                                        is SelectedMeasureTab.Custom -> Formatters.formatCustomDelta(delta, activeUnit)
                                    }
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = "$deltaStr vs prev",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    val prevStr = when (selectedTab) {
                                        SelectedMeasureTab.Weight -> Formatters.formatWeight(previousPair.second)
                                        SelectedMeasureTab.Height -> Formatters.formatLength(previousPair.second)
                                        is SelectedMeasureTab.Custom -> Formatters.formatCustomValue(previousPair.second, activeUnit)
                                    }
                                    Text(
                                        text = "Prev: $prevStr",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (latestPair != null && whoMetric != null && profile.dateOfBirthMillis != null) {
                                    val ageM = Formatters.ageInMonths(profile.dateOfBirthMillis, latestPair.first)
                                    val who = WhoGrowthReference.assessPercentile(
                                        metric = whoMetric,
                                        gender = profile.gender,
                                        ageMonths = ageM,
                                        value = latestPair.second
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Surface(
                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = who.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                if (activeCustomType != null) {
                                    Spacer(Modifier.height(4.dp))
                                    TextButton(
                                        onClick = { deletingCustomMetricType = activeCustomType },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Text(
                                            text = "Remove Metric",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            // Growth / Trend Chart Card
            item {
                BalyaCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$activeLabel Chart",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (whoMetric != null) "WHO ${profile.gender}s 0–24m reference"
                                    else "Custom measurement trend${if (activeUnit.isNotBlank()) " ($activeUnit)" else ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (whoMetric != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "WHO",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Switch(
                                        checked = showWhoBands,
                                        onCheckedChange = { showWhoBands = it }
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        GrowthTrendChartCanvas(
                            whoMetric = whoMetric,
                            gender = profile.gender,
                            dobMillis = profile.dateOfBirthMillis,
                            points = chartPoints,
                            showWhoBands = showWhoBands && whoMetric != null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                        )

                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ChartLegendDot(color = MaterialTheme.colorScheme.primary, label = "Baby")
                            if (showWhoBands && whoMetric != null) {
                                ChartLegendDot(color = AccentTerracotta.copy(alpha = 0.7f), label = "50th %ile")
                                ChartLegendDot(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f), label = "3rd–97th band")
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }

            // Historical Records Section
            item {
                Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                    BalyaSectionHeader(
                        title = if (activeCustomType != null) "${activeCustomType.name} History" else "Measurement History",
                        actionLabel = "Add",
                        onActionClick = {
                            if (activeCustomType != null) {
                                editingCustomEntry = null
                                showCustomEntrySheet = true
                            } else {
                                editingMeasurement = null
                                showMeasurementSheet = true
                            }
                        }
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            if (activeCustomType != null) {
                // Custom Metric Entries List
                if (activeCustomEntries.isEmpty()) {
                    item {
                        Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                            BalyaEmptyState(
                                title = "No ${activeCustomType.name} entries yet",
                                description = "Log your first ${activeCustomType.name.lowercase()} reading to begin tracking its trend over time.",
                                icon = Icons.Rounded.Straighten,
                                actionLabel = "Add ${activeCustomType.name}",
                                onAction = {
                                    editingCustomEntry = null
                                    showCustomEntrySheet = true
                                }
                            )
                        }
                    }
                } else {
                    items(activeCustomEntries, key = { "ce_${it.id}" }) { entry ->
                        val idx = activeCustomEntries.indexOf(entry)
                        val prev = activeCustomEntries.getOrNull(idx + 1)
                        val delta = prev?.let { Formatters.formatCustomDelta(entry.value - it.value, activeCustomType.unit) }
                        CustomEntryHistoryCard(
                            metric = activeCustomType,
                            entry = entry,
                            delta = delta,
                            onEdit = {
                                editingCustomEntry = entry
                                showCustomEntrySheet = true
                            },
                            onDelete = { deletingCustomEntry = entry },
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 5.dp)
                        )
                    }
                }
            } else {
                // Default Weight & Height History List
                if (measurements.isEmpty()) {
                    item {
                        Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                            BalyaEmptyState(
                                title = "No measurements recorded yet",
                                description = "Log weight and height to track growth against WHO percentiles, or tap '+ Add Custom' above to measure anything else.",
                                icon = Icons.Rounded.Straighten,
                                actionLabel = "Record Measurement",
                                onAction = {
                                    editingMeasurement = null
                                    showMeasurementSheet = true
                                }
                            )
                        }
                    }
                } else {
                    items(measurements, key = { it.id }) { item ->
                        val idx = measurements.indexOf(item)
                        val prev = measurements.getOrNull(idx + 1)
                        MeasurementHistoryCard(
                            item = item,
                            previous = prev,
                            onEdit = {
                                editingMeasurement = item
                                showMeasurementSheet = true
                            },
                            onDelete = { deletingMeasurement = item },
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                if (activeCustomType != null) {
                    editingCustomEntry = null
                    showCustomEntrySheet = true
                } else {
                    editingMeasurement = null
                    showMeasurementSheet = true
                }
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 100.dp)
                .testTag("add_measurement_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add measurement")
        }
    }

    // Standard Weight / Height Editor Sheet
    if (showMeasurementSheet) {
        MeasurementEditorSheet(
            initial = editingMeasurement,
            onDismiss = { showMeasurementSheet = false },
            onSave = {
                viewModel.saveMeasurement(it)
                showMeasurementSheet = false
            }
        )
    }

    // Create New Custom Measurement Type Dialog
    if (showCreateCustomMetricDialog) {
        CreateCustomMetricDialog(
            onDismiss = { showCreateCustomMetricDialog = false },
            onCreate = { name, unit ->
                viewModel.saveCustomMetricType(name, unit) { newId ->
                    selectedTab = SelectedMeasureTab.Custom(newId)
                }
                showCreateCustomMetricDialog = false
            }
        )
    }

    // Add/Edit Custom Metric Value Sheet
    if (showCustomEntrySheet && activeCustomType != null) {
        CustomEntryEditorSheet(
            metric = activeCustomType,
            initial = editingCustomEntry,
            onDismiss = { showCustomEntrySheet = false },
            onSave = { entry ->
                viewModel.saveCustomMetricEntry(entry, activeCustomType.name)
                showCustomEntrySheet = false
            }
        )
    }

    // Delete Confirmations
    deletingMeasurement?.let { target ->
        ConfirmDeleteDialog(
            title = "Delete measurement?",
            message = "This measurement from ${Formatters.formatDate(target.timestamp)} will be permanently removed.",
            onConfirm = {
                viewModel.deleteMeasurement(target)
                deletingMeasurement = null
            },
            onDismiss = { deletingMeasurement = null }
        )
    }

    deletingCustomEntry?.let { target ->
        ConfirmDeleteDialog(
            title = "Delete entry?",
            message = "Remove this reading from ${Formatters.formatDate(target.timestamp)}?",
            onConfirm = {
                viewModel.deleteCustomMetricEntry(target)
                deletingCustomEntry = null
            },
            onDismiss = { deletingCustomEntry = null }
        )
    }

    deletingCustomMetricType?.let { target ->
        ConfirmDeleteDialog(
            title = "Remove \"${target.name}\"?",
            message = "This removes the custom measurement and all of its recorded history.",
            onConfirm = {
                viewModel.deleteCustomMetricType(target)
                deletingCustomMetricType = null
                selectedTab = SelectedMeasureTab.Weight
            },
            onDismiss = { deletingCustomMetricType = null }
        )
    }
}

@Composable
private fun GrowthTrendChartCanvas(
    whoMetric: GrowthMetric?,
    gender: String,
    dobMillis: Long?,
    points: List<Pair<Long, Double>>,
    showWhoBands: Boolean,
    modifier: Modifier = Modifier
) {
    val curves = remember(whoMetric, gender) {
        whoMetric?.let { WhoGrowthReference.referenceCurves(it, gender) }.orEmpty()
    }
    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLowest
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    val bandOuterColor = primaryColor.copy(alpha = 0.11f)
    val bandInnerColor = primaryColor.copy(alpha = 0.18f)
    val medianColor = AccentTerracotta.copy(alpha = 0.8f)

    val babyCoords = remember(points, dobMillis, showWhoBands) {
        if (points.isEmpty()) emptyList()
        else if (showWhoBands && dobMillis != null) {
            points.map { (ts, v) ->
                Formatters.ageInMonths(dobMillis, ts).coerceIn(0.0, 24.0) to v
            }
        } else if (points.size == 1) {
            listOf(6.0 to points.first().second)
        } else {
            val minT = points.first().first
            val span = (points.last().first - minT).coerceAtLeast(1L).toDouble()
            points.map { (ts, v) ->
                ((ts - minT) / span * 12.0) to v
            }
        }
    }

    val maxMonth = remember(babyCoords, showWhoBands) {
        if (!showWhoBands) 12.0
        else {
            val maxBaby = babyCoords.maxOfOrNull { it.first } ?: 6.0
            when {
                maxBaby <= 6.0 -> 12.0
                maxBaby <= 12.0 -> 15.0
                maxBaby <= 18.0 -> 21.0
                else -> 24.0
            }
        }
    }

    val visibleCurves = remember(curves, maxMonth) {
        curves.filter { it.month <= maxMonth + 3 }
    }

    val minVal = remember(visibleCurves, babyCoords, showWhoBands) {
        val whoMin = if (showWhoBands && visibleCurves.isNotEmpty()) visibleCurves.minOf { it.p3 } else Double.MAX_VALUE
        val babyMin = babyCoords.minOfOrNull { it.second } ?: if (whoMin < Double.MAX_VALUE) whoMin else 0.0
        floor(minOf(whoMin, babyMin) - 0.5).coerceAtLeast(0.0)
    }

    val maxVal = remember(visibleCurves, babyCoords, showWhoBands) {
        val whoMax = if (showWhoBands && visibleCurves.isNotEmpty()) visibleCurves.maxOf { it.p97 } else Double.MIN_VALUE
        val babyMax = babyCoords.maxOfOrNull { it.second } ?: if (whoMax > Double.MIN_VALUE) whoMax else 10.0
        ceil(maxOf(whoMax, babyMax) + 0.5).coerceAtLeast(minVal + 2.0)
    }

    Box(modifier = modifier) {
        Row(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(bottom = 20.dp, end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text("${maxVal.toInt()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${((maxVal + minVal) / 2.0).toInt()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${minVal.toInt()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Canvas(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    val w = size.width
                    val h = size.height
                    val padY = 8.dp.toPx()
                    val usableH = (h - padY * 2).coerceAtLeast(1f)

                    fun mapX(xVal: Double): Float = ((xVal / maxMonth).coerceIn(0.0, 1.0) * w).toFloat()
                    fun mapY(value: Double): Float {
                        val norm = ((value - minVal) / (maxVal - minVal)).coerceIn(0.0, 1.0)
                        return (h - padY - norm * usableH).toFloat()
                    }

                    for (i in 0..3) {
                        val y = padY + usableH * (i / 3f)
                        drawLine(color = gridColor, start = Offset(0f, y), end = Offset(w, y), strokeWidth = 1.dp.toPx())
                    }

                    if (showWhoBands && visibleCurves.size >= 2) {
                        fun drawBand(
                            upper: (com.example.data.who.WhoPercentileRow) -> Double,
                            lower: (com.example.data.who.WhoPercentileRow) -> Double,
                            fill: Color
                        ) {
                            val path = Path()
                            visibleCurves.forEachIndexed { i, row ->
                                val x = mapX(row.month.toDouble())
                                val y = mapY(upper(row))
                                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            visibleCurves.asReversed().forEach { row ->
                                path.lineTo(mapX(row.month.toDouble()), mapY(lower(row)))
                            }
                            path.close()
                            drawPath(path = path, color = fill)
                        }

                        drawBand({ it.p97 }, { it.p3 }, bandOuterColor)
                        drawBand({ it.p85 }, { it.p15 }, bandInnerColor)

                        val medianPath = Path()
                        visibleCurves.forEachIndexed { i, row ->
                            val x = mapX(row.month.toDouble())
                            val y = mapY(row.p50)
                            if (i == 0) medianPath.moveTo(x, y) else medianPath.lineTo(x, y)
                        }
                        drawPath(
                            path = medianPath,
                            color = medianColor,
                            style = Stroke(
                                width = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                            )
                        )
                    }

                    if (babyCoords.size >= 2) {
                        val babyPath = Path()
                        babyCoords.forEachIndexed { i, (xVal, v) ->
                            val x = mapX(xVal)
                            val y = mapY(v)
                            if (i == 0) babyPath.moveTo(x, y) else babyPath.lineTo(x, y)
                        }
                        drawPath(
                            path = babyPath,
                            color = primaryColor,
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    babyCoords.forEach { (xVal, v) ->
                        val cx = mapX(xVal)
                        val cy = mapY(v)
                        drawCircle(color = surfaceColor, radius = 6.dp.toPx(), center = Offset(cx, cy))
                        drawCircle(color = primaryColor, radius = 4.dp.toPx(), center = Offset(cx, cy))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (showWhoBands) {
                        Text("0m", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${(maxMonth / 2).toInt()}m", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${maxMonth.toInt()}m", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else if (points.size >= 2) {
                        Text(Formatters.formatShortDate(points.first().first), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(Formatters.formatShortDate(points.last().first), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else if (points.size == 1) {
                        Spacer(Modifier.width(1.dp))
                        Text(Formatters.formatShortDate(points.first().first), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(1.dp))
                    } else {
                        Text("Add entries to view trend", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MeasurementHistoryCard(
    item: MeasurementEntity,
    previous: MeasurementEntity?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    BalyaCard(modifier = modifier.fillMaxWidth(), cornerRadius = 18.dp) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(Formatters.formatDate(item.timestamp), style = MaterialTheme.typography.titleSmall)
                    Text(Formatters.formatTime(item.timestamp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit measurement", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete measurement", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(19.dp))
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item.weightKg?.let { w ->
                    val delta = previous?.weightKg?.let { Formatters.formatWeightDelta(w - it) }
                    MetricPill(
                        label = "Weight",
                        value = Formatters.formatWeight(w),
                        delta = delta,
                        tint = AccentSage,
                        modifier = Modifier.weight(1f)
                    )
                }
                item.heightCm?.let { h ->
                    val delta = previous?.heightCm?.let { Formatters.formatLengthDelta(h - it) }
                    MetricPill(
                        label = "Height",
                        value = Formatters.formatLength(h),
                        delta = delta,
                        tint = AccentTerracotta,
                        modifier = Modifier.weight(1f)
                    )
                }
                // Preserve display of any legacy head circumference readings if present in old records
                item.headCircumferenceCm?.let { hc ->
                    val delta = previous?.headCircumferenceCm?.let { Formatters.formatLengthDelta(hc - it) }
                    MetricPill(
                        label = "Head",
                        value = Formatters.formatLength(hc),
                        delta = delta,
                        tint = AccentSlateBlue,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (item.notes.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(item.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun CustomEntryHistoryCard(
    metric: CustomMetricTypeEntity,
    entry: CustomMetricEntryEntity,
    delta: String?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    BalyaCard(modifier = modifier.fillMaxWidth(), cornerRadius = 18.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = Formatters.formatCustomValue(entry.value, metric.unit),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!delta.isNullOrBlank()) {
                        Surface(
                            color = AccentSlateBlue.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = delta,
                                style = MaterialTheme.typography.labelSmall,
                                color = AccentSlateBlue,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = Formatters.formatDateTime(entry.timestamp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (entry.notes.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = entry.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Rounded.Edit, contentDescription = "Edit reading", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete reading", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(19.dp))
            }
        }
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    delta: String?,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = tint.copy(alpha = 0.1f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
            if (!delta.isNullOrBlank()) {
                Text(delta, style = MaterialTheme.typography.labelSmall, color = tint)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MeasurementEditorSheet(
    initial: MeasurementEntity?,
    onDismiss: () -> Unit,
    onSave: (MeasurementEntity) -> Unit
) {
    var timestamp by remember { mutableLongStateOf(initial?.timestamp ?: System.currentTimeMillis()) }
    var weightText by remember { mutableStateOf(initial?.weightKg?.toString().orEmpty()) }
    var heightText by remember { mutableStateOf(initial?.heightCm?.toString().orEmpty()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initial == null) "Add Measurement" else "Edit Measurement",
                style = MaterialTheme.typography.headlineMedium
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BalyaDateField(
                    label = "Date",
                    selectedMillis = timestamp,
                    onDateSelected = { timestamp = it },
                    modifier = Modifier.weight(1f)
                )
                BalyaTimeField(
                    label = "Time",
                    timeMillis = timestamp,
                    onTimeSelected = { hour, minute ->
                        val cal = Calendar.getInstance().apply {
                            timeInMillis = timestamp
                            set(Calendar.HOUR_OF_DAY, hour)
                            set(Calendar.MINUTE, minute)
                        }
                        timestamp = cal.timeInMillis
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { weightText = it; errorMsg = null },
                    label = { Text("Weight (kg)") },
                    placeholder = { Text("e.g. 6.45") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("weight_input")
                )
                OutlinedTextField(
                    value = heightText,
                    onValueChange = { heightText = it; errorMsg = null },
                    label = { Text("Height (cm)") },
                    placeholder = { Text("e.g. 64.0") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("height_input")
                )
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes") },
                placeholder = { Text("Pediatric checkup, home scale...") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            errorMsg?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Button(
                onClick = {
                    val w = weightText.trim().toDoubleOrNull()
                    val h = heightText.trim().toDoubleOrNull()
                    if (w == null && h == null) {
                        errorMsg = "Please enter weight or height."
                        return@Button
                    }
                    onSave(
                        MeasurementEntity(
                            id = initial?.id ?: 0L,
                            timestamp = timestamp,
                            weightKg = w,
                            heightCm = h,
                            headCircumferenceCm = initial?.headCircumferenceCm,
                            muacCm = initial?.muacCm,
                            temperatureC = initial?.temperatureC,
                            notes = notes.trim()
                        )
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_measurement_button")
            ) {
                Text(if (initial == null) "Save Measurement" else "Update Measurement")
            }
        }
    }
}

@Composable
private fun CreateCustomMetricDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("cm") }
    var error by remember { mutableStateOf<String?>(null) }

    val quickUnits = listOf("cm", "kg", "g", "mm", "°C", "ml", "in")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Custom Measurement", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Track anything you'd like — such as Head Circumference, Chest, Arm (MUAC), Foot Length, or Temperature.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("Measurement Name *") },
                    placeholder = { Text("e.g. Head Circumference, Foot Length") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("custom_metric_name_input")
                )
                OutlinedTextField(
                    value = unit,
                    onValueChange = { unit = it },
                    label = { Text("Unit") },
                    placeholder = { Text("e.g. cm, °C, ml") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("custom_metric_unit_input")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickUnits.forEach { u ->
                        FilterChip(
                            selected = unit.equals(u, ignoreCase = true),
                            onClick = { unit = u },
                            label = { Text(u, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        error = "Please enter a name for this measurement."
                        return@Button
                    }
                    onCreate(name.trim(), unit.trim())
                },
                modifier = Modifier.testTag("confirm_create_custom_metric")
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomEntryEditorSheet(
    metric: CustomMetricTypeEntity,
    initial: CustomMetricEntryEntity?,
    onDismiss: () -> Unit,
    onSave: (CustomMetricEntryEntity) -> Unit
) {
    var timestamp by remember { mutableLongStateOf(initial?.timestamp ?: System.currentTimeMillis()) }
    var valueText by remember { mutableStateOf(initial?.value?.toString().orEmpty()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    val unitSuffix = if (metric.unit.isNotBlank()) " (${metric.unit})" else ""

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initial == null) "Record ${metric.name}" else "Edit ${metric.name}",
                style = MaterialTheme.typography.headlineMedium
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BalyaDateField("Date", timestamp, { timestamp = it }, modifier = Modifier.weight(1f))
                BalyaTimeField(
                    label = "Time",
                    timeMillis = timestamp,
                    onTimeSelected = { h, m ->
                        val cal = Calendar.getInstance().apply {
                            timeInMillis = timestamp
                            set(Calendar.HOUR_OF_DAY, h)
                            set(Calendar.MINUTE, m)
                        }
                        timestamp = cal.timeInMillis
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = valueText,
                onValueChange = { valueText = it; error = null },
                label = { Text("${metric.name}$unitSuffix *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("custom_value_input")
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }

            Button(
                onClick = {
                    val parsed = valueText.trim().toDoubleOrNull()
                    if (parsed == null) {
                        error = "Please enter a valid number."
                        return@Button
                    }
                    onSave(
                        CustomMetricEntryEntity(
                            id = initial?.id ?: 0L,
                            metricTypeId = metric.id,
                            value = parsed,
                            timestamp = timestamp,
                            notes = notes.trim()
                        )
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_custom_entry_button")
            ) {
                Text(if (initial == null) "Save ${metric.name}" else "Update ${metric.name}")
            }
        }
    }
}
