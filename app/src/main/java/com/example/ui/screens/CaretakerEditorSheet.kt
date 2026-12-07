package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.Caretaker

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CaretakerEditorSheet(
    initialCaretaker: Caretaker?,
    onDismiss: () -> Unit,
    onSave: (Caretaker) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(initialCaretaker?.name ?: "") }
    var relationship by remember { mutableStateOf(initialCaretaker?.relationship ?: "Home Nurse") }
    var phone by remember { mutableStateOf(initialCaretaker?.phoneNumber ?: "") }
    var primaryContact by remember { mutableStateOf(initialCaretaker?.primaryContact ?: true) }
    var smsEnabled by remember { mutableStateOf(initialCaretaker?.smsAlertsEnabled ?: true) }
    var callEnabled by remember { mutableStateOf(initialCaretaker?.callAlertsEnabled ?: true) }
    var notes by remember { mutableStateOf(initialCaretaker?.notes ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (initialCaretaker == null) "Add Home-Taker / Caretaker" else "Edit Caretaker",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Receives automatic SMS & call alerts when a dose is missed",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it; errorMsg = null },
                label = { Text("Caretaker Name *") },
                placeholder = { Text("e.g. Priya Sharma") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("caretaker_name_input")
            )

            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it; errorMsg = null },
                label = { Text("Mobile / Phone Number *") },
                placeholder = { Text("e.g. +919876543210") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("caretaker_phone_input")
            )

            Text("Relationship / Role", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Home Nurse", "Daughter", "Son", "Spouse", "Parent", "Caregiver").forEach { role ->
                    FilterChip(
                        selected = relationship.equals(role, ignoreCase = true),
                        onClick = { relationship = role },
                        label = { Text(role) }
                    )
                }
            }
            OutlinedTextField(
                value = relationship,
                onValueChange = { relationship = it },
                label = { Text("Custom Relationship Label") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Primary Caretaker", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "First contact alerted & called on missed doses",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = primaryContact, onCheckedChange = { primaryContact = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Automatic SMS Alerts", style = MaterialTheme.typography.titleSmall)
                        Switch(checked = smsEnabled, onCheckedChange = { smsEnabled = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Urgent Call Alert", style = MaterialTheme.typography.titleSmall)
                        Switch(checked = callEnabled, onCheckedChange = { callEnabled = it })
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Instructions / Shift Timing (Optional)") },
                placeholder = { Text("e.g. Evening home-taker, call twice if needed") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            if (errorMsg != null) {
                Text(
                    text = errorMsg!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Button(
                onClick = {
                    if (name.isBlank()) {
                        errorMsg = "Please enter the caretaker's name."
                        return@Button
                    }
                    if (phone.trim().length < 3) {
                        errorMsg = "Please enter a valid phone number."
                        return@Button
                    }
                    onSave(
                        (initialCaretaker ?: Caretaker()).copy(
                            name = name.trim(),
                            relationship = relationship.trim().ifBlank { "Family" },
                            phoneNumber = phone.trim(),
                            primaryContact = primaryContact,
                            smsAlertsEnabled = smsEnabled,
                            callAlertsEnabled = callEnabled,
                            notes = notes.trim()
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_caretaker_button")
            ) {
                Text(if (initialCaretaker == null) "Save Caretaker" else "Update Caretaker")
            }
        }
    }
}
