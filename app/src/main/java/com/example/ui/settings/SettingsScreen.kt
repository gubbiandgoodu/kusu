package com.example.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.backup.SafRestoreResult
import com.example.ui.components.BalyaCard
import com.example.ui.components.BalyaTopBar
import com.example.ui.theme.DEFAULT_THEME_ACCENT_ARGB
import com.example.ui.theme.THEME_ACCENT_PRESETS
import com.example.ui.theme.ThemeMode
import com.example.util.Formatters
import com.example.viewmodel.BalyaViewModel

@Composable
fun SettingsScreen(
    viewModel: BalyaViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val safBackupState by viewModel.safBackupState.collectAsStateWithLifecycle()
    val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.refreshStorageStats()
    }

    // Dialog states
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var generatedRecoveryCode by remember { mutableStateOf<String?>(null) }
    var showDisablePinDialog by remember { mutableStateOf(false) }
    var restoreCompleteResult by remember { mutableStateOf<SafRestoreResult?>(null) }
    var isProcessingBackup by remember { mutableStateOf(false) }
    var runBackupAfterFolderPick by remember { mutableStateOf(false) }
    var showAccentPicker by remember { mutableStateOf(false) }

    // Zero-Permission SAF Launchers (OpenDocumentTree, CreateDocument, OpenDocument)
    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        val shouldBackupNow = runBackupAfterFolderPick
        runBackupAfterFolderPick = false
        if (treeUri != null) {
            isProcessingBackup = true
            viewModel.selectSafBackupFolder(treeUri, runBackupImmediately = shouldBackupNow) { result ->
                isProcessingBackup = false
                result.onSuccess { msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        err.message ?: "Could not configure backup folder",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            isProcessingBackup = true
            viewModel.exportSafJsonBackup(uri) { result ->
                isProcessingBackup = false
                result.onSuccess { summary ->
                    Toast.makeText(
                        context,
                        "Exported ${summary.itemCount} items to ${summary.fileName}",
                        Toast.LENGTH_LONG
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Export failed", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val restoreJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isProcessingBackup = true
            viewModel.restoreSafJsonBackup(uri) { result ->
                isProcessingBackup = false
                result.onSuccess { summary ->
                    restoreCompleteResult = summary
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Restore failed", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    fun launchFolderPicker(backupImmediatelyAfter: Boolean) {
        try {
            runBackupAfterFolderPick = backupImmediatelyAfter
            viewModel.suppressNextAppLockForExternalPicker()
            folderPickerLauncher.launch(null)
        } catch (e: Exception) {
            runBackupAfterFolderPick = false
            Toast.makeText(context, "Unable to open folder picker on this device.", Toast.LENGTH_LONG).show()
        }
    }

    fun launchExportPicker() {
        try {
            viewModel.suppressNextAppLockForExternalPicker()
            exportJsonLauncher.launch(viewModel.defaultSafExportFileName())
        } catch (e: Exception) {
            Toast.makeText(context, "Unable to open file saver on this device.", Toast.LENGTH_LONG).show()
        }
    }

    fun launchRestorePicker() {
        try {
            viewModel.suppressNextAppLockForExternalPicker()
            restoreJsonLauncher.launch(
                arrayOf("application/json", "text/plain", "text/*", "application/octet-stream")
            )
        } catch (e: Exception) {
            Toast.makeText(context, "Unable to open file picker on this device.", Toast.LENGTH_LONG).show()
        }
    }

    // Permission Launchers
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.setNotificationsEnabled(granted)
        if (!granted) viewModel.emitMessage("Notification permission denied")
    }

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasLocationPermission = grants.values.any { it }
        viewModel.setLocationTagging(hasLocationPermission)
        if (!hasLocationPermission) viewModel.emitMessage("Location permission denied")
    }

    val biometricAvailable = remember(context) {
        val bm = BiometricManager.from(context)
        bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 80.dp)
    ) {
        item {
            BalyaTopBar(
                onNavigateBack = onNavigateBack
            )
        }

        // 1. SECURITY SECTION
        item {
            SettingsSectionTitle("Security & Privacy", Icons.Rounded.Lock)
            BalyaCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingsSwitchRow(
                        title = "PIN App Lock",
                        subtitle = if (settings.pinLockEnabled) "Protected with Keystore-encrypted PIN" else "Lock Kusu with a 4–6 digit PIN",
                        checked = settings.pinLockEnabled,
                        onCheckedChange = { enable ->
                            if (enable) showPinSetupDialog = true
                            else showDisablePinDialog = true
                        }
                    )

                    if (settings.pinLockEnabled) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        SettingsSwitchRow(
                            title = "Fingerprint / Biometric Unlock",
                            subtitle = if (biometricAvailable) "Use device biometrics alongside PIN" else "No enrolled biometrics detected on this device",
                            checked = settings.biometricEnabled,
                            enabled = biometricAvailable,
                            onCheckedChange = { viewModel.setBiometricEnabled(it) }
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        Text("Auto-Lock Delay", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0 to "Instant", 60 to "1 min", 300 to "5 min", 900 to "15 min").forEach { (secs, lbl) ->
                                FilterChip(
                                    selected = settings.autoLockSeconds == secs,
                                    onClick = { viewModel.setAutoLockSeconds(secs) },
                                    label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { showPinSetupDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) { Text("Change PIN") }
                            FilledTonalButton(
                                onClick = { viewModel.lockNow() },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) { Text("Lock Now") }
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        // 2. BACKUP & RESTORE SECTION (Zero-Permission SAF + DocumentFile)
        item {
            SettingsSectionTitle("Backup & Restore", Icons.Rounded.Backup)
            BalyaCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Local Offline Backup",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Text(
                                text = "Daily Default",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Clickable Backup Folder row
                    Surface(
                        onClick = { launchFolderPicker(backupImmediatelyAfter = true) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_backup_folder_row")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Backup Folder",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = safBackupState.folderName ?: "No folder selected",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            FilledTonalButton(
                                onClick = { launchFolderPicker(backupImmediatelyAfter = true) },
                                enabled = !isProcessingBackup,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 38.dp)
                                    .testTag("choose_backup_folder_button")
                            ) {
                                Text(
                                    text = if (safBackupState.hasFolder) "Change" else "Choose",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }

                    // Last Backup Timestamp row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Last Backup",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = if (safBackupState.lastBackupTimestamp > 0L) {
                                Formatters.formatDateTime(safBackupState.lastBackupTimestamp)
                            } else {
                                "Pending next auto-backup"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (safBackupState.lastBackupTimestamp > 0L) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Three equal-width side-by-side action buttons: Backup (green), Export (blue), Restore (purple)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (!safBackupState.hasFolder) {
                                    launchFolderPicker(backupImmediatelyAfter = true)
                                } else {
                                    isProcessingBackup = true
                                    viewModel.backupNowToSafFolder { result ->
                                        isProcessingBackup = false
                                        result.onSuccess { summary ->
                                            Toast.makeText(
                                                context,
                                                "Backup saved: ${summary.fileName} (${summary.itemCount} items)",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }.onFailure { err ->
                                            Toast.makeText(
                                                context,
                                                err.message ?: "Backup failed",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                }
                            },
                            enabled = !isProcessingBackup,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF2E7D32),
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("create_backup_button")
                        ) {
                            Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Backup", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }

                        Button(
                            onClick = { launchExportPicker() },
                            enabled = !isProcessingBackup,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF1565C0),
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("export_backup_button")
                        ) {
                            Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Export", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }

                        Button(
                            onClick = { launchRestorePicker() },
                            enabled = !isProcessingBackup,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF6A1B9A),
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("restore_backup_button")
                        ) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Restore", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Separate card for "Prompt backup on app open"
            BalyaCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    SettingsSwitchRow(
                        title = "Prompt backup on app open",
                        subtitle = "Show a quick backup reminder dialog once when launching the app",
                        checked = safBackupState.promptBackupOnOpen,
                        onCheckedChange = { viewModel.setPromptBackupOnOpen(it) }
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        // 3. APPEARANCE & PREFERENCES
        item {
            SettingsSectionTitle("Appearance & Preferences", Icons.Rounded.Palette)
            BalyaCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("App Theme", style = MaterialTheme.typography.titleSmall)
                    val themeRows = remember {
                        listOf(
                            listOf(
                                Triple(ThemeMode.SYSTEM, "System Default", Icons.Rounded.BrightnessAuto),
                                Triple(ThemeMode.LIGHT, "Light", Icons.Rounded.LightMode)
                            ),
                            listOf(
                                Triple(ThemeMode.DARK, "Dark", Icons.Rounded.DarkMode),
                                Triple(ThemeMode.BLACK, "Black", Icons.Rounded.Contrast)
                            )
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        themeRows.forEach { rowModes ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowModes.forEach { (mode, lbl, icon) ->
                                    val isSelected = settings.themeMode == mode
                                    Surface(
                                        onClick = { viewModel.setThemeMode(mode) },
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("theme_mode_${mode.name.lowercase()}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(7.dp))
                                            Text(
                                                text = lbl,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                                else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Theme Accent & Interactive Color Picker
                    val activeAccentArgb = settings.themeAccentArgb ?: DEFAULT_THEME_ACCENT_ARGB
                    val isCustomAccent = THEME_ACCENT_PRESETS.none { it.second == activeAccentArgb }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Theme Accent", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = String.format("#%06X", 0xFFFFFF and activeAccentArgb.toInt()),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = { showAccentPicker = true },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("open_accent_color_picker_button")
                        ) {
                            Icon(Icons.Rounded.Colorize, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Color Picker", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        THEME_ACCENT_PRESETS.forEach { (presetName, argb) ->
                            val swatchColor = Color(argb.toInt())
                            val isSelected = activeAccentArgb == argb
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        viewModel.setThemeAccentArgb(
                                            if (argb == DEFAULT_THEME_ACCENT_ARGB) null else argb
                                        )
                                    }
                                    .testTag("accent_preset_${presetName.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.onSurface
                                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.28f),
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "$presetName selected",
                                            tint = if (swatchColor.luminance() > 0.45f) Color(0xFF1A1917) else Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        CustomAccentSwatchButton(
                            isCustomSelected = isCustomAccent,
                            customColor = Color(activeAccentArgb.toInt()),
                            onClick = { showAccentPicker = true },
                            modifier = Modifier.testTag("custom_accent_swatch_button")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    SettingsSwitchRow(
                        title = "Reminder Notifications",
                        subtitle = "Local offline alerts for vaccinations and medicines",
                        checked = settings.notificationsEnabled,
                        onCheckedChange = { enable ->
                            if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val granted = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.POST_NOTIFICATIONS
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) viewModel.setNotificationsEnabled(true)
                                else notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                viewModel.setNotificationsEnabled(enable)
                            }
                        }
                    )

                    if (settings.notificationsEnabled) {
                        SettingsSwitchRow(
                            title = "Vaccination Due Alerts",
                            subtitle = "Notify at 9:00 AM on scheduled due dates",
                            checked = settings.vaccineRemindersEnabled,
                            onCheckedChange = { viewModel.setVaccineRemindersEnabled(it) }
                        )
                        SettingsSwitchRow(
                            title = "Medication Schedule Alerts",
                            subtitle = "Daily reminders at each medicine's scheduled time",
                            checked = settings.medicineRemindersEnabled,
                            onCheckedChange = { viewModel.setMedicineRemindersEnabled(it) }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    SettingsSwitchRow(
                        title = "Camera Location Tagging",
                        subtitle = if (hasLocationPermission) "Attach GPS location to photos captured in Kusu" else "Location permission not yet granted",
                        checked = settings.locationTaggingEnabled && hasLocationPermission,
                        onCheckedChange = { enable ->
                            if (enable && !hasLocationPermission) {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                        Manifest.permission.ACCESS_FINE_LOCATION
                                    )
                                )
                            } else {
                                viewModel.setLocationTagging(enable)
                            }
                        }
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        // 4. STORAGE MANAGEMENT
        item {
            SettingsSectionTitle("Storage Management", Icons.Rounded.Storage)
            BalyaCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Private Camera Photos (${storageStats.photoCount})", style = MaterialTheme.typography.bodyMedium)
                        Text(Formatters.formatBytes(storageStats.photosSizeBytes), style = MaterialTheme.typography.titleSmall)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Local Health Database", style = MaterialTheme.typography.bodyMedium)
                        Text(Formatters.formatBytes(storageStats.databaseSizeBytes), style = MaterialTheme.typography.titleSmall)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total Offline Storage", style = MaterialTheme.typography.titleSmall)
                        Text(Formatters.formatBytes(storageStats.totalBytes), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = { viewModel.clearTempCache() },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Clear Temporary Cache")
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        // 5. ABOUT KUSU
        item {
            SettingsSectionTitle("About Kusu", Icons.Rounded.Info)
            BalyaCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_kusu_logo),
                            contentDescription = "Kusu logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Column {
                            Text("Kusu", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Version 1.0",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "An offline-first personal baby health, growth, and memories journal built for complete family privacy. All records, measurements, and private photographs remain solely on your device with zero cloud accounts or tracking.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Defaults: Metric Indian conventions (kg, cm, ml, °C, dd MMM yyyy) · WHO 0–24m Growth Standards · IAP India Immunization Reference.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }

    // PIN Setup Dialog
    if (showPinSetupDialog) {
        PinSetupDialog(
            onDismiss = { showPinSetupDialog = false },
            onSavePin = { pin, question, answer ->
                viewModel.setupPinLock(pin, question, answer) { code ->
                    showPinSetupDialog = false
                    generatedRecoveryCode = code
                }
            }
        )
    }

    // Recovery Code Display Dialog
    generatedRecoveryCode?.let { code ->
        AlertDialog(
            onDismissRequest = { generatedRecoveryCode = null },
            title = { Text("Save Your Recovery Code", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Write down this recovery code and keep it somewhere safe. You can use it or your security question if you ever forget your PIN.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = code,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = { generatedRecoveryCode = null }) { Text("I've Saved It") }
            }
        )
    }

    // Disable PIN confirmation
    if (showDisablePinDialog) {
        AlertDialog(
            onDismissRequest = { showDisablePinDialog = false },
            title = { Text("Disable PIN Lock?", style = MaterialTheme.typography.headlineSmall) },
            text = { Text("Kusu will open without asking for a PIN or fingerprint.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.disablePinLock()
                        showDisablePinDialog = false
                    }
                ) { Text("Disable") }
            },
            dismissButton = {
                TextButton(onClick = { showDisablePinDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Restore Complete Confirmation Dialog
    restoreCompleteResult?.let { summary ->
        AlertDialog(
            onDismissRequest = { restoreCompleteResult = null },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = Color(0xFF2E7D32)
                )
            },
            title = { Text("Restore Complete", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Successfully restored ${summary.restoredItemCount} ${if (summary.restoredItemCount == 1) "item" else "items"} from your backup.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (summary.summaryDetail.isNotBlank()) {
                        Text(
                            text = summary.summaryDetail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = { restoreCompleteResult = null }) {
                    Text("Done")
                }
            }
        )
    }

    if (showAccentPicker) {
        AccentColorPickerSheet(
            initialAccentArgb = settings.themeAccentArgb,
            onDismiss = { showAccentPicker = false },
            onApply = { argb ->
                viewModel.setThemeAccentArgb(argb)
                showAccentPicker = false
            }
        )
    }
}

@Composable
private fun SettingsSectionTitle(title: String, icon: ImageVector) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun PinSetupDialog(
    onDismiss: () -> Unit,
    onSavePin: (String, String, String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var question by remember { mutableStateOf("What is your baby's birth hospital or city?") }
    var answer by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set App PIN", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { pin = it; error = null } },
                    label = { Text("PIN (4–6 digits)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { confirmPin = it; error = null } },
                    label = { Text("Confirm PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    label = { Text("Recovery Question") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = answer,
                    onValueChange = { answer = it; error = null },
                    label = { Text("Recovery Answer *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        pin.length < 4 -> error = "PIN must be 4 to 6 digits."
                        pin != confirmPin -> error = "PINs do not match."
                        answer.isBlank() -> error = "Enter a recovery answer in case you forget your PIN."
                        else -> onSavePin(pin, question.trim(), answer.trim())
                    }
                }
            ) { Text("Enable PIN") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
