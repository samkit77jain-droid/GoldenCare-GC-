package com.example.data

import com.example.model.Caretaker
import com.example.model.DoseLog
import com.example.model.Medication
import com.example.model.PatientProfile
import kotlinx.coroutines.flow.Flow

const val LOCAL_GUEST_UID = "__local_guest__"

interface CareDoseDataSource {
    fun observePatients(userId: String): Flow<List<PatientProfile>>
    fun observeMedications(userId: String): Flow<List<Medication>>
    fun observeCaretakers(userId: String): Flow<List<Caretaker>>
    fun observeDoseLogs(userId: String): Flow<List<DoseLog>>

    suspend fun ensureDefaultPatient(userId: String, displayName: String?): Result<String>

    suspend fun savePatient(
        userId: String,
        profile: PatientProfile,
        existingPatients: List<PatientProfile> = emptyList()
    ): Result<String>

    suspend fun selectPatient(
        userId: String,
        patientId: String,
        existingPatients: List<PatientProfile>
    ): Result<Unit>

    suspend fun deletePatient(userId: String, patientId: String): Result<Unit>

    suspend fun saveMedication(userId: String, medication: Medication): Result<String>

    suspend fun toggleMedicationActive(userId: String, medId: String, active: Boolean): Result<Unit>

    suspend fun adjustMedicationStock(userId: String, medId: String, newStock: Long): Result<Unit>

    suspend fun deleteMedication(userId: String, medId: String): Result<Unit>

    suspend fun saveCaretaker(
        userId: String,
        caretaker: Caretaker,
        existingForPatient: List<Caretaker> = emptyList()
    ): Result<Unit>

    suspend fun deleteCaretaker(userId: String, caretakerId: String): Result<Unit>

    suspend fun upsertDoseLog(userId: String, log: DoseLog): Result<Unit>
}
