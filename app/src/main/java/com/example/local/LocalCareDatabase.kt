package com.example.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.model.Caretaker
import com.example.model.DEFAULT_SMS_TEMPLATE
import com.example.model.DoseLog
import com.example.model.Medication
import com.example.model.PatientProfile
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "local_patients")
data class LocalPatientEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val patientName: String,
    val patientAge: String,
    val conditionName: String,
    val doctorName: String,
    val doctorSpecialty: String,
    val doctorPhone: String,
    val clinicName: String,
    val gracePeriodMinutes: Long,
    val autoSmsEnabled: Boolean,
    val autoCallPromptEnabled: Boolean,
    val customSmsTemplate: String,
    val languageCode: String,
    val selected: Boolean,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun toDomain(): PatientProfile = PatientProfile(
        id = id,
        userId = userId,
        patientName = patientName,
        patientAge = patientAge,
        conditionName = conditionName,
        doctorName = doctorName,
        doctorSpecialty = doctorSpecialty,
        doctorPhone = doctorPhone,
        clinicName = clinicName,
        gracePeriodMinutes = gracePeriodMinutes,
        autoSmsEnabled = autoSmsEnabled,
        autoCallPromptEnabled = autoCallPromptEnabled,
        customSmsTemplate = customSmsTemplate.ifBlank { DEFAULT_SMS_TEMPLATE },
        languageCode = languageCode,
        selected = selected
    )
}

@Entity(tableName = "local_medications")
data class LocalMedicationEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val patientId: String,
    val name: String,
    val dosage: String,
    val form: String,
    val colorHex: String,
    val mealRelation: String,
    val scheduleTimesCsv: String,
    val daysOfWeekCsv: String,
    val doctorName: String,
    val conditionTag: String,
    val instructions: String,
    val stockCount: Long,
    val refillThreshold: Long,
    val notifyCaretakerOnMiss: Boolean,
    val active: Boolean,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun toDomain(): Medication = Medication(
        id = id,
        userId = userId,
        patientId = patientId,
        name = name,
        dosage = dosage,
        form = form,
        colorHex = colorHex,
        mealRelation = mealRelation,
        scheduleTimes = scheduleTimesCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
            .ifEmpty { listOf("08:00") },
        daysOfWeek = daysOfWeekCsv.split(",").mapNotNull { it.trim().toLongOrNull() }
            .ifEmpty { listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L) },
        doctorName = doctorName,
        conditionTag = conditionTag,
        instructions = instructions,
        stockCount = stockCount,
        refillThreshold = refillThreshold,
        notifyCaretakerOnMiss = notifyCaretakerOnMiss,
        active = active
    )
}

@Entity(tableName = "local_caretakers")
data class LocalCaretakerEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val patientId: String,
    val name: String,
    val relationship: String,
    val phoneNumber: String,
    val primaryContact: Boolean,
    val smsAlertsEnabled: Boolean,
    val callAlertsEnabled: Boolean,
    val notes: String,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun toDomain(): Caretaker = Caretaker(
        id = id,
        userId = userId,
        patientId = patientId,
        name = name,
        relationship = relationship,
        phoneNumber = phoneNumber,
        primaryContact = primaryContact,
        smsAlertsEnabled = smsAlertsEnabled,
        callAlertsEnabled = callAlertsEnabled,
        notes = notes
    )
}

@Entity(tableName = "local_dose_logs")
data class LocalDoseLogEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val patientId: String,
    val medicationId: String,
    val medicationName: String,
    val dosage: String,
    val dateKey: String,
    val scheduledTime: String,
    val status: String,
    val caretakerNotified: Boolean,
    val escalationChannel: String,
    val caretakerName: String,
    val note: String,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun toDomain(): DoseLog = DoseLog(
        id = id,
        userId = userId,
        patientId = patientId,
        medicationId = medicationId,
        medicationName = medicationName,
        dosage = dosage,
        dateKey = dateKey,
        scheduledTime = scheduledTime,
        status = status,
        caretakerNotified = caretakerNotified,
        escalationChannel = escalationChannel,
        caretakerName = caretakerName,
        note = note
    )
}

