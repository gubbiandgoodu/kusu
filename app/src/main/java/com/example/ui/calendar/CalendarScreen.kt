package com.example.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.CalendarEventEntity
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.util.Formatters
import com.example.viewmodel.BalyaViewModel
import com.example.viewmodel.CalendarItemCategory
import com.example.viewmodel.UnifiedCalendarItem
import java.util.Calendar

@Composable
fun CalendarScreen(
    viewModel: BalyaViewModel,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val profile by viewModel.babyProfile.collectAsStateWithLifecycle()
    val allItems by viewModel.unifiedCalendarItems.collectAsStateWithLifecycle()

    val todayStart = remember { Formatters.startOfDay(System.currentTimeMillis()) }
    var displayedYear by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.YEAR)) }
    var displayedMonth by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.MONTH)) }
    var selectedDayMillis by remember { mutableLongStateOf(todayStart) }
    var showUpcomingView by remember { mutableStateOf(false) }

    var showAddEventSheet by remember { mutableStateOf(false) }
    var editingEvent by remember { mutableStateOf<CalendarEventEntity?>(null) }
    var deletingEvent by remember { mutableStateOf<CalendarEventEntity?>(null) }

    val itemsByDay = remember(allItems) {
        allItems.groupBy { Formatters.startOfDay(it.dateMillis) }
    }

    val selectedDayItems = remember(itemsByDay, selectedDayMillis) {
        itemsByDay[selectedDayMillis].orEmpty()
    }

    val upcomingItems = remember(allItems, todayStart) {
        allItems.filter { Formatters.startOfDay(it.dateMillis) >= todayStart }.take(30)
    }

    val monthHeaderText = remember(displayedYear, displayedMonth) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, displayedYear)
            set(Calendar.MONTH, displayedMonth)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        Formatters.formatMonthYear(cal.timeInMillis)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 112.dp)
        ) {
            item {
                BalyaTopBar(
                    profilePhotoPath = profile.profilePhotoPath,
                    profileName = profile.name,
                    onOpenProfile = onOpenProfile,
                    onOpenSettings = onOpenSettings
                )
            }

            // Month vs Upcoming Switcher
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !showUpcomingView,
                        onClick = { showUpcomingView = false },
                        label = { Text("Month Grid") },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = showUpcomingView,
                        onClick = { showUpcomingView = true },
                        label = { Text("Upcoming (${upcomingItems.size})") },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(12.dp))
            }

            if (!showUpcomingView) {
                // Monthly Grid Card
                item {
                    BalyaCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        if (displayedMonth == 0) {
                                            displayedMonth = 11
                                            displayedYear -= 1
                                        } else displayedMonth -= 1
                                    }
                                ) {
                                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous month")
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(monthHeaderText, style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.width(6.dp))
                                    TextButton(
                                        onClick = {
                                            val now = Calendar.getInstance()
                                            displayedYear = now.get(Calendar.YEAR)
                                            displayedMonth = now.get(Calendar.MONTH)
                                            selectedDayMillis = todayStart
                                        }
                                    ) {
                                        Text("Today", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        if (displayedMonth == 11) {
                                            displayedMonth = 0
                                            displayedYear += 1
                                        } else displayedMonth += 1
                                    }
                                ) {
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Next month")
                                }
                            }

                            Spacer(Modifier.height(6.dp))

                            // Weekday headers
                            Row(modifier = Modifier.fillMaxWidth()) {
                                listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach { wd ->
                                    Text(
                                        text = wd,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            Spacer(Modifier.height(8.dp))

                            MonthDaysGrid(
                                year = displayedYear,
                                monthZeroBased = displayedMonth,
                                todayStart = todayStart,
                                selectedDayMillis = selectedDayMillis,
                                itemsByDay = itemsByDay,
                                onSelectDay = { selectedDayMillis = it }
                            )

                            Spacer(Modifier.height(10.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            Spacer(Modifier.height(8.dp))

                            // Compact category legend
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                LegendPill("Vaccine", categoryColor(CalendarItemCategory.VACCINATION))
                                LegendPill("Medicine", categoryColor(CalendarItemCategory.MEDICINE))
                                LegendPill("Doctor", categoryColor(CalendarItemCategory.APPOINTMENT))
                                LegendPill("Growth", categoryColor(CalendarItemCategory.MEASUREMENT))
                                LegendPill("Milestone", categoryColor(CalendarItemCategory.MILESTONE))
                            }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                }

                // Selected Day Events Header
                item {
                    Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                        BalyaSectionHeader(
                            title = Formatters.formatDayHeader(selectedDayMillis),
                            actionLabel = "+ Add Event",
                            onActionClick = {
                                editingEvent = null
                                showAddEventSheet = true
                            }
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }

                if (selectedDayItems.isEmpty()) {
                    item {
                        Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                            BalyaEmptyState(
                                title = "No events on this date",
                                description = "Tap '+ Add Event' to record a milestone, appointment, or custom family reminder for ${Formatters.formatDate(selectedDayMillis)}.",
                                icon = Icons.Rounded.EventNote
                            )
                        }
                    }
                } else {
                    items(selectedDayItems, key = { it.id }) { item ->
                        CalendarItemRow(
                            item = item,
                            onEditCustom = { ev -> editingEvent = ev; showAddEventSheet = true },
                            onDeleteCustom = { ev -> deletingEvent = ev },
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                        )
                    }
                }
            } else {
                // Upcoming Events List View
                if (upcomingItems.isEmpty()) {
                    item {
                        Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                            BalyaEmptyState(
                                title = "No upcoming events",
                                description = "Upcoming vaccinations, active medications, follow-up appointments, and custom milestones appear here.",
                                icon = Icons.Rounded.CalendarMonth,
                                actionLabel = "Add Event",
                                onAction = { editingEvent = null; showAddEventSheet = true }
                            )
                        }
                    }
                } else {
                    items(upcomingItems, key = { "up_${it.id}" }) { item ->
                        CalendarItemRow(
                            item = item,
                            showDateBadge = true,
                            onEditCustom = { ev -> editingEvent = ev; showAddEventSheet = true },
                            onDeleteCustom = { ev -> deletingEvent = ev },
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { editingEvent = null; showAddEventSheet = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 100.dp)
                .testTag("add_calendar_event_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add calendar event")
        }
    }

    if (showAddEventSheet) {
        CalendarEventEditorSheet(
            initial = editingEvent,
            defaultDateMillis = selectedDayMillis,
            onDismiss = { showAddEventSheet = false },
            onSave = { viewModel.saveCalendarEvent(it); showAddEventSheet = false }
        )
    }

    deletingEvent?.let { target ->
        ConfirmDeleteDialog(
            title = "Delete event?",
            message = "Remove \"${target.title}\" from your calendar?",
            onConfirm = { viewModel.deleteCalendarEvent(target); deletingEvent = null },
            onDismiss = { deletingEvent = null }
        )
    }
}

@Composable
private fun MonthDaysGrid(
    year: Int,
    monthZeroBased: Int,
    todayStart: Long,
    selectedDayMillis: Long,
    itemsByDay: Map<Long, List<UnifiedCalendarItem>>,
    onSelectDay: (Long) -> Unit
) {
    val firstDayCal = remember(year, monthZeroBased) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val offset = firstDayCal.get(Calendar.DAY_OF_WEEK) - 1 // Sunday = 0
    val daysInMonth = firstDayCal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val totalCells = ((offset + daysInMonth + 6) / 7) * 7

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (week in 0 until (totalCells / 7)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (dow in 0..6) {
                    val cellIdx = week * 7 + dow
                    val dayNum = cellIdx - offset + 1
                    if (dayNum < 1 || dayNum > daysInMonth) {
                        Spacer(modifier = Modifier.weight(1f).height(46.dp))
                    } else {
                        val dayMillis = Formatters.dayKey(year, monthZeroBased, dayNum)
                        val isSelected = dayMillis == selectedDayMillis
                        val isToday = dayMillis == todayStart
                        val dayCategories = itemsByDay[dayMillis]
                            ?.map { it.category }
                            ?.distinct()
                            ?.take(4)
                            .orEmpty()

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    when {
                                        isSelected -> MaterialTheme.colorScheme.primary
                                        isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                        else -> Color.Transparent
                                    }
                                )
                                .clickable { onSelectDay(dayMillis) },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "$dayNum",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(3.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    dayCategories.forEach { cat ->
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(if (isSelected) MaterialTheme.colorScheme.onPrimary else categoryColor(cat))
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendPill(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(3.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CalendarItemRow(
    item: UnifiedCalendarItem,
    showDateBadge: Boolean = false,
    onEditCustom: (CalendarEventEntity) -> Unit,
    onDeleteCustom: (CalendarEventEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = categoryColor(item.category)
    BalyaCard(modifier = modifier.fillMaxWidth(), cornerRadius = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(38.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(tint)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.category.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = tint
                    )
                    if (showDateBadge) {
                        Text(
                            text = " · ${Formatters.formatDate(item.dateMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(item.title, style = MaterialTheme.typography.titleSmall)
                if (item.subtitle.isNotBlank()) {
                    Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item.sourceEvent?.let { ev ->
                IconButton(onClick = { onEditCustom(ev) }) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit event", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { onDeleteCustom(ev) }) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete event", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun categoryColor(cat: CalendarItemCategory): Color = when (cat) {
    CalendarItemCategory.VACCINATION -> AccentSlateBlue
    CalendarItemCategory.MEDICINE -> AccentTerracotta
    CalendarItemCategory.APPOINTMENT -> AccentPlumDust
    CalendarItemCategory.MEASUREMENT -> AccentSage
    CalendarItemCategory.MILESTONE -> AccentAmberOchre
    CalendarItemCategory.CUSTOM -> AccentOliveSoft
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalendarEventEditorSheet(
    initial: CalendarEventEntity?,
    defaultDateMillis: Long,
    onDismiss: () -> Unit,
    onSave: (CalendarEventEntity) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var eventDate by remember { mutableLongStateOf(initial?.eventDateMillis ?: defaultDateMillis) }
    var category by remember { mutableStateOf(initial?.category ?: "MILESTONE") }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(if (initial == null) "Add Calendar Event" else "Edit Event", style = MaterialTheme.typography.headlineMedium)

            OutlinedTextField(
                value = title,
                onValueChange = { title = it; error = null },
                label = { Text("Event Title *") },
                placeholder = { Text("e.g. Naming ceremony, 6-month checkup") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("MILESTONE" to "Milestone", "APPOINTMENT" to "Doctor", "REMINDER" to "Reminder", "CUSTOM" to "Custom").forEach { (k, l) ->
                    FilterChip(selected = category == k, onClick = { category = k }, label = { Text(l, style = MaterialTheme.typography.labelSmall) }, modifier = Modifier.weight(1f))
                }
            }

            BalyaDateField("Event Date", eventDate, { eventDate = it })

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Notes / Details") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

            Button(
                onClick = {
                    if (title.isBlank()) {
                        error = "Please enter an event title."
                        return@Button
                    }
                    onSave(
                        CalendarEventEntity(
                            id = initial?.id ?: 0L,
                            title = title.trim(),
                            description = description.trim(),
                            eventDateMillis = eventDate,
                            category = category,
                            createdAtMillis = initial?.createdAtMillis ?: System.currentTimeMillis()
                        )
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text("Save Event")
            }
        }
    }
}
