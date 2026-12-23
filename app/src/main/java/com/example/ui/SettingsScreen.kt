package com.example.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.*
import com.example.ui.theme.TeaGold
import com.example.ui.theme.TeaGreenDark
import com.example.ui.theme.TeaGreenPrimary
import com.example.ui.theme.TeaRed
import com.example.util.createRsNumberFormat

import com.example.viewmodel.DriveBackupUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    parties: List<Party>,
    items: List<TeaItem>,
    transactions: List<TransactionRecord>,
    userEmail: String = "",
    userName: String = "",
    driveState: DriveBackupUiState = DriveBackupUiState(),
    onBackupToDrive: () -> Unit = {},
    onRestoreFromDrive: () -> Unit = {},
    onToggleAutoBackup: (Boolean) -> Unit = {},
    onSwitchAccount: () -> Unit = {}
) {
    val context = LocalContext.current
    val currencyFormat = remember { createRsNumberFormat() }
    val profileManager = remember { DistributionProfileManager(context) }

    var currentProfile by remember { mutableStateOf(profileManager.getProfile()) }
    var editName by remember { mutableStateOf(currentProfile.name) }
    var editAddress by remember { mutableStateOf(currentProfile.address) }
    var editCity by remember { mutableStateOf(currentProfile.city) }
    var editMobile1 by remember { mutableStateOf(currentProfile.mobile1) }
    var editMobile2 by remember { mutableStateOf(currentProfile.mobile2) }
    var savedMessage by remember { mutableStateOf(false) }

    LaunchedEffect(driveState.restoreVersion) {
        if (driveState.restoreVersion > 0) {
            val reloaded = profileManager.getProfile()
            currentProfile = reloaded
            editName = reloaded.name
            editAddress = reloaded.address
            editCity = reloaded.city
            editMobile1 = reloaded.mobile1
            editMobile2 = reloaded.mobile2
        }
    }

    fun saveChanges() {
        profileManager.removeLogo()
        val updated = DistributionProfile(
            name = editName,
            address = editAddress,
            city = editCity,
            mobile1 = editMobile1,
            mobile2 = editMobile2,
            logoPath = ""
        )
        profileManager.saveProfile(updated)
        currentProfile = updated
        savedMessage = true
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

            // 1B. Gmail Account & Google Drive Backup Card
            item {
                GmailDriveSyncCard(
                    userEmail = userEmail,
                    userName = userName,
                    driveState = driveState,
                    onBackupNow = onBackupToDrive,
                    onRestoreClick = onRestoreFromDrive,
                    onToggleAutoBackup = onToggleAutoBackup,
                    onSwitchAccount = onSwitchAccount
                )
            }

            // 2. Distribution Profile Card (no distributor logo picker)
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)),
                    shape = RoundedCornerShape(20.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    border = BorderStroke(1.dp, TeaGreenPrimary.copy(alpha = 0.22f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Clean Profile Title Banner
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            TeaGreenPrimary.copy(alpha = 0.14f),
                                            TeaGold.copy(alpha = 0.08f)
                                        )
                                    )
                                )
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = editName.ifBlank { "Your Company Name" },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subLine = listOf(editCity, editMobile1).filter { it.isNotBlank() }.joinToString("  •  ")
                                if (subLine.isNotBlank()) {
                                    Text(
                                        text = subLine,
                                        fontSize = 12.sp,
                                        color = TeaGreenPrimary,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = TeaGreenPrimary.copy(alpha = 0.14f))

                        // Editable Business Fields
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.Badge, contentDescription = null, tint = TeaGreenPrimary, modifier = Modifier.size(20.dp))
                                Text(
                                    text = "Distribution Profile",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = TeaGreenPrimary
                                )
                            }

                            OutlinedTextField(
                                value = editName,
                                onValueChange = { editName = it },
                                label = { Text("Company Name") },
                                leadingIcon = { Icon(Icons.Default.Business, contentDescription = null, tint = TeaGreenPrimary) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = editAddress,
                                onValueChange = { editAddress = it },
                                label = { Text("Address") },
                                leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null, tint = TeaGreenPrimary) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = editCity,
                                onValueChange = { editCity = it },
                                label = { Text("City") },
                                leadingIcon = { Icon(Icons.Default.LocationCity, contentDescription = null, tint = TeaGreenPrimary) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = editMobile1,
                                    onValueChange = { editMobile1 = it },
                                    label = { Text("Mobile 1") },
                                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = TeaGreenPrimary) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = editMobile2,
                                    onValueChange = { editMobile2 = it },
                                    label = { Text("Mobile 2") },
                                    leadingIcon = { Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = TeaGreenPrimary) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Button(
                                onClick = { saveChanges() },
                                colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("save_distribution_profile_button")
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Save Distribution Profile", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }

                            if (savedMessage) {
                                Surface(
                                    color = TeaGreenPrimary.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Distribution profile & logo saved!",
                                        color = TeaGreenPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                                LaunchedEffect(savedMessage) {
                                    kotlinx.coroutines.delay(3000)
                                    savedMessage = false
                                }
                            }
                        }
                    }
                }
            }

            // 3. App & Backup Info
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CloudSync, contentDescription = null, tint = TeaGreenPrimary, modifier = Modifier.size(30.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(text = "${currentProfile.name} Ledger", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text(text = "Offline Room Database • Instant Backup", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = { shareLedgerBackup() },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Export / Share Ledger Backup", fontWeight = FontWeight.Bold)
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
                        GuideStep(number = "1", title = "Distribution Logo & Setup", desc = "Add your distribution logo, name, address, city, and mobile numbers above — they appear on every bill and PDF.")
                        GuideStep(number = "2", title = "Warehouse (CTN/PKT/BDL/KGS)", desc = "Set separate KGS for CTN, PKT, and BDL. Packet price automatically calculates Carton price.")
                        GuideStep(number = "3", title = "Distributor Ledger", desc = "View complete Ledger, Daily, Weekly, Monthly Sale, and Recovery entries in Rs.")
                        GuideStep(number = "4", title = "Reports & PDF Export", desc = "Download, share, and print Party Ledger, Stock, Purchase, and Invoice PDFs.")
                    }
                }
            }
        }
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