@Dao
interface LocalCareDao {
    @Query("SELECT * FROM local_patients WHERE userId = :userId ORDER BY selected DESC, patientName ASC")
    fun observePatients(userId: String): Flow<List<LocalPatientEntity>>

    @Query("SELECT COUNT(*) FROM local_patients WHERE userId = :userId")
    suspend fun countPatients(userId: String): Int

    @Query("SELECT id FROM local_patients WHERE userId = :userId LIMIT 1")
    suspend fun getFirstPatientId(userId: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPatient(entity: LocalPatientEntity)

    @Query("UPDATE local_patients SET selected = (id = :patientId), updatedAtMillis = :now WHERE userId = :userId")
    suspend fun selectOnlyPatient(userId: String, patientId: String, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM local_patients WHERE userId = :userId AND id = :patientId")
    suspend fun deletePatientById(userId: String, patientId: String)

    @Query("SELECT * FROM local_medications WHERE userId = :userId ORDER BY name ASC")
    fun observeMedications(userId: String): Flow<List<LocalMedicationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMedication(entity: LocalMedicationEntity)

    @Query("UPDATE local_medications SET active = :active, updatedAtMillis = :now WHERE userId = :userId AND id = :medId")
    suspend fun updateMedicationActive(userId: String, medId: String, active: Boolean, now: Long = System.currentTimeMillis())

    @Query("UPDATE local_medications SET stockCount = :stock, updatedAtMillis = :now WHERE userId = :userId AND id = :medId")
    suspend fun updateMedicationStock(userId: String, medId: String, stock: Long, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM local_medications WHERE userId = :userId AND id = :medId")
    suspend fun deleteMedicationById(userId: String, medId: String)

    @Query("DELETE FROM local_medications WHERE userId = :userId AND patientId = :patientId")
    suspend fun deleteMedicationsForPatient(userId: String, patientId: String)

    @Query("SELECT * FROM local_caretakers WHERE userId = :userId ORDER BY primaryContact DESC, name ASC")
    fun observeCaretakers(userId: String): Flow<List<LocalCaretakerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCaretaker(entity: LocalCaretakerEntity)

    @Query("UPDATE local_caretakers SET primaryContact = 0, updatedAtMillis = :now WHERE userId = :userId AND patientId = :patientId AND id != :keepId")
    suspend fun clearPrimaryCaretakers(userId: String, patientId: String, keepId: String, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM local_caretakers WHERE userId = :userId AND id = :caretakerId")
    suspend fun deleteCaretakerById(userId: String, caretakerId: String)

    @Query("DELETE FROM local_caretakers WHERE userId = :userId AND patientId = :patientId")
    suspend fun deleteCaretakersForPatient(userId: String, patientId: String)

    @Query("SELECT * FROM local_dose_logs WHERE userId = :userId ORDER BY dateKey DESC, scheduledTime DESC")
    fun observeDoseLogs(userId: String): Flow<List<LocalDoseLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDoseLog(entity: LocalDoseLogEntity)

    @Query("DELETE FROM local_dose_logs WHERE userId = :userId AND patientId = :patientId")
    suspend fun deleteDoseLogsForPatient(userId: String, patientId: String)
}

@Database(
    entities = [
        LocalPatientEntity::class,
        LocalMedicationEntity::class,
        LocalCaretakerEntity::class,
        LocalDoseLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class LocalCareDatabase : RoomDatabase() {
    abstract fun localCareDao(): LocalCareDao

    companion object {
        @Volatile
        private var INSTANCE: LocalCareDatabase? = null

        fun getInstance(context: Context): LocalCareDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LocalCareDatabase::class.java,
                    "goldencare_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
