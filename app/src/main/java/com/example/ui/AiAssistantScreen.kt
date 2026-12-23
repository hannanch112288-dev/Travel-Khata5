package com.example.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Party
import com.example.data.TeaItem
import com.example.ui.theme.TeaGreenPrimary
import com.example.viewmodel.AiViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAssistantScreen(
    aiViewModel: AiViewModel,
    parties: List<Party>,
    items: List<TeaItem>
) {
    val messages by aiViewModel.messages.collectAsState()
    val isLoading by aiViewModel.isLoading.collectAsState()
    var inputMessage by remember { mutableStateOf("") }

    val ledgerContext = buildString {
        append("Parties Summary:\n")
        parties.forEach { append("- ${it.name} (${it.partyType}): Balance = ${it.currentBalance}\n") }
        append("\nTea Inventory & Grades Summary:\n")
        items.forEach { append("- ${it.name} [Cat: ${it.category}]: ${it.stockCtns} CTN (${it.ctnStockKgs} kg), ${it.stockPkts} PKT (${it.pktStockKgs} kg), ${it.stockBdls} BDL (${it.bdlStockKgs} kg) | Purchase PKT: ${it.purchasePktRate}, CTN: ${it.purchaseCtnRate} | Sale PKT: ${it.salePktRate}, CTN: ${it.saleCtnRate}\n") }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Travel Khata AI Assistant", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f))
            )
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
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages) { msg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            color = if (msg.isUser) TeaGreenPrimary else MaterialTheme.colorScheme.surface,
                            shape = MaterialTheme.shapes.medium,
                            tonalElevation = 2.dp,
                            modifier = Modifier.widthIn(max = 300.dp)
                        ) {
                            Text(
                                text = msg.text,
                                modifier = Modifier.padding(12.dp),
                                color = if (msg.isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
                if (isLoading) {
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = TeaGreenPrimary)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputMessage,
                    onValueChange = { inputMessage = it },
                    placeholder = { Text("Ask about accounts, stock, or invoices...") },
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.medium,
                    singleLine = true
                )
                IconButton(
                    onClick = {
                        if (inputMessage.isNotBlank()) {
                            aiViewModel.askQuestion(inputMessage, ledgerContext)
                            inputMessage = ""
                        }
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Send, contentDescription = "Send", tint = TeaGreenPrimary)
                }
            }
        }
    }
}
