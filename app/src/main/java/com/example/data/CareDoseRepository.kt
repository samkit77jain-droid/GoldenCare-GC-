package com.example.data

import android.content.Context
import com.example.R
import com.example.model.Caretaker
import com.example.model.DEFAULT_SMS_TEMPLATE
import com.example.model.DoseLog
import com.example.model.Medication
import com.example.model.PatientProfile
import com.example.model.buildDoseLogId
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CareDoseRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : CareDoseDataSource {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUserId != null) {
            check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user access." }
        }
        return uid
    }

    override fun observePatients(userId: String): Flow<List<PatientProfile>> = flow {
        val uid = requireUserId(userId)
        val colRef = db.collection("users").document(uid).collection("patients")
        emitAll(
            colRef.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PatientProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareByDescending<PatientProfile> { it.selected }.thenBy { it.patientName.lowercase() })
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, OperationType.LIST, colRef.path)
                    throw error
                }
        )
    }

    override fun observeMedications(userId: String): Flow<List<Medication>> = flow {
        val uid = requireUserId(userId)
        val colRef = db.collection("users").document(uid).collection("medications")
        emitAll(
            colRef.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Medication::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.name.lowercase() }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, OperationType.LIST, colRef.path)
                    throw error
                }
        )
    }

    override fun observeCaretakers(userId: String): Flow<List<Caretaker>> = flow {
        val uid = requireUserId(userId)
        val colRef = db.collection("users").document(uid).collection("caretakers")
        emitAll(
            colRef.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Caretaker::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.primaryContact }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, OperationType.LIST, colRef.path)
                    throw error
                }
        )
    }

    override fun observeDoseLogs(userId: String): Flow<List<DoseLog>> = flow {
        val uid = requireUserId(userId)
        val colRef = db.collection("users").document(uid).collection("doseLogs")
        emitAll(
            colRef.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DoseLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.dateKey + "_" + it.scheduledTime }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, OperationType.LIST, colRef.path)
                    throw error
                }
        )
    }

    override suspend fun ensureDefaultPatient(userId: String, displayName: String?): Result<String> {
        val colPath = "users/$userId/patients"
        return try {
            val uid = requireUserId(userId)
            val colRef = db.collection("users").document(uid).collection("patients")
            val existing = colRef.limit(1).get().await()
            if (existing.isEmpty) {
                val cleanName = displayName?.trim()?.take(80)?.ifBlank { "Patient" } ?: "Patient"
                val docRef = colRef.document()
                val payload = mapOf(
                    "userId" to uid,
                    "patientName" to cleanName,
                    "patientAge" to "",
                    "conditionName" to "",
                    "doctorName" to "",
                    "doctorSpecialty" to "",
                    "doctorPhone" to "",
                    "clinicName" to "",
                    "gracePeriodMinutes" to 15L,
                    "autoSmsEnabled" to true,
                    "autoCallPromptEnabled" to true,
                    "customSmsTemplate" to DEFAULT_SMS_TEMPLATE,
                    "languageCode" to "en",
                    "selected" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                Result.success(docRef.id)
            } else {
                Result.success(existing.documents.first().id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, colPath)
            Result.failure(e)
        }
    }

    override suspend fun savePatient(
        userId: String,
        profile: PatientProfile,
        existingPatients: List<PatientProfile>
    ): Result<String> {
        var docPath = "users/$userId/patients"
        return try {
            val uid = requireUserId(userId)
            val patientName = profile.patientName.trim().take(80).ifBlank { "Patient" }
            val smsTemplate = profile.customSmsTemplate.trim().take(300).ifBlank { DEFAULT_SMS_TEMPLATE }
            val grace = profile.gracePeriodMinutes.coerceIn(1L, 120L)
            val lang = if (profile.languageCode == "hi") "hi" else "en"

            val colRef = db.collection("users").document(uid).collection("patients")
            val isNew = profile.id.isBlank()
            val docRef = if (isNew) colRef.document() else colRef.document(profile.id)
            docPath = docRef.path

            val shouldSelect = profile.selected || existingPatients.isEmpty()
            if (shouldSelect) {
                existingPatients
                    .filter { it.id != docRef.id && it.selected }
                    .forEach { other ->
                        colRef.document(other.id).update(
                            mapOf(
                                "selected" to false,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
            }

            val fields = mapOf(
                "patientName" to patientName,
                "patientAge" to profile.patientAge.trim().take(20),
                "conditionName" to profile.conditionName.trim().take(120),
                "doctorName" to profile.doctorName.trim().take(80),
                "doctorSpecialty" to profile.doctorSpecialty.trim().take(80),
                "doctorPhone" to profile.doctorPhone.trim().take(30),
                "clinicName" to profile.clinicName.trim().take(100),
                "gracePeriodMinutes" to grace,
                "autoSmsEnabled" to profile.autoSmsEnabled,
                "autoCallPromptEnabled" to profile.autoCallPromptEnabled,
                "customSmsTemplate" to smsTemplate,
                "languageCode" to lang,
                "selected" to shouldSelect,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                docRef.set(
                    fields + mapOf(
                        "userId" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(fields).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun selectPatient(
        userId: String,
        patientId: String,
        existingPatients: List<PatientProfile>
    ): Result<Unit> {
        val docPath = "users/$userId/patients/$patientId"
        return try {
            val uid = requireUserId(userId)
            val colRef = db.collection("users").document(uid).collection("patients")
            existingPatients.forEach { p ->
                val targetSelected = p.id == patientId
                if (p.selected != targetSelected) {
                    colRef.document(p.id).update(
                        mapOf(
                            "selected" to targetSelected,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deletePatient(userId: String, patientId: String): Result<Unit> {
        val docPath = "users/$userId/patients/$patientId"
        return try {
            val uid = requireUserId(userId)
            require(patientId.isNotBlank())
            db.collection("users").document(uid).collection("patients").document(patientId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun saveMedication(userId: String, medication: Medication): Result<String> {
        var docPath = "users/$userId/medications"
        return try {
            val uid = requireUserId(userId)
            val name = medication.name.trim().take(80)
            require(name.isNotBlank()) { "Medicine name is required" }
            val dosage = medication.dosage.trim().take(40)
            require(dosage.isNotBlank()) { "Dosage is required" }
            val patientId = medication.patientId.trim().take(128)
            require(patientId.isNotBlank()) { "Patient profile is required" }
            val times = medication.scheduleTimes.distinct().take(8).ifEmpty { listOf("08:00") }
            val days = medication.daysOfWeek.distinct().filter { it in 1L..7L }.take(7)
                .ifEmpty { listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L) }

            val colRef = db.collection("users").document(uid).collection("medications")
            val isNew = medication.id.isBlank()
            val docRef = if (isNew) colRef.document() else colRef.document(medication.id)
            docPath = docRef.path

            val commonFields = mapOf(
                "name" to name,
                "dosage" to dosage,
                "form" to medication.formEnum.name,
                "colorHex" to medication.colorHex.take(12).ifBlank { "#0F6B66" },
                "mealRelation" to medication.mealEnum.name,
                "scheduleTimes" to times,
                "daysOfWeek" to days,
                "doctorName" to medication.doctorName.trim().take(80),
                "conditionTag" to medication.conditionTag.trim().take(80),
                "instructions" to medication.instructions.trim().take(240),
                "stockCount" to medication.stockCount.coerceIn(0L, 10000L),
                "refillThreshold" to medication.refillThreshold.coerceIn(0L, 1000L),
                "notifyCaretakerOnMiss" to medication.notifyCaretakerOnMiss,
                "active" to medication.active,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            if (isNew) {
                docRef.set(
                    commonFields + mapOf(
                        "userId" to uid,
                        "patientId" to patientId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(commonFields).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun toggleMedicationActive(userId: String, medId: String, active: Boolean): Result<Unit> {
        val docPath = "users/$userId/medications/$medId"
        return try {
            val uid = requireUserId(userId)
            require(medId.isNotBlank())
            db.collection("users").document(uid).collection("medications").document(medId)
                .update(
                    mapOf(
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun adjustMedicationStock(userId: String, medId: String, newStock: Long): Result<Unit> {
        val docPath = "users/$userId/medications/$medId"
        return try {
            val uid = requireUserId(userId)
            require(medId.isNotBlank())
            db.collection("users").document(uid).collection("medications").document(medId)
                .update(
                    mapOf(
                        "stockCount" to newStock.coerceIn(0L, 10000L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteMedication(userId: String, medId: String): Result<Unit> {
        val docPath = "users/$userId/medications/$medId"
        return try {
            val uid = requireUserId(userId)
            require(medId.isNotBlank())
            db.collection("users").document(uid).collection("medications").document(medId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun saveCaretaker(
        userId: String,
        caretaker: Caretaker,
        existingForPatient: List<Caretaker>
    ): Result<Unit> {
        var docPath = "users/$userId/caretakers"
        return try {
            val uid = requireUserId(userId)
            val name = caretaker.name.trim().take(80)
            val rel = caretaker.relationship.trim().take(40).ifBlank { "Family" }
            val phone = caretaker.phoneNumber.trim().take(25)
            val patientId = caretaker.patientId.trim().take(128)
            require(patientId.isNotBlank()) { "Patient ID is required" }
            require(name.isNotBlank()) { "Caretaker name is required" }
            require(phone.length >= 3) { "Valid phone number is required" }

            val colRef = db.collection("users").document(uid).collection("caretakers")
            val isNew = caretaker.id.isBlank()
            val docRef = if (isNew) colRef.document() else colRef.document(caretaker.id)
            docPath = docRef.path

            val makePrimary = caretaker.primaryContact || existingForPatient.isEmpty()
            if (makePrimary) {
                existingForPatient
                    .filter { it.id != docRef.id && it.primaryContact }
                    .forEach { other ->
                        colRef.document(other.id).update(
                            mapOf(
                                "primaryContact" to false,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
            }

            val fields = mapOf(
                "name" to name,
                "relationship" to rel,
                "phoneNumber" to phone,
                "primaryContact" to makePrimary,
                "smsAlertsEnabled" to caretaker.smsAlertsEnabled,
                "callAlertsEnabled" to caretaker.callAlertsEnabled,
                "notes" to caretaker.notes.trim().take(200),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                docRef.set(
                    fields + mapOf(
                        "userId" to uid,
                        "patientId" to patientId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(fields).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteCaretaker(userId: String, caretakerId: String): Result<Unit> {
        val docPath = "users/$userId/caretakers/$caretakerId"
        return try {
            val uid = requireUserId(userId)
            require(caretakerId.isNotBlank())
            db.collection("users").document(uid).collection("caretakers").document(caretakerId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun upsertDoseLog(userId: String, log: DoseLog): Result<Unit> {
        val logId = log.id.ifBlank {
            buildDoseLogId(log.medicationId, log.dateKey, log.scheduledTime)
        }
        val docPath = "users/$userId/doseLogs/$logId"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid).collection("doseLogs").document(logId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "status" to log.statusEnum.name,
                        "caretakerNotified" to log.caretakerNotified,
                        "escalationChannel" to log.channelEnum.name,
                        "caretakerName" to log.caretakerName.trim().take(80),
                        "note" to log.note.trim().take(200),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val patientId = log.patientId.trim().take(128)
                require(patientId.isNotBlank()) { "Patient ID is required for dose log" }
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "patientId" to patientId,
                        "medicationId" to log.medicationId.take(128),
                        "medicationName" to log.medicationName.trim().take(80).ifBlank { "Medicine" },
                        "dosage" to log.dosage.trim().take(40).ifBlank { "1 dose" },
                        "dateKey" to log.dateKey.take(16),
                        "scheduledTime" to log.scheduledTime.take(10),
                        "status" to log.statusEnum.name,
                        "caretakerNotified" to log.caretakerNotified,
                        "escalationChannel" to log.channelEnum.name,
                        "caretakerName" to log.caretakerName.trim().take(80),
                        "note" to log.note.trim().take(200),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        uid: String,
        op: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
