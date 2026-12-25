package com.example.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.DistributionProfileManager
import com.example.data.Party
import com.example.data.TransactionRecord
import com.example.ui.theme.TeaGold
import com.example.ui.theme.TeaGreen
import com.example.ui.theme.TeaGreenDark
import com.example.ui.theme.TeaGreenPrimary
import com.example.ui.theme.TeaRed
import com.example.ui.theme.TeaWhatsApp
import com.example.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WholesaleInvoiceDialog(
    tx: TransactionRecord,
    party: Party? = null,
    onEdit: (() -> Unit)? = null,
    onDelete: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val profile = remember(context) { DistributionProfileManager(context).getProfile() }
    val customLogo = remember(profile.logoPath) { DistributionProfileManager.loadLogoBitmap(profile.logoPath) }
    val partyPhone = party?.phone ?: ""
    val partyAddress = party?.address ?: ""

    val totalCtns = remember(tx.items) { tx.items.sumOf { it.resolvedCtns() } }
    val totalPkts = remember(tx.items) { tx.items.sumOf { it.resolvedPkts() } }
    val totalMergedKgs = remember(tx.items) { tx.items.sumOf { it.resolvedMergedKgs() } }
    val totalMergedGross = remember(tx.items) { tx.items.sumOf { it.resolvedMergedUnitPrice() } }
    val totalItemDiscount = remember(tx.items) { tx.items.sumOf { it.itemDiscountRs } }
    val totalItemAmount = remember(tx.items) { tx.items.sumOf { it.amount } }
    val subTotal = if (tx.subtotal > 0.0) tx.subtotal else totalItemAmount
    val billBalance = (tx.totalAmount - tx.paidAmount).coerceAtLeast(0.0)
    val prevBalance = tx.previousBalance
    val currBalance = if (tx.currentBalance != 0.0 || prevBalance != 0.0 || billBalance != 0.0) {
        tx.currentBalance
    } else {
        prevBalance + billBalance
    }
    val totalSaved = totalItemDiscount + tx.discountAmount
    val wordsText = remember(tx.totalAmount) { amountInWords(tx.totalAmount) }

    val docTitle = when (tx.type) {
        "SALE_RETURN" -> "SALE RETURN"
        "PURCHASE" -> "PURCHASE BILL"
        else -> "INVOICE"
    }

    fun shareBillText() {
        val sb = StringBuilder()
        sb.append("*${profile.name}*\n")
        val addrLine = listOf(profile.address, profile.city).filter { it.isNotBlank() }.joinToString(", ")
        if (addrLine.isNotBlank()) sb.append("$addrLine\n")
        val phLine = listOf(profile.mobile1, profile.mobile2).filter { it.isNotBlank() }.joinToString(" | ")
        if (phLine.isNotBlank()) sb.append("Ph: $phLine\n")
        sb.append("================================\n")
        sb.append("*$docTitle*\n")
        sb.append("Invoice #: ${tx.invoiceNo}\n")
        sb.append("Date: ${formatInvoiceDate(tx.date)}\n")
        sb.append("Invoice To: ${tx.partyName.ifBlank { "Walk-in Customer" }}\n")
        sb.append("--------------------------------\n")
        tx.items.forEachIndexed { idx, item ->
            val ctns = item.resolvedCtns()
            val pkts = item.resolvedPkts()
            val kgs = item.resolvedMergedKgs()
            val mergedPrice = item.resolvedMergedUnitPrice()
            val discP = item.resolvedDiscountPercent()
            sb.append("${idx + 1}. ${item.itemName}\n")
            sb.append("   CTN: ${formatNumberClean(ctns)} | PKT: ${formatNumberClean(pkts)} | KGS: ${formatNumberClean(kgs)} kg\n")
            sb.append("   Unit Price: ${formatRs(mergedPrice)}")
            if (item.itemDiscountRs > 0.0) {
                sb.append(" | Disc: ${formatRs(item.itemDiscountRs)} (${formatDiscountPercent(discP)})")
            }
            sb.append(" | Amount: ${formatRs(item.amount)}\n")
        }
        sb.append("--------------------------------\n")
        sb.append("Total: ${formatNumberClean(totalCtns)} CTN | ${formatNumberClean(totalPkts)} PKT | ${formatNumberClean(totalMergedKgs)} KG\n")
        sb.append("Sub Total: ${formatRs(subTotal)}\n")
        if (tx.discountAmount > 0.0) sb.append("Discount (-): ${formatRs(tx.discountAmount)}\n")
        if (tx.taxAmount > 0.0) sb.append("Tax (+): ${formatRs(tx.taxAmount)}\n")
        sb.append("*INVOICE TOTAL: ${formatRs(tx.totalAmount)}*\n")
        sb.append("In Words: $wordsText\n")
        sb.append("Received: ${formatRs(tx.paidAmount)}\n")
        sb.append("Balance Due: ${formatRs(billBalance)}\n")
        sb.append("Previous Balance: ${formatRs(prevBalance)}\n")
        sb.append("Current Balance: ${formatRs(currBalance)}\n")
        if (totalSaved > 0.0) sb.append("You Saved: ${formatRs(totalSaved)}\n")
        if (tx.notes.isNotBlank()) sb.append("Notes: ${tx.notes}\n")

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Invoice #${tx.invoiceNo} - ${profile.name}")
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        context.startActivity(Intent.createChooser(sendIntent, "Share Invoice Text"))
    }

    val gridBorder = Color(0xFFCBD8D0)
    val zebraTint = Color(0xFFF5F9F6)
    val softHeader = Color(0xFFEBF2EE)
    val inkDark = Color(0xFF17211B)
    val inkMuted = Color(0xFF4F5E55)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.97f)
                .fillMaxHeight(0.95f),
            shape = RoundedCornerShape(18.dp),
            color = Color.Transparent,
            tonalElevation = 6.dp
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Image(
                    painter = painterResource(id = R.drawable.bg_bill_logo),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    TeaGreenDark.copy(alpha = 0.86f),
                                    TeaGreenPrimary.copy(alpha = 0.80f),
                                    TeaGreenDark.copy(alpha = 0.88f)
                                )
                            )
                        )
                )

                Column(modifier = Modifier.fillMaxSize()) {
                    // Dialog Top Bar
                    TopAppBar(
                        title = {
                            Text(
                                text = "$docTitle #${tx.invoiceNo}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Default.Close, contentDescription = "Close Invoice")
                            }
                        },
                        actions = {
                            if (onEdit != null) {
                                IconButton(
                                    onClick = onEdit,
                                    modifier = Modifier.testTag("edit_fill_invoice_button")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit Invoice", tint = TeaGreenPrimary)
                                }
                            }
                            IconButton(
                                onClick = {
                                    val saved = InvoicePdfGenerator.downloadInvoicePdf(context, tx, profile, partyPhone, partyAddress)
                                    Toast.makeText(context, "Saved PDF: $saved", Toast.LENGTH_LONG).show()
                                },
                                modifier = Modifier.testTag("download_pdf_invoice_button")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = "Download Invoice PDF", tint = TeaGreenPrimary)
                            }
                            IconButton(
                                onClick = {
                                    InvoicePdfGenerator.printInvoicePdf(context, tx, profile, partyPhone, partyAddress)
                                },
                                modifier = Modifier.testTag("print_invoice_button")
                            ) {
                                Icon(Icons.Default.Print, contentDescription = "Print Invoice", tint = TeaGreenPrimary)
                            }
                            IconButton(
                                onClick = {
                                    WhatsAppShareHelper.shareInvoiceToWhatsApp(context, tx, profile, partyPhone, partyAddress)
                                },
                                modifier = Modifier.testTag("whatsapp_invoice_top_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send on WhatsApp", tint = TeaWhatsApp)
                            }
                            IconButton(
                                onClick = {
                                    val pdfFile = InvoicePdfGenerator.generateInvoicePdf(context, tx, profile, partyPhone, partyAddress)
                                    val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
                                    val emailIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/pdf"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        putExtra(Intent.EXTRA_SUBJECT, "Invoice #${tx.invoiceNo} - ${profile.name}")
                                        putExtra(Intent.EXTRA_TEXT, "Dear customer,\nPlease find attached invoice #${tx.invoiceNo} from ${profile.name}.\nTotal Amount: ${formatRs(tx.totalAmount)}")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    try {
                                        context.startActivity(Intent.createChooser(emailIntent, "Send Invoice via Email"))
                                    } catch (_: Exception) {
                                        Toast.makeText(context, "No email app available", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.testTag("email_invoice_button")
                            ) {
                                Icon(Icons.Default.Email, contentDescription = "Send Invoice via Email", tint = TeaGreenPrimary)
                            }
                            IconButton(
                                onClick = {
                                    InvoicePdfGenerator.shareInvoicePdf(context, tx, profile, partyPhone, partyAddress)
                                },
                                modifier = Modifier.testTag("share_pdf_invoice_button")
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = "Share Invoice PDF", tint = TeaGreenPrimary)
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                        )
                    )

                    // Classic Printed-Style Wholesale Invoice Paper Sheet
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color.White,
                            shadowElevation = 10.dp,
                            border = BorderStroke(1.2.dp, TeaGreenDark.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                // Centered Watermark
                                Image(
                                    painter = painterResource(id = R.drawable.bg_bill_logo),
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    alpha = 0.055f,
                                    modifier = Modifier
                                        .matchParentSize()
                                        .padding(42.dp)
                                )

                                Column(modifier = Modifier.fillMaxWidth()) {
                                    // 1. INVOICE LETTERHEAD HEADER (Emerald + Gold)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Brush.horizontalGradient(listOf(TeaGreenDark, TeaGreenPrimary)))
                                            .padding(horizontal = 14.dp, vertical = 14.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = Color.White,
                                                border = BorderStroke(1.5.dp, TeaGold),
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                if (customLogo != null) {
                                                    Image(
                                                        bitmap = customLogo.asImageBitmap(),
                                                        contentDescription = "Distributor Logo",
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp))
                                                    )
                                                } else {
                                                    Image(
                                                        painter = painterResource(id = R.drawable.bg_bill_logo),
                                                        contentDescription = "Travel Khata Logo",
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp))
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = profile.name.ifBlank { "Travel Khata" },
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = Color.White,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    lineHeight = 17.sp
                                                )
                                                val addrLine = listOf(profile.address, profile.city)
                                                    .filter { it.isNotBlank() }.joinToString(", ")
                                                if (addrLine.isNotBlank()) {
                                                    Text(
                                                        text = addrLine,
                                                        fontSize = 9.5.sp,
                                                        color = Color.White.copy(alpha = 0.85f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                val phLine = listOf(profile.mobile1, profile.mobile2)
                                                    .filter { it.isNotBlank() }.joinToString(" | ")
                                                if (phLine.isNotBlank()) {
                                                    Text(
                                                        text = "Ph: $phLine",
                                                        fontSize = 9.5.sp,
                                                        color = Color.White.copy(alpha = 0.90f),
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    text = docTitle,
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = TeaGold,
                                                    letterSpacing = 1.sp
                                                )
                                            }
                                        }
                                    }
                                    // Crisp Gold Rule Accent
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp)
                                            .background(TeaGold)
                                    )

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        // 2. INVOICE TO | INVOICE DETAILS BOXED GRID
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .border(1.dp, gridBorder, RoundedCornerShape(4.dp))
                                                .height(IntrinsicSize.Min)
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .weight(1.22f)
                                                    .padding(9.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = if (tx.type == "SALE_RETURN") "RETURN FROM" else "INVOICE TO",
                                                    fontSize = 8.5.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = TeaGreenPrimary,
                                                    letterSpacing = 0.7.sp
                                                )
                                                Text(
                                                    text = tx.partyName.ifBlank { "Walk-in Customer" },
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = inkDark,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (partyPhone.isNotBlank()) {
                                                    Text("Ph: $partyPhone", fontSize = 10.sp, color = inkMuted)
                                                }
                                                if (partyAddress.isNotBlank()) {
                                                    Text(
                                                        partyAddress,
                                                        fontSize = 9.5.sp,
                                                        color = inkMuted,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .width(1.dp)
                                                    .fillMaxHeight()
                                                    .background(gridBorder)
                                            )
                                            Column(
                                                modifier = Modifier
                                                    .weight(0.95f)
                                                    .background(softHeader.copy(alpha = 0.6f))
                                                    .padding(9.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                InvoiceMetaRow("Invoice #:", tx.invoiceNo, inkDark, boldValue = true)
                                                InvoiceMetaRow("Date:", formatInvoiceDate(tx.date), inkDark, boldValue = true)
                                                InvoiceMetaRow("Items:", "${tx.items.size}", inkDark, boldValue = true)
                                            }
                                        }

                                        // 3. CLASSIC RULED INVOICE TABLE (Explicit CTN | PKT | KGS before UNIT PRICE)
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .border(1.dp, TeaGreenDark.copy(alpha = 0.45f))
                                        ) {
                                            // Table Header Row
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(TeaGreenDark)
                                                    .height(IntrinsicSize.Min),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                InvHeaderCell("ITEM", Modifier.weight(0.25f), TextAlign.Start)
                                                InvVDivider(Color.White.copy(alpha = 0.25f))
                                                InvHeaderCell("CTN", Modifier.weight(0.09f), TextAlign.Center)
                                                InvVDivider(Color.White.copy(alpha = 0.25f))
                                                InvHeaderCell("PKT", Modifier.weight(0.09f), TextAlign.Center)
                                                InvVDivider(Color.White.copy(alpha = 0.25f))
                                                InvHeaderCell("KGS", Modifier.weight(0.11f), TextAlign.End)
                                                InvVDivider(Color.White.copy(alpha = 0.25f))
                                                InvHeaderCell("UNIT\nPRICE", Modifier.weight(0.16f), TextAlign.End)
                                                InvVDivider(Color.White.copy(alpha = 0.25f))
                                                InvHeaderCell("DISC\n(Rs)", Modifier.weight(0.12f), TextAlign.End)
                                                InvVDivider(Color.White.copy(alpha = 0.25f))
                                                InvHeaderCell("AMOUNT\n(Rs)", Modifier.weight(0.18f), TextAlign.End)
                                            }

                                            // Table Body Rows
                                            tx.items.forEachIndexed { index, item ->
                                                val ctns = item.resolvedCtns()
                                                val pkts = item.resolvedPkts()
                                                val mergedKgs = item.resolvedMergedKgs()
                                                val mergedUnitPrice = item.resolvedMergedUnitPrice()
                                                val discRs = item.itemDiscountRs
                                                val discPct = item.resolvedDiscountPercent()
                                                val bg = if (index % 2 == 1) zebraTint else Color.White

                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .background(bg)
                                                        .height(IntrinsicSize.Min),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    // Item Name
                                                    Text(
                                                        text = "${index + 1}. ${item.itemName}",
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = inkDark,
                                                        lineHeight = 12.sp,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier
                                                            .weight(0.25f)
                                                            .padding(horizontal = 4.dp, vertical = 6.dp)
                                                    )
                                                    InvVDivider(gridBorder)
                                                    // CTN
                                                    Text(
                                                        text = formatNumberClean(ctns),
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = inkDark,
                                                        textAlign = TextAlign.Center,
                                                        maxLines = 1,
                                                        modifier = Modifier
                                                            .weight(0.09f)
                                                            .padding(horizontal = 2.dp, vertical = 6.dp)
                                                    )
                                                    InvVDivider(gridBorder)
                                                    // PKT
                                                    Text(
                                                        text = formatNumberClean(pkts),
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = inkDark,
                                                        textAlign = TextAlign.Center,
                                                        maxLines = 1,
                                                        modifier = Modifier
                                                            .weight(0.09f)
                                                            .padding(horizontal = 2.dp, vertical = 6.dp)
                                                    )
                                                    InvVDivider(gridBorder)
                                                    // KGS
                                                    Text(
                                                        text = formatNumberClean(mergedKgs),
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = TeaGreenPrimary,
                                                        textAlign = TextAlign.End,
                                                        maxLines = 1,
                                                        modifier = Modifier
                                                            .weight(0.11f)
                                                            .padding(horizontal = 3.dp, vertical = 6.dp)
                                                    )
                                                    InvVDivider(gridBorder)
                                                    // Merged Unit Price
                                                    Text(
                                                        text = formatRsCompact(mergedUnitPrice),
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = inkDark,
                                                        textAlign = TextAlign.End,
                                                        maxLines = 1,
                                                        modifier = Modifier
                                                            .weight(0.16f)
                                                            .padding(horizontal = 3.dp, vertical = 6.dp)
                                                    )
                                                    InvVDivider(gridBorder)
                                                    // Discount
                                                    Column(
                                                        modifier = Modifier
                                                            .weight(0.12f)
                                                            .padding(horizontal = 3.dp, vertical = 6.dp),
                                                        horizontalAlignment = Alignment.End
                                                    ) {
                                                        Text(
                                                            text = if (discRs > 0.0) formatRsCompact(discRs) else "-",
                                                            fontSize = 8.5.sp,
                                                            color = if (discRs > 0.0) TeaRed else inkMuted,
                                                            fontWeight = if (discRs > 0.0) FontWeight.Bold else FontWeight.Normal,
                                                            maxLines = 1
                                                        )
                                                        if (discRs > 0.0 && discPct > 0.0) {
                                                            Text(
                                                                text = formatDiscountPercent(discPct),
                                                                fontSize = 7.5.sp,
                                                                color = inkMuted,
                                                                maxLines = 1
                                                            )
                                                        }
                                                    }
                                                    InvVDivider(gridBorder)
                                                    // Amount
                                                    Text(
                                                        text = formatRsCompact(item.amount),
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = TeaGreenDark,
                                                        textAlign = TextAlign.End,
                                                        maxLines = 1,
                                                        modifier = Modifier
                                                            .weight(0.18f)
                                                            .padding(horizontal = 4.dp, vertical = 6.dp)
                                                    )
                                                }
                                                HorizontalDivider(color = gridBorder, thickness = 0.7.dp)
                                            }

                                            // Table TOTALS Row
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(softHeader)
                                                    .height(IntrinsicSize.Min),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "TOTAL",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = TeaGreenDark,
                                                    modifier = Modifier
                                                        .weight(0.25f)
                                                        .padding(horizontal = 4.dp, vertical = 6.dp)
                                                )
                                                InvVDivider(gridBorder)
                                                Text(
                                                    text = formatNumberClean(totalCtns),
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = TeaGreenDark,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 1,
                                                    modifier = Modifier.weight(0.09f).padding(horizontal = 2.dp, vertical = 6.dp)
                                                )
                                                InvVDivider(gridBorder)
                                                Text(
                                                    text = formatNumberClean(totalPkts),
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = TeaGreenDark,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 1,
                                                    modifier = Modifier.weight(0.09f).padding(horizontal = 2.dp, vertical = 6.dp)
                                                )
                                                InvVDivider(gridBorder)
                                                Text(
                                                    text = formatNumberClean(totalMergedKgs),
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = TeaGreenPrimary,
                                                    textAlign = TextAlign.End,
                                                    maxLines = 1,
                                                    modifier = Modifier.weight(0.11f).padding(horizontal = 3.dp, vertical = 6.dp)
                                                )
                                                InvVDivider(gridBorder)
                                                Text(
                                                    text = formatRsCompact(totalMergedGross),
                                                    fontSize = 8.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = inkDark,
                                                    textAlign = TextAlign.End,
                                                    maxLines = 1,
                                                    modifier = Modifier.weight(0.16f).padding(horizontal = 3.dp, vertical = 6.dp)
                                                )
                                                InvVDivider(gridBorder)
                                                Text(
                                                    text = formatRsCompact(totalItemDiscount),
                                                    fontSize = 8.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (totalItemDiscount > 0.0) TeaRed else inkDark,
                                                    textAlign = TextAlign.End,
                                                    maxLines = 1,
                                                    modifier = Modifier.weight(0.12f).padding(horizontal = 3.dp, vertical = 6.dp)
                                                )
                                                InvVDivider(gridBorder)
                                                Text(
                                                    text = formatRsCompact(totalItemAmount),
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = TeaGreenDark,
                                                    textAlign = TextAlign.End,
                                                    maxLines = 1,
                                                    modifier = Modifier.weight(0.18f).padding(horizontal = 4.dp, vertical = 6.dp)
                                                )
                                            }
                                        }

                                        // 4. INVOICE TOTALS BLOCK & AMOUNT IN WORDS
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .border(1.dp, gridBorder, RoundedCornerShape(4.dp))
                                        ) {
                                            Spacer(modifier = Modifier.height(3.dp))
                                            InvoiceLedgerRow("Sub Total", formatRs(subTotal), inkDark)
                                            if (tx.discountAmount > 0.0) {
                                                InvoiceLedgerRow("Discount (-)", formatRs(tx.discountAmount), TeaRed)
                                            }
                                            if (tx.taxAmount > 0.0) {
                                                InvoiceLedgerRow("Tax (+)", formatRs(tx.taxAmount), inkDark)
                                            }
                                            Spacer(modifier = Modifier.height(3.dp))

                                            // Highlighted INVOICE TOTAL Band
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(TeaGreenDark)
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "INVOICE TOTAL",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = TeaGold,
                                                    letterSpacing = 0.8.sp
                                                )
                                                Text(
                                                    text = formatRs(tx.totalAmount),
                                                    fontSize = 15.5.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = Color.White
                                                )
                                            }

                                            // Amount In Words Strip
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(zebraTint)
                                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    text = "AMOUNT IN WORDS",
                                                    fontSize = 8.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = TeaGreenPrimary,
                                                    letterSpacing = 0.5.sp
                                                )
                                                Text(
                                                    text = wordsText,
                                                    fontSize = 10.5.sp,
                                                    fontStyle = FontStyle.Italic,
                                                    fontWeight = FontWeight.Medium,
                                                    color = inkDark,
                                                    lineHeight = 14.sp
                                                )
                                            }
                                            HorizontalDivider(color = gridBorder, thickness = 0.8.dp)

                                            // Payment & Party Balance Ledger
                                            Spacer(modifier = Modifier.height(3.dp))
                                            InvoiceLedgerRow("Received", formatRs(tx.paidAmount), TeaGreen)
                                            InvoiceLedgerRow(
                                                "Balance Due",
                                                formatRs(billBalance),
                                                if (billBalance > 0.01) TeaRed else TeaGreen,
                                                bold = true
                                            )
                                            HorizontalDivider(
                                                color = gridBorder.copy(alpha = 0.7f),
                                                thickness = 0.6.dp,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                            )
                                            InvoiceLedgerRow("Previous Balance", formatRs(prevBalance), inkMuted)
                                            InvoiceLedgerRow("Current Balance", formatRs(currBalance), inkDark, bold = true)
                                            if (totalSaved > 0.0) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                                        .background(TeaGreen.copy(alpha = 0.12f), RoundedCornerShape(4.dp))
                                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text("Total Savings", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TeaGreenDark)
                                                    Text(formatRs(totalSaved), fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = TeaGreenDark)
                                                }
                                            } else {
                                                Spacer(modifier = Modifier.height(4.dp))
                                            }
                                        }

                                        // 5. NOTES / TERMS & DUAL SIGNATURES
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (tx.notes.isNotBlank()) {
                                                Text(
                                                    text = "Notes: ${tx.notes}",
                                                    fontSize = 9.5.sp,
                                                    color = inkDark,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                            Text(
                                                text = "Terms: Please verify goods upon delivery. Thank you for your business!",
                                                fontSize = 8.5.sp,
                                                color = inkMuted,
                                                fontStyle = FontStyle.Italic
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(14.dp))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 4.dp, vertical = 2.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                HorizontalDivider(color = inkDark, thickness = 0.8.dp, modifier = Modifier.width(116.dp))
                                                Spacer(modifier = Modifier.height(3.dp))
                                                Text("Receiver Signature", fontSize = 9.sp, fontWeight = FontWeight.Medium, color = inkMuted)
                                            }
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                HorizontalDivider(color = inkDark, thickness = 0.8.dp, modifier = Modifier.width(116.dp))
                                                Spacer(modifier = Modifier.height(3.dp))
                                                Text("Authorized Signature", fontSize = 9.sp, fontWeight = FontWeight.Medium, color = inkMuted)
                                            }
                                        }
                                    }
                                    // Bottom Emerald Footer Accent Strip
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(softHeader)
                                            .padding(vertical = 5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Travel Khata • Official Wholesale Invoice",
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TeaGreenPrimary,
                                            letterSpacing = 0.5.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Bottom Action Bar
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        tonalElevation = 4.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onDelete,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete Bill", tint = TeaRed)
                            }
                            OutlinedButton(
                                onClick = {
                                    val saved = InvoicePdfGenerator.downloadInvoicePdf(context, tx, profile, partyPhone, partyAddress)
                                    Toast.makeText(context, "Downloaded to $saved", Toast.LENGTH_LONG).show()
                                },
                                modifier = Modifier
                                    .weight(0.85f)
                                    .heightIn(min = 48.dp)
                                    .testTag("download_bill_pdf_bottom_button"),
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = "Download PDF", modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("PDF", fontSize = 11.5.sp, maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    WhatsAppShareHelper.shareInvoiceToWhatsApp(context, tx, profile, partyPhone, partyAddress)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = TeaWhatsApp),
                                modifier = Modifier
                                    .weight(1.25f)
                                    .heightIn(min = 48.dp)
                                    .testTag("whatsapp_invoice_bottom_button"),
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send on WhatsApp", tint = Color.White, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("WhatsApp", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    InvoicePdfGenerator.shareInvoicePdf(context, tx, profile, partyPhone, partyAddress)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = TeaGreenPrimary),
                                modifier = Modifier
                                    .weight(0.95f)
                                    .heightIn(min = 48.dp)
                                    .testTag("share_bill_pdf_bottom_button"),
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = "Share PDF", modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("Share", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatRsCompact(amount: Double): String {
    val clean = if (amount % 1.0 == 0.0) {
        String.format(java.util.Locale.US, "%,.0f", amount)
    } else {
        String.format(java.util.Locale.US, "%,.2f", amount)
    }
    return "Rs $clean"
}

@Composable
private fun InvHeaderCell(text: String, modifier: Modifier, align: TextAlign) {
    Text(
        text = text,
        fontSize = 8.sp,
        fontWeight = FontWeight.ExtraBold,
        color = Color.White,
        textAlign = align,
        lineHeight = 10.sp,
        modifier = modifier.padding(horizontal = 4.dp, vertical = 6.dp)
    )
}

@Composable
private fun InvVDivider(color: Color) {
    Box(
        modifier = Modifier
            .width(0.8.dp)
            .fillMaxHeight()
            .background(color)
    )
}

@Composable
private fun InvoiceMetaRow(label: String, value: String, valueColor: Color, boldValue: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 9.5.sp, color = Color(0xFF4F5E55))
        Text(
            text = value,
            fontSize = 10.sp,
            fontWeight = if (boldValue) FontWeight.Bold else FontWeight.Medium,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun InvoiceLedgerRow(label: String, value: String, valueColor: Color, bold: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            color = Color(0xFF3A443E),
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            fontSize = 11.5.sp,
            fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = valueColor,
            textAlign = TextAlign.End
        )
    }
}
