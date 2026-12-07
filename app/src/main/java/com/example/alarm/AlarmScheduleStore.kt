package com.example.alarm

import android.content.Context
import com.example.model.Caretaker
import com.example.model.DEFAULT_SMS_TEMPLATE
import com.example.model.Medication
import com.example.model.PatientProfile
import org.json.JSONArray
import org.json.JSONObject

data class CachedAlarmState(
    val userId: String,
    val patients: List<PatientProfile>,
    val medications: List<Medication>,
    val caretakers: List<Caretaker>
)

data class PendingDoseSync(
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
    val note: String
)

object AlarmScheduleStore {
    private const val PREFS_NAME = "caredose_alarm_cache"
    private const val KEY_STATE_JSON = "alarm_state_json_v2"
    private const val KEY_RESOLVED_DOSES = "resolved_dose_keys"
    private const val KEY_PENDING_SYNCS = "pending_dose_syncs_v2"

    fun saveState(
        context: Context,
        userId: String,
        patients: List<PatientProfile>,
        medications: List<Medication>,
        caretakers: List<Caretaker>
    ) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val root = JSONObject().apply {
            put("userId", userId)

            val pArr = JSONArray()
            patients.forEach { p ->
                pArr.put(JSONObject().apply {
                    put("id", p.id)
                    put("patientName", p.patientName)
                    put("gracePeriodMinutes", p.gracePeriodMinutes)
                    put("autoSmsEnabled", p.autoSmsEnabled)
                    put("autoCallPromptEnabled", p.autoCallPromptEnabled)
                    put("customSmsTemplate", p.customSmsTemplate)
                })
            }
            put("patients", pArr)

            val medsArr = JSONArray()
            medications.filter { it.active }.forEach { med ->
                medsArr.put(JSONObject().apply {
                    put("id", med.id)
                    put("patientId", med.patientId)
                    put("name", med.name)
                    put("dosage", med.dosage)
                    put("instructions", med.instructions)
                    put("mealRelation", med.mealRelation)
                    put("notifyCaretakerOnMiss", med.notifyCaretakerOnMiss)
                    put("scheduleTimes", JSONArray(med.scheduleTimes))
                    put("daysOfWeek", JSONArray(med.daysOfWeek))
                })
            }
            put("medications", medsArr)

            val ctArr = JSONArray()
            caretakers.forEach { ct ->
                ctArr.put(JSONObject().apply {
                    put("id", ct.id)
                    put("patientId", ct.patientId)
                    put("name", ct.name)
                    put("relationship", ct.relationship)
                    put("phoneNumber", ct.phoneNumber)
                    put("primaryContact", ct.primaryContact)
                    put("smsAlertsEnabled", ct.smsAlertsEnabled)
                    put("callAlertsEnabled", ct.callAlertsEnabled)
                })
            }
            put("caretakers", ctArr)
        }
        prefs.edit().putString(KEY_STATE_JSON, root.toString()).apply()
    }

    fun loadState(context: Context): CachedAlarmState? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_STATE_JSON, null) ?: return null
        return try {
            val root = JSONObject(raw)
            val userId = root.optString("userId", "")

            val patients = mutableListOf<PatientProfile>()
            val pArr = root.optJSONArray("patients") ?: JSONArray()
            for (i in 0 until pArr.length()) {
                val p = pArr.getJSONObject(i)
                patients.add(
                    PatientProfile(
                        id = p.optString("id"),
                        userId = userId,
                        patientName = p.optString("patientName", "Patient"),
                        gracePeriodMinutes = p.optLong("gracePeriodMinutes", 15L),
                        autoSmsEnabled = p.optBoolean("autoSmsEnabled", true),
                        autoCallPromptEnabled = p.optBoolean("autoCallPromptEnabled", true),
                        customSmsTemplate = p.optString("customSmsTemplate", DEFAULT_SMS_TEMPLATE)
                    )
                )
            }

            val meds = mutableListOf<Medication>()
            val medsArr = root.optJSONArray("medications") ?: JSONArray()
            for (i in 0 until medsArr.length()) {
                val m = medsArr.getJSONObject(i)
                val times = mutableListOf<String>()
                val tArr = m.optJSONArray("scheduleTimes") ?: JSONArray()
                for (j in 0 until tArr.length()) times.add(tArr.getString(j))
                val days = mutableListOf<Long>()
                val dArr = m.optJSONArray("daysOfWeek") ?: JSONArray()
                for (j in 0 until dArr.length()) days.add(dArr.getLong(j))
                meds.add(
                    Medication(
                        id = m.optString("id"),
                        userId = userId,
                        patientId = m.optString("patientId"),
                        name = m.optString("name"),
                        dosage = m.optString("dosage"),
                        instructions = m.optString("instructions"),
                        mealRelation = m.optString("mealRelation"),
                        notifyCaretakerOnMiss = m.optBoolean("notifyCaretakerOnMiss", true),
                        scheduleTimes = times,
                        daysOfWeek = days,
                        active = true
                    )
                )
            }

            val cts = mutableListOf<Caretaker>()
            val ctArr = root.optJSONArray("caretakers") ?: JSONArray()
            for (i in 0 until ctArr.length()) {
                val c = ctArr.getJSONObject(i)
                cts.add(
                    Caretaker(
                        id = c.optString("id"),
                        userId = userId,
                        patientId = c.optString("patientId"),
                        name = c.optString("name"),
                        relationship = c.optString("relationship"),
                        phoneNumber = c.optString("phoneNumber"),
                        primaryContact = c.optBoolean("primaryContact"),
                        smsAlertsEnabled = c.optBoolean("smsAlertsEnabled", true),
                        callAlertsEnabled = c.optBoolean("callAlertsEnabled", true)
                    )
                )
            }

            CachedAlarmState(
                userId = userId,
                patients = patients,
                medications = meds,
                caretakers = cts
            )
        } catch (_: Exception) {
            null
        }
    }

    fun markDoseResolvedLocally(context: Context, doseKey: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getStringSet(KEY_RESOLVED_DOSES, emptySet())?.toMutableSet() ?: mutableSetOf()
        existing.add(doseKey)
        val trimmed = if (existing.size > 200) existing.toList().takeLast(200).toSet() else existing
        prefs.edit().putStringSet(KEY_RESOLVED_DOSES, trimmed).apply()
    }

    fun isDoseResolvedLocally(context: Context, doseKey: String): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getStringSet(KEY_RESOLVED_DOSES, emptySet())?.contains(doseKey) == true
    }

    fun enqueuePendingSync(context: Context, sync: PendingDoseSync) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PENDING_SYNCS, "[]") ?: "[]"
        val arr = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
        arr.put(JSONObject().apply {
            put("userId", sync.userId)
            put("patientId", sync.patientId)
            put("medicationId", sync.medicationId)
            put("medicationName", sync.medicationName)
            put("dosage", sync.dosage)
            put("dateKey", sync.dateKey)
            put("scheduledTime", sync.scheduledTime)
            put("status", sync.status)
            put("caretakerNotified", sync.caretakerNotified)
            put("escalationChannel", sync.escalationChannel)
            put("caretakerName", sync.caretakerName)
            put("note", sync.note)
        })
        prefs.edit().putString(KEY_PENDING_SYNCS, arr.toString()).apply()
    }

    fun drainPendingSyncs(context: Context): List<PendingDoseSync> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PENDING_SYNCS, null) ?: return emptyList()
        prefs.edit().remove(KEY_PENDING_SYNCS).apply()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                PendingDoseSync(
                    userId = obj.optString("userId"),
                    patientId = obj.optString("patientId"),
                    medicationId = obj.optString("medicationId"),
                    medicationName = obj.optString("medicationName"),
                    dosage = obj.optString("dosage"),
                    dateKey = obj.optString("dateKey"),
                    scheduledTime = obj.optString("scheduledTime"),
                    status = obj.optString("status"),
                    caretakerNotified = obj.optBoolean("caretakerNotified"),
                    escalationChannel = obj.optString("escalationChannel"),
                    caretakerName = obj.optString("caretakerName"),
                    note = obj.optString("note")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun clearAll(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }
}
