package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val DEFAULT_SMS_TEMPLATE =
    "Goldencare Alert: {patient} missed {medicine} ({dosage}) scheduled at {time}. Please check on them."

enum class MedicationForm(val labelEn: String, val labelHi: String) {
    TABLET("Tablet", "गोली (Tablet)"),
    CAPSULE("Capsule", "कैप्सूल (Capsule)"),
    SYRUP("Syrup", "सिरप (Syrup)"),
    INJECTION("Injection", "इंजेक्शन (Injection)"),
    DROPS("Drops", "ड्रॉप्स (Drops)"),
    INHALER("Inhaler", "इनहेलर (Inhaler)"),
    CREAM("Cream", "क्रीम (Cream)");

    companion object {
        fun fromRaw(raw: String?): MedicationForm =
            entries.firstOrNull { it.name == raw } ?: TABLET
    }
}

enum class MealRelation(val labelEn: String, val labelHi: String) {
    BEFORE_FOOD("Before food", "खाने से पहले"),
    AFTER_FOOD("After food", "खाने के बाद"),
    WITH_FOOD("With food", "खाने के साथ"),
    EMPTY_STOMACH("Empty stomach", "खाली पेट"),
    ANYTIME("Anytime", "कभी भी");

    companion object {
        fun fromRaw(raw: String?): MealRelation =
            entries.firstOrNull { it.name == raw } ?: AFTER_FOOD
    }
}

enum class DoseStatus(val labelEn: String, val labelHi: String) {
    TAKEN("Taken", "ली गई"),
    SKIPPED("Skipped", "छोड़ी गई"),
    MISSED("Missed", "मिस हुई");

    companion object {
        fun fromRaw(raw: String?): DoseStatus =
            entries.firstOrNull { it.name == raw } ?: MISSED
    }
}

enum class EscalationChannel {
    NONE,
    SMS,
    CALL,
    NOTIFICATION;

    companion object {
        fun fromRaw(raw: String?): EscalationChannel =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

@Keep
@IgnoreExtraProperties
data class PatientProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val patientName: String = "Patient",
    val patientAge: String = "",
    val conditionName: String = "",
    val doctorName: String = "",
    val doctorSpecialty: String = "",
    val doctorPhone: String = "",
    val clinicName: String = "",
    val gracePeriodMinutes: Long = 15L,
    val autoSmsEnabled: Boolean = true,
    val autoCallPromptEnabled: Boolean = true,
    val customSmsTemplate: String = DEFAULT_SMS_TEMPLATE,
    val languageCode: String = "en",
    val selected: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Medication(
    @DocumentId val id: String = "",
    val userId: String = "",
    val patientId: String = "",
    val name: String = "",
    val dosage: String = "",
    val form: String = MedicationForm.TABLET.name,
    val colorHex: String = "#0F6B66",
    val mealRelation: String = MealRelation.AFTER_FOOD.name,
    val scheduleTimes: List<String> = listOf("08:00"),
    val daysOfWeek: List<Long> = listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L),
    val doctorName: String = "",
    val conditionTag: String = "",
    val instructions: String = "",
    val stockCount: Long = 30L,
    val refillThreshold: Long = 5L,
    val notifyCaretakerOnMiss: Boolean = true,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val formEnum: MedicationForm get() = MedicationForm.fromRaw(form)
    val mealEnum: MealRelation get() = MealRelation.fromRaw(mealRelation)
    val lowStock: Boolean get() = active && stockCount <= refillThreshold
}

@Keep
@IgnoreExtraProperties
data class Caretaker(
    @DocumentId val id: String = "",
    val userId: String = "",
    val patientId: String = "",
    val name: String = "",
    val relationship: String = "Family",
    val phoneNumber: String = "",
    val primaryContact: Boolean = false,
    val smsAlertsEnabled: Boolean = true,
    val callAlertsEnabled: Boolean = true,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DoseLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val patientId: String = "",
    val medicationId: String = "",
    val medicationName: String = "",
    val dosage: String = "",
    val dateKey: String = "",
    val scheduledTime: String = "",
    val status: String = DoseStatus.TAKEN.name,
    val caretakerNotified: Boolean = false,
    val escalationChannel: String = EscalationChannel.NONE.name,
    val caretakerName: String = "",
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: DoseStatus get() = DoseStatus.fromRaw(status)
    val channelEnum: EscalationChannel get() = EscalationChannel.fromRaw(escalationChannel)
}

data class ScheduledDoseItem(
    val logId: String,
    val medication: Medication,
    val dateKey: String,
    val scheduledTime: String,
    val log: DoseLog?,
    val isPastDueGrace: Boolean
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

fun buildDoseLogId(medicationId: String, dateKey: String, scheduledTime: String): String {
    val cleanMed = medicationId.replace(Regex("[^a-zA-Z0-9_\\-]"), "")
    val cleanDate = dateKey.replace(Regex("[^a-zA-Z0-9_\\-]"), "")
    val cleanTime = scheduledTime.replace(":", "")
    return "${cleanMed}_${cleanDate}_${cleanTime}".take(128)
}

object AppCopy {
    fun isHindi(lang: String): Boolean = lang == "hi"

    fun todayGreeting(lang: String, patientName: String): String =
        if (isHindi(lang)) "नमस्ते, $patientName" else "Hello, $patientName"

    fun navToday(lang: String) = if (isHindi(lang)) "आज की खुराक" else "Today"
    fun navMedicines(lang: String) = if (isHindi(lang)) "दवाइयाँ" else "Medicines"
    fun navCaretakers(lang: String) = if (isHindi(lang)) "केयरटेकर" else "Caretakers"
    fun navProfile(lang: String) = if (isHindi(lang)) "मरीज़ प्रोफ़ाइल" else "Patients"

    fun takeNow(lang: String) = if (isHindi(lang)) "ली गई" else "Take"
    fun skip(lang: String) = if (isHindi(lang)) "छोड़ें" else "Skip"
    fun takenBadge(lang: String) = if (isHindi(lang)) "ली गई" else "Taken"
    fun missedBadge(lang: String) = if (isHindi(lang)) "मिस हुई" else "Missed"
    fun skippedBadge(lang: String) = if (isHindi(lang)) "छोड़ी गई" else "Skipped"
    fun addMedicine(lang: String) = if (isHindi(lang)) "नई दवाई जोड़ें" else "Add Medicine"
    fun addCaretaker(lang: String) = if (isHindi(lang)) "केयरटेकर जोड़ें" else "Add Caretaker"
}
