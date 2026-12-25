package com.example.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.DistributorCompanyManager
import com.example.data.DistributorCompanyProfile
import com.example.data.Party
import com.example.data.TransactionItem
import com.example.data.TransactionRecord
import com.example.ui.theme.TeaGold
import com.example.ui.theme.TeaGreen
import com.example.ui.theme.TeaGreenDark
import com.example.ui.theme.TeaGreenPrimary
import com.example.ui.theme.TeaRed
import com.example.ui.theme.TeaWhatsApp
import com.example.util.ReportPdfGenerator
import com.example.util.WhatsAppShareHelper
import com.example.util.formatInvoiceDate
import com.example.util.formatNumberClean
import com.example.util.formatRs
import java.util.Locale
import java.util.UUID

private val ClaimReasons = listOf("Damage", "Expiry", "Scheme", "Shortage", "Rate Diff", "Other")
private val ClaimAccentColor = Color(0xFFC2410C)
private val GiftAccentColor = Color(0xFF6D28D9)
private val SpecialSchemeAccentColor = Color(0xFF0D9488)

private fun readPickedPhoneContact(context: Context, contactUri: Uri): Pair<String, String>? {
    return runCatching {
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        context.contentResolver.query(contactUri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val phoneIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val pickedName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                val pickedPhone = if (phoneIdx >= 0) cursor.getString(phoneIdx).orEmpty().trim() else ""
                pickedName to pickedPhone
            } else {
                null
            }
        }
    }.getOrNull()
}

private fun formatKgClean(value: Double): String {
    if (value == 0.0) return ""
    return if (value % 1.0 == 0.0) value.toLong().toString()
    else String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
}

/**
 * Simple, direct Distributor Sale entry dialog:
 * Captures Distributor/Party, Invoice No, CTN, KGS, Amount (Rs), Previous Amount (Rs), and optional notes.
 * Also supports a View preview option.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddDistributorSaleDialog(
    parties: List<Party>,
    nextInvoiceNumber: String,
    editingTx: TransactionRecord? = null,
    onRequestAddDistributor: () -> Unit,
    onViewSale: ((TransactionRecord) -> Unit)? = null,
    onDismiss: () -> Unit,
    onSaveSale: (TransactionRecord, (Boolean) -> Unit) -> Unit,
    onDeleteSale: ((TransactionRecord) -> Unit)? = null
) {
    val context = LocalContext.current
    val existingItem = editingTx?.items?.firstOrNull()

    var invoiceNo by remember(editingTx) {
        mutableStateOf(editingTx?.invoiceNo?.ifBlank { nextInvoiceNumber } ?: nextInvoiceNumber)
    }
    var selectedParty by remember(editingTx, parties) {
        mutableStateOf(
            if (editingTx != null) {
                parties.firstOrNull {
                    (editingTx.partyId.isNotBlank() && it.id == editingTx.partyId) ||
                        it.name.equals(editingTx.partyName, ignoreCase = true)
                }
            } else {
                null
            }
        )
    }
    var partyExpanded by remember { mutableStateOf(false) }
    var ctnText by remember(editingTx) {
        val totalCtn = editingTx?.items?.sumOf { it.ctns } ?: 0
        mutableStateOf(if (totalCtn > 0) totalCtn.toString() else "")
    }
    var kgsText by remember(editingTx) {
        val totalKg = editingTx?.items?.sumOf { it.kgs } ?: existingItem?.kgs ?: 0.0
        mutableStateOf(formatKgClean(totalKg))
    }
    var amountText by remember(editingTx) {
        mutableStateOf(
            editingTx?.totalAmount?.takeIf { it > 0.0 }?.let { formatKgClean(it) } ?: ""
        )
    }
    var previousAmountText by remember(editingTx) {
        mutableStateOf(
            editingTx?.previousBalance?.takeIf { it != 0.0 }?.let { formatKgClean(it) } ?: ""
        )
    }
    var notesText by remember(editingTx) { mutableStateOf(editingTx?.notes ?: "") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var localPreviewTx by remember { mutableStateOf<TransactionRecord?>(null) }

    val totalAmount = amountText.toDoubleOrNull() ?: 0.0
    val previousAmount = previousAmountText.toDoubleOrNull() ?: 0.0
    val totalBalance = previousAmount + totalAmount

    fun buildDraftTx(): TransactionRecord {
        val cleanInv = invoiceNo.trim().ifBlank { nextInvoiceNumber }
        val ctns = ctnText.toIntOrNull() ?: 0
        val kgs = kgsText.toDoubleOrNull() ?: 0.0
        val partyId = selectedParty?.id ?: editingTx?.partyId.orEmpty()
        val partyName = selectedParty?.name
            ?: editingTx?.partyName?.ifBlank { "Cash Sale" }
            ?: "Cash Sale"
        val summaryItem = TransactionItem(
            itemId = "dist_sale_stock",
            itemName = "Sale Stock",
            ctns = ctns,
            kgs = kgs,
            unit = if (ctns > 0) "Ctn" else "Kg",
            quantity = if (ctns > 0) ctns.toDouble() else kgs,
            amount = totalAmount
        )
        return TransactionRecord(
            id = editingTx?.id ?: UUID.randomUUID().toString(),
            partyId = partyId,
            partyName = partyName,
            type = "SALE",
            invoiceNo = cleanInv,
            items = listOf(summaryItem),
            subtotal = totalAmount,
            totalAmount = totalAmount,
            paidAmount = editingTx?.paidAmount ?: 0.0,
            previousBalance = previousAmount,
            currentBalance = totalBalance,
            notes = notesText.trim(),
            date = editingTx?.date ?: System.currentTimeMillis()
        )
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, TeaGreen.copy(alpha = 0.30f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(listOf(TeaGreenDark, TeaGreen))
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.18f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.AddShoppingCart,
                                        contentDescription = "Add Sale",
                                        tint = Color.White,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = if (editingTx == null) "Add Sale" else "Edit Sale",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                                Text(
                                    text = formatInvoiceDate(editingTx?.date ?: System.currentTimeMillis()),
                                    fontSize = 11.sp,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                        IconButton(
                            onClick = { if (!isSaving) onDismiss() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color.White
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
                    // Distributor / Party Selector + Quick Add from Contacts
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExposedDropdownMenuBox(
                            expanded = partyExpanded,
                            onExpandedChange = { partyExpanded = !partyExpanded },
                            modifier = Modifier.weight(1f)
                        ) {
                            OutlinedTextField(
                                value = selectedParty?.name
                                    ?: editingTx?.partyName?.takeIf { it.isNotBlank() }
                                    ?: "Cash / General Sale",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Distributor / Party") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = partyExpanded) },
                                leadingIcon = { Icon(Icons.Default.Storefront, contentDescription = null, tint = TeaGreen) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .testTag("dist_sale_party_dropdown")
                            )
                            ExposedDropdownMenu(
                                expanded = partyExpanded,
                                onDismissRequest = { partyExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Cash / General Sale", fontWeight = FontWeight.SemiBold) },
                                    onClick = {
                                        selectedParty = null
                                        if (editingTx == null) previousAmountText = ""
                                        partyExpanded = false
                                    }
                                )
                                parties.forEach { party ->
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(party.name, fontWeight = FontWeight.Medium)
                                                if (party.currentBalance != 0.0) {
                                                    Text(
                                                        formatRs(party.currentBalance),
                                                        fontSize = 11.sp,
                                                        color = if (party.currentBalance > 0) TeaRed else TeaGreen,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                } else if (party.phone.isNotBlank()) {
                                                    Text(
                                                        party.phone,
                                                        fontSize = 11.sp,
                                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                                    )
                                                }
                                            }
                                        },
                                        onClick = {
                                            selectedParty = party
                                            if (editingTx == null || editingTx.partyId != party.id) {
                                                previousAmountText = formatKgClean(party.currentBalance)
                                            }
                                            partyExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        FilledTonalIconButton(
                            onClick = onRequestAddDistributor,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = TeaGreenPrimary.copy(alpha = 0.14f),
                                contentColor = TeaGreenPrimary
                            ),
                            modifier = Modifier
                                .size(50.dp)
                                .testTag("dist_sale_quick_add_distributor_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PersonAdd,
                                contentDescription = "Add Distributor from Contacts"
                            )
                        }
                    }

                    // Invoice No
                    OutlinedTextField(
                        value = invoiceNo,
                        onValueChange = {
                            invoiceNo = it
                            errorText = null
                        },
                        label = { Text("Invoice No *") },
                        placeholder = { Text("e.g. INV-101") },
                        leadingIcon = { Icon(Icons.Default.Receipt, contentDescription = null, tint = TeaGreenPrimary) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dist_sale_invoice_no_input")
                    )

                    // CTN & KGS Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = ctnText,
                            onValueChange = {
                                ctnText = it.filter { ch -> ch.isDigit() }
                                errorText = null
                            },
                            label = { Text("CTN") },
                            placeholder = { Text("0") },
                            leadingIcon = { Icon(Icons.Default.Inventory2, contentDescription = null, tint = TeaGreenPrimary) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dist_sale_ctn_input")
                        )
                        OutlinedTextField(
                            value = kgsText,
                            onValueChange = {
                                kgsText = it.filter { ch -> ch.isDigit() || ch == '.' }
                                errorText = null
                            },
                            label = { Text("KGS") },
                            placeholder = { Text("0.0") },
                            leadingIcon = { Icon(Icons.Default.Scale, contentDescription = null, tint = TeaGreenPrimary) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dist_sale_kgs_input")
                        )
                    }

                    // Sale Amount & Previous Amount Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = {
                                amountText = it.filter { ch -> ch.isDigit() || ch == '.' }
                                errorText = null
                            },
                            label = { Text("Amount (Rs) *") },
                            placeholder = { Text("0") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dist_sale_amount_input")
                        )
                        OutlinedTextField(
                            value = previousAmountText,
                            onValueChange = {
                                previousAmountText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == '-' }
                                errorText = null
                            },
                            label = { Text("Previous (Rs)") },
                            placeholder = { Text("0") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dist_sale_previous_amount_input")
                        )
                    }

                    // Live Balance Preview Strip
                    if (totalAmount > 0.0 || previousAmount != 0.0) {
                        Surface(
                            color = TeaGreen.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(0.8.dp, TeaGreen.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Prev: ${formatRs(previousAmount)}",
                                        fontSize = 10.5.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                                    )
                                    Text(
                                        text = "Sale: ${formatRs(totalAmount)}",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TeaGreenDark
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "Total Balance",
                                        fontSize = 10.5.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                                    )
                                    Text(
                                        text = formatRs(totalBalance),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (totalBalance > 0.0) TeaRed else TeaGreen
                                    )
                                }
                            }
                        }
                    }

                    // Notes
                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        label = { Text("Notes (optional)") },
                        placeholder = { Text("e.g. Route, vehicle, remarks...") },
                        maxLines = 2,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dist_sale_notes_input")
                    )

                    errorText?.let {
                        Text(it, color = TeaRed, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }

                    // View Preview Button
                    OutlinedButton(
                        onClick = {
                            val draft = buildDraftTx()
                            if (onViewSale != null) {
                                onViewSale(draft)
                            } else {
                                localPreviewTx = draft
                            }
                        },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, TeaGreenPrimary.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TeaGreenPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("dist_sale_view_button")
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = "View Sale", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("View Sale Preview", fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (editingTx != null && onDeleteSale != null) {
                            IconButton(
                                onClick = { showDeleteConfirm = true },
                                enabled = !isSaving,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(TeaRed.copy(alpha = 0.12f))
                                    .testTag("dist_sale_delete_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Delete Sale",
                                    tint = TeaRed
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onDismiss,
                            enabled = !isSaving,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                val cleanInv = invoiceNo.trim()
                                val ctns = ctnText.toIntOrNull() ?: 0
                                val kgs = kgsText.toDoubleOrNull() ?: 0.0
                                if (cleanInv.isBlank()) {
                                    errorText = "Please enter an Invoice No."
                                    return@Button
                                }
                                if (ctns <= 0 && kgs <= 0.0) {
                                    errorText = "Please enter CTN or KGS."
                                    return@Button
                                }
                                if (totalAmount <= 0.0) {
                                    errorText = "Please enter a valid sale amount in Rs."
                                    return@Button
                                }

                                isSaving = true
                                val tx = buildDraftTx()
                                onSaveSale(tx) { success ->
                                    isSaving = false
                                    if (success) {
                                        Toast.makeText(
                                            context,
                                            if (editingTx == null) "Sale saved (#$cleanInv)" else "Sale updated (#$cleanInv)",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        onDismiss()
                                    } else {
                                        errorText = "Failed to save sale. Please try again."
                                    }
                                }
                            },
                            enabled = !isSaving,
                            colors = ButtonDefaults.buttonColors(containerColor = TeaGreen),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                                .testTag("dist_sale_save_button")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            } else {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (editingTx == null) "Save Sale" else "Update", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (localPreviewTx != null) {
        DistributorSaleViewDialog(
            tx = localPreviewTx!!,
            party = selectedParty,
            onEdit = null,
            onDelete = null,
            onDismiss = { localPreviewTx = null }
        )
    }

    if (showDeleteConfirm && editingTx != null && onDeleteSale != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Sale?", fontWeight = FontWeight.Bold) },
            text = {
                Text("Remove sale Invoice #${editingTx.invoiceNo} (${formatRs(editingTx.totalAmount)})?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteSale(editingTx)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TeaRed)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

/**
 * Clean, mobile-friendly View dialog for a Distributor Ledger Sale entry.
 */
