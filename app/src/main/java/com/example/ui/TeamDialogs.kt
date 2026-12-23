package com.example.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.TEAM_ENTRY_TYPES
import com.example.data.TEAM_ROLES
import com.example.data.TeamEntry
import com.example.data.TeamMember
import com.example.data.TeamWorkspace
import com.example.ui.theme.TeaGold
import com.example.ui.theme.TeaGreenDark
import com.example.ui.theme.TeaGreenPrimary
import com.example.ui.theme.TeaRed

@Composable
fun AddEditTeamMemberDialog(
    member: TeamMember?,
    onDismiss: () -> Unit,
    onSave: (TeamMember, (Boolean) -> Unit) -> Unit
) {
    var name by remember { mutableStateOf(member?.name ?: "") }
    var role by remember { mutableStateOf(member?.role ?: "Salesman") }
    var phone by remember { mutableStateOf(member?.phone ?: "") }
    var area by remember { mutableStateOf(member?.area ?: "") }
    var dailyTargetText by remember {
        mutableStateOf(if ((member?.dailyTarget ?: 0.0) > 0) member!!.dailyTarget.toLong().toString() else "")
    }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
        ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(TeaGreenDark, TeaGreenPrimary)))
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (member == null) "Add Team Member" else "Edit Team Member",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp
                        )
                        IconButton(onClick = { if (!isSaving) onDismiss() }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }

                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; errorText = null },
                        label = { Text("Full Name") },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("team_member_name_input")
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Role", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(TEAM_ROLES) { r ->
                                FilterChip(
                                    selected = role == r,
                                    onClick = { role = r },
                                    label = { Text(r, fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = TeaGreenPrimary,
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Mobile Number") },
                        leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = area,
                            onValueChange = { area = it },
                            label = { Text("Route / Area") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = dailyTargetText,
                            onValueChange = { dailyTargetText = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Daily Target (Rs)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    errorText?.let { Text(it, color = TeaRed, fontSize = 12.sp) }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onDismiss,
                            enabled = !isSaving,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Cancel") }
                        Button(
                            onClick = {
                                if (name.trim().isEmpty()) {
                                    errorText = "Please enter member name."
                                    return@Button
                                }
                                isSaving = true
                                val updated = (member ?: TeamMember()).copy(
                                    name = name.trim(),
                                    role = role,
                                    phone = phone.trim(),
                                    area = area.trim(),
                                    dailyTarget = dailyTargetText.toDoubleOrNull() ?: 0.0
                                )
                                onSave(updated) { ok ->
                                    isSaving = false
                                    if (ok) onDismiss() else errorText = "Could not save member."
                                }
                            },
                            enabled = !isSaving,
                            colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                            modifier = Modifier.weight(1.2f).heightIn(min = 48.dp).testTag("team_member_save_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save Member", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTeamEntryDialog(
    members: List<TeamMember>,
    onDismiss: () -> Unit,
    onSave: (TeamEntry, (Boolean) -> Unit) -> Unit
) {
    var selectedMember by remember { mutableStateOf(members.firstOrNull()) }
    var memberMenuExpanded by remember { mutableStateOf(false) }
    var entryType by remember { mutableStateOf("SALE") }
    var partyName by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
        ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(TeaGreenDark, TeaGreenPrimary)))
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Add Team Activity", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                        IconButton(onClick = { if (!isSaving) onDismiss() }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }

                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ExposedDropdownMenuBox(
                        expanded = memberMenuExpanded,
                        onExpandedChange = { memberMenuExpanded = !memberMenuExpanded }
                    ) {
                        OutlinedTextField(
                            value = selectedMember?.let { "${it.name} (${it.role})" } ?: "General / Self",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Team Member") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = memberMenuExpanded) },
                            leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = memberMenuExpanded,
                            onDismissRequest = { memberMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("General / Self") },
                                onClick = { selectedMember = null; memberMenuExpanded = false }
                            )
                            members.forEach { m ->
                                DropdownMenuItem(
                                    text = { Text("${m.name} (${m.role})") },
                                    onClick = { selectedMember = m; memberMenuExpanded = false }
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Activity Type", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(TEAM_ENTRY_TYPES) { t ->
                                FilterChip(
                                    selected = entryType == t,
                                    onClick = { entryType = t },
                                    label = { Text(t, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = TeaGreenPrimary,
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = partyName,
                        onValueChange = { partyName = it },
                        label = { Text("Party / Shop Name (optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Amount (Rs)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("team_entry_amount_input")
                    )

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes / Details") },
                        maxLines = 3,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    errorText?.let { Text(it, color = TeaRed, fontSize = 12.sp) }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onDismiss,
                            enabled = !isSaving,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Cancel") }
                        Button(
                            onClick = {
                                val amt = amountText.toDoubleOrNull() ?: 0.0
                                if (entryType in listOf("SALE", "RECOVERY", "CLAIM", "EXPENSE") && amt <= 0.0) {
                                    errorText = "Enter amount in Rs for $entryType."
                                    return@Button
                                }
                                isSaving = true
                                val entry = TeamEntry(
                                    memberId = selectedMember?.id ?: "",
                                    memberName = selectedMember?.name ?: "Self",
                                    entryType = entryType,
                                    partyName = partyName.trim(),
                                    amount = amt,
                                    notes = notes.trim(),
                                    dateMillis = System.currentTimeMillis()
                                )
                                onSave(entry) { ok ->
                                    isSaving = false
                                    if (ok) onDismiss() else errorText = "Failed to save activity."
                                }
                            },
                            enabled = !isSaving,
                            colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                            modifier = Modifier.weight(1.2f).heightIn(min = 48.dp).testTag("team_entry_save_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save Entry", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TeamWorkspaceDialog(
    activeTeamName: String,
    activeJoinCode: String,
    myTeams: List<TeamWorkspace>,
    onCreateTeam: (String, (TeamWorkspace?) -> Unit) -> Unit,
    onJoinTeam: (String, (TeamWorkspace?) -> Unit) -> Unit,
    onSelectWorkspace: (TeamWorkspace?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var newTeamName by remember { mutableStateOf("") }
    var joinCodeInput by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { if (!working) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
        ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(TeaGreenDark, TeaGreenPrimary)))
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Shared Team Code", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                            Text("Sync team across multiple phones", color = TeaGold, fontSize = 11.sp)
                        }
                        IconButton(onClick = { if (!working) onDismiss() }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }

                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (activeJoinCode.isNotBlank()) {
                        Surface(
                            color = TeaGreenPrimary.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, TeaGreenPrimary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Active Team: $activeTeamName", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TeaGreenDark)
                                    Text("Join Code: $activeJoinCode", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = TeaGreenPrimary)
                                }
                                IconButton(
                                    onClick = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, "Join my Travel Khata team '$activeTeamName' using code: $activeJoinCode")
                                        }
                                        context.startActivity(Intent.createChooser(share, "Share Team Code"))
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = "Share Team Code", tint = TeaGreenPrimary)
                                }
                            }
                        }
                    }

                    // Create Team
                    Text("Create New Shared Team", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newTeamName,
                            onValueChange = { newTeamName = it },
                            placeholder = { Text("e.g. City Sales Team") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (newTeamName.trim().isNotEmpty()) {
                                    working = true
                                    onCreateTeam(newTeamName.trim()) {
                                        working = false
                                        newTeamName = ""
                                    }
                                }
                            },
                            enabled = !working && newTeamName.trim().isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Create") }
                    }

                    HorizontalDivider()

                    // Join Team
                    Text("Join Team with Code", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = joinCodeInput,
                            onValueChange = { joinCodeInput = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(16) },
                            placeholder = { Text("6-char code") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (joinCodeInput.length >= 6) {
                                    working = true
                                    onJoinTeam(joinCodeInput) {
                                        working = false
                                        joinCodeInput = ""
                                    }
                                }
                            },
                            enabled = !working && joinCodeInput.length >= 6,
                            colors = ButtonDefaults.buttonColors(containerColor = TeaGreenDark),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("Join") }
                    }

                    HorizontalDivider()

                    Text("Switch Sync Workspace", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Surface(
                        onClick = { onSelectWorkspace(null); onDismiss() },
                        shape = RoundedCornerShape(12.dp),
                        color = if (activeJoinCode.isBlank()) TeaGreenPrimary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, if (activeJoinCode.isBlank()) TeaGreenPrimary else Color.Transparent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Person, contentDescription = null, tint = TeaGreenPrimary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("My Private Cloud Sync", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text("Syncs across your own devices", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                            }
                            if (activeJoinCode.isBlank()) Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = TeaGreenPrimary)
                        }
                    }
                    myTeams.forEach { team ->
                        val selected = team.joinCode == activeJoinCode
                        Surface(
                            onClick = { onSelectWorkspace(team); onDismiss() },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) TeaGreenPrimary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, if (selected) TeaGreenPrimary else Color.Transparent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Surface(shape = CircleShape, color = TeaGreenPrimary.copy(alpha = 0.14f), modifier = Modifier.size(34.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Groups, contentDescription = null, tint = TeaGreenPrimary, modifier = Modifier.size(18.dp))
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(team.teamName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text("Code: ${team.joinCode} • ${team.memberUids.size} user(s)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                                }
                                if (selected) Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = TeaGreenPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}
