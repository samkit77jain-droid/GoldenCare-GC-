package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.alarm.AlarmScheduleStore
import com.example.alarm.CareDoseAlarmScheduler
import com.example.data.CareDoseDataSource
import com.example.data.LOCAL_GUEST_UID
import com.example.model.Caretaker
import com.example.model.DoseLog
import com.example.model.DoseStatus
import com.example.model.EscalationChannel
import com.example.model.Medication
import com.example.model.PatientProfile
import com.example.model.ScheduledDoseItem
import com.example.model.UiState
import com.example.model.buildDoseLogId
import com.google.firebase.firestore.FirebaseFirestoreException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CareDoseDashboardData(
    val patients: List<PatientProfile>,
    val profile: PatientProfile,
    val medications: List<Medication>,
    val caretakers: List<Caretaker>,
    val doseLogs: List<DoseLog>,
    val selectedDateKey: String,
    val scheduledDoses: List<ScheduledDoseItem>
)

class CareDoseViewModel(
    private val repository: CareDoseDataSource,
    private val currentUserId: String,
    private val appContext: Context,
    private val initialDisplayName: String?
) : ViewModel() {

    private val dateFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val timeFormatter = SimpleDateFormat("HH:mm", Locale.US)

    private val _selectedDateKey = MutableStateFlow(dateFormatter.format(Date()))
    val selectedDateKey: StateFlow<String> = _selectedDateKey.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    val dashboardState: StateFlow<UiState<CareDoseDashboardData>> = combine(
        repository.observePatients(currentUserId),
        repository.observeMedications(currentUserId),
        repository.observeCaretakers(currentUserId),
        repository.observeDoseLogs(currentUserId),
        _selectedDateKey
    ) { patients, allMeds, allCaretakers, allLogs, dateKey ->
        val activePatient = patients.firstOrNull { it.selected }
            ?: patients.firstOrNull()
            ?: PatientProfile(
                userId = currentUserId,
                patientName = initialDisplayName?.ifBlank { "Patient" } ?: "Patient"
            )
        val activePatientId = activePatient.id
        val meds = if (activePatientId.isNotBlank()) {
            allMeds.filter { it.patientId == activePatientId }
        } else emptyList()
        val caretakers = if (activePatientId.isNotBlank()) {
            allCaretakers.filter { it.patientId == activePatientId }
        } else emptyList()
        val logs = if (activePatientId.isNotBlank()) {
            allLogs.filter { it.patientId == activePatientId }
        } else emptyList()

        val scheduled = buildScheduledDoses(meds, logs, activePatient, dateKey)
        syncLocalAlarms(patients, allMeds, allCaretakers, allLogs)
        CareDoseDashboardData(
            patients = patients,
            profile = activePatient,
            medications = meds,
            caretakers = caretakers,
            doseLogs = logs,
            selectedDateKey = dateKey,
            scheduledDoses = scheduled
        )
    }
        .map<CareDoseDashboardData, UiState<CareDoseDashboardData>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing CareDose dashboard", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load Goldencare data"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    init {
        viewModelScope.launch {
            repository.ensureDefaultPatient(currentUserId, initialDisplayName)
            if (currentUserId != LOCAL_GUEST_UID) {
                flushPendingBackgroundSyncs()
            }
        }
    }

    fun selectDate(dateKey: String) {
        _selectedDateKey.value = dateKey
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun showFeedback(msg: String) {
        _feedbackMessage.value = msg
    }

    fun selectPatient(patientId: String, allPatients: List<PatientProfile>) {
        viewModelScope.launch {
            val result = repository.selectPatient(currentUserId, patientId, allPatients)
            if (result.isFailure) {
                _feedbackMessage.value =
                    result.exceptionOrNull()?.localizedMessage ?: "Could not switch patient"
            }
        }
    }

    fun savePatient(
        profile: PatientProfile,
        existingPatients: List<PatientProfile>,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.savePatient(currentUserId, profile, existingPatients)
            if (result.isSuccess) {
                _feedbackMessage.value = "${profile.patientName} profile saved"
                onSuccess()
            } else {
                _feedbackMessage.value =
                    result.exceptionOrNull()?.localizedMessage ?: "Could not save patient profile"
            }
        }
    }

    fun deletePatient(patientId: String, existingPatients: List<PatientProfile>) {
        if (existingPatients.size <= 1) {
            _feedbackMessage.value = "At least one patient profile is required."
            return
        }
        viewModelScope.launch {
            val result = repository.deletePatient(currentUserId, patientId)
            if (result.isSuccess) {
                val fallback = existingPatients.firstOrNull { it.id != patientId }
                if (fallback != null && !fallback.selected) {
                    repository.selectPatient(
                        currentUserId,
                        fallback.id,
                        existingPatients.filter { it.id != patientId }
                    )
                }
                _feedbackMessage.value = "Patient profile removed"
            } else {
                _feedbackMessage.value =
                    result.exceptionOrNull()?.localizedMessage ?: "Could not remove patient profile"
            }
        }
    }

    fun saveMedication(medication: Medication, activePatientId: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val targetPatientId = medication.patientId.ifBlank { activePatientId }
            val result = repository.saveMedication(
                currentUserId,
                medication.copy(patientId = targetPatientId)
            )
            if (result.isSuccess) {
                _feedbackMessage.value = "${medication.name} saved"
                onSuccess()
            } else {
                _feedbackMessage.value =
                    result.exceptionOrNull()?.localizedMessage ?: "Could not save medicine"
            }
        }
    }

    fun toggleMedicationActive(med: Medication) {
        viewModelScope.launch {
            val result = repository.toggleMedicationActive(currentUserId, med.id, !med.active)
            if (result.isFailure) {
                _feedbackMessage.value =
                    result.exceptionOrNull()?.localizedMessage ?: "Could not update status"
            }
        }
    }

    fun refillMedication(med: Medication, addUnits: Long) {
        viewModelScope.launch {
            val newStock = (med.stockCount + addUnits).coerceIn(0L, 10000L)
            val result = repository.adjustMedicationStock(currentUserId, med.id, newStock)
            _feedbackMessage.value = if (result.isSuccess) {
                "Refilled ${med.name} to $newStock left"
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Could not update stock"
            }
        }
    }

    fun deleteMedication(medId: String) {
        viewModelScope.launch {
            val result = repository.deleteMedication(currentUserId, medId)
            if (result.isSuccess) {
                _feedbackMessage.value = "Medicine removed"
            } else {
                _feedbackMessage.value =
                    result.exceptionOrNull()?.localizedMessage ?: "Could not delete medicine"
            }
        }
    }

    fun saveCaretaker(
        caretaker: Caretaker,
        activePatientId: String,
        existingForPatient: List<Caretaker>,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val targetPatientId = caretaker.patientId.ifBlank { activePatientId }
            val result = repository.saveCaretaker(
                currentUserId,
                caretaker.copy(patientId = targetPatientId),
                existingForPatient
            )
            if (result.isSuccess) {
                _feedbackMessage.value = "${caretaker.name} saved as caretaker"
                onSuccess()
            } else {
                _feedbackMessage.value =
                    result.exceptionOrNull()?.localizedMessage ?: "Could not save caretaker"
            }
        }
    }

    fun deleteCaretaker(caretakerId: String) {
        viewModelScope.launch {
            val result = repository.deleteCaretaker(currentUserId, caretakerId)
            if (result.isSuccess) {
                _feedbackMessage.value = "Caretaker removed"
            } else {
                _feedbackMessage.value =
                    result.exceptionOrNull()?.localizedMessage ?: "Could not remove caretaker"
            }
        }
    }

    fun markDoseStatus(item: ScheduledDoseItem, status: DoseStatus) {
        viewModelScope.launch {
            val logId = item.logId
            val log = DoseLog(
                id = logId,
                userId = currentUserId,
                patientId = item.medication.patientId,
                medicationId = item.medication.id,
                medicationName = item.medication.name,
                dosage = item.medication.dosage,
                dateKey = item.dateKey,
                scheduledTime = item.scheduledTime,
                status = status.name,
                caretakerNotified = item.log?.caretakerNotified ?: false,
                escalationChannel = item.log?.escalationChannel ?: EscalationChannel.NONE.name,
                caretakerName = item.log?.caretakerName ?: "",
                note = if (status == DoseStatus.TAKEN) "Marked taken" else "Marked skipped"
            )
            val result = repository.upsertDoseLog(currentUserId, log)
            if (result.isSuccess) {
                AlarmScheduleStore.markDoseResolvedLocally(appContext, logId)
                CareDoseAlarmScheduler.cancelMissedDoseEscalation(
                    appContext,
                    item.medication.id,
                    item.dateKey,
                    item.scheduledTime
                )
                if (status == DoseStatus.TAKEN && item.log?.statusEnum != DoseStatus.TAKEN && item.medication.stockCount > 0L) {
                    repository.adjustMedicationStock(
                        currentUserId,
                        item.medication.id,
                        (item.medication.stockCount - 1L).coerceAtLeast(0L)
                    )
                }
                _feedbackMessage.value = "${item.medication.name} marked ${status.labelEn.lowercase()}"
            } else {
                _feedbackMessage.value =
                    result.exceptionOrNull()?.localizedMessage ?: "Failed to update dose"
            }
        }
    }

    fun triggerPatientReminderTest(data: CareDoseDashboardData) {
        val sampleMed = data.medications.firstOrNull { it.active } ?: Medication(
            id = "sample_med",
            patientId = data.profile.id,
            name = "Morning Vitamin",
            dosage = "1 tablet",
            instructions = "Take with water"
        )
        val timeSlot = sampleMed.scheduleTimes.firstOrNull() ?: timeFormatter.format(Date())
        CareDoseAlarmScheduler.postPatientDoseNotification(
            context = appContext,
            patientId = data.profile.id,
            patientName = data.profile.patientName,
            medId = sampleMed.id,
            medName = sampleMed.name,
            dosage = sampleMed.dosage,
            timeSlot = timeSlot,
            dateKey = data.selectedDateKey,
            instructions = sampleMed.instructions.ifBlank { "Scheduled dose reminder" }
        )
        // Also schedule automated escalation if not marked taken within the configured grace period!
        if (sampleMed.notifyCaretakerOnMiss && data.profile.id.isNotBlank()) {
            CareDoseAlarmScheduler.scheduleMissedDoseEscalation(
                context = appContext,
                delayMinutes = data.profile.gracePeriodMinutes,
                patientId = data.profile.id,
                medId = sampleMed.id,
                medName = sampleMed.name,
                dosage = sampleMed.dosage,
                timeSlot = timeSlot,
                dateKey = data.selectedDateKey
            )
        }
        _feedbackMessage.value =
            "Patient alert sent for ${sampleMed.name}. Caretaker escalation armed in ${data.profile.gracePeriodMinutes}m if not taken."
    }

    fun triggerMissedDoseEscalation(
        med: Medication,
        timeSlot: String,
        dateKey: String,
        profile: PatientProfile,
        caretakers: List<Caretaker>
    ) {
        viewModelScope.launch {
            val outcome = CareDoseAlarmScheduler.dispatchMissedDoseEscalation(
                context = appContext,
                medId = med.id,
                medName = med.name,
                dosage = med.dosage,
                timeSlot = timeSlot,
                dateKey = dateKey,
                patientName = profile.patientName,
                autoSmsEnabled = profile.autoSmsEnabled,
                autoCallPromptEnabled = profile.autoCallPromptEnabled,
                customSmsTemplate = profile.customSmsTemplate,
                caretakers = caretakers
            )
            val logId = buildDoseLogId(med.id, dateKey, timeSlot)
            val log = DoseLog(
                id = logId,
                userId = currentUserId,
                patientId = profile.id,
                medicationId = med.id,
                medicationName = med.name,
                dosage = med.dosage,
                dateKey = dateKey,
                scheduledTime = timeSlot,
                status = DoseStatus.MISSED.name,
                caretakerNotified = true,
                escalationChannel = outcome.channel.name,
                caretakerName = outcome.caretakerName,
                note = outcome.summary
            )
            repository.upsertDoseLog(currentUserId, log)
            AlarmScheduleStore.markDoseResolvedLocally(appContext, logId)
            _feedbackMessage.value = outcome.summary
        }
    }

    private suspend fun flushPendingBackgroundSyncs() {
        val pending = AlarmScheduleStore.drainPendingSyncs(appContext)
        pending.filter { it.userId == currentUserId && it.patientId.isNotBlank() }.forEach { sync ->
            val logId = buildDoseLogId(sync.medicationId, sync.dateKey, sync.scheduledTime)
            repository.upsertDoseLog(
                currentUserId,
                DoseLog(
                    id = logId,
                    userId = currentUserId,
                    patientId = sync.patientId,
                    medicationId = sync.medicationId,
                    medicationName = sync.medicationName,
                    dosage = sync.dosage,
                    dateKey = sync.dateKey,
                    scheduledTime = sync.scheduledTime,
                    status = sync.status,
                    caretakerNotified = sync.caretakerNotified,
                    escalationChannel = sync.escalationChannel,
                    caretakerName = sync.caretakerName,
                    note = sync.note
                )
            )
        }
    }

    private fun syncLocalAlarms(
        patients: List<PatientProfile>,
        meds: List<Medication>,
        caretakers: List<Caretaker>,
        logs: List<DoseLog>
    ) {
        logs.forEach { log ->
            val id = log.id.ifBlank { buildDoseLogId(log.medicationId, log.dateKey, log.scheduledTime) }
            AlarmScheduleStore.markDoseResolvedLocally(appContext, id)
        }
        AlarmScheduleStore.saveState(appContext, currentUserId, patients, meds, caretakers)
        CareDoseAlarmScheduler.rescheduleAll(appContext, meds)
    }

    private fun buildScheduledDoses(
        meds: List<Medication>,
        logs: List<DoseLog>,
        profile: PatientProfile,
        dateKey: String
    ): List<ScheduledDoseItem> {
        val parsedDate = try {
            dateFormatter.parse(dateKey)
        } catch (_: Exception) {
            null
        } ?: Date()

        val cal = Calendar.getInstance().apply { time = parsedDate }
        val isoDay = CareDoseAlarmScheduler.calendarDayToIso(cal.get(Calendar.DAY_OF_WEEK))
        val todayKey = dateFormatter.format(Date())
        val nowMinutes = Calendar.getInstance().let {
            it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE)
        }

        val logsById = logs.associateBy {
            it.id.ifBlank { buildDoseLogId(it.medicationId, it.dateKey, it.scheduledTime) }
        }

        return meds
            .filter { it.active && it.daysOfWeek.contains(isoDay) }
            .flatMap { med ->
                med.scheduleTimes.map { timeSlot ->
                    val logId = buildDoseLogId(med.id, dateKey, timeSlot)
                    val log = logsById[logId]
                    val parts = timeSlot.split(":")
                    val slotMin = (parts.getOrNull(0)?.toIntOrNull() ?: 8) * 60 +
                        (parts.getOrNull(1)?.toIntOrNull() ?: 0)
                    val pastDue = when {
                        log != null -> false
                        dateKey < todayKey -> true
                        dateKey == todayKey -> nowMinutes >= (slotMin + profile.gracePeriodMinutes.toInt())
                        else -> false
                    }
                    ScheduledDoseItem(
                        logId = logId,
                        medication = med,
                        dateKey = dateKey,
                        scheduledTime = timeSlot,
                        log = log,
                        isPastDueGrace = pastDue
                    )
                }
            }
            .sortedBy { it.scheduledTime }
    }

    private companion object {
        const val TAG = "CareDoseVM"
    }
}
