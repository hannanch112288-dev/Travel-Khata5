package com.example.ui

import android.app.Activity
import android.content.Intent
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Party
import com.example.ui.theme.TeaGold
import com.example.ui.theme.TeaGreen
import com.example.ui.theme.TeaGreenPrimary
import com.example.ui.theme.TeaRed
import com.example.util.createRsNumberFormat
import java.text.NumberFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartiesScreen(
    parties: List<Party>,
    onSaveParty: (Party, (Boolean) -> Unit) -> Unit,
    onDeleteParty: (String) -> Unit
) {
    val currencyFormat = remember { createRsNumberFormat() }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingParty by remember { mutableStateOf<Party?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    val filteredParties = parties.filter {
        it.name.contains(searchQuery, ignoreCase = true) || it.phone.contains(searchQuery)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Parties & Mobile Contacts", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f))
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingParty = null
                    showAddDialog = true
                },
                containerColor = TeaGreenPrimary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = "Add Party")
            }
        },
        containerColor = Color.Transparent
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search party by name or mobile...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                ),
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                singleLine = true
            )

            if (filteredParties.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No parties found. Tap '+' to add a customer or distributor.", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredParties) { party ->
                        PartyCard(
                            party = party,
                            currencyFormat = currencyFormat,
                            onEdit = {
                                editingParty = party
                                showAddDialog = true
                            },
                            onDelete = { onDeleteParty(party.id) }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddEditPartyDialog(
            party = editingParty,
            onDismiss = { showAddDialog = false },
            onSave = { party ->
                onSaveParty(party) { success ->
                    if (success) showAddDialog = false
                }
            }
        )
    }
}

@Composable
fun PartyCard(party: Party, currencyFormat: NumberFormat, onEdit: () -> Unit, onDelete: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = party.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        color = TeaGreenPrimary.copy(alpha = 0.15f),
                        shape = MaterialTheme.shapes.extraSmall
                    ) {
                        Text(
                            text = party.partyType,
                            fontSize = 10.sp,
                            color = TeaGreenPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(14.sp.value.dp), tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = party.phone.ifBlank { "No phone" }, fontSize = 13.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f))
                    Spacer(modifier = Modifier.width(12.dp))
                    Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(14.sp.value.dp), tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = party.address.ifBlank { "No address" }, fontSize = 13.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f), maxLines = 1)
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                val balText = if (party.currentBalance >= 0) {
                    "Advance/Due: ${currencyFormat.format(party.currentBalance)}"
                } else {
                    "Payable: ${currencyFormat.format(-party.currentBalance)}"
                }
                Text(
                    text = balText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = if (party.currentBalance >= 0) TeaGreen else TeaRed
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit", tint = TeaGreenPrimary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = TeaRed, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun AddEditPartyDialog(party: Party?, onDismiss: () -> Unit, onSave: (Party) -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(party?.name ?: "") }
    var phone by remember { mutableStateOf(party?.phone ?: "") }
    var address by remember { mutableStateOf(party?.address ?: "") }
    var partyType by remember { mutableStateOf(party?.partyType ?: "Distributor") }
    var openingBalance by remember { mutableStateOf(party?.openingBalance?.toString() ?: "0.0") }
    var contactMessage by remember { mutableStateOf<String?>(null) }

    // Zero-permission system contact picker: returns both name and phone for the chosen contact only
    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val contactUri = result.data?.data ?: return@rememberLauncherForActivityResult
            try {
                val projection = arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                )
                context.contentResolver.query(contactUri, projection, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                        val phoneIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                        val pickedName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                        val pickedPhone = if (phoneIdx >= 0) cursor.getString(phoneIdx).orEmpty() else ""
                        if (pickedName.isNotBlank()) name = pickedName
                        if (pickedPhone.isNotBlank()) phone = pickedPhone
                        contactMessage = if (pickedName.isNotBlank() || pickedPhone.isNotBlank()) {
                            "Contact imported: $pickedName"
                        } else {
                            "Selected contact has no name or number."
                        }
                    }
                }
            } catch (e: Exception) {
                contactMessage = "Could not read contact details."
            }
        }
    }

    fun launchContactPicker() {
        try {
            val pickIntent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
            contactPickerLauncher.launch(pickIntent)
        } catch (e: Exception) {
            contactMessage = "No Contacts app available on this device."
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (party == null) "Add New Party / Customer" else "Edit Party", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(
                    onClick = { launchContactPicker() },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = TeaGreenPrimary.copy(alpha = 0.14f),
                        contentColor = TeaGreenPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("pick_mobile_contact_button")
                ) {
                    Icon(Icons.Default.Contacts, contentDescription = "Pick from Mobile Contacts", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Pick from Mobile Contacts", fontWeight = FontWeight.SemiBold)
                }

                if (contactMessage != null) {
                    Text(
                        text = contactMessage!!,
                        fontSize = 11.sp,
                        color = TeaGreenPrimary,
                        fontWeight = FontWeight.Medium
                    )
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Party Name / Shop Name *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("party_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Mobile Contact Number") },
                    trailingIcon = {
                        IconButton(onClick = { launchContactPicker() }) {
                            Icon(
                                Icons.Default.Contacts,
                                contentDescription = "Select contact number from phone",
                                tint = TeaGreenPrimary
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("party_phone_input")
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Address / Area") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = openingBalance,
                    onValueChange = { openingBalance = it },
                    label = { Text("Opening Balance (Due / Advance)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        val bal = openingBalance.toDoubleOrNull() ?: 0.0
                        onSave(
                            Party(
                                id = party?.id ?: "",
                                name = name.trim(),
                                phone = phone.trim(),
                                address = address.trim(),
                                partyType = partyType,
                                openingBalance = bal,
                                currentBalance = party?.currentBalance ?: bal
                            )
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                modifier = Modifier.testTag("save_party_button")
            ) {
                Text("Save Party")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
