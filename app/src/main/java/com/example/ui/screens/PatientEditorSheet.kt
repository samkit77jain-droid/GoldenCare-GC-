package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import com.example.model.PatientProfile

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatientEditorSheet(
    initialPatient: PatientProfile?,
    onDismiss: () -> Unit,
    onSave: (PatientProfile) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var patientName by remember { mutableStateOf(initialPatient?.patientName ?: "") }
    var patientAge by remember { mutableStateOf(initialPatient?.patientAge ?: "") }
    var conditionName by remember { mutableStateOf(initialPatient?.conditionName ?: "") }
    var doctorName by remember { mutableStateOf(initialPatient?.doctorName ?: "") }
    var doctorSpecialty by remember { mutableStateOf(initialPatient?.doctorSpecialty ?: "") }
    var clinicName by remember { mutableStateOf(initialPatient?.clinicName ?: "") }
    var doctorPhone by remember { mutableStateOf(initialPatient?.doctorPhone ?: "") }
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (initialPatient == null) "New Patient Profile" else "Edit Patient Profile",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Manage separate medicine schedules, doctor & caretakers",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = patientName,
                    onValueChange = { patientName = it; errorMsg = null },
                    label = { Text("Patient Name *") },
                    placeholder = { Text("e.g. Sunita Devi") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(2f)
                        .testTag("sheet_patient_name_input")
                )
                OutlinedTextField(
                    value = patientAge,
                    onValueChange = { patientAge = it },
                    label = { Text("Age") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = conditionName,
                onValueChange = { conditionName = it },
                label = { Text("Primary Health Condition") },
                placeholder = { Text("e.g. Diabetes, Hypertension") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = doctorName,
                onValueChange = { doctorName = it },
                label = { Text("Prescribing Doctor Name") },
                placeholder = { Text("e.g. Dr. Arvind Kapoor") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = doctorSpecialty,
                    onValueChange = { doctorSpecialty = it },
                    label = { Text("Specialty") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = clinicName,
                    onValueChange = { clinicName = it },
                    label = { Text("Clinic / Hospital") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = doctorPhone,
                onValueChange = { doctorPhone = it },
                label = { Text("Doctor Phone Number") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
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
                    if (patientName.isBlank()) {
                        errorMsg = "Please enter the patient's name."
                        return@Button
                    }
                    onSave(
                        (initialPatient ?: PatientProfile(selected = true)).copy(
                            patientName = patientName.trim(),
                            patientAge = patientAge.trim(),
                            conditionName = conditionName.trim(),
                            doctorName = doctorName.trim(),
                            doctorSpecialty = doctorSpecialty.trim(),
                            clinicName = clinicName.trim(),
                            doctorPhone = doctorPhone.trim(),
                            selected = true
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_new_patient_button")
            ) {
                Text(if (initialPatient == null) "Create Patient Profile" else "Update Patient Profile")
            }
        }
    }
}
