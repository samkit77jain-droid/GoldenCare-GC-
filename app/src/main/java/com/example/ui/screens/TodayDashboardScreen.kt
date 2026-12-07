package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmsFailed
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppCopy
import com.example.model.DoseStatus
import com.example.model.Medication
import com.example.model.PatientProfile
import com.example.model.ScheduledDoseItem
import com.example.ui.components.AdherenceRing
import com.example.ui.components.MedicationShapeBadge
import com.example.viewmodel.CareDoseDashboardData
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class DayChip(
    val dateKey: String,
    val dayShort: String,
    val dayNum: String,
    val isToday: Boolean
)

@Composable
fun TodayDashboardScreen(
    data: CareDoseDashboardData,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onSelectPatient: (String) -> Unit,
    onAddPatient: () -> Unit,
    onSelectDate: (String) -> Unit,
    onMarkDose: (ScheduledDoseItem, DoseStatus) -> Unit,
    onEscalateMissedNow: (ScheduledDoseItem) -> Unit,
    onTestPatientReminder: () -> Unit,
    onOpenAddMedicine: () -> Unit,
    onOpenCaretakersTab: () -> Unit,
    onOpenProfileTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lang = data.profile.languageCode
    val isHindi = AppCopy.isHindi(lang)

    val dayChips = remember {
        val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dayFmt = SimpleDateFormat("EEE", Locale.US)
        val numFmt = SimpleDateFormat("dd", Locale.US)
        val todayKey = keyFmt.format(Date())
        (-2..4).map { offset ->
            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, offset) }
            val key = keyFmt.format(cal.time)
            DayChip(
                dateKey = key,
                dayShort = dayFmt.format(cal.time),
                dayNum = numFmt.format(cal.time),
                isToday = key == todayKey
            )
        }
    }

    val totalDoses = data.scheduledDoses.size
    val takenDoses = data.scheduledDoses.count { it.log?.statusEnum == DoseStatus.TAKEN }
    val lowStockMeds = remember(data.medications) { data.medications.filter { it.lowStock } }
    val primaryCaretaker = remember(data.caretakers) {
        data.caretakers.firstOrNull { it.primaryContact } ?: data.caretakers.firstOrNull()
    }

    val morningDoses = data.scheduledDoses.filter { it.scheduledTime < "12:00" }
    val afternoonDoses = data.scheduledDoses.filter { it.scheduledTime in "12:00".."16:59" }
    val eveningDoses = data.scheduledDoses.filter { it.scheduledTime in "17:00".."20:59" }
    val nightDoses = data.scheduledDoses.filter { it.scheduledTime >= "21:00" }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 0. Multi-Patient Switcher Strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                data.patients.forEach { p: PatientProfile ->
                    val active = p.id == data.profile.id
                    FilterChip(
                        selected = active,
                        onClick = { onSelectPatient(p.id) },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Person,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = p.patientName,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("patient_switch_${p.id}")
                    )
                }
                AssistChip(
                    onClick = onAddPatient,
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.PersonAdd,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(if (isHindi) "+ नया मरीज़" else "+ New Patient") },
                    modifier = Modifier.testTag("today_add_patient_chip")
                )
            }
        }

        // 1. Personalized Patient & Doctor Hero Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.84f)
                                )
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = AppCopy.todayGreeting(lang, data.profile.patientName),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                if (data.profile.conditionName.isNotBlank()) {
                                    Text(
                                        text = data.profile.conditionName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.86f)
                                    )
                                }
                                val doctorLine = if (data.profile.doctorName.isNotBlank()) {
                                    "Dr. ${data.profile.doctorName.removePrefix("Dr. ").removePrefix("Dr ")}" +
                                        if (data.profile.clinicName.isNotBlank()) " • ${data.profile.clinicName}" else ""
                                } else {
                                    if (isHindi) "डॉक्टर की जानकारी जोड़ें" else "Tap to customize Doctor & Patient info"
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .padding(top = 6.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onOpenProfileTab() }
                                        .padding(vertical = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LocalHospital,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = doctorLine,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (data.profile.doctorPhone.isNotBlank()) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        IconButton(
                                            onClick = {
                                                val clean = com.example.alarm.CareDoseAlarmScheduler.sanitizePhoneNumber(data.profile.doctorPhone)
                                                if (clean.isNotEmpty()) {
                                                    val dial = Intent(
                                                        Intent.ACTION_DIAL,
                                                        Uri.parse("tel:${Uri.encode(clean)}")
                                                    )
                                                    try {
                                                        context.startActivity(dial)
                                                    } catch (_: Exception) {
                                                    }
                                                }
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Call,
                                                contentDescription = "Call Doctor",
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            AdherenceRing(
                                takenCount = takenDoses,
                                totalCount = totalDoses
                            )
                        }

                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.14f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable { onOpenCaretakersTab() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (primaryCaretaker != null) {
                                        if (isHindi) {
                                            "केयरटेकर: ${primaryCaretaker.name} • मिस होने पर ${data.profile.gracePeriodMinutes} मि. बाद अलर्ट"
                                        } else {
                                            "Caretaker Guard: ${primaryCaretaker.name} • Auto SMS/Call after ${data.profile.gracePeriodMinutes}m"
                                        }
                                    } else {
                                        if (isHindi) "केयरटेकर जोड़ें ताकि डोज़ मिस होने पर SMS/कॉल जाए"
                                        else "Tap to add a Caretaker for missed-dose SMS & call alerts"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Notification permission prompt banner if needed
        if (!hasNotificationPermission) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    ),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Enable Dose Notifications",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "Allow alerts so the patient receives every scheduled medicine reminder.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onRequestNotificationPermission,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary
                            )
                        ) {
                            Text("Allow")
                        }
                    }
                }
            }
        }

        // 3. Date selector strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                dayChips.forEach { chip ->
                    val selected = chip.dateKey == data.selectedDateKey
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        tonalElevation = if (selected) 3.dp else 1.dp,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { onSelectDate(chip.dateKey) }
                            .testTag("date_chip_${chip.dateKey}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (chip.isToday) "TODAY" else chip.dayShort.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = chip.dayNum,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // 4. Quick actions row (Add Medicine & Test Patient Reminder)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onOpenAddMedicine,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("today_add_medicine_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(AppCopy.addMedicine(lang))
                }
                OutlinedButton(
                    onClick = onTestPatientReminder,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("test_patient_reminder_button")
                ) {
                    Icon(
                        Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isHindi) "अलर्ट टेस्ट" else "Test Alert")
                }
            }
        }

        // 5. Low stock alert banner
        if (lowStockMeds.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                    ),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Low stock: " + lowStockMeds.joinToString(", ") {
                                "${it.name} (${it.stockCount} left)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        // 6. Empty State or Grouped Dose Timeline
        if (data.scheduledDoses.isEmpty()) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_care_hero_1796621128701),
                            contentDescription = "No doses scheduled illustration",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp)
                                .clip(MaterialTheme.shapes.medium)
                        )
                        Text(
                            text = if (isHindi) "इस दिन कोई दवाई शेड्यूल नहीं है" else "No doses scheduled for ${data.profile.patientName}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (isHindi) {
                                "दवाइयों का नाम, खुराक, समय और केयरटेकर अलर्ट कस्टमाइज़ करने के लिए 'नई दवाई जोड़ें' दबाएँ।"
                            } else {
                                "Add custom medicines, dosages, meal timings, and caretaker alert rules for ${data.profile.patientName}."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = onOpenAddMedicine) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(AppCopy.addMedicine(lang))
                        }
                    }
                }
            }
        } else {
            val sections = listOf(
                (if (isHindi) "सुबह (Morning)" else "Morning") to morningDoses,
                (if (isHindi) "दोपहर (Afternoon)" else "Afternoon") to afternoonDoses,
                (if (isHindi) "शाम (Evening)" else "Evening") to eveningDoses,
                (if (isHindi) "रात (Night)" else "Night") to nightDoses
            ).filter { it.second.isNotEmpty() }

            sections.forEach { (title, list) ->
                item(key = "header_$title") {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(items = list, key = { it.logId }) { doseItem ->
                    DoseTimelineCard(
                        item = doseItem,
                        lang = lang,
                        hasCaretaker = primaryCaretaker != null,
                        onMarkDose = { status -> onMarkDose(doseItem, status) },
                        onEscalateNow = { onEscalateMissedNow(doseItem) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DoseTimelineCard(
    item: ScheduledDoseItem,
    lang: String,
    hasCaretaker: Boolean,
    onMarkDose: (DoseStatus) -> Unit,
    onEscalateNow: () -> Unit
) {
    val med: Medication = item.medication
    val status = item.log?.statusEnum
    val isHindi = AppCopy.isHindi(lang)

    val containerColor = when (status) {
        DoseStatus.TAKEN -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
        DoseStatus.MISSED -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
        DoseStatus.SKIPPED -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        null -> if (item.isPastDueGrace) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface
        }
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (status == null) 1.dp else 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dose_card_${item.logId}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                MedicationShapeBadge(
                    form = med.formEnum,
                    colorHex = med.colorHex,
                    size = 46.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = med.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = item.scheduledTime,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    val mealLabel = if (isHindi) med.mealEnum.labelHi else med.mealEnum.labelEn
                    Text(
                        text = "${med.dosage} • $mealLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (med.instructions.isNotBlank() || med.doctorName.isNotBlank()) {
                        val extra = listOfNotNull(
                            med.doctorName.takeIf { it.isNotBlank() }?.let { "Dr. $it" },
                            med.instructions.takeIf { it.isNotBlank() }
                        ).joinToString(" • ")
                        Text(
                            text = extra,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (status != null) {
                    val badgeText = when (status) {
                        DoseStatus.TAKEN -> AppCopy.takenBadge(lang)
                        DoseStatus.MISSED -> AppCopy.missedBadge(lang)
                        DoseStatus.SKIPPED -> AppCopy.skippedBadge(lang)
                    }
                    val badgeColor = when (status) {
                        DoseStatus.TAKEN -> MaterialTheme.colorScheme.tertiary
                        DoseStatus.MISSED -> MaterialTheme.colorScheme.secondary
                        DoseStatus.SKIPPED -> MaterialTheme.colorScheme.outline
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = badgeColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelMedium,
                            color = badgeColor,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = item.log?.caretakerNotified == true) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SmsFailed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = item.log?.note?.ifBlank {
                                "Caretaker ${item.log.caretakerName} alerted (${item.log.escalationChannel})"
                            } ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (status != DoseStatus.TAKEN) {
                    Button(
                        onClick = { onMarkDose(DoseStatus.TAKEN) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("take_dose_${item.logId}")
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(AppCopy.takeNow(lang))
                    }
                }
                if (status == null) {
                    OutlinedButton(
                        onClick = { onMarkDose(DoseStatus.SKIPPED) },
                        modifier = Modifier.testTag("skip_dose_${item.logId}")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(AppCopy.skip(lang))
                    }
                }
                if (item.isPastDueGrace && med.notifyCaretakerOnMiss && status == null) {
                    AssistChip(
                        onClick = onEscalateNow,
                        label = {
                            Text(
                                if (hasCaretaker) "Alert Caretaker" else "Log Miss",
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                    )
                }
            }
        }
    }
}
