package com.example.alarm

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.example.auth.safeFirebaseAuth
import com.example.data.CareDoseRepository
import com.example.data.LOCAL_GUEST_UID
import com.example.local.LocalCareDatabase
import com.example.local.LocalCareDoseDataSource
import com.example.model.DoseLog
import com.example.model.DoseStatus
import com.example.model.EscalationChannel
import com.example.model.buildDoseLogId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DoseReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val patientId = intent.getStringExtra(CareDoseAlarmScheduler.EXTRA_PATIENT_ID) ?: ""
        val medId = intent.getStringExtra(CareDoseAlarmScheduler.EXTRA_MED_ID) ?: return
        val medName = intent.getStringExtra(CareDoseAlarmScheduler.EXTRA_MED_NAME) ?: "Medicine"
        val dosage = intent.getStringExtra(CareDoseAlarmScheduler.EXTRA_DOSAGE) ?: ""
        val timeSlot = intent.getStringExtra(CareDoseAlarmScheduler.EXTRA_TIME_SLOT) ?: "08:00"
        val dateKey = intent.getStringExtra(CareDoseAlarmScheduler.EXTRA_DATE_KEY) ?: ""
        val instructions = intent.getStringExtra(CareDoseAlarmScheduler.EXTRA_INSTRUCTIONS) ?: ""
        val notifyCaretaker = intent.getBooleanExtra(CareDoseAlarmScheduler.EXTRA_NOTIFY_CARETAKER, true)

        val doseKey = buildDoseLogId(medId, dateKey, timeSlot)
        if (AlarmScheduleStore.isDoseResolvedLocally(context, doseKey)) return

        val state = AlarmScheduleStore.loadState(context)
        val patient = state?.patients?.firstOrNull { it.id == patientId } ?: state?.patients?.firstOrNull()
        val patientName = patient?.patientName ?: "Patient"

        CareDoseAlarmScheduler.postPatientDoseNotification(
            context = context,
            patientId = patientId,
            patientName = patientName,
            medId = medId,
            medName = medName,
            dosage = dosage,
            timeSlot = timeSlot,
            dateKey = dateKey,
            instructions = instructions
        )

        if (notifyCaretaker) {
            val graceMinutes = patient?.gracePeriodMinutes ?: 15L
            CareDoseAlarmScheduler.scheduleMissedDoseEscalation(
                context = context,
                delayMinutes = graceMinutes,
                patientId = patientId,
                medId = medId,
                medName = medName,
                dosage = dosage,
                timeSlot = timeSlot,
                dateKey = dateKey
            )
        }

        if (state != null) {
            CareDoseAlarmScheduler.rescheduleAll(context = context, medications = state.medications)
        }
    }
}

class DoseActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val actionType = intent.getStringExtra(CareDoseAlarmScheduler.EXTRA_ACTION_TYPE) ?: return
        val patientId = intent.getStringExtra(CareDoseAlarmScheduler.EXTRA_PATIENT_ID) ?: ""
        val medId = intent.getStringExtra(CareDoseAlarmScheduler.EXTRA_MED_ID) ?: return
        val medName = intent.getStringExtra(CareDoseAlarmScheduler.EXTRA_MED_NAME) ?: "Medicine"
        val dosage = intent.getStringExtra(CareDoseAlarmScheduler.EXTRA_DOSAGE) ?: ""
        val timeSlot = intent.getStringExtra(CareDoseAlarmScheduler.EXTRA_TIME_SLOT) ?: "08:00"
        val dateKey = intent.getStringExtra(CareDoseAlarmScheduler.EXTRA_DATE_KEY) ?: ""
        val notifId = intent.getIntExtra(CareDoseAlarmScheduler.EXTRA_NOTIFICATION_ID, 0)

        if (actionType !in setOf(
                CareDoseAlarmScheduler.ACTION_TAKE,
                CareDoseAlarmScheduler.ACTION_SKIP,
                CareDoseAlarmScheduler.ACTION_SNOOZE
            )
        ) {
            return
        }

        if (notifId != 0) {
            NotificationManagerCompat.from(context).cancel(notifId)
        }

        if (actionType == CareDoseAlarmScheduler.ACTION_SNOOZE) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            CareDoseAlarmScheduler.cancelMissedDoseEscalation(context, medId, dateKey, timeSlot)
            CareDoseAlarmScheduler.scheduleSingleReminder(
                context = context,
                alarmManager = alarmManager,
                triggerMillis = System.currentTimeMillis() + 10 * 60_000L,
                patientId = patientId,
                medId = medId,
                medName = medName,
                dosage = dosage,
                timeSlot = timeSlot,
                dateKey = dateKey,
                instructions = "Snoozed reminder",
                notifyCaretaker = true
            )
            return
        }

        val status = if (actionType == CareDoseAlarmScheduler.ACTION_TAKE) {
            DoseStatus.TAKEN
        } else {
            DoseStatus.SKIPPED
        }

        val doseKey = buildDoseLogId(medId, dateKey, timeSlot)
        AlarmScheduleStore.markDoseResolvedLocally(context, doseKey)
        CareDoseAlarmScheduler.cancelMissedDoseEscalation(context, medId, dateKey, timeSlot)

        val state = AlarmScheduleStore.loadState(context)
        val uid = safeFirebaseAuth(context)?.currentUser?.uid ?: state?.userId ?: ""
        val resolvedPatientId = patientId.ifBlank { state?.patients?.firstOrNull()?.id ?: "" }
        if (uid.isBlank() || resolvedPatientId.isBlank()) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val activeUid = safeFirebaseAuth(context)?.currentUser?.uid
                val doseLog = DoseLog(
                    id = doseKey,
                    userId = activeUid ?: uid,
                    patientId = resolvedPatientId,
                    medicationId = medId,
                    medicationName = medName,
                    dosage = dosage,
                    dateKey = dateKey,
                    scheduledTime = timeSlot,
                    status = status.name,
                    caretakerNotified = false,
                    escalationChannel = EscalationChannel.NONE.name,
                    caretakerName = "",
                    note = "Logged from notification"
                )
                if (activeUid != null && activeUid == uid) {
                    val repo = CareDoseRepository(context)
                    repo.upsertDoseLog(activeUid, doseLog)
                } else if (uid == LOCAL_GUEST_UID) {
                    val localSource = LocalCareDoseDataSource(
                        LocalCareDatabase.getInstance(context).localCareDao()
                    )
                    localSource.upsertDoseLog(LOCAL_GUEST_UID, doseLog)
                } else {
                    AlarmScheduleStore.enqueuePendingSync(
                        context,
                        PendingDoseSync(
                            userId = uid,
                            patientId = resolvedPatientId,
                            medicationId = medId,
                            medicationName = medName,
                            dosage = dosage,
                            dateKey = dateKey,
                            scheduledTime = timeSlot,
                            status = status.name,
                            caretakerNotified = false,
                            escalationChannel = EscalationChannel.NONE.name,
                            caretakerName = "",
                            note = "Logged from notification"
                        )
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class MissedDoseEscalationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val patientId = intent.getStringExtra(CareDoseAlarmScheduler.EXTRA_PATIENT_ID) ?: ""
        val medId = intent.getStringExtra(CareDoseAlarmScheduler.EXTRA_MED_ID) ?: return
        val medName = intent.getStringExtra(CareDoseAlarmScheduler.EXTRA_MED_NAME) ?: "Medicine"
        val dosage = intent.getStringExtra(CareDoseAlarmScheduler.EXTRA_DOSAGE) ?: ""
        val timeSlot = intent.getStringExtra(CareDoseAlarmScheduler.EXTRA_TIME_SLOT) ?: "08:00"
        val dateKey = intent.getStringExtra(CareDoseAlarmScheduler.EXTRA_DATE_KEY) ?: ""

        val doseKey = buildDoseLogId(medId, dateKey, timeSlot)
        if (AlarmScheduleStore.isDoseResolvedLocally(context, doseKey)) return

        val state = AlarmScheduleStore.loadState(context) ?: return
        val patient = state.patients.firstOrNull { it.id == patientId } ?: state.patients.firstOrNull() ?: return
        val patientCaretakers = state.caretakers.filter { it.patientId == patient.id }

        val outcome = CareDoseAlarmScheduler.dispatchMissedDoseEscalation(
            context = context,
            medId = medId,
            medName = medName,
            dosage = dosage,
            timeSlot = timeSlot,
            dateKey = dateKey,
            patientName = patient.patientName,
            autoSmsEnabled = patient.autoSmsEnabled,
            autoCallPromptEnabled = patient.autoCallPromptEnabled,
            customSmsTemplate = patient.customSmsTemplate,
            caretakers = patientCaretakers
        )

        AlarmScheduleStore.markDoseResolvedLocally(context, doseKey)

        val uid = state.userId
        if (uid.isBlank()) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val activeUid = safeFirebaseAuth(context)?.currentUser?.uid
                val doseLog = DoseLog(
                    id = doseKey,
                    userId = activeUid ?: uid,
                    patientId = patient.id,
                    medicationId = medId,
                    medicationName = medName,
                    dosage = dosage,
                    dateKey = dateKey,
                    scheduledTime = timeSlot,
                    status = DoseStatus.MISSED.name,
                    caretakerNotified = true,
                    escalationChannel = outcome.channel.name,
                    caretakerName = outcome.caretakerName,
                    note = outcome.summary
                )
                if (activeUid != null && activeUid == uid) {
                    val repo = CareDoseRepository(context)
                    repo.upsertDoseLog(activeUid, doseLog)
                } else if (uid == LOCAL_GUEST_UID) {
                    val localSource = LocalCareDoseDataSource(
                        LocalCareDatabase.getInstance(context).localCareDao()
                    )
                    localSource.upsertDoseLog(LOCAL_GUEST_UID, doseLog)
                } else {
                    AlarmScheduleStore.enqueuePendingSync(
                        context,
                        PendingDoseSync(
                            userId = uid,
                            patientId = patient.id,
                            medicationId = medId,
                            medicationName = medName,
                            dosage = dosage,
                            dateKey = dateKey,
                            scheduledTime = timeSlot,
                            status = DoseStatus.MISSED.name,
                            caretakerNotified = true,
                            escalationChannel = outcome.channel.name,
                            caretakerName = outcome.caretakerName,
                            note = outcome.summary
                        )
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val state = AlarmScheduleStore.loadState(context) ?: return
        CareDoseAlarmScheduler.rescheduleAll(
            context = context,
            medications = state.medications
        )
    }
}
