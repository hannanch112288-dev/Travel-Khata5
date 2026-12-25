package com.example.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.*
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.TeaGold
import com.example.ui.theme.TeaGreenDark
import com.example.ui.theme.TeaGreenPrimary
import com.example.util.JsonBackupManager
import com.example.util.JsonBackupPreview
import com.example.util.SoundEffectsManager
import com.example.util.createRsNumberFormat
import com.example.viewmodel.DriveBackupUiState
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    parties: List<Party>,
    items: List<TeaItem>,
    transactions: List<TransactionRecord>,
    userEmail: String = "",
    userName: String = "",
    userId: String = "",
    isSignedIn: Boolean = false,
    themeMode: AppThemeMode = AppThemeMode.LIGHT,
    isDarkTheme: Boolean = false,
    onThemeModeChange: (AppThemeMode) -> Unit = {},
    onOpenTeam: () -> Unit = {},
    driveState: DriveBackupUiState = DriveBackupUiState(),
    onSignInWithGoogle: (() -> Unit, (String) -> Unit) -> Unit = { _, _ -> },
    onBackupToDrive: () -> Unit = {},
    onRestoreFromDrive: () -> Unit = {},
    onToggleAutoBackup: (Boolean) -> Unit = {},
    onSwitchAccount: () -> Unit = {},
    onJsonRestoreComplete: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currencyFormat = remember { createRsNumberFormat() }
    val profileManager = remember { DistributionProfileManager(context) }

    var currentProfile by remember { mutableStateOf(profileManager.getProfile()) }
    var soundEnabled by remember { mutableStateOf(SoundEffectsManager.isSoundEnabled(context)) }
    var isSigningIn by remember { mutableStateOf(false) }
    var signInError by remember { mutableStateOf<String?>(null) }

    var jsonBusy by remember { mutableStateOf(false) }
    var jsonStatusMessage by remember { mutableStateOf<String?>(null) }
    var jsonErrorMessage by remember { mutableStateOf<String?>(null) }
    var pendingImportPreview by remember { mutableStateOf<JsonBackupPreview?>(null) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                jsonBusy = true
                jsonStatusMessage = null
                jsonErrorMessage = null
                val res = JsonBackupManager.exportJsonToUri(
                    context = context,
                    destinationUri = uri,
                    email = userEmail,
                    uid = userId
                )
                jsonBusy = false
                res.onSuccess { summary ->
                    val msg = "JSON backup exported (${summary.formatShort()})"
                    jsonStatusMessage = msg
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }.onFailure { err ->
                    jsonErrorMessage = err.localizedMessage ?: "Failed to export JSON backup"
                }
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                jsonBusy = true
                jsonStatusMessage = null
                jsonErrorMessage = null
                val res = JsonBackupManager.inspectJsonUri(context, uri)
                jsonBusy = false
                res.onSuccess { preview ->
                    pendingImportPreview = preview
                }.onFailure { err ->
                    jsonErrorMessage = err.localizedMessage ?: "Invalid JSON backup file"
                }
            }
        }
    }

    LaunchedEffect(driveState.restoreVersion) {
        if (driveState.restoreVersion > 0) {
            currentProfile = profileManager.getProfile()
        }
    }

    fun shareLedgerBackup() {
        val sb = StringBuilder()
        sb.append("*${currentProfile.name} - LEDGER BACKUP*\n")
        sb.append("Address: ${currentProfile.address}, ${currentProfile.city}\n")
        sb.append("Mobiles: ${currentProfile.mobile1}, ${currentProfile.mobile2}\n\n")
        sb.append("Parties: ${parties.size} | Tea Items: ${items.size} | Bills: ${transactions.size}\n\n")
        sb.append("--- PARTY BALANCES ---\n")
        parties.forEach { p ->
            sb.append("• ${p.name} (${p.phone}): ${currencyFormat.format(p.currentBalance)}\n")
        }
        sb.append("\n--- WAREHOUSE (CTN / PKT / BDL / KGS) ---\n")
        items.forEach { item ->
            sb.append("• ${item.name} [${item.category}]: ${item.stockCtns} CTN, ${item.stockPkts} PKT, ${item.stockBdls} BDL, ${item.stockKgs} KG\n")
        }
        sb.append("\n--- RECENT BILLS ---\n")
        transactions.take(15).forEach { tx ->
            sb.append("• #${tx.invoiceNo} [${tx.type}] ${tx.partyName}: ${currencyFormat.format(tx.totalAmount)} (Paid: ${currencyFormat.format(tx.paidAmount)})\n")
        }

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "${currentProfile.name} Ledger Backup")
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        context.startActivity(Intent.createChooser(intent, "Share Ledger Backup"))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                )
            )
        },
        containerColor = Color.Transparent
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            // 1. Travel Khata Brand Header ABOVE Distribution Profile
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.5.dp, TeaGold.copy(alpha = 0.65f)),
                    color = Color.Transparent,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(TeaGreenDark, TeaGreenPrimary)
                                )
                            )
                            .padding(horizontal = 18.dp, vertical = 16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.bg_bill_logo),
                                contentDescription = "Travel Khata Logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(2.dp, TeaGold, RoundedCornerShape(14.dp))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Travel Khata",
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    letterSpacing = 0.4.sp
                                )
                                Text(
                                    text = "Business Profile & Preferences",
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.82f)
                                )
                            }
                        }
                    }
                }
            }

            // 1B. Google Drive Backup / Sign-In Card
            item {
                if (isSignedIn) {
                    GmailDriveSyncCard(
                        userEmail = userEmail,
                        userName = userName,
                        driveState = driveState,
                        onBackupNow = onBackupToDrive,
                        onRestoreClick = onRestoreFromDrive,
                        onToggleAutoBackup = onToggleAutoBackup,
                        onSwitchAccount = onSwitchAccount
                    )
                } else {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)),
                        shape = RoundedCornerShape(20.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                        border = BorderStroke(1.2.dp, TeaGreenPrimary.copy(alpha = 0.30f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = TeaGreenPrimary.copy(alpha = 0.12f),
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.CloudQueue,
                                            contentDescription = null,
                                            tint = TeaGreenPrimary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Google Drive Backup",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Apne Gmail se connect kar ke Google Drive par backup banayein",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (signInError != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = signInError ?: "",
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            isSigningIn = true
                            signInError = null
                            onSignInWithGoogle(
                                {
                                    isSigningIn = false
                                },
                                { err ->
                                    isSigningIn = false
                                    signInError = err
                                }
                            )
                        },
                        enabled = !isSigningIn,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_google_signin_button")
                    ) {
                        if (isSigningIn) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(Icons.Default.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isSigningIn) "Signing in..." else "Sign in with Google to Backup",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }

    // 1C. Light & Dark Theme Toggle Card
    item {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)),
            shape = RoundedCornerShape(20.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isDarkTheme) Icons.Default.DarkMode else Icons.Default.LightMode,
                                    contentDescription = "Theme Mode",
                                    tint = if (isDarkTheme) TeaGold else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Appearance Theme",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when (themeMode) {
                                    AppThemeMode.DARK -> "Dark Mode • Saved automatically"
                                    AppThemeMode.LIGHT -> "Light Mode • Saved automatically"
                                    AppThemeMode.SYSTEM -> if (isDarkTheme) "Auto (Dark) • Saved automatically" else "Auto (Light) • Saved automatically"
                                },
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = isDarkTheme,
                        onCheckedChange = { checked ->
                            onThemeModeChange(if (checked) AppThemeMode.DARK else AppThemeMode.LIGHT)
                        },
                        modifier = Modifier.testTag("settings_dark_mode_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppThemeMode.entries.forEach { mode ->
                        val selected = themeMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { onThemeModeChange(mode) },
                            label = {
                                Text(
                                    text = when (mode) {
                                        AppThemeMode.LIGHT -> "Light"
                                        AppThemeMode.DARK -> "Dark"
                                        AppThemeMode.SYSTEM -> "Auto"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = when (mode) {
                                        AppThemeMode.LIGHT -> Icons.Default.LightMode
                                        AppThemeMode.DARK -> Icons.Default.DarkMode
                                        AppThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_theme_${mode.name.lowercase()}_chip")
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (soundEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                                    contentDescription = "Sound Effects",
                                    tint = if (soundEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Sound Effects",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (soundEnabled) "Soft chimes on new bills & recovery" else "Muted during bill & recovery saves",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = soundEnabled,
                        onCheckedChange = { checked ->
                            soundEnabled = checked
                            SoundEffectsManager.setSoundEnabled(context, checked)
                            if (checked) {
                                SoundEffectsManager.playPaymentRecovery(context)
                            }
                        },
                        modifier = Modifier.testTag("settings_sound_effects_switch")
                    )
                }

                if (soundEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { SoundEffectsManager.playBillGenerated(context) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_test_bill_sound_button")
                        ) {
                            Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Test Bill", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = { SoundEffectsManager.playPaymentRecovery(context) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_test_recovery_sound_button")
                        ) {
                            Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Test Recovery", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }

    // 2. Team Button Card (replaces Company / Distribution Info in Settings)
    item {
        Surface(
            onClick = onOpenTeam,
            shape = RoundedCornerShape(20.dp),
            shadowElevation = 4.dp,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            border = BorderStroke(1.2.dp, Color(0xFF0F766E).copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_team_button")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                Color(0xFF0F766E).copy(alpha = 0.14f)
                            )
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF0F766E),
                    shadowElevation = 3.dp,
                    modifier = Modifier.size(50.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Groups,
                            contentDescription = "Team",
                            tint = TeaGold,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Team",
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Offline & Online Sync • Members • Visits • Targets",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF0F766E).copy(alpha = 0.15f),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }

    // 3. Full JSON Data Export & Import (Manual Backups & Data Transfers)
    item {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)),
            shape = RoundedCornerShape(20.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.DataObject,
                                contentDescription = "JSON Backup & Transfer",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Full JSON Backup & Transfer",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Export & Import complete data (Shops, Stock, Bills, Distributor Ledger, Team & Info)",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 15.sp
                        )
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Current Data: ${parties.size} Shops • ${items.size} Stock Items • ${transactions.size} Bills & Entries",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }

                if (jsonErrorMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = jsonErrorMessage ?: "",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (jsonStatusMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = jsonStatusMessage ?: "",
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    exportJsonLauncher.launch(JsonBackupManager.defaultBackupFileName())
                                },
                                enabled = !jsonBusy,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_export_json_button")
                            ) {
                                Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Export JSON", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                            }

                            Button(
                                onClick = {
                                    importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                enabled = !jsonBusy,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = TeaGreenDark),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_import_json_button")
                            ) {
                                Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Import JSON", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        jsonBusy = true
                                        jsonErrorMessage = null
                                        val res = JsonBackupManager.createShareableJsonFile(
                                            context = context,
                                            email = userEmail,
                                            uid = userId
                                        )
                                        jsonBusy = false
                                        res.onSuccess { (file, _) ->
                                            JsonBackupManager.launchShareJsonIntent(context, file)
                                        }.onFailure { err ->
                                            jsonErrorMessage = err.localizedMessage ?: "Failed to prepare JSON file"
                                        }
                                    }
                                },
                                enabled = !jsonBusy,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, TeaGreenPrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_share_json_button")
                            ) {
                                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Share JSON File", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = { shareLedgerBackup() },
                                enabled = !jsonBusy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_share_text_backup_button")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Text Summary", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, maxLines = 1)
                            }
                        }

                        if (jsonBusy) {
                            LinearProgressIndicator(
                                color = TeaGreenPrimary,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // 4. Easy Usage Guide
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Help, contentDescription = null, tint = TeaGreenPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Easy Usage Guide", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        GuideStep(number = "1", title = "Distribution Info & Setup", desc = "Add your distribution name, mobile numbers, address, and city — they appear on every bill and PDF.")
                        GuideStep(number = "2", title = "Warehouse (CTN/PKT/BDL/KGS)", desc = "Set separate KGS for CTN, PKT, and BDL. Packet price automatically calculates Carton price.")
                        GuideStep(number = "3", title = "Distributor Ledger", desc = "View complete Ledger, Daily, Weekly, Monthly Sale, and Recovery entries in Rs.")
                        GuideStep(number = "4", title = "JSON Export & Import", desc = "Export a full JSON file to back up or transfer all data safely to another device anytime.")
                    }
                }
            }
        }
    }

    pendingImportPreview?.let { preview ->
        val dateText = if (preview.exportedAtMillis > 0L) {
            SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(preview.exportedAtMillis))
        } else {
            "Unknown date"
        }
        AlertDialog(
            onDismissRequest = { if (!jsonBusy) pendingImportPreview = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.FileUpload,
                    contentDescription = null,
                    tint = TeaGreenPrimary
                )
            },
            title = {
                Text("Confirm JSON Data Import", fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Backup: ${preview.distributionName}",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Exported: $dateText",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                    Surface(
                        color = TeaGreenPrimary.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("• Shops / Parties: ${preview.partiesCount}", fontSize = 12.5.sp)
                            Text("• Warehouse Stock Items: ${preview.teaItemsCount}", fontSize = 12.5.sp)
                            Text("• Bills, Recoveries & Expenses: ${preview.transactionsCount}", fontSize = 12.5.sp)
                            Text(
                                "• Distributor Ledger: ${preview.distPartiesCount} distributors, ${preview.distTransactionsCount} entries",
                                fontSize = 12.5.sp
                            )
                            Text(
                                "• Team Sync: ${preview.teamMembersCount} members, ${preview.teamEntriesCount} entries",
                                fontSize = 12.5.sp
                            )
                            if (preview.companiesCount > 0) {
                                Text("• Companies: ${preview.companiesCount}", fontSize = 12.5.sp)
                            }
                        }
                    }
                    Text(
                        text = "Importing this JSON file will replace the current local data with the backup contents.",
                        fontSize = 12.sp,
                        color = Color(0xFFB45309)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val selectedPreview = preview
                        pendingImportPreview = null
                        scope.launch {
                            jsonBusy = true
                            jsonStatusMessage = null
                            jsonErrorMessage = null
                            val res = JsonBackupManager.restoreFromPreview(context, selectedPreview)
                            jsonBusy = false
                            res.onSuccess { summary ->
                                val short = summary.formatShort()
                                jsonStatusMessage = "JSON data restored! ($short)"
                                onJsonRestoreComplete(short)
                                Toast.makeText(context, "Data imported successfully!", Toast.LENGTH_LONG).show()
                            }.onFailure { err ->
                                jsonErrorMessage = err.localizedMessage ?: "Failed to import JSON backup"
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_json_import_button")
                ) {
                    Text("Import & Restore", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingImportPreview = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun GuideStep(number: String, title: String, desc: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            color = TeaGreenPrimary,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.size(24.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(text = number, color = MaterialTheme.colorScheme.onPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(text = title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(text = desc, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
        }
    }
}
