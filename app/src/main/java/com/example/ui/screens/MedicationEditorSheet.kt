package com.example.ui.screens

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.MealRelation
import com.example.model.Medication
import com.example.model.MedicationForm
import com.example.ui.components.MedicationShapeBadge
import com.example.ui.components.parseHexColor
import com.example.ui.theme.PillColorOptions
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MedicationEditorSheet(
    initialMedication: Medication?,
    defaultDoctorName: String,
    defaultConditionTag: String,
    onDismiss: () -> Unit,
    onSave: (Medication) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember { mutableStateOf(initialMedication?.name ?: "") }
    var dosage by remember { mutableStateOf(initialMedication?.dosage ?: "500 mg") }
    var selectedForm by remember { mutableStateOf(initialMedication?.formEnum ?: MedicationForm.TABLET) }
    var colorHex by remember { mutableStateOf(initialMedication?.colorHex ?: PillColorOptions.first()) }
    var mealRelation by remember { mutableStateOf(initialMedication?.mealEnum ?: MealRelation.AFTER_FOOD) }
    var doctorName by remember {
        mutableStateOf(initialMedication?.doctorName?.ifBlank { defaultDoctorName } ?: defaultDoctorName)
    }
    var conditionTag by remember {
        mutableStateOf(initialMedication?.conditionTag?.ifBlank { defaultConditionTag } ?: defaultConditionTag)
    }
    var instructions by remember { mutableStateOf(initialMedication?.instructions ?: "") }
    var stockStr by remember { mutableStateOf((initialMedication?.stockCount ?: 30L).toString()) }
    var refillStr by remember { mutableStateOf((initialMedication?.refillThreshold ?: 5L).toString()) }
    var notifyCaretaker by remember { mutableStateOf(initialMedication?.notifyCaretakerOnMiss ?: true) }
    var active by remember { mutableStateOf(initialMedication?.active ?: true) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val times = remember {
        mutableStateListOf<String>().apply {
            addAll(initialMedication?.scheduleTimes?.ifEmpty { listOf("08:00") } ?: listOf("08:00"))
        }
    }
    val selectedDays = remember {
        mutableStateListOf<Long>().apply {
            addAll(initialMedication?.daysOfWeek?.ifEmpty { listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L) }
                ?: listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L))
        }
    }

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
            // Header + Live Pill Preview
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MedicationShapeBadge(
                    form = selectedForm,
                    colorHex = colorHex,
                    size = 52.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (initialMedication == null) "Customize New Medicine" else "Edit Medicine",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Every detail, time slot & caretaker alert is customizable",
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
                onValueChange = { name = it; validationError = null },
                label = { Text("Medicine Name *") },
                placeholder = { Text("e.g. Metformin, Telma 40, Dolo 650") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("med_name_input")
            )

            OutlinedTextField(
                value = dosage,
                onValueChange = { dosage = it; validationError = null },
                label = { Text("Dosage / Strength *") },
                placeholder = { Text("e.g. 500 mg, 1 tablet, 10 ml") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("med_dosage_input")
            )

            // Quick unit append chips
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("1 tablet", "500 mg", "250 mg", "10 ml", "2 drops", "1 puff").forEach { preset ->
                    AssistChip(
                        onClick = { dosage = preset },
                        label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            // Medicine Form
            Text("Medicine Form", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MedicationForm.entries.forEach { form ->
                    FilterChip(
                        selected = selectedForm == form,
                        onClick = { selectedForm = form },
                        label = { Text(form.labelEn) }
                    )
                }
            }

            // Pill Color Swatches
            Text("Pill / Bottle Color", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PillColorOptions.forEach { hex ->
                    val c = parseHexColor(hex)
                    val isSelected = colorHex.equals(hex, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(c)
                            .then(
                                if (isSelected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                else Modifier
                            )
                            .clickable { colorHex = hex },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = "Selected color",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Meal Instruction
            Text("Food / Meal Timing", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MealRelation.entries.forEach { meal ->
                    FilterChip(
                        selected = mealRelation == meal,
                        onClick = { mealRelation = meal },
                        label = { Text(meal.labelEn) }
                    )
                }
            }

            // Schedule Times
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Reminder Times (${times.size}/8)", style = MaterialTheme.typography.titleSmall)
                OutlinedButton(
                    onClick = {
                        if (times.size < 8) {
                            TimePickerDialog(
                                context,
                                { _, h, m ->
                                    val formatted = String.format(Locale.US, "%02d:%02d", h, m)
                                    if (!times.contains(formatted)) {
                                        times.add(formatted)
                                        times.sort()
                                    }
                                },
                                9,
                                0,
                                true
                            ).show()
                        }
                    },
                    modifier = Modifier.testTag("add_time_slot_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Pick Time")
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                times.forEach { t ->
                    AssistChip(
                        onClick = {
                            if (times.size > 1) times.remove(t)
                        },
                        label = { Text(t, fontWeight = FontWeight.Bold) },
                        leadingIcon = {
                            Icon(Icons.Rounded.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        trailingIcon = if (times.size > 1) {
                            { Icon(Icons.Rounded.Close, contentDescription = "Remove $t", modifier = Modifier.size(14.dp)) }
                        } else null
                    )
                }
            }

            // Quick time presets
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("08:00", "13:00", "19:00", "22:00").forEach { preset ->
                    FilterChip(
                        selected = times.contains(preset),
                        onClick = {
                            if (times.contains(preset)) {
                                if (times.size > 1) times.remove(preset)
                            } else if (times.size < 8) {
                                times.add(preset)
                                times.sort()
                            }
                        },
                        label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            // Days of Week
            Text("Days of Week", style = MaterialTheme.typography.titleSmall)
            val dayLabels = listOf(1L to "M", 2L to "T", 3L to "W", 4L to "T", 5L to "F", 6L to "S", 7L to "S")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                dayLabels.forEach { (dayNum, label) ->
                    val on = selectedDays.contains(dayNum)
                    Surface(
                        shape = CircleShape,
                        color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable {
                                if (on && selectedDays.size > 1) selectedDays.remove(dayNum)
                                else if (!on) selectedDays.add(dayNum)
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Doctor & Condition Customization
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = doctorName,
                    onValueChange = { doctorName = it },
                    label = { Text("Prescribing Doctor") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = conditionTag,
                    onValueChange = { conditionTag = it },
                    label = { Text("Condition / Reason") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = instructions,
                onValueChange = { instructions = it },
                label = { Text("Custom Instructions") },
                placeholder = { Text("e.g. Take with lukewarm water, avoid milk") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            // Stock & Refill
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = stockStr,
                    onValueChange = { stockStr = it.filter(Char::isDigit) },
                    label = { Text("Current Stock") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = refillStr,
                    onValueChange = { refillStr = it.filter(Char::isDigit) },
                    label = { Text("Refill Alert At") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            // Caretaker Alert & Active Toggles
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Alert Caretaker on Missed Dose", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Auto SMS / Call prompt if missed past grace time",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = notifyCaretaker, onCheckedChange = { notifyCaretaker = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Schedule Active", style = MaterialTheme.typography.titleSmall)
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
            }

            if (validationError != null) {
                Text(
                    text = validationError!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Button(
                onClick = {
                    if (name.isBlank()) {
                        validationError = "Please enter a medicine name."
                        return@Button
                    }
                    if (dosage.isBlank()) {
                        validationError = "Please enter dosage (e.g. 500 mg)."
                        return@Button
                    }
                    val med = (initialMedication ?: Medication()).copy(
                        name = name.trim(),
                        dosage = dosage.trim(),
                        form = selectedForm.name,
                        colorHex = colorHex,
                        mealRelation = mealRelation.name,
                        scheduleTimes = times.toList().sorted(),
                        daysOfWeek = selectedDays.toList().sorted(),
                        doctorName = doctorName.trim(),
                        conditionTag = conditionTag.trim(),
                        instructions = instructions.trim(),
                        stockCount = (stockStr.toLongOrNull() ?: 30L).coerceIn(0L, 10000L),
                        refillThreshold = (refillStr.toLongOrNull() ?: 5L).coerceIn(0L, 1000L),
                        notifyCaretakerOnMiss = notifyCaretaker,
                        active = active
                    )
                    onSave(med)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_medicine_button")
            ) {
                Text(if (initialMedication == null) "Save Medicine" else "Update Medicine")
            }
        }
    }
}
