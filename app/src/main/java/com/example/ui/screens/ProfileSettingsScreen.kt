package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Translate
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.auth.GoogleSignInButton
import com.example.model.PatientProfile

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSettingsScreen(
    patients: List<PatientProfile>,
    profile: PatientProfile,
    isGuestMode: Boolean,
    userEmail: String?,
    hasNotificationPermission: Boolean,
    hasSmsPermission: Boolean,
    hasCallPermission: Boolean,
    onSelectPatient: (String) -> Unit,
    onAddNewPatient: () -> Unit,
    onDeletePatient: (String) -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestSms: () -> Unit,
    onRequestCall: () -> Unit,
    onSaveProfile: (PatientProfile) -> Unit,
    onGoogleSignInSuccess: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var patientName by remember(profile.id, profile.patientName) { mutableStateOf(profile.patientName) }
    var patientAge by remember(profile.id, profile.patientAge) { mutableStateOf(profile.patientAge) }
    var conditionName by remember(profile.id, profile.conditionName) { mutableStateOf(profile.conditionName) }

    var doctorName by remember(profile.id, profile.doctorName) { mutableStateOf(profile.doctorName) }
    var doctorSpecialty by remember(profile.id, profile.doctorSpecialty) { mutableStateOf(profile.doctorSpecialty) }
    var clinicName by remember(profile.id, profile.clinicName) { mutableStateOf(profile.clinicName) }
    var doctorPhone by remember(profile.id, profile.doctorPhone) { mutableStateOf(profile.doctorPhone) }
    var languageCode by remember(profile.id, profile.languageCode) { mutableStateOf(profile.languageCode) }

    LaunchedEffect(profile) {
        patientName = profile.patientName
        patientAge = profile.patientAge
        conditionName = profile.conditionName
        doctorName = profile.doctorName
        doctorSpecialty = profile.doctorSpecialty
        clinicName = profile.clinicName
        doctorPhone = profile.doctorPhone
        languageCode = profile.languageCode
    }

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
                        text = "Unique Patient Profiles",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Switch between patients or add a new patient profile",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = onAddNewPatient,
                    modifier = Modifier.testTag("profile_add_patient_button")
                ) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Patient")
                }
            }
        }

        // Patient Profiles Switcher Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Managed Patients (${patients.size})", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        patients.forEach { p ->
                            val isSelected = p.id == profile.id
                            FilterChip(
                                selected = isSelected,
                                onClick = { onSelectPatient(p.id) },
                                label = {
                                    Text(
                                        if (p.patientAge.isNotBlank()) "${p.patientName} (${p.patientAge})" else p.patientName
                                    )
                                },
                                trailingIcon = if (patients.size > 1) {
                                    {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete ${p.patientName}",
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable { onDeletePatient(p.id) }
                                        )
                                    }
                                } else null
                            )
                        }
                    }
                }
            }
        }

        // Patient Customization Card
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
                        Icon(Icons.Rounded.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Edit Selected Patient", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = patientName,
                            onValueChange = { patientName = it },
                            label = { Text("Patient Name *") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(2f)
                                .testTag("profile_patient_name_input")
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
                        label = { Text("Primary Condition / Care Plan") },
                        placeholder = { Text("e.g. Type 2 Diabetes, Blood Pressure") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Doctor Customization Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.LocalHospital,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Doctor & Clinic Info",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (doctorPhone.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    val clean = com.example.alarm.CareDoseAlarmScheduler.sanitizePhoneNumber(doctorPhone)
                                    if (clean.isNotEmpty()) {
                                        try {
                                            context.startActivity(
                                                Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(clean)}"))
                                            )
                                        } catch (_: Exception) {
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Call")
                            }
                        }
                    }

                    OutlinedTextField(
                        value = doctorName,
                        onValueChange = { doctorName = it },
                        label = { Text("Doctor Name") },
                        placeholder = { Text("e.g. Dr. Arvind Kapoor") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_doctor_name_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = doctorSpecialty,
                            onValueChange = { doctorSpecialty = it },
                            label = { Text("Specialty") },
                            placeholder = { Text("Cardiologist") },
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
                }
            }
        }

        // Language & Save Card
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
                        Icon(Icons.Rounded.Translate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("App Language", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = languageCode == "en",
                            onClick = { languageCode = "en" },
                            label = { Text("English") }
                        )
                        FilterChip(
                            selected = languageCode == "hi",
                            onClick = { languageCode = "hi" },
                            label = { Text("हिन्दी / Hinglish") }
                        )
                    }

                    Button(
                        onClick = {
                            onSaveProfile(
                                profile.copy(
                                    patientName = patientName.trim().ifBlank { "Patient" },
                                    patientAge = patientAge.trim(),
                                    conditionName = conditionName.trim(),
                                    doctorName = doctorName.trim(),
                                    doctorSpecialty = doctorSpecialty.trim(),
                                    clinicName = clinicName.trim(),
                                    doctorPhone = doctorPhone.trim(),
                                    languageCode = languageCode,
                                    selected = true
                                )
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_profile_button")
                    ) {
                        Text("Save Patient & Doctor Profile")
                    }
                }
            }
        }

        // Permissions Checklist
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Alert & Escalation Permissions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    PermissionRow("Patient Dose Notifications", hasNotificationPermission, onRequestNotifications)
                    PermissionRow("Automatic Caretaker SMS", hasSmsPermission, onRequestSms)
                    PermissionRow("Direct Call Caretaker", hasCallPermission, onRequestCall)
                }
            }
        }

        // Account & Sync Mode
        item {
            var signInError by remember { mutableStateOf<String?>(null) }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            ) {
                if (isGuestMode) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Device-Only Mode (No Sign-In)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Your patient profiles, medicines, and caretaker alerts are saved locally on this device. Sign in with Google anytime to enable cloud sync.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (signInError != null) {
                            Text(
                                text = signInError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        GoogleSignInButton(
                            onAuthSuccess = {
                                signInError = null
                                onGoogleSignInSuccess()
                            },
                            onAuthError = { msg -> signInError = msg }
                        )
                        TextButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .align(Alignment.End)
                                .testTag("exit_guest_mode_button")
                        ) {
                            Text("Back to Welcome Screen")
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Signed in account", style = MaterialTheme.typography.labelMedium)
                            Text(
                                text = userEmail ?: "Google Account",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sign Out")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    onGrant: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (granted) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("Granted", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
            }
        } else {
            OutlinedButton(onClick = onGrant) {
                Text("Allow")
            }
        }
    }
}