@Composable
fun DistributorSaleViewDialog(
    tx: TransactionRecord,
    party: Party? = null,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val totalCtn = tx.items.sumOf { it.ctns }
    val totalKg = tx.items.sumOf { it.kgs }
    val kgStr = formatKgClean(totalKg).ifBlank { "0" }
    val prevAmt = tx.previousBalance
    val totalBal = if (tx.currentBalance != 0.0 || prevAmt != 0.0) tx.currentBalance else tx.totalAmount
    var showDeleteConfirm by remember { mutableStateOf(false) }

    fun shareSaleDetails() {
        val company = DistributorCompanyManager(context).getCompanyProfile()
        val sb = StringBuilder()
        sb.append("*Travel Khata*\n")
        if (company.companyName.isNotBlank()) sb.append("*${company.companyName}*\n")
        sb.append("Distributor Sale Summary\n")
        sb.append("──────────────────\n")
        sb.append("Invoice #: ${tx.invoiceNo}\n")
        sb.append("Date: ${formatInvoiceDate(tx.date)}\n")
        sb.append("Distributor: ${tx.partyName.ifBlank { "Cash Sale" }}\n")
        if (party?.phone?.isNotBlank() == true) sb.append("Phone: ${party.phone}\n")
        sb.append("──────────────────\n")
        sb.append("CTN: $totalCtn\n")
        sb.append("KGS: $kgStr\n")
        sb.append("Sale Amount: ${formatRs(tx.totalAmount)}\n")
        sb.append("Previous Amount: ${formatRs(prevAmt)}\n")
        sb.append("Total Balance: ${formatRs(totalBal)}\n")
        if (tx.paidAmount > 0.0) sb.append("Paid: ${formatRs(tx.paidAmount)}\n")
        if (tx.notes.isNotBlank()) sb.append("Notes: ${tx.notes}\n")
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Invoice #${tx.invoiceNo} - ${tx.partyName}")
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        context.startActivity(Intent.createChooser(intent, "Share Sale Entry"))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            border = BorderStroke(1.2.dp, TeaGold.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
                .testTag("dist_sale_view_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(TeaGreenDark, TeaGreenPrimary)))
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.bg_bill_logo),
                                contentDescription = "Travel Khata Logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.2.dp, TeaGold, RoundedCornerShape(10.dp))
                            )
                            Column {
                                Text(
                                    text = "Sale Details",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                                Text(
                                    text = "Travel Khata • Inv #${tx.invoiceNo}",
                                    fontSize = 11.sp,
                                    color = TeaGold,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = TeaGreenPrimary.copy(alpha = 0.08f),
                        border = BorderStroke(0.8.dp, TeaGreenPrimary.copy(alpha = 0.22f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = tx.partyName.ifBlank { "Cash Sale" },
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TeaGreenDark,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = formatInvoiceDate(tx.date),
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                                )
                            }
                            if (party?.phone?.isNotBlank() == true) {
                                Text(
                                    text = "Phone: ${party.phone}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                                )
                            }
                            if (party?.address?.isNotBlank() == true) {
                                Text(
                                    text = party.address,
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                )
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DistStatBox("Invoice No", "#${tx.invoiceNo}", TeaGreenPrimary, Modifier.weight(1.2f))
                        DistStatBox("CTN", totalCtn.toString(), TeaGreenDark, Modifier.weight(0.85f))
                        DistStatBox("KGS", "$kgStr kg", TeaGreenDark, Modifier.weight(0.95f))
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFF6FAF8),
                        border = BorderStroke(1.dp, TeaGreenPrimary.copy(alpha = 0.22f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SaleDetailRow("Sale Amount (Rs)", formatRs(tx.totalAmount), TeaGreenDark, bold = true)
                            SaleDetailRow("Previous Amount (Rs)", formatRs(prevAmt), Color(0xFFB45309))
                            if (tx.paidAmount > 0.0) {
                                SaleDetailRow("Paid / Received (Rs)", formatRs(tx.paidAmount), TeaGreen)
                            }
                            HorizontalDivider(color = TeaGreenPrimary.copy(alpha = 0.2f))
                            SaleDetailRow(
                                "Total Balance (Rs)",
                                formatRs(totalBal),
                                if (totalBal > 0.0) TeaRed else TeaGreen,
                                bold = true,
                                large = true
                            )
                        }
                    }

                    if (tx.notes.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = TeaGold.copy(alpha = 0.12f),
                            border = BorderStroke(0.6.dp, TeaGold.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text("Notes", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = TeaGreenDark)
                                Text(tx.notes, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val company = DistributorCompanyManager(context).getCompanyProfile()
                                val file = ReportPdfGenerator.generateDistributorLedgerPdf(
                                    context = context,
                                    companyProfile = company,
                                    distributor = party,
                                    transactions = listOf(tx)
                                )
                                val savedPath = ReportPdfGenerator.savePdfToDownloads(
                                    context = context,
                                    sourceFile = file,
                                    displayFileName = "Dist_Sale_${tx.invoiceNo.ifBlank { "Entry" }}.pdf"
                                )
                                Toast.makeText(context, "PDF Saved: $savedPath", Toast.LENGTH_LONG).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = TeaGreenDark),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .heightIn(min = 48.dp)
                                .testTag("dist_sale_view_pdf_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = "Download PDF", modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("PDF", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                val company = DistributorCompanyManager(context).getCompanyProfile()
                                WhatsAppShareHelper.shareDistributorLedgerToWhatsApp(
                                    context = context,
                                    companyProfile = company,
                                    distributor = party,
                                    transactions = listOf(tx)
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = TeaWhatsApp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1.25f)
                                .heightIn(min = 48.dp)
                                .testTag("dist_sale_view_whatsapp_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "WhatsApp", tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("WhatsApp", fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { shareSaleDetails() },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("dist_sale_view_share_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share", modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share", fontWeight = FontWeight.Bold)
                        }
                        if (onEdit != null) {
                            Button(
                                onClick = onEdit,
                                colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("dist_sale_view_edit_button")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit", modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Edit", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onDelete != null) {
                            TextButton(
                                onClick = { showDeleteConfirm = true },
                                colors = ButtonDefaults.textButtonColors(contentColor = TeaRed),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("dist_sale_view_delete_button")
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Delete")
                            }
                        }
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Close", fontWeight = FontWeight.Bold, color = TeaGreenDark)
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Sale?", fontWeight = FontWeight.Bold) },
            text = { Text("Remove sale Invoice #${tx.invoiceNo} (${formatRs(tx.totalAmount)})?") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TeaRed)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SaleDetailRow(
    label: String,
    value: String,
    color: Color,
    bold: Boolean = false,
    large: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = if (large) 13.sp else 12.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (large) 0.9f else 0.72f)
        )
        Text(
            text = value,
            fontSize = if (large) 15.5.sp else 13.sp,
            fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = color
        )
    }
}

/**
 * Dialog to add or edit a Distributor directly in the isolated Distributor Ledger DB,
 * attached to Android's zero-permission Mobile Contacts picker.
 */
@Composable
fun AddDistributorContactDialog(
    editingParty: Party? = null,
    onDismiss: () -> Unit,
    onSaveDistributor: (Party, (Boolean) -> Unit) -> Unit
) {
    val context = LocalContext.current
    var name by remember(editingParty) { mutableStateOf(editingParty?.name ?: "") }
    var phone by remember(editingParty) { mutableStateOf(editingParty?.phone ?: "") }
    var address by remember(editingParty) { mutableStateOf(editingParty?.address ?: "") }
    var town by remember(editingParty) { mutableStateOf(editingParty?.town ?: "") }
    var openingBalanceText by remember(editingParty) {
        mutableStateOf(
            editingParty?.openingBalance?.takeIf { it != 0.0 }?.let { formatKgClean(it) } ?: ""
        )
    }
    var contactMessage by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data ?: return@rememberLauncherForActivityResult
            val picked = readPickedPhoneContact(context, uri)
            if (picked != null) {
                val (pickedName, pickedPhone) = picked
                if (pickedName.isNotBlank()) name = pickedName
                if (pickedPhone.isNotBlank()) phone = pickedPhone
                errorText = null
                contactMessage = if (pickedName.isNotBlank() || pickedPhone.isNotBlank()) {
                    "Contact attached: ${pickedName.ifBlank { pickedPhone }}"
                } else {
                    "Selected contact has no name or number."
                }
            } else {
                contactMessage = "Could not read selected contact."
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

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, TeaGreenPrimary.copy(alpha = 0.25f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 500.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(TeaGreenDark, TeaGreenPrimary)))
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.18f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (editingParty == null) Icons.Default.PersonAdd else Icons.Default.Edit,
                                        contentDescription = if (editingParty == null) "Add Distributor" else "Edit Distributor",
                                        tint = Color.White,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = if (editingParty == null) "Add Distributor" else "Edit Distributor",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                                Text(
                                    text = "Import from mobile contacts or enter manually",
                                    fontSize = 11.sp,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                        IconButton(
                            onClick = { if (!isSaving) onDismiss() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FilledTonalButton(
                        onClick = { launchContactPicker() },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = TeaGreenPrimary.copy(alpha = 0.14f),
                            contentColor = TeaGreenPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("add_dist_pick_contact_button")
                    ) {
                        Icon(Icons.Default.Contacts, contentDescription = "Pick from Mobile Contacts", modifier = Modifier.size(19.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Pick from Mobile Contacts", fontWeight = FontWeight.Bold)
                    }

                    contactMessage?.let {
                        Text(it, fontSize = 11.5.sp, color = TeaGreenPrimary, fontWeight = FontWeight.Medium)
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            errorText = null
                        },
                        label = { Text("Distributor Name *") },
                        leadingIcon = { Icon(Icons.Default.Storefront, contentDescription = null, tint = TeaGreenPrimary) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_dist_name_input")
                    )

                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Mobile Contact Number") },
                        leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = TeaGreenPrimary) },
                        trailingIcon = {
                            IconButton(
                                onClick = { launchContactPicker() },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    Icons.Default.Contacts,
                                    contentDescription = "Select contact number",
                                    tint = TeaGreenPrimary
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_dist_phone_input")
                    )

                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("Area / Address (optional)") },
                        leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null, tint = TeaGreenPrimary) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = town,
                        onValueChange = { town = it },
                        label = { Text("Town (optional)") },
                        leadingIcon = { Icon(Icons.Default.LocationCity, contentDescription = null, tint = TeaGreenPrimary) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = openingBalanceText,
                        onValueChange = { openingBalanceText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == '-' } },
                        label = { Text("Opening Balance (Rs)") },
                        placeholder = { Text("0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    errorText?.let {
                        Text(it, color = TeaRed, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            enabled = !isSaving,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                if (name.isBlank()) {
                                    errorText = "Please enter or pick a distributor name."
                                    return@Button
                                }
                                isSaving = true
                                val bal = openingBalanceText.toDoubleOrNull() ?: 0.0
                                val updatedCurr = if (editingParty != null) {
                                    editingParty.currentBalance + (bal - editingParty.openingBalance)
                                } else {
                                    bal
                                }
                                val party = Party(
                                    id = editingParty?.id?.ifBlank { UUID.randomUUID().toString() } ?: UUID.randomUUID().toString(),
                                    name = name.trim(),
                                    phone = phone.trim(),
                                    address = address.trim(),
                                    town = town.trim(),
                                    partyType = "Distributor",
                                    openingBalance = bal,
                                    currentBalance = updatedCurr,
                                    createdAt = editingParty?.createdAt ?: System.currentTimeMillis()
                                )
                                onSaveDistributor(party) { success ->
                                    isSaving = false
                                    if (success) {
                                        Toast.makeText(
                                            context,
                                            if (editingParty == null) "Distributor added: ${party.name}" else "Distributor updated: ${party.name}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        onDismiss()
                                    } else {
                                        errorText = "Could not save distributor."
                                    }
                                }
                            },
                            enabled = !isSaving,
                            colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                                .testTag("add_dist_save_button")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            } else {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (editingParty == null) "Save Distributor" else "Update Distributor",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddClaimDialog(
    parties: List<Party>,
    nextClaimNumber: String,
    onDismiss: () -> Unit,
    onSaveClaim: (TransactionRecord, (Boolean) -> Unit) -> Unit
) {
    val context = LocalContext.current
    var claimNo by remember { mutableStateOf(nextClaimNumber) }
    var selectedParty by remember { mutableStateOf<Party?>(null) }
    var partyExpanded by remember { mutableStateOf(false) }
    var selectedReason by remember { mutableStateOf("Damage") }
    var amountText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }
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
            border = BorderStroke(1.dp, ClaimAccentColor.copy(alpha = 0.25f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .widthIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF9A3412), ClaimAccentColor)
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.18f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.ReportProblem,
                                        contentDescription = "Add Claim",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "Add Claim",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                                Text(
                                    text = formatInvoiceDate(System.currentTimeMillis()),
                                    fontSize = 11.sp,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                        IconButton(
                            onClick = { if (!isSaving) onDismiss() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color.White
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
                    ExposedDropdownMenuBox(
                        expanded = partyExpanded,
                        onExpandedChange = { partyExpanded = !partyExpanded }
                    ) {
                        OutlinedTextField(
                            value = selectedParty?.let { p ->
                                if (p.currentBalance > 0) "${p.name} (Due: ${formatRs(p.currentBalance)})"
                                else p.name
                            } ?: "Company / General Claim",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Party / Account") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = partyExpanded) },
                            leadingIcon = { Icon(Icons.Default.Storefront, contentDescription = null, tint = ClaimAccentColor) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .testTag("claim_party_dropdown")
                        )
                        ExposedDropdownMenu(
                            expanded = partyExpanded,
                            onDismissRequest = { partyExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text("Company / General Claim", fontWeight = FontWeight.SemiBold)
                                        Text("No party balance change", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                                    }
                                },
                                onClick = {
                                    selectedParty = null
                                    partyExpanded = false
                                }
                            )
                            parties.forEach { party ->
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(party.name, fontWeight = FontWeight.Medium)
                                            if (party.currentBalance > 0) {
                                                Text(
                                                    formatRs(party.currentBalance),
                                                    fontSize = 12.sp,
                                                    color = TeaRed,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    },
                                    onClick = {
                                        selectedParty = party
                                        partyExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Claim Reason",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(ClaimReasons) { reason ->
                                val selected = selectedReason == reason
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedReason = reason },
                                    label = {
                                        Text(
                                            reason,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ClaimAccentColor,
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = claimNo,
                            onValueChange = { claimNo = it },
                            label = { Text("Claim #") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(0.45f)
                                .testTag("claim_number_input")
                        )
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = {
                                amountText = it.filter { ch -> ch.isDigit() || ch == '.' }
                                errorText = null
                            },
                            label = { Text("Amount (Rs)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(0.55f)
                                .testTag("claim_amount_input")
                        )
                    }

                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        label = { Text("Notes / Details (optional)") },
                        placeholder = { Text("e.g. Damaged cartons, scheme month...") },
                        maxLines = 2,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("claim_notes_input")
                    )

                    if (selectedParty != null) {
                        val previewAmt = amountText.toDoubleOrNull() ?: 0.0
                        val afterBal = selectedParty!!.currentBalance - previewAmt
                        Surface(
                            color = ClaimAccentColor.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(0.8.dp, ClaimAccentColor.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Current: ${formatRs(selectedParty!!.currentBalance)}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                                )
                                Text(
                                    text = "After Claim: ${formatRs(afterBal)}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ClaimAccentColor
                                )
                            }
                        }
                    }

                    errorText?.let {
                        Text(it, color = TeaRed, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            enabled = !isSaving,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                val amt = amountText.toDoubleOrNull() ?: 0.0
                                if (amt <= 0.0) {
                                    errorText = "Please enter a valid claim amount in Rs."
                                    return@Button
                                }
                                isSaving = true
                                val finalNotes = listOf(selectedReason, notesText.trim())
                                    .filter { it.isNotBlank() }
                                    .joinToString(" • ")
                                val tx = TransactionRecord(
                                    id = UUID.randomUUID().toString(),
                                    type = "CLAIM",
                                    invoiceNo = claimNo.trim().ifBlank { nextClaimNumber },
                                    partyId = selectedParty?.id ?: "",
                                    partyName = selectedParty?.name ?: "Company Claim",
                                    date = System.currentTimeMillis(),
                                    totalAmount = amt,
                                    paidAmount = 0.0,
                                    items = emptyList(),
                                    notes = finalNotes
                                )
                                onSaveClaim(tx) { success ->
                                    isSaving = false
                                    if (success) {
                                        Toast.makeText(context, "Claim saved (${formatRs(amt)})", Toast.LENGTH_SHORT).show()
                                        onDismiss()
                                    } else {
                                        errorText = "Failed to save claim. Please try again."
                                    }
                                }
                            },
                            enabled = !isSaving,
                            colors = ButtonDefaults.buttonColors(containerColor = ClaimAccentColor),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                                .testTag("claim_save_button")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            } else {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save Claim", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dialog to record a promotional Gift given to a distributor in the isolated Distributor Ledger.
 * Includes Town/City selection, Gift Name, City, Reference #, Quantity, Notes, and View Preview with PDF Download.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddGiftSchemeDialog(
    parties: List<Party>,
    nextSchemeNumber: String,
    onDismiss: () -> Unit,
    onSaveGiftScheme: (TransactionRecord, (Boolean) -> Unit) -> Unit
) {
    val context = LocalContext.current
    var schemeNo by remember { mutableStateOf(nextSchemeNumber) }
    var selectedParty by remember { mutableStateOf<Party?>(null) }
    var partyExpanded by remember { mutableStateOf(false) }
    var giftNameText by remember { mutableStateOf("") }
    var cityText by remember { mutableStateOf("") }
    var qtyText by remember { mutableStateOf("1") }
    var notesText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var previewGiftTx by remember { mutableStateOf<TransactionRecord?>(null) }

    fun buildDraftGiftTx(): TransactionRecord {
        val giftLabel = giftNameText.trim().ifBlank { "Gift Item" }
        val qty = (qtyText.toIntOrNull() ?: 1).coerceAtLeast(1)
        val cityClean = cityText.trim()
        val detailNote = listOf(
            "$giftLabel (Qty: $qty)",
            if (cityClean.isNotBlank()) "City: $cityClean" else "",
            notesText.trim()
        ).filter { it.isNotBlank() }.joinToString(" • ")

        return TransactionRecord(
            id = UUID.randomUUID().toString(),
            partyId = selectedParty?.id.orEmpty(),
            partyName = selectedParty?.name ?: "Company Gift",
            type = "GIFT_SCHEME",
            invoiceNo = schemeNo.trim().ifBlank { nextSchemeNumber },
            items = listOf(
                TransactionItem(
                    itemId = "gift_scheme_item",
                    itemName = giftLabel,
                    unit = "Qty",
                    quantity = qty.toDouble(),
                    amount = 0.0
                )
            ),
            subtotal = 0.0,
            totalAmount = 0.0,
            paidAmount = 0.0,
            notes = detailNote,
            date = System.currentTimeMillis()
        )
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, GiftAccentColor.copy(alpha = 0.28f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(Color(0xFF4C1D95), GiftAccentColor)))
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.18f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.CardGiftcard,
                                        contentDescription = "Gift Scheme",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "Gift Entry",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                                Text(
                                    text = formatInvoiceDate(System.currentTimeMillis()),
                                    fontSize = 11.sp,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                        IconButton(
                            onClick = { if (!isSaving) onDismiss() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ExposedDropdownMenuBox(
                        expanded = partyExpanded,
                        onExpandedChange = { partyExpanded = !partyExpanded }
                    ) {
                        OutlinedTextField(
                            value = selectedParty?.let { p ->
                                if (p.town.isNotBlank()) "${p.name} (${p.town})" else p.name
                            } ?: "General / Company Gift",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Distributor / Party") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = partyExpanded) },
                            leadingIcon = { Icon(Icons.Default.Storefront, contentDescription = null, tint = GiftAccentColor) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .testTag("gift_scheme_party_dropdown")
                        )
                        ExposedDropdownMenu(
                            expanded = partyExpanded,
                            onDismissRequest = { partyExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("General / Company Gift", fontWeight = FontWeight.SemiBold) },
                                onClick = {
                                    selectedParty = null
                                    partyExpanded = false
                                }
                            )
                            parties.forEach { party ->
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(party.name, fontWeight = FontWeight.Medium)
                                            if (party.town.isNotBlank()) {
                                                Text(
                                                    party.town,
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                                )
                                            }
                                        }
                                    },
                                    onClick = {
                                        selectedParty = party
                                        if (party.town.isNotBlank()) {
                                            cityText = party.town
                                        }
                                        partyExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = giftNameText,
                        onValueChange = {
                            giftNameText = it
                            errorText = null
                        },
                        label = { Text("Gift Name *") },
                        placeholder = { Text("e.g. Tea Cup Set, Sugar Pack, Umbrella") },
                        leadingIcon = { Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = GiftAccentColor) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gift_scheme_custom_name_input")
                    )

                    OutlinedTextField(
                        value = cityText,
                        onValueChange = { cityText = it },
                        label = { Text("City (optional)") },
                        placeholder = { Text("e.g. Lahore, Multan, Gujranwala") },
                        leadingIcon = { Icon(Icons.Default.LocationCity, contentDescription = null, tint = GiftAccentColor) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gift_scheme_city_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = schemeNo,
                            onValueChange = { schemeNo = it },
                            label = { Text("Reference #") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("gift_scheme_no_input")
                        )
                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { qtyText = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Quantity") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(0.75f)
                                .testTag("gift_scheme_qty_input")
                        )
                    }

                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        label = { Text("Notes / Details (optional)") },
                        placeholder = { Text("e.g. Promotional scheme, target bonus...") },
                        maxLines = 2,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gift_scheme_notes_input")
                    )

                    errorText?.let {
                        Text(it, color = TeaRed, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }

                    // View Preview with PDF Download
                    OutlinedButton(
                        onClick = {
                            val giftLabel = giftNameText.trim()
                            if (giftLabel.isBlank()) {
                                errorText = "Please enter the gift name first."
                                return@OutlinedButton
                            }
                            previewGiftTx = buildDraftGiftTx()
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, GiftAccentColor.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = GiftAccentColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("gift_scheme_view_preview_button")
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("View Preview & PDF", fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            enabled = !isSaving,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                val giftLabel = giftNameText.trim()
                                if (giftLabel.isBlank()) {
                                    errorText = "Please enter the gift name."
                                    return@Button
                                }
                                isSaving = true
                                val tx = buildDraftGiftTx()
                                onSaveGiftScheme(tx) { success ->
                                    isSaving = false
                                    if (success) {
                                        Toast.makeText(context, "Gift saved: $giftLabel", Toast.LENGTH_SHORT).show()
                                        onDismiss()
                                    } else {
                                        errorText = "Failed to save gift."
                                    }
                                }
                            },
                            enabled = !isSaving,
                            colors = ButtonDefaults.buttonColors(containerColor = GiftAccentColor),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                                .testTag("gift_scheme_save_button")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            } else {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save Gift", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (previewGiftTx != null) {
        DistributorGiftSchemeViewDialog(
            tx = previewGiftTx!!,
            party = selectedParty,
            onDelete = null,
            onDismiss = { previewGiftTx = null }
        )
    }
}

/**
 * Clean view and PDF download dialog for a Gift Scheme entry.
 */
@Composable
fun DistributorGiftSchemeViewDialog(
    tx: TransactionRecord,
    party: Party? = null,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val giftName = tx.items.firstOrNull()?.itemName.orEmpty().ifBlank { tx.notes.substringBefore("•").trim() }
    val qty = tx.items.sumOf { it.quantity.toInt() }.coerceAtLeast(1)
    val company = remember { DistributorCompanyManager(context).getCompanyProfile() }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    fun shareGiftDetails() {
        val sb = StringBuilder()
        sb.append("*Travel Khata*\n")
        if (company.companyName.isNotBlank()) sb.append("*${company.companyName}*\n")
        sb.append("Gift Scheme / Promotional Item\n")
        sb.append("──────────────────\n")
        sb.append("Reference #: ${tx.invoiceNo}\n")
        sb.append("Date: ${formatInvoiceDate(tx.date)}\n")
        sb.append("Distributor: ${tx.partyName.ifBlank { "Company Gift" }}\n")
        if (party?.town?.isNotBlank() == true) sb.append("Town/City: ${party.town}\n")
        if (party?.phone?.isNotBlank() == true) sb.append("Phone: ${party.phone}\n")
        sb.append("──────────────────\n")
        sb.append("Gift Name: $giftName\n")
        sb.append("Quantity: $qty\n")
        if (tx.notes.isNotBlank()) sb.append("Notes: ${tx.notes}\n")
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Gift Scheme #${tx.invoiceNo} - ${tx.partyName}")
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        context.startActivity(Intent.createChooser(intent, "Share Gift Scheme"))
    }

    fun downloadPdf() {
        val file = ReportPdfGenerator.generateDistributorLedgerPdf(
            context = context,
            companyProfile = company,
            distributor = party,
            transactions = listOf(tx)
        )
        val savedPath = ReportPdfGenerator.savePdfToDownloads(context, file, "Gift_Scheme_${tx.invoiceNo}.pdf")
        Toast.makeText(context, "PDF saved to $savedPath", Toast.LENGTH_LONG).show()
        ReportPdfGenerator.openPdfPreview(context, file)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            border = BorderStroke(1.2.dp, GiftAccentColor.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
                .testTag("gift_scheme_view_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(Color(0xFF4C1D95), GiftAccentColor)))
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.2f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = Color.White, modifier = Modifier.size(21.dp))
                                }
                            }
                            Column {
                                Text(text = "Gift Scheme Details", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                                Text(text = "Travel Khata • Ref #${tx.invoiceNo}", fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f))
                            }
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = GiftAccentColor.copy(alpha = 0.08f),
                        border = BorderStroke(0.8.dp, GiftAccentColor.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(text = tx.partyName.ifBlank { "Company Gift" }, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = GiftAccentColor)
                                Text(text = formatInvoiceDate(tx.date), fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                            }
                            if (party?.town?.isNotBlank() == true) {
                                Text(text = "Town/City: ${party.town}", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f))
                            }
                            if (party?.phone?.isNotBlank() == true) {
                                Text(text = "Phone: ${party.phone}", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f))
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DistStatBox("Reference #", "#${tx.invoiceNo}", GiftAccentColor, Modifier.weight(1.2f))
                        DistStatBox("Quantity", "$qty", Color(0xFF1E293B), Modifier.weight(0.9f))
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF8F5FF),
                        border = BorderStroke(1.dp, GiftAccentColor.copy(alpha = 0.2f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Gift Name", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), fontWeight = FontWeight.Bold)
                            Text(giftName, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = GiftAccentColor)
                            if (tx.notes.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Notes / Details", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), fontWeight = FontWeight.Bold)
                                Text(tx.notes, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { shareGiftDetails() },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp),
                            modifier = Modifier
                                .weight(0.9f)
                                .heightIn(min = 48.dp)
                                .testTag("gift_view_share_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Share", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Button(
                            onClick = { downloadPdf() },
                            colors = ButtonDefaults.buttonColors(containerColor = GiftAccentColor),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .heightIn(min = 48.dp)
                                .testTag("gift_view_pdf_button")
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("PDF", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                WhatsAppShareHelper.shareDistributorLedgerToWhatsApp(
                                    context = context,
                                    companyProfile = company,
                                    distributor = party,
                                    transactions = listOf(tx)
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = TeaWhatsApp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp),
                            modifier = Modifier
                                .weight(1.2f)
                                .heightIn(min = 48.dp)
                                .testTag("gift_view_whatsapp_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("WhatsApp", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onDelete != null) {
                            TextButton(
                                onClick = { showDeleteConfirm = true },
                                colors = ButtonDefaults.textButtonColors(contentColor = TeaRed),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Delete")
                            }
                        }
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Close")
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Gift Entry?", fontWeight = FontWeight.Bold) },
            text = { Text("Remove gift scheme Ref #${tx.invoiceNo} ($giftName)?") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TeaRed)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

/**
 * Dialog to record Special Scheme / T.O (Turnover) for a distributor.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSpecialSchemeDialog(
    parties: List<Party>,
    nextSchemeNumber: String,
    onDismiss: () -> Unit,
    onSaveSpecialScheme: (TransactionRecord, (Boolean) -> Unit) -> Unit
) {
    val context = LocalContext.current
    var schemeNo by remember { mutableStateOf(nextSchemeNumber) }
    var selectedParty by remember { mutableStateOf<Party?>(null) }
    var partyExpanded by remember { mutableStateOf(false) }
    var schemeNameText by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    fun buildDraftTx(): TransactionRecord {
        val title = schemeNameText.trim().ifBlank { "Special Scheme / T.O" }
        val amt = amountText.toDoubleOrNull() ?: 0.0
        val detailNote = listOf(
            title,
            notesText.trim()
        ).filter { it.isNotBlank() }.joinToString(" • ")

        return TransactionRecord(
            id = UUID.randomUUID().toString(),
            partyId = selectedParty?.id.orEmpty(),
            partyName = selectedParty?.name ?: "Company T.O",
            type = "SPECIAL_SCHEME",
            invoiceNo = schemeNo.trim().ifBlank { nextSchemeNumber },
            subtotal = amt,
            totalAmount = amt,
            paidAmount = 0.0,
            notes = detailNote,
            date = System.currentTimeMillis()
        )
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, SpecialSchemeAccentColor.copy(alpha = 0.28f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(Color(0xFF115E59), SpecialSchemeAccentColor)))
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.18f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.LocalOffer,
                                        contentDescription = "Special Scheme / T.O",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "Special Scheme / T.O",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                                Text(
                                    text = formatInvoiceDate(System.currentTimeMillis()),
                                    fontSize = 11.sp,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                        IconButton(
                            onClick = { if (!isSaving) onDismiss() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ExposedDropdownMenuBox(
                        expanded = partyExpanded,
                        onExpandedChange = { partyExpanded = !partyExpanded }
                    ) {
                        OutlinedTextField(
                            value = selectedParty?.let { p ->
                                if (p.town.isNotBlank()) "${p.name} (${p.town})" else p.name
                            } ?: "General / Company T.O",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Distributor / Party") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = partyExpanded) },
                            leadingIcon = { Icon(Icons.Default.Storefront, contentDescription = null, tint = SpecialSchemeAccentColor) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .testTag("special_scheme_party_dropdown")
                        )
                        ExposedDropdownMenu(
                            expanded = partyExpanded,
                            onDismissRequest = { partyExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("General / Company T.O", fontWeight = FontWeight.SemiBold) },
                                onClick = {
                                    selectedParty = null
                                    partyExpanded = false
                                }
                            )
                            parties.forEach { party ->
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(party.name, fontWeight = FontWeight.Medium)
                                            if (party.town.isNotBlank()) {
                                                Text(party.town, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                                            }
                                        }
                                    },
                                    onClick = {
                                        selectedParty = party
                                        partyExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = schemeNameText,
                        onValueChange = {
                            schemeNameText = it
                            errorText = null
                        },
                        label = { Text("Scheme / T.O Title *") },
                        placeholder = { Text("e.g. Turnover Bonus, Festival Special T.O") },
                        leadingIcon = { Icon(Icons.Default.LocalOffer, contentDescription = null, tint = SpecialSchemeAccentColor) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("special_scheme_title_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = schemeNo,
                            onValueChange = { schemeNo = it },
                            label = { Text("Reference #") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("special_scheme_no_input")
                        )
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Amount / Value (Rs)") },
                            placeholder = { Text("0") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .testTag("special_scheme_amount_input")
                        )
                    }

                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        label = { Text("Notes / Details (optional)") },
                        placeholder = { Text("e.g. Target reached, percentage bonus...") },
                        maxLines = 2,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    errorText?.let {
                        Text(it, color = TeaRed, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            enabled = !isSaving,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                val title = schemeNameText.trim()
                                if (title.isBlank()) {
                                    errorText = "Please enter scheme / T.O title."
                                    return@Button
                                }
                                val amt = amountText.toDoubleOrNull() ?: 0.0
                                isSaving = true
                                val tx = buildDraftTx()
                                onSaveSpecialScheme(tx) { success ->
                                    isSaving = false
                                    if (success) {
                                        Toast.makeText(context, "Special Scheme saved: $title", Toast.LENGTH_SHORT).show()
                                        onDismiss()
                                    } else {
                                        errorText = "Failed to save special scheme."
                                    }
                                }
                            },
                            enabled = !isSaving,
                            colors = ButtonDefaults.buttonColors(containerColor = SpecialSchemeAccentColor),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                                .testTag("special_scheme_save_button")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            } else {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save T.O / Scheme", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * View dialog for Special Scheme / T.O with Share and PDF Download.
 */
@Composable
fun DistributorSpecialSchemeViewDialog(
    tx: TransactionRecord,
    party: Party? = null,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val title = tx.notes.substringBefore("•").trim().ifBlank { "Special Scheme / T.O" }
    val company = remember { DistributorCompanyManager(context).getCompanyProfile() }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    fun shareDetails() {
        val sb = StringBuilder()
        sb.append("*Travel Khata*\n")
        if (company.companyName.isNotBlank()) sb.append("*${company.companyName}*\n")
        sb.append("Special Scheme / T.O Details\n")
        sb.append("──────────────────\n")
        sb.append("Reference #: ${tx.invoiceNo}\n")
        sb.append("Date: ${formatInvoiceDate(tx.date)}\n")
        sb.append("Distributor: ${tx.partyName.ifBlank { "Company T.O" }}\n")
        if (party?.town?.isNotBlank() == true) sb.append("Town: ${party.town}\n")
        if (party?.phone?.isNotBlank() == true) sb.append("Phone: ${party.phone}\n")
        sb.append("──────────────────\n")
        sb.append("Title: $title\n")
        if (tx.totalAmount > 0.0) sb.append("Amount: ${formatRs(tx.totalAmount)}\n")
        if (tx.notes.isNotBlank()) sb.append("Notes: ${tx.notes}\n")
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Special Scheme #${tx.invoiceNo} - ${tx.partyName}")
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        context.startActivity(Intent.createChooser(intent, "Share Special Scheme"))
    }

    fun downloadPdf() {
        val file = ReportPdfGenerator.generateDistributorLedgerPdf(
            context = context,
            companyProfile = company,
            distributor = party,
            transactions = listOf(tx)
        )
        val savedPath = ReportPdfGenerator.savePdfToDownloads(context, file, "Special_Scheme_${tx.invoiceNo}.pdf")
        Toast.makeText(context, "PDF saved to $savedPath", Toast.LENGTH_LONG).show()
        ReportPdfGenerator.openPdfPreview(context, file)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            border = BorderStroke(1.2.dp, SpecialSchemeAccentColor.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
                .testTag("special_scheme_view_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(Color(0xFF115E59), SpecialSchemeAccentColor)))
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.2f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.LocalOffer, contentDescription = null, tint = Color.White, modifier = Modifier.size(21.dp))
                                }
                            }
                            Column {
                                Text(text = "Special Scheme / T.O", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                                Text(text = "Travel Khata • Ref #${tx.invoiceNo}", fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f))
                            }
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SpecialSchemeAccentColor.copy(alpha = 0.08f),
                        border = BorderStroke(0.8.dp, SpecialSchemeAccentColor.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(text = tx.partyName.ifBlank { "Company T.O" }, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = SpecialSchemeAccentColor)
                                Text(text = formatInvoiceDate(tx.date), fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                            }
                            if (party?.town?.isNotBlank() == true) {
                                Text(text = "Town: ${party.town}", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f))
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DistStatBox("Reference #", "#${tx.invoiceNo}", SpecialSchemeAccentColor, Modifier.weight(1.2f))
                        if (tx.totalAmount > 0.0) {
                            DistStatBox("Amount", formatRs(tx.totalAmount), SpecialSchemeAccentColor, Modifier.weight(1f))
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF0FDFA),
                        border = BorderStroke(1.dp, SpecialSchemeAccentColor.copy(alpha = 0.2f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Scheme / T.O Details", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), fontWeight = FontWeight.Bold)
                            Text(title, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = SpecialSchemeAccentColor)
                            if (tx.notes.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(tx.notes, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { shareDetails() },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp),
                            modifier = Modifier
                                .weight(0.9f)
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Share", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Button(
                            onClick = { downloadPdf() },
                            colors = ButtonDefaults.buttonColors(containerColor = SpecialSchemeAccentColor),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("PDF", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                WhatsAppShareHelper.shareDistributorLedgerToWhatsApp(
                                    context = context,
                                    companyProfile = company,
                                    distributor = party,
                                    transactions = listOf(tx)
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = TeaWhatsApp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp),
                            modifier = Modifier
                                .weight(1.2f)
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("WhatsApp", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onDelete != null) {
                            TextButton(
                                onClick = { showDeleteConfirm = true },
                                colors = ButtonDefaults.textButtonColors(contentColor = TeaRed),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Delete")
                            }
                        }
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Close")
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Special Scheme?", fontWeight = FontWeight.Bold) },
            text = { Text("Remove Special Scheme Ref #${tx.invoiceNo}?") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TeaRed)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

/**
 * Separate Company Profile dialog exclusively for Distributor Ledger.
 * Displays Travel Khata + Logo above the Company settings and supports saving/switching companies.
 */
@Composable
fun DistributorProfileDialog(
    totalNetSale: Double = 0.0,
    totalRecovery: Double = 0.0,
    totalClaims: Double = 0.0,
    totalMarketDue: Double = 0.0,
    onProfileUpdated: (DistributorCompanyProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val manager = remember(context) { DistributorCompanyManager(context) }
    var currentCompany by remember { mutableStateOf(manager.getCompanyProfile()) }

    var name by remember { mutableStateOf(currentCompany.companyName) }
    var address by remember { mutableStateOf(currentCompany.address) }
    var city by remember { mutableStateOf(currentCompany.city) }
    var logoPath by remember { mutableStateOf(currentCompany.logoPath) }
    val companyLogoBitmap = remember(logoPath) { DistributorCompanyManager.loadLogoBitmap(logoPath) }

    val logoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val savedPath = manager.saveCompanyLogoFromUri(uri, name.trim())
            if (savedPath != null) {
                logoPath = savedPath
                val updated = manager.saveCompanyProfile(
                    companyName = name.trim(),
                    address = address.trim(),
                    city = city.trim(),
                    logoPath = savedPath
                )
                currentCompany = updated
                onProfileUpdated(updated)
                Toast.makeText(context, "Company logo saved", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Could not load selected image", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            border = BorderStroke(1.2.dp, TeaGold.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 540.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // Travel Khata + Logo Brand Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(TeaGreenDark, TeaGreenPrimary)))
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.bg_bill_logo),
                                contentDescription = "Travel Khata Logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.5.dp, TeaGold, RoundedCornerShape(10.dp))
                            )
                            Column {
                                Text(
                                    text = "Travel Khata",
                                    fontSize = 12.sp,
                                    color = TeaGold,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = name.trim().ifBlank { currentCompany.companyName.ifBlank { "Distributor Company" } },
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {

                    if (currentCompany.savedCompanies.isNotEmpty()) {
                        Text(
                            text = "Saved Companies (Tap to switch)",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(currentCompany.savedCompanies) { comp ->
                                val isSelected = comp.equals(currentCompany.companyName, ignoreCase = true)
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        val updated = manager.selectActiveCompany(comp)
                                        currentCompany = updated
                                        name = updated.companyName
                                        address = updated.address
                                        city = updated.city
                                        logoPath = updated.logoPath
                                        onProfileUpdated(updated)
                                    },
                                    label = { Text(comp, fontSize = 12.sp, maxLines = 1) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }

                    // Company Logo Picker Card
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = TeaGreenPrimary.copy(alpha = 0.06f),
                        border = BorderStroke(1.dp, TeaGold.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.2.dp, TeaGold.copy(alpha = 0.6f), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (companyLogoBitmap != null) {
                                    Image(
                                        bitmap = companyLogoBitmap.asImageBitmap(),
                                        contentDescription = "Company Logo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Business,
                                        contentDescription = "No Company Logo",
                                        tint = TeaGreenPrimary.copy(alpha = 0.6f),
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Company Logo",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (companyLogoBitmap != null) "Shown with company name & PDF" else "Add company logo image",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        logoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("dist_company_upload_logo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AddPhotoAlternate,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (companyLogoBitmap != null) "Change" else "Logo",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (companyLogoBitmap != null) {
                                    TextButton(
                                        onClick = {
                                            val updated = manager.removeCompanyLogo(name.trim())
                                            logoPath = ""
                                            currentCompany = updated
                                            onProfileUpdated(updated)
                                            Toast.makeText(context, "Company logo removed", Toast.LENGTH_SHORT).show()
                                        },
                                        colors = ButtonDefaults.textButtonColors(contentColor = TeaRed),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("dist_company_remove_logo_button")
                                    ) {
                                        Text("Remove Logo", fontSize = 11.5.sp)
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Company Name *") },
                        placeholder = { Text("e.g., Tapal Tea / Al-Noor Tea") },
                        leadingIcon = { Icon(Icons.Default.Business, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dist_profile_name_input")
                    )
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("Company Address (Optional)") },
                        leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = city,
                        onValueChange = { city = it },
                        label = { Text("City (Optional)") },
                        leadingIcon = { Icon(Icons.Default.LocationCity, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (name.trim().isNotBlank() && currentCompany.savedCompanies.any { it.equals(name.trim(), ignoreCase = true) }) {
                        TextButton(
                            onClick = {
                                val updated = manager.deleteSavedCompany(name.trim())
                                currentCompany = updated
                                name = updated.companyName
                                address = updated.address
                                city = updated.city
                                logoPath = updated.logoPath
                                onProfileUpdated(updated)
                                Toast.makeText(context, "Saved company removed", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = TeaRed),
                            modifier = Modifier
                                .align(Alignment.End)
                                .heightIn(min = 48.dp)
                                .testTag("dist_company_delete_button")
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Remove Saved Company")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Close")
                        }
                        Button(
                            onClick = {
                                val updated = manager.saveCompanyProfile(
                                    companyName = name.trim(),
                                    address = address.trim(),
                                    city = city.trim(),
                                    logoPath = logoPath
                                )
                                currentCompany = updated
                                onProfileUpdated(updated)
                                Toast.makeText(context, "Company saved for Distributor Ledger", Toast.LENGTH_SHORT).show()
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                                .testTag("dist_profile_save_button")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save Company", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DistStatBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White,
        border = BorderStroke(0.6.dp, color.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
            Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
            Text(
                text = value,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Executive in-app Statement View Dialog for Distributor Ledger with direct
 * Open PDF Viewer, Download PDF, Print, and WhatsApp Send actions.
 */
@Composable
fun DistributorLedgerViewDialog(
    companyProfile: DistributorCompanyProfile,
    distributor: Party?,
    transactions: List<TransactionRecord>,
    openingBalance: Double,
    periodLabel: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val companyLogoBitmap = remember(companyProfile.logoPath) {
        DistributorCompanyManager.loadLogoBitmap(companyProfile.logoPath)
    }

    val sortedAsc = remember(transactions) { transactions.sortedBy { it.date } }
    data class StatementLine(
        val index: Int,
        val dateText: String,
        val refNo: String,
        val partyName: String,
        val typeLabel: String,
        val debit: Double,
        val credit: Double,
        val balance: Double
    )

    val statementLines = remember(sortedAsc, openingBalance) {
        var running = openingBalance
        sortedAsc.mapIndexed { idx, tx ->
            val debit = when (tx.type) {
                "SALE" -> tx.totalAmount
                "PAYMENT_OUT" -> tx.paidAmount
                else -> 0.0
            }
            val credit = when (tx.type) {
                "SALE" -> tx.paidAmount
                "SALE_RETURN" -> (tx.totalAmount - tx.paidAmount).coerceAtLeast(0.0)
                "PAYMENT_IN", "RECOVERY" -> if (tx.paidAmount > 0.0) tx.paidAmount else tx.totalAmount
                "CLAIM" -> tx.totalAmount
                else -> 0.0
            }
            running += (debit - credit)
            val label = when (tx.type) {
                "SALE" -> "Sale"
                "PAYMENT_IN", "RECOVERY" -> "Recovery"
                "CLAIM" -> "Claim"
                "GIFT_SCHEME" -> "Gift"
                "SPECIAL_SCHEME" -> "T.O"
                "SALE_RETURN" -> "Return"
                else -> tx.type
            }
            StatementLine(
                index = idx + 1,
                dateText = formatInvoiceDate(tx.date),
                refNo = tx.invoiceNo.ifBlank { "-" },
                partyName = tx.partyName.ifBlank { "Distributor" },
                typeLabel = label,
                debit = debit,
                credit = credit,
                balance = running
            )
        }
    }

    val totalSale = sortedAsc.filter { it.type == "SALE" }.sumOf { it.totalAmount }
    val totalRecovery = sortedAsc.filter { it.type == "PAYMENT_IN" || it.type == "RECOVERY" }
        .sumOf { if (it.paidAmount > 0.0) it.paidAmount else it.totalAmount } +
        sortedAsc.filter { it.type == "SALE" }.sumOf { it.paidAmount }
    val totalClaims = sortedAsc.filter { it.type == "CLAIM" }.sumOf { it.totalAmount }
    val netBalance = statementLines.lastOrNull()?.balance ?: openingBalance

    fun buildPdf() = ReportPdfGenerator.generateDistributorLedgerPdf(
        context = context,
        companyProfile = companyProfile,
        distributor = distributor,
        transactions = transactions,
        periodLabel = periodLabel,
        openingBalanceOverride = openingBalance
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            border = BorderStroke(1.2.dp, TeaGold.copy(alpha = 0.65f)),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.90f)
                .widthIn(max = 600.dp)
                .testTag("dist_ledger_view_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Brand + Company Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(TeaGreenDark, TeaGreenPrimary)))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.bg_bill_logo),
                                contentDescription = "Travel Khata Logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.4.dp, TeaGold, RoundedCornerShape(10.dp))
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Travel Khata",
                                    fontSize = 12.sp,
                                    color = TeaGold,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (companyLogoBitmap != null) {
                                        Image(
                                            bitmap = companyLogoBitmap.asImageBitmap(),
                                            contentDescription = "Company Logo",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(Color.White)
                                        )
                                    }
                                    Text(
                                        text = companyProfile.companyName.ifBlank { "Distributor Ledger" },
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${distributor?.name ?: "All Distributors"} • $periodLabel",
                                    fontSize = 11.sp,
                                    color = Color.White.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }

                // KPI Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TeaGreenPrimary.copy(alpha = 0.08f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DistStatBox("Sale", formatRs(totalSale), TeaGreenDark, Modifier.weight(1f))
                    DistStatBox("Recovery", formatRs(totalRecovery), Color(0xFF15803D), Modifier.weight(1f))
                    DistStatBox("Claims", formatRs(totalClaims), ClaimAccentColor, Modifier.weight(0.95f))
                    DistStatBox(
                        if (netBalance < -0.01) "Credit" else "Net Due",
                        formatRs(kotlin.math.abs(netBalance)),
                        if (netBalance > 0.01) TeaRed else TeaGreenDark,
                        Modifier.weight(1f)
                    )
                }

                // Scrollable Statement Table
                val tableHScroll = rememberScrollState()
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(tableHScroll)
                                .background(TeaGreenDark)
                                .padding(vertical = 8.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("#", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(28.dp))
                            Text("Date", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(84.dp))
                            Text("Ref #", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(72.dp))
                            Text("Distributor", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(116.dp))
                            Text("Type", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(66.dp))
                            Text("Debit", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(82.dp))
                            Text("Credit", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(82.dp))
                            Text("Balance", color = TeaGold, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(88.dp))
                        }
                    }

                    if (statementLines.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No entries recorded for this distributor/period.",
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                    fontSize = 13.sp
                                )
                            }
                        }
                    } else {
                        items(statementLines, key = { it.index }) { line ->
                            val rowBg = if (line.index % 2 == 0) Color(0xFFF6FAF7) else Color.White
                            Row(
                                modifier = Modifier
                                    .horizontalScroll(tableHScroll)
                                    .background(rowBg)
                                    .border(0.4.dp, Color(0xFFE2E8F0))
                                    .padding(vertical = 7.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${line.index}", fontSize = 11.sp, modifier = Modifier.width(28.dp))
                                Text(line.dateText, fontSize = 11.sp, modifier = Modifier.width(84.dp), maxLines = 1)
                                Text(line.refNo, fontSize = 11.sp, modifier = Modifier.width(72.dp), maxLines = 1)
                                Text(line.partyName, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(116.dp))
                                Text(line.typeLabel, fontSize = 11.sp, modifier = Modifier.width(66.dp), maxLines = 1)
                                Text(
                                    if (line.debit > 0) formatRs(line.debit) else "-",
                                    fontSize = 11.sp,
                                    color = TeaGreenDark,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(82.dp)
                                )
                                Text(
                                    if (line.credit > 0) formatRs(line.credit) else "-",
                                    fontSize = 11.sp,
                                    color = Color(0xFF15803D),
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(82.dp)
                                )
                                Text(
                                    formatRs(line.balance),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (line.balance > 0) TeaRed else TeaGreenDark,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(88.dp)
                                )
                            }
                        }
                    }
                }

                // Bottom Action Strip: Open PDF | Download PDF | WhatsApp | Print
                Surface(tonalElevation = 3.dp, color = MaterialTheme.colorScheme.surface) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                val file = buildPdf()
                                ReportPdfGenerator.openPdfPreview(context, file)
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dist_view_dialog_open_pdf_button")
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Open PDF", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                val file = buildPdf()
                                val saved = ReportPdfGenerator.savePdfToDownloads(
                                    context,
                                    file,
                                    "Distributor_Ledger_${(distributor?.name ?: "All").replace(Regex("[^a-zA-Z0-9_-]"), "_")}.pdf"
                                )
                                Toast.makeText(context, "PDF Saved: $saved", Toast.LENGTH_LONG).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = TeaGreenDark),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .height(48.dp)
                                .testTag("dist_view_dialog_download_pdf_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Download", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                WhatsAppShareHelper.shareDistributorLedgerToWhatsApp(
                                    context = context,
                                    companyProfile = companyProfile,
                                    distributor = distributor,
                                    transactions = transactions,
                                    periodLabel = periodLabel,
                                    openingBalanceOverride = openingBalance
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = TeaWhatsApp),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1.15f)
                                .height(48.dp)
                                .testTag("dist_view_dialog_whatsapp_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("WhatsApp", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                        }
                        IconButton(
                            onClick = {
                                val file = buildPdf()
                                ReportPdfGenerator.printPdfFile(context, file, "Distributor_Ledger")
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Print, contentDescription = "Print Ledger", tint = TeaGreenPrimary)
                        }
                    }
                }
            }
        }
    }
}
