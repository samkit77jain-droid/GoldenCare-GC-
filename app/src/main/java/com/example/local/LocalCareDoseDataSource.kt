package com.example.local

import com.example.data.CareDoseDataSource
import com.example.model.Caretaker
import com.example.model.DEFAULT_SMS_TEMPLATE
import com.example.model.DoseLog
import com.example.model.Medication
import com.example.model.PatientProfile
import com.example.model.buildDoseLogId
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class LocalCareDoseDataSource(
    private val dao: LocalCareDao
) : CareDoseDataSource {

    private fun newId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    override fun observePatients(userId: String): Flow<List<PatientProfile>> =
        dao.observePatients(userId).map { list -> list.map { it.toDomain() } }

    override fun observeMedications(userId: String): Flow<List<Medication>> =
        dao.observeMedications(userId).map { list -> list.map { it.toDomain() } }

    override fun observeCaretakers(userId: String): Flow<List<Caretaker>> =
        dao.observeCaretakers(userId).map { list -> list.map { it.toDomain() } }

    override fun observeDoseLogs(userId: String): Flow<List<DoseLog>> =
        dao.observeDoseLogs(userId).map { list -> list.map { it.toDomain() } }

    override suspend fun ensureDefaultPatient(userId: String, displayName: String?): Result<String> {
        return try {
            val count = dao.countPatients(userId)
            if (count == 0) {
                val id = newId("pat")
                val cleanName = displayName?.trim()?.take(80)?.ifBlank { "Patient" } ?: "Patient"
                dao.upsertPatient(
                    LocalPatientEntity(
                        id = id,
                        userId = userId,
                        patientName = cleanName,
                        patientAge = "",
                        conditionName = "",
                        doctorName = "",
                        doctorSpecialty = "",
                        doctorPhone = "",
                        clinicName = "",
                        gracePeriodMinutes = 15L,
                        autoSmsEnabled = true,
                        autoCallPromptEnabled = true,
                        customSmsTemplate = DEFAULT_SMS_TEMPLATE,
                        languageCode = "en",
                        selected = true
                    )
                )
                Result.success(id)
            } else {
                Result.success(dao.getFirstPatientId(userId) ?: "")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun savePatient(
        userId: String,
        profile: PatientProfile,
        existingPatients: List<PatientProfile>
    ): Result<String> {
        return try {
            val id = profile.id.ifBlank { newId("pat") }
            val shouldSelect = profile.selected || existingPatients.isEmpty()
            val entity = LocalPatientEntity(
                id = id,
                userId = userId,
                patientName = profile.patientName.trim().take(80).ifBlank { "Patient" },
                patientAge = profile.patientAge.trim().take(20),
                conditionName = profile.conditionName.trim().take(120),
                doctorName = profile.doctorName.trim().take(80),
                doctorSpecialty = profile.doctorSpecialty.trim().take(80),
                doctorPhone = profile.doctorPhone.trim().take(30),
                clinicName = profile.clinicName.trim().take(100),
                gracePeriodMinutes = profile.gracePeriodMinutes.coerceIn(1L, 120L),
                autoSmsEnabled = profile.autoSmsEnabled,
                autoCallPromptEnabled = profile.autoCallPromptEnabled,
                customSmsTemplate = profile.customSmsTemplate.trim().take(300).ifBlank { DEFAULT_SMS_TEMPLATE },
                languageCode = if (profile.languageCode == "hi") "hi" else "en",
                selected = shouldSelect
            )
            dao.upsertPatient(entity)
            if (shouldSelect) {
                dao.selectOnlyPatient(userId, id)
            }
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun selectPatient(
        userId: String,
        patientId: String,
        existingPatients: List<PatientProfile>
    ): Result<Unit> {
        return try {
            dao.selectOnlyPatient(userId, patientId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deletePatient(userId: String, patientId: String): Result<Unit> {
        return try {
            dao.deleteDoseLogsForPatient(userId, patientId)
            dao.deleteCaretakersForPatient(userId, patientId)
            dao.deleteMedicationsForPatient(userId, patientId)
            dao.deletePatientById(userId, patientId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun saveMedication(userId: String, medication: Medication): Result<String> {
        return try {
            val name = medication.name.trim().take(80)
            require(name.isNotBlank()) { "Medicine name is required" }
            val dosage = medication.dosage.trim().take(40)
            require(dosage.isNotBlank()) { "Dosage is required" }
            val patientId = medication.patientId.trim().take(128)
            require(patientId.isNotBlank()) { "Patient profile is required" }
            val id = medication.id.ifBlank { newId("med") }
            val times = medication.scheduleTimes.distinct().take(8).ifEmpty { listOf("08:00") }
            val days = medication.daysOfWeek.distinct().filter { it in 1L..7L }.take(7)
                .ifEmpty { listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L) }

            dao.upsertMedication(
                LocalMedicationEntity(
                    id = id,
                    userId = userId,
                    patientId = patientId,
                    name = name,
                    dosage = dosage,
                    form = medication.formEnum.name,
                    colorHex = medication.colorHex.take(12).ifBlank { "#0F6B66" },
                    mealRelation = medication.mealEnum.name,
                    scheduleTimesCsv = times.joinToString(","),
                    daysOfWeekCsv = days.joinToString(","),
                    doctorName = medication.doctorName.trim().take(80),
                    conditionTag = medication.conditionTag.trim().take(80),
                    instructions = medication.instructions.trim().take(240),
                    stockCount = medication.stockCount.coerceIn(0L, 10000L),
                    refillThreshold = medication.refillThreshold.coerceIn(0L, 1000L),
                    notifyCaretakerOnMiss = medication.notifyCaretakerOnMiss,
                    active = medication.active
                )
            )
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun toggleMedicationActive(userId: String, medId: String, active: Boolean): Result<Unit> {
        return try {
            dao.updateMedicationActive(userId, medId, active)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun adjustMedicationStock(userId: String, medId: String, newStock: Long): Result<Unit> {
        return try {
            dao.updateMedicationStock(userId, medId, newStock.coerceIn(0L, 10000L))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteMedication(userId: String, medId: String): Result<Unit> {
        return try {
            dao.deleteMedicationById(userId, medId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun saveCaretaker(
        userId: String,
        caretaker: Caretaker,
        existingForPatient: List<Caretaker>
    ): Result<Unit> {
        return try {
            val name = caretaker.name.trim().take(80)
            val rel = caretaker.relationship.trim().take(40).ifBlank { "Family" }
            val phone = caretaker.phoneNumber.trim().take(25)
            val patientId = caretaker.patientId.trim().take(128)
            require(patientId.isNotBlank()) { "Patient ID is required" }
            require(name.isNotBlank()) { "Caretaker name is required" }
            require(phone.length >= 3) { "Valid phone number is required" }

            val id = caretaker.id.ifBlank { newId("ct") }
            val makePrimary = caretaker.primaryContact || existingForPatient.isEmpty()

            dao.upsertCaretaker(
                LocalCaretakerEntity(
                    id = id,
                    userId = userId,
                    patientId = patientId,
                    name = name,
                    relationship = rel,
                    phoneNumber = phone,
                    primaryContact = makePrimary,
                    smsAlertsEnabled = caretaker.smsAlertsEnabled,
                    callAlertsEnabled = caretaker.callAlertsEnabled,
                    notes = caretaker.notes.trim().take(200)
                )
            )
            if (makePrimary) {
                dao.clearPrimaryCaretakers(userId, patientId, id)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun deleteCaretaker(userId: String, caretakerId: String): Result<Unit> {
        return try {
            dao.deleteCaretakerById(userId, caretakerId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun upsertDoseLog(userId: String, log: DoseLog): Result<Unit> {
        return try {
            val logId = log.id.ifBlank {
                buildDoseLogId(log.medicationId, log.dateKey, log.scheduledTime)
            }
            val patientId = log.patientId.trim().take(128)
            require(patientId.isNotBlank()) { "Patient ID is required for dose log" }
            dao.upsertDoseLog(
                LocalDoseLogEntity(
                    id = logId,
                    userId = userId,
                    patientId = patientId,
                    medicationId = log.medicationId.take(128),
                    medicationName = log.medicationName.trim().take(80).ifBlank { "Medicine" },
                    dosage = log.dosage.trim().take(40).ifBlank { "1 dose" },
                    dateKey = log.dateKey.take(16),
                    scheduledTime = log.scheduledTime.take(10),
                    status = log.statusEnum.name,
                    caretakerNotified = log.caretakerNotified,
                    escalationChannel = log.channelEnum.name,
                    caretakerName = log.caretakerName.trim().take(80),
                    note = log.note.trim().take(200)
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
