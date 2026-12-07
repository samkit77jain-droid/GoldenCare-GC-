package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.alarm.CareDoseAlarmScheduler
import com.example.model.AppCopy
import com.example.model.Caretaker
import com.example.model.DoseLog
import com.example.model.DoseStatus
import com.example.model.Medication
import com.example.model.PatientProfile
import com.example.viewmodel.CareDoseDashboardData

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CaretakersScreen(
    data: CareDoseDashboardData,
    hasSmsPermission: Boolean,
    hasCallPermission: Boolean,
    onRequestSmsPermission: () -> Unit,
    onRequestCallPermission: () -> Unit,
    onAddCaretaker: () -> Unit,
    onEditCaretaker: (Caretaker) -> Unit,
    onDeleteCaretaker: (String) -> Unit,
    onSaveEscalationSettings: (PatientProfile) -> Unit,
    onTestEscalationNow: (Medication) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val profile = data.profile
    val isHindi = AppCopy.isHindi(profile.languageCode)

    var graceMinutes by remember(profile.id, profile.gracePeriodMinutes) {
        mutableLongStateOf(profile.gracePeriodMinutes)
    }
    var autoSms by remember(profile.id, profile.autoSmsEnabled) {
        mutableStateOf(profile.autoSmsEnabled)
    }
    var autoCall by remember(profile.id, profile.autoCallPromptEnabled) {
        mutableStateOf(profile.autoCallPromptEnabled)
    }
    var smsTemplate by remember(profile.id, profile.customSmsTemplate) {
        mutableStateOf(profile.customSmsTemplate)
    }

    LaunchedEffect(profile) {
        graceMinutes = profile.gracePeriodMinutes
        autoSms = profile.autoSmsEnabled
        autoCall = profile.autoCallPromptEnabled
        smsTemplate = profile.customSmsTemplate
    }

    val escalationHistory = remember(data.doseLogs) {
        data.doseLogs.filter { it.statusEnum == DoseStatus.MISSED || it.caretakerNotified }.take(10)
    }

    val previewMed = data.medications.firstOrNull { it.active } ?: Medication(
        id = "test_med",
        patientId = profile.id,
        name = "Metformin",
        dosage = "500 mg",
        scheduleTimes = listOf("08:00")
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isHindi) "केयरटेकर: ${profile.patientName}" else "Caretakers for ${profile.patientName}",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Home-takers notified automatically when a dose is missed",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = onAddCaretaker,
                    modifier = Modifier.testTag("add_caretaker_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isHindi) "जोड़ें" else "Add")
                }
            }
        }

        if (data.caretakers.isEmpty()) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.PersonAdd,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(42.dp)
                        )
                        Text("No Caretaker Added Yet", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Add a family member or home-taker's name & mobile number for ${profile.patientName} so Goldencare triggers automatic SMS or Call alerts if a dose is missed.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        Button(onClick = onAddCaretaker) {
                            Text(AppCopy.addCaretaker(profile.languageCode))
                        }
                    }
                }
            }
        } else {
            items(items = data.caretakers, key = { it.id }) { ct ->
                CaretakerCard(
                    caretaker = ct,
                    sampleSmsText = CareDoseAlarmScheduler.formatSmsTemplate(
                        template = smsTemplate,
                        patientName = profile.patientName,
                        medicineName = previewMed.name,
                        dosage = previewMed.dosage,
                        timeSlot = previewMed.scheduleTimes.firstOrNull() ?: "08:00"
                    ),
                    onCall = {
                        val clean = CareDoseAlarmScheduler.sanitizePhoneNumber(ct.phoneNumber)
                        if (clean.isNotEmpty()) {
                            try {
                                context.startActivity(CareDoseAlarmScheduler.buildCallIntent(context, clean))
                            } catch (_: Exception) {
                            }
                        }
                    },
                    onSms = { msg ->
                        val clean = CareDoseAlarmScheduler.sanitizePhoneNumber(ct.phoneNumber)
                        if (clean.isNotEmpty()) {
                            try {
                                context.startActivity(CareDoseAlarmScheduler.buildSmsComposerIntent(clean, msg))
                            } catch (_: Exception) {
                            }
                        }
                    },
                    onEdit = { onEditCaretaker(ct) },
                    onDelete = { onDeleteCaretaker(ct.id) }
                )
            }
        }

        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Automated Missed-Dose Escalation",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = "Timeframe after scheduled alert before escalating",
                        style = MaterialTheme.typography.titleSmall
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1L, 5L, 10L, 15L, 30L, 60L).forEach { mins ->
                            FilterChip(
                                selected = graceMinutes == mins,
                                onClick = { graceMinutes = mins },
                                label = { Text("${mins}m") }
                            )
                        }
                    }

                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Automatic Background SMS", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        if (hasSmsPermission) "SMS permission granted — dispatches automatically"
                                        else "Tap Grant SMS or fallback to quick SMS notification",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = autoSms,
                                    onCheckedChange = { enabled ->
                                        autoSms = enabled
                                        if (enabled && !hasSmsPermission) {
                                            onRequestSmsPermission()
                                        }
                                    }
                                )
                            }
                            if (autoSms && !hasSmsPermission) {
                                OutlinedButton(onClick = onRequestSmsPermission) {
                                    Icon(Icons.Rounded.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Grant SMS Permission")
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Urgent Voice Call Caretaker Alert", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        if (hasCallPermission) "Direct Call permission granted on alert action"
                                        else "Opens dialer with caretaker number ready",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = autoCall,
                                    onCheckedChange = { enabled ->
                                        autoCall = enabled
                                        if (enabled && !hasCallPermission) {
                                            onRequestCallPermission()
                                        }
                                    }
                                )
                            }
                            if (autoCall && !hasCallPermission) {
                                OutlinedButton(onClick = onRequestCallPermission) {
                                    Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Grant Call Permission")
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = smsTemplate,
                        onValueChange = { smsTemplate = it },
                        label = { Text("Custom SMS Message Template") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("{patient}", "{medicine}", "{dosage}", "{time}").forEach { token ->
                            AssistChip(
                                onClick = { smsTemplate = "$smsTemplate $token".trim() },
                                label = { Text("+$token", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    Text(
                        text = "Preview: " + CareDoseAlarmScheduler.formatSmsTemplate(
                            template = smsTemplate,
                            patientName = profile.patientName,
                            medicineName = previewMed.name,
                            dosage = previewMed.dosage,
                            timeSlot = previewMed.scheduleTimes.firstOrNull() ?: "08:00"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                onSaveEscalationSettings(
                                    profile.copy(
                                        gracePeriodMinutes = graceMinutes,
                                        autoSmsEnabled = autoSms,
                                        autoCallPromptEnabled = autoCall,
                                        customSmsTemplate = smsTemplate
                                    )
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_escalation_rules_button")
                        ) {
                            Text("Save Rules")
                        }
                        OutlinedButton(
                            onClick = { onTestEscalationNow(previewMed) },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.secondary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("test_escalation_button")
                        ) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Test Escalation")
                        }
                    }
                }
            }
        }

        if (escalationHistory.isNotEmpty()) {
            item {
                Text(
                    "Recent Missed-Dose Alerts",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            items(items = escalationHistory, key = { it.id }) { log ->
                EscalationLogRow(log = log)
            }
        }
    }
}

@Composable
private fun CaretakerCard(
    caretaker: Caretaker,
    sampleSmsText: String,
    onCall: () -> Unit,
    onSms: (String) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caretaker_card_${caretaker.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = caretaker.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (caretaker.primaryContact) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.Star,
                                        contentDescription = null,
                                        modifier = Modifier.size(12.dp),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        "Primary",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = "${caretaker.relationship} • ${caretaker.phoneNumber}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (caretaker.notes.isNotBlank()) {
                        Text(
                            text = caretaker.notes,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit ${caretaker.name}")
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete ${caretaker.name}",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onCall,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Call Now")
                }
                OutlinedButton(
                    onClick = { onSms(sampleSmsText) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Send SMS")
                }
            }
        }
    }
}

@Composable
private fun EscalationLogRow(log: DoseLog) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${log.medicationName} (${log.dosage})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${log.dateKey} • ${log.scheduledTime}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = log.note.ifBlank { "Escalated via ${log.escalationChannel} to ${log.caretakerName}" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}
