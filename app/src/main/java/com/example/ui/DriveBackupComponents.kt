package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.drive.DriveBackupFileInfo
import com.example.ui.theme.TeaGold
import com.example.ui.theme.TeaGreenDark
import com.example.ui.theme.TeaGreenPrimary
import com.example.viewmodel.DriveBackupUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatBackupDateTime(millis: Long): String {
    if (millis <= 0L) return "Abhi tak nahi hua"
    return SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(millis))
}

@Composable
fun GmailDriveSyncCard(
    userEmail: String,
    userName: String,
    driveState: DriveBackupUiState,
    onBackupNow: () -> Unit,
    onRestoreClick: () -> Unit,
    onToggleAutoBackup: (Boolean) -> Unit,
    onSwitchAccount: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        border = BorderStroke(1.2.dp, TeaGreenPrimary.copy(alpha = 0.30f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top Gmail Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(TeaGreenDark, TeaGreenPrimary)
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.16f),
                        border = BorderStroke(1.5.dp, TeaGold),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.AddToDrive,
                                contentDescription = "Google Drive Backup",
                                tint = TeaGold,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = userName.ifBlank { "Gmail Connected" },
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = userEmail.ifBlank { "Signed in with Gmail" },
                            color = TeaGold,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (driveState.isDriveConnected) "Drive Linked" else "Ready",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Backup Status Summary
                Surface(
                    color = TeaGreenPrimary.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDone,
                                contentDescription = null,
                                tint = TeaGreenPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Last Drive Backup: ${formatBackupDateTime(driveState.lastBackupTimeMillis)}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (driveState.lastBackupSummary.isNotBlank()) {
                            Text(
                                text = driveState.lastBackupSummary,
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = "Aapke Khata, Bills, Party Ledger, Warehouse aur Distributor data ka backup is Gmail ki Google Drive mein save hoga.",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }

                // Auto Backup Switch Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Auto Backup to Gmail Drive",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Bills ya entries update hone par khud Drive backup karein",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                        )
                    }
                    Switch(
                        checked = driveState.autoBackupEnabled,
                        onCheckedChange = onToggleAutoBackup,
                        colors = SwitchDefaults.colors(checkedTrackColor = TeaGreenPrimary)
                    )
                }

                if (driveState.errorMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = driveState.errorMessage,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (driveState.statusMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = driveState.statusMessage,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // Action Buttons: Backup Now & Restore
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onBackupNow,
                        enabled = !driveState.isBusy && !driveState.isCheckingBackups,
                        colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("drive_backup_now_button")
                    ) {
                        if (driveState.isBusy) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Backup Now", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = onRestoreClick,
                        enabled = !driveState.isBusy && !driveState.isCheckingBackups,
                        border = BorderStroke(1.2.dp, TeaGreenPrimary),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TeaGreenPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("drive_restore_button")
                    ) {
                        if (driveState.isCheckingBackups) {
                            CircularProgressIndicator(
                                color = TeaGreenPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Restore Drive", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                    }
                }

                // Switch Gmail / Sign Out Button
                OutlinedButton(
                    onClick = onSwitchAccount,
                    enabled = !driveState.isBusy,
                    border = BorderStroke(1.dp, Color(0xFFDC2626).copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFB91C1C)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("gmail_sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Switch Gmail / Sign Out", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
fun DriveRestorePickerDialog(
    userEmail: String,
    backups: List<DriveBackupFileInfo>,
    isBusy: Boolean,
    onSelectBackup: (DriveBackupFileInfo) -> Unit,
    onDismiss: () -> Unit
) {
    var pendingConfirmFile by remember { mutableStateOf<DriveBackupFileInfo?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Default.CloudDownload,
                contentDescription = null,
                tint = TeaGreenPrimary
            )
        },
        title = {
            Text(
                text = "Restore from Google Drive",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Gmail: $userEmail",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TeaGreenPrimary
                )
                if (backups.isEmpty()) {
                    Text(
                        text = "Is Gmail ki Google Drive mein koi purana Travel Khata backup nahi mila. Pehle purane mobile se 'Backup Now' dabayein.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                    )
                } else {
                    Text(
                        text = "Restore karne ke liye backup select karein:",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                    )
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(backups, key = { it.fileId }) { file ->
                            val sizeKb = (file.sizeBytes / 1024L).coerceAtLeast(1L)
                            Surface(
                                onClick = { pendingConfirmFile = file },
                                shape = RoundedCornerShape(12.dp),
                                color = TeaGreenPrimary.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, TeaGreenPrimary.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Description,
                                        contentDescription = null,
                                        tint = TeaGreenPrimary
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = file.accountEmail.ifBlank { file.name },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${formatBackupDateTime(file.modifiedMillis)} • $sizeKb KB",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.Restore,
                                        contentDescription = "Restore",
                                        tint = TeaGreenPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )

    pendingConfirmFile?.let { file ->
        AlertDialog(
            onDismissRequest = { pendingConfirmFile = null },
            title = { Text("Confirm Backup Restore", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Kya aap '${file.accountEmail}' ka backup (${formatBackupDateTime(file.modifiedMillis)}) restore karna chahte hain? Is mobile ka maujooda data backup wale data se update ho jayega."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingConfirmFile = null
                        onSelectBackup(file)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary)
                ) {
                    Text("Restore Now", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirmFile = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
