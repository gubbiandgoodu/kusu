package com.example.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.backup.SafBackupState
import com.example.util.Formatters
import com.example.viewmodel.BalyaViewModel

@Composable
fun StartupBackupDialog(
    backupState: SafBackupState,
    viewModel: BalyaViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var isWorking by remember { mutableStateOf(false) }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            isWorking = true
            viewModel.selectSafBackupFolder(treeUri, runBackupImmediately = true) { result ->
                isWorking = false
                result.onSuccess { msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    onDismiss()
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
            isWorking = true
            viewModel.exportSafJsonBackup(uri) { result ->
                isWorking = false
                result.onSuccess { summary ->
                    Toast.makeText(
                        context,
                        "Exported ${summary.itemCount} items to ${summary.fileName}",
                        Toast.LENGTH_LONG
                    ).show()
                    onDismiss()
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        err.message ?: "Export failed",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isWorking) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Rounded.Backup,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = if (backupState.hasFolder) "Backup Your Data" else "Set Up Local Backup",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (backupState.hasFolder) {
                    Text(
                        text = "Keep a fresh local snapshot of your records in your chosen folder. New backups never overwrite earlier dates.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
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
                                    text = backupState.folderName ?: "Backup Folder",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (backupState.lastBackupTimestamp > 0L) {
                                        "Last backup: ${Formatters.formatDateTime(backupState.lastBackupTimestamp)}"
                                    } else {
                                        "Pending next auto-backup"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Pick any local folder on your phone to enable automatic daily JSON backups that survive app uninstalls — with zero storage permissions.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedButton(
                        onClick = {
                            try {
                                viewModel.suppressNextAppLockForExternalPicker()
                                exportJsonLauncher.launch(viewModel.defaultSafExportFileName())
                            } catch (e: Exception) {
                                Toast.makeText(
                                    context,
                                    "No file picker available on this device.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        enabled = !isWorking,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("startup_export_json_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FileDownload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Export Backup JSON File")
                    }
                }

                // Synced directly with Settings → "Prompt backup on app open"
                val dontPromptChecked = !backupState.promptBackupOnOpen
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isWorking) {
                            viewModel.setPromptBackupOnOpen(dontPromptChecked)
                        }
                        .padding(vertical = 2.dp)
                        .testTag("startup_dont_prompt_checkbox_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = dontPromptChecked,
                        onCheckedChange = { checked ->
                            viewModel.setPromptBackupOnOpen(!checked)
                        },
                        enabled = !isWorking
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Don't prompt on app open (manage in Settings)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            if (backupState.hasFolder) {
                Button(
                    onClick = {
                        isWorking = true
                        viewModel.backupNowToSafFolder { result ->
                            isWorking = false
                            result.onSuccess { summary ->
                                Toast.makeText(
                                    context,
                                    "Backup saved: ${summary.fileName} (${summary.itemCount} items)",
                                    Toast.LENGTH_LONG
                                ).show()
                                onDismiss()
                            }.onFailure { err ->
                                Toast.makeText(
                                    context,
                                    err.message ?: "Backup failed",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    enabled = !isWorking,
                    modifier = Modifier.testTag("startup_backup_now_button")
                ) {
                    Text(if (isWorking) "Backing up..." else "Backup Now")
                }
            } else {
                Button(
                    onClick = {
                        try {
                            viewModel.suppressNextAppLockForExternalPicker()
                            folderPickerLauncher.launch(null)
                        } catch (e: Exception) {
                            Toast.makeText(
                                context,
                                "Unable to open folder picker on this device.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    enabled = !isWorking,
                    modifier = Modifier.testTag("startup_select_folder_button")
                ) {
                    Text(if (isWorking) "Setting up..." else "Select Folder")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isWorking,
                modifier = Modifier.testTag("startup_backup_later_button")
            ) {
                Text("Later")
            }
        }
    )
}
